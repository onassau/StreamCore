# The TV guide inside

[Handbook](../README.md) · How to use it: [TV and the TV guide](../features/tv-guide.md)

How programmes are read, drawn and compared with your own catalog.

## Technical

- `TvGuide.kt` holds the screen. `GuideScroll` is the one horizontal position; rows read it while placing, so a swipe does not recompose them. Only programmes within half an hour to an hour of the screen are composed, and channels are paged.
- The view lives in `Catalog`, so both views use one `CatalogBrowseScope`. `guidePage` applies the same conditions and order as the channel list and adds that a channel has a guide on that day.
- `guideMatch` decides about a title in your catalog. It reads titles by the index on `identityTitle`, once per channel and day, and opens only the details of programmes with a known title.
- `guideFollows` decides whether the guide follows a sync; it runs in the same job, so the limits for network and battery stay the same.
- `guideBlocks` turns the programmes of a channel into blocks without overlap or holes, between midnight and midnight in the time zone of the device.
- The XMLTV reader also keeps `sub-title`, `episode-num` (raw value and system), `icon`, `category` and `date`. They are optional and bounded; markup inside them never stops an import.
- They are stored in the encrypted part of the programme that held the description, under its own context (`guide-details:`). The schema stays the same. A row from before v0.8.3 is still read as a description.
- Pictures follow the rules of channel logos: only what the enabled source names, in memory only.
- The page works without any add-on.

## Next steps

Planned, not built:

1. **Richer details** through the Metadata Companion, requested only when a programme is opened, with the name of the source shown. Matching on the broadcast date is preferred, because services number the same series differently.
2. **Zapping and reminders**: the next and previous channel in the player, back to the last channel, and a reminder before a programme starts.
3. Catch-up from the provider: [issue 2](https://github.com/onassau/StreamCore/issues/2) and the [backlog](../development/product-backlog.md).
