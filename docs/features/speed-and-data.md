# Less data and battery

What was fetched once stays on the device, and what was answered once is not asked again before there is a reason to. This is decided in one place for every list, for the details and for work in the background.

<img src="../images/showcase/en/cinema.webp" alt="Your list, now a cinema. Rows of posters, a featured film and the series." width="100%">

Scroll back and forth as often as you like: a poster you have seen is already there.

![Before and after, per action](../diagrams/speed-v093.svg)

## When something is fetched again

| What | Before (until build 160) | Now |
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

Measured with 10,000 made-up descriptions of a realistic size, and with the posters of the demo data at the size that the Companion fetches. So the text of a whole catalog fits, and the pictures get a limit of their own: 512 MB, or 256 MB, 1 GB or 2 GB under **Settings > Catalog and recognition > Recognize titles and posters**. When that space is full, what you have not seen for the longest time goes first, and backdrops a month before posters. The text stays, and the picture comes back when you see the title again. On a device that is almost full, StreamCore uses at most a quarter of the free space.

Until build 162, filters on genre or score, recommendations and search on another title looked through the 1,000 descriptions that were stored last. [From build 163 they use everything](../technical/data-and-battery.md#v093--everything-that-is-stored-counts-build-163).

## Setting it yourself

In **Settings > Metadata, trailers and processes > Processes and pace** you switch off what runs in the background, or make it slower. **Settings > Synchronization > Sources at startup** decides whether a synchronization waits for Wi-Fi or the charger.

## Good to know

New in the development version, from build 161. It was measured on a computer; the effect on the battery of a phone is not measured yet.

## Related

[All settings](../guide/settings.md) · [What was measured](../technical/data-and-battery.md) · [Speed](../technical/speed.md)
