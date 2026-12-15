# StreamCore — Branch project snapshot: v0.5.0-alpha.2

Branch: `feature/metadata-v05` · previous verified revision [e5adfa1](https://github.com/onassau/StreamCore/commit/e5adfa1f3a7735afc076243cd8171338f1ce393c) · new versionCode 16.

## Functional scope

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The previous alpha preview at e5adfa1 includes the accepted v0.4.4 artwork implementation and regression tests; both workflows passed. New in alpha.2: neutral result headings (no provider label rendered), five local metadata language preferences, confirmed global metadata-only cache reset, source/listing/dependency and debug/optimized APK neutrality smoke checks with negative fixtures. New CI, APK and device acceptance are pending.

## Verification and acceptance

Alpha.2 checks are pending. The completed checks below refer only to the previous verified alpha (e5adfa1).

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49564953177).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49564953160).
- [x] [Verified branch debug artifact](https://github.com/onassau/StreamCore/actions/runs/49564953177/artifacts/16893074668).
- No signed distribution of this branch version.
- Android CI (including release unit tests, lint, optimized unsigned variant and isolated companion compilation/synthetic tests) and Android integration passed on the exact source revision. The download is a Core debug APK, not a signed release or an operational metadata add-on. Physical UAT and signing upgrade remain open.

## Build and install

JDK 17, Gradle 8.9, SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Android 10+. Do not downgrade or uninstall without preserving data.

## Functional roadmap

Verify the new alpha.2 implementation and negative-fixture neutrality checks. Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

## DevSecOps and engineering maturity roadmap

Retain existing quality gates and permanent release signing identity. No credentials in source control. Physical acceptance and issue #1 data-preserving signed upgrade remain open. See [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for all future milestones and engineering targets. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/7273a791ab9f1309b60b4d24a16610980d8c049b/docs/project-plan.md).

## Technical records

[catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md). Earlier architecture and UAT documents are historical records; their original scope is retained.

## Owner roadmap decision (2026-12-15)

v0.8 = voluntary support / Buy me a coffee; advanced Live TV and EPG move to v1.1 (optional extensions where appropriate). See [requirements and acceptance](core-neutrality-and-support.md). No branded provider UI in Core. The new alpha.2 uses neutral result labels; current CI remains pending.

Alpha.2 initial Android CI failed at the Core neutrality check (classes4.dex); integration passed. Correction: exact fingerprints of four independently inspected generic URL validation regex strings, with actual DEX string parsing. No broad name or library exemption. Retry pending.
