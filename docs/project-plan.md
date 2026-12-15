# StreamCore — Branch project snapshot: v0.4.3

Branch `release/v0.4.3` · versionCode 13 · tested application revision [6a2ae24](https://github.com/onassau/StreamCore/commit/6a2ae24d95683ef5d258b6c39404cae3f85fc6a0).

## Functional scope

Native advanced player; encrypted Room/Paging/WorkManager catalog; ten sorting modes, country/group/item visibility and custom order, provider artwork, list/grid density, normalized title search, year and recently-added filters, programme and region search in EPG, multilingual collapsible seasons. MIT, R8 optimized, versioned APK.

## Verification

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49473197033), release unit tests, Lint and size gate.
- [x] [Integration](https://github.com/onassau/StreamCore/actions/runs/49473196880).
- [x] [Signing, fresh installation and publication](https://github.com/onassau/StreamCore/actions/runs/49534504811).
- [x] [Published signed APK](https://github.com/onassau/StreamCore/releases/download/v0.4.3/StreamCore-v0.4.3.apk) (5,039,231 bytes).
- [x] Owner confirmed movie posters recover after Movies refresh.
- [ ] Full physical regression and a subsequent signed in-place upgrade with app data preservation (issue #1). No prior signed release was available for upgrade.

## Build and install

JDK 17, Gradle 8.9, Android SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Android 10+. Preserve data; do not uninstall or downgrade blindly.

## Functional roadmap

Next milestone: provider-neutral modular metadata with optional separate companion. [Current global roadmap](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md).

## DevSecOps and engineering maturity roadmap

Retain permanent signing identity, tests and review gates. Do not republish or move the existing tag. [Signing](signing.md) · [Store readiness](store-publishing.md) · [Original historical planning snapshot](https://github.com/onassau/StreamCore/blob/6a2ae24d95683ef5d258b6c39404cae3f85fc6a0/docs/project-plan.md).

## Technical records

[Catalog](catalog-management.md) · [Player](advanced-player.md) · [Release notes](releases/v0.4.3.md). Earlier architecture and UAT documents retain their historical scope.
