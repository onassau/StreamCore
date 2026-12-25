# Film series and collections · v0.7.8

A film series is a set of films with an order. A collection is how the app shows one series, with your progress. There is no second film: every card leads to the same bundle, with the same watch state.

Status: v0.7.8 (code 108) with Metadata Companion v0.5.0-alpha (code 16), on a feature branch. Automated checks use synthetic series. A physical phone, a real catalog and the live service are not tested yet.

## What the user gets

- **Film details**: the films of the series in a row, the place of this film ("Deel 3 van 8"), and a switch between **Op jaartal** and **Tijdlijn**. The choice is remembered per profile.
- **A film that is missing**: dimmed, with a magnifying glass. A tap opens the regular catalog search with the title filled in, on top of the current page. Back returns to that page. The information icon shows what is known about the film, including the watchlist.
- **Collecties** in the film catalog, in the channel and genre display: series of which at least one film is available. Move or hide it in **Categorieën beheren**.
- **Collection page**: seen and available films, average score, years, running time, time left, and the next film that can be played in the chosen order.
- **Bekijk alles**: all collections, with search, order and filters.

## Rules

| Rule | Reason |
| --- | --- |
| Core never invents an order. Without a known timeline the switch is off and says so | A wrong order spoils a story |
| Films without a known place stand after the timeline and are counted | New films appear before anyone knows their place |
| A disputed order has a note next to the switch | Guides differ for some series |
| Announced films do not count for progress | A series that you finished stays finished until the next release |
| Seen means that any version of the film was seen | The bundle counts, not the file |
| Availability uses the links that lists already use | One matcher, one decision |
| Averages and running time use only what is known, and the label says so | No false precision |

## Metadata

Series are read while the app is open, best known first, over one connection. Known contents are read again after a week, incomplete contents after a day. A film without metadata needs no search, because the series already identifies it: one request per film. An opened collection goes first, then the films next to the opened film, then the rest. This follows the setting for automatic metadata, the resource limits and the rate limit of the extension. An existing match is never replaced.

## Contract `series.v1`

| Operation | Request | Response |
| --- | --- | --- |
| 20 SERIES | a series id, **or** a namespace and title identifier; language | the series: films in order of release, `timeline`, `note`, `complete`, attribution. Absent when the film is in no series |
| 21 SERIES_INDEX | language | at most 200 series, best known first |

`timeline` holds identifiers in the order of the story, each with an optional short label such as a year. It may leave out films or be empty. Core sends no catalog, availability or watch state. An extension without `series.v1` keeps working; the parts described here then stay hidden.

## Storage

Catalog schema 19 adds `external_series` (name, rank, refresh state), `external_series_item` (order of release, place in the story) and `external_series_check` (films that are in no series, so they are asked at most once a month). Titles and links stay in the tables of [external collections](external-discovery-collections.md).
