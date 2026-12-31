# My Library · v0.6.4 · code 48

> **State now, 29 December 2026:** released since v0.6.7. The app now has five tabs. Favorites and the watchlist belong to one stream; per film is planned for [v0.9.4](roadmap.md#planned-one-answer-and-one-form-of-storage). Current state: [What works, and how we know](what-works.md).

[Roadmap](personal-library-roadmap.md) · [Core foundation](core-foundation.md)

<img src="images/showcase/en/library.webp" alt="Never look for it again. The library of one person, and a film page." width="100%">

What you started, starred or saved for later stands in one tab. Tap it and go on.

![Stop halfway, find the title in your library, go on at the same place.](diagrams/tour/library.svg)

![Local My Library](diagrams/my-library.svg)

## Local collections
A sixth navigation destination centralizes the former history and continuation shortcuts. Five sections: Continue Watching (unfinished physical position, including an in-progress rewatch); Watchlist (independent bookmark); Favorites (star); Recently Watched (actual recorded playback ordered by last played); Watched (explicit or observed completion, ordered by revision). Search and media-kind filters are local. Existing movie/series detail and catalog components are reused. Existing continuity and history settings remain independent and do not erase data. Watchlist and favorites operate without either feature enabled. No account or add-on required.

Collection paging queries current managed catalog, enabled sources, profile and exact physical source+kind+ID before rendering. History validates exact movie locators and local episode visibility; provider-only episode history can be shown if its parent is eligible, and is revalidated against the listing at playback time (no extra probes). History is progressively loaded in 100-entry windows; legacy continuation requires unambiguous active ID, and retains its previous 300-ID limit. No implicit cross-stream watched state or favorite propagation. A saved unavailable item remains stored but is not shown as playable. Provider-only bookmarked episodes without committed catalog rows are retained but not listed until available in the catalog.

Old favorites remain in legacy storage. Recovery shows currently visible matching physical candidates not already favorited; the user explicitly picks the desired star. Multiple candidates and previously removed old favorites may appear; they are never automatically attached. Missing/hidden candidates are not exposed. No new Room migration is needed (schema 14).

## Stream origin and ranking
Player Stream Information shows original provider title, group, source name/type, media kind, local reference, verified numeric native ID when the import ID exactly matches, and URL origin by default. A deliberate local reveal displays the original input URL in a horizontally scrollable secure dialog; screenshots are blocked in this dialog, and redirect destinations are not captured. The same protected comparison is available in movie version review. Exact stored URL equality/difference is evidence only, not automatic identity or history merging. Non-Xtream/opaque IDs remain local references. The available-stream cards show raw title and a verified ID or short local reference to distinguish alternatives before playback. No source credentials or raw URL copied, exported, logged or sent to add-ons.

Ranking remains suitability, not same-content confidence: an observed smooth start adds eight points before clamping to 100. Same title, poster, duration, tracks and source do not prove identical physical streams. No stream probes added.

## Acceptance
Automated: local history section semantics, URL redaction, native ID proof, profile and collection isolation, current source and hidden-row exclusion, explicit legacy recovery, existing migrations/metadata/grouped catalog/player regressions. Physical checks: each section, search and type filters, save/remove from cards and details, reboot, old references, disabled history/continuity, source visibility changes, stream information and no-addon playback. Owner authorized continuing from green foundation without physical UAT. Code 45 Android and integration CI green on cd3a56b; code 48 correction CI pending; no release/signing.

## Owner feedback correction (code 48)
Four existing list/grid display modes are available for episode lists and every library section, with profile-scoped layout preferences. Season headings still span the entire grid. Episode cards expose compact action rows and a dedicated detail surface. Only a unique matching season/episode within the selected series version’s stored metadata is eligible; missing or ambiguous data falls back to local provider details. The metadata action opens the existing parent-series metadata flow; no new episode lookup protocol. Episode detail and underlying lists remain composed during playback; the series catalog and series detail remain the original navigation parents. Movie comparisons show exact URL relation separately from ranking. Provider posters and independently stored metadata posters are displayed in separate columns, never treating a backdrop as a poster or propagating cached metadata across streams. Different artwork is inconclusive; human review and existing identity constraints remain in force.

Code 46 (`11ce1cc`) failed the history security gate on a synthetic test URL. Code 48 is based directly on verified code 45 with a harmless fixture; the original ref is retained, no scanner exceptions or history rewrites.

Code 47 (`7a6a946`) passed security and companion gates; Core lint rejected the history producer shape. Code 48 uses explicit remembered state and a cancellable effect; no lint suppression.
