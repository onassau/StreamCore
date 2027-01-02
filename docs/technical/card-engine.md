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
