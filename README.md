# StreamCore — v0.4.3-alpha

**Advanced filters & smart search · Local-first Android IPTV**

[![Android CI: passed](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49466568105)
[![Integration: passed](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49466568115)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

Historical branch `feature/catalog-management-v04-final` · application ID `nl.streamcore` · versionCode 12. StreamCore plays authorized user-supplied media; no subscriptions, channels, ads or app telemetry are included.

## Download

**[Download v0.4.3-alpha debug APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223)** · [Verified source](https://github.com/onassau/StreamCore/commit/f8120d56a124a36f57a0acba569e37a88e96b666).

Exact source revision passed Android CI and integration. Physical tests of earlier milestones and country recognition are historical; this exact alpha did not receive complete device acceptance. The later signed v0.4.3 has separate verification. GitHub access required. Extract the APK and install on Android 10+. Debug signing may differ; uninstalling removes local data. Historical APKs are not guaranteed compatible with newer database versions.

## Implemented in this branch

All earlier local library and advanced player functionality plus ten sorting modes, hierarchical country/group/item visibility and custom order, expandable region picker, list/grid with three densities and provider artwork. Collapsible fine-tune controls, normalized title search, year and recent-added filters; EPG searches channel and programme names and supports country/group filters. Collapsible multilingual seasons and quick navigation.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35.
```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Documentation

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [async-catalog.md](docs/async-catalog.md) · [advanced-player.md](docs/advanced-player.md) · [catalog-management.md](docs/catalog-management.md)

## Next milestone at this stage

Formal non-debug distribution of v0.4.3, followed by metadata foundation.

For the latest official release and current roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). All test badges refer to the tested application revision, not this later documentation-only commit.
