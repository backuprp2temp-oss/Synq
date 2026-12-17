#Requires -Version 5.1

<#
.SYNOPSIS
Runs local script, toolchain, and Rust host checks.

.DESCRIPTION
The script parses every PowerShell script in scripts/android, verifies the
repo-local toolchain layout, and runs Cargo formatting plus checks and tests
for the Android bridge and its YouTube dependency. Android SDK and Gradle are
inventory-checked but not assembled; use build.ps1 for that work.

.PARAMETER Quick
Only run static script validation, toolchain inventory, and cargo fmt.

.PARAMETER SkipCargo
Skip Rust formatting, Android-crate checks, and tests.

.PARAMETER SkipAndroidSdk
Skip Android SDK, JDK, and Gradle inventory checks.
#>
[CmdletBinding()]
param(
    [switch] $Quick,
    [switch] $SkipCargo,
    [switch] $SkipAndroidSdk
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = "Stop"

. (Join-Path $PSScriptRoot "common.ps1")

Set-LocalAndroidEnvironment

Write-Host "Validating Android PowerShell scripts" -ForegroundColor Cyan
$scriptFiles = @(Get-ChildItem -LiteralPath $PSScriptRoot -Filter "*.ps1" -File | Sort-Object Name)
foreach ($scriptFile in $scriptFiles) {
    $tokens = $null
    $parseErrors = $null
    [System.Management.Automation.Language.Parser]::ParseFile(
        $scriptFile.FullName,
        [ref]$tokens,
        [ref]$parseErrors
    ) | Out-Null
    if ($parseErrors.Count -gt 0) {
        $errorText = ($parseErrors | ForEach-Object { $_.Message }) -join "; "
        throw "PowerShell syntax errors in '$($scriptFile.FullName)': $errorText"
    }
    Write-Host "  parsed $($scriptFile.Name)" -ForegroundColor DarkGray
}

Write-Host "Checking the generated Android string resources" -ForegroundColor Cyan
$pythonCommand = Get-PythonCommand
Invoke-CheckedNativeCommand `
    -FilePath $pythonCommand.Path `
    -ArgumentList @(
        (Join-Path $PSScriptRoot "generate-strings.py"),
        "--check"
    ) `
    -Description "check the generated Android string resources"

if (-not $SkipAndroidSdk) {
    $androidRequirements = @(
        @{ Path = (Join-Path $AndroidPaths.Jdk "bin\java.exe"); Description = "JDK 17" },
        @{ Path = (Join-Path $AndroidPaths.Gradle "bin\gradle.bat"); Description = "Gradle 8.10.2" },
        @{ Path = (Join-Path $AndroidPaths.AndroidSdk "cmdline-tools\12.0\bin\sdkmanager.bat"); Description = "Android command-line tools" },
        @{ Path = (Join-Path $AndroidPaths.AndroidSdk "platform-tools\adb.exe"); Description = "Android platform-tools" },
        @{ Path = (Join-Path $AndroidPaths.AndroidSdk "platforms\android-35\android.jar"); Description = "Android platform 35" },
        @{ Path = (Join-Path $AndroidPaths.AndroidSdk "build-tools\35.0.0\aapt2.exe"); Description = "Android build-tools 35.0.0" },
        @{ Path = (Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\source.properties"); Description = "Android NDK 27.2.12479018" },
        @{ Path = (Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android26-clang.cmd"); Description = "NDK aarch64 linker" },
        @{ Path = (Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin\x86_64-linux-android26-clang.cmd"); Description = "NDK x86_64 linker" },
        @{ Path = (Join-Path $AndroidPaths.LlvmMingw "bin\llvm-dlltool.exe"); Description = "LLVM-MinGW import-library tool" }
    )
    foreach ($requirement in $androidRequirements) {
        if (-not (Test-Path -LiteralPath $requirement.Path -PathType Leaf)) {
            throw "The $($requirement.Description) is missing at '$($requirement.Path)'. Run scripts/android/setup.ps1 first."
        }
    }

    $javaExe = Join-Path $AndroidPaths.Jdk "bin\java.exe"
    $gradleExe = Join-Path $AndroidPaths.Gradle "bin\gradle.bat"
    $adbExe = Join-Path $AndroidPaths.AndroidSdk "platform-tools\adb.exe"
    Invoke-CheckedNativeCommand -FilePath $javaExe -ArgumentList @("-version") -Description "check portable Java"
    Invoke-CheckedNativeCommand -FilePath $gradleExe -ArgumentList @("--version") -Description "check local Gradle"
    Invoke-CheckedNativeCommand -FilePath $adbExe -ArgumentList @("version") -Description "check Android platform-tools"

    if (-not $Quick) {
        $androidProject = Join-Path $AndroidRepoRoot "android"
        if (-not (Test-Path -LiteralPath $androidProject -PathType Container)) {
            throw "The Android Gradle project was not found at '$androidProject'."
        }
        Invoke-CheckedNativeCommand `
            -FilePath $gradleExe `
            -ArgumentList @(
                "--project-dir", $androidProject,
                "testDebugUnitTest",
                "lintDebug",
                "--no-daemon",
                "--stacktrace"
            ) `
            -Description "Gradle Android unit tests and lint"
    }
}

if (-not $SkipCargo) {
    $cargoExe = Join-Path $AndroidPaths.CargoHome "bin\cargo.exe"
    $rustcExe = Join-Path $AndroidPaths.CargoHome "bin\rustc.exe"
    $rustupExe = Join-Path $AndroidPaths.CargoHome "bin\rustup.exe"
    foreach ($rustExecutable in @($cargoExe, $rustcExe, $rustupExe)) {
        if (-not (Test-Path -LiteralPath $rustExecutable -PathType Leaf)) {
            throw "The local Rust toolchain is missing '$rustExecutable'. Run scripts/android/setup.ps1 without -SkipRust."
        }
    }

    $rustcVersion = (& $rustcExe --version | Out-String).Trim()
    if (-not $rustcVersion.StartsWith("rustc 1.100.0", [System.StringComparison]::Ordinal)) {
        throw "Expected Rust 1.100.0, but found: $rustcVersion"
    }
    Write-Host "  found $rustcVersion" -ForegroundColor DarkGray

    $installedTargets = @(& $rustupExe target list --installed --toolchain $AndroidRustToolchain)
    if ($LASTEXITCODE -ne 0) {
        throw "rustup target list failed with exit code $LASTEXITCODE."
    }
    foreach ($requiredTarget in @("aarch64-linux-android", "x86_64-linux-android")) {
        if ($installedTargets -notcontains $requiredTarget) {
            throw "Rust target '$requiredTarget' is not installed. Run scripts/android/setup.ps1 without -SkipRust."
        }
    }
    Write-Host "  Android Rust targets are installed" -ForegroundColor DarkGray

    Invoke-CheckedNativeCommand `
        -FilePath $cargoExe `
        -ArgumentList @("fmt", "--all", "--", "--check") `
        -Description "cargo fmt --check"

    if (-not $Quick) {
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "sonora-android", "--all-targets") `
            -Description "cargo check the Android bridge"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "youtube", "--no-default-features", "--all-targets") `
            -Description "cargo check the Android YouTube client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "subsonic", "--no-default-features", "--features", "android", "--all-targets") `
            -Description "cargo check the Android Subsonic client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "jellyfin", "--no-default-features", "--features", "android", "--all-targets") `
            -Description "cargo check the Android Jellyfin client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "plex", "--no-default-features", "--features", "android", "--all-targets") `
            -Description "cargo check the Android Plex client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "tidal", "--no-default-features", "--features", "android", "--all-targets") `
            -Description "cargo check the Android Tidal client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "soundcloud", "--no-default-features", "--features", "android", "--all-targets") `
            -Description "cargo check the Android SoundCloud client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "deezer", "--no-default-features", "--features", "android", "--all-targets") `
            -Description "cargo check the Android Deezer client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("check", "--locked", "--package", "local", "--no-default-features", "--features", "android", "--all-targets") `
            -Description "cargo check the Android local catalogue"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "sonora-android") `
            -Description "cargo test the Android bridge"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "youtube", "--no-default-features") `
            -Description "cargo test the Android YouTube client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "subsonic", "--no-default-features", "--features", "android") `
            -Description "cargo test the Android Subsonic client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "jellyfin", "--no-default-features", "--features", "android") `
            -Description "cargo test the Android Jellyfin client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "plex", "--no-default-features", "--features", "android") `
            -Description "cargo test the Android Plex client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "tidal", "--no-default-features", "--features", "android") `
            -Description "cargo test the Android Tidal client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "soundcloud", "--no-default-features", "--features", "android") `
            -Description "cargo test the Android SoundCloud client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "deezer", "--no-default-features", "--features", "android") `
            -Description "cargo test the Android Deezer client"
        Invoke-CheckedNativeCommand `
            -FilePath $cargoExe `
            -ArgumentList @("test", "--locked", "--package", "local", "--no-default-features", "--features", "android") `
            -Description "cargo test the Android local catalogue"
    }
}

Write-Host ""
Write-Host "Android host checks passed." -ForegroundColor Green
