# StreamCore — v0.2.1-alpha

**Fast library & EPG stability · Local-first Android IPTV**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49433214476)
[![Integration: passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49433214582)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

This is the historical branch `feature/async-catalog-v02`, not the current project release. Application ID `nl.streamcore`, versionCode 4. StreamCore plays authorized user-supplied media; no subscriptions, channels, ads or app telemetry are included.

## Download

**[Download v0.2.1-alpha debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49433214476/artifacts/16830199351)** · [Verified source](https://github.com/onassau/StreamCore/commit/8052d69b82a5926fbb6e04a22574355a7a5f1aac).

Exact source revision passed Android CI and integration. Earlier focused v0.2/v0.2.1 owner acceptance: 13/13, 90,551 media items and 93,080 EPG records. That is cumulative earlier device evidence, not a fresh retest of this exact head. GitHub access required. Extract the APK and install on Android 10+. Debug signing may differ; uninstalling removes local data. Historical APKs are not guaranteed compatible with newer database versions.

## Implemented in this branch

Room and Paging 3, WorkManager background imports with progress and atomic catalog activation; encrypted sensitive media fields, full Xtream URL input and separate EPG refresh. Source/group/title filters, favorites and VOD resume.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35.
```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [async-catalog.md](docs/async-catalog.md) · [epg-hotfix.md](docs/epg-hotfix.md) · [uat-v0.2-2026-12-15.md](docs/uat-v0.2-2026-12-15.md)

## Next milestone at this stage

Advanced player: tracks, gestures, fullscreen and next-episode navigation.

For the latest official release and current roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). All test badges refer to the tested application revision, not this later documentation-only commit.
