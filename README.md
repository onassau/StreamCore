# StreamCore — v0.5.0-alpha

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo" width="144">

**Modular Metadata Foundation — verified development preview**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49542586351)
[![Integration: passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49542586444)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

Branch `feature/metadata-v05` · application ID `nl.streamcore` · versionCode 15.

StreamCore is a native local-first Android IPTV player for authorized user-supplied media. No subscription service, bundled media, advertisements or app telemetry. Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE).

## Download

**[v0.5.0-alpha Core debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49542586351/artifacts/16881062966)** · [Verified application source](https://github.com/onassau/StreamCore/commit/7273a791ab9f1309b60b4d24a16610980d8c049b).

Development artifact only; sign in to GitHub and extract the APK from the ZIP. A debug APK cannot update an installation signed by the permanent release key.

Android CI (including release unit tests, lint, optimized unsigned variant and isolated companion compilation/synthetic tests) and Android integration passed on the exact source revision. The download is a Core debug APK, not a signed release or an operational metadata add-on. Physical UAT and signing upgrade remain open. Android 10+. Preserve local data; do not uninstall or downgrade blindly.

## Implemented in this branch

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The owner-accepted v0.4.4 artwork implementation and regression tests are included in this new source revision; combined CI/integration and APK verification are pending. The linked previous preview artifact does not include these changes.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Companion validation is separate: `gradle -p addons/tmdb :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md) · [Signing](docs/signing.md) · [Store readiness](docs/store-publishing.md).

## Next milestone at this stage

Enforce strict provider-neutral Core, including neutral result labels and automated source/APK audit. Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, language settings, global cache reset, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

For the current product release and global roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). This repository is private; all test badges refer to the tested application revision, not this subsequent documentation-only commit.

Owner decisions: [Core neutrality, v0.8 voluntary support and v1.1 advanced TV](docs/core-neutrality-and-support.md).
