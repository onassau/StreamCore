# StreamCore — Branch project snapshot: v0.4.0-alpha

Branch: `feature/catalog-management-v04` · application revision [8b3a1dd](https://github.com/onassau/StreamCore/commit/8b3a1dda0b311b4d9bbb1a3dac58f0daba9e9d11) · versionCode 6.

## Functional scope

Early experimental branch created for the v0.4 milestone. Its actual implementation remains the earlier Room/Paging/WorkManager library and advanced player baseline, including source/group/title filtering, favorites and alphabetical catalog ordering. It does not contain the later v0.4 country hierarchy, manual sorting, grid or advanced filters.

## Verification and acceptance

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49440011842).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49440011830).
- [x] [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49440011842/artifacts/16833257567).
- Exact source revision passed Android CI and integration; no new physical acceptance established. This branch's versionCode 6 is lower than the v0.3.2 patch (7); do not use it as an upgrade. It is not the final v0.4.0 milestone.
- Stable signing and data-preserving signed upgrades are not delivered by this debug artifact.

## Build and install

JDK 17, Gradle 8.9, SDK 35. Run `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Install on Android 10+; preserve local data and do not downgrade blindly.

## Functional roadmap

The actual v0.4 series continued on [feature/catalog-management-v04-final](https://github.com/onassau/StreamCore/tree/feature/catalog-management-v04-final). Further work is not implemented here.

## DevSecOps and engineering maturity roadmap

Retain automated tests, lint, local-first security and reviewed release gates. Follow the [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for subsequent project-wide decisions. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/8b3a1dda0b311b4d9bbb1a3dac58f0daba9e9d11/docs/project-plan.md).

## Technical records

[async-catalog.md](docs/async-catalog.md) · [advanced-player.md](docs/advanced-player.md). Earlier architecture and UAT documents are historical records; their original scope is retained.
