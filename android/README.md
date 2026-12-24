# Synq Android app

The native Android application in this directory uses **Kotlin**, **Jetpack Compose**, **Media3**, and the **Resonance** design system (see [`DESIGN.md`](DESIGN.md)). All provider catalog, session, lyrics, scrobbling, and stream-resolution logic lives in the Rust `cdylib` (`crates/sonora-android/`), loaded through JNI.

## Key paths

- `app/src/main/java/org/sonora/app/core/SonoraCore.kt` — JNI bindings to `libsonora_android.so`
- `app/src/main/java/org/sonora/app/playback/` — Media3 foreground service, persistent queue, autoplay rules, and audio effects
- `app/src/main/java/org/sonora/app/ui/` — Compose screens, Resonance theme tokens, icons, and shared components
- `app/src/main/res/values*/strings.xml` — generated from `assets/i18n/` by `scripts/android/generate-strings.py` (do not edit by hand)
- `app/src/main/res/values/app_strings.xml` — Android-only string resources maintained by hand
- `fdroid/` — starter F-Droid recipe

## Requirements

- JDK 17
- Android SDK 35 & NDK r27c
- Gradle 8.10.2 (via `./gradlew`)
- Rust toolchain from `rust-toolchain.toml` with `aarch64-linux-android` and `x86_64-linux-android` targets

## Common commands

On Windows, use the repository-local scripts:

```powershell
# Set up the local toolchain under .android-toolchain/
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\setup.ps1

# Build both ABIs (arm64-v8a, x86_64) and assemble the debug APK
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\build.ps1

# Run unit tests, lint, and Rust checks
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\test.ps1
```

Or run Gradle directly once native libraries are placed under `app/src/main/jniLibs/<abi>/libsonora_android.so`:

```sh
bash android/gradlew --project-dir android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

## Native bridge contract

Responses from `org.sonora.app.core.SonoraCore` use the JSON envelope `{ "ok": true, "value": ... }` or `{ "ok": false, "error": "..." }`. `SonoraCoreClient` decodes every response before it reaches the UI and surfaces errors cleanly.

See [`docs/ANDROID.md`](../docs/ANDROID.md) for architecture and toolchain details, and [`docs/ANDROID_RELEASE.md`](../docs/ANDROID_RELEASE.md) for signed APK/AAB packaging.

## Current boundaries

- Widevine CDM is never shipped or downloaded by the repository or APK.
- Release builds are published as signed `arm64-v8a`, `x86_64`, and universal APKs on GitHub Releases.
- Embedded WebView sign-in for YouTube Music depends on Google's current sign-in flow; manual cookie-header import remains available as a fallback.
