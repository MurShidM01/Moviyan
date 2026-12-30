<div align="center">

<img src="design/moviyan.png" width="120" alt="Moviyan logo — open-source Android movie and TV streaming client" />

# Moviyan

**Every provider. One quiet place.**

Moviyan is an open-source **Android streaming and media-library client** for movies, TV series, anime, and Asian dramas. Search multiple providers at once, stream with a gesture-first ExoPlayer interface, download for offline viewing, manage local videos, and keep your watchlist and progress in one polished Material 3 app — built with **Kotlin** and **Jetpack Compose**.

[![Latest Release](https://img.shields.io/github/v/release/MurShidM01/Moviyan?style=flat-square&color=2ea44f&label=release)](https://github.com/MurShidM01/Moviyan/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/MurShidM01/Moviyan/ci.yml?branch=main&style=flat-square&label=CI)](https://github.com/MurShidM01/Moviyan/actions/workflows/ci.yml)
[![License](https://img.shields.io/github/license/MurShidM01/Moviyan?style=flat-square&color=2ea44f)](LICENSE)
[![Android](https://img.shields.io/badge/Android-6.0%2B%20(API%2024)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Gradle](https://img.shields.io/badge/Gradle-8.14.4-02303A?style=flat-square&logo=gradle&logoColor=white)](https://gradle.org)
[![PRs Welcome](https://img.shields.io/badge/PRs-welcome-brightgreen?style=flat-square)](https://github.com/MurShidM01/Moviyan/pulls)

[Download APK](#install) · [Features](#features) · [Providers](#providers) · [Screenshots](#screenshots) · [Build from source](#build-from-source) · [FAQ](#faq) · [Report an issue](https://github.com/MurShidM01/Moviyan/issues)

</div>

---

## Table of Contents

- [Why Moviyan?](#why-moviyan)
- [Screenshots](#screenshots)
- [Features](#features)
- [Providers](#providers)
- [Install](#install)
- [Build from source](#build-from-source)
- [Tech stack](#tech-stack)
- [Project structure](#project-structure)
- [Engineering highlights](#engineering-highlights)
- [Security, privacy & disclaimer](#security-privacy--disclaimer)
- [FAQ](#faq)
- [Troubleshooting](#troubleshooting)
- [Contributing](#contributing)
- [License](#license)

---

## Why Moviyan?

Most streaming apps lock you into one catalogue and one interface. Moviyan is a **source-agnostic Android client**: it fans out a single search across every provider you enable, aggregates releases and mirrors, and gives you one consistent player, library, and download manager on top.

- **One search across every source** — parallel provider queries with partial-failure reporting so one dead source never hides the rest.
- **Built for phones first** — edge-to-edge Compose UI, gesture-driven playback, picture-in-picture, and 16 hand-tuned themes.
- **Offline when you need it** — resumable background downloads with verified completion and a clean media-library folder layout.
- **Your data stays yours** — watchlist, history, resume points, and local files live on-device; there is no Moviyan account or tracking server.
- **Open source and tested** — MIT-licensed Kotlin codebase with pure-JVM unit tests, Android lint, dependency verification, and GitHub Actions CI.

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/home.png" width="288" alt="Moviyan Android home screen showing curated movie and TV shelves" />
  &nbsp;&nbsp;&nbsp;
  <img src="docs/screenshots/splash.png" width="288" alt="Moviyan splash screen with branded launch artwork" />
</p>

---

## Features

### Search, discovery & catalogues

- **Multi-provider search** across all enabled sources in parallel.
- **Movies, series, seasons, and episode grids** with posters, ratings, metadata, and cast information where providers supply them.
- **Home shelves, curated rows, and continuation** — partial failures are surfaced without blocking the feed.
- **Cross-provider matching and fallback** — title normalization, punctuation-free matching, dub-subject fallback, and bare-title retry when catalogues disagree.
- **Provider toggles in Settings** control search, home shelves, and release resolution.

### Playback

- **Gesture-first ExoPlayer player** — seek by dragging, double-tap to skip, hold for 2× speed, vertical swipes for volume and brightness.
- **Lock controls and auto-hiding overlays** for distraction-free viewing.
- **Resolution switching** from the in-player track menu.
- **Picture-in-picture** and responsive orientation handling.
- **Resume prompt and continue-watching progress**, plus autoplay for the next episode.
- **Subtitle support** for provider-supplied subtitle tracks.
- **Cronet streaming with OkHttp fallback**, because some media CDNs reject OkHttp's TLS fingerprint with 428/429 responses.
- **Mirror health probing** before playback so a dead mirror does not stop a title that has a working alternative.

### Offline downloads

- **Direct-to-file downloads** using HTTP Range resume, pause/resume, and retry with backoff.
- **Verified completion** — checks the server's authoritative `Content-Length` / `Content-Range` before promoting a partial file to “Completed”.
- **Batch downloads** for a single release or a whole run of episodes, with per-episode quality selection.
- **Foreground download service** with progress notifications and graceful handling of Android 15+ foreground-service quotas.
- **Media-library layout** under `Movies/Moviyan/…`, with per-show season folders and episode filenames.

### Library & local media

- **Local videos** from MediaStore (with Android 13+/14+ permission handling, including partial media access and “open settings” fallback).
- **Watchlist** backed by Room, with genre metadata preservation and schema migration.
- **Watch history and resume points** grouped by show, behind a swipeable segmented control.
- **Filesystem reconciliation** so deleted or moved downloads disappear from the library automatically.

### Family mode

- **One switch in Settings** blurs adult artwork across the app.
- **Multi-layer adult-content detection** using title keywords, ratings, and genres.
- **Consistent filtering** across home, search, details, library, history, and downloads.
- **Playback and download refusal** with a clear explanation when a title is blocked.

### Design & accessibility

- **Material 3** components with **16 carefully tuned palettes**, Space Grotesk typography, and edge-to-edge layouts.
- **Screen-reader semantics and roles** on custom controls, chips, tabs, and player actions.
- **Haptic feedback** on key interactions.
- **Predictive/system back handling** for sheets and overlays.

---

## Providers

Moviyan ships with **no bundled media**. It is a client for sources you choose to enable.

| Provider | Source type | Highlights |
| --- | --- | --- |
| **MovieBox** | Signed JSON API | Widest catalogue; dub and multi-mirror fallback |
| **4KHDHub** | HTML scraping | Direct mirrors up to 4K; guarded against unsafe URLs |
| **Dramachi** | JSON API | Asian dramas and anime with season/episode matching |
| **Cinemeta** | Public metadata API | Mainstream metadata and IMDb ratings; streams bridge to enabled providers |
| **FilmyFlow** | JSON API | Direct streams with MovieBox fallback for DASH-only titles |
| **Stremio add-ons** | Add-on protocol | Add any manifest URL in Settings |
| **CircleFTP / DhakaFlix** | BDIX intranet | Reachable only on BDIX connections; DhakaFlix supports series folders |

> Provider availability and catalogue quality depend on third-party services and your network. Moviyan does not operate or endorse those services.

---

## Install

1. Download the newest APK from [**GitHub Releases**](https://github.com/MurShidM01/Moviyan/releases).
2. Pick the build for your device:

| Device | APK | Approximate size |
| --- | --- | --- |
| Most modern phones (64-bit ARM) | `app-arm64-v8a-release.apk` | ~8 MB |
| Older 32-bit ARM phones | `app-armeabi-v7a-release.apk` | ~8 MB |
| Emulators / x86_64 devices | `app-x86_64-release.apk` | ~8.5 MB |
| Any other Android device | `app-universal-release.apk` | ~17 MB |

3. Allow installation from unknown sources if prompted and install the APK.

**Requirements:** Android 6.0 (API 24) or newer.

Published release APKs are signed with the maintainer's private release keystore. A fresh clone does not contain that key, so a locally built release is **unsigned** unless you configure your own keystore as described below.

---

## Build from source

### Requirements

- **JDK 21**
- **Android SDK Platform 36**
- **Android SDK Build-Tools 37.0.0**
- **Gradle 8.14.4** (wrapper included)

Point Gradle at your local Android SDK with a gitignored `local.properties`:

```properties
sdk.dir=/path/to/Android/sdk
```

Set `JAVA_HOME` to a JDK 21 installation, or set `org.gradle.java.home` in your **user-level** `~/.gradle/gradle.properties` — never commit machine-specific paths to this repository.

### Build commands

```bash
git clone https://github.com/MurShidM01/Moviyan.git
cd Moviyan

./gradlew testDebugUnitTest   # pure-JVM unit tests
./gradlew lintDebug           # Android lint
./gradlew assembleDebug       # debug APKs in app/build/outputs/apk/debug/
./gradlew assembleRelease     # minified, per-ABI release APKs
```

On Termux, pass your SDK's aapt2 to Gradle on the command line instead of committing a local path:

```bash
./gradlew assembleDebug \
  -Pandroid.aapt2FromMavenOverride=$PREFIX/opt/android-sdk/build-tools/37.0.0/aapt2
```

Add `-Pmoviyan.timezone=Europe/Berlin` if the build host's clock and your calendar disagree about the date.

### Release signing

`app/build.gradle.kts` signs release builds only when a keystore and its credentials are provided. Otherwise Gradle warns and produces an **unsigned** APK, which cannot be installed.

Keep secrets out of version control. `signing.properties` is gitignored and can contain:

```properties
storeFile=/absolute/path/to/release.keystore
storePassword=…
keyAlias=moviyan
keyPassword=…
```

The same values can be supplied through `MOVIYAN_STORE_FILE`, `MOVIYAN_STORE_PASSWORD`, `MOVIYAN_KEY_ALIAS`, `MOVIYAN_KEY_PASSWORD`, or Gradle properties such as `-Pmoviyan.release.storeFile=…`.

A local test build signed with the debug keystore:

```bash
./gradlew assembleRelease \
  -Pmoviyan.release.storeFile="$HOME/.android/debug.keystore" \
  -Pmoviyan.release.storePassword=android \
  -Pmoviyan.release.keyAlias=android \
  -Pmoviyan.release.keyPassword=android
```

### Versioning & updates

Every build carries the date it was produced, so versions sort correctly and match release tags.

| Field | Format | Example |
| --- | --- | --- |
| `versionCode` | `YYYYMMDD` | `20261228` |
| `versionName` | `vYYYY.MM.DD` | `v2026.12.28` |

The stamp is generated in `app/build.gradle.kts` and exposed to the app as `BuildConfig.BUILD_STAMP`. The time zone resolves from `-Pmoviyan.timezone`, then `$TZ`, then the device's `persist.sys.timezone`, then the host default.

On launch the splash screen checks GitHub for the newest release. When a newer build is available, the app opens the GitHub release page in your browser; it never downloads or installs APK packages itself and does not request the install-packages permission.

---

## Tech stack

| Layer | Technology |
| --- | --- |
| Language | Kotlin 2.0.21 |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Playback | AndroidX Media3 / ExoPlayer (HLS, DASH, progressive) |
| Networking | Chromium Cronet (embedded) with OkHttp 4 fallback |
| Serialization | kotlinx.serialization + Jsoup |
| Local storage | Room 2.6.1, DataStore Preferences |
| Images | Coil 3 |
| Build | Gradle 8.14.4, Android Gradle Plugin 8.10.1, KSP |
| SDK | minSdk 24 · target/compileSdk 36 |
| CI | GitHub Actions, Dependabot, dependency verification/locking |

---

## Project structure

```text
app/src/main/kotlin/com/aliedu/app/moviyan/
├── MainActivity.kt          single activity, Compose navigation, themed splash
├── MoviyanApplication.kt    process-wide container (database, prefs, downloads)
├── core/                    networking, host/media URL guards, text helpers, errors, updates
├── data/
│   ├── model/               ids, media, releases, bundles
│   ├── provider/            one package per source, MovieBox request signing
│   ├── repository/          provider fan-out, bridging, stream resolution
│   ├── prefs/               atomic DataStore preference mutations
│   ├── db/                  Room entities, DAOs, migrations, library repository
│   ├── local/               MediaStore local-video access
│   └── download/            download engine, policies, foreground service
└── ui/
    ├── state/               MainViewModel, Loadable, update state
    ├── screens/             home, search, details, player, library, downloads, settings
    ├── components/          shared composables
    └── theme/               palettes, type scale, shapes
```

---

## Engineering highlights

- **Human-friendly failures** — exceptions map to plain-language copy in `core/ErrorText.kt`; stack traces, hostnames, and raw HTTP codes never reach the UI.
- **Resilient networking** — Cronet for strict CDNs with an OkHttp fallback, bounded 20 MB disk cache, split executors for API and download callbacks, and SSRF-safe URL/host validation.
- **Download integrity** — partial files are probed against the server's authoritative length before resume/completion; truncated transfers are rejected.
- **Atomic preferences** — favorites, history, resume points, and recent searches are read-modified-written inside DataStore transactions; corrupt JSON is quarantined instead of wiping user data.
- **Thread-safe time handling** — RFC 1123 HTTP dates are parsed with immutable `java.time` formatters, eliminating the shared `SimpleDateFormat` race behind intermittent signed-request failures.
- **Room schema migrations** — versioned migrations preserve existing favorites when new metadata columns are added.
- **Dependency discipline** — Gradle dependency locking, SHA-256 verification metadata, wrapper validation, and weekly Dependabot updates.
- **Tested core logic** — pure-JVM tests cover provider parsers, URL/host guards, download policies, preference atomicity, family-mode filtering, text helpers, updates, and repository behavior.

---

## Security, privacy & disclaimer

- **No media is hosted or distributed by Moviyan.** The app is a client for providers and Stremio add-ons that you choose to enable. You are responsible for complying with the laws and terms of service applicable in your region.
- **No account, analytics, or telemetry.** Favorites, history, resume positions, settings, and offline files stay on your device.
- **SSRF and local-network protection.** User-supplied Stremio add-on URLs and mirror candidates are checked before requests to reject loopback, link-local, private-network, link-local IPv6, IPv4-mapped/alternate-notation addresses, mDNS/local names, and unsafe archive/login/redirect targets. This is defense-in-depth, not a substitute for device-level network isolation.
- **MovieBox request signing is client-side by construction.** The signing secret and rotating `X-Forwarded-For` value needed by that third-party API are bundled in the APK and extractable by anyone; they are protocol details, not user secrets. Using the provider remains subject to its own terms.
- **Family Mode is a convenience, not a parental-control boundary.** Filtering happens client-side and can be bypassed by a determined user.
- **On-device cache.** The OkHttp disk cache is bounded to 20 MB in the app cache directory and respects HTTP cache directives; signed or `no-store` responses are not persisted.

---

## FAQ

### Is Moviyan free and open source?
Yes. Moviyan is released under the [MIT License](LICENSE) and the full source is on GitHub.

### Does Moviyan host or stream media from its own servers?
No. Moviyan ships with no media and hosts no content. It is an Android client that queries providers and add-ons you enable on your device.

### Which Android versions are supported?
Android 6.0 (API 24) and newer, including Android 14/15/16 permission and foreground-service behavior.

### Can I watch offline?
Yes. Downloads support pause/resume, background progress notifications, completion verification, and a media-library folder structure so files remain playable in other apps too.

### How do Stremio add-ons work in Moviyan?
Open **Settings**, add an HTTPS manifest URL, and enable the add-on. Moviyan queries the add-on for catalogues, metadata, and streams alongside its built-in providers.

### Why is the MovieBox provider sometimes flaky?
MovieBox relies on a reverse-engineered signed API with rotating hosts and clock-sensitive signatures. Moviyan synchronizes server time safely, retries alternate hosts, and falls back to dubbed subjects or bare-title search, but upstream changes can still affect availability.

### Why are there multiple APK files in a release?
Moviyan ships per-ABI release splits to keep downloads small. Most phones need `arm64-v8a`; the `universal` APK works everywhere.

### Does Moviyan track me?
No. There is no Moviyan backend, account system, or analytics. Network requests go only to the providers/add-ons you enable, GitHub Releases for update checks, and media/image hosts required for the content you view.

### How do I report a bug or request a feature?
Open an issue on [GitHub Issues](https://github.com/MurShidM01/Moviyan/issues) with your device model, Android version, app build date, the provider involved, and clear steps to reproduce.

---

## Troubleshooting

| Problem | What to try |
| --- | --- |
| A provider shows no results | Enable it in Settings, check your connection, and try another title spelling; some sources are regional or intranet-only (BDIX). |
| Playback fails for one release | Pick another source/mirror from the details sheet; Moviyan proactively skips dead mirrors, but CDNs change often. |
| Download stays paused | Check storage space and battery optimizations, then resume; downloads use a foreground service and verified range requests. |
| Local videos are not visible | Grant media/video permission in Library → Local; if Android no longer shows the prompt, use the button to open app settings. |
| Update dialog appears on launch | Updates are mandatory when a newer release exists; install it or rebuild from the latest `main`. |
| Build fails on a non-Termux machine | Make sure JDK 21 and `local.properties` with `sdk.dir` are configured; remove any old machine-specific Gradle overrides. |

---

## Contributing

Issues and pull requests are welcome.

- Follow [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `build:`, `ci:`, `security:`, `test:` …).
- Keep changes focused and include unit tests for pure logic where practical.
- Run `./gradlew testDebugUnitTest lintDebug assembleDebug` before opening a PR.
- Never commit signing keys, `signing.properties`, `local.properties`, or machine-specific paths.

---

## License

Released under the [MIT License](LICENSE).

<div align="center">
<sub>Moviyan does not host, store, or distribute any media. It is a client for providers you choose to enable. Use responsibly and respect applicable laws and terms of service.</sub>
</div>
