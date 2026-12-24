<div align="center">

<img src="design/moviyan.png" width="116" alt="Moviyan" />

# Moviyan

**Every provider. One quiet place.**

A native Android client that searches, streams and downloads from several
providers at once — built with Kotlin and Jetpack Compose.

[![Latest release](https://img.shields.io/github/v/release/MurShidM01/Moviyan?style=flat-square&color=2ea44f&label=release)](https://github.com/MurShidM01/Moviyan/releases)
[![License](https://img.shields.io/badge/license-MIT-2ea44f?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/android-6.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/compose-material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)

[Download](#install) · [Features](#features) · [Providers](#providers) · [Build](#build-from-source) · [Report an issue](https://github.com/MurShidM01/Moviyan/issues)

</div>

---

<p align="center">
  <img src="docs/screenshots/home.png" width="288" alt="Home screen" />
  &nbsp;&nbsp;&nbsp;
  <img src="docs/screenshots/splash.png" width="288" alt="Splash screen" />
</p>

## Features

| | |
| --- | --- |
| **One search, every source** | Query all enabled providers in parallel; partial failures are reported without hiding results. |
| **Real catalogues** | Movies, series, seasons and episode lists with posters, ratings and metadata. |
| **Player built for a phone** | Gesture seeking, double-tap skip, hold for 2x, volume and brightness swipes, lock with auto-hiding controls, in-player resolution switching, PiP, resume prompt, autoplay next. |
| **Plays your own videos** | Ask once for media access, then browse and play everything in your gallery from Library → Local. |
| **Offline downloads** | HTTP range resume, pause/resume, progress notification, and a media-library folder layout. |
| **Your library** | Local videos, watchlist and watch history behind one swipeable segmented control, with Room-backed progress that survives restarts. |
| **Play or download in one tap** | A floating play button starts the best source, and the download sheet queues several mirrors — or a whole run of episodes — at once. |
| **Family mode** | One switch in Settings blurs adult artwork everywhere, answers a tap with a plain explanation, and refuses to play or download it. |
| **Made to look right** | 16 hand-tuned palettes, Material 3 shapes, Space Grotesk type scale, edge-to-edge layout. |

## Providers

| Provider | Source | Notes |
| --- | --- | --- |
| **MovieBox** | JSON API (signed requests) | Widest catalogue |
| **4KHDHub** | HTML scraping | Direct mirrors, up to 4K |
| **Dramachi** | JSON API | Asian dramas and anime |
| **Cinemeta** | Public metadata API | Mainstream titles and IMDb ratings; streams bridge to the enabled providers |
| **Stremio addons** | Addon protocol | Add any manifest URL in Settings |
| **CircleFTP / DhakaFlix** | BDIX intranet | Reachable only on BDIX connections |

Provider switches in Settings drive both search and the home shelves. The app
ships with no bundled media: it is a client for sources you choose to enable.

## Install

Grab the newest APK from [**Releases**](https://github.com/MurShidM01/Moviyan/releases).

| Device | APK | Size |
| --- | --- | --- |
| Most phones (64-bit ARM) | `app-arm64-v8a-release.apk` | ~7.8 MB |
| Older 32-bit phones | `app-armeabi-v7a-release.apk` | ~7.4 MB |
| Emulators (x86_64) | `app-x86_64-release.apk` | ~8.1 MB |
| Anything else | `app-universal-release.apk` | ~17 MB |

Requires Android 6.0 (API 24) or newer. The release build is signed with the
project's debug keystore, which is fine for direct installs from GitHub but
cannot be uploaded to Google Play.

## Build from source

**Requirements:** JDK 21, Android SDK 36 (Build-Tools 37.0.0), Gradle 8.14.4 (wrapper included).

```bash
git clone https://github.com/MurShidM01/Moviyan.git
cd Moviyan
./gradlew assembleDebug      # app/build/outputs/apk/debug/
./gradlew assembleRelease    # minified, signed, split per ABI
```

Add `-Pmoviyan.timezone=Europe/Berlin` if the build host's clock and your
calendar disagree about the date.

## Versioning

Every build carries the date it was produced, so versions sort correctly and
match their release tag.

| Field | Format | Example |
| --- | --- | --- |
| `versionCode` | `YYYYMMDD` | `20261203` |
| `versionName` | `vYYYY.MM.DD` | `v2026.12.03` |

The stamp is generated in `app/build.gradle.kts` and exposed to the app as
`BuildConfig.BUILD_STAMP`. The time zone is resolved from `-Pmoviyan.timezone`,
then `$TZ`, then the phone's `persist.sys.timezone`, then the host default — so
a container clock stuck on UTC still stamps the date the build was made on.

On launch the splash asks GitHub for the newest release. If it is newer the
update is mandatory: the dialog downloads the APK for the device's ABI and hands
it to the system installer without leaving the app.

## Project layout

```text
app/src/main/kotlin/com/aliedu/app/moviyan/
├── MainActivity.kt          single activity, Compose navigation, themed splash
├── MoviyanApplication.kt    process-wide container (database, prefs, downloads)
├── core/                    Cronet/OkHttp networking, text helpers, error copy
├── data/
│   ├── model/               ids, media, releases, bundles
│   ├── provider/            one file per source, MovieBox request signing
│   ├── repository/          provider fan-out, bridging, stream resolution
│   ├── prefs/               DataStore preferences
│   ├── db/                  Room entities, DAOs, library repository
│   └── download/            download engine and foreground service
└── ui/
    ├── state/               MainViewModel, Loadable, update state
    ├── screens/             home, search, details, player, library, downloads, settings
    ├── components/          shared composables
    └── theme/               palettes, type scale, shapes
```

## Engineering notes

- **Failures read like sentences.** Every exception is mapped to human copy in
  `core/ErrorText.kt`; no stack traces, hostnames or HTTP codes reach the UI.
- **Playback survives strict CDNs.** Media streams through Cronet with an OkHttp
  fallback, because several CDNs reject OkHttp's TLS fingerprint with 428/429.
- **Release APKs stay small.** R8 full mode, resource shrinking, compressed
  native libraries and per-ABI splits bring the download from 55 MB to ~8 MB.

## Contributing

Issues and pull requests are welcome. Please keep commits in the
[Conventional Commits](https://www.conventionalcommits.org) style
(`feat:`, `fix:`, `docs:`, `build:` …) and run `./gradlew assembleDebug`
before opening a PR.

## License

Released under the [MIT License](LICENSE).

<div align="center">
<sub>Moviyan does not host, store or distribute any media. It is a client for providers you choose to enable.</sub>
</div>
