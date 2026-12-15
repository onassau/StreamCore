# StreamCore — Branch project snapshot: v0.1.0-alpha

Branch: `chore/devsecops-foundation` · application revision [c7b4fed](https://github.com/onassau/StreamCore/commit/c7b4fed99905980f69754330da7580d76d12e994) · versionCode 1.

## Functional scope

Historical engineering branch with the first native player. Encrypted JSON snapshots, basic source management, Xtream/M3U/direct playback, XMLTV and favorites/resume. Room and background catalog imports are not yet present.

## Verification and acceptance

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49418192456).
- Android integration is not evidenced for this revision.
- [x] [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49418192456/artifacts/16822107264).
- Android CI passed; no physical acceptance of this exact revision or Android integration workflow established.
- Stable signing and data-preserving signed upgrades are not delivered by this debug artifact.

## Build and install

JDK 17, Gradle 8.9, SDK 35. Run `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Install on Android 10+; preserve local data and do not downgrade blindly.

## Functional roadmap

Next milestone: Background catalog import, database paging and stable synchronization. Further work is not implemented here.

## DevSecOps and engineering maturity roadmap

Retain automated tests, lint, local-first security and reviewed release gates. Follow the [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for subsequent project-wide decisions. 

## Technical records

[architecture.md](docs/architecture.md) · [acceptance.md](docs/acceptance.md). Earlier architecture and UAT documents are historical records; their original scope is retained.
