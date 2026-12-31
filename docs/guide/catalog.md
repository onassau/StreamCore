# Browse movies, series and TV

[Documentation home](../README.md)

<img src="../images/showcase/en/cinema.webp" alt="Your list, now a cinema. Rows of posters, a featured film and the series." width="100%">

Films and series open like a streaming service: one title in the spotlight, rows of posters below. Prefer a plain list? Four views are one tap away.

![Four views: large list, small list, large grid and small grid.](../diagrams/tour/grid.svg)

## Discover movies and series
*Development version (v0.6.16).* Movies and series open with a billboard of up to five of your own titles that have a picture, followed by rows of posters.

<table><tr>
<td align="center"><img src="../images/movies.webp" alt="Billboard above a poster row" width="230"><br><sub>Billboard</sub></td>
<td align="center"><img src="../images/rails.webp" alt="Poster rows by channel" width="230"><br><sub>Rows</sub></td>
</tr></table>

Use the round view button next to the filters to choose:

| Choice | Result |
| --- | --- |
| Alles onder elkaar | One catalog with the four views below |
| Gegroepeerd per kanaal | A row per channel; group similar names with **Kanalen beheren** |
| Genres | A row per genre; edit the list yourself |

Movies and series remember their own choice. [More about discovery](../catalog-discovery.md).

## Choose a view
Use the four adjacent icons in the catalog header, from left to right:

| Icon | View | Best for |
| --- | --- | --- |
| Two list rows | Large list | Artwork, title and available summary |
| Four list rows | Small list | Fast scanning |
| Four squares | Large grid | Larger posters |
| Nine squares | Small grid | More titles on screen |

![Four modes and return navigation](../diagrams/catalogus-tweaks.svg)

Search by title, filter by source, group or year where available, and change sorting. Star titles or channels to find favorites again. The TV grouping menu is separate from film/series bundling.

## Open a title
With a paired ready optional metadata companion, tapping a movie opens details; without one, tapping normally starts playback. A series opens its episodes without a ready companion. Long-press for direct playback/episode navigation; the information button always opens details. When smart playback is disabled for a grouped movie, use the manual stream chooser instead of automatic group play. TV and EPG entries open their channels.

Back returns to the preceding detail, episode or catalog screen and restores the in-memory scroll anchor. This is not a permanent navigation history after Android terminates the process.

## Reduce duplicates
Enable **Smart film bundling** to display confirmed film/series versions together. Local stream matching (PMII) maintains identity evidence independently. Bundling off shows physical entries without deleting existing relationships. Seamless works on a bounded loaded window, so counts and duplicates can change during browsing; it is not a full-library global deduplication pass.

Open details to compare versions. A pencil opens a review with original artwork, titles and available metadata reference. Confirm only if the originals are the same title; select no match for known differences, or leave unsure. Reset an earlier decision if needed. Metadata is never copied from one stream to another just because posters match.

## Automatic Poster Matching
With PMII enabled, use **Observe** first. Strong poster similarity is a suggestion, not proof. **Automatic** may confirm compatible versions, including banners or slight color changes, only when all required cross-pair evidence agrees. An explicit rejection or incompatible identity blocks that merge; a low similarity does not prove different films. Identical posters can also be reused incorrectly by a source.

![Local poster evidence and group review](../diagrams/automatic-poster-matching.svg)

No cloud AI, extra stream openings or whole-catalog poster sweep. See [settings](settings.md) and [technical rules](../automatic-poster-matching.md).
