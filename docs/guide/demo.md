# Trying the demo

<img src="../images/showcase/en/demo.webp" alt="No subscription? Try it anyway. One button fills the app with the demo provider." width="100%">

Look around without a subscription. One tap fills the app with fictional films, series and channels.

![An empty app, and one tap later 49 films, 15 series and 14 channels.](../diagrams/tour/demo.svg)

StreamCore carries a complete, fictional provider: 49 films in 116 streams, 15 series in 28 listings, 14 channels and a guide of nine days. Switch it on under **Sources > Switch on demo provider**. It works without an account. Browsing also works without internet; the video is fetched once, on request.

It is meant for looking around, and for trying a new test build without waiting for your own catalog. The pictures of this handbook use it too.

## The video is fetched on request

Since v0.8.1 the video (20 MB) is no longer part of the download. **Fetch demo video** under **Sources** fetches it once; starting a demo title without it offers the same and then plays that title. Afterwards every stream works without internet.

- Nothing is fetched without a tap. The files come from StreamCore's own public repository on GitHub, at a fixed published tag. GitHub sees the IP address, as with any download; no title, account or setting is sent.
- StreamCore checks that the files are complete and the right ones.
- The video is stored outside backups and removed together with the demo provider.
- The short trailer of the demo is part of the Metadata Companion and needs no download. Core works without the add-on.

## Together with the Metadata Companion

The demo provider only sends what a provider sends. The [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion) has its own `Demo-data` with ratings, actors, backdrops, film series and a trailer. Switch it on there with **Use the demo**; a key is not needed.

Titles in another language, such as "Asphalt King" for Asfaltkoning, join their film when automatic poster matching is on. Compare the catalog before and after.

## Swiping together without a second device

With the demo provider switched on, three demo devices appear under **Who joins in?**: Tablet Kelly, Telefoon Sam and Woonkamer Robin, always marked "(demo)". They accept the invitation and swipe at their own pace. They can only take part with titles of the demo provider.

## Removing the demo

Select the three dots at the demo in **Sources** and remove it. After you synchronize your own source, the demo leaves by itself.

## Related

[Connecting your subscription](sources.md) · [How the demo works inside](../technical/demo-provider.md)
