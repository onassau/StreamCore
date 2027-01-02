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
