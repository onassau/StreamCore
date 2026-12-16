# Grouped Catalog & Stream Selection — 0.5.7

Core 0.5.7, versionCode 28. Movies/Series grouped browsing uses a SQL CTE: apply the existing physical browse predicates first, join revalidated logical membership, compute logical count and deterministic representative (minimum encoded physical key), then order and page. Existing raw page/count remain available via a persistent Gebundeld/Losse streams toggle. Cards show eligible variant count; long press opens full details and short tap on multi-version card opens a compact chooser (no automatic external lookup). Single-variant quick play retained; TV and EPG unchanged. Stable logical presentation key is separate from original source/item IDs. Favorites, playback history and episodes remain physical. No copying external metadata or artwork to variants.

![Grouped catalog and stream selection](diagrams/grouped-catalog.svg)

## Evidence and invalidation

Room schema 9→10 adds logical_publication (ephemeral validation lease) and logical_review (durable pair-level decisions). PMII algorithm 2. A publication is usable in SQL only if its session token, enabled-source scope and active catalog generation stamp match. After process restart or metadata mutation, existing durable relations stay in storage but temporarily render as singleton rows until revalidated. Metadata cache mutations and snapshots share a coroutine mutex; the catalog transaction rechecks active generations. This deliberately conservative invalidation can temporarily increase the displayed count and cause paging refreshes, especially during repeated metadata changes. No per-bucket cross-database revision optimization yet. Worker remains foreground-only and local. No new requests, no new stream probes. Same normalized title bucket required; unknown years stay separate automatically unless verified evidence supports grouping.

## Stream cards and review

Full detail screen removes the fixed footer and radio selection. Each stream has its own Play/Resume/Open seasons and episodes button, compact source label below, actual observed track hints and a Match action above Play for alternatives. Optional outside-browse toggle defaults off and persists. Actual browse SQL predicates determine within/outside status, with separately labelled counts. All variants require current managed visibility and enabled source; action reloads the physical row and checks its identity before playback. Match popup compares titles/years/source/groups, offers Confirm, Reject, Cancel and Reset. Decisions use stable keyed member identifiers and keyed evidence fingerprints. Confirmation is USER_CONFIRMED, distinct from externally verified CONFIRMED. Rejections and stale reviews block grouping even through a third member; conflict or changed evidence requires review. Known mismatched years, kind or approved identities cannot be confirmed. Rejected/review-required variants are separately reviewable, not playable as alternatives. Manual decision invalidates and requeues the bucket. No new external request from match review. A decision tied to an old normalized title is not yet surfaced in a different title bucket; cross-title alias reconciliation remains open. Source removal clears its decisions; new source identity requires new evidence.

## Tests and verification

Added pure group and negative-edge tests; device fixtures for grouped count across page boundaries, source/region/favorite/metadata filtering, stale session and generation, hard visibility, durable reject/confirm/reset, and transitive conflict. Compose fixture covers individual playback actions, match action without playback, track hints and collapsed metadata. Existing 100k fixture also checks grouped count and search, logging latency (not a benchmark). Non-destructive migration fixture extends through schema 10. CI submitted, not yet verified. Physical UAT includes small screens, large text, system insets, count/scroll stability, source and language changes, and full-index storage/performance. No official release.

Verified parent 24d5ad1, Core 0.5.6 (code 27): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49670747200) and [integration](https://github.com/onassau/StreamCore/actions/runs/49670747198) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335). Companion 0.1.3-alpha unchanged.

## Next

0.5.8 TV Navigation & Browse UX; 0.5.9 Configuration & Resource Management; 0.5.10 Integration & Acceptance. No TV menu implementation in 0.5.7.


## Owner feedback — grouping presentation and artwork (planned)

0.5.8 restores the automatically visible immersive backdrop in full details (regression from v0.5.4 to playback-first layout; keep compact chooser lightweight). 0.5.9 adds temporary Live SQL / Live UI / Deferred grouping presentation selector, using one PMII engine; 0.5.10 compares and removes unused experimental modes after owner decision. No version changes. Unsafe links and hard visibility always invalidate immediately. See [experiment and artwork design](grouping-presentation-experiment.md).
