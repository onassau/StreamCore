# StreamCore

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo — crowned S with IPTV play button" width="144">

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Android CI: verified v0.5.12](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/50326340195)
[![Integration: 55 tests passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/50326340127)
![Accepted source version](docs/badges/preview.svg) ![Stage](docs/badges/stage.svg) ![Android](docs/badges/android.svg)

StreamCore is a native, local-first Android IPTV player for your own authorized Xtream account, M3U/M3U8 playlist or direct stream. Organize live TV, movies and series in one place, without advertisements, app telemetry or a required cloud account. StreamCore supplies no channels, subscriptions or media.

## Download

[**Official GitHub Releases**](https://github.com/onassau/StreamCore/releases/latest) · [Changelog](CHANGELOG.md)

**v0.5.12 — Catalog Continuity & Detail UX** (Android 10+, versionCode 33) is the owner-accepted source baseline. Automated verification: [Android CI](https://github.com/onassau/StreamCore/actions/runs/50326340195), [55 instrumented tests](https://github.com/onassau/StreamCore/actions/runs/50326340127); [physical UAT: 9/9 PASS](docs/uat-v0512-2026-12-18.md). The latest official download remains v0.4.3 until v0.5.12 is signed and published. Do not uninstall a working installation just to resolve a signer mismatch: it removes local data. [Signing and upgrade guidance](docs/signing.md).

## What you can do

| | |
| --- | --- |
| **Live TV & EPG** | Browse country/group navigation and programme schedules, search and launch channels. |
| **Movies & series** | List/grid, artwork, synopsis, compact stream selection, favorites, season/episode navigation. |
| **Catalog continuity** | Four experimental grouping strategies, including Seamless browsing with viewport-stable merging and return anchors. |
| **Search & organize** | Normalized titles, year/date filters, sorting, source selection, visibility and manual ordering. |
| **Native playback** | Media3, immersive landscape, audio/subtitle tracks, gestures, resume and next episode. |
| **Local-first resources** | Batched sync, paging, encrypted sensitive catalog data, optional resource budgets and background indexing. |
| **Optional metadata** | Generic approved local metadata cache and separately installable integrations; Core works independently. |

## Getting started

1. Install the verified APK on Android 10 or later.
2. Add your authorized source; a full Xtream playlist URL can populate the connection fields.
3. Synchronize media; synchronize TV and EPG separately for the programme guide.
4. Use catalog and resource settings to select your browsing strategy. Live SQL is the default. [Compare the four modes](docs/diagrams/grouping-modes.svg). Visible-card enrichment is off by default.

## Architecture & engineering

![StreamCore current system map](docs/diagrams/system-map-v0512.svg)

Kotlin · Jetpack Compose · Media3 · Room · Paging 3 · WorkManager. Core and optional integrations are independently built. Catalog entries stay local, and identity grouping never authorizes or replaces the actual playback source. No provider-specific SDK, service credentials or advertisements in Core. See [architecture](docs/architecture.md), [visual documentation](docs/diagrams/README.md), [delivery pipeline](docs/ci-policy.md) and [maintainer/AI guide](AGENTS.md).

## Next

[Project roadmap](docs/project-plan.md) · [Version and branching policy](docs/versioning.md) · [Security](SECURITY.md) · [Report an issue](https://github.com/onassau/StreamCore/issues)

Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE). Free distribution; no ads or in-app purchases. Separate F-Droid submission and external metadata distribution remain subject to their own review.
