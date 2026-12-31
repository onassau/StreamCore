# Data and battery: measurements and design

[Handbook](../README.md) · How to use it: [Less data and battery](../features/speed-and-data.md)

What was measured, and how StreamCore decides that something has to be fetched again.

## What was measured

The real poster grid with a made-up provider and posters of 35–76 kB, before and after, on one computer.

| What you do | Build 160 | Build 161 |
| --- | ---: | ---: |
| Open films | 0.6 MB | 0.6 MB |
| Scroll quickly past 192 films | 10.5 MB | 10.5 MB |
| Scroll slowly back to the top | 6.6 MB | 0 |
| And down again | 5.8 MB | 0 |
| Start the app again, same screen | 0.8 MB | 0 |
| Compare the posters of 12 titles on the screen | 0.6 MB | 0 |
| Scroll past titles that have a poster of their own already | 5.0 MB | 0 |

A poster that was never seen before still has to be downloaded, so the first time through a list costs the same. Not in these figures: looking up descriptions with the Companion.

## Less work for the processor

- A card used to read and open its description and pictures again whenever *any* title was stored. Now only when its own title changed.
- Scores were read completely after every new title. Now only the new ones.

## How it works

`PictureStore` is the only place that keeps pictures. A file is named after a keyed token and its content is sealed, because the address of a provider's poster can contain an account; neither the address nor the picture can be read from the storage. It replaces the rule that posters are never written to disk. `RecentMetadataChecks` is the only place that says whether something was already looked up or compared: the streams, title, poster, rules and add-on are part of the question, so a change of any of them makes it a new one. `MetadataCache` keeps the compressed text and refers to its pictures. Descriptions that were stored before the update still open; nothing has to be fetched again for it.

Tests: [KeptOnDeviceTest](../../app/src/androidTest/java/nl/streamcore/KeptOnDeviceTest.kt).

## v0.9.3 — Everything that is stored counts (build 163)

Until build 162 four things only looked at the 1,000 descriptions that were stored last: filters on genre, score, age, language and running time; the row and view by genre with what is popular; recommendations; and search on another title than the one of your provider, such as the translated one. They now use everything that is stored. Search on the title of your provider always went through the whole catalog.

Measured with 50,000 made-up descriptions in a catalog of 58,710 films, on a computer and not on a phone:

| What | Time |
| --- | ---: |
| Reading what is known of all titles, once after a start and in the background | 0.7 s |
| Looking again after one more title was stored | 5–15 ms |
| Choosing the titles of a filter | 19–36 ms |
| Opening the list of a filter that finds 2,200, 23,600 or all titles | 44, 95 or 134 ms (34 ms without a filter) |
| Reading the rows with such a filter | 64, 140 or 223 ms (221 ms without a filter) |
| Search that also finds other titles | 77–102 ms (24–34 ms without them) |
| All other titles, the first time that you search after a start | 0.5 s |
| Recommendations, at most every ten minutes | 0.5 s |

It takes about 56 MB of memory with 50,000 titles and 34 MB more while you search; Android may take that back at any time, and then it is read again. The database grows from about 150 to 190 MB. For comparison: the way in which a query used to receive its list of titles would take 1.2 seconds for 4,000 titles and 9.7 seconds for 10,000, each time.

`KnownTitles` is the one place through which filters, rows, recommendations and search look at all descriptions. It keeps the genres, scores, titles and names of each one in a small sealed row next to the description, and in memory while there is room. Only what was stored since the last look is opened again. `KeyList` hands the chosen titles to a query in one block, so the work grows with their number and no faster. Other titles are only used with the same evidence as before: the same match, provider and year.

The names of directors, crew and cast are in the same place. Search on them does not exist yet.

The metadata database goes to version 10. The small rows are made again from the descriptions, once, the first time they are needed; no description, choice or picture changes.

Tests: [KnownTitlesDeviceTest](../../app/src/androidTest/java/nl/streamcore/KnownTitlesDeviceTest.kt), [every filter and order](../../app/src/androidTest/java/nl/streamcore/CatalogSelectionTest.kt). To repeat the measurement: `tools/speed/run.sh known`.
