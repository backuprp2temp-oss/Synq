#Requires -Version 5.1

<#
.SYNOPSIS
Builds the Rust Android library and assembles the debug APK.

.DESCRIPTION
The script discovers the unique Cargo package with a cdylib target, builds it
for aarch64-linux-android and x86_64-linux-android, copies the shared libraries
into android/app/src/main/jniLibs, and runs Gradle's assembleDebug task.

.PARAMETER CargoPackage
Cargo package name to build. This is only needed when the workspace contains
more than one cdylib package.

.PARAMETER Debug
Build the Rust library with Cargo's debug profile instead of release.

.PARAMETER Release
Assemble an optimized release APK (with R8 minification, resource shrinking, and stripped native symbols) instead of assembleDebug.

.PARAMETER Abi
Optional comma-separated or single ABI filter (`arm64-v8a` or `x86_64`) for faster local builds.
#>
param(
    [string] $CargoPackage = "",
    [switch] $Debug,
    [switch] $Release,
    [ValidateSet("", "arm64-v8a", "x86_64")]
    [string] $Abi = ""
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = "Stop"

. (Join-Path $PSScriptRoot "common.ps1")

Set-LocalAndroidEnvironment
$env:CARGO_TARGET_DIR = Join-Path $AndroidRepoRoot "target\android"

$androidProject = Join-Path $AndroidRepoRoot "android"
if (-not (Test-Path -LiteralPath $androidProject -PathType Container)) {
    throw "The Android Gradle project was not found at '$androidProject'. This script builds an existing app project; it does not create one."
}

$gradleProjectMarker = @(
    (Join-Path $androidProject "settings.gradle"),
    (Join-Path $androidProject "settings.gradle.kts")
) | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
if ($null -eq $gradleProjectMarker) {
    throw "No Gradle settings file was found under '$androidProject'. Check that the Android app project is complete."
}

$requiredFiles = @(
    @{ Path = (Join-Path $AndroidPaths.Jdk "bin\java.exe"); Description = "portable JDK 17" },
    @{ Path = (Join-Path $AndroidPaths.Gradle "bin\gradle.bat"); Description = "Gradle 8.10.2" },
    @{ Path = (Join-Path $AndroidPaths.AndroidSdk "platform-tools\adb.exe"); Description = "Android platform-tools" },
    @{ Path = (Join-Path $AndroidPaths.AndroidSdk "platforms\android-35\android.jar"); Description = "Android platform 35" },
    @{ Path = (Join-Path $AndroidPaths.AndroidSdk "build-tools\35.0.0\aapt2.exe"); Description = "Android build-tools 35.0.0" },
    @{ Path = (Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\source.properties"); Description = "Android NDK 27.2.12479018" },
    @{ Path = (Join-Path $AndroidPaths.LlvmMingw "bin\llvm-dlltool.exe"); Description = "LLVM-MinGW import-library tool" },
    @{ Path = (Join-Path $AndroidPaths.CargoHome "bin\cargo.exe"); Description = "Cargo" },
    @{ Path = (Join-Path $AndroidPaths.CargoHome "bin\rustc.exe"); Description = "Rust" },
    @{ Path = (Join-Path $AndroidPaths.CargoHome "config.toml"); Description = "Cargo Android linker configuration" }
)
foreach ($requiredFile in $requiredFiles) {
    if (-not (Test-Path -LiteralPath $requiredFile.Path -PathType Leaf)) {
        throw "The $($requiredFile.Description) is missing at '$($requiredFile.Path)'. Run scripts/android/setup.ps1 first."
    }
}

Write-AndroidCargoConfig
$cargoExe = Join-Path $AndroidPaths.CargoHome "bin\cargo.exe"
$metadataOutput = (& $cargoExe metadata --format-version 1 --no-deps | Out-String)
if ($LASTEXITCODE -ne 0) {
    throw "Cargo metadata failed with exit code $LASTEXITCODE."
}

try {
    $metadata = $metadataOutput | ConvertFrom-Json
}
catch {
    throw "Cargo returned metadata that could not be parsed: $($_.Exception.Message)"
}

$workspacePackages = @($metadata.packages)
$cdylibPackages = @()
foreach ($package in $workspacePackages) {
    $cdylibTargets = @($package.targets | Where-Object { @($_.kind) -contains "cdylib" })
    if ($cdylibTargets.Count -gt 0) {
        $cdylibPackages += $package
    }
}

if ([string]::IsNullOrWhiteSpace($CargoPackage)) {
    if ($cdylibPackages.Count -eq 0) {
        throw 'No Cargo package in the workspace declares a cdylib target. Set crate-type = ["cdylib"] in the Android library package, or pass -CargoPackage explicitly.'
    }
    if ($cdylibPackages.Count -gt 1) {
        $packageNames = ($cdylibPackages | ForEach-Object { $_.name }) -join ", "
        throw "The workspace has more than one cdylib package ($packageNames). Pass -CargoPackage with the Android package name."
    }
    $selectedPackage = $cdylibPackages[0]
}
else {
    $selectedPackage = $workspacePackages | Where-Object { $_.name -eq $CargoPackage } | Select-Object -First 1
    if ($null -eq $selectedPackage) {
        throw "Cargo package '$CargoPackage' is not a member of this workspace."
    }
}

$selectedTargets = @($selectedPackage.targets | Where-Object { @($_.kind) -contains "cdylib" })
if ($selectedTargets.Count -eq 0) {
    throw "Cargo package '$($selectedPackage.name)' does not declare a cdylib target."
}

$profile = if ($Debug) { "debug" } else { "release" }
if (-not $Debug -and $Release) {
    $env:CARGO_PROFILE_RELEASE_STRIP = "symbols"
}
$allAbiTargets = @(
    [PSCustomObject]@{ RustTarget = "aarch64-linux-android"; Abi = "arm64-v8a" },
    [PSCustomObject]@{ RustTarget = "x86_64-linux-android"; Abi = "x86_64" }
)
$abiTargets = if ([string]::IsNullOrWhiteSpace($Abi)) {
    $allAbiTargets
} else {
    @($allAbiTargets | Where-Object { $_.Abi -eq $Abi })
}
$jniLibsRoot = Join-Path $androidProject "app\src\main\jniLibs"

foreach ($abiTarget in $abiTargets) {
    Write-Host "Building $($selectedPackage.name) for $($abiTarget.RustTarget) ($($abiTarget.Abi))" -ForegroundColor Cyan
    $cargoArguments = @(
        "build",
        "--locked",
        "--package", $selectedPackage.name,
        "--target", $abiTarget.RustTarget,
        "--lib"
    )
    if (-not $Debug) {
        $cargoArguments += "--release"
    }
    Invoke-CheckedNativeCommand -FilePath $cargoExe -ArgumentList $cargoArguments -Description "cargo build for $($abiTarget.RustTarget)"

    $profileDirectory = Join-Path $env:CARGO_TARGET_DIR "$($abiTarget.RustTarget)\$profile"
    $abiDirectory = Join-Path $jniLibsRoot $abiTarget.Abi
    New-Item -ItemType Directory -Path $abiDirectory -Force | Out-Null

    $existingLibraries = @(Get-ChildItem -LiteralPath $abiDirectory -Filter "*.so" -File -ErrorAction SilentlyContinue)
    foreach ($existingLibrary in $existingLibraries) {
        Remove-Item -LiteralPath $existingLibrary.FullName -Force
    }

    foreach ($selectedTarget in $selectedTargets) {
        $libraryName = "lib" + ($selectedTarget.name -replace "-", "_") + ".so"
        $builtLibrary = Join-Path $profileDirectory $libraryName
        if (-not (Test-Path -LiteralPath $builtLibrary -PathType Leaf)) {
            $availableLibraries = @(Get-ChildItem -LiteralPath $profileDirectory -Filter "lib*.so" -File -ErrorAction SilentlyContinue)
            $availableNames = ($availableLibraries | ForEach-Object { $_.Name }) -join ", "
            throw "Cargo did not produce '$libraryName' for '$($abiTarget.RustTarget)'. Found: $availableNames"
        }

        $destinationLibrary = Join-Path $abiDirectory $libraryName
        Copy-Item -LiteralPath $builtLibrary -Destination $destinationLibrary -Force
        Write-Host "Copied $libraryName to $destinationLibrary" -ForegroundColor Green
    }
}

$gradleTask = if ($Release) { "assembleRelease" } else { "assembleDebug" }
$apkVariant = if ($Release) { "release" } else { "debug" }
$gradleExe = Join-Path $AndroidPaths.Gradle "bin\gradle.bat"
Invoke-CheckedNativeCommand `
    -FilePath $gradleExe `
    -ArgumentList @(
        "--project-dir", $androidProject,
        $gradleTask,
        "--no-daemon",
        "--stacktrace"
    ) `
    -Description "Gradle $gradleTask"

$apkDir = Join-Path $androidProject "app\build\outputs\apk\$apkVariant"
$apkFiles = @()
if (Test-Path -LiteralPath $apkDir -PathType Container) {
    $apkFiles = @(Get-ChildItem -LiteralPath $apkDir -Filter "*.apk" -File | Sort-Object Name)
}
if ($apkFiles.Count -eq 0) {
    throw "Gradle completed but no $apkVariant APKs were found under '$apkDir'."
}

Write-Host ""
Write-Host "Android $apkVariant APKs are ready:" -ForegroundColor Green
foreach ($apkFile in $apkFiles) {
    Write-Host ("  - {0} ({1:N1} MiB)" -f $apkFile.FullName, ($apkFile.Length / 1MB))
}
