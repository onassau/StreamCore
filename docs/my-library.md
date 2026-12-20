# My Library · v0.6.4 · code 45

[Roadmap](personal-library-roadmap.md) · [Core foundation](core-foundation.md)

![Local My Library](diagrams/my-library.svg)

## Local collections
A sixth navigation destination centralizes the former history and continuation shortcuts. Five sections: Continue Watching (unfinished physical position, including an in-progress rewatch); Watchlist (independent bookmark); Favorites (star); Recently Watched (actual recorded playback ordered by last played); Watched (explicit or observed completion, ordered by revision). Search and media-kind filters are local. Existing movie/series detail and catalog components are reused. Existing continuity and history settings remain independent and do not erase data. Watchlist and favorites operate without either feature enabled. No account or add-on required.

Collection paging queries current managed catalog, enabled sources, profile and exact physical source+kind+ID before rendering. History validates exact movie locators and local episode visibility; provider-only episode history can be shown if its parent is eligible, and is revalidated against the listing at playback time (no extra probes). History is progressively loaded in 100-entry windows; legacy continuation requires unambiguous active ID, and retains its previous 300-ID limit. No implicit cross-stream watched state or favorite propagation. A saved unavailable item remains stored but is not shown as playable. Provider-only bookmarked episodes without committed catalog rows are retained but not listed until available in the catalog.

Old favorites remain in legacy storage. Recovery shows currently visible matching physical candidates not already favorited; the user explicitly picks the desired star. Multiple candidates and previously removed old favorites may appear; they are never automatically attached. Missing/hidden candidates are not exposed. No new Room migration is needed (schema 14).

## Stream origin and ranking
Player Stream Information shows original provider title, group, source name/type, media kind, local reference, verified numeric native ID when the import ID exactly matches, and URL origin only. Userinfo, all path segments, query, fragments and redirected URL are deliberately hidden. Non-Xtream/opaque IDs remain local references. The available-stream cards show raw title and a verified ID or short local reference to distinguish alternatives before playback. No source credentials or raw URL copied, exported, logged or sent to add-ons.

Ranking remains suitability, not same-content confidence: an observed smooth start adds eight points before clamping to 100. Same title, poster, duration, tracks and source do not prove identical physical streams. No stream probes added.

## Acceptance
Automated: local history section semantics, URL redaction, native ID proof, profile and collection isolation, current source and hidden-row exclusion, explicit legacy recovery, existing migrations/metadata/grouped catalog/player regressions. Physical checks: each section, search and type filters, save/remove from cards and details, reboot, old references, disabled history/continuity, source visibility changes, stream information and no-addon playback. Owner authorized continuing from green foundation without physical UAT. CI pending; no release/signing.
