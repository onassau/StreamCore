# Ratings from more than one source, and how long metadata is kept

*Development version (v0.8.4).* [Documentation home](README.md)

<img src="images/showcase/en/ratings.webp" alt="The score you trust, on top. A film with its score, and the order of the sources." width="100%">

You trust one score more than another. Put that source on top, and see one number.

![The add-on reports the scores of two sources; the source at the top of your list decides which one you see](diagrams/ratings.svg)

## Choose which score counts

An add-on can offer more than one source of ratings. Under Settings → **Metadata, trailers en processen** → **Metadata ophalen** → **Beoordelingen** you put them in order with the arrows, like the trailer sources.

- The first source with a score for the title counts. The next one fills the gap.
- Score and number of votes always come from the same source. They are never mixed or averaged. The name of the source is next to them.
- A new source goes above the one that also delivers the texts, until you choose an order yourself.
- The order counts on details, cards, filters and in **Voor jou**. Lists of an add-on, such as "Top rated", keep the score and order of their own source.
- With one source there is nothing to order, and the settings say so.

Posters, texts, people and trailers do not change: only the score does.

## One number, not two after each other

Texts and scores come from different places, so a new title can arrive before its preferred score. Since v0.8.20 a card then shows **★ …** in the place of the score, until that source has answered. If it has no score, the next source counts. The placeholder only appears when an answer can be expected: the source is on, has scores, and knows this kind of identifier. When the add-on is away, fails twice or takes longer than 12 seconds, the known score is shown. Filters and suggestions do not wait and use what is known.

## How it works

StreamCore knows no service. The add-on reports sources as an opaque id with a name, a notice, the kind of identifier that it knows and a mark that changes with the scores (`ratings.v1`, operations 22 and 23, `RatingsWire.kt`). StreamCore asks scores only with identifiers that the add-on itself delivered earlier with a title, at most 200 at a time. A title without that identifier keeps the score it had. There is no search by name.

Scores live in their own table, next to the stored title. The title stays what its own source said, so changing the order needs no new lookup and works without internet. A title is asked again when it was refreshed or when the source has new scores. Switching a source off in the add-on removes its fetched scores here.

## With paired devices

A film that you synchronize takes its known scores along, with the names and notices of the sources (owner decision, 27 December 2026: everything that was fetched may be shared between paired devices). The other device shows them too, also when it has no add-on or has the source switched off. A score that a device fetched itself is only replaced by a newer one. An older StreamCore ignores the scores and receives the rest as before.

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
