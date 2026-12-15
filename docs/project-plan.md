# StreamCore — Branch project snapshot: v0.2.1-alpha

Branch: `feature/async-catalog-v02` · application revision [8052d69](https://github.com/onassau/StreamCore/commit/8052d69b82a5926fbb6e04a22574355a7a5f1aac) · versionCode 4.

## Functional scope

Room and Paging 3, WorkManager background imports with progress and atomic catalog activation; encrypted sensitive media fields, full Xtream URL input and separate EPG refresh. Source/group/title filters, favorites and VOD resume.

## Verification and acceptance

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49433214476).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49433214582).
- [x] [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49433214476/artifacts/16830199351).
- Exact source revision passed Android CI and integration. Earlier focused v0.2/v0.2.1 owner acceptance: 13/13, 90,551 media items and 93,080 EPG records. That is cumulative earlier device evidence, not a fresh retest of this exact head.
- Stable signing and data-preserving signed upgrades are not delivered by this debug artifact.

## Build and install

JDK 17, Gradle 8.9, SDK 35. Run `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Install on Android 10+; preserve local data and do not downgrade blindly.

## Functional roadmap

Next milestone: Advanced player: tracks, gestures, fullscreen and next-episode navigation. Further work is not implemented here.

## DevSecOps and engineering maturity roadmap

Retain automated tests, lint, local-first security and reviewed release gates. Follow the [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for subsequent project-wide decisions. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/8052d69b82a5926fbb6e04a22574355a7a5f1aac/docs/project-plan.md).

## Technical records

[async-catalog.md](docs/async-catalog.md) · [epg-hotfix.md](docs/epg-hotfix.md) · [uat-v0.2-2026-12-15.md](docs/uat-v0.2-2026-12-15.md). Earlier architecture and UAT documents are historical records; their original scope is retained.
