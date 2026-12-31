# Ratings and how long metadata is kept

[Handbook](../README.md) · How to use it: [Ratings](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/ratings.md)

The Companion brings scores per source; StreamCore keeps them apart and picks one.

![The add-on reports the scores of two sources; the source at the top of your list decides which one you see](../diagrams/ratings.svg)

## How it works

StreamCore knows no service. The add-on reports sources as an opaque id with a name, a notice, the kind of identifier that it knows and a mark that changes with the scores (`ratings.v1`, operations 22 and 23, `RatingsWire.kt`). StreamCore asks scores only with identifiers that the add-on itself delivered earlier with a title, at most 200 at a time. A title without that identifier keeps the score it had. There is no search by name.

Scores live in their own table, next to the stored title. The title stays what its own source said, so changing the order needs no new lookup and works without internet. A title is asked again when it was refreshed or when the source has new scores. Switching a source off in the add-on removes its fetched scores here.

## How long metadata is kept

| What | Rule |
| --- | --- |
| Texts, pictures and scores of a title | Refreshed when you open the details after 7 days; removed after 150 days without a refresh |
| Contents of lists and film series | Fetched again after at most 120 days; emptied after 150 days without an answer |
| Your matches, watchlist, favorites, history and own order | Never removed by age |
| Texts and scores from a paired device | Keep the date on which the source delivered them, so 150 days counts for all devices together |

The check runs at the start and every 12 hours while StreamCore is on screen, also when the add-on is gone. Because the match stays, a removed title comes back by itself when it is shown and the add-on is available. The limit is generic; the sources behind the add-ons can ask for it. [Why 150 days](metadata-speed-and-people.md#tmdb-what-the-terms-require).

## One metadata engine

Before v0.8.4 every place that looked up a title (visible cards, details, background, upcoming films, film series, manual choice) had its own copy of the steps around the lookup. `MetadataEngine.kt` now does them once: which title, whether a stored answer is still good, one session with the add-on at a time, search and compare, pictures only in doubt, and storing without overwriting your choice. The places keep their own order of priority; see [priority](priority-execution.md). A new source or field now has one place to be added.

## Limits

- Not tested on a physical phone, and not with real scores: automated tests use invented data.
- Series episodes have no scores of their own.
