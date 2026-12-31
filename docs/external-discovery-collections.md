# External collections, discovery and swipe · v0.7.x

<img src="images/showcase/en/lists.webp" alt="What shall we watch tonight? Lists and collections, and films with an anniversary today." width="100%">

Popular, new or out on this very day: every list is compared with your own catalog, so you see at once what you can play.

![Pick a list, your device compares it, and you see what you have.](diagrams/tour/lists.svg)

**One canonical media identity. One movie bundle. Multiple collections. Multiple discovery experiences.**

An external list is a way of looking at the library you already have. It is never imported as media. A film that is in ten lists and at three providers stays one bundle with one card, one detail screen and one watch state.

![From sources to one experience](diagrams/external-collections.svg)

Status: v0.7.4 (code 104) with Metadata Companion v0.4.0-alpha (code 15), released in v0.8.0. Automated checks use synthetic lists and extensions. A real list service, a physical phone and a real catalog are not tested yet.

## What the user gets

- **Discovery** (compass icon): own collections, list browser, swipe, and the part of the watchlist that is not in the catalog yet.
- **List browser**: the sources that the extension offers, with their own search, address or number, and filters. A list can be viewed before it is added.
- **Rails**: collections stand between provider channels and genres. **Categorieën beheren** orders, hides and edits all of them in one place, for films and series and per display mode.
- **Collection editor**: combines external lists, channels, genres, provider categories, watchlist and favorites. Availability filter, order, hide watched films, refresh interval, visibility.
- **Completeness** (v0.7.1): a series shows how many released episodes are available, what is missing per season, and which other source has it.
- **Release calendar** (v0.7.1): films and episodes from the watchlist, own lists and followed series, as a list or a month.
- **Voor jou** (v0.7.2): suggestions from the own catalog, each with its reason. Also a rail, a swipe pile and a source in the editor.
- **Swipe**: every rail or combination of rails can be the pile, films or whole series, for one person, for several people who take turns on one device, or for people who each use their own device ([v0.7.4](live-swipe.md)). The page asks only what, who and start. All other choices are on **Instellingen → Voorkeuren → Swipen**, which the gear opens directly; going back continues the same pile.
- **Swipe card** (v0.7.3): title, year, length, seasons, classification, genres, rating, summary and people, from saved metadata. A slider that is always visible sets trailers to play or pause. Trailers start after a card has rested for 0.7 seconds, without sound by default, from a trailer you linked or the chosen extension. The pile uses one player, which stops with the card.

| State | Meaning |
| --- | --- |
| Beschikbaar | A confirmed version is in the active catalog and opens like any other title |
| Mogelijk beschikbaar | Something resembles it. Never played or counted as available before the user confirms |
| Niet beschikbaar | Not found at the enabled sources |
| Binnenkort | Not found, and the release date is in the future. Its page leads with [the trailer and the facts](film-series.md#a-film-that-is-still-to-come) |
| Verwijderd | Was available before; the sources no longer offer it |

A title that is available but falls outside the current catalog filters is left out of that view. It is not called unavailable.

## Decisions

| # | Decision | Reason |
| --- | --- | --- |
| ADR-1 | Collections are a layer above the catalog. They store references and order, never streams or copies | One bundle, one watch state; deleting a collection cannot remove media |
| ADR-2 | Linking reuses the identities that matching already accepted, then the normalized title and year of the existing index. No second matcher | Decisions stay in one place and behave the same everywhere |
| ADR-3 | Order of authority: user decision, accepted identity, exact title and year. A near year or missing year is only *possible* | A wrong automatic link is worse than a question |
| ADR-4 | List refresh and availability are separate. Import, match and visibility changes only recompute local links | An import needs no network; a list refresh needs no import |
| ADR-5 | Core has a generic, versioned contract (`lists.v1`). Services, endpoints, sign-in, genre numbers and attribution belong to the extension | Core stays neutral and works alone |
| ADR-6 | Identifiers are namespaced and stored as local keyed tokens. The readable reference is encrypted | A second source can be added without collisions |
| ADR-7 | Swipe sessions belong to Core and stay on the device. Ratings belong to a session and never change a profile, library or recommendation | Mesh carries the same session without owning it since [v0.7.4](live-swipe.md) |
| ADR-8 | With an age limit, a title without a known classification is left out | Unknown cannot be called suitable |
| ADR-9 | Episodes are compared by season and episode number only. Specials are left out; a source that was not read is *unknown*, never *missing* | Titles of episodes differ too much per provider to decide anything |
| ADR-10 | Suggestions are fixed rules over local data, not a model. Every suggestion has one named reason. History is a separate opt-in | It can be explained, tested and repeated, and nothing leaves the device |

## Architecture

| Part | Responsibility |
| --- | --- |
| `ipc/ListsWire.kt` | Contract, limits and strict codec. Identical in both apps |
| `EpisodeLogic.kt`, `SeriesSchedule.kt` | Season schedules, comparison with the sources, calendar, refresh of followed series. Catalog schema 18 adds two tables |
| `SeriesCompletenessUi.kt`, `CalendarScreen.kt` | Completeness panel and release calendar |
| `Recommendations.kt` | Rules and local input for suggestions. Stores nothing |
| `CollectionDb.kt` | Catalog schema 17 and metadata cache schema 6. Both migrations only add tables |
| `CollectionEngine.kt` | Definitions, list contents, links, availability, watchlist, refresh schedule, notifications |
| `CollectionLogic.kt` | Pure rules: link, state, combine, deduplicate, filter, sort, count, rail order |
| `SwipeLogic.kt` | Candidates, sessions, matches, age classifications |
| `SwipeDeck.kt`, `SwipePreferences.kt` | Moving pile, card, shared trailer player; settings per profile |
| `CollectionRails.kt`, `CollectionCards.kt`, `DiscoveryScreen.kt`, `SwipeScreen.kt` | Screens, on top of the existing cards, details and playback |

### Contract `lists.v1`

Operations 12–18 on the existing paired service: status and sources, browse, list, items, artwork, cancel and streaming services. Core sends a search text, chosen options, a list reference, artwork keys and the language. Since v0.8.0 list requests also carry `appLanguage`, the two-letter language of the app itself, so names and explanations of lists follow it; an extension may ignore it. Limits: 100 titles per page, 50 pages, 200 KB per answer, six images per request. Core keeps at most 2,000 titles per list. An unknown field, a duplicate or an oversized value rejects the whole answer. An older extension is reported as incompatible; everything local keeps working.

### Contract `episodes.v1`

Operation 19: Core sends the namespace and identifier of one series and the language, and receives season, number, title and release date per episode, plus whether the series has ended and whether the answer is complete. Limits: 60 seasons and 2,000 episodes. An incomplete answer keeps the seasons it does not mention; a failure keeps everything. An older extension is reported as incompatible.

### Performance

- One catalog projection serves all rails and collections. There is no catalog scan per list and no request per card.
- Links are computed in batches of 200 titles through indexes, and only differences are written.
- Images are fetched in batches for visible cards and kept in bounded memory and disk caches.
- At most one list that is due is refreshed at a time, at P2, while StreamCore is open; a failure waits 30 minutes. A refresh the user asks for runs at P0. Both are visible in the process overview, and the extension controls the pace towards its service.
- Followed series are updated one at a time at P2, only after the user turns that on. The calendar and the comparison read local tables.
- Suggestions are recalculated when the watchlist, favorites or history change, and at most every ten minutes when only metadata was added.
- A complete refresh replaces the old contents in one transaction. A failed one keeps them.

### Privacy

The extension never receives provider details, stream addresses, the catalog, watch history or profile data. For a season schedule it receives the identifier of that series. Following automatically sends the identifiers of recognized series on the watchlist and in favorites, and is off by default. Suggestions send nothing. Comparing happens on the device. Which streaming services offer a title is requested only when the user asks for it. Without the extension, collections, contents, links, watchlist and swipe sessions remain. Notifications are off until the user turns them on and are created on the device.

## Phases

| Phase | Contents | State |
| --- | --- | --- |
| 1 | Contract, storage, links and availability | Built, v0.7.0 |
| 2 | List browser, collections in rails, editor, full view | Built, v0.7.0 |
| 3 | Swipe for one person or several people on one device | Built, v0.7.0 |
| 4 | Watchlist for titles outside the catalog, local notification | Built, v0.7.0 |
| 5 | Seasons and episodes available per series; release calendar; more discover filters | Built, v0.7.1 |
| 6 | Local, explainable recommendations | Built, v0.7.2 |
| 7 | Personal lists with an account at the source | Planned; needs sign-in in the extension and separate consent |
| 8 | Swipe with other devices of the household (Mesh) | Built, [v0.7.4](live-swipe.md) |
| 9 | Swipe with friends outside the household (Community) | Planned; needs its own consent design |

Dependencies: phase 2 builds on the [catalog rails](catalog-discovery.md), phase 1 on [matching](intelligent-matching.md) and the [identity index](progressive-identity-index.md), phase 8 on [device sync](bundle-knowledge-sync.md).

## Acceptance criteria

| # | Criterion | Evidence |
| --- | --- | --- |
| 1 | Discover and add an external list from Core | Contract test with a synthetic extension. Real service: open |
| 2–3 | Use it as a rail between provider categories | `CollectionLogicTest` |
| 4–5 | Link to existing bundles without copies | `CollectionDeviceTest`: one title, two lists, two sources |
| 6 | Same details and playback | The existing card, details and player are used. Physical test: open |
| 7–8 | Open in full; search, sort and filter | `CollectionLogicTest`. Physical test: open |
| 9 | An import updates availability without fetching the list | `CollectionDeviceTest` |
| 10 | Combine local and external sources without duplicates | `CollectionLogicTest` |
| 11 | Swipe through any collection or combination | `SwipeLogicTest`, `CollectionDeviceTest` |
| 12 | Core works without add-ons | `DiscoveryUiTest` |
| 13 | No hang when the extension is unreachable | Synthetic extension that never answers |
| 14 | Manual decisions are protected | `CollectionDeviceTest`: refresh, import and reused provider number |
| 15 | No noticeable performance loss | Synthetic: 40 lists of 500 over 40,000 titles; 2,000 titles linked. Phone measurement: open |
| 16 | Missing, unknown and upcoming episodes are told apart | `EpisodeLogicTest`, `CollectionDeviceTest` |
| 17 | The calendar works from local data | `EpisodeLogicTest`, `CollectionDeviceTest` |
| 18 | Suggestions name their reason and use history only after consent | `RecommendationTest`, `CollectionDeviceTest`. Usefulness with a real library: open |

## Physical test

1. Install StreamCore and the Companion, pair them, and add a popular selection, a film series and a public list.
2. Check order and counts with the real catalog. Open an available and an unavailable title.
3. Synchronize a source and check that availability changes without a list refresh.
4. Reject one link and confirm a possible one. Refresh the list and check both choices.
5. Swipe with two people; play a match.
6. Open a series with gaps, request its episodes, check another source, and look at the calendar.
7. Open **Voor jou** with and without history; judge whether the reasons are right.
8. Turn off the network, and then remove the Companion. Everything known must stay usable.
