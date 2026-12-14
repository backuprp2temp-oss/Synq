# Sonora Android

A native Android shell for the YouTube Music guest MVP. It uses Kotlin, Jetpack Compose, Material 3,
and Media3. The Rust core remains the source of catalog and stream truth; Android does not call a
provider web API directly.

## Requirements

- JDK 17
- Android SDK 35
- Gradle 8.10.2 (the checked-in wrapper downloads it)
- Rust 1.100 with the `aarch64-linux-android` and `x86_64-linux-android` targets

The repository-local build script configures the Android linker, builds both Rust
ABIs, and assembles the APK:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\build.ps1
```

See [`docs/ANDROID.md`](../docs/ANDROID.md) for the complete toolchain setup and
checks.

## Native library

The Gradle project has no dependency on a local or unpublished native artifact. Put release ABI
libraries here before building:

```text
app/src/main/jniLibs/arm64-v8a/libsonora_android.so
app/src/main/jniLibs/x86_64/libsonora_android.so
```

`org.sonora.app.core.SonoraCore` declares the JNI surface and loads `sonora_android`. The Rust
library must implement these static methods with the exact names and signatures:

```text
nativeInitialize(cacheDir: String, context: Context): String
nativeSearch(query: String): String
nativeHome(): String
nativePlaylist(id: String): String
nativeAlbum(id: String): String
nativeArtist(id: String): String
nativeStreamSource(trackId: String): String
nativeTakePoTokenRequest(): String?
nativeGivePoToken(binding: String, token: String)
nativePoTokenFailed()
nativeHasPoToken(binding: String): Boolean
```

Every native response uses the envelope `{ "ok": true, "value": ... }` or
`{ "ok": false, "error": "..." }`. `SonoraCoreClient` decodes the envelope before any model reaches
Compose and turns native failures into visible error states.

The Kotlin models follow Sonora's Rust model names and tolerate omitted fields. They also read the
common Rust representation of ids (`"id"`, `{"provider":"id"}`, or a tagged object) and durations
(seconds, milliseconds, or `{secs,nanos}`).

## Proof-of-origin helper

`PoTokenMinterActivity` loads YouTube's embed page in a one-pixel translucent, non-cancelable
WebView. `app/src/main/assets/potoken.js` adapts the desktop `potoken.js` behavior: it finds
YouTube's `wpc` minter, calls `mws({c: binding, mc: false, me: false})`, and returns the token to
`nativeGivePoToken` through a JavaScript bridge. A failed mint calls `nativePoTokenFailed`.
If the device has no WebView provider, the helper reports that failure without crashing and native
playback tries the cold-start stream instead.

## Current boundaries

- YouTube Music is guest-only. Browse and search work; the account library is deliberately absent.
- Playback uses Media3 foreground playback, lock-screen controls, audio focus, and a local queue.
- Sign-in, account library, downloads, lyrics, offline playback, and queue persistence are not in
  this vertical slice.
- YouTube proof-of-origin behavior depends on Google's current embed client and can change without
  notice.
- The native `.so` is not checked in, so an APK assembled without one can render the shell but
  cannot load native catalog or playback data.
