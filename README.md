# StreamCore — v0.5.1-alpha

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo" width="144">

**Rich Visual Library — development preview pending CI**

![Android CI: pending](docs/badges/build.svg)
![Integration: pending](docs/badges/integration.svg)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

Branch `feature/metadata-v051` · application ID `nl.streamcore` · versionCode 17.

StreamCore is a native local-first Android IPTV player for authorized user-supplied media. No subscription service, bundled media, advertisements or app telemetry. Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE).

## Download

**Previous verified preview: [v0.5.0-alpha Core debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49564953177/artifacts/16893074668)** · [Previous verified source](https://github.com/onassau/StreamCore/commit/e5adfa1f3a7735afc076243cd8171338f1ce393c).

Development artifact only; sign in to GitHub and extract the APK from the ZIP. A debug APK cannot update an installation signed by the permanent release key.

Android CI (including release unit tests, lint, optimized unsigned variant and isolated companion compilation/synthetic tests) and Android integration passed on the exact source revision. The download is a Core debug APK, not a signed release or an operational metadata add-on. Physical UAT and signing upgrade remain open. Android 10+. Preserve local data; do not uninstall or downgrade blindly.

## Implemented in this branch

v0.5.1-alpha (versionCode 17) is an isolated development increment on feature/metadata-v051, based on the alpha.2 repair efd126f. Its release and acceptance depend on both the alpha.2 repair and the new revision passing all checks.

User-approved cached metadata now enriches movie and series grid/list cards with title, year, rating, vote count and optional inline static JPEG/PNG poster. Missing values are omitted; original catalog identity, filtering, sorting, favorites and one-tap playback are unchanged. Only composed cards observe an indexed cache key; updates, language changes, reset and expiry are reflected without bulk enrichment. Poster transport is optional and backward-compatible (96 KiB compressed, 512×768 max, no URL or network), with existing encrypted 7-day/1,000-row cache and provider artwork fallback. Live external lookup and add-on credential/attribution review remain incomplete.

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The previous alpha preview at e5adfa1 includes the accepted v0.4.4 artwork implementation and regression tests; both workflows passed. New in alpha.2: neutral result headings (no provider label rendered), five local metadata language preferences, confirmed global metadata-only cache reset, source/listing/dependency and debug/optimized APK neutrality smoke checks with negative fixtures. New CI, APK and device acceptance are pending.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Optional add-ons have separate build instructions in their own source directories.

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md) · [Signing](docs/signing.md) · [Store readiness](docs/store-publishing.md).

## Next milestone at this stage

Verify the alpha.2 repair and new v0.5.1 visual library and neutrality checks. Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

For the current product release and global roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). This repository is private; current badges show pending checks; the previous download points at its exact verified revision.

Owner decisions: [Core neutrality, v0.8 voluntary support and v1.1 advanced TV](docs/core-neutrality-and-support.md).
