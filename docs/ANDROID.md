# Android development

Sonora's Android port is a hybrid application. The Gradle application owns the
Android activity, UI, and platform integration. A Rust `cdylib` owns the
portable Sonora domain and provider logic, and Android loads that library
through JNI. The desktop GPUI UI is not part of the Android library.

The JNI initialization call receives Android's application `Context`. Sonora uses
it to initialize `rustls-platform-verifier` before any native HTTP request, so
TLS certificates are checked by Android's own trust store on API 26 and newer.

The repository-local scripts in `scripts/android/` provide a reproducible
Windows bootstrap, cross-ABI Rust build, and host checks. They do not create
an Android application or a Rust library; the app project and the workspace
`cdylib` package must already exist.

## Architecture and ABI layout

The build has three stages:

1. Cargo builds the selected workspace `cdylib` for
   `aarch64-linux-android` and `x86_64-linux-android`.
2. The resulting shared libraries are copied into
   `android/app/src/main/jniLibs/<abi>/`.
3. Gradle's `assembleDebug` task packages those libraries into the APK.

The supported mapping is:

| Rust target | Android ABI | APK directory |
| --- | --- | --- |
| `aarch64-linux-android` | `arm64-v8a` | `jniLibs/arm64-v8a` |
| `x86_64-linux-android` | `x86_64` | `jniLibs/x86_64` |

The NDK's API-26 Clang wrappers are used as the Rust linkers. This matches
the app's Android 8.0 minimum. There is no `armeabi-v7a` or 32-bit `x86`
build.

The build script finds the sole workspace package with a Cargo `cdylib` target.
If the workspace later contains more than one such package, select one with
`-CargoPackage <name>`.

## Prerequisites

Use a 64-bit Windows 10 or Windows 11 host with:

- Windows PowerShell 5.1 or newer;
- Git for Windows, because the Cargo workspace has Git dependencies;
- about 12 GiB of free space for the archives, extracted NDK, SDK, Rust
  toolchain, Gradle distribution, and caches;
- HTTPS access to Adoptium, Google, Gradle Services, Rust, and the GitHub
  release CDNs used by those projects for official redirects.

The bootstrap never requests elevation and never installs anything into the
user's global home. The Windows host linker and import-library tool are part
of the repository-local toolchain, so Visual Studio is not required.

## Repository-local toolchain

`setup.ps1` installs the following pinned versions under
`.android-toolchain/`:

| Component | Version | Source |
| --- | --- | --- |
| Eclipse Temurin JDK | 17.0.21.1+2 | Adoptium API |
| Android command-line tools | 12.0 | `dl.google.com` |
| Android platform-tools | 37.0.4 | `dl.google.com` |
| Android platform | 35 revision 2 | `dl.google.com` |
| Android build-tools | 35.0.0 | `dl.google.com` |
| Android NDK | 27.2.12479018 (r27c) | `dl.google.com` |
| Gradle | 8.10.2 | Gradle Services |
| LLVM-MinGW | 20261202 UCRT x86_64 | GitHub release |
| Rust | 1.100.0 GNU host | `static.rust-lang.org` |
| Rust Android targets | `aarch64-linux-android`, `x86_64-linux-android` | `static.rust-lang.org` |

The resulting layout is:

```text
.android-toolchain/
├── android-sdk/       # SDK, platform-tools, platform 35, build-tools, NDK
├── cargo/             # CARGO_HOME, Cargo registry/git caches, generated config
├── downloads/         # all downloaded archives and checksum metadata
├── gradle/            # Gradle 8.10.2 distribution
├── gradle-home/       # GRADLE_USER_HOME and all Gradle caches
├── home/              # HOME and XDG cache/config/data roots
├── jdk/               # portable JDK 17
├── llvm-mingw/        # Windows host linker and import-library tool
├── rustup/            # RUSTUP_HOME and Rust toolchains
├── tmp/               # TEMP and TMP
└── env.ps1            # generated environment file
```

The NDK linkers are recorded in
`.android-toolchain/cargo/config.toml`, which is loaded because
`CARGO_HOME` points at that directory.

`ytmusic` uses `rquickjs-sys` to run YouTube's JavaScript player solver.
Version 0.12.2 does not ship Android binding files, so Sonora keeps a small
patched copy in `third_party/rquickjs-sys/`. The two added 64-bit Android
binding files are copies of the upstream GNU/Linux binding because Android's
LP64 C ABI has the same declarations and layouts. This avoids requiring a
separate `libclang` installation just to cross-compile the APK.

### Checksums

Every downloaded archive is verified before extraction:

- Adoptium's release metadata supplies the pinned JDK SHA-256 checksum;
- the LLVM-MinGW release archive is checked against its pinned SHA-256 digest;
- Gradle's official `.sha256` file and Rustup's official `.sha256` file are
  downloaded and compared with pinned SHA-256 values;
- the Android archives use the SHA-1 checksums published in Google's Android
  SDK repository metadata;
- rustup verifies the component manifests and hashes for the Rust toolchain
  and targets.

A corrupt existing archive is moved to a sibling `.corrupt-<timestamp>` file
and setup stops. It is never extracted or used.

## Setup

From the repository root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\setup.ps1
```

Setup is idempotent: already verified tools are reused. An incomplete local
installation stops with a message instead of being silently overwritten.

The useful partial-install switches are:

```powershell
# Install JDK, Gradle, and Rust, but not Android SDK packages.
.\scripts\android\setup.ps1 -SkipAndroidSdk

# Install JDK, Gradle, and Android SDK, but not Rust.
.\scripts\android\setup.ps1 -SkipRust
```

A partial installation is not sufficient for `build.ps1`; rerun setup without
the corresponding switch before building.

To load the local environment into the current PowerShell session:

```powershell
. .\.android-toolchain\env.ps1
```

The environment file changes only the current process and does not edit the
Windows user or system environment. It sets `JAVA_HOME`, `ANDROID_HOME`,
`ANDROID_SDK_ROOT`, `ANDROID_NDK_HOME`, `GRADLE_USER_HOME`, `CARGO_HOME`,
`RUSTUP_HOME`, `RUSTUP_TOOLCHAIN`, `ANDROID_USER_HOME`, `HOME`, XDG roots,
`TEMP`, and `TMP` to
repository-local paths, then prepends the relevant `bin` directories to
`PATH`.

## Build

Build the Rust release libraries and the debug APK with:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\build.ps1
```

The script performs these checks before compiling:

- the `android/` Gradle project exists and has a settings file;
- the local JDK, Gradle, SDK, NDK, Rust tools, and Cargo linker configuration
  exist;
- the selected Cargo package has a `cdylib` target.

Cargo uses `--locked` and writes under the repository's `target/` directory.
The default Cargo profile is `release`, so the debug APK contains release Rust
libraries. Use `-Debug` for a Cargo debug build:

```powershell
.\scripts\android\build.ps1 -Debug
```

If there is more than one `cdylib` package, select the Android library
explicitly:

```powershell
.\scripts\android\build.ps1 -CargoPackage <cargo-package-name>
```

Gradle runs from the repository-local 8.10.2 distribution with
`GRADLE_USER_HOME` and temporary files inside `.android-toolchain/`. The
Android Gradle Plugin may still download its declared plugin and dependency
artifacts into that local Gradle cache from the repositories configured by the
Android project.

### APK

The debug APK is written to:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

It is a local development artifact and is not signed for store distribution.
Use the Android project's own release-signing process for a distributable
build. The debug APK is signed with Android's local debug key and can be
installed on an API 26 or newer device with:

```powershell
.\.android-toolchain\android-sdk\platform-tools\adb.exe install -r android\app\build\outputs\apk\debug\app-debug.apk
```

## Release prereleases

The `.github/workflows/android.yml` workflow builds both ABIs, runs the API 26
instrumentation suite, and publishes a prerelease when an `android-v*` tag is
pushed:

```powershell
git tag -a android-v0.2.0 -m "android-v0.2.0" <commit>
git push fork android-v0.2.0
```

The release job publishes `sonora-android-<version>-debug.apk` together with a
`.sha256` sidecar that names the APK, so `sha256sum -c` works in the folder
that holds both files. The APK is debug-signed and is a testing artifact, not a
store release.

Hosted runners without a hardware accelerator boot the API 26 emulator in
software emulation, which is why the workflow sets `ANDROID_I_WANT_MY_TCG` and
allows the emulator half an hour to start.

## Host checks

Run the local checks with:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\test.ps1
```

The default run:

1. parses every `scripts/android/*.ps1` file with the PowerShell parser;
2. inventories the local JDK, Gradle, SDK, NDK, and platform-tools;
3. verifies Rust 1.100.0 and both Android targets;
4. runs the Android JVM unit tests and `lintDebug`;
5. runs `cargo fmt --all -- --check`;
6. checks the Android bridge and its lightweight YouTube client;
7. tests the Android bridge and its lightweight YouTube client.

These checks deliberately stay off the desktop workspace: GPUI's Windows
renderer needs the Windows SDK, while this bootstrap deliberately provides
only the GNU host tools needed to build the Android libraries.

For the fast path, use `-Quick` to stop after formatting and inventory checks.
Use `-SkipCargo` or `-SkipAndroidSdk` to omit the corresponding group.

## Runtime smoke test

Install the debug APK on an API 26 or newer emulator or device:

```powershell
.\.android-toolchain\android-sdk\platform-tools\adb.exe install -r android\app\build\outputs\apk\debug\app-debug.apk
.\.android-toolchain\android-sdk\platform-tools\adb.exe shell am start -n org.sonora.app/.MainActivity
```

The guest smoke test covers the guest home feed, search, a playlist detail page,
playback, and queueing. After a track starts, background the app and verify that
`dumpsys media_session` reports `state=3` with track metadata. The playback
service should remain foregrounded with `isForeground=true`, and the
`sonora_playback` notification should expose play and pause actions. On the
lock screen, the same Media3 session supplies the track information and media
controls.

A system image without an Android WebView provider is still useful for the cold
start playback path. If such a device needs a proof-of-origin token, the helper
reports the missing provider and playback attempts the stream without it.

A `google_apis` system image carries a WebView provider, so the browser sign-in
screen can be opened there. The private WebView loads the real Google sign-in
page, the handoff button stays disabled until a signed-in cookie header is
captured, and leaving the screen stores nothing: the app's `no_backup`
directory stays empty and the listener remains a guest.

## Limitations

- The bootstrap supports 64-bit Windows hosts only and does not provision an
  emulator, device, signing key, or Google Play services configuration.
- Only `arm64-v8a` and `x86_64` are packaged. Android versions without 64-bit
  support are outside this build's ABI scope.
- The desktop GPUI window and desktop platform integrations are not included
  in the Android `cdylib`.
- The proof-of-origin helper needs an installed Android System WebView provider.
  Sonora reports a missing provider without crashing, but tracks that require a
  token may not play on devices without one.
- The build produces a debug APK. Store signing, shrinking, release Gradle
  configuration, and release native-library policy remain Android-project
  responsibilities.
- The Widevine CDM is deliberately not shipped or downloaded, so protected
  playback cannot work in this local bootstrap.
- The SDK packages are pinned and downloaded directly from Google's repository
  rather than resolved by `sdkmanager`. Using the Android SDK components
  requires accepting the applicable Android SDK terms.
- Gradle plugin and library downloads are controlled by the Android project's
  Gradle repositories and are not part of the bootstrap's source allowlist.
- The scripts do not modify Cargo manifests or Android application sources;
  they require an existing workspace `cdylib` and Gradle app project.
