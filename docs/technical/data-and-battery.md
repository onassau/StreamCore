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

## v0.9.3 — Awake only when it helps (build 167)

Found in the code after the owner reported that the battery runs empty, and not measured on a phone. A device's own battery screen shows how much each app uses.

| What | Until build 166 | Now |
| --- | --- | --- |
| Processor kept awake for a TV | From start to stop, up to 8 hours, also when the film had ended, was paused or the TV was off | While it plays; released after 2 minutes (ended) or 10 minutes (paused, no answer) |
| Fast Wi-Fi for a TV | The same, without a limit | Only while the film itself passes through this device |
| End of a session | Only by hand | By itself after 30 minutes, paused after 3 hours |
| Questions to the TV | Every second | Every second in view or near the end, 5 seconds on a dark phone, 15 while resting |
| Drawing "loading" and the process bar | Every frame, 60 to 120 a second | 8 steps a second |
| Checking whether running work may go on | Every 50 ms | On a change, and 4 times a second for what does not report itself |
| Looking for titles to compare when there are none | Every second, several queries | After 1, 2, 3 up to 10 seconds; a new title ends the pause |
| Asking the add-on for stored titles, without a transfer | Every 3 seconds | After 3 up to 10 seconds |

- `tvCalm` decides when a session rests or is over, `tvPause` how often the TV is asked. A TV that does not answer but still fetches the film is playing it.
- `IdentityBackground.playing` is only true for a title of a provider. A stored one has no connection to protect.
- `CatchUp` is the one place that knows the moment: a stored title is on the TV, the session does not rest, and the device is on mains power. It plans the sources that are due under their own conditions (`CatalogWorker.enqueueDue`, the same as at the start of the app), lets P3 and P4 start without ten quiet minutes, and lets the background worker go on for 8 minutes at a time. With the app closed it also refreshes lists and shares matches with paired devices, if that is on.
- `lookAheadTitles` is the one place that says how far lists look ahead. `CatalogAhead` reads titles after the part that a list has loaded, with the places that the list already has, so the list itself does not grow.

Tests: [rest and catching up](../../app/src/test/java/nl/streamcore/StreamToTest.kt), [order and pauses](../../app/src/test/java/nl/streamcore/PriorityExecutionTest.kt), [how far ahead](../../app/src/test/java/nl/streamcore/OnScreenPostersTest.kt), [the queue on a device](../../app/src/androidTest/java/nl/streamcore/ProgressiveIdentityRunnerTest.kt).
