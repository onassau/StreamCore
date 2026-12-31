# Speed

*v0.9.3, 30 December 2026. Built and tested automatically; not yet measured on a phone.* [Documentation home](../README.md)

![Before and after, per action](../diagrams/speed-v093.svg)

## What was measured

The same work, with v0.9.2 and with v0.9.3, on one computer right after each other, each version twice. The catalog is made up and has the size of a large real one: 58,710 films, 21,467 series, 10,374 channels and 88,905 programmes.

| What | v0.9.2 | v0.9.3 |
| --- | ---: | ---: |
| Importing everything, first time | 12.7 s | 6.0 s |
| Importing everything again | 15.7 s | 8.1 s |
| Importing the TV guide | 4.0 s | 2.4 s |
| Opening films, newest first | 216 ms | 45 ms |
| Next posters while scrolling | 256 ms | 1.1 ms |
| Searching films | 202 ms | 35 ms |
| Opening the channels | 37 ms | 6.0 ms |
| Reading the rows of films | 623 ms | 379 ms |
| Bundling one title | 165 ms | 4.1 ms |
| Genres and ratings of 1,000 stored titles | 1.0 s | 3.3 ms |
| Counting the films | 155 ms | 144 ms |
| Categories of films, with counts | 214 ms | 170 ms |
| Titles per source | 132 ms | 9.1 ms |
| Finding the next 64 titles to bundle | 70 ms | 0.7 ms |
| Building the rows of films | 287 ms | 214 ms |
| One card in a row | 1.9 ms | 0.4 ms |
| Counting the bundles | 514 ms | 478 ms |
| The TV guide, first channels | 44 ms | 42 ms |
| Searching the TV guide | 119 ms | 99 ms |

The figures are averages of the two runs. The second page of a list takes about 50 ms, because it brings the order of all titles; every page after it takes about 1 ms. Genres and ratings take about 15 ms the first time after a start, and about a second once after the update. The amount of time will differ on a phone; the comparison says more than the seconds. Downloading from your provider is not in it, and neither is drawing on the screen.

## How it works

| Part | Before | Now |
| --- | --- | --- |
| Looking up a title | Read its whole source | An index of source and title finds it directly |
| The next posters of a list | Sorted the whole catalog again | The order is kept while the list is open; a page only reads its own rows |
| A list | One query with everything that any filter could need | Only the joins, conditions and columns that this list uses |
| Rows on the start page | Also read a page that nobody saw | Only the rows |
| Rows, counts and languages | Read again at fixed intervals | Read again after a change of bundles, visibility or catalog |
| Ratings, genres and cast of stored titles | Opened every description with its pictures | A digest without pictures, sealed in the same way |
| Importing | Sealed and stored one title after another | Sealed on several cores, stored in the order of arrival |

All of this is in shared parts, not in a screen: [the lists](../../app/src/main/java/nl/streamcore/CatalogSelection.kt), [their pages](../../app/src/main/java/nl/streamcore/CatalogWindowPagingSource.kt), [what changed](../../app/src/main/java/nl/streamcore/ListWatch.kt), [what is known of all titles](../../app/src/main/java/nl/streamcore/KnownTitles.kt) and [the import](../../app/src/main/java/nl/streamcore/ImportPipeline.kt).

## What stays the same

- **The same titles in the same order.** The complete query of v0.9.2 is still the definition. [A test](../../app/src/androidTest/java/nl/streamcore/CatalogSelectionTest.kt) compares every filter and order with it, also with hidden titles and after a new import.
- **The new catalog only appears when it is complete.** A list that is open during an import starts reading again from the new one, and keeps your place as [before](catalog-continuity.md).
- **What is stored stays sealed.** A digest goes together with its description: when you clear it, when it expires, or when it changes. [Test](../../app/src/androidTest/java/nl/streamcore/KnownTitlesDeviceTest.kt).

## The update

The catalog database goes to version 21 and the metadata database to version 9. The first only gets other indexes, the second one extra table, which fills itself. No title, choice or description changes, and nothing has to be imported again. The first start after the update does this work once and can take longer.

## Not measured, and known limits

- A phone. Its processor and storage are slower, and a warm phone slows down.
- How smoothly a list moves. That depends on drawing, not on reading.
- The TV guide itself reads in the same way as before; only its import is faster.

From build 163 the digest covers every stored title, up to 50,000: [what that takes](data-and-battery.md#v093--everything-that-is-stored-counts-build-163).

To repeat the measurement: [tools/speed](../../tools/speed/README.md).
