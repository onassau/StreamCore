# Catalog Time Machine — v0.6.5 (development)

> **State now, 29 December 2026:** released since v0.6.7. It works per stream; per film is planned for [v0.9.4](roadmap.md#planned-one-answer-and-one-form-of-storage). Current state: [What works, and how we know](what-works.md).

<img src="images/showcase/en/timemachine.webp" alt="See what your provider changed. The Time Machine with the changes of a day, and the films." width="100%">

Providers change their catalog without telling you. Here you see it per day, and what is available plays from the same screen.

![Yesterday three films; today one is the same, one changed, one is new and one is gone.](diagrams/tour/time-machine.svg)

![Catalog Time Machine: activation boundary and local browsing](diagrams/catalog-time-machine.svg)

## User experience

Open the clock icon in Connections or My Library. Filter by enabled provider and media type, step through observed days (local timezone) or choose a successful activation on that day. Expand or collapse New, Reappeared, Changed and Removed; reuse four catalog presentation modes. Available entries re-resolve against the current physical row, use existing detail, playback and Library actions, and can be marked watched/unwatched for films/episodes. Removed entries are local tombstones with no stale playback URL or action. For an episode, detail navigation opens its current parent series; playback uses the existing checked episode path. Day selection is retained while playback or series navigation is open.

Each activation is scoped to a source and kind, not an assertion that all endpoints in a multi-type import succeeded. Initial empty-to-populated scope is a baseline. An upgrade with existing media compares against the existing committed generation; it does not fabricate earlier events. Portion import is cumulative: only new/reappeared physical IDs, no removals, no changed retained rows or update of the full-sync cursor. A full, successful activation may report legitimate removals, even when the new listing is empty. Failed/cancelled/staged rows never publish a delta for the affected scope. Provider-only episodes queried at series playback are not equivalent to a committed catalog import; the existing Series Intelligence observation handles those.

## Core contract and persistence

- Room 14 → 15, non-destructive migration. Add compact change events, scope commit summaries and independent last-full-sync cursors. The active catalog, watch state, profile collections and identity decisions remain the authority.
- Before active generation replacement and old-row pruning, use indexed SQL differences inside the same transaction. Compare physical source/kind/id; detect reappearance using existing first-seen ledger. Compare provider title/group/EPG/episode/release attributes and a domain-separated local keyed payload fingerprint (including exact endpoint, artwork and description). Ciphertext randomness and provider reorder are not changes. Legacy rows have no payload token: first comparison checks known columns only; future imports can compare both tokens. Tokens never leave local storage.
- The title hint is conservative (absence of an existing local identity key before activation); it is not a confirmed logical title or a cross-provider match. Confirmed alternatives still come from Core's existing matching and stream-details flow; no duplicate PMII decisions or unsupported quality probes. Quality is not inferred from a URL. An actual changed provider record is reported, not automatically a new edition.
- Event details retain no stream URL, credentials, artwork payload or playable stale row. Provider timestamps are separate from observation day. Paging and current visibility checks are enforced at query time; enabled providers only. Existing Core playback checks apply again. Historical tombstones respect current local visibility rules. Summary totals describe physical import results, not visible title counts.
- Recording is independently toggleable (default on). Off stops new events and summaries, but successful full-sync cursors continue and existing history remains until expiry or clear. Re-enabling compares the next committed generation; no retroactive invented events.
- Retention: 7/30/90 days, default 30; retain at most 50,000 event rows and 1,000 activation summaries (oldest first). Details may expire ahead of summary counts; no duplicate catalog snapshots. Prune at startup, successful activation and retention change. Clear history independently of full-sync cursors, catalog, watch state and personal library. Removing or replacing a source removes its local timeline and cursors.
- Startup sync: default no types selected, configurable independently per enabled source for films, series, TV, EPG. Default minimum interval 12 h (3/6/12/24), unmetered network on, charging optional. WorkManager unique source job uses KEEP and rechecks the persistent mask and full cursor at execution. Manual sync stays independent. EPG full successful activation updates its cursor only; programme deltas are not physical stream changes. No polling, stream probes or mandatory add-ons.

## Verification

- Unit: selected masks and interval, daylight-saving local day boundaries.
- Device/Room: first baseline, cumulative portion, changed exact payload, disappearance/reappearance, scope cursor, visibility and rolled-back/cancelled staging; migration from schema 1 through 15.
- SQLite query fixture: add/change/reappear/remove and visibility filtering.
- CI, physical UAT, provider coverage, 100k actual incremental delta performance and signed upgrade remain separate evidence. No physical UAT or release is claimed.

[Roadmap](personal-library-roadmap.md) · [Branch governance](branches.md).

## v0.6.6 code 56 — day view and diagnostic separation

![Compact day view and diagnostic separation](diagrams/catalog-time-machine-day-view.svg)

- Default to the entire selected local day. Keep one retained event per source/kind/physical ID/action; the most recent inserted visible record represents that category. Counts and paging share the same visibility predicate, grouping, day and generation filter. This is not a net start/end availability proof, and a stream may occur in multiple action categories. Do not equate physical IDs with distinct films. Individual activation filters and raw commit totals remain available.
- Show New, Returned, Removed by default. Move technical changes and known date-only changes to owner-only diagnostics. For a known identical payload and unchanged other comparable columns, a changed providerAdded timestamp is classified DATE_ONLY. Unknown legacy payload tokens cannot prove date-only churn. Existing CHANGED rows are not retroactively relabeled; raw changed activation totals retain both categories. No DB migration, deleted history or altered playback authority. This establishes a plausible source of inflated historical counts, not a diagnosis of the owner’s specific 15,127 rows without new local evidence.
- Compact day navigation remains visible; source/type/activation filters expand on request. Available cards preserve Core playback/details/watch actions; removed rows remain tombstones. Show explicit provider language labels for added/returned movies/series. Mark an explicit audio/subtitle claim that matches the active profile’s configured language preferences, not a generic country label or Multi claim. No observed track or newly available logical language is inferred.
- Remaining F07–09 scope: title-level net availability and truly newly available preferred languages require safe, verifiable historical logical membership/edition evidence and real-source reconciliation. Do not silently group by normalized title. Check day/session counts, date churn, same title different stream, removed/returned, hidden rows, all layouts, performance and real-source cases on device. No physical UAT or release is claimed.

## v0.6.6 code 57 — compact cards

Small list uses a 52 × 78 dp poster and one overflow; large list uses 100 × 150 dp and can include overview. Large/small grid uses two/three columns. All card actions (details, playback, favorites, watchlist, viewed toggle) remain in the overflow; no separate watched button below the card. Source claims use compact theme-colored badges, not verified track claims. Preferred claims use primary-container tint. Technical history stays separately accessible. The counts and physical identity projection from code 56 remain unchanged.
