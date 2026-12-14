#Requires -Version 5.1

<#
.SYNOPSIS
Installs a repository-local Windows toolchain for the Android build.

.DESCRIPTION
All downloaded archives, tools, SDK packages, caches, Cargo home, rustup home,
and temporary files are placed under .android-toolchain in this repository.
The script does not install anything globally and does not require administrator
rights.

.PARAMETER SkipRust
Skips the Rust 1.100.0 toolchain and Android target installation.

.PARAMETER SkipAndroidSdk
Skips the Android SDK, platform-tools, platform 35, build-tools, and NDK.
#>
[CmdletBinding()]
param(
    [switch] $SkipRust,
    [switch] $SkipAndroidSdk
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = "Stop"

. (Join-Path $PSScriptRoot "common.ps1")

if ($PSVersionTable.PSVersion -lt [Version]"5.1") {
    throw "Windows PowerShell 5.1 or newer is required; found $($PSVersionTable.PSVersion)."
}
if ($env:OS -ne "Windows_NT") {
    throw "This bootstrap supports Windows only. Use a Windows x64 host for the Android build."
}
if (-not [System.Environment]::Is64BitOperatingSystem) {
    throw "A 64-bit Windows host is required for the Android emulator and Gradle tooling."
}

Set-LocalAndroidEnvironment

$jdkVersion = "17.0.21.1+2"
$jdkChecksum = "eafba0944f777abdc74d5aad16049c9b5a1275b6ce99e2939ba9f7f3e6f08c87"
$gradleVersion = "8.10.2"
$gradleChecksum = "31c55713e40233a8303827ceb42ca48a47267a0ad4bab9177123121e71524c26"
$rustVersion = "1.100.0"
$rustToolchain = $AndroidRustToolchain
$rustupChecksum = "38027d51d69a5d05493627a0634dbea52d6cd793c8f072d2373d3f4163eec7db"
$llvmMingwVersion = "20261202"
$llvmMingwArchiveName = "llvm-mingw-$llvmMingwVersion-ucrt-x86_64.zip"
$llvmMingwChecksum = "89853ceeae5863c9e69b13576d0da910b586aff5b250a3a4c2951cd71b497158"

Write-Host "Repository-local Android toolchain: $AndroidToolchainRoot" -ForegroundColor Green

$jdkMarker = Join-Path $AndroidPaths.Jdk "bin\java.exe"
if (-not (Test-Path -LiteralPath $jdkMarker -PathType Leaf)) {
    $adoptiumMetadataUrl = "https://api.adoptium.net/v3/assets/version/17.0.21.1%2B2?architecture=x64&heap_size=normal&image_type=jdk&jvm_impl=hotspot&os=windows&vendor=eclipse"
    $adoptiumMetadataText = Get-HttpText -Url $adoptiumMetadataUrl
    try {
        $adoptiumMetadata = @($adoptiumMetadataText | ConvertFrom-Json)
    }
    catch {
        throw "Adoptium returned invalid release metadata: $($_.Exception.Message)"
    }
    if ($adoptiumMetadata.Count -ne 1) {
        throw "Adoptium returned $($adoptiumMetadata.Count) releases for JDK 17.0.21.1+2; expected exactly one."
    }

    $adoptiumPackage = $adoptiumMetadata[0].binaries[0].package
    if (-not $adoptiumPackage.checksum.Equals($jdkChecksum, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Adoptium reports JDK checksum '$($adoptiumPackage.checksum)', but the pinned checksum is '$jdkChecksum'. Refusing an unexpected binary."
    }
    if ($adoptiumPackage.name -ne "OpenJDK17U-jdk_x64_windows_hotspot_17.0.21.1_2.zip") {
        throw "Adoptium returned an unexpected Windows archive '$($adoptiumPackage.name)'."
    }

    $metadataPath = Join-Path $AndroidPaths.Downloads "adoptium-jdk-$jdkVersion.json"
    $utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($metadataPath, $adoptiumMetadataText, $utf8WithoutBom)

    $jdkArchive = Join-Path $AndroidPaths.Downloads $adoptiumPackage.name
    $jdkDownloadUrl = "https://api.adoptium.net/v3/binary/version/jdk-17.0.21.1%2B2/windows/x64/jdk/hotspot/normal/eclipse"
    Invoke-CheckedDownload -Url $jdkDownloadUrl -Destination $jdkArchive -ExpectedChecksum $jdkChecksum -Algorithm "SHA256"
    Install-LocalArchive -ArchivePath $jdkArchive -Destination $AndroidPaths.Jdk -Marker "bin\java.exe" -ExpectedRoot "jdk-17.0.21.1+2"
}
else {
    Write-Host "Already installed: $($AndroidPaths.Jdk)" -ForegroundColor DarkGray
}

$gradleMarker = Join-Path $AndroidPaths.Gradle "bin\gradle.bat"
if (-not (Test-Path -LiteralPath $gradleMarker -PathType Leaf)) {
    $gradleChecksumUrl = "https://services.gradle.org/distributions/gradle-$gradleVersion-bin.zip.sha256"
    $gradleChecksumText = (Get-HttpText -Url $gradleChecksumUrl).Trim()
    if (-not $gradleChecksumText.Equals($gradleChecksum, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Gradle's official checksum file reports '$gradleChecksumText', but the pinned checksum is '$gradleChecksum'. Refusing the download."
    }
    $gradleChecksumPath = Join-Path $AndroidPaths.Downloads "gradle-$gradleVersion-bin.zip.sha256"
    [System.IO.File]::WriteAllText($gradleChecksumPath, "$gradleChecksumText`n", $utf8WithoutBom)

    $gradleArchive = Join-Path $AndroidPaths.Downloads "gradle-$gradleVersion-bin.zip"
    Invoke-CheckedDownload `
        -Url "https://services.gradle.org/distributions/gradle-$gradleVersion-bin.zip" `
        -Destination $gradleArchive `
        -ExpectedChecksum $gradleChecksum `
        -Algorithm "SHA256"
    Install-LocalArchive `
        -ArchivePath $gradleArchive `
        -Destination $AndroidPaths.Gradle `
        -Marker "bin\gradle.bat" `
        -ExpectedRoot "gradle-$gradleVersion"
}
else {
    Write-Host "Already installed: $($AndroidPaths.Gradle)" -ForegroundColor DarkGray
}

if (-not $SkipAndroidSdk) {
    $androidPackages = @(
        [PSCustomObject]@{
            Name = "Android command-line tools 12.0"
            FileName = "commandlinetools-win-11076708_latest.zip"
            Checksum = "3d2917302740f476999a091bc5558837c7a863c5"
            Destination = (Join-Path $AndroidPaths.AndroidSdk "cmdline-tools\12.0")
            Marker = "bin\sdkmanager.bat"
            ExpectedRoot = "cmdline-tools"
        },
        [PSCustomObject]@{
            Name = "Android platform-tools 37.0.4"
            FileName = "platform-tools_r37.0.4-win.zip"
            Checksum = "1f41bf0a29e264e62226a9800c7e5b7c0f2b39e8"
            Destination = (Join-Path $AndroidPaths.AndroidSdk "platform-tools")
            Marker = "adb.exe"
            ExpectedRoot = "platform-tools"
        },
        [PSCustomObject]@{
            Name = "Android platform 35 revision 2"
            FileName = "platform-35_r02.zip"
            Checksum = "0bb560a90a7a2cbd0dd8348224d518b638fe7949"
            Destination = (Join-Path $AndroidPaths.AndroidSdk "platforms\android-35")
            Marker = "android.jar"
            ExpectedRoot = "android-15"
        },
        [PSCustomObject]@{
            Name = "Android build-tools 35.0.0"
            FileName = "build-tools_r35_windows.zip"
            Checksum = "af059bb67cf7786f45ee0db85e2d24985df1b4b6"
            Destination = (Join-Path $AndroidPaths.AndroidSdk "build-tools\35.0.0")
            Marker = "aapt2.exe"
            ExpectedRoot = "android-15"
        },
        [PSCustomObject]@{
            Name = "Android NDK 27.2.12479018 (r27c)"
            FileName = "android-ndk-r27c-windows.zip"
            Checksum = "ac5f7762764b1f15341094e148ad4f847d050c38"
            Destination = (Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018")
            Marker = "toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android21-clang.cmd"
            ExpectedRoot = "android-ndk-r27c"
        }
    )

    foreach ($package in $androidPackages) {
        $packageMarker = Join-Path $package.Destination $package.Marker
        if (Test-Path -LiteralPath $packageMarker -PathType Leaf) {
            Write-Host "Already installed: $($package.Name)" -ForegroundColor DarkGray
            continue
        }

        $archivePath = Join-Path $AndroidPaths.Downloads $package.FileName
        Invoke-CheckedDownload `
            -Url "https://dl.google.com/android/repository/$($package.FileName)" `
            -Destination $archivePath `
            -ExpectedChecksum $package.Checksum `
            -Algorithm "SHA1"
        Install-LocalArchive `
            -ArchivePath $archivePath `
            -Destination $package.Destination `
            -Marker $package.Marker `
            -ExpectedRoot $package.ExpectedRoot
    }
}
else {
    Write-Warning "Android SDK packages were skipped. The build will not work until setup is rerun without -SkipAndroidSdk."
}

if (-not $SkipRust) {
    $llvmMingwArchive = Join-Path $AndroidPaths.Downloads $llvmMingwArchiveName
    Invoke-CheckedDownload `
        -Url "https://github.com/mstorsjo/llvm-mingw/releases/download/$llvmMingwVersion/$llvmMingwArchiveName" `
        -Destination $llvmMingwArchive `
        -ExpectedChecksum $llvmMingwChecksum `
        -Algorithm "SHA256"
    $llvmMingwMarker = Join-Path $AndroidPaths.LlvmMingw "bin\llvm-dlltool.exe"
    if (-not (Test-Path -LiteralPath $llvmMingwMarker -PathType Leaf)) {
        Install-LocalArchive `
            -ArchivePath $llvmMingwArchive `
            -Destination $AndroidPaths.LlvmMingw `
            -Marker "bin\llvm-dlltool.exe" `
            -ExpectedRoot "llvm-mingw-$llvmMingwVersion-ucrt-x86_64"
    }
    else {
        Write-Host "Already installed: $($AndroidPaths.LlvmMingw)" -ForegroundColor DarkGray
    }

    $rustupInitUrl = "https://static.rust-lang.org/rustup/dist/x86_64-pc-windows-msvc/rustup-init.exe"
    $rustupChecksumUrl = "$rustupInitUrl.sha256"
    $rustupChecksumText = (Get-HttpText -Url $rustupChecksumUrl).Trim()
    if (-not $rustupChecksumText.Equals($rustupChecksum, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Rustup's official checksum file reports '$rustupChecksumText', but the pinned checksum is '$rustupChecksum'. Refusing the download."
    }
    $rustupChecksumPath = Join-Path $AndroidPaths.Downloads "rustup-init.exe.sha256"
    [System.IO.File]::WriteAllText($rustupChecksumPath, "$rustupChecksumText`n", $utf8WithoutBom)

    $rustupInit = Join-Path $AndroidPaths.Downloads "rustup-init.exe"
    Invoke-CheckedDownload -Url $rustupInitUrl -Destination $rustupInit -ExpectedChecksum $rustupChecksum -Algorithm "SHA256"

    $rustupExe = Join-Path $AndroidPaths.CargoHome "bin\rustup.exe"
    if (-not (Test-Path -LiteralPath $rustupExe -PathType Leaf)) {
        Invoke-CheckedNativeCommand `
            -FilePath $rustupInit `
            -ArgumentList @("-y", "--no-modify-path", "--default-toolchain", "none", "--profile", "minimal") `
            -Description "install rustup into the local Cargo home"
    }

    Invoke-CheckedNativeCommand `
        -FilePath $rustupExe `
        -ArgumentList @("set", "profile", "minimal") `
        -Description "configure the local rustup profile"
    Invoke-CheckedNativeCommand `
        -FilePath $rustupExe `
        -ArgumentList @(
            "toolchain", "install", $rustToolchain, "--profile", "minimal",
            "--component", "rustfmt",
            "--component", "clippy",
            "--component", "rust-analyzer",
            "--component", "rust-src"
        ) `
        -Description "install Rust $rustVersion and the repository toolchain components"
    Invoke-CheckedNativeCommand `
        -FilePath $rustupExe `
        -ArgumentList @(
            "target", "add", "--toolchain", $rustToolchain,
            "aarch64-linux-android", "x86_64-linux-android"
        ) `
        -Description "install the Android Rust targets"
    Invoke-CheckedNativeCommand `
        -FilePath $rustupExe `
        -ArgumentList @("default", $rustToolchain) `
        -Description "select Rust $rustToolchain as the local default"
}
else {
    Write-Warning "Rust was skipped. The Android build will not work until setup is rerun without -SkipRust."
}

$ndkLinker = Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android26-clang.cmd"
$rustLinker = Join-Path $AndroidPaths.RustupHome "toolchains\1.100.0-x86_64-pc-windows-gnu\lib\rustlib\x86_64-pc-windows-gnu\bin\rust-lld.exe"
$hostDllTool = Join-Path $AndroidPaths.LlvmMingw "bin\llvm-dlltool.exe"
if (
    (Test-Path -LiteralPath $ndkLinker -PathType Leaf) -and
    (Test-Path -LiteralPath $rustLinker -PathType Leaf) -and
    (Test-Path -LiteralPath $hostDllTool -PathType Leaf)
) {
    Write-AndroidCargoConfig
}
else {
    Write-Warning "Cargo's Android linker configuration was not written because the local NDK, Rust GNU toolchain, or LLVM-MinGW is missing."
}

$envFile = Join-Path $AndroidToolchainRoot "env.ps1"
Write-LocalEnvironmentFile -Path $envFile

Write-Host ""
Write-Host "Android toolchain setup is complete." -ForegroundColor Green
Write-Host "Environment file: $envFile"
Write-Host "Load it in this shell with: . $envFile"
Write-Host "All project-specific tools and caches remain under: $AndroidToolchainRoot"
