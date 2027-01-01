# Film series: the StreamCore half

[Handbook](../README.md) · How to use it: [Film series](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md)

The Companion knows the series and their order; StreamCore compares them with the catalog and keeps your own order.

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

Series are read while the app is open, best known first, over one connection. Known contents with upcoming or newly released films are read again after a week or a month, as chosen in the settings, and incomplete contents after a day. A series whose mark changed is read again at once. A film without metadata needs no search, because the series already identifies it: one request per film. An opened collection goes first, then the films next to the opened film, then the rest. This follows the setting for automatic metadata, the resource limits and the rate limit of the extension. An existing match is never replaced.

### The queue of the overview

Since v0.9.4 (build 176) the overview looks up the films of its collections one collection after another, with the same steps as an opened collection (`SeriesMetadata`): first the films that are possibly in the catalog, then the details of those that are.

- **Order:** on screen (P1), below the screen, scrolled past, and last the collections that the filters leave out (all P2). One of those can get its first certain film this way and then appears under **In my catalog**.
- Somebody who scrolls is not kept waiting: work that is no longer on screen stops when something on screen waits.
- It goes on while a collection or film that was opened from the overview is on top, and ends when the overview is closed. Each film is asked once per visit; what was answered before is not asked again.
- On mobile data, or with a low battery without the charger, only the collections with the next 50 or 25 titles are done. The line above the list then says that the rest waits for Wi-Fi.
- Automatic metadata, the switch of the group **Up next** and the pauses of the add-on apply as everywhere.

`CollectionQueue` holds the order and what this visit did; nothing of it is stored. The collections are read once for the overview and the collection on top of it, so going back shows the list at once, at the collection that was in view.

## Contract `series.v1`

| Operation | Request | Response |
| --- | --- | --- |
| 20 SERIES | a series id, **or** a namespace and title identifier; language | the series: films in order of release, `timeline`, `note`, `complete`, attribution. Absent when the film is in no series |
| 21 SERIES_INDEX | language | at most 200 series, best known first. Optional `revisions`: a mark per series that changes with its contents |

`timeline` holds identifiers in the order of the story, each with an optional short label such as a year. It may leave out films or be empty. Core sends no catalog, availability or watch state.

Since v0.9.2 (build 146) `own` is an optional boolean on both operations. In the answer to 21 it says that the extension can name the collection that a title has of its own. Only then Core sends it with 20 and a title identifier: the answer is that collection, or absent when the title has none or when it holds nothing that the known series of the title lacks. An older app on either side does not send it and sees no difference.

### Between devices

There is no new operation in Mesh IPC 1. Since v0.9.2 (build 146) a shared change travels like a message of [watching on another device](watch-on.md#the-contract): an ordinary bundle with namespace `streamcore.series` and external identity `edit`, in the background. The tokens have a key of their own, `HMAC-SHA256(session key, "SC-SERIES-1")`, so an older StreamCore finds nothing in common and stores nothing. The content is JSON with the whole state of one series.

| Field | Meaning |
| --- | --- |
| `v` | 1 |
| `series` | The id of the series, as the extension gives it |
| `at`, `device`, `from` | Time in milliseconds, a random id of the device, and its name. The highest `at` counts, then the highest `device`. More than a day ahead of the clock is refused |
| `added` | Films in the form of `lists.v1` |
| `removed`, `order` | `namespace/id` for each film |

Without films in all three the series is as the extension tells it.

 An extension without `series.v1` keeps working; the parts described here then stay hidden.

## Storage

Catalog schema 19 adds `external_series` (name, rank, refresh state), `external_series_item` (order of release, place in the story) and `external_series_check` (films that are in no series, so they are asked at most once a month). Titles and links stay in the tables of [external collections](external-discovery-collections.md). Own orders and ignored suggestions are preferences of the profile, outside the catalog.

Catalog schema 20 (v0.9.2) adds `external_series_edit`: per profile and series the films that you added or left out. The title of an added film is kept as long as a profile uses it. Shared changes stand there once, next to those of the profiles, and their newest state per series is kept in an encrypted file.

A series is stored per extension, but only one extension is in use. Since v0.8.12 a series that another extension stored under the same id continues under the one in use: its films stay visible, it is read again first, and the own order and ignored suggestions move along. If the extension in use already has the series, only that one stays, with its own order if there is one. This happens when the list of series is read, and once after the update.


## v0.9.5 — Incremental collection requests

Visible collection banners expose local available or possible member films as virtual P1 cards, with following banners as bounded P2. Eligibility is rebuilt using persisted metadata and check records, committed active-catalog/link/title changes (the same catalog basis as Time Machine), and periodic local reevaluation of expired checks. Opening a screen does not by itself mark collections stale. External collection discovery, changed provider revisions, incomplete contents and explicit refresh remain intact. Periodic complete-series refresh is restricted to series with an announcement or a release date since the last fetch. Upcoming dates within three calendar months are Soon; later or unknown dates are Announced. No broad unfinished-collection counter is shown.
