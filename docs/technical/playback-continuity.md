# Playback Continuity · v0.6.0 · versionCode 41

[Handbook](../README.md)

Development increment on signed v0.5.15. [Personal Library roadmap](../development/personal-library-roadmap.md). No add-on is required.

## User experience

Settings → **Verder kijken** (default on). Off pauses checkpoint storage, resume, progress bars and library entry; previous data remains. The choice persists across restart. In Movies or Series, the history icon opens Continue Watching: most-recent unfinished physical checkpoints, position/duration, progress bar, Resume and Restart. Old positions with no date/duration remain separately labeled; legacy catalog-backed entries are discovered in a bounded lookup (up to 300). Legacy dynamically fetched episodes remain available in the existing episode navigation until played again; no invented timestamps, durations or profile migration.

The normal catalog and episode rows show progress where a recorded duration exists; group representatives show only their own exact physical progress. No cross-version transfer from a PMII match. User-visible auto-completion, watch history, logical watched status and next-unplayed logic are reserved for later increments. At an observed exact end, restart rather than seeking to the end; this is not a watched classification.

### Acceptance fixes (code 41)
- A single continuous bar without a separate stop marker in all four film card layouts, episode rows and Continue Watching. Detail header displays the selected physical film position, duration and percentage when known; version cards independently display their own progress. No series/season aggregate until v0.6.3.
- Selective sync and initial source creation offer **Portioneel importeren** (off by default for each request). WorkManager persists the request. Each selected kind adds at most 500 previously absent physical IDs, keeps existing records and leaves unselected kinds intact. M3U series parents accompany accepted episodes (up to 500 of each); Xtream series lists count series parents. EPG adds at most 500 matching programme IDs; partial guide import preserves existing guide rows. A full synchronization is still authoritative. Xtream catalog reads can stop early; M3U/EPG may require reading the complete response. Not a provider-side pagination guarantee.
- Portion activation retains active encrypted rows transactionally before publishing the expanded generation; no removal is inferred from a partial response. This supports future Time Machine testing, not an implementation of that feature.
- Source creation suggests the first unused iptv1, iptv2, etc.; custom/previous names stay intact. Import cancellation interrupts blocking producer work, cancels in-flight provider HTTP requests, discards uncommitted staging and releases the import gate. Account refresh skips a contested gate rather than locking UI on a background import.

## Architecture

![Checkpoint flow](../diagrams/playback-continuity.svg)

- Room CatalogDb schema 13 adds only watch_progress, keyed by local profile identifier and physical locator key. Encrypted payload using existing CatalogCrypto contains source/id/kind, locator digest (includes actual URL, title/year, season/episode and parent), position, known duration or unknown, last played, local display label. No raw stream URL or credential in watch rows. Default local profile now; real profile switching and generic external capability IPC are future scoped work.
- Checkpoints from actual Media3 playback every ten seconds and on pause/stop/disposal, not on initial failed load; unknown duration stays unknown, same-locator known duration retained if temporarily unavailable. Serialized app-process writes survive activity dismissal; abrupt process termination may lose the small uncommitted interval. No autoplay after restart.
- Migration 12→13 non-destructive; old encrypted positions retained as read-only fallback, promoted on subsequent actual playback, no invented history. New data takes precedence; changed physical locator fails closed. Source resync doesn't erase checkpoints. New versions require explicit playback; unavailable entries keep state but cannot start stale media.
- Continue Watching explicitly re-resolves current source, exact physical locator and visible catalog row; episode entries resolve the visible parent and local/currently fetched episode list on deliberate selection. Check existing source/account/URL policy. No automatic alternate stream. Legacy data retains old id-only semantics because no former locator or duration exists; do not use this as cross-source evidence. UI cancels pending start if dismissed or app no longer resumed.
- Current v0.5.15 Smart Playback uses verified resume positions only for the candidate being ranked; no copying tracks or positions to alternatives. Settings, local state and no-addon playback remain independent.

## Acceptance

1. Play a movie, pause after ten seconds, return to Movies. Progress appears in list/grid. Open Continue Watching, resume or restart; verify position and duration.
2. Fully close/reopen app and repeat. Force-stop after a persisted checkpoint; no autoplay. Sync source, confirm same physical stream retains position. Changed stream URL must not inherit new checkpoint.
3. Start an episode, stop and reopen; use Continue Watching to resolve current parent/episode. Back returns to episode context and catalog. Unknown duration never produces a fake percentage. Ended playback restarts, not automatic watched marking.
4. Toggle off in Settings, restart, verify no new writes, resume or progress indicators; toggle on and prior checkpoint returns. TV has no movie progress. No metadata or other addon is required.
5. Existing signed v0.5.15 positions/favorites/source data preserved on upgrade. Android Room migration and encrypted profile-scoped persistence tests plus pure checkpoint/locator tests. Physical UAT and CI are pending at creation.

Known limitation: profile UI, history deletion, completion, offline download, failover, remote watch state, logical grouping of progress and full legacy episode migration are not implemented here. Date is last observed playback timestamp, not provider date. Storage budget/retention policy for expanded history comes with Watch State & History.
