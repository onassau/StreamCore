# Seamless Catalog Experience — 0.5.11

<img src="images/showcase/en/bundle.webp" alt="Six streams, one film. A film card with six versions, and the list of streams with a recommended one." width="100%">

The same film in six versions is one card in your list. Nothing jumps while the copies come together.

![Three copies become one card. The most visible cover, B, stays in place.](diagrams/tour/seamless.svg)

Core code 32. [Prior verified source 2baea17](https://github.com/onassau/StreamCore/commit/2baea17cc13d4f6aeaa24eebee64c7aa9d0cd0dc), branch parent 644d7c8. Owner UAT: movie count fell from 59,052 to 59,047 with 59,053 physical streams; Live SQL and Deferred showed blank refresh indicators repeatedly. Live UI stayed populated but physical total and partial window count were confusing; visually identical series remained separate. User requires uninterrupted browse and a fourth selectable mode.

![Design](diagrams/seamless-catalog.svg)

## Implementation

Settings > Catalogus & resources > Experimenteel > Seamless. Other three modes and existing default retained. Physical paging is not joined to PMII; PMII publications update only the bounded projection and independent count. Current browse predicates, source scope, session, catalog generation and validated evidence are reused. The targeted membership query restricts eligible rows to loaded title buckets and returns only loaded IDs; exact eligible variant size within the currently validated group includes members outside the loaded window. Bounded by paging window and SQLite parameter guard. No unvalidated title-only grouping. New windows/session/scope fail closed to singletons until fresh links arrive. Raw rows stay accessible; existing compact chooser revalidates physical actions. Groups that span loaded pages collapse together; distant groups outside the same paging window can still recur in a later window. No global unique-card paging guarantee yet. Display counts are provisional while PMII has incomplete coverage; the independent exact grouped snapshot describes the currently validated relations, not all underlying real-world titles. Snapshot polling runs only while RESUMED, skips while scrolling and waits six seconds after each query, never blocks page display. First result falls back to physical stream count. Hard changes reset relation state through session/query scope and DAO validation, not a delayed positive-publication cache.

Card keys retain physical representative on merge/split; idle repair attempts to remap a removed anchor to a surviving member with the same offset; no forced scroll during user gesture. Existing physical page remains when its refresh is loading or fails; initial empty load still has progress; actual zero results still show empty state. Explicit filter/source switches may replace content, and safety filtering must never preserve hidden/disabled rows. Seamless hides the primary raw toggle, offers "Alle versies los tonen" in advanced settings, shows film/series snapshot and physical count. Other modes keep existing UI. No new schema/dependency/network or companion changes. No claim of perfect scroll stability.

## Verification

New pure tests cover representative key, merge/split, distinct source IDs, off-page count and anchor resolution. New Android fixtures cover actual SQL eligibility, visibility, invalid session and rejection, and shared Compose refresh frame content/loading/error/empty states. Existing 100k fixture retained; isolate PMII elapsed/page delta before subsequent comparative runs. Both [Android CI](https://github.com/onassau/StreamCore/actions/runs/49946600308) and [integration](https://github.com/onassau/StreamCore/actions/runs/49946600226) passed. Partial device acceptance led to [v0.5.12](catalog-continuity.md).

Physical P0: in Seamless, while PMII processes actual catalog (59k+ movies, 21k+ series), no full-screen blank caused by PMII, keep search/scroll/play available; confirm initial load and explicit filter changes remain truthful. P1: list/grid, rapid scrolling, merge/split/reject, hidden/source change, across page boundaries, full variant chooser, readable count, metadata and TV/EPG regressions. Record exact device/conditions and compare all four strategies; do not remove modes before owner decision. Full catalog-wide unique card paging, measured anchor stability/jank and final strategy decision remain open. v0.6 not authorized by this increment.
