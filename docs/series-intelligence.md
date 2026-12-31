# Series Intelligence · v0.6.3 · code 44

[Roadmap](personal-library-roadmap.md) · [Watch state](watch-state-history.md)

<img src="images/showcase/en/series.webp" alt="Pick up right where you left off. A series page with seasons and episodes." width="100%">

Open a series and the next episode is ready. What you have seen, half seen or miss is visible at once.

![A season with seen, half-seen and missing episodes, and one button to continue.](diagrams/tour/series.svg)

![Series Intelligence](diagrams/series-intelligence.svg)

- Settings → Profiel en privacy → Verder kijken en geschiedenis → Series Intelligence, independent persistent switch (default on). Disable without losing data. Watch History still controls seen state; Continuity still controls position and partial progress.
- Physical parent source+ID+locator and exact physical episode locator, not title/season-number equivalence. No automatic transfer to another source, version, edition or provider. Conflicting duplicate physical IDs are excluded. Explicit episode numbering is used before title parsing; unknown numbers/specials remain manually playable, not automatic recommendations.
- On opening a series or resuming an episode via history, use current eligible local episodes, or the provider series listing only when no local episode rows exist. Revalidate physical parent, exclude locally hidden episodes, never fetch a provider list to circumvent local visibility. No extra background provider probes.
- Show live episode watch state, aggregate seen count and partial progress (when duration is known) per season/series. Catalog cards and details show last observed local list after it has been opened; they do not promise live provider completeness. A group represents the particular physical series displayed.
- First successful non-empty listing establishes a baseline. Later new physical locators are highlighted as newly observed/available, not necessarily newly released. Empty/failed response never replaces baseline. No removal or reappearance event is inferred; acknowledged or already known physical episodes do not reappear as new. Explicit acknowledgement clears highlights.
- Recommend the earliest unambiguous numbered unwatched episode, or next unambiguous unwatched after current for auto-next. Ambiguous duplicate episode slots stop automatic selection; no cross-provider switch. When disabled, existing next-episode behavior remains.
- Encrypted atomic local Store snapshot (schema 1, default local profile), hashed episode/parent locators only, maximum 128 series and 20,000 retained locators total; maximum 2,000 current episodes per parent snapshot. Eviction restarts observation baseline, not watch state. Oversized or invalid observations leave prior snapshot intact. Existing Room v13 watch state is unchanged.
- No companion or external service needed. Shared/logical series equivalence and background catalog deltas remain separate work; no promise of provider completeness or real-time release alerts.

## Validation

Unit tests exercise physical scoping, first baseline, additions/reappearances, conservative partial progress, seen state isolation and duplicate ambiguity. Device tests exercise encrypted Store round trip. Full CI and physical acceptance remain separate; owner authorized development without physical UAT of v0.6.2.

## CI evidence

[Android CI](https://github.com/onassau/StreamCore/actions/runs/50559954398) and [integration](https://github.com/onassau/StreamCore/actions/runs/50559954414) green at `9d2baff` (code 44); [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50559954398/artifacts/17338782651). Physical UAT not performed; owner authorized the Core foundation.
