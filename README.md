# StreamCore

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo — crowned S with IPTV play button" width="144">

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Verified Android CI](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49466568105)
[![Verified integration tests](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49466568115)
![Verified preview](docs/badges/preview.svg)
![Android](docs/badges/android.svg)

StreamCore is a native Android IPTV player that puts your live TV, movies and series in one place. Bring your own authorized Xtream account, M3U playlist or direct stream. Organize your library, find what you want and watch without advertisements, app telemetry or a required cloud account.

> StreamCore is a player, not a subscription service. No channels, accounts or media are supplied.

## Download

[**GitHub Releases**](https://github.com/onassau/StreamCore/releases) · [Changelog](CHANGELOG.md)

**v0.4.3 — Smart Search & Navigation** is the first formal non-debug release candidate. Release validation and persistent signing are pending. The signed APK will appear under Releases only after the release gates pass. Maintainers can start the reviewed release from [Signed release APK](https://github.com/onassau/StreamCore/actions/workflows/release.yml).

Until then, [download the current verified debug preview](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223) (v0.4.3-alpha, ZIP; extract the APK). This is not the signed release.

Android 10 (API 29) or newer. GitHub sign-in and repository access are required. If Android rejects an upgrade because of different signing certificates, do not uninstall blindly: uninstalling removes local app data. See [signing and installation guidance](docs/signing.md).

## Features

| | |
| --- | --- |
| **Live TV & EPG** | Browse programme schedules, search channel and programme names, filter by country and group. |
| **Movies & series** | List/grid views, three card sizes, provider posters, favorites, collapsible seasons and quick episode navigation. |
| **Native player** | Audio/subtitle tracks, gesture controls, immersive landscape, playback positions and automatic next episode. |
| **Smart search** | Normalized title search, ten sorting modes, year range and provider-added date filters, persistent filter selections. |
| **Catalog management** | Provider/country/group/item visibility, custom ordering, source selection and selective synchronization. |
| **Local-first library** | Background batched imports, live progress, Room storage, paging and encrypted credentials and sensitive stream URLs. |

## Get started

1. Install the APK on Android.
2. Add your authorized source. Paste a full Xtream playlist URL to populate its connection fields, or use M3U/M3U8 or a direct stream.
3. Synchronize the catalog. For the TV guide, synchronize TV and then EPG separately.
4. Use the fine-tune button to customize your search and the settings gear for contextual reset/help.

## Built to last

Kotlin · Jetpack Compose · Media3 · Room · Paging 3 · WorkManager.

The library is imported in small batches rather than loading it all into memory. Automated integration coverage includes 100,000 catalog records, migration, filtering, EPG and UI checks. Earlier on-device testing used 90,551 media items and 93,080 programme records. Latest physical acceptance and signed installation are not yet verified.

Release builds are gated by Android CI, integration, non-debug package validation, persistent certificate verification and an emulator installation check. The first signed release establishes the upgrade baseline. Release assets include a versioned, R8-optimized APK, SHA-256 checksum, certificate fingerprint and source revision.

## What's next

| Milestone | Focus |
| --- | --- |
| v0.5 | Rich metadata and visual library (optional TMDB) |
| v0.6 | Personal library and watch history |
| v0.7 | Discovery |
| v0.8 | Live TV experience |
| v0.9 | Release preparation and Android TV |
| v0.10 | Player refinements and import statistics |
| v1.0 | Stable release |

[Detailed roadmap and engineering plan](docs/project-plan.md) · [Full version history](CHANGELOG.md)

## Development & support

Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE). Free distribution, without advertisements or in-app purchases. Website pending.

- [Current release candidate source](https://github.com/onassau/StreamCore/tree/release/v0.4.3) · [Actions](https://github.com/onassau/StreamCore/actions)
- [Release notes](docs/releases/v0.4.3.md) · [Build instructions](docs/project-plan.md#build-and-install) · [Signing](docs/signing.md)
- [Report an issue](https://github.com/onassau/StreamCore/issues) — never include account credentials or private playlist links.

The repository is private. The default branch is the documentation and older source baseline; current application source is on the release branch. StreamCore remains pre-1.0; provider compatibility and metadata quality vary. Use only sources you are authorized to access.

[Store publication readiness](docs/store-publishing.md)
