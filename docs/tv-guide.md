# TV guide

*Development version (v0.8.3).* [Documentation home](README.md)

All channels stand below each other on one time axis. The channels stay at the left, the hours at the top, and a swipe in any row moves everything together.

| You do | You get |
| --- | --- |
| Tap a channel | The channel plays |
| Tap a programme | Its page: times, description and what comes next |
| Swipe sideways | Earlier or later on the same day |
| Choose a day | The same time on that day, up to a week ahead |
| Tap **Nu** | Today, at the line that marks the time |
| Search | The hits per channel, starting at what is on now or still comes |

Blue is on now, dark is over. Only a live channel can be played, so the page of a programme that is over or still to come offers the channel, not the programme.

## What the guide of your source decides

Title and times are required. A guide may also send a description, picture, episode title and number, genre and year. StreamCore shows what is there and says so when it is not. After updating from v0.8.2, refresh the guide once: older programmes keep only their description.

A hole in the guide is shown as **Geen informatie**. When two programmes overlap, the next one ends the previous one, so every block stands under its real time.

## Technical

- `TvGuide.kt` holds the screen. `GuideScroll` is the one horizontal position; rows read it while placing, so a swipe does not recompose them. Only programmes within half an hour to an hour of the screen are composed, and channels are paged.
- `guideBlocks` turns the programmes of a channel into blocks without overlap or holes, between midnight and midnight in the time zone of the device.
- The XMLTV reader also keeps `sub-title`, `episode-num` (raw value and system), `icon`, `category` and `date`. They are optional and bounded; markup inside them never stops an import.
- They are stored in the encrypted part of the programme that held the description, under its own context (`guide-details:`). The schema stays the same. A row from before v0.8.3 is still read as a description.
- Pictures follow the rules of channel logos: only what the enabled source names, in memory only.
- The page works without any add-on.

## Next steps

Planned, not built:

1. **Richer details** through the Metadata Companion, requested only when a programme is opened, with the name of the source shown. Matching on the broadcast date is preferred, because services number the same series differently.
2. **TV and guide in one place** in the navigation, with a choice between what is on now and the timeline.
3. Refreshing the guide by itself after a TV sync, reminders and catch-up: [issue 2](https://github.com/onassau/StreamCore/issues/2) and the [backlog](product-backlog.md).
