# v0.6.6 code 80 — final stabilization

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

- Metadata gate acquisition: ten-second cutoff; existing IPC connect/status 5 s, search 25 s, details/refresh 35 s; candidate artwork collection 60 s and universal evidence 150 s overall. Explicit human review is separate. Cutoff releases gate and closes session; failed targets cooled down for five minutes; rate limits shared and never shortened. Stationary viewport does one pass rather than polling every thirty seconds; new viewport can trigger eligible work.
- Phase clock starts at phase transitions; finished rows show total time.
- Companion reports optional v2 primitive fields apiAttempts, apiRemaining, apiLastStatus, apiCooldownSeconds. Actual outbound attempts since process startup, excluding artwork; remaining only provider-reported and recent, otherwise unknown. Local 45 calls/rolling minute is a conservative guard, not an external quota. Honor 429 Retry-After (default 60 s), 503 with Retry-After, zero/low reported budget. Scope is process-local, not cross-device. Older peers remain usable.
- Preferences persist selected priorities and opacity. Filters affect display only; closing clears filters. Execution pause remains independent. Four opacity anchor points: maximum transparency, existing wave, light transparency, solid.
- Languages: muted light green for other languages and dark green for preferences, retaining actual versus claimed language distinctions.

![Generic metadata flow](../diagrams/metadata-budget.svg)

## Physical owner UAT
1. P0–P4 cumulative selection, dim disabled states, X, independent pause controls, restart persistence.
2. Drag opacity vertically across four anchors; verify readability and catalog motion in both themes.
3. Inspect Ad Vitam audio/subtitles on all cards; verify preferred language order and contrast.
4. Trigger rapid scrolling, mutex contention, Companion disconnect; verify eventual cutoff, no runaway retry, no stuck UI and preserved metadata/matches.
5. Install compatible updated Companion; inspect diagnostics after requests and compare counts; old Companion must still work with unknown budget.
6. Verify Robin Robin independently: language suffix does not imply actual audio or sufficient matching evidence; preserve manual decisions and review distinct title evidence.

CI and physical owner UAT are pending. No merge or next increment before acceptance.
