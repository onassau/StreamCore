# StreamCore — v0.4.0-alpha

**Early catalog-management branch (superseded) · Local-first Android IPTV**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49440011842)
[![Integration: passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49440011830)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

Historical branch `feature/catalog-management-v04` · application ID `nl.streamcore` · versionCode 6. StreamCore plays authorized user-supplied media; no subscriptions, channels, ads or app telemetry are included.

## Download

**[Download v0.4.0-alpha debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49440011842/artifacts/16833257567)** · [Verified source](https://github.com/onassau/StreamCore/commit/8b3a1dda0b311b4d9bbb1a3dac58f0daba9e9d11).

Exact source revision passed Android CI and integration; no new physical acceptance established. This branch's versionCode 6 is lower than the v0.3.2 patch (7); do not use it as an upgrade. It is not the final v0.4.0 milestone. GitHub access required. Extract the APK and install on Android 10+. Debug signing may differ; uninstalling removes local data. Historical APKs are not guaranteed compatible with newer database versions.

## Implemented in this branch

Early experimental branch created for the v0.4 milestone. Its actual implementation remains the earlier Room/Paging/WorkManager library and advanced player baseline, including source/group/title filtering, favorites and alphabetical catalog ordering. It does not contain the later v0.4 country hierarchy, manual sorting, grid or advanced filters.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35.
```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [async-catalog.md](docs/async-catalog.md) · [advanced-player.md](docs/advanced-player.md)

## Next milestone at this stage

The actual v0.4 series continued on [feature/catalog-management-v04-final](https://github.com/onassau/StreamCore/tree/feature/catalog-management-v04-final).

For the latest official release and current roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). All test badges refer to the tested application revision, not this later documentation-only commit.
