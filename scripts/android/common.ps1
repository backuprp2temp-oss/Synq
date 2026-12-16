#Requires -Version 5.1

Set-StrictMode -Version 2.0

$AndroidRepoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot "..\.."))
$AndroidToolchainRoot = Join-Path $AndroidRepoRoot ".android-toolchain"

$AndroidPaths = [ordered]@{
    Repo             = $AndroidRepoRoot
    Toolchain        = $AndroidToolchainRoot
    Downloads        = (Join-Path $AndroidToolchainRoot "downloads")
    Temp             = (Join-Path $AndroidToolchainRoot "tmp")
    Home             = (Join-Path $AndroidToolchainRoot "home")
    Jdk              = (Join-Path $AndroidToolchainRoot "jdk\17.0.21.1+2")
    Gradle           = (Join-Path $AndroidToolchainRoot "gradle\8.10.2")
    AndroidSdk       = (Join-Path $AndroidToolchainRoot "android-sdk")
    LlvmMingw        = (Join-Path $AndroidToolchainRoot "llvm-mingw")
    CargoHome        = (Join-Path $AndroidToolchainRoot "cargo")
    RustupHome       = (Join-Path $AndroidToolchainRoot "rustup")
    GradleHome       = (Join-Path $AndroidToolchainRoot "gradle-home")
    AndroidUserHome  = (Join-Path $AndroidToolchainRoot "android-user-home")
}

$AndroidRustToolchain = "1.100.0-x86_64-pc-windows-gnu"
$AndroidNdkVersion = "27.2.12479018"
$AndroidNdkApi = 26

function Get-AndroidToolPath {
    <#
    .SYNOPSIS
    Returns a toolchain-relative path as an absolute path.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [string] $RelativePath
    )

    return Join-Path $AndroidToolchainRoot $RelativePath
}

function Assert-ToolchainPath {
    <#
    .SYNOPSIS
    Rejects paths outside the repository-local toolchain before a destructive operation.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [string] $Path
    )

    $root = [System.IO.Path]::GetFullPath($AndroidToolchainRoot).TrimEnd('\') + '\'
    $candidate = [System.IO.Path]::GetFullPath($Path)
    if (-not $candidate.StartsWith($root, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to modify a path outside the local toolchain: $candidate"
    }
}

function ConvertTo-PowerShellLiteral {
    <#
    .SYNOPSIS
    Quotes a value for use in the generated PowerShell environment file.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [AllowEmptyString()]
        [string] $Value
    )

    return "'" + $Value.Replace("'", "''") + "'"
}

function Set-LocalAndroidEnvironment {
    <#
    .SYNOPSIS
    Points all Android, Gradle, Rust, Java, and temporary paths at the repository.
    #>
    [CmdletBinding()]
    param()

    foreach ($directory in @(
        $AndroidPaths.Downloads,
        $AndroidPaths.Temp,
        $AndroidPaths.Home,
        $AndroidPaths.CargoHome,
        $AndroidPaths.RustupHome,
        $AndroidPaths.GradleHome,
        $AndroidPaths.AndroidUserHome
    )) {
        New-Item -ItemType Directory -Path $directory -Force | Out-Null
    }

    $env:JAVA_HOME = $AndroidPaths.Jdk
    $env:ANDROID_HOME = $AndroidPaths.AndroidSdk
    $env:ANDROID_SDK_ROOT = $AndroidPaths.AndroidSdk
    $env:ANDROID_NDK_HOME = Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018"
    $env:NDK_HOME = $env:ANDROID_NDK_HOME
    $env:ANDROID_USER_HOME = $AndroidPaths.AndroidUserHome
    $env:ANDROID_EMULATOR_HOME = Join-Path $AndroidPaths.AndroidUserHome "emulator"
    $env:ANDROID_AVD_HOME = Join-Path $AndroidPaths.AndroidUserHome "avd"
    $env:GRADLE_USER_HOME = $AndroidPaths.GradleHome
    $env:CARGO_HOME = $AndroidPaths.CargoHome
    $env:RUSTUP_HOME = $AndroidPaths.RustupHome
    $env:RUSTUP_TOOLCHAIN = $AndroidRustToolchain
    $env:TEMP = $AndroidPaths.Temp
    $env:TMP = $AndroidPaths.Temp
    $env:HOME = $AndroidPaths.Home
    $env:XDG_CACHE_HOME = Join-Path $AndroidPaths.Home ".cache"
    $env:XDG_CONFIG_HOME = Join-Path $AndroidPaths.Home ".config"
    $env:XDG_DATA_HOME = Join-Path $AndroidPaths.Home ".local\share"

    $localJavaOption = "-Duser.home=$($AndroidPaths.Home)"
    if ([string]::IsNullOrWhiteSpace($env:JAVA_TOOL_OPTIONS)) {
        $env:JAVA_TOOL_OPTIONS = $localJavaOption
    }
    else {
        $env:JAVA_TOOL_OPTIONS = "$localJavaOption $($env:JAVA_TOOL_OPTIONS)"
    }

    $localGradleOption = "-Duser.home=$($AndroidPaths.Home)"
    if ([string]::IsNullOrWhiteSpace($env:GRADLE_OPTS)) {
        $env:GRADLE_OPTS = $localGradleOption
    }
    else {
        $env:GRADLE_OPTS = "$localGradleOption $($env:GRADLE_OPTS)"
    }

    $pathPrefix = @(
        (Join-Path $AndroidPaths.Jdk "bin"),
        (Join-Path $AndroidPaths.CargoHome "bin"),
        (Join-Path $AndroidPaths.Gradle "bin"),
        (Join-Path $AndroidPaths.AndroidSdk "platform-tools"),
        (Join-Path $AndroidPaths.AndroidSdk "cmdline-tools\12.0\bin"),
        (Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin"),
        (Join-Path $AndroidPaths.LlvmMingw "bin"),
        (Join-Path $AndroidPaths.RustupHome "toolchains\1.100.0-x86_64-pc-windows-gnu\lib\rustlib\x86_64-pc-windows-gnu\bin\self-contained")
    )
    $currentPath = @()
    if (-not [string]::IsNullOrWhiteSpace($env:PATH)) {
        $currentPath = @($env:PATH -split ';' | Where-Object { -not [string]::IsNullOrWhiteSpace($_) })
    }
    $env:PATH = (($pathPrefix + $currentPath) | Select-Object -Unique) -join ';'
}

function Write-LocalEnvironmentFile {
    <#
    .SYNOPSIS
    Writes a dot-sourceable environment file that only changes the current shell.
    #>
    [CmdletBinding()]
    param(
        [string] $Path = (Join-Path $AndroidToolchainRoot "env.ps1")
    )

    $pathPrefix = @(
        (Join-Path $AndroidPaths.Jdk "bin"),
        (Join-Path $AndroidPaths.CargoHome "bin"),
        (Join-Path $AndroidPaths.Gradle "bin"),
        (Join-Path $AndroidPaths.AndroidSdk "platform-tools"),
        (Join-Path $AndroidPaths.AndroidSdk "cmdline-tools\12.0\bin"),
        (Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin"),
        (Join-Path $AndroidPaths.LlvmMingw "bin"),
        (Join-Path $AndroidPaths.RustupHome "toolchains\1.100.0-x86_64-pc-windows-gnu\lib\rustlib\x86_64-pc-windows-gnu\bin\self-contained")
    ) -join ';'

    $lines = @(
        "# Generated by scripts/android/setup.ps1. Dot-source this file in the current shell.",
        "`$env:JAVA_HOME = $(ConvertTo-PowerShellLiteral $AndroidPaths.Jdk)",
        "`$env:ANDROID_HOME = $(ConvertTo-PowerShellLiteral $AndroidPaths.AndroidSdk)",
        "`$env:ANDROID_SDK_ROOT = $(ConvertTo-PowerShellLiteral $AndroidPaths.AndroidSdk)",
        "`$env:ANDROID_NDK_HOME = $(ConvertTo-PowerShellLiteral (Join-Path $AndroidPaths.AndroidSdk 'ndk\27.2.12479018'))",
        "`$env:NDK_HOME = `$env:ANDROID_NDK_HOME",
        "`$env:ANDROID_USER_HOME = $(ConvertTo-PowerShellLiteral $AndroidPaths.AndroidUserHome)",
        "`$env:ANDROID_EMULATOR_HOME = $(ConvertTo-PowerShellLiteral (Join-Path $AndroidPaths.AndroidUserHome 'emulator'))",
        "`$env:ANDROID_AVD_HOME = $(ConvertTo-PowerShellLiteral (Join-Path $AndroidPaths.AndroidUserHome 'avd'))",
        "`$env:GRADLE_USER_HOME = $(ConvertTo-PowerShellLiteral $AndroidPaths.GradleHome)",
        "`$env:CARGO_HOME = $(ConvertTo-PowerShellLiteral $AndroidPaths.CargoHome)",
        "`$env:RUSTUP_HOME = $(ConvertTo-PowerShellLiteral $AndroidPaths.RustupHome)",
        "`$env:RUSTUP_TOOLCHAIN = $(ConvertTo-PowerShellLiteral $AndroidRustToolchain)",
        "`$env:TEMP = $(ConvertTo-PowerShellLiteral $AndroidPaths.Temp)",
        "`$env:TMP = `$env:TEMP",
        "`$env:HOME = $(ConvertTo-PowerShellLiteral $AndroidPaths.Home)",
        "`$env:XDG_CACHE_HOME = $(ConvertTo-PowerShellLiteral (Join-Path $AndroidPaths.Home '.cache'))",
        "`$env:XDG_CONFIG_HOME = $(ConvertTo-PowerShellLiteral (Join-Path $AndroidPaths.Home '.config'))",
        "`$env:XDG_DATA_HOME = $(ConvertTo-PowerShellLiteral (Join-Path $AndroidPaths.Home '.local\share'))",
        "`$env:JAVA_TOOL_OPTIONS = $(ConvertTo-PowerShellLiteral "-Duser.home=$($AndroidPaths.Home)")",
        "`$env:GRADLE_OPTS = $(ConvertTo-PowerShellLiteral "-Duser.home=$($AndroidPaths.Home)")",
        "`$env:PATH = $(ConvertTo-PowerShellLiteral "$pathPrefix;") + `$env:PATH"
    )

    $utf8WithBom = New-Object System.Text.UTF8Encoding($true)
    [System.IO.File]::WriteAllLines($Path, $lines, $utf8WithBom)
}

function Get-PythonCommand {
    <#
    .SYNOPSIS
    Finds the Python interpreter the repository's own scripts run under.
    #>
    [CmdletBinding()]
    param()

    foreach ($candidate in @("python3", "python")) {
        $command = Get-Command $candidate -ErrorAction SilentlyContinue
        if ($null -eq $command -or $command.CommandType -ne "Application") {
            continue
        }
        # The Windows execution aliases are stubs that fail when they run, so the
        # interpreter is asked for its version before it is used.
        $previousErrorAction = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        try {
            & $command.Source "--version" 2>$null | Out-Null
            $exitCode = $LASTEXITCODE
        }
        finally {
            $ErrorActionPreference = $previousErrorAction
        }
        if ($exitCode -eq 0) {
            return $command
        }
    }
    throw "Python 3 is required to generate the Android string resources but was not found on PATH."
}

function Invoke-CheckedNativeCommand {
    <#
    .SYNOPSIS
    Runs a native executable and turns a non-zero exit code into an actionable error.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [string] $FilePath,
        [string[]] $ArgumentList = @(),
        [Parameter(Mandatory = $true)]
        [string] $Description
    )

    if (-not (Test-Path -LiteralPath $FilePath -PathType Leaf)) {
        throw "$Description is unavailable because '$FilePath' does not exist. Run scripts/android/setup.ps1 first."
    }

    Write-Host "> $Description" -ForegroundColor Cyan
    $previousErrorAction = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $commandOutput = @(& $FilePath @ArgumentList 2>&1)
        $exitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $previousErrorAction
    }
    foreach ($outputLine in $commandOutput) {
        Write-Host $outputLine
    }
    if ($exitCode -ne 0) {
        throw "$Description failed with exit code $exitCode."
    }
}

function Get-HttpText {
    <#
    .SYNOPSIS
    Fetches a small text resource over HTTPS for checksum and release metadata.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [string] $Url
    )

    $uri = $null
    if (-not [System.Uri]::TryCreate($Url, [System.UriKind]::Absolute, [ref]$uri) -or $uri.Scheme -ne "https") {
        throw "Refusing to fetch a non-HTTPS URL: $Url"
    }

    [System.Net.ServicePointManager]::SecurityProtocol = `
        [System.Net.ServicePointManager]::SecurityProtocol -bor `
        [System.Net.SecurityProtocolType]::Tls12

    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri $Url
        if ($response.Content -is [byte[]]) {
            return [System.Text.Encoding]::UTF8.GetString($response.Content)
        }
        return [string]$response.Content
    }
    catch {
        throw "Could not download '$Url': $($_.Exception.Message)"
    }
}

function Assert-FileChecksum {
    <#
    .SYNOPSIS
    Verifies a file against an expected hexadecimal checksum.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [string] $Path,
        [Parameter(Mandatory = $true)]
        [string] $ExpectedChecksum,
        [Parameter(Mandatory = $true)]
        [ValidateSet("SHA1", "SHA256")]
        [string] $Algorithm
    )

    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw "Cannot verify '$Path' because the file does not exist."
    }

    $actualChecksum = (Get-FileHash -LiteralPath $Path -Algorithm $Algorithm).Hash
    if (-not $actualChecksum.Equals($ExpectedChecksum, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Checksum mismatch for '$Path'. Expected $Algorithm $ExpectedChecksum, got $actualChecksum."
    }
}

function Invoke-CheckedDownload {
    <#
    .SYNOPSIS
    Downloads a file into the local toolchain and verifies its official checksum.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [string] $Url,
        [Parameter(Mandatory = $true)]
        [string] $Destination,
        [Parameter(Mandatory = $true)]
        [string] $ExpectedChecksum,
        [Parameter(Mandatory = $true)]
        [ValidateSet("SHA1", "SHA256")]
        [string] $Algorithm
    )

    Assert-ToolchainPath $Destination
    $uri = $null
    if (-not [System.Uri]::TryCreate($Url, [System.UriKind]::Absolute, [ref]$uri) -or $uri.Scheme -ne "https") {
        throw "Refusing to download a non-HTTPS URL: $Url"
    }

    if (Test-Path -LiteralPath $Destination -PathType Leaf) {
        try {
            Assert-FileChecksum -Path $Destination -ExpectedChecksum $ExpectedChecksum -Algorithm $Algorithm
            Write-Host "Using verified download: $Destination" -ForegroundColor DarkGray
            return
        }
        catch {
            $corruptPath = "$Destination.corrupt-$([DateTime]::UtcNow.ToString('yyyyMMddHHmmss'))"
            Move-Item -LiteralPath $Destination -Destination $corruptPath
            throw "The existing archive has the wrong checksum. It was moved to '$corruptPath'. Run setup again to download a fresh copy."
        }
    }

    Add-Type -AssemblyName System.Net.Http
    $handler = New-Object System.Net.Http.HttpClientHandler
    $handler.AllowAutoRedirect = $false
    $client = New-Object System.Net.Http.HttpClient($handler)
    $client.Timeout = [TimeSpan]::FromMinutes(60)

    $partPath = "$Destination.part"
    Assert-ToolchainPath $partPath
    if (Test-Path -LiteralPath $partPath) {
        Remove-Item -LiteralPath $partPath -Force
    }

    try {
        Write-Host "Downloading $Url" -ForegroundColor Cyan
        $currentUri = [System.Uri]$Url
        $response = $null
        for ($redirectCount = 0; $redirectCount -lt 10; $redirectCount++) {
            $response = $client.GetAsync(
                $currentUri,
                [System.Net.Http.HttpCompletionOption]::ResponseHeadersRead
            ).GetAwaiter().GetResult()

            $statusCode = [int]$response.StatusCode
            if ($statusCode -in @(301, 302, 303, 307, 308)) {
                $location = $response.Headers.Location
                $response.Dispose()
                $response = $null
                if ($null -eq $location) {
                    throw "The server at '$currentUri' returned a redirect without a location."
                }
                $currentUri = New-Object System.Uri($currentUri, $location)
                if ($currentUri.Scheme -ne "https") {
                    throw "Refusing a non-HTTPS redirect to '$currentUri'."
                }
                continue
            }

            if (-not $response.IsSuccessStatusCode) {
                throw "Download failed with HTTP $([int]$response.StatusCode) from '$currentUri'."
            }
            break
        }

        if ($null -eq $response) {
            throw "Download failed after too many redirects from '$Url'."
        }

        $inputStream = $response.Content.ReadAsStreamAsync().GetAwaiter().GetResult()
        $outputStream = [System.IO.File]::Open(
            $partPath,
            [System.IO.FileMode]::CreateNew,
            [System.IO.FileAccess]::Write,
            [System.IO.FileShare]::None
        )
        try {
            $inputStream.CopyTo($outputStream)
        }
        finally {
            $outputStream.Dispose()
            $inputStream.Dispose()
        }
        $response.Dispose()
        $response = $null

        Move-Item -LiteralPath $partPath -Destination $Destination
        try {
            Assert-FileChecksum -Path $Destination -ExpectedChecksum $ExpectedChecksum -Algorithm $Algorithm
        }
        catch {
            $corruptPath = "$Destination.corrupt-$([DateTime]::UtcNow.ToString('yyyyMMddHHmmss'))"
            Move-Item -LiteralPath $Destination -Destination $corruptPath
            throw "The downloaded archive failed checksum verification and was moved to '$corruptPath'."
        }
    }
    catch {
        if (Test-Path -LiteralPath $partPath) {
            Remove-Item -LiteralPath $partPath -Force
        }
        throw
    }
    finally {
        if ($null -ne $response) {
            $response.Dispose()
        }
        $client.Dispose()
        $handler.Dispose()
    }
}

function Install-LocalArchive {
    <#
    .SYNOPSIS
    Extracts a verified archive into a specific toolchain directory.
    #>
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]
        [string] $ArchivePath,
        [Parameter(Mandatory = $true)]
        [string] $Destination,
        [Parameter(Mandatory = $true)]
        [string] $Marker,
        [string] $ExpectedRoot = ""
    )

    Assert-ToolchainPath $Destination
    $markerPath = Join-Path $Destination $Marker
    if (Test-Path -LiteralPath $Destination) {
        if (Test-Path -LiteralPath $markerPath -PathType Leaf) {
            Write-Host "Already installed: $Destination" -ForegroundColor DarkGray
            return
        }
        throw "The local installation '$Destination' is incomplete because '$markerPath' is missing. Remove that directory and rerun setup."
    }

    if (-not (Test-Path -LiteralPath $ArchivePath -PathType Leaf)) {
        throw "Cannot install '$ArchivePath' because it does not exist."
    }

    $stagingPath = Join-Path $AndroidPaths.Temp ("extract-" + [Guid]::NewGuid().ToString("N"))
    Assert-ToolchainPath $stagingPath
    New-Item -ItemType Directory -Path $stagingPath -Force | Out-Null

    try {
        Write-Host "Extracting $([System.IO.Path]::GetFileName($ArchivePath))" -ForegroundColor Cyan
        Expand-Archive -LiteralPath $ArchivePath -DestinationPath $stagingPath

        $sourceRoot = $null
        if (-not [string]::IsNullOrWhiteSpace($ExpectedRoot)) {
            $expectedPath = Join-Path $stagingPath $ExpectedRoot
            if (Test-Path -LiteralPath (Join-Path $expectedPath $Marker) -PathType Leaf) {
                $sourceRoot = $expectedPath
            }
        }

        if ($null -eq $sourceRoot) {
            $candidateDirectories = Get-ChildItem -LiteralPath $stagingPath -Directory -Recurse |
                Sort-Object { $_.FullName.Length }
            foreach ($candidateDirectory in $candidateDirectories) {
                if (Test-Path -LiteralPath (Join-Path $candidateDirectory.FullName $Marker) -PathType Leaf) {
                    $sourceRoot = $candidateDirectory.FullName
                    break
                }
            }
        }

        if ($null -eq $sourceRoot) {
            throw "The archive is readable but does not contain the expected '$Marker' entry."
        }

        New-Item -ItemType Directory -Path (Split-Path -Parent $Destination) -Force | Out-Null
        Move-Item -LiteralPath $sourceRoot -Destination $Destination
        Write-Host "Installed: $Destination" -ForegroundColor Green
    }
    catch {
        throw "Could not install '$ArchivePath': $($_.Exception.Message)"
    }
    finally {
        if (Test-Path -LiteralPath $stagingPath) {
            Remove-Item -LiteralPath $stagingPath -Recurse -Force
        }
    }
}

function Write-AndroidCargoConfig {
    <#
    .SYNOPSIS
    Writes Cargo's repo-local Android linker configuration into the local CARGO_HOME.
    #>
    [CmdletBinding()]
    param()

    $ndkBin = Join-Path $AndroidPaths.AndroidSdk "ndk\27.2.12479018\toolchains\llvm\prebuilt\windows-x86_64\bin"
    $armLinker = Join-Path $ndkBin "aarch64-linux-android26-clang.cmd"
    $armCxx = Join-Path $ndkBin "aarch64-linux-android26-clang++.cmd"
    $x86Linker = Join-Path $ndkBin "x86_64-linux-android26-clang.cmd"
    $x86Cxx = Join-Path $ndkBin "x86_64-linux-android26-clang++.cmd"
    $armArchiver = Join-Path $ndkBin "llvm-ar.exe"
    $x86Archiver = Join-Path $ndkBin "llvm-ar.exe"
    $hostDllTool = Join-Path $AndroidPaths.LlvmMingw "bin\llvm-dlltool.exe"
    $hostLinker = Join-Path $AndroidPaths.RustupHome "toolchains\1.100.0-x86_64-pc-windows-gnu\lib\rustlib\x86_64-pc-windows-gnu\bin\rust-lld.exe"

    foreach ($requiredFile in @($armLinker, $armCxx, $x86Linker, $x86Cxx, $armArchiver, $x86Archiver, $hostDllTool, $hostLinker)) {
        if (-not (Test-Path -LiteralPath $requiredFile -PathType Leaf)) {
            throw "The Android build tool '$requiredFile' is missing. Run setup without -SkipAndroidSdk."
        }
    }

    $armLinkerToml = $armLinker.Replace('\', '/').Replace('"', '\"')
    $armCxxToml = $armCxx.Replace('\', '/').Replace('"', '\"')
    $x86LinkerToml = $x86Linker.Replace('\', '/').Replace('"', '\"')
    $x86CxxToml = $x86Cxx.Replace('\', '/').Replace('"', '\"')
    $armArchiverToml = $armArchiver.Replace('\', '/').Replace('"', '\"')
    $x86ArchiverToml = $x86Archiver.Replace('\', '/').Replace('"', '\"')
    $hostDllToolToml = $hostDllTool.Replace('\', '/').Replace('"', '\"')
    $hostLinkerToml = $hostLinker.Replace('\', '/').Replace('"', '\"')
    $cargoConfig = @"
[env]
CC_aarch64_linux_android = { value = "$armLinkerToml", force = true }
CXX_aarch64_linux_android = { value = "$armCxxToml", force = true }
AR_aarch64_linux_android = { value = "$armArchiverToml", force = true }
RANLIB_aarch64_linux_android = { value = "$armArchiverToml", force = true }
CC_x86_64_linux_android = { value = "$x86LinkerToml", force = true }
CXX_x86_64_linux_android = { value = "$x86CxxToml", force = true }
AR_x86_64_linux_android = { value = "$x86ArchiverToml", force = true }
RANLIB_x86_64_linux_android = { value = "$x86ArchiverToml", force = true }

[target.aarch64-linux-android]
linker = "$armLinkerToml"

[target.x86_64-linux-android]
linker = "$x86LinkerToml"

[target.x86_64-pc-windows-gnu]
linker = "$hostLinkerToml"
rustflags = ["-C", "linker-flavor=ld.lld", "-C", "dlltool=$hostDllToolToml"]
"@

    New-Item -ItemType Directory -Path $AndroidPaths.CargoHome -Force | Out-Null
    $configPath = Join-Path $AndroidPaths.CargoHome "config.toml"
    $utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($configPath, $cargoConfig, $utf8WithoutBom)
    Write-Host "Wrote Cargo Android linkers: $configPath" -ForegroundColor Green
}
