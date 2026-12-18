<div align="center">

<img src="./.github/readme-icon.svg" alt="" width="60" height="60">

<h1>Sonora Android</h1>

<p align="center">
  <a href="https://github.com/backuprp2temp-oss/sonora-android/releases">Releases</a>
  ·
  <a href="docs/ANDROID.md">Build guide</a>
  ·
  <a href="docs/ANDROID_PARITY.md">Parity status</a>
  ·
  <a href="docs/PRIVACY.md">Privacy</a>
  ·
  <a href="https://github.com/sonorahq/sonora">Upstream Sonora</a>
</p>

[![Android Build](https://img.shields.io/github/actions/workflow/status/backuprp2temp-oss/sonora-android/android.yml?branch=main&style=flat-square&label=android%20build)](https://github.com/backuprp2temp-oss/sonora-android/actions/workflows/android.yml)
[![License](https://img.shields.io/github/license/backuprp2temp-oss/sonora-android?style=flat-square&label=license&cacheSeconds=3600)](./COPYING)

### A native Android music streaming client

Stream from your favorite services and play local files — built as a native
Android app powered by Sonora's Rust core.
</div>

> **Independent Android project**
>
> This repository is an independent Android project based on
> [Sonora](https://github.com/sonorahq/sonora), maintained by
> [backuprp2temp-oss](https://github.com/backuprp2temp-oss) under the
> [GPL-3.0-or-later](./COPYING) license. It is not an official Sonora release.
> The original cross-platform project continues at
> [`sonorahq/sonora`](https://github.com/sonorahq/sonora).

> [!IMPORTANT]
> **Sonora is not a piracy tool.**
>
> Sonora is not a platform for obtaining or sharing copyrighted material. We will not implement any functions that can be used to export decrypted streams, DRM licenses, content keys, or to convert protected streams into media files.
>
> Sonora is not designed to circumvent subscriptions or other restrictions put in place by music streaming platforms. If the service demands that you have a valid subscription in order to play back their tracks, so will Sonora.
>
> Features aimed at ripping, downloading, distributing, or gaining access to protected streaming content are out of scope for the project.

## Features

- **10 music sources** — YouTube Music, Spotify, Apple Music, Tidal, Deezer,
  SoundCloud, Subsonic, Jellyfin, Plex, and local files via Android MediaStore.
- **Native Android playback** — Media3 playback engine with background audio,
  foreground notification, lock-screen, media-key, Bluetooth, and headset
  controls.
- **Persistent queue & controls** — reorderable queue, shuffle, repeat, sleep
  timer, and Android audio-effect equalizer support.
- **Lyrics & scrobbling** — synced lyrics and scrobbling integration.
- **Material 3 UI** — Android-native interface with edge-to-edge surfaces and
  dynamic color support.
- **Wide device support** — Android 8.0 (API 26) and newer, packaged for
  `arm64-v8a` and `x86_64`.

See [docs/ANDROID_PARITY.md](docs/ANDROID_PARITY.md) for the full desktop-parity
matrix and Android adaptations.

## Installation

Download the latest APK from [GitHub Releases](https://github.com/backuprp2temp-oss/sonora-android/releases) (latest tag: `android-v0.3.0`).

- Releases are currently **debug-signed APKs** for testing, not Play Store builds.
- Targets **Android 8.0 (API 26)+** with `arm64-v8a` and `x86_64` native libraries.
- Google may reject YouTube Music sign-in through an embedded WebView; pasting
  the cookie header manually remains available as a fallback.

## Building from source

The Android app pairs a Kotlin/Jetpack Compose frontend (`android/`) with a Rust
`cdylib` (`crates/sonora-android/`) loaded over JNI.

- On Windows, follow [docs/ANDROID.md](docs/ANDROID.md) and run `scripts/android/build.ps1`.
- Automated CI checks, native library builds, and prerelease APK publishing live
  in [.github/workflows/android.yml](.github/workflows/android.yml).

## Translations

<!-- i18n:start -->

| Language | Translated | Coverage |
| --- | --- | --- |
| English (`en-US`) | 1751/1751 | 100% |
| Deutsch (`de`) | 1428/1751 | 82% |
| Español (`es`) | 1674/1751 | 96% |
| Català (`ca`) | 1435/1751 | 82% |
| Français (`fr`) | 1402/1751 | 80% |
| Italiano (`it`) | 1402/1751 | 80% |
| Bahasa Indonesia (`id`) | 1587/1751 | 91% |
| 日本語 (`ja`) | 1402/1751 | 80% |
| 한국어 (`ko`) | 1682/1751 | 96% |
| Русский (`ru`) | 1474/1751 | 84% |
| Українська (`uk`) | 1421/1751 | 81% |
| Polski (`pl`) | 1402/1751 | 80% |
| Čeština (`cs`) | 1503/1751 | 86% |
| Português (Brasil) (`pt-BR`) | 1402/1751 | 80% |
| Português (Portugal) (`pt-PT`) | 1402/1751 | 80% |
| 简体中文 (`zh-CN`) | 1402/1751 | 80% |
| 繁體中文 (`zh-TW`) | 1673/1751 | 96% |
| Türkçe (`tr`) | 1652/1751 | 94% |
| Shqip (`sq`) | 1402/1751 | 80% |
| Tiếng Việt (`vi`) | 1402/1751 | 80% |
| فارسی (`fa`) | 1499/1751 | 86% |

<!-- i18n:end -->

## Credits

This project builds on upstream [Sonora](https://github.com/sonorahq/sonora) and
the open-source projects behind it, including:

- [Sonora](https://github.com/sonorahq/sonora) — the original cross-platform
  music streaming client, provider crates, and shared Rust core.
- [yt-dlp](https://github.com/yt-dlp/yt-dlp) — YouTube ideas implemented in
  [ytmusic-rs](https://github.com/sonorahq/ytmusic-rs).

## Privacy

What the app sends over the network, and to whom, is described in
[docs/PRIVACY.md](docs/PRIVACY.md).

## License

Copyright (C) 2026 Sonora Contributors.

Sonora is free software, released under the [GNU General Public License version
3 or later](COPYING).

Sonora is an unofficial client.

The app assets also include the [Inter](https://github.com/rsms/inter) typeface
(SIL Open Font License 1.1) and four interchangeable icon sets:
[Lucide](https://lucide.dev) (ISC), [Iconoir](https://iconoir.com) (MIT),
[Remix Icon](https://remixicon.com) 4.8.0 (Apache 2.0) and the
[Solar](https://www.figma.com/community/file/1166831539721848736) Linear set
(CC BY 4.0, by 480 Design). Each pack keeps its licence beside its files in
`assets/icons`. [`docs/THIRD-PARTY.md`](docs/THIRD-PARTY.md) lists every bundled
dependency.
