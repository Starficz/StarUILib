# Shared toolchain and Starsector mod-folder resolution for StarUILib build and test scripts.

function Resolve-JdkBin([string]$Explicit = '') {
    if ($Explicit) {
        if (Test-Path -LiteralPath (Join-Path $Explicit 'javac.exe')) { return $Explicit }
        throw "JDK bin not found at explicit path: $Explicit"
    }
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($env:JAVA_HOME) { $candidates.Add((Join-Path $env:JAVA_HOME 'bin')) }
    $roots = @(
        (Join-Path $env:LOCALAPPDATA 'Programs\Eclipse Adoptium'),
        'C:\Program Files\Eclipse Adoptium',
        'C:\Program Files\Java'
    )
    foreach ($r in $roots) {
        if (-not (Test-Path -LiteralPath $r)) { continue }
        Get-ChildItem -LiteralPath $r -Directory -Filter 'jdk-17*' |
            Sort-Object Name -Descending |
            ForEach-Object { $candidates.Add((Join-Path $_.FullName 'bin')) }
    }
    $cmd = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($cmd) { $candidates.Add((Split-Path -Parent $cmd.Source)) }
    foreach ($dir in $candidates) {
        if ($dir -and (Test-Path -LiteralPath (Join-Path $dir 'javac.exe')) -and (Test-Path -LiteralPath (Join-Path $dir 'jar.exe'))) {
            return $dir
        }
    }
    throw "JDK 17+ not found. Set JAVA_HOME, pass -JdkBin, or install Eclipse Adoptium JDK 17."
}

function Resolve-KotlinHome([string]$Explicit = '') {
    if ($Explicit) {
        if (Test-Path -LiteralPath (Join-Path $Explicit 'lib\kotlin-compiler.jar')) { return $Explicit }
        throw "Kotlin compiler not found at explicit path: $Explicit"
    }
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($env:KOTLIN_HOME) { $candidates.Add($env:KOTLIN_HOME) }
    $candidates.Add((Join-Path $env:LOCALAPPDATA 'Programs\kotlinc'))
    $cmd = Get-Command kotlinc.bat -ErrorAction SilentlyContinue
    if (-not $cmd) { $cmd = Get-Command kotlinc -ErrorAction SilentlyContinue }
    if ($cmd) { $candidates.Add((Split-Path -Parent (Split-Path -Parent $cmd.Source))) }
    $programsDir = Join-Path $env:LOCALAPPDATA 'Programs'
    if (Test-Path -LiteralPath $programsDir) {
        Get-ChildItem -LiteralPath $programsDir -Directory -Filter 'IntelliJ IDEA*' |
            Sort-Object Name -Descending |
            ForEach-Object { $candidates.Add((Join-Path $_.FullName 'plugins\Kotlin\kotlinc')) }
    }
    foreach ($dir in $candidates) {
        if ($dir -and (Test-Path -LiteralPath (Join-Path $dir 'lib\kotlin-compiler.jar'))) {
            return $dir
        }
    }
    throw "Kotlin compiler (kotlinc) not found. Set KOTLIN_HOME, pass -KotlinHome, or install kotlinc under %LOCALAPPDATA%\Programs\kotlinc."
}

function Resolve-StarsectorDevSkill([string]$Explicit = '') {
    if ($Explicit) {
        if (Test-Path -LiteralPath (Join-Path $Explicit 'scripts\run-native-smoke.ps1')) { return $Explicit }
        throw "starsector-dev skill not found at explicit path: $Explicit"
    }
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($env:STARSECTOR_DEV_SKILL) { $candidates.Add($env:STARSECTOR_DEV_SKILL) }
    $candidates.Add((Join-Path $env:USERPROFILE '.gemini\config\skills\starsector-dev'))
    $candidates.Add((Join-Path $env:USERPROFILE '.claude\skills\starsector-native-smoke'))
    foreach ($dir in $candidates) {
        if ($dir -and (Test-Path -LiteralPath (Join-Path $dir 'scripts\run-native-smoke.ps1'))) {
            return $dir
        }
    }
    throw "starsector-dev skill not found. Set STARSECTOR_DEV_SKILL or pass -Skill."
}

function Find-StarsectorModFolder([string]$ModsDir, [string]$ModId) {
    foreach ($d in Get-ChildItem -LiteralPath $ModsDir -Directory) {
        $info = Join-Path $d.FullName 'mod_info.json'
        if (-not (Test-Path -LiteralPath $info)) { continue }
        # Drop dependencies block so a mod merely depending on $ModId does not match.
        $text = [regex]::Replace((Get-Content -Raw -LiteralPath $info), '"dependencies"\s*:\s*\[.*?\]', '', 'Singleline')
        if ($text -match ('"id"\s*:\s*"' + [regex]::Escape($ModId) + '"')) { return $d.FullName }
    }
    throw "Mod '$ModId' not found in $ModsDir"
}

function Get-StarUICompileClasspath([string]$GameRoot) {
    $core = Join-Path $GameRoot 'starsector-core'
    $mods = Join-Path $GameRoot 'mods'
    $lazyLib = Find-StarsectorModFolder $mods 'lw_lazylib'
    $patchLib = Find-StarsectorModFolder $mods 'patchlib'
    $jars = @(
        (Join-Path $core 'starfarer.api.jar'),
        (Join-Path $core 'starfarer_obf.jar'),
        (Join-Path $core 'fs.common_obf.jar'),
        (Join-Path $core 'fs.sound_obf.jar'),
        (Join-Path $core 'lwjgl.jar'),
        (Join-Path $core 'lwjgl_util.jar'),
        (Join-Path $core 'log4j-1.2.9.jar'),
        (Join-Path $core 'json.jar'),
        (Join-Path $core 'xstream-1.4.10.jar'),
        (Join-Path $lazyLib 'jars\LazyLib.jar'),
        (Join-Path $lazyLib 'jars\LazyLib-Kotlin.jar'),
        (Join-Path $lazyLib 'jars\internal\Kotlin-Runtime.jar'),
        (Join-Path $patchLib 'jars\PatchLibAPI.jar')
    )
    foreach ($j in $jars) {
        if (-not (Test-Path -LiteralPath $j)) { throw "Missing classpath jar: $j" }
    }
    return $jars
}

function Invoke-StarUIKotlinc([string]$JdkBin, [string]$KotlinHome, [string[]]$KtArgs, [string]$ArgFile) {
    $java = Join-Path $JdkBin 'java.exe'
    $klib = Join-Path $KotlinHome 'lib'
    $preloader = Join-Path $klib 'kotlin-preloader.jar'
    $compiler = Join-Path $klib 'kotlin-compiler.jar'
    ($KtArgs | ForEach-Object { '"' + ($_ -replace '\\', '/') + '"' }) | Set-Content -Encoding ASCII -LiteralPath $ArgFile
    if (Test-Path -LiteralPath $preloader) {
        & $java -Xmx2g "-Dkotlin.home=$KotlinHome" -cp $preloader org.jetbrains.kotlin.preloading.Preloader `
            -cp $compiler org.jetbrains.kotlin.cli.jvm.K2JVMCompiler "@$ArgFile"
    } else {
        & $java -Xmx2g "-Dkotlin.home=$KotlinHome" -cp $compiler org.jetbrains.kotlin.cli.jvm.K2JVMCompiler "@$ArgFile"
    }
    if ($LASTEXITCODE -ne 0) { throw "kotlinc failed with exit code $LASTEXITCODE" }
}
