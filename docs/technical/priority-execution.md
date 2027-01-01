# Priority arbitration · v0.6.7 code 82

*Changed since: the check of running work, the ten quiet minutes and what counts as on screen, see [v0.9.3](#v093--what-is-on-screen-now-build-167).*

[Handbook](../README.md)

![Priority execution](../diagrams/priority-execution.svg)

Code 80 introduced a ten-second metadata mutex timeout; it did not constrain the lock owner. In background metadata cleanup a cancelled dispatcher return could skip lock release and terminal completion. Code 82 always releases the mutex and records the terminal outcome even when cleanup throws. Lock admission itself no longer causes per-title timeout suppression. The existing IPC request deadlines and cancellation remain unchanged.

P0 (details), P1 (visible), P2 (ahead), P3 (category), P4 (rest) use strict priority admission across enabled queues. Active lower-priority cooperative coroutine children are cancelled when higher work appears, with a 50 ms scheduler check; cancellation and resource cleanup may take longer. WorkManager and the foreground identity runner retain pending identity rows, and viewport work retries after priority preemption. Explicit title decisions and guarded cache writes remain protected. Local matching may coexist with metadata at the same priority; no extra parallel Companion calls are added. P3/4 require minimized state and at least 600 seconds free of observed enabled P0–P2 demand. Existing battery/network/consent gates still apply. The priority clock is conservative on process recreation. Android can delay background dispatch.

Resources: independent persistent execution pause per level, Play resumes; Stop cancels the active cooperative attempt and keeps that level paused. Queue records are not deleted. Display filters/opacity are separate; provider sync is independent. A human-review wait releases the metadata gate. Manual lookup uses the same gate.

## v0.8.2 — what is on screen goes first

- The single metadata turn is a priority queue instead of first come, first served: details (P0), then the list on screen (P1), then the rest. Equal levels keep their order.
- Of two pages on top of each other only the upper one looks up metadata; matches that wait for a choice stay. A closed page gives its place at the front of the matching queue back.
- Matching in the background does not start a lookup while the open page or list still has some, and gives its turn back when one waits.
- `busy` means that a cancelled request is still ending in the extension. Lookups wait up to 20 seconds for it and never count it as a failure of the title.
- Details have their own pause after a failure. A failed or uncertain background lookup of the same title does not close them, and a retry by hand always runs.
- The fixed 1.5 seconds after every visible title is gone. `MetadataRateControl` still spaces the requests, and the limits of the provider still apply.

## v0.8.19 — every list with posters

Order: the opened title (P0), the posters on screen (P1), everything else (P2–P4).

| List | Before v0.8.19 | Now |
| --- | --- | --- |
| Catalog grid, list and search results | P1, top to bottom | The same |
| Catalog rails | P1, in arbitrary order | P1, in reading order |
| Discover: home, collections, categories, For you, lists | No lookup of its own | P1, in reading order |
| My library and Catalog Time Machine | No lookup of its own | P1, in reading order |
| Swipe result and related titles in the details | No lookup of its own | P1, in reading order |
| Film series in the details | P2, like background work | P1, on screen first |
| Page of a film series or a person | P1, order of the list | P1, on screen first, also after scrolling |

- Every poster reports itself to the list around it (`PosterShelf`), so a new list only needs `OnScreenPosters`. Channels do not count.
- One page asks at a time. A page under the details, a person, a search or another page asks nothing until it is on top again.
- A picture of a title that is not in the catalog has its own download lane in the add-on. While one on screen waits, P2–P4 step aside.
- A background refresh of a list or the release calendar that steps aside is not a failure and stays due.
- Automatic metadata for visible titles must be on, as before. The add-on's request limits are unchanged.

## v0.9.2 — three groups in plain words

Since build 147 the numbers are only in the terminal. The five levels and their order did not change, and the stored choices keep working.

<img src="../images/processes.webp" alt="Three groups with a switch each, unfolded to their tasks" width="300">

| Group | Levels | Blocks in the bar, in this order |
| --- | --- | --- |
| Needed now | P0, P1 | Details · Watch request · On screen |
| Up next | P2 | Ahead · Devices · Sources · Get ready |
| In the background | P3, P4 | Category · Catalog |

- **One switch per group** (`ProcessGroup`) pauses its levels and cancels what runs. Pause and Stop of before did the same. Pausing "needed now" is allowed, and the screen says that details and posters stay empty.
- **Outside the switches:** a watch request always goes on, sources are refreshed under their own conditions, and what you get ready has its own buttons. "Up next" does pause the automatic batches to other devices, not what you send yourself.
- **The bar only reads.** `DeviceTasks` follows the deliveries that the add-on reports. `ACTIVE` and `SENT` are work; `PLANNED` and `WAITING` are only counted. An exchange without news for two minutes no longer counts as running.
- **The real order between devices is made in the add-on** (`KnowledgeSync.priority`): a watch request goes first, then what somebody asked for by hand, then the batches. The bar shows that order.
- **An exchange ranks after P2** (`demandLevel`): P3 and P4 step back for it. Receiving ranked as P1 before, and cancelled lookups of the next posters.
- **Not in the bar:** converting a film for a TV and playing there, which has its own bar; extra subtitles, which are fetched while the player covers the screen.
- **Where the bar is:** the tabs, a series page, Time Machine, Discover and every page on top that looks up metadata (`WithProcessBar`). Not in the player, the kids screen, swiping, the picture viewer and the settings. The bar with the main tabs belongs to the five tabs; a page with a back arrow hides it.

## Acceptance
- P4 IPC in progress, P1 becomes runnable: P4 yields/cancels, P1 proceeds without a contention timeout or stale active trace.
- P0 interrupts P1/P2; P1 must precede P2, and P3 must precede P4 among enabled pending work.
- Foreground P3/P4 cannot start, including after ten minutes; minimized P3/P4 cannot start before ten minutes with no high demand.
- Pause/Stop each level during a request, confirm terminal completion and released mutex; Play resumes pending work; restart preserves settings.
- Verify opening detail, scroll, poster rules, explicit matches, background opt-ins and import/playback independently.

Exact Android CI and physical owner UAT pending.

## v0.9.3 — Looking ahead in collections

- **A page of Discover looks ahead.** `LookAhead` gives the 50 titles after the last one on screen to the list around it, once scrolling stops. They are P2 and only start when everything on screen (P1) is done. The rows on the start pages do not look ahead yet; the catalog grid already did.
- **A lookup survives scrolling** while its title is still on screen. Each new row used to cancel it, so slow scrolling never finished one.
- **A match no longer interrupts the next lookup.** The title that was just matched was compared as P0 and cancelled what ran. It is P1 now, in front of the other titles that wait to be compared. "Details" in the bar therefore no longer counts it.

## v0.9.4 — Collections in the overview (build 176)

The collections on screen are P1, the others P2; "Ahead" counts their films. P3 and P4 wait for them. [The queue](film-series.md#the-queue-of-the-overview).

## v0.9.3 — What is on screen now (build 167)

- **Each list tells what it shows** (`ProgressiveIdentityRunner.show` and `hide`), once it has stood still for 300 ms. Before, every card that passed by was offered as P1 and stayed P1, oldest first, so titles far above the screen went before the ones in view and kept P2 waiting.
- **What leaves the screen gets priority −1**: P2, after everything in view and before the rest of the catalog. A comparison of its posters that is still running gives way. A title that was just matched keeps its turn.
- **How far P2 looks** depends on the charger, the network and the battery (`lookAheadTitles`), and is the same for the catalog, search, Discover and the pages of rows (`RailsAhead`). Titles are checked in parts of 40, so the first lookup does not wait for the last check, and a title that needs nothing is not checked again on the next stop.
- **P3 and P4 may also start while a stored title plays on a TV and this device is charging** (`CatchUp`), also with the app open. P0 to P2 still go first and paused groups stay paused.


## v0.9.5 — Engine-owned metadata turns

All sessions acquire their turn in `MetadataEngine` after preparation, release through `finally`, and do not hold it while waiting for manual selection or a rate-limit cooldown. A provider quota response is a waiting phase on the original request, not a failed title, completed task, or new queue entry. The provider cooldown is separately scoped and cannot be evicted by title failures. The request keeps its priority and waits outside the gate; when due, current P0/P1 demand goes first. A request that leaves view is cancelled by the existing priority rules without writing a negative title check. Deliberate quota/admission waiting does not consume the active network budget; each IPC and busy retry remains bounded. An actual timeout or failed title retains its existing cooldown semantics. Screens submit requests rather than lock the shared gate. Background evidence closes its network turn before waiting for a guarded catalog write; the metadata and catalog gates are not nested on this path. Collection banners publish virtual local-film demand at P1 when visible and P2 ahead within the poster look-ahead budget; P1 and P2 share existing admission rules. This is a bounded maintenance step, not the complete planned card-engine consolidation.
