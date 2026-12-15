# StreamCore — Branch project snapshot: v0.5.3-alpha

Branch: `feature/metadata-v053` · previous verified revision [e5adfa1](https://github.com/onassau/StreamCore/commit/e5adfa1f3a7735afc076243cd8171338f1ce393c) · new versionCode 19.

## Functional scope

v0.5.3-alpha (versionCode 19) adds persistent, provider-neutral metadata filters for Movies and Series within the existing fine-tune panel. All selected criteria are AND-combined: exact genre (case insensitive), minimum rating, minimum votes, runtime range, original language code, and region-qualified certification. Missing or expired values never satisfy a selected predicate. Reset filters restores defaults without clearing catalog, approved metadata, source visibility or layout.

Filtering is performed before Room paging and result counting. Only approved encrypted cache entries (maximum 1,000) are considered; no external lookup or mass enrichment. Newly saved matches include an encrypted catalog identity and metadata language; old records without this optional locator are resolved against committed catalog identity projections in batches of 512, without decrypting stream URLs or artwork. The locator is validated against the existing cache key. Exact source, media ID, title and release date are checked again in SQL; a single bound token parameter and recursive CTE avoid older SQLite bind-variable limits. Unfiltered catalog behavior remains the default. Cache changes, selected metadata language, active catalog generation changes and expiry trigger recalculation. Invalid/corrupt records are excluded. This is a local approved-cache filter, not an external discovery service. No schema migration or new dependency. Legacy identity scan and large-catalog latency require measurement.

![Local metadata filtering flow](diagrams/metadata-filters.svg)

v0.5.2-alpha (versionCode 18) is an isolated development increment on feature/metadata-v052, descended from v0.5.1-alpha d4a2ac2 and alpha.2 repair efd126f. All ancestor and new quality gates must pass before integration/acceptance.

New: full-screen movie and series details via long press, original one-tap playback and favorites retained. Generic optional genres, runtime, original language, region-qualified classification, overview, backdrop, season and episode information. Only explicit approved cached data is displayed; missing fields remain unknown. Actual local versions are derived from enabled, visible, committed catalog rows and a separately approved matching opaque identity; candidate lookup is deliberately bounded to 100 exact normalized-title matches, not a complete availability index. Local episodes are bounded to 200 rows and kept separate from descriptive external episode information (50 maximum). Direct playback/series navigation uses the existing player and source checks. Optional details JSON (48 Ki characters) and inline backdrop (96 KiB, up to 768×512) are backward compatible with existing version-1 responses, encrypted within the existing cache, and do not require a schema migration. No external metadata requests, service-specific UI or live service activation.

v0.5.1-alpha (versionCode 17) is an isolated development increment on feature/metadata-v051, based on the alpha.2 repair efd126f. Its release and acceptance depend on both the alpha.2 repair and the new revision passing all checks.

User-approved cached metadata now enriches movie and series grid/list cards with title, year, rating, vote count and optional inline static JPEG/PNG poster. Missing values are omitted; original catalog identity, filtering, sorting, favorites and one-tap playback are unchanged. Only composed cards observe an indexed cache key; updates, language changes, reset and expiry are reflected without bulk enrichment. Poster transport is optional and backward-compatible (96 KiB compressed, 512×768 max, no URL or network), with existing encrypted 7-day/1,000-row cache and provider artwork fallback. Live external lookup and add-on credential/attribution review remain incomplete.

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The previous alpha preview at e5adfa1 includes the accepted v0.4.4 artwork implementation and regression tests; both workflows passed. New in alpha.2: neutral result headings (no provider label rendered), five local metadata language preferences, confirmed global metadata-only cache reset, source/listing/dependency and debug/optimized APK neutrality smoke checks with negative fixtures. New CI, APK and device acceptance are pending.

## Verification and acceptance

Alpha.2 repair, v0.5.1 and v0.5.2 checks are pending. The completed checks below refer only to the previous verified alpha (e5adfa1).

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49564953177).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49564953160).
- [x] [Verified branch debug artifact](https://github.com/onassau/StreamCore/actions/runs/49564953177/artifacts/16893074668).
- No signed distribution of this branch version.
- Android CI (including release unit tests, lint, optimized unsigned variant and isolated companion compilation/synthetic tests) and Android integration passed on the exact source revision. The download is a Core debug APK, not a signed release or an operational metadata add-on. Physical UAT and signing upgrade remain open.

## Build and install

JDK 17, Gradle 8.9, SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Android 10+. Do not downgrade or uninstall without preserving data.

## Functional roadmap

Verify alpha.2, v0.5.1 and v0.5.2 independently. Next planned increment: extended metadata (v0.5.4), after v0.5.3 verification. Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

## DevSecOps and engineering maturity roadmap

![Risk-based CI/CD overview](diagrams/ci-pipeline.svg)

[Visual documentation index](diagrams/README.md) · [CI/CD policy and quality gate matrix](ci-policy.md)


Retain existing quality gates and permanent release signing identity. No credentials in source control. Physical acceptance and issue #1 data-preserving signed upgrade remain open. See [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for all future milestones and engineering targets. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/7273a791ab9f1309b60b4d24a16610980d8c049b/docs/project-plan.md).

## Technical records

[catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md). Earlier architecture and UAT documents are historical records; their original scope is retained.

## Owner roadmap decision (2026-12-15)

v0.8 = voluntary support / Buy me a coffee; advanced Live TV and EPG move to v1.1 (optional extensions where appropriate). See [requirements and acceptance](core-neutrality-and-support.md). No branded provider UI in Core. The new alpha.2 uses neutral result labels; current CI remains pending.

Alpha.2 initial Android CI failed at the Core neutrality check (classes4.dex); integration passed. Correction: exact fingerprints of four independently inspected generic URL validation regex strings, with actual DEX string parsing. No broad name or library exemption. Retry pending.

The initial v0.5.1 Android CI (49572174648) failed Compose ProduceStateDoesNotAssignValue lint; integration passed. Poster previews use explicit remembered state and keyed LaunchedEffect instead. The same correction applies to detail backdrops on the v0.5.2 branch. No lint suppression. New verification pending.

## Verified source evidence (2026-12-15)

- v0.5.0-alpha.2: [source efd126f](https://github.com/onassau/StreamCore/commit/efd126fd58b68b793bcd19167c97f84d02c93280), [Android CI](https://github.com/onassau/StreamCore/actions/runs/49571659445), [integration](https://github.com/onassau/StreamCore/actions/runs/49571659694), [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49571659445/artifacts/16897776037). Both workflows passed (including optimized unsigned Core and isolated companion).
- v0.5.1-alpha: [source 567407d](https://github.com/onassau/StreamCore/commit/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626), [Android CI](https://github.com/onassau/StreamCore/actions/runs/49574220036), [integration](https://github.com/onassau/StreamCore/actions/runs/49574219977), [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49574220036/artifacts/16897818025). Both workflows passed (including optimized unsigned Core and isolated companion).
- v0.5.2-alpha: [source c0c3350](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c), [Android CI](https://github.com/onassau/StreamCore/actions/runs/49574247006), [integration](https://github.com/onassau/StreamCore/actions/runs/49574247002), [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49574247006/artifacts/16897422394). Both workflows passed (including optimized unsigned Core and isolated companion).

All three original quality gates completed successfully. Formal v0.5.1 repair history integrated into latest branch. The prior risk-based CI adoption passed at 00b8221, as did documentation-only checks at 2548904. New v0.5.3 application changes require their own gates. See [CI policy](ci-policy.md). Earlier pending statements above describe historical development states, superseded by this evidence.
