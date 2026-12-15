# StreamCore — v0.4.4

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo" width="144">

**Artwork compatibility — owner accepted**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49540487960)
[![Integration: passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49540487863)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

Branch `release/v0.4.4` · application ID `nl.streamcore` · versionCode 14.

StreamCore is a native local-first Android IPTV player for authorized user-supplied media. No subscription service, bundled media, advertisements or app telemetry. Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE).

## Download

**[v0.4.4 Core debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49540487960/artifacts/16881430563)** · [Verified application source](https://github.com/onassau/StreamCore/commit/4f175925603bbb1195675e3662ec02adf4001196).

Development artifact only; sign in to GitHub and extract the APK from the ZIP. A debug APK cannot update an installation signed by the permanent release key.

Android CI and integration passed on the candidate. The original issue recovered after refreshing Movies in v0.4.3. Owner explicitly accepted v0.4.4 on 2026-12-15. No separate signed v0.4.4 release or detailed additional device test record exists. Android 10+. Preserve local data; do not uninstall or downgrade blindly.

## Implemented in this branch

The signed v0.4.3 functionality plus candidate VOD artwork field aliases, encrypted alternate artwork URLs and bounded fallback/redirect handling. No schema migration.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). 

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [v0.4.4.md](docs/releases/v0.4.4.md) · [Signing](docs/signing.md) · [Store readiness](docs/store-publishing.md).

## Next milestone at this stage

Preserve the accepted v0.4.4 improvements in v0.5.0 and verify the combined application. No separate signed publication authorized.

For the current product release and global roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). This repository is private; all test badges refer to the tested application revision, not this subsequent documentation-only commit.
