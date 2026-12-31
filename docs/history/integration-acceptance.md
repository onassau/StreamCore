# v0.5.10 — Integration & Acceptance

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

> **State now, 29 December 2026:** this page records v0.5.10. The tests run in CI; the times on a real device were never recorded. Current state: [What works, and how we know](../what-works.md).

Core version 0.5.10, code 31, branch feature/v0510-integration-acceptance. Owner authorized parallel work on 2026-12-16; v0.5.9 physical UAT is separate and not presumed passed. Verified application baseline [4902ca8](https://github.com/onassau/StreamCore/commit/4902ca8b7b76f993686e7956e79a6934e6d68fc4), documentation parent d11bdf1. No production release authorized.

![Acceptance workflow](../diagrams/integration-acceptance.svg)

## Implemented first increment

Extend existing 100,002-row Android integration fixture: identical catalog, source, filter, sort, PMII publication session and initial page size of 40. Compare Live SQL (count and grouped page), Live UI (physical count/page, decode, validated membership lookup and projection), Deferred (grouped count/page with frozen positive publication cutoff). Each path decodes its returned rows, checks semantics and emits SC_ACCEPTANCE samples in nanoseconds. One warm-up, five measured repetitions with rotated order. Includes filtered two-variant fixture to verify all three modes; the large fixture contains only one two-member relation and is not representative of a densely matched library. Median/max are descriptive only; no CI timing thresholds. Existing 100k privacy, allocation and regression checks remain. Added pure unit coverage of window expansion/eviction, duplicate IDs across sources, and invalidation. No new runtime dependencies, schema migrations, external requests or telemetry.

These measurements are synthetic warm DAO/decode/projection timings, not rendered-frame jank, physical cold start, complete browse startup, import speed, or power consumption. Live UI reports physical total and partial projected window, never a global logical total. Deferred and Live SQL can have identical queries for the same already published snapshot. No results claimed until CI reports are inspected.

## Physical measurement protocol

Use the same phone, app version, authorized source snapshot, enabled sources, filters, order, list/grid density, viewport, metadata cache, and seeded PMII state for all three modes. Record device/Android version, approximate row counts and timestamp. Use separate cold (process restarted, not cache deleted) and warm sessions; run at least five repeats and alternate order. Use only sanitized aggregates; no provider credentials, URLs or media titles. Do not clear existing user data. Test budget limits separately from presentation modes.

| Metric | Measurement |
| --- | --- |
| First useful page | Screen recording/timestamps from browse entry to visible usable cards; separate cold/warm |
| Group publication latency | Time from controlled new validated grouping to visible result; Deferred separately measures explicit Apply |
| Scrolling / frame jank | Same fixed swipe sequence and screen density; optional adb gfxinfo framestats or Perfetto on test device; report p50/p95 frame duration and missed frame deadlines, not emulator estimates |
| Memory | Optional adb shell dumpsys meminfo nl.streamcore before/after identical navigation; report PSS and process conditions |
| Anchor and paging | Record first visible stable card and displacement after group/split, paging, filter, source change and refresh; verify no missing eligible cards and no invalid merges |
| PMII footprint | Settings aggregate index estimate, optional measured index pages, whole catalog and WAL; distinguish all three |
| Import | Same authorized catalog/source, same network conditions, compare existing import diagnostics; PMII enabled/disabled in separate controlled runs; do not infer cause from one run |
| Background | Verify disabled default, charging-only constraints, no overlap with playback/import, bounded queue continuation; OS scheduling best effort; compare battery over controlled windows |
| Metadata | Offline stale art/ratings visible, trusted refresh and failure retention; manual correction, reset and deletion win over in-flight results |

Record pass/fail separately for safety and user preference. Reject/hidden/disabled/generation changes must invalidate unsafe groups immediately in every strategy. Playback and existing favorites/history must stay physical; no extra connections. Test 2+ variants across page boundaries, restart, list/grid, rapid scroll, large fonts, compact/full details and TV/EPG regression. Test migration and signed upgrade separately. Use the existing app controls; no additional production logging.

## Evidence and decision gate

| Evidence | Status |
| --- | --- |
| v0.5.9 physical UAT | Pending |
| v0.5.10 full automated gates | Passed on 2baea17 |
| Synthetic comparative timings | Recorded below |
| Real-device measurements | Pending |
| Owner strategy choice | Pending |
| Remove unused strategy code/configuration | Blocked by owner choice; defer to next patch if needed |
| Release signing and distribution | Not authorized |

Record medians, ranges, sample sizes, device conditions and functional regressions before recommendation. A safe default is Live SQL until owner decides; no change to default or removal now. Keep independent raw/grouped control. Do not start v0.6 before applicable acceptance gates and owner authorization.

## Verified v0.5.10 evidence — 2026-12-16

Exact tested application source [2baea17](https://github.com/onassau/StreamCore/commit/2baea17cc13d4f6aeaa24eebee64c7aa9d0cd0dc): [Android CI #132](https://github.com/onassau/StreamCore/actions/runs/49726599719) and [Catalog Android integration #85](https://github.com/onassau/StreamCore/actions/runs/49726599585) passed. All applicable gates, including the optimized unsigned non-debug variant, passed. All 52 Android instrumentation tests passed. No source repair, removed tests, or disabled gates. [Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16966728636) · [unchanged companion debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16967015191) · [integration reports and logcat](https://github.com/onassau/StreamCore/actions/runs/49726599585/artifacts/16967032059). Physical UAT and signing remain separate. This documentation commit does not alter tested application or test source.

## Measured synthetic comparison — Android 10 emulator

Source: https://github.com/onassau/StreamCore/actions/runs/49726599585/artifacts/16967032059, logcat for CatalogIntegrationTest.hundredThousandRecordsRemainPagedAndPrivate, exact source 2baea17. 100,002 physical rows, 100,001 logical rows, one published two-member relation. Initial page size 40. One warm-up and five measured runs per strategy, rotated order. Values printed sorted in the report; not chronological rounds.

| Strategy | Min ms | Median ms | Mean ms | Max ms |
| --- | ---: | ---: | ---: | ---: |
| Live SQL | 2716.324 | 2751.401 | 2772.874 | 2841.171 |
| Live UI | 657.965 | 667.742 | 673.856 | 694.617 |
| Deferred | 2726.577 | 2734.406 | 2755.723 | 2841.026 |

Raw samples (ns):

- Live SQL: 2716323530, 2719600910, 2751400967, 2835874883, 2841170615
- Live UI: 657965459, 659493523, 667742499, 689460846, 694617366
- Deferred: 2726576876, 2732425091, 2734406017, 2744179353, 2841025722

Live UI median is about 4.12x faster than Live SQL (75.73% lower elapsed time) for this workload; it computes a physical count and loaded-window projection, not the exact global logical count. Deferred has almost identical cost to Live SQL for an already-published snapshot; this test does not measure deferred refresh/jank benefit. No evidence yet about densely grouped catalogs, physical-device frames, startup, power or import throughput. The log also prints an allocated page delta of 8192 bytes and a legacy PMII elapsed time of 43849 ms; the latter includes the newly inserted comparative runs, so it is not an isolated PMII benchmark and must not be used to infer indexing regressions. Isolate that timer in a future measurement revision. Live UI is a promising candidate, not an accepted default. Keep all three strategies, default Live SQL, and independent raw/grouped control until physical comparison and owner decision.
