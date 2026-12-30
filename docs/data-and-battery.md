# Less data and battery

*v0.9.3 (build 161), 30 December 2026. Built, tested and measured on a computer; the effect on a phone's battery is not measured yet.* [Documentation home](README.md)

What was fetched once stays on the device, and what was answered once is not asked again before there is a reason to. This is decided in one place for every list, for the details and for work in the background.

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

## When something is fetched again

| What | Until build 160 | Now |
| --- | --- | --- |
| Poster of your provider | After leaving memory, and after every start | After 7 days one short question: has it changed? Only then is it downloaded |
| Description of a title | After 7 days, or sooner when more than 1,000 titles or 100 MiB were stored | After 7 days; a film from before last year after 30 days. 50,000 titles stay |
| "No certain match" | After 5 minutes, and after every start | After 7 days, or as soon as a stream is added to or removed from the title or the add-on is updated. An opened title still offers its choice |
| Nothing found | After 24 hours | The same 7 days and the same exceptions |
| Poster that cannot be compared | Every time | After 7 days, or when the picture has another address |
| Comparing the versions of a title | After 24 hours | Only when a stream, poster, match or decision changed, such as after an import |
| A poster comparison that failed because of the connection | Every time | After an hour |
| A lookup that failed | After 5 minutes | After 5 minutes |

The 5 minutes were a pause after a *failure*, such as a lost connection. "No certain match" shared it, although time alone never changes that answer.

A poster that flies past while scrolling is not asked for: a card has to stay in view for 120 ms first. What is on the screen keeps priority.

## What it takes on the device

| What | Per title | 50,000 titles |
| --- | ---: | ---: |
| Text, as it was stored | 3.4 kB | 170 MB |
| Text, compressed | 1.4 kB | 72 MB |
| The whole database, with the match and the index | 3.0 kB | 150 MB |
| Small poster | about 30 kB | about 1.5 GB |

Measured with 10,000 made-up descriptions of a realistic size, and with the posters of the demo data at the size that the Companion fetches. So the text of a whole catalog fits, and the pictures get a limit of their own: 512 MB, or 256 MB, 1 GB or 2 GB under **Settings, Recognise titles and posters**. When that space is full, what you have not seen for the longest time goes first, and backdrops a month before posters. The text stays, and the picture comes back when you see the title again. On a device that is almost full, StreamCore uses at most a quarter of the free space.

Filters on genre or score, search on cast and recommendations look through the 1,000 descriptions that were stored last, as before.

## Less work for the processor

- A card used to read and open its description and pictures again whenever *any* title was stored. Now only when its own title changed.
- Scores were read completely after every new title. Now only the new ones.

## How it works

`PictureStore` is the only place that keeps pictures. A file is named after a keyed token and its content is sealed, because the address of a provider's poster can contain an account; neither the address nor the picture can be read from the storage. It replaces the rule that posters are never written to disk. `RecentMetadataChecks` is the only place that says whether something was already looked up or compared: the streams, title, poster, rules and add-on are part of the question, so a change of any of them makes it a new one. `MetadataCache` keeps the compressed text and refers to its pictures. Descriptions that were stored before the update still open; nothing has to be fetched again for it.

Tests: [KeptOnDeviceTest](../app/src/androidTest/java/nl/streamcore/KeptOnDeviceTest.kt).
