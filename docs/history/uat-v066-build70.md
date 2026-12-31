# v0.6.6 code 70 — catalog responsiveness and process queue

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Owner UAT on code 69: full real-provider import (~100,000 items) succeeded but Movies/Series/TV lists became unavailable, even after restart. Exact-title/year series sometimes required manual metadata choice (112 Hulp is onderweg, 2024; Animal Babies: First Year On Earth, 2019). No on-device trace is available, so contention is a hypothesis, not a confirmed root cause.

## Catalog-first scheduling

- The physical first page must render independently of metadata and group counts. Non-manual ordering uses the same eligibility predicates without manual-rank joins. Initial Paging request is 40 rows, not 120.
- All three browse categories acquire an ownership-scoped first-page gate, including initial Paging state. Optional grouped count, language/member reads and TV group enumeration are deferred; expensive optional sampling is serialized. Existing cards remain during refresh.
- The foreground matcher yields before work, cancels in-flight background evidence when demand changes, and resumes bounded batches. Independent category keyset cursors persist across category switches; current category buckets precede other categories, after detail and viewport priorities.
- Unique, exact text candidates with a known matching year may pass built-in title cleanup; learned rewrites, contradictory years, explicit rejected choices and ambiguity are not bypassed. For visual review, details can now obtain missing original poster evidence, subject to existing opt-in and bounded timeout.
- No schema migration, new IPC or metadata service dependency.

## Processen & resources queue

Directly above bottom navigation, an overlay that collapses to zero when inactive; also available on the full-screen details dialog. Stable keyed action tiles animate placement and fade; display snapshots at 600 ms to avoid high-frequency churn. Four-stop Material slider in settings, default **2**, persisted locally:
0. none;
1. active P0/P1;
2. also visible and lookahead candidates (up to 50 loaded cards ahead);
3. also sync and current/other category pending title buckets.

Counts are actual remaining candidates in the bounded viewport window and pending title buckets (different work units, not an estimate of all unvisited catalog items). A cached candidate may be skipped. During import, show the currently reported number read for running stages; no percentage if the provider has not reported a reliable total. The previously queued viewport pauses when a detail opens and resumes/replaces on return. This is display-only, not a resource setting.

## Acceptance

- CI must pass on the exact build-70 commit; existing 100k integration fixture now exercises physical Movies/Series/TV/Movies paging with pending identity work, category keyset cursor advancement, and existing tests.
- New unit fixtures cover exact known-year singleton series, conflicting years and competing candidates; queue levels and P0/P1/P2 ordering.
- Owner physical test: install over build 69 without deleting data; open all three categories on existing catalog; switch repeatedly, restart, then perform full provider refresh. Verify physical rows remain accessible and counts/bundles fill incrementally. Observe queue 0–3, P0 insertion, resuming viewport, sync count and collapse. Confirm exact-title series and inspect diagnostics if blocked.
- No physical acceptance or verified root cause claimed; do not merge to develop or start 0.6.7.
