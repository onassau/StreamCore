# Series

<img src="../images/showcase/en/series.webp" alt="Pick up right where you left off. A series page with seasons and episodes." width="100%">

Open a series and you see its seasons at once, with the next episode ready. What you have seen, half seen or did not start yet is visible too.

![A season with seen, half-seen and missing episodes, and one button to continue.](../diagrams/tour/series.svg)

## Watching a series

1. Open the **Series** tab and choose a series.
2. Select **Play** for the next episode, or select a season and then an episode.
3. The next one can start by itself. You switch that on in the player.

## What you see

| Sign | Meaning |
| --- | --- |
| A bar under an episode | You stopped halfway |
| Watched | You saw it, or marked it yourself |
| New | Your provider added it since you last looked |

Counts per season and for the whole series stand at the top. Mark an episode or a season as watched with the three dots.

## Where the episodes come from

You do not have to choose. StreamCore takes the version you opened and, when that one has no episodes, the next version that is certainly the same series.

To choose one yourself, open **Available sources** at the bottom of the page. Each source says how many seasons and episodes it has.

Opening a series needs no free connection at your provider. Playing an episode does.

## Which episodes are missing?

StreamCore knows what your provider has. Which episodes exist, and when the next one comes out, is what the [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/calendar.md) adds. Seasons then say **complete** or what is missing. If the add-on may describe titles automatically, this is looked up when you open a series, at most once a day.

## Switching it off

**Settings > Profile and privacy > Continue watching and history > Series Intelligence**. What was kept stays.

## Limits

- "New" means new at your provider, not on television.
- Progress belongs to the series at one provider.
- Special episodes without a number play, but are not suggested as the next one.

## Related

[Library](library.md) · [Profiles](profiles.md) · [How the next episode is chosen](../technical/series-intelligence.md)
