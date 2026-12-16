# v0.5.10 — Integration & Acceptance

Core version 0.5.10, code 31, branch feature/v0510-integration-acceptance. Owner authorized parallel work on 2026-12-16; v0.5.9 physical UAT is separate and not presumed passed. Verified application baseline [4902ca8](https://github.com/onassau/StreamCore/commit/4902ca8b7b76f993686e7956e79a6934e6d68fc4), documentation parent d11bdf1. No production release authorized.

![Acceptance workflow](diagrams/integration-acceptance.svg)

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
| v0.5.10 full automated gates | Pending |
| Synthetic comparative timings | Pending execution |
| Real-device measurements | Pending |
| Owner strategy choice | Pending |
| Remove unused strategy code/configuration | Blocked by owner choice; defer to next patch if needed |
| Release signing and distribution | Not authorized |

Record medians, ranges, sample sizes, device conditions and functional regressions before recommendation. A safe default is Live SQL until owner decides; no change to default or removal now. Keep independent raw/grouped control. Do not start v0.6 before applicable acceptance gates and owner authorization.
