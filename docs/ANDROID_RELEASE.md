# Android release and store packaging

Sonora's Android app builds as both an APK and an Android App Bundle (AAB).
Release signing credentials are never committed to the repository; they are
supplied via environment variables at build time.

## Signing environment variables

Set these four variables before running a signed release build:

| Variable | Purpose |
| --- | --- |
| `SONORA_KEYSTORE_PATH` | Absolute path to your `.jks` or `.keystore` file |
| `SONORA_KEYSTORE_PASSWORD` | Password for the keystore |
| `SONORA_KEY_ALIAS` | Alias of the signing key inside the keystore |
| `SONORA_KEY_PASSWORD` | Password for that key |

When those variables are unset, `assembleRelease` and `bundleRelease` produce
unsigned artifacts suitable for reproducible verification and local inspection.

## Building artifacts

After placing `libsonora_android.so` for `arm64-v8a` and `x86_64` under
`android/app/src/main/jniLibs/<abi>/`:

```sh
# Release APK
gradle --project-dir android assembleRelease --no-daemon

# Google Play App Bundle
gradle --project-dir android bundleRelease --no-daemon
```

Language splits are disabled in `android/app/build.gradle.kts` because Sonora
switches locales at runtime from the bundled resources generated from Fluent.

## F-Droid

A starter metadata recipe lives at `android/fdroid/org.sonora.app.yml`.
Before submitting to F-Droid:

1. Ensure the build uses reproducible pinned toolchains (Rust + NDK + Gradle)
   and does not include Google Play Services binaries or proprietary blobs.
2. Confirm no Widevine CDM is packaged in the APK or repository.
3. Update `versionName`, `versionCode`, and `commit` to match the release tag.

## Google Play

1. Generate an upload keystore and enroll in Play App Signing.
2. Build `bundleRelease` with the signing environment variables above.
3. Upload `android/app/build/outputs/bundle/release/app-release.aab` to the
   internal testing track before promoting to production.
