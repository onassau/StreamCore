# StreamCore — Branch project snapshot: v0.5.0-alpha

Branch: `feature/metadata-v05` · application revision [7273a79](https://github.com/onassau/StreamCore/commit/7273a791ab9f1309b60b4d24a16610980d8c049b) · versionCode 15.

## Functional scope

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The owner-accepted v0.4.4 artwork implementation and regression tests are included in this new source revision; combined CI/integration and APK verification are pending. The linked previous preview artifact does not include these changes.

## Verification and acceptance

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49542586351).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49542586444).
- [x] [Verified branch debug artifact](https://github.com/onassau/StreamCore/actions/runs/49542586351/artifacts/16881062966).
- No signed distribution of this branch version.
- Android CI (including release unit tests, lint, optimized unsigned variant and isolated companion compilation/synthetic tests) and Android integration passed on the exact source revision. The download is a Core debug APK, not a signed release or an operational metadata add-on. Physical UAT and signing upgrade remain open.

## Build and install

JDK 17, Gradle 8.9, SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Android 10+. Do not downgrade or uninstall without preserving data.

## Functional roadmap

Enforce strict provider-neutral Core (including neutral result labels and automated APK/source checks). Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, language settings, global cache reset, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

## DevSecOps and engineering maturity roadmap

Retain existing quality gates and permanent release signing identity. No credentials in source control. Physical acceptance and issue #1 data-preserving signed upgrade remain open. See [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for all future milestones and engineering targets. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/7273a791ab9f1309b60b4d24a16610980d8c049b/docs/project-plan.md).

## Technical records

[catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md). Earlier architecture and UAT documents are historical records; their original scope is retained.

## Owner roadmap decision (2026-12-15)

v0.8 = voluntary support / Buy me a coffee; advanced Live TV and EPG move to v1.1 (optional extensions where appropriate). See [requirements and acceptance](core-neutrality-and-support.md). No branded provider UI in Core; dynamic response labels are still present in the existing preview and must be neutralized before activation. Prior CI gate remains pending.
