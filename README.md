# StreamCore — v0.5.2-alpha

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo" width="144">

**Media Detail Pages — verified development preview**

[![Verified Android CI](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49574247006)
[![Verified integration](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49574247002)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

Branch `feature/metadata-v052` · application ID `nl.streamcore` · versionCode 18.

StreamCore is a native local-first Android IPTV player for authorized user-supplied media. No subscription service, bundled media, advertisements or app telemetry. Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE).

## Download

**[v0.5.2-alpha Core debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49574247006/artifacts/16897422394)** · [Verified application source](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c).

Development artifact only; sign in to GitHub and extract the APK from the ZIP. A debug APK cannot update an installation signed by the permanent release key.

Android CI (including release unit tests, lint, optimized unsigned variant and isolated companion compilation/synthetic tests) and Android integration passed on the exact source revision. The download is a Core debug APK, not a signed release or an operational metadata add-on. Physical UAT and signing upgrade remain open. Android 10+. Preserve local data; do not uninstall or downgrade blindly.

## Implemented in this branch

v0.5.2-alpha (versionCode 18) passed both quality gates at c0c3350. The v0.5.1 repair history is integrated; the new CI orchestration is pending its own verification.

New: full-screen movie and series details via long press, original one-tap playback and favorites retained. Generic optional genres, runtime, original language, region-qualified classification, overview, backdrop, season and episode information. Only explicit approved cached data is displayed; missing fields remain unknown. Actual local versions are derived from enabled, visible, committed catalog rows and a separately approved matching opaque identity; candidate lookup is deliberately bounded to 100 exact normalized-title matches, not a complete availability index. Local episodes are bounded to 200 rows and kept separate from descriptive external episode information (50 maximum). Direct playback/series navigation uses the existing player and source checks. Optional details JSON (48 Ki characters) and inline backdrop (96 KiB, up to 768×512) are backward compatible with existing version-1 responses, encrypted within the existing cache, and do not require a schema migration. No external metadata requests, service-specific UI or live service activation.

v0.5.1-alpha (versionCode 17) is an isolated development increment on feature/metadata-v051, based on the alpha.2 repair efd126f. Its release and acceptance depend on both the alpha.2 repair and the new revision passing all checks.

User-approved cached metadata now enriches movie and series grid/list cards with title, year, rating, vote count and optional inline static JPEG/PNG poster. Missing values are omitted; original catalog identity, filtering, sorting, favorites and one-tap playback are unchanged. Only composed cards observe an indexed cache key; updates, language changes, reset and expiry are reflected without bulk enrichment. Poster transport is optional and backward-compatible (96 KiB compressed, 512×768 max, no URL or network), with existing encrypted 7-day/1,000-row cache and provider artwork fallback. Live external lookup and add-on credential/attribution review remain incomplete.

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The previous alpha preview at e5adfa1 includes the accepted v0.4.4 artwork implementation and regression tests; both workflows passed. New in alpha.2: neutral result headings (no provider label rendered), five local metadata language preferences, confirmed global metadata-only cache reset, source/listing/dependency and debug/optimized APK neutrality smoke checks with negative fixtures. New CI, APK and device acceptance are pending.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Optional add-ons have separate build instructions in their own source directories.

## Documentation

[Visual architecture and CI/CD diagrams](docs/diagrams/README.md) · [Risk-based CI/CD](docs/ci-policy.md)

![StreamCore Core and optional metadata add-on architecture](docs/diagrams/metadata-companion.svg)

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md) · [Signing](docs/signing.md) · [Store readiness](docs/store-publishing.md).

## Next milestone at this stage

Verify [risk-based CI/CD](docs/ci-policy.md). Next planned functional scope: v0.5.3 cached metadata filters. Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

For the current product release and global roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). This repository is private; badges and download refer to the exact previously verified application source; CI adoption is separately pending.

Owner decisions: [Core neutrality, v0.8 voluntary support and v1.1 advanced TV](docs/core-neutrality-and-support.md).
