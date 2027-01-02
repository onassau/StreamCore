# Card engine

[Handbook](../README.md) · [Roadmap](../development/roadmap.md#planned-one-engine-for-every-poster-card)

## The first read boundary (v0.9.5 build 183 candidate)

A card shows one published identity. The physical streams, explicit matching decisions and eligibility rules remain owned by the existing catalog and identity engines.

[CardEngine](../../app/src/main/java/nl/streamcore/CardEngine.kt) owns the lightweight published-card reads:

- **Locators:** the existing scoped catalog projection and canonical peer count, with each matching representative kept for search ranking and category membership. Search and rails use this path.
- **Cards:** one read-only locator per actual published presentation key, with the eligible physical version references. A canonical peer that does not match the query counts toward an eligible bundle but does not become an extra hit.
- **Resolve:** opening a locator rechecks its source, kind, current generation, raw title, category, release date and visibility before reading the media payload. The presentation key cannot authorize playback. Card and poster look-ahead reads also use this boundary.

The engine reuses the established SQL selection. It makes no new matching decision, retains no credential or remote address in the read-only card projection and does not change any on-disk schema. The [build boundary](../../tools/check-card-boundary.py) stops new direct calls to the two migrated low-level card readers; the [parity test](../../app/src/test/java/nl/streamcore/CardEngineTest.kt) compares the search/rail card counts, and the [database test](../../app/src/androidTest/java/nl/streamcore/CardEngineDeviceTest.kt) covers canonical peers, hidden groups and stale opening.

## What comes next

The existing metadata renderer and current physical library/history behavior are unchanged. Metadata summaries, profile-level favorite/watchlist/watched/position aggregation, portable recognition, and routes for the remaining screens need separate migrations under the same evidence and security rules. The direct-read gate must widen as those routes move. No new storage or reconciliation is authorized by this read-only foundation.

## Library read migration (build 184 candidate)

Saved-library paging is owned by CardEngine, keeping the existing profile, recovery, visibility and approved alias selection. Watch history groups only current visible movie locators with confirmed publication evidence. The logical card key remains stable across changes to its newest physical progress entry. Per-version progress, playback and edits continue to address the original physical entry; removed entries do not reappear and episodes are never grouped on their parent movie identity. A revoked or missing publication does not leave a stale positive grouping. The build boundary now also guards the saved-library query and history screen's identity lookup. Regression tests cover stable keys, distinct episodes, removed entries and revoked publication. Saved favorite/watchlist deduplication and aggregate state/writes remain a following increment.

## Increment handoff (2 January 2027)

- b182 / PR #156: merged develop `944abb38c5164dfb9d5da4816046f91344e1f6b1`. Integrated Android 53222599463, Catalog 53222599427, Ecosystem 53222599429, Dependency graph 53222599614 all passed.
- b183 / PR #157: exact candidate `af1b05fc0806747c774be5053ecd6d5cf914b27a`. Push Android 53222637078, Catalog 53222637093; PR Android 53222648920, Catalog 53222648918, Core/Mesh E2E 53222648954 all passed. Integrated develop `0832845bdfbed799d7389977d6dc0712c819a68c`; its integrated runs and physical UAT remain separate.
- b184: library/history read candidate; next migrate saved favorites and watchlist grouping, bundle-level state and safe writes, then remaining roadmap. No change to physical stream records or IPC.
- Companion dependency candidates #5 and #6 remain blocked: CI jobs 164681420777 and 164680601336 respectively diagnose Kotlin 2.5.0 (Gradle >=8.14) and AGP 9.5.3 (Gradle >=9.6.0), both tested on Gradle 8.9. Plan coordinated toolchain upgrades in development; do not merge standalone broken main-target PRs.


## Saved-library canonical read migration (build 185 candidate)

Saved favorites and watchlist use a single Room paging projection when bundling is enabled. First select the saved, currently visible physical entries of the selected profile and collection from enabled sources. Only current, confirmed canonical movie/series membership with matching publication session, source scope, catalog stamp and identity title groups them. A matching title or approved alias chooses the deterministic representative; other eligible saved peers can contribute to the count. Physical separation is retained for episodes, TV and recovery and when bundling is disabled. Library keys include kind; the canonical key remains stable when the representative changes. Storage, history, playback eligibility and legacy recovery do not change; the count is of saved eligible versions, not every available stream. Save/remove actions still address physical entries, so a card with another saved version can remain after a single removal. Bundle-level state and atomic aggregate writes are the next increment, together with cross-screen parity.

Build 184 merged PR #158 at `3668903570843945d71c7af503cafb8332ec8e02`: integrated Catalog 53229192837, Android 53229192849, Ecosystem 53229192865 and Dependency graph 53229192858 all passed. Build 185 adds an Android Room paging regression fixture. In this execution environment no Android SDK/Gradle checkout was available: the exact expanded SQL passed a local SQLite fixture for profile, collection, search, hidden/disabled rows, confirmation, kind, stale catalog stamp and retained saved rows; full Android compile and instrumented tests depend on candidate CI. No physical UAT or release is claimed.

### Publication continuity repair (build 185, PR #159)

The first candidate failed the existing `CatalogViewsContinuityTest.watchlist` and `aLongWatchlistKeepsItsPlace` device tests ([PR Catalog run](https://github.com/onassau/StreamCore/actions/runs/53233060554)). Publication session was incorrectly part of the user request identity, replacing the whole `Pager` during background matching. `LibraryPageInputs` now carries aliases and publication session to the existing `keptPager` invalidation flow, keeping the previous pages and refresh anchor until the new query returns; profile, collection, source scope, filters and explicit grouping toggle remain request inputs. Ungrouped recovery ignores publication changes. No data migration, dependency or toolchain upgrade. The original two regression tests are unchanged; corrected device CI remains required.

## Confirmed bundle marks and writes (build 186 candidate)

Build 185 corrected PR #159 candidate `a6c2f53a933f43c4336273506b02cb42503747b5` passed Android push 53271495372, Catalog push 53271496915, Android PR 53271499887, Catalog PR 53271499852 and Core/Mesh E2E 53271499865. It merged at `c3881f1c92a2e9e2a9b968c4cf54af043bf0af71`; [debug APK](https://github.com/onassau/StreamCore/actions/runs/53271495372/artifacts/18454703096).

Build 186 adds a current-scope read of confirmed favorite/watchlist peers (same catalog stamp, publication session, source scope, visible eligible row and profile/collection). The state observer leads with saved groups, retains raw physical marks, and never persists inherited marks. Toggling a selected marked card removes only its currently eligible saved peers in one Room transaction. Adding stores one chosen physical ref; group toggle off and the legacy recovery projection preserve the original physical path. Disabled, hidden, stale or unconfirmed peers and other profiles are not mutated. No database schema, toolchain or IPC change. Exact expanded SQL passed 15 synthetic SQLite assertions. The Room device fixture now tests inherited state, hidden-peer preservation, collection/profile isolation, expired session and toggles. Full Android and device CI pending. Watched/position aggregation, other filter and rail routes, and physical UAT remain open.

## Movie watch display (build 187 candidate)

Build 186 candidate `917c5316fb740626e1304df50c82868f3494e6d6` passed Android push 53274949155, Catalog push 53274949237, Android PR 53274951855, Catalog PR 53274951865 and Core/Mesh E2E 53274951830. It merged at `7cd3a982bafd5dca6831494697b2bb9c71f8e591`; [debug APK](https://github.com/onassau/StreamCore/actions/runs/53274949155/artifacts/18455644715). Build 185 integrated Android 53274313715, Catalog 53274313705, Ecosystem 53274313823 and dependency graph 53274313822 passed.

Build 187 first validates the active profile's encrypted physical watch locators using the existing shown-row checks. Exact generation tokens seed only currently visible, enabled, confirmed canonical movie peers with the same publication/session/scope/catalog stamp. At most 200 seed tokens per query. A removed latest entry for a physical locator is not a seed. One seen entry marks the film seen; relative progress is from the newest validated entry, not a copied timestamp. The existing physical resume path is unchanged, and no new watch records are written. The observer pauses during playback and reads again once back in the library. Marks are scoped to current source/session and title identity. The watched filter also expands to eligible peer locator tokens. Episodes, hidden/disabled and unconfirmed/stale membership remain physical. Twelve exact expanded SQL fixture assertions passed locally; device and pure projection fixtures extended, full CI pending. Explicit bundle history actions and remaining screen migrations are separate increments. Physical UAT open.

## Explicit film status decisions (build 188 candidate)

The optional `seenDecisionAt` clock is part of the existing encrypted physical watch payload (additive schema-2 field, no Room migration or IPC change; legacy payloads default to 0). An explicit seen/unseen edit or actual local completion establishes a decision; periodic checkpoints preserve it and do not turn an old mark into a newer decision. Removal clears only the selected entry as previously. Remote imported positions keep the existing physical behavior and do not relabel an earlier opposite local decision. The newest eligible decision wins for confirmed movie cards, watched filter and watched library, even when an older peer is physically seen. Old records without a decision retain the any-seen fallback. Relative progress comes from the newest actual playback entry, and playback resume remains physical. Revoked or hidden peers do not contribute. The newest marker is not propagated to raw physical records; explicit edit uses the existing selected-stream write boundary. A downgrade that rewrites payloads can discard the optional field; old data remain readable. Ten isolated JVM tests passed using the extracted production watch/projection functions and dependency stubs; full Android compile, encrypted storage fixture and device regression tests remain required. This candidate depends on build 187; do not merge until both required gate sets and integrated predecessors pass.

## Day timeline cards (build 189 candidate)

The shared CardEngine owns the timeline page, matching counts and current playback locator. Group only retained, visible ADDED or REAPPEARED movie/series facts when the member has confirmed canonical evidence under the current publication session, source scope and active catalog stamp. Group by action, media kind and canonical key before paging; choose the latest retained row and count day-event versions, not catalog-wide copies. Unconfirmed, expired, removed, technical and episodic records remain physical; do not infer historical title-level removal from current evidence. Diagnostic mode and disabled bundling retain physical counts. The raw timeline and schema are unchanged. SQL fixture: 14 exact expanded assertions passed; Room device test added; Android CI and physical acceptance pending.
