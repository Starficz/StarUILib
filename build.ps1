# Builds jars/StarUILib.jar (Java 17, Kotlin 2.2) from src/ and refreshes API.md.
#
# Usage:
#   powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1 [-SyncSkill] [-CheckAbi <jar>] [-Release] [-SkipApi]
param(
    [string]$GameRoot = '',
    [string]$JdkBin = '',
    [string]$KotlinHome = '',
    [string]$OutJar = '',
    [string[]]$CheckAbi = @(),
    [switch]$SkipApi,
    [switch]$SyncSkill,
    [switch]$Release
)
$ErrorActionPreference = 'Stop'
$Project = $PSScriptRoot
. (Join-Path $Project 'scripts\toolchain.ps1')

if (-not $GameRoot) { $GameRoot = Split-Path -Parent (Split-Path -Parent $Project) }
if (-not $OutJar) { $OutJar = Join-Path $Project 'jars\StarUILib.jar' }
$OutJar = [IO.Path]::GetFullPath($OutJar)

$JdkBin = Resolve-JdkBin $JdkBin
$KotlinHome = Resolve-KotlinHome $KotlinHome
$cp = (Get-StarUICompileClasspath $GameRoot) -join ';'

$sources = @(Get-ChildItem -LiteralPath (Join-Path $Project 'src') -Recurse -Filter *.kt -File |
    Sort-Object FullName | ForEach-Object { $_.FullName })
if ($sources.Count -eq 0) { throw "No Kotlin sources found under $Project\src" }

$work = Join-Path ([IO.Path]::GetTempPath()) ("staruilib-build-" + [guid]::NewGuid().ToString('N').Substring(0, 8))
New-Item -ItemType Directory -Force -Path "$work\classes" | Out-Null
try {
    Write-Host "[1/3] kotlinc $($sources.Count) files -> JVM 17 (Kotlin 2.2)"
    $ktArgs = @('-no-stdlib', '-no-reflect', '-jvm-target', '17', '-api-version', '2.2', '-language-version', '2.2',
        '-module-name', 'StarUILib', '-nowarn', '-cp', $cp, '-d', "$work\classes") + $sources
    Invoke-StarUIKotlinc $JdkBin $KotlinHome $ktArgs (Join-Path $work 'kotlinc.args')

    Write-Host "[2/3] jar -> $OutJar"
    $outDir = Split-Path -Parent $OutJar
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null
    $tmpJar = "$OutJar.tmp"
    $jarExe = Join-Path $JdkBin 'jar.exe'
    & $jarExe --create --file $tmpJar -C "$work\classes" .
    if ($LASTEXITCODE -ne 0) { throw "jar failed with exit code $LASTEXITCODE" }
    Move-Item -LiteralPath $tmpJar -Destination $OutJar -Force

    Write-Host "[3/3] verify jar bytecode (Java 17) & metadata"
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [IO.Compression.ZipFile]::OpenRead($OutJar)
    try {
        $classCount = 0
        $badMajors = New-Object System.Collections.Generic.HashSet[int]
        $hasKm = $false
        $buf = New-Object byte[] 8
        foreach ($entry in $zip.Entries) {
            if ($entry.FullName -eq 'META-INF/StarUILib.kotlin_module') { $hasKm = $true }
            if ($entry.FullName.EndsWith('.class')) {
                $classCount++
                $s = $entry.Open()
                try { [void]$s.Read($buf, 0, 8) } finally { $s.Dispose() }
                $major = ([int]$buf[6] -shl 8) -bor [int]$buf[7]
                if ($major -ne 61) { [void]$badMajors.Add($major) }
            }
        }
        if ($classCount -eq 0 -or $badMajors.Count -gt 0 -or -not $hasKm) {
            throw "Bad jar: classes=$classCount badMajors=$($badMajors -join ',') kotlin_module=$hasKm"
        }
        Write-Host "Verified ${OutJar}: $classCount classes (Java 17), kotlin_module=True"
    } finally {
        $zip.Dispose()
    }
} finally {
    Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
}

if (-not $SkipApi) {
    python (Join-Path $Project 'scripts\gen_api_signatures.py')
    if ($LASTEXITCODE -ne 0) { throw "gen_api_signatures.py failed" }
}
if ($CheckAbi.Count -gt 0) {
    python (Join-Path $Project 'scripts\check_abi.py') --lib $OutJar @CheckAbi
    if ($LASTEXITCODE -ne 0) { throw "ABI check failed" }
}
if ($SyncSkill) {
    python (Join-Path $Project 'scripts\sync_starsector_ui.py')
    if ($LASTEXITCODE -ne 0) { throw "sync_starsector_ui.py failed" }
}
if ($Release) {
    python (Join-Path $Project 'release.py')
    if ($LASTEXITCODE -ne 0) { throw "release.py failed" }
}
