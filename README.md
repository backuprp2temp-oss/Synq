<div align="center">

<img src="./.github/readme-icon.png" alt="Synq logo" width="64" height="64">

<h1>Synq</h1>

<p>A minimalist native Android music client for YouTube Music and local audio, powered by Rust and Media3.</p>

<p>
  <a href="https://github.com/backuprp2temp-oss/Synq/actions/workflows/android.yml"><img src="https://img.shields.io/github/actions/workflow/status/backuprp2temp-oss/Synq/android.yml?branch=main&style=flat-square&label=build" alt="Android build status"></a>
  <a href="https://github.com/backuprp2temp-oss/Synq/releases"><img src="https://img.shields.io/github/v/release/backuprp2temp-oss/Synq?include_prereleases&style=flat-square&label=release" alt="Latest release"></a>
  <a href="./COPYING"><img src="https://img.shields.io/github/license/backuprp2temp-oss/Synq?style=flat-square&label=license" alt="GPL-3.0-or-later license"></a>
</p>

<p>
  <a href="https://github.com/backuprp2temp-oss/Synq/releases">Releases</a>
  ·
  <a href="#screenshots">Screenshots</a>
  ·
  <a href="docs/ANDROID.md">Build guide</a>
  ·
  <a href="docs/ANDROID_PARITY.md">Parity</a>
  ·
  <a href="docs/PRIVACY.md">Privacy</a>
</p>

</div>

---

## Screenshots

| Home | Now Playing | Lyrics |
| :---: | :---: | :---: |
| <img src="./.github/screenshots/01-home.png" alt="Home screen" width="250"> | <img src="./.github/screenshots/02-now-playing.png" alt="Now Playing screen" width="250"> | <img src="./.github/screenshots/03-lyrics.png" alt="Lyrics screen" width="250"> |

| Search | Artist | Queue |
| :---: | :---: | :---: |
| <img src="./.github/screenshots/04-search.png" alt="Search screen" width="250"> | <img src="./.github/screenshots/05-artist.png" alt="Artist screen" width="250"> | <img src="./.github/screenshots/06-queue.png" alt="Queue sheet" width="250"> |

## Overview

Synq pairs a native **Kotlin / Jetpack Compose** interface with a **Rust core** (`cdylib` over JNI), keeping catalog, session, and playback logic shared without calling provider web APIs directly from Kotlin.

- **Resonance design system** — warm carbon dark and warm paper light palettes, Champagne Amber accents, bundled Inter typography, Lucide icons, and cover-derived ambient washes (see [`android/DESIGN.md`](android/DESIGN.md)).
- **YouTube Music + local files** — guest browse, search, albums, artists, playlists, signed-in YouTube profile sync, and local MediaStore playback.
- **Native Media3 playback** — background service, lock-screen and notification controls, media keys, Bluetooth/headset routing, sleep timer, loudness normalisation, and Android audio-effect equalizer.
- **Smart queue & discovery** — persistent reorderable queue, shuffle, repeat, autoplay for similar tracks, radio, synced lyrics, downloads, scrobbling, and automatic in-app update prompts.
- **Device support** — Android 8.0 (API 26) and newer, with `arm64-v8a`, `x86_64`, and universal APKs.

## Installation

Download the latest release-signed APK from [GitHub Releases](https://github.com/backuprp2temp-oss/Synq/releases).

- Pick **`arm64-v8a`** for most modern Android phones (`x86_64` for emulators, or `universal` if unsure).
- Requires **Android 8.0 (API 26)+**.
- New releases automatically prompt inside the app so you can download, verify, and update in place without losing your data.
- If Google rejects embedded WebView sign-in for YouTube Music, manual cookie-header import is available in Settings.

## Building from source

```powershell
# Bootstrap the repository-local toolchain (JDK 17, SDK 35, NDK r27c, Rust, Gradle)
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\setup.ps1

# Build native Rust libraries and assemble the debug APK
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\android\build.ps1
```

See [`docs/ANDROID.md`](docs/ANDROID.md) for the full toolchain guide, [`android/README.md`](android/README.md) for module architecture, and [`docs/ANDROID_RELEASE.md`](docs/ANDROID_RELEASE.md) for release signing and store packaging.

## Translations

Translations are shared with desktop Sonora in `assets/i18n/` and converted into Android XML resources with `scripts/android/generate-strings.py`.

<details>
<summary>Show translation coverage (21 languages)</summary>

<br>

<!-- i18n:start -->

| Language | Translated | Coverage |
| --- | --- | --- |
| English (`en-US`) | 1756/1756 | 100% |
| Deutsch (`de`) | 1428/1756 | 81% |
| Español (`es`) | 1674/1756 | 95% |
| Català (`ca`) | 1435/1756 | 82% |
| Français (`fr`) | 1402/1756 | 80% |
| Italiano (`it`) | 1402/1756 | 80% |
| Bahasa Indonesia (`id`) | 1587/1756 | 90% |
| 日本語 (`ja`) | 1402/1756 | 80% |
| 한국어 (`ko`) | 1682/1756 | 96% |
| Русский (`ru`) | 1474/1756 | 84% |
| Українська (`uk`) | 1421/1756 | 81% |
| Polski (`pl`) | 1402/1756 | 80% |
| Čeština (`cs`) | 1503/1756 | 86% |
| Português (Brasil) (`pt-BR`) | 1402/1756 | 80% |
| Português (Portugal) (`pt-PT`) | 1402/1756 | 80% |
| 简体中文 (`zh-CN`) | 1402/1756 | 80% |
| 繁體中文 (`zh-TW`) | 1673/1756 | 95% |
| Türkçe (`tr`) | 1652/1756 | 94% |
| Shqip (`sq`) | 1402/1756 | 80% |
| Tiếng Việt (`vi`) | 1402/1756 | 80% |
| فارسی (`fa`) | 1499/1756 | 85% |

<!-- i18n:end -->

</details>

## Project notes

- **Independent project:** Synq is an independent Android app based on upstream [Sonora](https://github.com/sonorahq/sonora), maintained by [backuprp2temp-oss](https://github.com/backuprp2temp-oss).
- **Not a piracy tool:** Synq does not export decrypted streams, DRM licenses, or content keys, and does not circumvent subscriptions or platform restrictions. The Widevine CDM is never shipped or bundled.
- **Privacy:** Network destinations and third-party requests are documented in [`docs/PRIVACY.md`](docs/PRIVACY.md).

## License & credits

Released under the [GNU General Public License v3.0 or later](COPYING). Built on upstream [Sonora](https://github.com/sonorahq/sonora) and [ytmusic-rs](https://github.com/sonorahq/ytmusic-rs).

Bundled assets include [Inter](https://github.com/rsms/inter) (OFL-1.1) and icon sets from [Lucide](https://lucide.dev) (ISC), [Iconoir](https://iconoir.com) (MIT), [Remix Icon](https://remixicon.com) (Apache-2.0), and [Solar](https://www.figma.com/community/file/1166831539721848736) (CC BY 4.0). See [`docs/THIRD-PARTY.md`](docs/THIRD-PARTY.md) for full notices.
