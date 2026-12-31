# Code 72 — physical catalog availability

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Code 71 physical UAT still failed: Movies did not display, Series briefly appeared and then became unavailable. A verified on-device trace is not available; the exact cause remains unconfirmed. This increment replaces the catalog browse paging path, not matching policy.

## Physical path and presentation
- Limit/offset SQL requests up to 41 records (40 plus one for continuation), no Room paging COUNT before first rows. Sort narrow physical keys first and decrypt only the window. Existing search, filters, profile, visibility and ordering predicates are retained, including manual ordering.
- Dedicated bounded IO lane and WAL file database. Active-generation publication and relevant eligibility changes invalidate physical pages; staged imports, metadata cache writes, and logical index updates do not. Existing committed pages remain on screen during refresh. Playback authorization still resolves physical eligibility separately.
- Retain up to two bounded paging flows per media category (baseline and explicit search) for the lifetime of the model. An explicit different search/filter/source discards the old query; derived search alias/filter tokens update the same flow.
- Avoid full metadata alias scan when no search is active. Observe committed generation changes for physical counts, rather than recalculating on every staged write. Delay optional grouped totals and sample less frequently. Keep prior valid metadata/watch filter keys while recalculating.
- Loading skeleton reflects list/grid density and TV/film aspect ratio. When genuine data exists, it stays visible; skeleton is only for an unresolved first page, not a substitute for performance. An error retains existing cards with a retry affordance.

## Verification
- Existing 100k integration exercises first/next pages on all three categories using the new physical window reader and compares them to the previous DAO order.
- A file-backed WAL integration test holds a real staging/logical writer transaction open while the reader loads more committed rows; staged/logical writes must not invalidate physical pages, explicit visibility must.
- UI test verifies initial loading placeholder versus actual empty result and retained card during refresh.
- No new schema migration, source credentials, IPC, add-on or change to P0–P4 priority policy. Code 72 CI and physical acceptance pending; do not merge to develop or advance v0.6.7.

Physical acceptance: upgrade over existing build 71, open all three categories before/while matching runs, switch repeatedly, restart, then refresh provider. Observe first-page and scroll responsiveness, persistent visibility, skeleton only for unresolved loads and correct filtering. Measure on-device latency; do not claim a guaranteed time independent of hardware, database health or Android.
