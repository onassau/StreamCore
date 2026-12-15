# StreamCore — v0.3.2-alpha

**Advanced player & fullscreen · Local-first Android IPTV**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49444117322)
[![Integration: passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49444117325)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

This is the historical branch `feature/advanced-player-v03`, not the current project release. Application ID `nl.streamcore`, versionCode 7. StreamCore plays authorized user-supplied media; no subscriptions, channels, ads or app telemetry are included.

## Download

**[Download v0.3.2-alpha debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49444117322/artifacts/16834193511)** · [Verified source](https://github.com/onassau/StreamCore/commit/f02884bf32741d6fdcbcd56e31bde6fb298a80d8).

Exact source revision passed Android CI and integration. Earlier v0.3.0/0.3.1 focused player acceptance was completed; additional physical UAT for the fullscreen patch was waived, not newly executed. GitHub access required. Extract the APK and install on Android 10+. Debug signing may differ; uninstalling removes local data. Historical APKs are not guaranteed compatible with newer database versions.

## Implemented in this branch

All earlier local catalog functionality plus audio/subtitle track selection, gestures, separate Stream diagnostics, next-episode playback and automatic immersive landscape fullscreen. Portrait fullscreen remains manual.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35.
```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [async-catalog.md](docs/async-catalog.md) · [advanced-player.md](docs/advanced-player.md)

## Next milestone at this stage

Catalog management, flexible ordering, region visibility and artwork layouts.

For the latest official release and current roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). All test badges refer to the tested application revision, not this later documentation-only commit.
