# StreamCore

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo — crowned S with IPTV play button" width="144">

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49466568105)
[![Integration tests: passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49466568115)
![Preview version](docs/badges/preview.svg)
![Android](docs/badges/android.svg)
![Stage](docs/badges/stage.svg)

StreamCore is a native IPTV player for Android. Bring your own playlists or Xtream account and enjoy live TV, movies and series in one place.

The goal is simple: a fast, easy-to-use media app with smart discovery, no ads, no app telemetry and no required cloud account. Your library and settings stay on your device.

> StreamCore is in early development. It is a player, not a TV subscription service. No channels or content are included.

## 📱 Try it out

**[Download the latest preview — v0.4.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223)**

1. Sign in to GitHub, download the ZIP and extract the APK.
2. Install on Android 10 or newer.
3. Add your own authorized IPTV source and sync your library.

Both Android CI and integration tests passed for v0.4.3-alpha. Device acceptance for the latest changes remains pending. Badges show the latest verified build, not live development status.

If Android refuses an update because of a different signing key, do not uninstall the existing app without considering data loss.

[Accepted v0.2.1 APK](https://github.com/onassau/StreamCore/actions/runs/49426531185/artifacts/16827297535) · [All builds](https://github.com/onassau/StreamCore/actions) · [Older baseline APK (v0.1.1)](https://github.com/onassau/StreamCore/actions/runs/49421032183/artifacts/16825371661)

## ✨ What works today

- **Live TV, movies and series:** built-in playback and on-demand episodes.
- **Easy setup:** Xtream, M3U/M3U8 and direct streams. Paste a full Xtream playlist link to fill in the login fields.
- **Fast library sync:** live counters, background imports, selective sync and locally stored catalogs.
- **Find what you want:** normalized title search, ten sorting modes, country/group visibility, release-year and recently-added filters, favorites and saved playback positions.
- **TV guide and series:** search programme titles, filter EPG by region/group, and jump between collapsible seasons with multilingual episode numbering.
- **Flexible display:** list or grid, three card sizes, provider posters and channel logos where available.
- **Provider overview:** account status, connection limits and subscription expiry when available.
- **Privacy:** encrypted credentials and sensitive stream URLs, HTTPS preferred.

Tested on a real phone with **90,551 media items**: 10,374 TV channels, 58,710 movies and 21,467 series. Movie, series and live TV playback passed the owner's tests. The EPG imported another **93,080 programme records**, and tapping a channel name starts live TV. All 13 focused v0.2 device acceptance tests passed, including switching tabs during sync and cancellation without catalog loss. v0.3.0 had 12 PASS and one partial result; the owner accepted the v0.3.1 diagnostics fix, completing the focused player UAT. APK upgrades without reinstalling remain a separate open issue.

The latest preview puts source, favorites, group/region and sort controls behind one fine-tune button. Catalog management keeps reset actions and help in its settings menu.

## 🗺️ Changelog & roadmap

| Version | APK | Focus | Highlights |
| --- | --- | --- | --- |
| v0.1.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49418192456/artifacts/16822107264) | First working app | Initial player and provider setup |
| v0.1.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49421032183/artifacts/16825371661) | Sync fix | Streaming and catalog stability hotfix |
| v0.2.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49423092653/artifacts/16826460199) | Fast library | Background sync, live counters, database and paging |
| v0.2.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49426531185/artifacts/16827297535) | Stability ✅ | EPG works; 13/13 focused device tests passed |
| v0.3.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49433809630/artifacts/16831235139) | Better player | Audio/subtitle tracks, gestures, fullscreen, next episode; UAT accepted with diagnostics follow-up |
| v0.3.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49440297855/artifacts/16833248892) | Player fix ✅ | Separate Stream panel, improved diagnostics; CI and device acceptance passed |
| v0.3.2 | [Download](https://github.com/onassau/StreamCore/actions/runs/49444117322/artifacts/16834193511) | Fullscreen fix ✅ | Automatic immersive landscape; manual fullscreen in portrait; CI passed |
| v0.4.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49448722324/artifacts/16838055023) | Catalog management ✅ | Sorting, searchable groups, country visibility, selective sync, new icon; CI passed |
| v0.4.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49453355743/artifacts/16839047312) | Region hierarchy & ordering ✅ | Region recognition, expandable headers, direct visibility toggles and custom country/group/channel order; CI passed |
| v0.4.2 | [Download](https://github.com/onassau/StreamCore/actions/runs/49455025170/artifacts/16839258741) | Grid view ✅ | Adaptive list/grid, three densities, provider artwork, favorites; CI passed |
| v0.4.2.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49458888423/artifacts/16842018450) | Cleaner catalog ✅ | Default newest added, expandable country picker, bulk selection, collapsible search filters, settings menu; CI and integration passed |
| v0.4.3 | [Download](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223) | Smart search & navigation ✅ | Normalized search, year/recent filters, EPG programme search and region filters, multilingual collapsible seasons; CI passed |
| v0.5.0 | — | Metadata foundation | Optional TMDB, safe client, local cache and matching |
| v0.5.1 | — | Rich visual library | Posters, ratings and years in list/grid |
| v0.5.2 | — | Media details | Movie/series pages and available versions |
| v0.5.3 | — | Metadata filters | Genres, ratings, runtime, language and certification |
| v0.5.4 | — | Extended metadata | Cast, crew, trailers, similar titles and manual corrections |
| v0.6 | — | Your library | Recently watched, continue watching, watchlist, credits-aware completion |
| v0.7 | — | Discover | TMDB lists, genre/rating/year filters, release calendar, find titles in your own library |
| v0.8 | — | Live TV experience | Better EPG, quick channel switching, catch-up and timeshift where supported |
| v0.9 | — | Release preparation | Android TV, profiles, backup, performance and upgrade testing |
| v0.10 | — | Player refinements | Picture-in-Picture, subtitle styling, buffer settings, import statistics and more |
| v1.0 | — | Stable release | Tested, reliable and ready for everyday use |

Every built version, including patches and hotfixes, has its own APK link. Planned versions show — until a verified build is available. Downloads are GitHub artifact ZIPs and expire (currently after 90 days). See [full changelog](CHANGELOG.md) for build history. Future milestones are not release dates. [Explore the detailed feature roadmap](docs/project-plan.md#functional-roadmap).

## 🛠️ Built to last

StreamCore uses Kotlin, Jetpack Compose, Media3, Room, Paging 3 and WorkManager. The library is imported in small batches rather than loading everything into memory.

Engineering and security improvements run alongside the app roadmap:

| Stage | Focus |
| --- | --- |
| M0 — Current | Automated builds, tests, Android Lint and downloadable APKs |
| M1 | Better developer setup, documentation and contribution rules |
| M2 | Code quality, coverage and more automated tests |
| M3 | Secret scanning, dependency checks and software bill of materials |
| M4 | Signed releases, required checks and safer updates |
| M5 | Continuous improvement and performance tracking |

The aim is to use free, local or GitHub-native tools wherever possible. SonarQube Cloud is optional and not connected.

[Detailed engineering roadmap and quality targets](docs/project-plan.md#devsecops-and-engineering-maturity-roadmap)

## 💻 For enthusiasts and developers

The accepted v0.2.1 preview lives on [feature/async-catalog-v02](https://github.com/onassau/StreamCore/tree/feature/async-catalog-v02). The accepted player preview lives on [feature/advanced-player-v03](https://github.com/onassau/StreamCore/tree/feature/advanced-player-v03); the v0.3.2 patch uses the same branch. The verified v0.4 series uses [feature/catalog-management-v04-final](https://github.com/onassau/StreamCore/tree/feature/catalog-management-v04-final). `main` still contains the older application baseline.

- [Build locally](docs/project-plan.md#build-and-install) — JDK 17, Gradle 8.9, Android SDK 35.
- [How the catalog engine works](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/async-catalog.md)
- [Device test results](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/uat-v0.2-2026-12-15.md)
- [Full project plan and technical details](docs/project-plan.md)
- [Report a bug or suggest a feature](https://github.com/onassau/StreamCore/issues) — never include account credentials or private playlist links.

The repository is private. GitHub sign-in and access are required for downloads and links. Badges are stored in this repository. Build and test badges link directly to the verified preview runs; see Actions for live development status.
