# StreamCore — Branch project snapshot: v0.3.2-alpha

Branch: `feature/advanced-player-v03` · application revision [f02884b](https://github.com/onassau/StreamCore/commit/f02884bf32741d6fdcbcd56e31bde6fb298a80d8) · versionCode 7.

## Functional scope

All earlier local catalog functionality plus audio/subtitle track selection, gestures, separate Stream diagnostics, next-episode playback and automatic immersive landscape fullscreen. Portrait fullscreen remains manual.

## Verification and acceptance

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49444117322).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49444117325).
- [x] [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49444117322/artifacts/16834193511).
- Exact source revision passed Android CI and integration. Earlier v0.3.0/0.3.1 focused player acceptance was completed; additional physical UAT for the fullscreen patch was waived, not newly executed.
- Stable signing and data-preserving signed upgrades are not delivered by this debug artifact.

## Build and install

JDK 17, Gradle 8.9, SDK 35. Run `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Install on Android 10+; preserve local data and do not downgrade blindly.

## Functional roadmap

Next milestone: Catalog management, flexible ordering, region visibility and artwork layouts. Further work is not implemented here.

## DevSecOps and engineering maturity roadmap

Retain automated tests, lint, local-first security and reviewed release gates. Follow the [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for subsequent project-wide decisions. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/f02884bf32741d6fdcbcd56e31bde6fb298a80d8/docs/project-plan.md).

## Technical records

[async-catalog.md](docs/async-catalog.md) · [advanced-player.md](docs/advanced-player.md). Earlier architecture and UAT documents are historical records; their original scope is retained.
