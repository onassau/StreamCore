# StreamCore — Branch project snapshot: v0.4.4

Branch: `release/v0.4.4` · application revision [4f17592](https://github.com/onassau/StreamCore/commit/4f175925603bbb1195675e3662ec02adf4001196) · versionCode 14.

## Functional scope

The signed v0.4.3 functionality plus candidate VOD artwork field aliases, encrypted alternate artwork URLs and bounded fallback/redirect handling. No schema migration.

## Verification and acceptance

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49540487960).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49540487863).
- [x] [Verified branch debug artifact](https://github.com/onassau/StreamCore/actions/runs/49540487960/artifacts/16881430563).
- No signed distribution of this branch version.
- Android CI and integration passed on the candidate. The original issue recovered after refreshing Movies in v0.4.3. Owner explicitly accepted v0.4.4 on 2026-12-15. No separate signed v0.4.4 release or detailed additional device test record exists.

## Build and install

JDK 17, Gradle 8.9, SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Android 10+. Do not downgrade or uninstall without preserving data.

## Functional roadmap

Preserve the accepted v0.4.4 improvements in v0.5.0 and verify the combined application. No separate signed publication authorized.

## DevSecOps and engineering maturity roadmap

Retain existing quality gates and permanent release signing identity. No credentials in source control. Owner acceptance recorded; issue #1 data-preserving signed upgrade remains open. See [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for all future milestones and engineering targets. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/4f175925603bbb1195675e3662ec02adf4001196/docs/project-plan.md).

## Technical records

[catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [v0.4.4.md](docs/releases/v0.4.4.md). Earlier architecture and UAT documents are historical records; their original scope is retained.
