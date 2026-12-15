# StreamCore — v0.1.0-alpha

**First native player / DevSecOps foundation · Local-first Android IPTV**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49418192456)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

This is the historical branch `chore/devsecops-foundation`, not the current project release. Application ID `nl.streamcore`, versionCode 1. StreamCore plays authorized user-supplied media; no subscriptions, channels, ads or app telemetry are included.

## Download

**[Download v0.1.0-alpha debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49418192456/artifacts/16822107264)** · [Verified source](https://github.com/onassau/StreamCore/commit/c7b4fed99905980f69754330da7580d76d12e994).

Android CI passed; no physical acceptance of this exact revision or Android integration workflow established. GitHub access required. Extract the APK and install on Android 10+. Debug signing may differ; uninstalling removes local data. Historical APKs are not guaranteed compatible with newer database versions.

## Implemented in this branch

Historical engineering branch with the first native player. Encrypted JSON snapshots, basic source management, Xtream/M3U/direct playback, XMLTV and favorites/resume. Room and background catalog imports are not yet present.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35.
```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [architecture.md](docs/architecture.md) · [acceptance.md](docs/acceptance.md)

## Next milestone at this stage

Background catalog import, database paging and stable synchronization.

For the latest official release and current roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). All test badges refer to the tested application revision, not this later documentation-only commit.
