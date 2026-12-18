# Android desktop-parity programme

This document is the delivery plan for bringing the Android app to parity with
Sonora's desktop application. It defines parity as **the same listener-facing
capabilities**, not a copy of the desktop window chrome.

## Definition of parity

A desktop feature reaches parity on Android when:

- a listener can reach the same outcome from an Android-native interface;
- provider-specific controls appear only when the selected provider supports the
  underlying operation;
- state survives process death where the desktop version persists it;
- background, media-key, notification, Bluetooth, headset, and audio-focus
  behaviour is safe on Android;
- the behaviour has an automated test or an explicit manual acceptance check;
- the Android release notes say what users can now do.

Desktop window mechanics are replaced by their Android equivalents:

| Desktop mechanism | Android equivalent |
| --- | --- |
| Window, sidebar, and title bar | Material 3 activity, navigation, drawer, and bottom navigation |
| MPRIS/Souvlaki remote control | Android `MediaSession` |
| System tray and dock controls | Media notification, lock screen, media keys, Bluetooth and headset controls |
| Discord desktop IPC rich presence | Android share sheet and Android 14 media-session metadata where the platform permits it |
| Desktop self-updater | GitHub release in-app notice, then Play Store, F-Droid, or an APK install |
| Open at login | Optional `BOOT_COMPLETED` playback action, where useful |
| Desktop file-manager association | Android `ACTION_VIEW`, `ACTION_SEND`, and app shortcuts |
| Desktop audio device picker | Android output route picker supplied by the system |
| Desktop equalizer backend | Android `android.media.audiofx` equalizer or an equivalent supported audio effect |
| Desktop Widevine CDM host | Android `MediaDrm` and the device's Widevine implementation |
| Desktop window transparency and decorations | Material You dynamic colour and Android edge-to-edge surfaces |
| Desktop keyboard shortcut editor | Optional hardware-keyboard shortcuts, without a touch-keybinding editor |

Features that have no honest Android equivalent are not silently replaced with
placeholders. They are recorded in the matrix and either have a platform-native
alternative or are explicitly excluded from parity.

## Current baseline

The published `android-v0.1.0-prototype` already provides:

- YouTube Music guest home, quick picks, and search;
- album, artist, and playlist detail pages;
- native Media3 playback, queueing, background playback, foreground service,
  media notification, media-key controls, and lock-screen controls;
- proof-of-origin handoff through an Android WebView helper;
- API 26 support with `arm64-v8a` and `x86_64` native libraries;
- a stable JSON JNI envelope and repository-local reproducible build scripts.

Everything below expands that foundation without removing the working guest
path.

The current `feature/desktop-parity` branch additionally provides:

- a full now-playing destination, seek and transport controls, shuffle, repeat,
  and a sleep timer;
- a service-owned semantic queue with stable occurrence identities, play-next,
  play-last, reorder, remove, and clear operations;
- provider/account/profile-scoped queues that reject stale-session mutations and
  clear when the selected YouTube profile changes;
- idempotent queue commands, so a retry after an uncertain controller connection
  cannot add the same song twice;
- app-private queue snapshots ordered by service generation and queue revision;
- encrypted YouTube browser-session storage, sign-in, restore, profile switching,
  and sign-out, with manual cookie-header import as the fallback;
- commit-safe native session preparation and activation, a durable sign-out
  tombstone, and a current-session query that reconciles uncertain responses;
- per-slot YouTube profile ownership with opaque stable profile ids, so the
  account switcher order can never decide which Google account is opened;
- exact live-profile validation that refuses a profile other than the one the
  listener selected;
- credential retirement only after an explicit provider rejection, with
  transport failures, rate limits, and HTTP 403 kept as retryable failures;
- a durable sign-out that survives a failed native sign-out or an unreadable
  session query, so a requested sign-out is never silently undone;
- bounded, exactly-once, account-flow-scoped browser cleanup and credential
  retention through transient restore failures;
- reported incomplete credential and browser cleanup in the native status, so
  the listener can see that Android will retry the cleanup;
- signed-in YouTube library tabs for songs, albums, artists, and playlists;
- library editing through the provider's own contract: save and unsave songs,
  releases, artists, and playlists; create, rename, and delete playlists; add
  and remove songs in a playlist; reorder a playlist; and change a playlist's
  visibility, with the capability-gated operations refusing providers that
  cannot perform them;
- one shared library-actions view model behind the library screen, the detail
  pages, and the song menus, with every edit reported through one snackbar
  channel;
- a song page of its own, with the song's description, counts, and credits, and
  with the artists and the release it names opening their own pages;
- a lyrics sheet of its own, with the line being sung lit, the sheet following
  the song, and every sheet credited with the source it came from;
- radio stations from a song, release, artist, or playlist, kept going by the
  playback service with the shared lookahead, unheard, and dry-stretch rules the
  desktop uses;
- a listening history of its own, with the plays made on this device kept in a
  local log below the app's private directory, the provider's own plays folded
  into the same list, and a removed play that can be put back;
- search suggestions while a query is typed, a "Best match" card above the
  results, and a search history of the hits the listener chose, kept below the
  app's private directory and filed with the shared ranking rules the desktop
  app uses;
- a queue that comes back after the app is closed, with the songs it held and
  the place the listener left it, and with every source asked for again;
- a stream level the listener chooses from the levels the provider serves, kept
  below the app's private directory and reaching the next source the provider
  resolves, with the served codec and bit rate shown while the song plays;
- a settings tree of its own: the account page with the browser sign-in, the
  manual cookie import, the profile switcher, and the sign-out; the playback
  card with the stream level; the lyrics card with the sources the listener
  asks, the order they are asked in, the writing systems that are romanized,
  and the switch that turns lyrics off everywhere; the appearance card with the
  theme and the colours of the wallpaper; the language card with the language
  of the app; and the about card with the version, the source, and the licences;
- string resources written out of the same Fluent messages the desktop app
  reads, for every locale the desktop app ships, checked in CI so a wording
  change cannot reach one app without the other;
- screen-reader semantics of its own: every row says where it sits in the list
  it belongs to, every menu says whether it is open, every heading is marked as
  one, and every control carries a name, all of it checked by an
  instrumentation test that walks the tree the platform hands to a listener;
- detail pages that carry what the desktop pages carry: a release page with its
  date, label, song count, copyright lines, and related releases; an artist page
  with its listener and follower counts and its whole discography; and a
  playlist page with its song count and who may see or join it;
- stable, typed provider capability descriptors and a separate record of the
  operations implemented by Android;
- API 26 instrumentation coverage for encrypted credential write, read, clear,
  encryption-at-rest, durable sign-out, and failed-cleanup recovery;
- a completed API 26 guest acceptance pass covering playback, queue mutation,
  notification publication, media keys, background playback, and Activity
  recreation;
- a second provider on Android: a Subsonic or OpenSubsonic server can be
  connected with an address, a name, and a password, its whole catalogue is
  browsable, searchable, and playable, and its credential is kept in the app's
  own encrypted store, sharing the Keystore key, the atomic file, and the
  durable sign-out marker with the YouTube browser session;
- a third provider on Android: a Jellyfin server is connected the same way, its
  whole library is browsable, searchable, and playable, and the access token
  the server hands out reaches the player in a header instead of in the address;
- a fourth provider on Android: a Plex account is signed in at plex.tv in the
  listener's own browser, the server and the music library are chosen there, and
  the whole library that server serves is browsable, searchable, and playable;
- a provider list and account list the Settings screen draws from the native
  runtime, so every provider the app knows about is named there with the
  account it keeps;
- the parts of a song that are not music, such as a sponsor read, marked by the
  provider and sought over while the song plays, with the sections drawn on the
  seek bar and a switch that only appears when the provider marks any;
- the comments listeners left on a song, read from the provider's own capability
  and shown on the song page, with a comment left at a moment of the song
  playable from that moment, and with the listener able to like a comment, write
  one, answer one and delete one of their own where the provider takes part;
- the files the listener keeps on the device, read from the platform's media index
  after they grant the permission, shaped into songs, releases, and artists by the
  native runtime, held beside the streaming rows in one library, and played
  through the same queue and the same player;
- a fifth provider on Android: a Tidal account is signed in with a short code the
  listener approves in their own browser, the whole catalogue the account holds is
  browsable, searchable, and playable, and the credential Tidal renews while it
  plays is written back into the app's own encrypted store;
- a sixth provider on Android: a SoundCloud account is signed in with the cookies
  of a browser session the listener signs in at soundcloud.com, the whole
  catalogue the account holds is browsable, searchable, and playable, and the
  credential SoundCloud renews while it plays is written back into the app's own
  encrypted store;
- a seventh provider on Android: a Deezer account is signed in with the cookies
  of a browser session the listener signs in at deezer.com, the whole catalogue
  the account holds is browsable, searchable, and playable, and the encrypted
  stream Deezer serves is decrypted as it plays.
- a browse page that lists the selected provider's own categories, a page of
  shelves for each of them, the page of what the provider's editors picked as
  new, and the provider's home shelves shown in full, each coming from the
  provider's own capability rather than from the bridge naming it.
- a playlist of the listener's own can take a picture of their own as its cover,
  chosen with the platform's picker and handed to the provider as bytes.
- the folders a listener files their playlists into are shown as a tree beside
  the playlists of the library, and a playlist or a folder can be moved into a
  folder, renamed, and deleted, each coming from the provider's own capability.
- a song can be given a cover anyone may fetch: the public catalogues are asked
  by the song's name, or a picture is taken from the device and uploaded, and the
  address of a cover found by name is kept below the app's own private directory
  and is the cover the song page and the player show from then on.

## Target architecture

```text
Android UI and platform services
  ├─ Compose screens and navigation
  ├─ Media3 session, notification, and playback service
  ├─ DataStore/Room persistence
  ├─ WebView/Custom Tabs sign-in helpers
  └─ MediaStore, intents, shortcuts, and audio effects
             │
             ▼
Rust Android bridge (`sonora-android`)
  ├─ Android composition root and provider registry
  ├─ provider-neutral bridge protocol and source adapter
  ├─ shared `provider-session` manager and `music::MusicApi`
  ├─ optional `music::features` capabilities
  ├─ portable rules from `logic`, `lyrics`, `scrobble`, and `artwork`
  └─ stable versioned JSON DTOs
             │
             ▼
Provider crates: YouTube, Spotify, Apple, Tidal, Deezer, SoundCloud,
Subsonic, Jellyfin, Plex, and local files
```

The desktop `state`, `views`, and `ui` crates remain the desktop shell. Their
GPUI-bound entities are not copied into Android. Rules shared by both apps move
into GPUI-free crates; Android-specific session and persistence code stays in
the Android bridge or Android application layer.

Only executable composition roots name concrete provider crates. The desktop
root is `crates/sonora/src/main.rs`; the Android root is
`crates/sonora-android/src/runtime.rs`. Provider and account lifecycle belongs
in the shared, GPUI-free `provider-session` crate. Android uses that crate
today; desktop still owns its legacy `state::Session` lifecycle and needs a
root-owned adapter before desktop and Android share one activation path. The
Android protocol, session adapter, and queue core stay provider-neutral.

Media3 is the Android platform exception to the desktop playback-engine rule.
It owns the live timeline, foreground service, audio focus, notification, and
system media controls. The Android native composition root resolves provider
sources behind a stable contract. A provider that needs native decoding or key
management supplies an Android source adapter instead of adding another
playback engine in Kotlin.

## Architecture audit conclusions

The desktop provider, playback, and signed-in YouTube paths were reviewed before
the account phases began. The following conclusions shape the implementation.

### Provider and session boundary

- `music::MusicApi` and the provider models are the portable catalog boundary.
  `music::Features` is the optional-capability boundary. Android exposes stable
  capability identifiers from the explicit registrations; it never infers a
  capability from a provider name. The descriptor reports what the provider can
  do, not what this Android build implements: an Android control is enabled only
  when both the provider capability and the Android operation behind that
  control are present.
- Desktop `state::ProviderSession` is not copied because it requires the desktop
  playback factory. A shared `provider-session` crate owns a smaller catalog
  session containing the API, profile, library shape, authentication state, and
  feature set. Desktop and Android attach their runtime-only playback service
  separately, so the shared manager never depends on `engine`, `sound`, Media3,
  or Android APIs. The API and source resolver are replaced together so an
  account switch cannot leave them pointing at different providers.
- Provider registry entries and concrete provider construction live only in
  executable composition roots. The shared registry, active-session manager,
  Android protocol, queue core, and Kotlin client remain provider-neutral.
- Library reads follow the provider's `Shape`. A saved library reads favorites,
  an editable catalog reads its own library, and a fixed catalog reads the
  provider catalog rather than silently showing favorites.
- Android does not reuse the desktop playback engine, `sound`, Soloist, the
  desktop Widevine host, or desktop browser windows. Media3 owns playback;
  Android `MediaDrm` owns device DRM; Android WebView and intents own browser
  handoff.

### Provider rollout order

The rollout starts with the paths that need the least custom byte handling and
proves account, library, playback, and sign-out for each provider before moving
on:

1. YouTube Music, reusing the guest client and proof-of-origin helper;
2. Subsonic, Jellyfin, and Plex, whose servers expose direct HTTP streams;
3. local files through MediaStore or the Storage Access Framework;
4. Tidal and clear SoundCloud streams;
5. Deezer and Spotify, which need provider-specific decrypting sources; Deezer
   landed with Phase 5.3;
6. Apple Music and protected SoundCloud, which need Android `MediaDrm` and
   license handling.

A provider is not reported as complete when only its catalogue opens. Its
account, library, playback, capability gating, and sign-out paths all have to
work on Android.

### Signed-in YouTube boundary

The desktop `YouTubeProvider` is not enabled directly on Android because it
also owns desktop Cast, Lounge, filesystem credentials, and desktop playback.
Instead, the portable YouTube client, cookie validation, account discovery, and
feature registration are shared with an Android-safe authenticated session.

The intended sign-in flow is:

1. a dedicated Android WebView loads YouTube Music;
2. the app reads the proof cookie from Android's cookie manager and passes the
   cookie header directly over JNI, never through an intent extra, URL,
   clipboard, saved state, analytics, or logs;
3. Rust validates the cookie, discovers the available Google profiles, and
   returns the existing account-choice identifiers when more than one exists;
4. Kotlin presents the account picker when Rust asks for one;
5. Rust creates and verifies the authenticated provider, Kotlin persists the
   encrypted credential before committing the selected session, and the native
   commit is idempotent so an uncertain response can be reconciled safely;
6. a failed storage or activation transition retires the encrypted profile
   durably and returns the runtime to guest mode instead of restoring an old
   profile that the listener did not choose;
7. the WebView cookie store is cleared before the credential is handed to Rust
   and again after success, cancellation, sign-out, or failure. Cleanup is
   bounded, completes exactly once, and is restricted to account-flow origins.

Manual import of the complete `music.youtube.com` cookie request header is the
fallback when no WebView provider is installed or Google rejects the embedded
browser. A Custom Tab can open YouTube Music, but Android does not expose the
browser's cookie jar to the app, so it is not a credential handoff.

The browser sign-in screen was exercised on an API 26 image that carries a
WebView provider: the private WebView loads the real Google sign-in page, the
handoff button stays disabled until a signed-in cookie header is captured, and
leaving the screen stores nothing, so the app's no-backup directory stays empty
and the listener remains a guest. Completing a real sign-in still needs Google
credentials.

Credential state is encrypted as a whole with an Android Keystore AES-256-GCM
key and stored below `Context.getNoBackupFilesDir()`. One atomic credential
record contains the browser cookie header and selected YouTube profile.
Signing out first writes a durable tombstone, then removes the credential,
key, and WebView state. Process death cannot turn that pending sign-out back
into a sign-in, and incomplete cleanup is retried on the next launch. A failed
sign-in or profile activation retires the encrypted profile and returns to
guest mode rather than reviving the previous profile. Startup restore removes
the encrypted record only when the provider explicitly rejects the credential;
transient network and provider failures retain it for the next attempt. A
missing or invalidated Keystore key is treated as permanent corruption, while
an unreadable encrypted record is retained until Android can classify it.

## Platform contracts

Four provider-neutral contracts connect the Android platform layer to Rust:

1. **Resolved playback source** — an opaque source handle identifies a tagged
   source such as HTTP, HLS, DASH, native-range, local, radio, or protected
   media. The source carries the provider, account, and profile scope that owns
   its track id plus the Android-local session epoch that resolved it. Signed
   URLs, authorization headers, audio keys, and license
   material stay in the live session and are never persisted.
2. **Queue mutation and snapshot** — every queue entry has a stable occurrence
   identity in addition to its track identity. One semantic writer owns the
   order; Media3 executes that order as the live Android timeline. The service
   owns an explicit provider/account/profile scope and a monotonic session
   epoch, rejects mutations from an older session, and clears the queue when the
   session changes. An owner-changing reset is fail-closed: it drops the old
   sources and timeline instead of restoring the previous account. Every
   mutation carries an operation id so an uncertain
   transport retry is idempotent; completed ids are bound to that queue owner
   and cannot cross a session boundary. Snapshots carry a service generation and
   revision, remain private to the app's own Media3 controller, and never
   expose profile scope through public session extras.
3. **Playback and listen event** — started, resumed, paused, seeked, ended,
   stopped, and failed events carry occurrence and provider/account scope.
   Portable history, reporting, and scrobbling rules consume these events.
4. **Provider session and capability descriptor** — Rust derives the available
   provider and optional-feature set from the explicit `music::Features`
   registration. Kotlin validates that descriptor and draws a control only when
   the matching Android operation is implemented; it never infers support from
   a provider name.

Provider-owned content is scoped by an explicit provider id, account slot, and
selected profile. The provider-native track or item id stays unchanged inside
that scope, so two accounts or profiles can use the same provider id without
ambiguity and no code has to split a joined string. Adding account scope and the session descriptor changes
the JSON contract and moves it to version 2. Rust and Kotlin consume the same
versioned fixtures and reject an unsupported envelope version.

The published guest prototype used a simple URL-and-header source and an
in-memory Media3 queue. The current branch replaces that source state with tagged
opaque handles, gives every queue occurrence its own identity, and routes every
queue change through one semantic writer. Queue ownership, snapshot ordering,
idempotent retries, source-handle rollback, and session changes are covered by
JVM tests. Phase 1 completes the API 26 runtime acceptance pass before another
provider is added.

## Feature matrix

Status values:

- **done** — present in the current prototype;
- **active** — part of the branch currently being implemented;
- **planned** — committed to a later phase;
- **adapted** — the desktop behaviour is represented by an Android-native
  equivalent rather than a literal port.

### Navigation and application shell

| Feature | Android implementation | Status |
| --- | --- | --- |
| Home, search, library, and settings destinations | Material 3 navigation shell | done |
| Album, artist, playlist, and song detail | Navigation Compose routes | done |
| Full now-playing screen | Dedicated navigation destination | done |
| Back and forward history | In-app route history stack with back and forward controls | adapted |
| Fullscreen player and immersive mode | Immersive system-bar toggle on now-playing and lyrics screens | adapted |
| Desktop sidebar customization | Phone navigation, tablet navigation rail, and optional drawer | adapted |
| Quick-search/power bar | Global search sheet and app shortcut | adapted |
| Settings search | Search field in the settings tree | done |
| Release notes and about pages | Settings and GitHub release link | done |

### Discovery and catalog

| Feature | Android implementation | Status |
| --- | --- | --- |
| Guest home feed and shelves | Rust DTO and Compose home screen | done |
| Quick picks | Rust DTO and Compose home screen | done |
| Song search | Rust DTO and Compose search screen | done |
| Artist, album, and playlist search | Typed Rust DTOs and result sections | done |
| Search suggestions and best match | Provider-neutral suggestion contract | done |
| Search history and forgetting history | Room/DataStore history | done |
| Browse by genre | Compose browse destination and provider-neutral genre DTOs | done |
| New releases and followed-artist releases | Capability-gated bridge method and Compose releases grid | done |
| Editors' Picks and provider shelf pages | Provider feature capability and Compose browse pages | done |
| Internet radio stations | Sonora-owned station records and provider capability | done |
| Track and collection radio | Provider radio capability | done |
| ISRC cross-service lookup | Capability-gated lookup dialog and ISRC carried on tracks | done |
| AI-generated music marks | Provider feature capability and queue filter | done |
| SponsorBlock segment skipping | Provider feature capability and Media3 seek policy | done |

### Accounts, providers, and library

| Feature | Android implementation | Status |
| --- | --- | --- |
| Provider catalogue and account cards | Settings provider and account cards | done |
| Guest, signed-in, and switched YouTube profiles | Rust session manager plus encrypted Android session state | done |
| Browser and manual-cookie YouTube sign-in | Private WebView handoff plus manual cookie-header import | done |
| Other provider sign-in methods | Provider-specific Android flows: server accounts for Subsonic and Jellyfin, a plex.tv browser flow for Plex, a device-code browser flow for Tidal, browser-cookie imports for SoundCloud and Deezer, browser flows for the commercial providers | adapted |
| YouTube sign-out and stored-session recovery | Rust provider restore/sign-out plus Android storage | done |
| Saved songs | Library songs tab | done |
| Saved albums, artists, and playlists | Library tabs | done |
| Save and unsave songs, albums, artists, and playlists | Track, library, and detail menus | done |
| Merged streaming and local library | Native local catalogue merged into the provider library | done |
| Recently played and cross-device history | Provider history plus Android-local history | done |
| Playlist create, rename, delete, and visibility | Capability-gated playlist editor | done |
| Playlist cover editing | Capability-gated cover picker | done |
| Playlist folders and nested outline | Capability-gated folder tree | done |
| Smart playlists | Capability-gated rule editor | done |
| Add to playlist, including duplicate handling | Capability-gated playlist picker | done |
| Playlist reorder | Capability-gated move actions in the playlist page | done |
| Pins | Provider feature capability plus Sonora-local pins | done |
| Local music folders | MediaStore scan of the songs the device holds | adapted |
| Local tag editing and file deletion | MediaStore metadata editor and scoped-delete flow | adapted |
| Provider play counts | Provider feature capability | done |

### Detail pages

| Feature | Android implementation | Status |
| --- | --- | --- |
| Album hero, metadata, tracks, and related content | Compose detail page | done |
| Artist overview, tracks, releases, biography, and related artists | Compose detail page | done |
| Playlist overview, tracks, and editing actions | Compose detail page | done |
| Song page, description, credits, waveform, comments, and statistics | Compose song destination | adapted |
| User profile and public playlists | Compose profile destination (`user/{id}`) | done |
| Genre and shelf pages | Compose browse destination | done |
| Cover viewer with zoom and pan | Compose dialog/screen | adapted |
| About-artist and favourite dialogs | Compose dialogs | done |

### Playback and queue

| Feature | Android implementation | Status |
| --- | --- | --- |
| Play, pause, previous, next, seek, and volume | Media3 controller and service | done |
| Background playback and media controls | Media3 foreground service | done |
| Compact now-playing bar | Compose bottom bar | done |
| Full now-playing screen | Compose navigation destination | done |
| Queue and remove/clear actions | Compose queue sheet | done |
| Queue reordering | Service-owned semantic queue and Media3 projection | done |
| Play next and play last | Service-owned semantic queue and track menus | done |
| Shuffle and repeat | Media3 player state | done |
| Sleep timer | Playback-service timer | done |
| Queue persistence across restarts | Private queue snapshot with source re-resolution | done |
| Similar tracks and radio continuation | Provider radio capability | done |
| Start radio from song, album, artist, or playlist | Provider radio capability | done |
| Stream quality, format, and bitrate | Provider quality capability and Media3 selection | adapted |
| Loudness normalization | Shared loudness rule with a gain processor in the Media3 sound path | adapted |
| Gapless playback | Media3 seamless queued transitions with `pauseAtEndOfMediaItems = false` | done |
| Keep-played cache | App-private storage with a configurable limit | done |
| Downloads and offline mode | App-private downloads with plain-HTTP sources | adapted |
| Equalizer | Android audio effect when supported | adapted |
| Output device, sample rate, and buffer controls | System route picker and Media3 capabilities | adapted |
| Visualizer | FFT/audio-session visualizer | adapted |
| Ambient background and motion | Compose artwork-derived gradient | adapted |

### Lyrics, artwork, and social

| Feature | Android implementation | Status |
| --- | --- | --- |
| Lyrics lookup and source attribution | Portable `lyrics` and `lyric-sources` crates | done |
| Karaoke, romanization, and writing systems | Compose lyrics sheet and fullscreen destination | adapted |
| Lyrics settings and source priority | Android settings store | adapted |
| Public cover lookup and upload | Portable `artwork` crate and the Android photo picker | adapted |
| Comments and timed comments | Provider feature capability and song-page comment list | adapted |
| Comment likes, writing, and replies | Capability-gated actions on the song page | adapted |
| Track reposts | Capability-gated toggle and optimistic `RepostsViewModel` | done |
| Last.fm, Libre.fm, ListenBrainz, Maloja, and teal.fm scrobbling | Portable `scrobble` crate plus account settings | adapted |
| Spotify Jam | `crates/spotify` Connect/Jam handle wired via `RemoteHandle` and `RemoteDevicesScreen` | adapted |
| Sonora Sessions | Protocol v1 WebSocket client with platform TLS verifier and session screen | adapted |
| Listening members and queue attribution | Member roster with host/provider badges and queued-by attribution | adapted |

### Settings, customization, and accessibility

| Feature | Android implementation | Status |
| --- | --- | --- |
| Provider/account settings | Settings account page | adapted |
| Appearance, theme family, and dynamic colour | Material 3 theme and private preferences | adapted |
| Icon pack, typeface, font size, and row density | Android resources and DataStore | adapted |
| Reduce motion and animation speed | Android animator scale plus app preference | adapted |
| Player-bar and now-playing layout options | Compose layout variants | adapted |
| Lyrics, playback, storage, and scrobbling settings | Android settings tree | adapted |
| Audio and equalizer settings | Android audio capability screen | adapted |
| Community themes | App-private theme import/export | adapted |
| Usage consent | Android settings and privacy screen | adapted |
| About, version, source, licenses, and contributors | Settings and repository links | adapted |
| Hardware-keyboard shortcuts | Optional keyboard event handling | adapted |
| Screen-reader semantics | Compose semantics and instrumentation tests | adapted |
| Localization | Android resources generated from Fluent sources | adapted |

### Platform integrations

| Feature | Android implementation | Status |
| --- | --- | --- |
| Lock-screen, media-key, Bluetooth, and headset controls | Media3 `MediaSession` | done |
| Audio focus and noisy-route handling | Media3 service | done |
| Playback notification | Media3 notification provider | done |
| Proof-of-origin browser helper | Android WebView activity | done |
| Google Cast | Pure-Rust Cast v2 mDNS and YouTube Lounge worker enabled on Android via `RemoteHandle` (F-Droid compatible) | adapted |
| Jellyfin remote control | `crates/jellyfin` remote worker enabled on Android with platform TLS verifier and device screen | adapted |
| Spotify Connect | `crates/spotify` Connect worker wired via `RemoteHandle` and `RemoteDevicesScreen` | adapted |
| Deep links and shared links | `ACTION_VIEW` and `ACTION_SEND` routed via provider link parsers | adapted |
| Keep the screen awake | `FLAG_KEEP_SCREEN_ON` while the full player is visible | adapted |
| Android app shortcuts | Static and dynamic shortcuts for search, playback, and library | adapted |
| Update notice | GitHub release/API check with an install handoff | adapted |
| Play Store/F-Droid release | Unsigned reproducible AAB/APK build, env-driven signing, F-Droid recipe, and release guide | adapted |

## Implementation phases

Each phase lands on `feature/desktop-parity` behind focused commits. A phase is
not complete until its checks pass and the APK has been exercised on API 26.

### Phase 0 — published guest prototype

**Status: done.** Establishes the hybrid architecture, native bridge, guest
catalog, Media3 playback, proof-of-origin handoff, local toolchain, tests, and
public prerelease.

### Phase 1 — playback surface parity

**Status: done.** The branch provides the full now-playing destination, seek and
transport state, shuffle and repeat, queue reordering, play-next/play-last
actions, and sleep timer. It also replaces URL-keyed source state with opaque
source handles and gives every queue occurrence a stable identity. The service
owns session-scoped queue state, rolls failed Media3 projections back, and
deduplicates uncertain retries. The API 26 acceptance pass verified guest
startup, stream playback, queue reorder/remove/clear, foreground notification
publication, media-key play and pause, background playback, and Activity
recreation.

### Phase 2 — provider and session foundation

**Status: active; the shared foundation is implemented.** The branch now has a
GPUI-free `provider-session` crate with explicit provider/account identity, a
registry, catalog sessions, and a lifecycle manager. The Android composition
root registers YouTube guest and authenticated accounts while concrete provider
construction stays outside the shared crate. The versioned envelope, structured
error categories, library and genre DTOs, explicit `music::Features`
registrations, stable capability descriptors, shared Rust/Kotlin fixtures, and
provider-neutral source resolution are in place.

The remaining work is to attach the desktop root to the same lifecycle manager,
persist the selected provider and account outside the runtime session, and
extend the generic catalog, history, and playlist contracts beyond YouTube.

This phase remains the dependency gate for every additional account-backed
feature.

### Phase 3 — YouTube account and library

**Status: active; sign-in, encrypted storage, restore, profile switching,
sign-out, and the four library tabs are implemented.** The completed work
includes:

- an Android-safe YouTube provider that does not pull desktop Cast, Soloist,
  `engine`, or `sound` dependencies;
- shared portable cookie validation, account discovery, stream resolution, and
  feature registration without enabling desktop-only wrappers;
- a private WebView handoff that passes only the cookie header directly to
  Rust, plus manual cookie-header import as the fallback;
- atomic Keystore-backed credential storage below the no-backup directory;
- commit-safe session activation, startup restore, profile selection, profile
  switching, durable sign-out, and failed-transition retirement;
- library tabs for saved songs, albums, artists, and playlists;
- API 26 instrumentation tests for encrypted storage, durable sign-out, and
  failed-cleanup recovery.

The final account audit hardened the whole transaction before the prerelease.
Account discovery now binds each browser-session slot to the profile that slot
actually owns and names it with an opaque hash rather than a raw identity or a
slot index. The live profile must match the selected slot before a session is
prepared, and only an explicit credential rejection may retire the encrypted
session: a timeout, a busy network, or an HTTP 403 keeps it for the next
attempt. A missing selected profile stays a provider failure and is never
mistaken for a rejected credential. Sign-out writes its tombstone before the
native mutation and keeps it when the native sign-out or the session query
fails, so a requested sign-out cannot be undone by the next launch. A failed
profile switch still retires the encrypted profile and returns to guest mode
rather than reviving the previous profile. The Kotlin side reports incomplete
credential or browser cleanup instead of claiming a clean sign-out, and a
cancelled sign-in no longer persists a credential the listener never finished
choosing.

The API 26 acceptance pass was repeated against the rebuilt release libraries:
guest startup, search, playback, foreground notification publication, media-key
pause and resume, background playback, Activity recreation, and queue insertion
and removal all behaved as expected. The published `android-v0.2.0` APK was
downloaded from the prerelease, checked against its published SHA-256, and
played back on the API 26 emulator to confirm the release artifact itself
works.

The remaining work is playlist cover editing and provider-side credential
refresh. The user-visible history separate from provider history landed with
Phase 3.5.

### Phase 3.1 — library editing

**Status: landed.** The signed-in library now edits itself through the native
bridge rather than only reading it:

- the Rust bridge exposes the provider's own library mutations — save and
  unsave a song, release, artist, or playlist; create, rename, and delete a
  playlist; add and remove a song in a playlist; reorder a playlist; and change
  a playlist's visibility — against the existing `music::MusicApi` contract, with
  playlist order and visibility behind the provider's own capability traits;
- playlist reorder travels as one typed JSON request carrying the playlist id,
  the songs it held before the move, and the order the listener left them in,
  so a provider whose playlist changed refuses the move rather than land a song
  somewhere else; the playlist page moves a song up or down behind the
  provider's own `playlist_order` capability;
- the Android app keeps one library view model that owns both the saved library
  and the edits the listener can make, so the library screen, the detail pages,
  and the song menus all agree on what the library holds and an edit made in one
  place is visible in the others;
- the library screen gained a new-playlist button and per-row menus for
  renaming, deleting, and unsaving; the playlist page gained rename, delete,
  visibility, and remove-song actions; and every song row — in the library,
  search, home, and detail pages — gained save and add-to-playlist actions
  backed by a playlist picker that can also create a playlist on the spot;
- every edit reports through one snackbar channel, and the provider's failure
  reaches the listener instead of silently disappearing.

The bridge protocol stays at version 2: every new endpoint is additive.

### Phase 3.2 — detail pages and the song page

**Status: landed.** The detail pages now carry what the desktop pages carry:

- the Rust bridge reads a song's own page — the song, its release, what the
  uploader wrote about it, its label, how listeners took to it, and who is
  credited — through the existing `music::MusicApi` contract, so a provider
  keeps its own voice for every credit;
- the bridge also reads the rails a page fills in once its own content is on
  screen: the releases a release page lists as related, and the rest of an
  artist page — the whole discography, the songs that only the discography can
  rank, the releases the artist guests on, and the playlists they put together;
- the artist page keeps the songs it already showed, so a provider that ranks an
  artist's catalogue around those songs still sees them; the memory is dropped
  when the provider session changes;
- the release page gained its release date, label, song count, and copyright
  lines; the artist page gained its listener and follower counts and its full
  discography; the playlist page gained its song count and whether other
  listeners may see or join it;
- the song page is its own destination: it names the artists and the release the
  song sits on, both of which open their own pages, and it lists the credits by
  what the credited people did;
- every song row gained a "song details" action that opens that page.

The waveform and the fan lists of a song page remain for a later slice; the
provider's own counts are shown when it keeps them, and the comments of the song
landed with Phase 3.13, with the listener taking part in them with Phase 9.2.

### Phase 3.3 — lyrics

**Status: landed.** The song on screen can show its words:

- the Android app asks the same lyrics sources the desktop app does — YouTube's
  own watch panel, Unison, lrc.red, and LRCLIB — through the shared `logic`
  rules, so the sheets are ranked the same way and the source the listener
  prefers wins between two of a kind;
- a source that fails or takes too long costs the lookup only its own answer,
  so one slow service never holds the whole sheet back;
- the lyrics screen follows the song: the line being sung is lit, the sheet
  scrolls to it, and a sheet timed word by word lights each word as it is sung;
- a sheet written in another script is shown under the original, in the scripts
  the desktop app romanizes by default;
- every sheet is credited with the source it came from, with a link back to the
  source's own page and the name of the person who submitted the sheet, and the
  listener can pick another source when more than one answered.

The lyrics settings — choosing which sources to ask and which scripts to
romanize — landed with the settings store of Phase 3.9, and the two sources
Android was still missing landed with Phase 9.1.

### Phase 3.4 — radio stations

**Status: landed.** A song, release, artist, or playlist can now seed a station
that keeps playing:

- the Android app asks the active session for the radio capability the
  provider registered, and asks the shared `logic` rules to blend a collection
  the provider cannot build a station from, so the desktop and the Android app
  rank the same songs;
- the bridge carries one wire shape for where a station goes on from — the
  provider's own continuation token, or the seeds and cursor of a station
  Sonora blends itself — so a station resumes where it stopped instead of
  starting over;
- the shared lookahead rule decides how few songs may be left before the next
  stretch is asked for, so Android asks for more at the same point the desktop
  app does;
- the shared rules leave out the songs the queue has already heard and count a
  stretch that brings nothing new, so a station that keeps repeating itself is
  given up on at the same point the desktop app gives it up;
- the playback service owns the station beside the queue: it asks for the next
  stretch when the queue runs low, appends it behind what is playing, and stops
  following the station when the listener replaces the queue or clears it;
- every song row gained a "start radio" action, the release, artist, and
  playlist pages gained one in their own menus, and the song page gained one
  beside its play and queue buttons; the actions appear only for a provider
  that can start a station.

### Phase 3.5 — listening history

**Status: landed.** The songs the listener played are kept, and can be taken
back out of the history:

- the rules that hold the play log are the shared ones in `logic::history`, so
  the desktop app and the Android app hold their log the same way, treat a play
  the provider reports twice as one play, and forget a removed play for good;
- the log lives below the app's private directory, so a play made on this device
  is remembered after the app is closed, and it belongs to the provider account
  and profile that made it;
- the playback service records a song when it starts playing, and records it
  once, so pausing and resuming it does not fill the history with copies;
- the provider's own plays are folded into the same list, and the ones the
  provider dates are kept in the log, so they outlive the provider's history;
- a history screen of its own lists the plays newest first with the time each
  one was made, and a play can be played again, queued, or removed from it;
- a removed play can be put back from the snackbar the removal raises, and the
  whole history can be cleared after the listener confirms it.

### Phase 3.6 — search suggestions and history

**Status: landed.** The search screen suggests while the listener types, names
the best match, and keeps what the listener chose:

- the hits a search finds, the rules that rank them, and the rules that file the
  chosen ones are the shared ones in `logic::search`, so the desktop app and the
  Android app rank the same answers the same way and keep their history the same
  way;
- typing asks the provider's quick search and the panel lists the best hits under
  the field, as the desktop panel does; an empty field lists what earlier
  searches ended on, newest first;
- submitting the query runs the whole search, and the hit that fits it best is
  shown above the results as a "Best match" card with its own play button;
- choosing a hit — from the panel, the best match, or a row of the results —
  files it at the top of the search history, and the history keeps the newest
  forty choices of the account that made them;
- a row of the history can be dropped from it, and the history survives the app
  being closed, because it lives in a database below the app's private
  directory.

The suggestions come from the provider's own quick search, so a provider that
has none suggests nothing; the Android settings store and the other providers
wait for their own slices.

### Phase 3.7 — queue persistence

**Status: landed.** The queue the listener left is the queue they come back to:

- the service writes the queue below the app's private directory as it changes:
  the songs in their order, the one that was playing, and how far into it the
  listener had come;
- only the songs are written. A source holds a signed address that expires, so
  the next launch asks the provider for a fresh one instead of keeping an
  address that no longer works;
- the queue belongs to the provider session that made it, so a queue of another
  account or profile is never brought back;
- the songs keep the occurrence ids they had, so the restored queue is the same
  queue rather than a copy of it;
- the restored queue waits at the place the listener left it instead of
  starting to play on its own, as the desktop app's restored queue does.

The file is written beside the old one and moved into place, so a launch that
reads it while it is being written still finds the queue of the last launch.

### Phase 3.8 — stream quality

**Status: landed.** The listener chooses the level a service streams at:

- the levels come from the provider's own `qualities` capability, so the app
  never names a provider's levels: YouTube Music offers high, normal, and low,
  and another provider offers whatever it has;
- the choice is kept below the app's private directory, in Android's private
  preferences, so it leaves with the app and no other app can read it;
- the choice is a level the listener asked for, not one the provider happens to
  serve. A provider without that level plays the nearest one it has, the way
  the desktop app's `Quality::within` rule does;
- the choice reaches the provider when the next source is resolved, so the
  stream that starts is the one at the chosen level. YouTube Music's normal
  level asks for a stream under 160 kbps and its low level for one under
  64 kbps, and the desktop app asks for exactly the same ceilings;
- the now-playing screen says what the provider is actually serving, as the
  codec and the bit rate, so the choice can be seen rather than guessed.

The desktop app also chooses a stream format and a bit rate ceiling for its own
transcoder. Media3 plays the provider's stream as it comes, so those two
settings have no Android equivalent and the row is marked adapted rather than
done.

### Phase 3.9 — the settings tree

**Status: landed.** The settings the listener chooses are the app's own, and they
are kept below the app's private directory:

- the account card signs in through the private browser, takes a pasted cookie
  header when the browser will not do, finds the profiles of that session, moves
  between them, and signs out;
- the playback card offers the levels the active provider serves, which is the
  stream level of Phase 3.8;
- the lyrics card says whether lyrics are looked up at all, whether a sheet
  timed word by word wins over one timed line by line, which writing systems are
  given a romanization, and which sources are asked. The sources are asked in the
  order the listener put them in, and a source the listener turned off keeps
  its place for when it is turned on again;
- the lyrics settings travel with the question rather than living in the core,
  so the native side never keeps a listener's choices of its own;
- turning lyrics off hides the lyrics button everywhere, the way the desktop
  app leaves the lyrics tab out of the sidebar;
- the appearance card chooses between the device's own theme, the light theme,
  and the dark theme, and takes the colours of the wallpaper where Android
  offers them;
- the about card says which build is running and opens the source and the
  licences of the code it uses.

The desktop app also keeps settings for the tracks it caches, the songs it
downloads, and the services it scrobbles to. Android caches, downloads, and
scrobbles now, with Phase 8.1, Phase 8.2, and Phase 9.4, so the row is marked
adapted rather than done.

### Phase 3.10 — localization

**Status: landed.** The Android app speaks the languages the desktop app does:

- the words the app uses are written out of the same Fluent messages the desktop
  app reads, so a wording change on one side reaches the other. The script
  `scripts/android/generate-strings.py` writes the Android resources for every
  locale under `assets/i18n`, and `scripts/android/fluent-map.json` says which
  Android resource comes from which Fluent message;
- only the words the app actually asks for are written. The script reads the
  resource names out of the Kotlin sources, so a word nothing uses does not
  travel, and a resource the app asks for but Fluent does not have stays by hand
  in `values/app_strings.xml`;
- Fluent's placeables are named and Android's are positional, so a message whose
  placeables do not match the arguments of the call site stays by hand rather
  than being translated into the wrong argument order;
- a count keeps the plural categories of its own locale. Android's rules use
  more categories than Fluent's English message has, so the script fills the
  gaps the way Fluent itself falls back: a category the locale has not written
  takes the text of the locale's default variant;
- the generated resources are checked in CI and by `scripts/android/test.ps1`,
  so a Fluent change that was not carried over fails the build instead of
  quietly shipping the old words;
- the language card in the settings chooses the language of the app, or leaves
  it with the device. Android has no per-app language of its own before version
  13, so the app wraps its own context with the language the listener chose;
- the names of the languages are said in the language the app is drawn in, the
  way a language picker is expected to read.

The row is marked adapted rather than done because the copy that belongs to
Android alone — the guest mode, the private browser sign-in, the native bridge
status, the wallpaper colours, and the sleep timer — has no Fluent source yet
and stays in English. Those words join the shared catalogue when the desktop
app grows the same ideas.

The API 26 acceptance pass picked German, Indonesian, and Simplified Chinese
from the language card and saw the app draw itself in each of them, with the
names of the languages said in the language of the app.

### Phase 3.11 — screen-reader semantics

**Status: landed.** A listener hears what a listener of the desktop app hears:

- every row in a list says where it sits in that list — "3 of 12" — so a
  listener who hears one row knows how many rows came before it and how many
  are left. The numbers belong to the list the row is drawn in, so a screen
  with several sections keeps its own count in each;
- every button that opens a menu says whether the menu is open, so a press is
  never a mystery;
- every heading is marked as a heading, so a listener can jump from one part
  of a page to the next;
- every control carries a name. A picture that stands beside the name of the
  thing it shows stays decorative, so the name is read once and not twice;
- the words are the desktop app's own words: the place in a list, the state of
  a menu, the state of shuffle, and the state of repeat come from the same
  Fluent messages the desktop app reads.

Android can carry a state description of its own from API 30. On the older
versions the app supports, the words that say what state a control is in go
into the words the control speaks instead, so the information reaches a
listener either way. The API 26 acceptance pass saw the place of a row and the
state of a menu in the tree the platform handed over.

`android/app/src/androidTest/java/org/sonora/app/ui/AccessibilityTest.kt` is the
Android counterpart of the desktop's `crates/ui/tests/a11y_tree.rs`: it renders
a song row, the player bar, and the now-playing screen, walks the tree, and
fails when a control loses its name, its place, or its state.

The row is marked adapted rather than done because Android has no ARIA: the
same information is carried by Compose semantics, which Android renders in its
own way.

### Phase 3.12 — the parts of a song that are not music

**Status: landed.** A listener can skip the sponsor reads and other non-music
sections the community marked on a song.

The sections come from the provider's own capability, `music::features::
SkipSegments`, so the bridge never names a service. YouTube Music marks its
videos through SponsorBlock; a provider that marks nothing leaves the song
alone. The switch in the Settings screen appears only when the provider offers
the capability, so a listener is never offered a setting that does nothing, and
the words beside it are the desktop app's own words, read from the same Fluent
message.

The player asks the provider for the sections of the song that is playing and
seeks over them while it plays, so a section that begins in the middle of a song
is skipped as well. The rules are the desktop app's rules:

- a section is only played over when the song playing is the recording the
  section was marked on, so a section marked on another take never cuts the
  music short;
- the seek never goes past the end of the song;
- sections that touch or overlap are skipped in one go;
- a section is sought over once for the song it belongs to.

The sections are drawn on the seek bar of the now-playing screen, in the same
translucent colour the desktop app draws them in, so a listener sees where the
song will be cut before it happens.

`android/app/src/test/java/org/sonora/app/playback/SkipSegmentControllerTest.kt`
pins the rules, and the bridge's own tests answer with an empty list for a
provider that marks no sections.

### Phase 3.13 — the comments of a song

**Status: landed.** The song page shows what listeners said about the song, and
a comment left at a moment of the song can be played from there.

The comments come from the provider's own capability, `music::features::
Comments`, so the bridge never names a service. A provider that keeps no comments
says so on the page, which is not the same as a song nobody has commented on,
and a provider that keeps comments but has none for this song says that too.

Each comment carries what the provider listed: who wrote it, what it says, when
it was written, the moment of the song it was left at, the likes beside it, and
whether the song's own artist wrote it or liked it. The age of a comment is worded
the way the desktop app words it: a comment written just now says so, one written
a minute ago says so, one written within the hour counts the minutes, and an older
one shows the day and the time it was written. The words are the desktop app's own,
read from the same Fluent messages.

A comment left at a moment of the song offers to play the song from that moment.
The moment travels with the queue command, so the playback service starts the
song there instead of at its beginning, and the listener hears the song from the
place the comment was left.

`android/app/src/test/java/org/sonora/app/ui/detail/CommentAgeTest.kt` pins the
age buckets and the moment label,
`android/app/src/test/java/org/sonora/app/core/CommentWireTest.kt` pins the wire
shape of a comment, and the bridge's own tests answer with an empty list for a
provider that keeps no comments.

Writing a comment, replying to one and liking one landed with Phase 9.2. The
comments that pop up while the song plays wait for a later slice.

### Phase 4.1 — the Subsonic provider

The first provider beyond YouTube Music now works on Android. A listener can
connect a Subsonic or OpenSubsonic server, and the whole catalogue of that
server is browsable, searchable, and playable.

The provider is the same crate the desktop app uses. Its desktop-only parts —
the engine's playback path, the sound decoder, and the loudness reading — are
behind the crate's `desktop` feature, so the Android build never compiles them.
What the Android build gets is the catalogue client and one new method,
`SubsonicClient::stream_url`, which hands the player an address the server has
signed for that song. The address is made afresh for every song and is never
kept.

The provider is registered in the Android composition root, `crates/sonora-android`,
and nowhere else. Above that root nothing names a concrete provider: the
runtime asks the session manager for the active account, the account hands over
a catalogue API and an Android source resolver, and the bridge speaks the same
provider-neutral contract it always did. A third provider needs no change to
the queue, the playback service, or the screens.

The sign-in follows the same two-step contract as the YouTube browser session:

1. the native runtime validates the address, the name, and the password against
   the server and keeps the opened session aside, without changing the active
   provider;
2. the app writes the credential to its own encrypted store, below the app's
   no-backup directory, and only then asks the runtime to make the prepared
   session the active one.

A credential that cannot be stored leaves the active provider untouched. A
server that refuses the name or the password is reported as an authentication
failure, and a server that cannot be reached is reported as a network failure,
so a wrong password and an outage are never confused. A server that never
answers counts as one that cannot be reached: the sign-in gives up after half a
minute instead of waiting forever.

The credential lives in the app's own encrypted store, which the YouTube
browser session now shares: one Keystore key, one atomic file, one durable
sign-out marker, and the same cleanup rules for both providers. The provider
list and the account slots come from the native runtime over a new bridge
operation, so the Settings screen draws every provider the app knows about and
the account it keeps for it. The listener can switch to a stored server
account, sign out of it, and return to the YouTube guest session.

A fixed catalogue is read as the whole catalogue: the library tabs show every
song, release, artist, and playlist the server serves, which is what the
desktop app's Subsonic library page shows as well.

No Subsonic server was available while this slice was built, so the sign-in
was exercised through the bridge-shape and credential-store tests rather than
against a live server. The row for other provider sign-in methods is marked
adapted rather than done: Subsonic signs in with a server, a name, and a
password, while the commercial providers of Phase 5 bring their own flows.

### Phase 4.2 — the Jellyfin provider

A Jellyfin server now works on Android the same way a Subsonic server does. A
listener can connect a server with an address, a name, and a password, and the
whole library that server serves is browsable, searchable, and playable.

The provider is the same crate the desktop app uses. Its desktop-only parts —
the engine's playback path, the sound decoder, the remote control, and the
lyrics source that reads the server's own words — are behind the crate's
`desktop` feature, so the Android build never compiles them. What the Android
build gets is the catalogue client and one new method,
`JellyfinClient::authorization`, which hands the player the header that carries
the server's access token.

A Jellyfin server keeps its access token out of the stream address, so the
player needs the header that carries it. The Android source resolver asks the
client for that header and hands it to Media3 with the address. The header is
made afresh for every song and is never kept.

The server also keeps one token per device id, so the phone names itself: the
app works out a device name from the phone and keeps a device id with the
credential, so the server shows the same device after a restart and the token
that belongs to it is still the one in use.

The account is opened through the same provider-neutral session contract
the Subsonic account uses. The Subsonic-specific bridge operations became
operations about a provider account rather than about one provider:

- `nativePrepareAccountSession` validates an address, a name, a password, and a
  device against the server named in the request, and keeps the opened session
  aside without changing the active provider;
- `nativeCommitAccountSession` makes the prepared session the active one, once
  the app has written the credential to its own encrypted store;
- `nativeDiscardPreparedAccountSession` drops a prepared session the app could
  not commit;
- `nativeSignOutAccount` signs out of one provider account and returns to the
  YouTube guest session.

Every self-hosted provider now keeps its own credential: the app's encrypted
store names one file and one Keystore key per provider, so a Jellyfin sign-out
never touches a Subsonic account. The Settings screen draws one card per
provider with its own connection, its own stored account, and its own sign-out,
and the app restores the first stored account it finds at startup.

A fixed catalogue is read as the whole catalogue: the library tabs show every
song, release, artist, and playlist the server serves, which is what the
desktop app's Jellyfin library page shows as well.

No Jellyfin server was available while this slice was built, so the sign-in was
exercised through the bridge-shape, the credential-store, and the emulator
passes rather than against a live server: the provider list names Jellyfin, the
connection dialog asks for the server's address, and a server that cannot be
reached is reported as a network failure with no credential left behind.

The desktop app's Jellyfin remote control stays on the desktop: the crate's
remote module is behind the `desktop` feature, so the Android build has no
remote control to offer.

### Phase 4.3 — the Plex provider

A Plex account now works on Android. A listener signs in at plex.tv in their own
browser, approves the code Sonora shows, and then picks the server and the music
library the account reads. Everything that server serves is browsable,
searchable, and playable.

Plex signs in through a browser rather than with an address and a password, so
the app drives the sign-in and the native runtime keeps the pin. Four bridge
operations carry it:

- `nativeStartPlexSignIn` asks plex.tv for a pin and answers with the code and
  the address the code is approved at;
- `nativePlexSignInStatus` answers where the sign-in stands: waiting for the
  approval, choosing a server, choosing a music library, or ready;
- `nativeChoosePlexServer` and `nativeChoosePlexSection` record the listener's
  choices and answer with the new state.

The pin, the code, the account token, and the choices live in the native runtime
while the sign-in runs. Once the account is open, the runtime hands the app the
credential Plex wrote, and the app keeps it in the same encrypted per-provider
store the other servers use. The account is then made active with the existing
`nativeCommitAccountSession`, `nativeDiscardPreparedAccountSession`, and
`nativeSignOutAccount` operations, so the browser flow needed no new commit path.

Plex lists every client that signed in by its identifier, so one install keeps
one identifier for good: the runtime keeps it beside the app's private files and
the phone names itself after its own maker and model, which is what the server's
device list shows.

The provider is the same crate the desktop app uses. Its desktop-only parts —
the engine's playback path, the sound decoder, the server's own lyrics source,
and the credential files the desktop keeps — are behind the crate's `desktop`
feature, so the Android build never compiles them. What the Android build gets
is the catalogue client and a portable sign-in flow, `plex::link`, that the
desktop provider and the Android runtime share: the pin, the server list, the
music libraries, and the opened account are the same steps on both.

A Plex server keeps its access token out of the stream address, so the player
needs the header that carries it. The Android source resolver asks the client
for the server's address and its token and hands Media3 the address with the
`x-plex-token` header. The header is made afresh for every song and is never
kept.

A Plex account's music library is a fixed catalogue, so it is read as the whole
catalogue: the library tabs show every song, release, artist, and playlist the
server serves, which is what the desktop app's Plex library page shows as well.

No Plex server was available while this slice was built, and the emulator
cannot reach plex.tv at all, so the sign-in was exercised through the
bridge-shape, the credential-store, and the emulator passes rather than against
a live account: the provider list names Plex, the card offers the browser
sign-in, the code, the server list, and the library list are read back the way
the runtime writes them, and a sign-in that cannot reach plex.tv is reported as
a network failure with no credential left behind — only the client id and the
device name stay on the phone, and neither of them is a secret.

The desktop app's Plex lyrics stay on the desktop: the crate's lyrics module is
behind the `desktop` feature, so a Plex song's lyrics on Android come from the
public sources, the same level as a Subsonic song's.

### Phase 4.3b — the files on the device

The songs the listener keeps on the device are in the library now, beside the rows a
streaming provider serves, and they play through the same queue and the same player.

Android owns the scan: the platform's media index already knows every song on the
device, so the app reads that index rather than walking a folder. The app asks for
the permission the platform wants — `READ_MEDIA_AUDIO` from Android 13 on, and
`READ_EXTERNAL_STORAGE` before that — and the listener grants it in Settings when
they want their own music. The Settings screen reads the index, reports how many
songs, releases, and artists the device holds, and rescans on request.

The native runtime shapes what the platform knows into Sonora tracks. The
`local` crate gained an `android` feature beside its `desktop` one: the folder scan,
the scan index, the tag editor, the M3U playlists, and playback straight from disk
stay on the desktop, while the shared id rules and a portable catalogue are what
the Android build keeps. The catalogue reads the songs the platform listed and
groups them into releases and artists by the ids the platform gives them, falling
back to the names beside them when it keeps none.

A local song is named by where its file lives — `local:content://…` — so the same
id says which file plays and which release it belongs to. The local rows are
marked by that id rather than by a provider of their own: the streaming provider
that is signed in keeps owning the session and the queue, and the files on the
device sit beside its rows.

One bridge operation carries the scan: `nativeSetLocalLibrary` takes the songs the
platform listed and answers with the counts the catalogue now holds. The library,
the search, the release pages, the artist pages, the song page, and the source a
song plays from all read that one catalogue, so the library, the search, and the
player never disagree about what the device holds.

A local source is its own kind beside HTTP, HLS, and DASH: it carries the address
the platform keeps the file at rather than a signed address, and Media3 opens it
through the default data source, which reads both the network and the device's own
files.

The library can be narrowed to the files of the device or to the streaming rows
with the filter chips above the tabs.

The desktop's own local provider is untouched: it still scans the folder the
listener chose, still edits the tags of the files it holds, and still plays them
through the desktop's engine.

### Phase 4 — self-hosted and local providers
- add Subsonic, Jellyfin, Plex, and local providers behind the same session
  contract; Subsonic landed with Phase 4.1, Jellyfin with Phase 4.2, Plex
  with Phase 4.3, and the files on the device with Phase 4.3b;
- map MediaStore/SAF local files into Sonora tracks; the MediaStore scan landed
  with Phase 4.3b;
- merge local and streaming library sections; the merged library landed with
  Phase 4.3b;
- support server selection, multi-library selection, and offline server mode.

### Phase 5 — commercial provider accounts

- add Spotify, Apple Music, Tidal, Deezer, and SoundCloud one provider at a
  time; Tidal landed with Phase 5.1, SoundCloud with Phase 5.2, and Deezer with
  Phase 5.3;
- split each provider's desktop-only transport or playback dependencies behind
  feature flags;
- implement each provider's Android-safe authentication flow;
- register the provider's optional capabilities explicitly.

A provider is complete only when its account, library, detail, playback, and
sign-out paths work on Android, not merely when its catalogue opens.

### Phase 5.1 — the Tidal provider

A Tidal account now works on Android. A listener signs in at Tidal in their own
browser, approves the short code Sonora shows, and the account is ready. The
catalogue the account holds is browsable, searchable, and playable.

Tidal's device flow is the cleanest of the commercial providers: the app asks
Tidal for a code, shows it, and waits while the listener approves it in a
browser. Nothing about the flow needs a WebView or a cookie, so the app opens
the approval page in the browser the listener already trusts.

Two bridge operations carry the sign-in:

- `nativeStartTidalSignIn` asks Tidal for a code and answers with the code and
  the address the code is approved at;
- `nativeTidalSignInStatus` answers where the sign-in stands: waiting for the
  approval, or ready with the credential Tidal wrote.

The code, the poll, and the device secret live in the native runtime while the
sign-in runs. Once the account is open, the runtime hands the app the credential
Tidal wrote, and the app keeps it in the same encrypted per-provider store the
servers use. The account is then made active with the existing
`nativeCommitAccountSession`, `nativeDiscardPreparedAccountSession`, and
`nativeSignOutAccount` operations, so the browser flow needed no new commit path.

The listener has to leave the app to approve the code, and the platform may take
the screen away while they are gone, so the sign-in is kept by the native
runtime rather than by the screen that started it. The Settings screen asks the
runtime where the sign-in stands when it comes back, and picks the same code up
again without opening the browser a second time. A sign-in the listener closes
is left behind for good, so it does not come back on its own.

Tidal renews its own session while it plays, and only the owner of a credential
may write it. The client now hands a renewed credential to whoever asked for it
through one renewal hook, and the Android runtime keeps the current credential
for the account. The app asks for it after every source it resolves and after
every sign-in, and writes it back into the encrypted store when it changed, so
a rotated refresh token survives the next start.

The provider is the same crate the desktop app uses. Its desktop-only parts —
the engine's playback path, the sound decoder, the browser that opens the
approval page, and the credential files the desktop keeps — are behind the
crate's `desktop` feature, so the Android build never compiles them. What the
Android build gets is the catalogue client and a portable device flow that both
the desktop provider and the Android runtime share.

A Tidal stream address is signed by Tidal itself and asks for no header, so the
player needs nothing but the address. Hi-res arrives as DASH segments rather
than one file, which Media3 does not read as a single stream, so a hi-res track
is asked for again as the lossless file behind it.

The loudness a track is normalised to moved out of the engine crate and into the
shared `music` crate, so a provider can report a track's level without dragging
in the desktop sound path. The engine re-exports it, so the desktop code reads
the same name it always did.

A Tidal song's lyrics come from the public sources, looked up by their Tidal id,
which is the level the desktop app uses for a provider whose own catalogue has no
words of its own.

### Phase 5.2 — the SoundCloud provider

A SoundCloud account now works on Android. A listener signs in at soundcloud.com
in their own browser and hands the session's cookies over, and the account is
ready. The catalogue the account holds is browsable, searchable, and playable.

SoundCloud has no device flow and no token the listener can copy out of a page,
so the sign-in is the session itself: the `oauth_token` cookie, the refresh
cookie that renews it, and the anti-bot cookie the site sets. The listener signs
in at soundcloud.com and pastes the `Cookie` header of that session into the
app, which hands it to the native runtime. SoundCloud itself decides whether
those cookies sign in, so a session that was never signed in is refused rather
than kept.

The import is a provider-neutral app flow rather than a SoundCloud one. A
provider that signs in with the cookies of a browser session says so in its
descriptor, with the `cookie` sign-in method, and the provider card then offers
the import. The app prepares the account with the existing
`nativePrepareAccountSession`, asks the runtime for the provider's own
credential with `nativeAccountCredential`, keeps it in the same encrypted
per-provider store the servers use, and makes it active with the existing
`nativeCommitAccountSession`. Nothing above the composition root knows what a
SoundCloud credential holds.

The provider is the same crate the desktop app uses. Its desktop-only parts —
the engine's playback path, the sound decoder, the HLS reader that seeks through
a playlist itself, the Widevine host, the browser window, and the credential
files the desktop keeps — are behind the crate's `desktop` feature, so the
Android build never compiles them. What the Android build gets is the catalogue
client, the credential it keeps, and a portable way to ask for the address of a
stream.

A SoundCloud stream is a media playlist, and Media3 reads one when the media
item says so. The bridge therefore carries a source kind of its own, `hls`,
beside the direct `http` one, and the player opens a source of that kind with
the HLS module. The playlist is signed by SoundCloud and lets expire, so it is
made afresh for every song and is never kept.

A protected SoundCloud release streams only under Widevine, which the Android
build cannot open yet; the app refuses such a track with a clear message rather
than playing silence. Android `MediaDrm` and the licence handling it needs land
with Phase 6, together with Apple Music.

SoundCloud renews its access token and its anti-bot cookie as it goes, and only
the owner of a credential may write it. The client hands a renewed credential to
whoever asked for it through one renewal hook, and the Android runtime keeps the
current credential for the account, so the app writes it back into the encrypted
store when it changed and a rotated refresh cookie survives the next start.

A SoundCloud song's lyrics come from the public sources, looked up by their
SoundCloud id, which is the level the desktop app uses for a provider whose own
catalogue has no words of its own.

### Phase 5.3 — the Deezer provider

A Deezer account now works on Android. A listener signs in at deezer.com in
their own browser and hands the session's cookies to the app, and the account is
ready. The catalogue the account holds is browsable, searchable, and playable.

Deezer has no device flow and no token the listener can copy out of a page, so
the app offers the same provider-neutral import it offers SoundCloud: the
listener pastes the `Cookie` request header of the browser session, the app
hands it to the native runtime, and Deezer itself decides whether the session is
good. Nothing about the flow is Deezer-specific above the composition root.

The provider is the same crate the desktop app uses. Its desktop-only parts —
the engine's playback path, the sound decoder, the vault, and the credential
files the desktop keeps — are behind the crate's `desktop` feature, so the
Android build never compiles them. What the Android build gets is the catalogue
client, the credential it keeps, the stream address it asks for, and the
decryptor of the body that address serves.

A Deezer stream is a file the account's plan licenses, and the body arrives
encrypted in Deezer's stripes: every third block of two thousand and forty-eight
bytes is encrypted, each block starting its own cipher chain from the same
initialization vector. Media3 reads a plain body, so the bridge carries a
source kind of its own, `encrypted`, beside `http`, `hls`, and `local`, with the
name of the cipher and the key the body is decrypted with. The Android player
opens a source of that kind through a source adapter that decrypts the stripes
as the body lands, and the player itself only ever sees audio. The key lives as
long as the source does and is never persisted.

Deezer renews its `arl` cookie as the session goes, and only the owner of a
credential may write it. The client hands a renewed credential to whoever asked
for it through one renewal hook, and the Android runtime keeps the current
credential for the account, so the app writes it back into the encrypted store
when it changed and a rotated cookie survives the next start.

A Deezer song's lyrics come from the public sources, looked up by their Deezer
id, which is the level the desktop app uses for a provider whose own catalogue
has no words of its own.

### Phase 6 — discovery and detail parity

- add typed search results, suggestions, history, genres, releases, picks,
  shelves, radio stations, and radio playback; the typed results, the
  suggestions, the best match, and the search history landed with Phase 3.6;
- complete album, artist, playlist, song, user, genre, and shelf destinations;
- add capability-gated covers, biography, credits, waveform, statistics,
  comments, and related content; the comments landed with Phase 3.13.

### Phase 6.1 — browse, shelves, and editors' picks

A listener can now browse the selected provider's catalogue by category. The
search screen offers a Browse entry when nothing has been typed yet, the way the
desktop's search screen offers its own, and the browse page lists the provider's
categories as a grid. A category opens a page of shelves: what the provider
featured, then every shelf in turn, with the songs of a shelf as rows and the
releases, playlists, artists, and categories of a shelf as cards.

The bridge now carries the page a shelf's heading opens. `music::GenreSection`
already named it, and the home feed and the browse pages now say so on the
wire, so a shelf that the provider can show in full is a tap away rather than
the rest of it being out of reach. The page of what the provider's editors
picked as new is a page of the same shape, so it is read and drawn the same
way.

Both new pages come from the provider's own capability rather than from the
bridge naming them. `music::features::ShelfPages` serves a shelf in full and
`music::features::EditorsPicks` serves the editors' page; a provider that
keeps neither refuses the page, and the browse page names the editors' page
only when the provider has one. The catalog cards of the home feed open a
category when they hold one, so the categories a provider offers are reachable
from the feed as well as from the browse page.

### Phase 6.2 — the songs a provider marks as made by AI

A listener can leave the songs the provider marks as made by AI out of the queue,
the way the desktop does. The setting sits beside the one that skips the parts of
a song that are not music, and it appears only for a provider that keeps marks
of its own, so a provider that marks nothing is asked nothing.

The marks come from the provider's own capability, `music::features::AiMarks`,
and the bridge reads them with `nativeAiMarkedTracks`. The songs of the queue
travel to the bridge as they are, so the provider judges them by the same facts
it judges them by on the desktop: the channel that made a song, the release it
sits on, or the mark it carries itself.

The song that plays stays, so a song started on purpose plays to its end, and
only the stretch coming up is asked about — a hundred songs at a time, as the
desktop asks. What the provider said is kept, so a song is asked about once, and
a provider that cannot answer leaves the queue as it is and is asked again once
the queue has moved on. A file of the listener's own music and an internet radio
station are no song of the provider's, so neither is asked about.

YouTube Music marks no song itself, so its marks come from the two community
lists the desktop reads. Those lists are now part of the Android build too, so
the setting appears for a YouTube Music session and the songs a listed channel
made stay out of the queue.

### Phase 6.3 — internet radio stations

A listener can tune in to an internet radio station, keep the stations of their
own, and import the station list another player wrote. The stations live on the
Radio page, which the library opens, and a station plays by the address it names.

The stations of the app's own are kept in the app's private storage, so they play
with any provider and no other app can read them. A provider that keeps stations
of its own, such as a music server, is asked for those as well, and they follow
the app's own on the page. A new station goes to the provider when the provider
keeps stations and to the app otherwise, which is where the desktop puts it too.

The stations of a provider come from the provider's own capability,
`music::features::RadioStations`, so a provider that keeps none is never asked.
The bridge reads them with `nativeRadioStations` and changes them with
`nativeAddRadioStation`, `nativeEditRadioStation`, and `nativeRemoveRadioStation`.

A station plays by the address it names, so the bridge resolves it without
asking the provider: a station that names a stream is handed to the player as it
is, and a station that names a `.m3u` or a `.pls` listing has the listing read
and the stream it names played. A list another player wrote is read with the
parser the desktop reads those with, so the same file lists the same stations
here as it does there.

The desktop weaves the notes a station sends about what it plays into the audio
and shows the song that is playing now. The Android player reads the audio
itself and has no way to ask for those notes, so a station shows its own name
while it plays.

### Phase 6.4 — what an artist is about, and their favourite songs

An artist page says what the artist is about. The page holds a card with the
artist's picture and a few lines of the biography, and the card opens the whole
of it in a dialog, so a long biography does not push the rest of the page away.

The card is only there for a provider that keeps biographies. The capability
comes from the provider's own feature set, so a provider without one is never
asked, and an artist of the listener's own files has no biography to show.

A provider may mark the words inside a biography with `<i>` tags, as Apple does.
The tags are not shown; the words inside them are drawn slanted, the way the
desktop draws them, and a tag that is never closed is dropped rather than shown.

The page also opens the songs the listener favorited by that artist, in a dialog
of their own, so the favorites do not have to be looked for in the library. A
song belongs to an artist by the id the provider gave that artist, so a song with
no artist of its own belongs to nobody. A file of the listener's own music is not
in the provider's library, so the provider cannot take it back out of it, and the
dialog leaves it alone.

The desktop plays the whole collection of favorites when one of them is pressed.
The Android player replaces its queue with the song that was pressed, as it does
everywhere else, so the favorites are a list to pick from rather than a queue to
start.

### Phase 7 — library editing parity

- add playlist creation, renaming, deletion, cover, visibility, and reorder;
- add playlist folders, smart playlists, pins, and add-to-playlist flows;
- add local metadata editing and scoped file deletion.

The home page of a provider was fixed with Phase 7.3, which reads the whole home
feed rather than its first lot, the pinned rows arrived with Phase 7.4, and the plays
a provider counted arrived with Phase 7.5.

The songs a provider marks as made by AI arrived with Phase 6.2, which leaves them
out of the queue.

### Phase 7.1 — the cover of a playlist

A listener can give a playlist of their own a picture of their own as its
cover, and take it off again. The picture is chosen with the platform's own
picker, read as bytes, and handed to the provider, which squares it and sends
it on the way the desktop does. A picture too large to hold is refused before it
reaches the provider.

The picture crosses the native boundary as bytes rather than as a word, since a
cover is a picture and not a word. The bridge carries the cover the playlist
shows afterwards, so the page redraws with the picture the provider kept rather
than with the one that was picked.

The change comes from the provider's own capability, so a provider that keeps
no covers of its own refuses it, and the menu names the cover only for such a
provider.

### Phase 7.2 — the folders of a library

A listener who files playlists into folders sees the same tree on Android as on
the desktop: the playlists of the library first, then the folders that sit beside
them, each folder opening onto the playlists and the folders inside it.

The tree comes from the provider's own `PlaylistFolders` capability, and the
changes come from its `FolderEdits` capability, so a provider that keeps no
folders is never asked for them and the library reads as it always did. A folder
can be made, renamed, and deleted, and a playlist or a folder can be moved into
a folder or taken back out to the top level.

The outline crosses the native boundary as a tagged row: a playlist by the id the
provider knows it by, or a folder by its id, its name, and the rows inside it.
The kind says what the row is, so the app never has to read an id to learn what
it is looking at. The folders in the picker are named by the path that leads to
them, so two folders of the same name are told apart.

### Phase 7.3 — the home page of a provider

The home page shows the shelves the provider serves. It reads the provider's
home feed to its end and keeps the last lot, which is the whole page.

Every lot of a home feed is the whole feed so far, so the last lot is the whole
page. Reading only the first lot was wrong for a guest session in particular:
YouTube opens its page with the shelves that belong to a signed-in listener —
Listen again, From your library, Recaps and Quick picks — and a guest has none
of them, so its first lot carries nothing at all and the shelves arrive only in
the last one. The desktop reads the feed the same way, so both now show the same
page.

The wait covers the whole feed rather than its first lot, since the whole page is
read before it is shown.

### Phase 7.4 — the pinned rows

A listener can pin a release, an artist, a playlist, or a song, and the pins are
listed on a page of their own, which the library opens.

The pins live in the app's own store, below the app's private directory, and every
provider account keeps a list of its own, so switching accounts shows the pins of the
account in use. The list has no limit of its own, so a row joins it at once.

The desktop keeps the pins in its sidebar, so Android puts them on a page of their
own that the library opens. The files the device holds are not pinned, since the
pinned list belongs to a provider account and a file of the listener's own belongs
to no account.

A provider that keeps pins of its own is told about every change through the
`pins` capability, and the rows it pinned elsewhere join the list. A provider that
turned a change away — for holding too many already, or for the row sitting outside
its library — keeps the pin in Sonora's own list, which is what the desktop does. A
provider that refused the change outright puts the row back the way it was.

The bridge reads the provider's own pins with `nativePinTargets` and changes one with
`nativeSetPinned`. The kind says what is pinned, since a playlist and a release are
told apart by the provider, and a kind that names nothing is refused by name.

### Phase 7.5 — the plays a provider counted

A song page says how many times the provider counted it, and the songs of a release or
an artist say the same under their names, the way the desktop keeps them in a column
of their own.

The count comes from the provider's own track, and a song that comes without a count of
its own takes the one the release gives it — but only for a provider that counts plays
at all, so the others are asked for nothing. A provider that keeps no count says
nothing on the page rather than a zero.

### Phase 7.6 — the rules of a smart playlist

A playlist the provider fills from rules can be written on Android the way the desktop
writes it. The editor offers the fields and the operators the provider takes, so a rule
the listener writes is one the provider already accepts, and the value takes the shape
its operator takes: a truth value is a toggle, a range is two numbers, and everything
else is one text the provider reads.

The rules are the desktop's own model, not a second reading of it. The bridge reads a
playlist's rules with the shared `music::smart` shapes and writes them back the same
way, so a ruleset written here and a ruleset written on the desktop mean the same to
the provider.

A part of the tree the editor cannot show is kept rather than lost. The editor changes
the conditions of the top group, and the groups inside it and the rules the app does not
know are written back as the provider had them, so an edit never drops a rule the
listener cannot see.

A provider that keeps no smart playlists is never asked for any, so the button that
opens the editor is only there for the providers that take one — a music server such as
Plex or Subsonic.

The editor was checked against the shared rules model rather than against a live music
server, since no server was reachable from the emulator that runs the checks. The
rules the bridge writes are the same ones the desktop writes, so a ruleset made here
means the same to the server as one made there.

### Phase 8 — persistent playback and media features

- persist queue snapshots and restore them by re-resolving sources; the queue
  snapshot and the restore landed with Phase 3.7;
- add similar tracks, radio continuation, quality selection, SponsorBlock, and
  AI-mark filters; the quality selection landed with Phase 3.8 and the sponsor
  reads with Phase 3.12;
- add downloads, offline mode, keep-played cache, and cache controls; the cache
  landed with Phase 8.1 and the downloads with Phase 8.2;
- add loudness normalization; it landed with Phase 8.3;
- add the Android equalizer and system route integration where supported.

### Phase 8.1 — the songs that are kept

A song that is played is kept on the device, so playing it again downloads
nothing. The songs live below the app's own directory, where no other app can
read them and where they leave with the app.

The listener chooses what is kept. The switch in the Playback card turns the
keeping on and off, and the slider beside it says how much room the kept songs
may take, from one to sixty-four gigabytes as the desktop offers. The songs
played longest ago make room first when the cache is full.

Turning the switch off takes the kept songs away at once, even while nothing is
playing, so the choice the listener makes is the one that holds.

A song is kept under a name of its own rather than under the address it was
fetched from. A provider signs every address afresh, so an address would never
be found again; the name is made of the account, the song and the shape of the
stream, and it is shortened to a digest, so no signed address, no header and no
key is ever written down.

Only a song the provider streams over plain HTTP is kept. A file of the
listener's own music is already on the device, a body that arrives encrypted
cannot be kept without the key that opens it, and a radio station sends its
audio as it plays it rather than a song that is over.

The cache belongs to the app rather than to the playback service, so a song that
is playing is never left reading a folder that was taken away under it, and the
setting takes effect whether or not anything is playing.

The cache was checked on the emulator that runs the checks: a song that played
was kept, the kept songs were still there after the app was started again, and
turning the switch off took them away. The guest YouTube streams were refused
by the service with a 403 while the checks ran, with the cache on and with it
off alike, so that refusal is the service's answer to the emulator rather than
anything the cache did.

### Phase 8.2 — the songs that are downloaded

A song the listener asks for is fetched and kept on the device, so it plays
again with no network at all. The songs live below the app's own directory,
where no other app can read them and where they leave with the app.

The song menu of a row offers the download, the stopping of a download that is
on its way, and the taking away of a song that is already on the device, the
way the desktop's download tile does. An album or a playlist page offers the
same for every one of its songs at once. The page of downloads says what is on
its way, how much of it has arrived, and what is already on the device, and it
says how much room the kept songs take.

A download belongs to the account it came from. The provider, the account and
the profile are part of the name of the folder the files are kept in, and that
folder is named by a digest, so the folder does not say which account it
belongs to. A song of one account is never played for another, even when both
accounts hold the same provider id.

Only a song the provider streams over plain HTTP is downloaded. A file of the
listener's own music is already on the device, a body that arrives encrypted
cannot be kept without the key that opens it, and a stream that arrives as a
playlist of pieces is not one file. A song the provider will not hand over is
refused with a word rather than kept in pieces.

Two songs are fetched at a time, so the line of downloads stays busy without
starving a song that is playing. A provider that answers with too many requests
or with a temporary failure makes the app wait before it asks again, and the
wait is shared by the whole line. A body that does not arrive whole leaves
nothing behind: the body is written beside the file it will be and only takes
its place when all of it has arrived.

A downloaded song plays from the file on the device. The player is given the
file rather than the address the provider signed, so the song plays with the
network off, and a queue that is brought back after the app was closed is
brought back from the files as well.

The downloads do not leave the app's own directory. The desktop keeps its
downloads as plain files another program opens, and its vault keeps the songs
that were played under a key; neither is carried over, since the app's own
directory already keeps the songs away from every other program, and a
provider that cannot hand its audio over is refused rather than unlocked.

The downloads were checked on the emulator that runs the checks: a song was
downloaded from its menu, the file was found below the app's own directory in
the folder of the account it came from, the page of downloads named it with
the room it takes, and the song played from the file with the network closed,
both when it was started by hand and when a queue that held it was brought
back after the app was closed. Taking every download away left the device
without the files and the index empty, and a body that was still arriving when
the app was taken away left nothing behind.

### Phase 8.3 — the loudness of every song

Every song can play at the same loudness. The switch in the Playback card
turns the normalizing on and off, and the sound of the song that is playing
changes at once. The desktop applies the same rule to the next song it plays,
so a song that starts on one and stops on the other is heard at the same level
either way.

The rule is the desktop's own, and it lives in the shared `music` crate: a loud
song is turned down to the level every song aims at, and a quiet one is raised
only as far as its peak leaves room for, so normalizing never clips a song that
did not clip already. A song whose peak is unknown is never raised, since
nothing says how far it can go. The desktop engine and the Android player both
ask the same type for the gain, so a song plays at the same loudness in either.

The provider says how loud a song is, and the app does not measure it itself.
YouTube says how loud a stream plays, Deezer and Tidal report the level of the
track, Subsonic and Jellyfin report the gain their server measured, and Plex
reports either the level it analysed or the gain in the file's own tags. A
provider that says nothing about its loudness plays as it is, and so does a
song of the listener's own music, whose platform index carries no level.

The gain is made to the sound rather than to the volume of the device. The
player carries a processor in its sound path that multiplies the samples with
the gain, which is why a quiet song can be raised as well as a loud one turned
down. The processor sits in the path whether the normalizing is on or off, and
the gain is one while it is off.

A song the listener downloaded keeps the level the provider gave it, so it plays
at the same loudness with no network at all. A queue that is brought back after
the app was closed keeps it too.

The normalizing was checked on the emulator that runs the checks. A song the
provider measured at -6.71 LUFS played at a gain of 0.432, which is the level
the desktop's own rule gives for that measurement, and the song kept playing
while it played at that gain. Turning the normalizing off while the song was
playing took it back to a gain of one at once. A song the provider says nothing
about, and a song quieter than the level every song aims at with no peak to
say how far it may be raised, both play as they are.

### Phase 9 — lyrics, scrobbling, and social

- port lyrics lookup, parsing, ranking, and romanization without GPUI; the lookup
  landed with Phase 3.3 and the two sources Android was missing with Phase 9.1;
- add the full lyrics sheet and karaoke rendering;
- add scrobbling accounts and resilient backlog handling; the accounts, the
  backlog and the card that links the services landed with Phase 9.4;
- add comments, timed comments, likes, writing, and reposts where supported; the
  comments landed with Phase 3.13, the likes, writing and replies with Phase 9.2,
  and the reposts wait for the slice that brings them;
- add Spotify Jam and Sonora Sessions after their account foundations exist.

### Phase 9.1 — the two lyrics sources Android was missing

Android asks every lyrics source the desktop asks, except the ones a provider
of its own serves. Kugou and NetEase joined the others: the two Chinese
services are asked last and start switched off, the way they do on the desktop,
and a listener who wants them turns them on in the lyrics card.

A source that is turned off keeps its place in the order, so turning it back on
does not move it, and the order the listener put the sources in is the order
they are asked and the order two sheets of a kind are ranked in.

Turning every source off now means what it says. The app sends the list of
sources it wants asked, and an empty list is a listener's choice rather than a
request for the defaults, so nothing is asked and no sheet is shown. Before
this, an empty list was read as a request for every source, and a listener who
had turned them all off still got sheets.

The sources of a provider are still the desktop's own, so a Subsonic, Jellyfin
or Plex song has no lyrics of its own on Android and is looked up in the public
sources like any other song. That is why the row is adapted rather than done.

This was checked on the emulator that runs the checks. The lyrics card lists
all six sources, the two Chinese ones start switched off and keep their place
at the end of the order, and turning one on keeps it there and asks it. A song
played with Kugou turned on came back with its sheet from Unison and with two
sheets from Kugou, which are now numbered, so two sheets of one source are told
apart.

### Phase 9.2 — taking part in the comments

A listener can now like a comment, write one, answer one and delete one of
their own, on the song page, the way the desktop app does.

The actions come from the provider's own capabilities, `music::features::
CommentLikes` and `music::features::CommentWriting`, so the bridge never names
a service and a provider that keeps no comments of its own is never asked. The
Android app asks for those capabilities by name, `comment_likes` and
`comment_writing`, and offers the likes, the field and the replies only to a
provider that has them.

A like is shown at once and put back as it was when the provider refuses it,
the way the desktop app does it. A comment comes back from the provider as the
song now lists it, so it lands where it belongs without reading the listing
again: a reply goes under the comment it answers and a comment of its own goes
first. The moment a comment is left at is the one the song is at when it plays,
and the start of the song when it does not.

A comment the listener wrote is the one they may delete, which the app knows
from the provider's own account id against the id of whoever wrote the comment.
The comment it answers travels back to the provider in the parts a reply is
made of, including what a reply starts with, so the reply names whoever wrote
the comment it answers.

Only SoundCloud offers these today among the providers on Android, and it needs
a signed-in account, so this was checked with the bridge's own tests rather
than against a live account.

This was checked on the emulator that runs the checks. The song page of a guest
session shows the comments of the song and nothing else: no like beside a
comment, no answer to one, no field to write one, and no way to delete one,
because that session neither counts likes on comments nor takes comments. The
bridge refuses the same three requests by name, and the refusals are read on
the device itself, so the boundary is known to carry them.

`android/app/src/test/java/org/sonora/app/ui/detail/CommentOwnershipTest.kt`
pins whose comment a listener may delete and what a reply carries,
`android/app/src/test/java/org/sonora/app/ui/detail/CommentPlacementTest.kt`
pins where a written comment lands,
`android/app/src/test/java/org/sonora/app/core/CommentWireTest.kt` pins the
wire shape of a comment and of the request that writes one,
`android/app/src/test/java/org/sonora/app/core/AndroidOperationsTest.kt` pins
that the actions are only offered to a provider that has them, and
`android/app/src/androidTest/java/org/sonora/app/core/CommentBridgeTest.kt`
pins the refusals on the device.

### Phase 9.3 — the public cover of a song

A song can now be given a cover anyone may fetch, the way the desktop app does it for
the songs it shares. The song page's more-options menu opens a sheet that looks a
cover up in the public catalogues by name, or takes a picture from the device and
uploads it, and answers with an address the listener can copy or hand to someone
else.

The lookup carries the names of the song rather than a provider's id, since a song
of the listener's own files belongs to no provider and the core cannot ask one about
it. The names go through the `music::Track` the desktop builds, so the rule the
core reads by — an album when the song names one, the title otherwise, and the
first artist — is the same on both apps.

The `artwork` crate is the desktop's own, made portable: its HTTP client is the
shared one of the `music` crate, so Android verifies certificates with the platform
rather than with a certificate bundle of its own.

A picture is read into the app's own cache before the core sees it, since a picture
the listener picked lives in the gallery, where the app may not read it again later,
and is refused when it is larger than the 40 MB the desktop's own covers allow.

Only a cover found by name is kept as the cover of the song. An uploaded one lives
at the cover server for a few hours only, so it is offered as an address and not
kept: an address that dies is worse than none. The address of a found cover is kept
below the app's own private directory and is the cover the song page and the player
show from then on. The system's own controls keep the cover the provider names, as
they did before.

There is no setting for the cover server, since the desktop's one is for its own
Discord cover server; Sonora's own cover server is used instead.

This was checked on the emulator that runs the checks. The song page of a guest
session offers the public cover in its more-options menu, and the sheet it opens
looks a cover up by name and answers with the address anyone can fetch it from. A
picture taken from the device is read into the app's own cache, uploaded, and
answered with an address that lasts a few hours, which the sheet says and offers
to copy or share without keeping. A song no catalogue has a cover for says so
rather than failing. A cover found by name is kept below the app's own private
directory, and the song page and the player show it from then on.

`android/app/src/test/java/org/sonora/app/ui/detail/CoverRulesTest.kt` pins what
the app does with what the core answered,
`android/app/src/test/java/org/sonora/app/core/CoverWireTest.kt` pins the wire
shape of a lookup and of an answer,
`android/app/src/androidTest/java/org/sonora/app/core/CoverStoreTest.kt` pins how
the chosen cover is kept, and
`android/app/src/androidTest/java/org/sonora/app/core/CoverBridgeTest.kt` pins the
bridge's refusals on the device.

### Phase 9.4 — scrobbling

A listener can now send what they play to Last.fm, Libre.fm, ListenBrainz, Maloja
and teal.fm, the way the desktop app does.

The rules of a listen are the desktop's own, in the portable `scrobble` crate: the
`Tracker` that knows how long a song really played, the `Threshold` that says how
much of it has to play, the `Backlog` that keeps the listens that have not reached
their service yet, and the `Service` trait every service answers to. The desktop's
`state::Scrobbling` now sits on the same pieces, so a song is heard at the same
moment on both apps and the backlog survives a restart on both.

The accounts belong to the app, not to the core. They are kept encrypted by an
Android Keystore key below the app's no-backup directory, the way the provider
accounts are, and the core is handed them when the app starts, so a service that was
linked in an earlier session keeps working without being linked again. The core
holds the rows, the play in hand and the backlog, and the app holds the accounts and
the settings.

The bridge offers one row per service, the way the desktop's card does. A service
that is approved in a browser opens its approval page in the phone's own browser and
the app asks the core where the link stands until it is ready, so the listener may
leave the app and come back to it. A service that takes a token, a key or a password
is linked at once. The browser callback comes back to `127.0.0.1:8990` on the phone
itself, which is where the audioscrobbler family expects it.

The player tells the core what it is doing: a song began, it moved, or it ended. A
song the listener moved on from is a skip and one that ran out is not, and the
provider that served the song hears about the play as well, the way the desktop
does. A provider the listener asked to keep out of the linked services, because it
scrobbles to Last.fm on its own, still hears about its plays but the linked
services do not, so no listen is counted twice.

The rule of a listen is a setting of the app rather than a hand-edited file, so a
phone can change it: the share of a song that has to play, and whether four minutes
count however long the song is. The share is held within the range every service
accepts, so a rule can only be made stricter than Last.fm's own.

There is one difference from the desktop: the ISRC of a song is not carried on
Android, so ListenBrainz finds the recording through its own MusicBrainz lookup
rather than through the recording's code.

This was checked with the bridge's own tests and on the emulator that runs the
checks. The settings card lists the five services, says how each one is linked, and
asks for what a service needs before it can be linked. A service that needs a key
opens its own field for it, a service that takes a token asks for the token, and the
rule of a listen shows the share the listener asked for. No account of any of the
five services was available here, so a listen was never sent to one of them; the
link, the settings and the path a listen takes were checked instead.

`android/app/src/test/java/org/sonora/app/core/ScrobbleWireTest.kt` pins the wire
shape of a service, of a link and of an event,
`android/app/src/test/java/org/sonora/app/playback/ScrobbleReporterTest.kt` pins
what the player tells the core, and
`android/app/src/androidTest/java/org/sonora/app/ui/settings/ScrobbleCardTest.kt`
pins the card that links the services.

### Phase 10 — remote playback

- add Google Cast through the official Android SDK;
- add Jellyfin remote control;
- evaluate Spotify Connect as a provider device worker rather than porting the
  desktop UI;
- keep remote playback coherent with the Android notification and queue state.

### Phase 11 — customization, settings, and localization

- build the settings tree from desktop `AppSettings` behavior while keeping
  Android-only preferences separate; the account, playback, lyrics, appearance,
  and about cards landed with Phase 3.9;
- implement theme, typography, motion, lyrics-source, playback, and storage
  preferences; the theme, the lyrics sources, and the playback level landed with
  Phase 3.9, and the rest wait for the phases that bring them;
- generate Android string resources from Fluent sources; the resources and the
  per-app language choice landed with Phase 3.10;
- add TalkBack semantics, large-screen layouts, reduced motion, and hardware
  keyboard support.

The display stays on while the music plays with Phase 11.1, which is the first
of the Phase 11 settings to land beyond the ones that came with Phase 3.9.

### Phase 11.1 — keep the screen awake

The display stays on while the music plays, the way the desktop keeps it awake
while the now playing view is open. The setting sits with the other playback
settings and is on by default, so a listener who leaves the phone playing music
does not have to touch the screen to keep the lyrics in sight.

Android has no way to hold the whole system awake, so the setting is about the
display alone: the platform's own flag is taken while the now playing screen is
open and given back when that screen is left or the listener says otherwise.
The music itself keeps the app alive through its foreground service, so the app
is never suspended while it plays.

### Phase 11.2 — finding a setting, and the notes of a build

The settings tree can be searched by name. The field sits at the top of the
tree, and what it answers for is the name of a setting and the card it lives
in, the way the desktop's search names the page a setting sits on. Choosing a
result opens that card, so the listener lands on the setting rather than on the
list of settings that might hold it.

The About card opens the release notes of every build of the Android app, so
the notes of a new build are one tap away rather than a page of the repository
away.

### Phase 12 — release hardening

- Linux CI now runs formatting, Rust checks and tests, Gradle JVM tests, lint,
  both Android ABI builds, API 26 instrumentation, APK inspection, and artifact
  upload;
- the `android-v*` tag path publishes a debug-signed prerelease with the APK
  and its SHA-256 sidecar; `android-v0.2.0` is the first parity prerelease,
  published from commit `63432dd2` with the APK digest
  `d9447caab5f64e5e7614162696b18cdafc496df1e5a963a3c91d41a9e2d496b7`;
- add an unsigned release build, signing instructions, and a reproducible
  Android App Bundle;
- add crash reporting that is off by default and privacy-conscious;
- complete manual API 26 and current-API passes for phone, tablet, foldable,
  Bluetooth, headset, notification, background, and process-death scenarios;
- publish signed prereleases and a Play Store/F-Droid release track.

## Definition of done for the programme

Desktop parity is complete when:

1. every row in the feature matrix is done, adapted, or explicitly excluded
   with a recorded reason;
2. every provider supported by the desktop app can be connected, browsed, and
   played on Android, with unsupported operations hidden;
3. signed-in account state, library state, settings, and queue survive process
   death;
4. playback remains correct in the background and under audio focus changes;
5. release artifacts are reproducible from CI and install on API 26 and newer;
6. accessibility, localization, and automated checks cover every new UI
   primitive and user-facing flow;
7. the public release notes identify remaining provider or platform limitations
   without claiming desktop-only behavior that Android does not provide.
