# Builds a TEST-ONLY StarUILib.jar for the scripted campaign checks (smoke.sh checks, see project.sh):
# src/ and native-smoke/live/kotlin/ (small Java-friendly helpers the check mod calls) compiled together with kotlinc.
# The committed jars/StarUILib.jar is never touched.
#
# Usage: powershell -NoProfile -ExecutionPolicy Bypass -File native-smoke\live\build-jar.ps1 -OutJar D:\x\StarUILib.jar
param(
    [Parameter(Mandatory)][string]$OutJar,
    [string]$GameRoot = '',
    [string]$JdkBin = '',
    [string]$KotlinHome = ''
)
$ErrorActionPreference = 'Stop'
$Here = $PSScriptRoot
$Project = Split-Path -Parent (Split-Path -Parent $Here)
. (Join-Path $Project 'scripts\toolchain.ps1')

if (-not $GameRoot) { $GameRoot = Split-Path -Parent (Split-Path -Parent $Project) }
$JdkBin = Resolve-JdkBin $JdkBin
$KotlinHome = Resolve-KotlinHome $KotlinHome
$cp = (Get-StarUICompileClasspath $GameRoot) -join ';'

$OutJar = [IO.Path]::GetFullPath($OutJar)
$Work = Join-Path (Split-Path -Parent $OutJar) 'starui-live-build'
if (Test-Path -LiteralPath $Work) { Remove-Item -LiteralPath $Work -Recurse -Force }
New-Item -ItemType Directory -Force -Path "$Work\classes" | Out-Null

$sources = @((Join-Path $Project 'src'), (Join-Path $Here 'kotlin') | ForEach-Object {
    Get-ChildItem -LiteralPath $_ -Recurse -Filter *.kt -File } | ForEach-Object { $_.FullName })
$ktArgs = @('-no-stdlib', '-no-reflect', '-jvm-target', '17', '-api-version', '2.2', '-language-version', '2.2',
    '-module-name', 'StarUILib', '-nowarn', '-cp', $cp, '-d', "$Work\classes") + $sources
Write-Host "kotlinc StarUILib + live helpers ($($sources.Count) files) -> JVM 17 (Kotlin 2.2)"
Invoke-StarUIKotlinc $JdkBin $KotlinHome $ktArgs (Join-Path $Work 'kotlinc.args')

if (Test-Path -LiteralPath $OutJar) { Remove-Item -LiteralPath $OutJar -Force }
$JarExe = Join-Path $JdkBin 'jar.exe'
& $JarExe --create --file $OutJar -C "$Work\classes" .
if ($LASTEXITCODE -ne 0) { throw "jar failed with exit code $LASTEXITCODE" }
Write-Host "built $OutJar"
