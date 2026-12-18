# StreamCore

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo — crowned S with IPTV play button" width="144">

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Verified Android CI](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49473197033)
[![Verified integration tests](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49473196880)
[![Signed release v0.4.3](docs/badges/preview.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.4.3)
[![Signed release workflow passed](docs/badges/stage.svg)](https://github.com/onassau/StreamCore/actions/runs/49534504811)
![Android](docs/badges/android.svg)

StreamCore is a native Android IPTV player that puts your live TV, movies and series in one place. Bring your own authorized Xtream account, M3U playlist or direct stream. Organize your library, find what you want and watch without advertisements, app telemetry or a required cloud account.

> StreamCore is a player, not a subscription service. No channels, accounts or media are supplied.

## Download

[**GitHub Releases**](https://github.com/onassau/StreamCore/releases) · [Changelog](CHANGELOG.md)

**[Download StreamCore-v0.4.3.apk](https://github.com/onassau/StreamCore/releases/download/v0.4.3/StreamCore-v0.4.3.apk)** — 5.04 MB (4.81 MiB)

**Smart Search & Navigation · 15 December 2026 · Signed, optimized non-debug release.** [Release notes and verification assets](https://github.com/onassau/StreamCore/releases/tag/v0.4.3). Android CI, integration, signing, certificate verification and emulator fresh-install/launch checks passed on the tagged source revision. Physical acceptance of this release is still pending.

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

The library is imported in small batches rather than loading it all into memory. Automated integration coverage includes 100,000 catalog records, migration, filtering, EPG and UI checks. Earlier on-device testing used 90,551 media items and 93,080 programme records. Signed emulator installation and launch passed. The owner confirmed movie posters recover after Movies refresh; full physical device acceptance and the first signed upgrade remain pending.

Release builds are gated by Android CI, integration, non-debug package validation, persistent certificate verification and an emulator installation check. The first signed release establishes the upgrade baseline. Release assets include a versioned, R8-optimized APK, SHA-256 checksum, certificate fingerprint and source revision.

Latest verified development preview: **[v0.5.4-alpha Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49585926319/artifacts/16902806963)** (versionCode 20, exact source 78f2aa0; both workflows passed). Active development: independent companion acceptance candidate.

## What's next

| Milestone | Focus |
| --- | --- |
| v0.5 | Provider-neutral local metadata foundation and independently installable optional metadata extensions |
| v0.6 | Personal library and watch history |
| v0.7 | Discovery |
| v0.8 | Voluntary support / Buy me a coffee |
| v0.9 | Release preparation and Android TV |
| v0.10 | Player refinements and import statistics |
| v1.0 | Stable release |
| v1.1 | Advanced Live TV & EPG (optional extensions where appropriate) |

[Detailed roadmap and engineering plan](docs/project-plan.md) · [Full version history](CHANGELOG.md) · [Metadata extension architecture](docs/metadata-extension.md)

## Architecture & engineering

![StreamCore Core and optional metadata add-on architecture](docs/diagrams/metadata-companion.svg)

[Visual documentation index](docs/diagrams/README.md) · [Risk-based CI/CD pipeline and quality gate matrix](docs/ci-policy.md)

## Development & support

Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE). Free distribution, without advertisements or in-app purchases. Website pending.

- [Tagged release source](https://github.com/onassau/StreamCore/tree/v0.4.3) · [Actions](https://github.com/onassau/StreamCore/actions)
- [Release notes](docs/releases/v0.4.3.md) · [Build instructions](docs/project-plan.md#build-and-install) · [Signing](docs/signing.md)
- [Report an issue](https://github.com/onassau/StreamCore/issues) — never include account credentials or private playlist links.

The repository is private. The default branch is the documentation and older source baseline; the current released application source is available at the v0.4.3 tag. StreamCore remains pre-1.0; provider compatibility and metadata quality vary. Use only sources you are authorized to access.

[Store publication readiness](docs/store-publishing.md) · [Branch documentation and development status](docs/branches.md)

Independent companion 0.1.1-alpha (versionCode 2) is implemented on [feature/companion-acceptance](https://github.com/onassau/StreamCore/tree/feature/companion-acceptance), source [d37ce25](https://github.com/onassau/StreamCore/commit/d37ce25b0472f61fcd3e23bfa0449bbd72fc28bf). Private UAT candidate: encrypted token storage, locally imported approved logo and review confirmation, explicit live search and result selection, selected detail fetch and optional bounded artwork, and a separate APK artifact. [New CI run](https://github.com/onassau/StreamCore/actions/runs/49590156210) in progress at last check. Core application source and version remain unchanged. No operational trailer handler or season-level episode fetching yet. Actual API terms must permit the host display/cache and artwork use with add-on-local attribution; if not, live use stays disabled. No public release authorized.

![Companion lookup acceptance flow](docs/diagrams/companion-acceptance.svg)

## Current UX increment

v0.5.5.2-alpha / companion 0.1.2-alpha source 6c330bf passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49612311762) and [integration](https://github.com/onassau/StreamCore/actions/runs/49612311770). Prior verified debug ZIPs: [Core](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) and [companion](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915036608). Paired physical UAT pending.

Core v0.5.5.3-alpha (versionCode 23) and companion 0.1.3-alpha (versionCode 4), [source 0395b0b](https://github.com/onassau/StreamCore/commit/0395b0becdd508d2ee722352aadc3e006815f2a1), on [feature/metadata-v055](https://github.com/onassau/StreamCore/tree/feature/metadata-v055): automatic opt-in detail lookup, newest-first plausible matching, three parallel poster workers, selected artwork reuse, encrypted remembered match and refresh after cache expiry. No service-specific implementation in Core. CI and physical timings pending; 2–5 seconds is a target, not a measured result. Full playback-first redesign and stream tracks remain next increment.

[Seamless metadata plan](docs/seamless-metadata-plan.md) · [Intelligent matching](docs/intelligent-matching.md)

![Matching flow](docs/diagrams/intelligent-matching.svg)

## Experimental title cleanup

v0.5.5.3-alpha source 0395b0b passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49640538607) and [Android Integration](https://github.com/onassau/StreamCore/actions/runs/49640538440). [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711). [Companion 0.1.3-alpha debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16925928445). Physical UAT remains pending.

Experimental presentation-only iteration [v0.5.5.3-titleexp.1](https://github.com/onassau/StreamCore/tree/experiment/clean-media-titles), versionCode 24, [source 5e72454](https://github.com/onassau/StreamCore/commit/5e72454520605b10348b060ea8ac66816b783cdd). Shared conservative title-tag stripping extended across UI, preserving raw identity, existing matching, group filters and database schema. New [Android CI](https://github.com/onassau/StreamCore/actions/runs/49644176360) and [integration](https://github.com/onassau/StreamCore/actions/runs/49644176628) pending. Not merged into the active feature branch. Reserve versionCode 24 for this experiment.

[Specification](docs/clean-media-titles.md)

## Current playback-first increment

Clean-title experiment 5e72454 passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49644176360) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49644176628). [Experimental APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Owner acceptance pending; not merged.

Core v0.5.5.4-alpha (versionCode 25) [source 581882b](https://github.com/onassau/StreamCore/commit/581882bf29bd6ae32a89cb8c52967ac36d9b3808) on feature/metadata-v055, based directly on regular 0395b0b: pinned playback action, local stream selection and confidence labels, observed audio/subtitle hints per stream, collapsible metadata, compact favorite icon. Companion 0.1.3-alpha unchanged. CI pending. No new stream probes or external Core services. Experimental title branch remains independent.

[Specification](docs/playback-first-details.md)

![Playback-first details](docs/diagrams/playback-first-details.svg)

## Current repair and grouping feedback

Owner acceptance 2026-12-15: clean-title experiment 5e72454 with companion 0.1.3-alpha. 7/8 physical checks passed (Movies grid/list, Series/episodes, filters, metadata search, existing matches, favorites/playback). TV/EPG remains open; group-brand prefix handling requires separate conservative design. Owner accepted integration.

v0.5.5.4 failed both workflows due to conflicting Kotlin trackLanguage overloads. Companion passed. Repair v0.5.5.4.1-alpha, versionCode 26, [source 7b817c2](https://github.com/onassau/StreamCore/commit/7b817c2dba913c056adafc09e2a4db78aeb9fe80), renames the storage normalizer and merges accepted title changes while retaining playback-first UI. Combined CI pending. No new companion or database migration. Catalog-wide one-card-per-title grouping is now planned across v0.5.6–v0.5.9, distinct from existing local stream selection.

[Logical catalog entries plan](docs/logical-catalog-entries.md)

## CI packaging repair

CI-only repair at [a706561](https://github.com/onassau/StreamCore/commit/a706561f1a66cd1f89a1516c582829cf859fab10): v0.5.5.4.1-alpha, versionCode 26 unchanged. Original 7b817c2 passed debug build, lint, unit tests, neutrality, companion and integration; Android CI failed at artifact filename version validation (five numeric components). Shared fail-closed parser and early fixture/Gradle checks now support 3–6 components. New workflows pending; optimized release and new artifact not yet verified.


## Versioning

New versions use three-component [SemVer](https://semver.org/) syntax with sequential patch increments during 0.x development (0.5.6, 0.5.7, 0.5.8, 0.5.9, 0.5.10, etc.). [Project versioning policy](docs/versioning.md).

## Current progressive index increment

Verified Core 0.5.5.4.1-alpha (a706561, code 26): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49656714205) and [integration](https://github.com/onassau/StreamCore/actions/runs/49656714178) passed. [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16935118991), [companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16934048760). Combined physical UAT pending.

Core v0.5.6 (versionCode 27) [source d2ac86d](https://github.com/onassau/StreamCore/commit/d2ac86d743cdf61a9f47d3e69011bc15653c59ab) on feature/metadata-v055: progressive local identity checkpoints and relationships, conservative same-title matching, persistent bounded queue, visible list/grid and detail priority, foreground-only runner, catalog migration 8→9 and strict three-component version policy. Companion 0.1.3-alpha unchanged. Tests submitted, CI pending. No new network requests. Grouped catalog and cross-filter selection remain v0.5.7; full storage configuration and background continuation remain v0.5.8; 100k full index measurements and UAT remain v0.5.9.

[Specification and tests](docs/progressive-identity-index.md)

![Progressive index](docs/diagrams/progressive-identity-index.svg)


Latest implementation revision 24d5ad1 further bounds legacy metadata evidence reads to eight cache BLOBs per chunk, retaining only compact keyed evidence. VersionCode 27 remains unchanged before first verified artifact; new CI pending.


Core 0.5.6, versionCode 27, exact revision [24d5ad1](https://github.com/onassau/StreamCore/commit/24d5ad1dc9f17b0d7398d76c33eff56cda18decd): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49670747200) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49670747198) passed. [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335); [test and lint reports](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941497124). Physical acceptance remains pending; screenshots alone do not identify installed build. No signed release authorized.

Upcoming scope: 0.5.7 grouped catalog and per-stream playback/match review; 0.5.8 TV navigation; 0.5.9 configuration; 0.5.10 acceptance. [Design](docs/tv-and-stream-ux.md).

## Current grouped catalog increment

Core v0.5.7 (VersionCode 28), [source 27aa496](https://github.com/onassau/StreamCore/commit/27aa4964943c3d1d5058203931c0aa448df562f4), based on verified 24d5ad1: filter-first grouped SQL paging/counts; revalidated PMII publication; raw view toggle; per-stream play and compact source labels; explicit opt-in cross-filter versions; durable local confirm/reject/reset; schema 9→10. Companion 0.1.3-alpha unchanged. CI and physical acceptance pending; no TV menu or signed release. [Specification](docs/grouped-catalog.md).

![Grouped catalog](docs/diagrams/grouped-catalog.svg)

## Current TV and import increment

Core v0.5.8, VersionCode 29, [source 3b5929a](https://github.com/onassau/StreamCore/commit/3b5929a5c96b1c7c709e706b5e0ec8501be3511d), verified parent 27aa496. Persistent TV country/group menu with independent list/grid layout and right-pane scroll dismissal; compact ratings/vote counts; restored cached immersive backdrop; local opt-in import timings and sampled exact progress counts. Companion and Room schema unchanged. Synthetic 100k SQLite experiment: 391→49 COUNT queries; median COUNT time 969.5→130.3 ms, not an Android throughput benchmark. Android CI, physical UAT and controlled import A/B pending.

[Specification](docs/tv-immersive-diagnostics.md)

![TV and import diagnostics](docs/diagrams/tv-immersive-diagnostics.svg)


Canonical active development branch: [feature/v058-tv-navigation](https://github.com/onassau/StreamCore/tree/feature/v058-tv-navigation). Verified repair source f047f07; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49684888562/artifacts/16948825398). Physical acceptance pending. See [branch index](docs/branches.md) and [versioning policy](docs/versioning.md).


## Current increment — resource management

Core v0.5.9, VersionCode 30, [feature/v059-resource-management](https://github.com/onassau/StreamCore/tree/feature/v059-resource-management), [source da659d1](https://github.com/onassau/StreamCore/commit/da659d10a6bc6d69c670c2363f7c88aa56ae02ee), verified application baseline f047f07 (canonical docs parent a5da1088). Temporary Live SQL / Live UI / Deferred grouping presentation, 25/50/100 MiB soft PMII budget with measured file/estimated index statistics, derived index reset retaining reviews, opt-in constrained local WorkManager queue continuation, seven-day freshness with retained encrypted metadata and trusted detail refresh. Catalog schema 10→11; companion 0.1.3-alpha unchanged. CI and physical acceptance pending; actual index footprint, device A/B, scroll stability and background energy measurements remain open.

[Specification](docs/resource-management.md)

![Resource management](docs/diagrams/resource-management.svg)

### Continuous security

Maintained CI workflows include checksum-pinned secret scanning and artifact checks before upload, with incremental log surveillance on the default branch. See [security policy](SECURITY.md) and [continuous security gates](docs/continuous-security.md). Rollout validation is pending; historical artifacts and application acceptance status are unchanged.
