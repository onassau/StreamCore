# StreamCore — Branch project snapshot: v0.4.3-alpha

Branch: `feature/catalog-management-v04-final` · application revision [f8120d5](https://github.com/onassau/StreamCore/commit/f8120d56a124a36f57a0acba569e37a88e96b666) · versionCode 12.

## Functional scope

All earlier local library and advanced player functionality plus ten sorting modes, hierarchical country/group/item visibility and custom order, expandable region picker, list/grid with three densities and provider artwork. Collapsible fine-tune controls, normalized title search, year and recent-added filters; EPG searches channel and programme names and supports country/group filters. Collapsible multilingual seasons and quick navigation.

## Verification and acceptance

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49466568105).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49466568115).
- [x] [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223).
- Exact source revision passed Android CI and integration. Physical tests of earlier milestones and country recognition are historical; this exact alpha did not receive complete device acceptance. The later signed v0.4.3 has separate verification.
- Stable signing and data-preserving signed upgrades are not delivered by this debug artifact.

## Build and install

JDK 17, Gradle 8.9, SDK 35. Run `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Install on Android 10+; preserve local data and do not downgrade blindly.

## Functional roadmap

Formal non-debug distribution of v0.4.3, followed by metadata foundation. Further work is not implemented here.

## DevSecOps and engineering maturity roadmap

Retain automated tests, lint, local-first security and reviewed release gates. Follow the [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for subsequent project-wide decisions. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/f8120d56a124a36f57a0acba569e37a88e96b666/docs/project-plan.md).

## Technical records

[async-catalog.md](docs/async-catalog.md) · [advanced-player.md](docs/advanced-player.md) · [catalog-management.md](docs/catalog-management.md). Earlier architecture and UAT documents are historical records; their original scope is retained.
