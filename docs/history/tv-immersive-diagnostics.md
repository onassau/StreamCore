# TV Navigation, Immersive Details & Import Diagnostics — v0.5.8

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Core 0.5.8, versionCode 29. Companion 0.1.3-alpha unchanged; catalog Room schema 10 unchanged. TV Menu is independent of List/Grid. It reads eligible country/group hierarchy from the existing managed catalog, intersects a nullable country/category navigation scope with all existing raw page/count predicates, and distinguishes country-only selection from an explicitly empty category. Country expansion, selection and menu anchor/key/offset persist per selected source. The panel closes on right-pane user scroll or Back, not menu scroll or layout updates. The channel list/grid state is retained during width changes. Compact TV rows and adaptive grid improve usability with the 43% panel. Existing group filter and raw IDs remain intact. Invalid selections reconcile to an allowed ancestor or all allowed groups; hard exclusions remain authoritative.

![Implemented UX and diagnostics](../diagrams/tv-immersive-diagnostics.svg)

## Metadata and artwork

Shared metadataCardText uses a star plus one decimal without /10 on list/grid, compact localized vote counts (0–99 exact, >=100 k, >=999950 m), half-up rounding, no trailing decimal zero. Exact counts and /10 stay in the full header and accessibility label; no storage or sorting changes. The full detail header automatically displays the existing bounded cached landscape backdrop with crop and surface gradient above poster and title/rating. Compact chooser skips backdrop; no cached art uses the existing poster/provider-art fallback. Primary Artwork disclosure removed. Individual stream actions, local reviews and safe navigation insets preserved.

## Performance investigation

Local opt-in Importdiagnostiek shows a last aggregate worker report, queue delay, gate wait, account/preparation, provider/producer duration (includes channel backpressure), per-kind wall time, normalization/encryption, media insert/transactions, progress count, activation/recordSeen/prune, EPG and committed physical counts/rows per second, DB and WAL bytes, plus a separate latest PMII prune duration. Report stays on-device, no credentials, URLs, titles, telemetry or extra provider requests. Timing stages overlap; they must not be summed. Queue delay monotonic input is meaningful only on the same boot. First-usable-page timing, isolated provider/network split, repeated controlled Android import A/B and actual gate delay measurements remain open. No claim that PMII caused the owner-reported regression.

Executed a synthetic in-memory SQLite microbenchmark locally (100,000 rows, 256-row batches, indexed source/kind/generation, three repetitions per condition). Counting every batch: 391 queries, count-time median 969.5 ms (954.7–1000.7), total median 1238.2 ms (1222.2–1267.8). Counting every eighth batch plus final: 49 queries, count-time median 130.3 ms (120.5–135.9), total median 392.1 ms (366.1–396.9). Script tools/benchmark-import-counts.py reproduces the simplified experiment. This isolates repeated COUNT cost, not Android Room, network, encrypted payloads or device import speed. Changed actual media/EPG progress to exact SQL count on first batch, then every eight batches or 750 ms; final activation/cancel still uses exact SQL count, including duplicate IDs. Removed redundant raw-count observation when browsing ungrouped. No mutex or staging semantics weakened. Full device parity target remains unverified.

## Validation

Added locale/rounding and progress-cadence unit tests, updated compact metadata contract tests, Android fixtures for country-only and empty-category navigation, SQL count/paging intersection and hard visibility, per-source menu preference reopen, exact duplicate-count/staged generation behavior, Compose independent menu/layout and cached backdrop display in full vs compact mode. Existing 100k+ and grouping regressions retained. Submitted to CI; full Android and physical tests pending. Physical menu scroll/anchor retention, large-font and landscape fit and actual import A/B remain open. Grouping presentation experiment remains planned for 0.5.9.

Verified parent 27aa496 (Core 0.5.7, code 28): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49677454396) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49677454346) passed. [Previous debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909). Physical UAT pending.

## Next

0.5.9 Configuration & Resource Management and temporary grouping presentation strategies; 0.5.10 Integration & Acceptance. No official signed release authorized.
