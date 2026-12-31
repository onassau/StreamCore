# The demo provider

<img src="images/showcase/en/demo.webp" alt="No subscription? Try it anyway. One button fills the app with the demo provider." width="100%">

Look around without a subscription. One tap fills the app with fictional films, series and channels.

![An empty app, and one tap later 49 films, 15 series and 14 channels.](diagrams/tour/demo.svg)

StreamCore carries a complete, fictional provider: 49 films in 116 streams, 15 series in 28 listings, 14 channels and a guide of nine days. Switch it on under **Bronnen → Demo provider inschakelen**. It works without an account. Browsing also works without internet; the video is fetched once, on request.

It is meant for looking around, for trying a new debug APK without an import of hours, for tests and for screenshots.

![The app asks the demo server inside the APK exactly what it asks a real provider](diagrams/demo-provider.svg)

## The app does not know the difference

The demo is an ordinary Xtream source with the address `demo.streamcore.invalid`. `.invalid` is reserved and can never exist on the internet. An interceptor in the app's own HTTP clients answers requests to that host from `Demo-data`; they never reach the network.

So the import, catalog, search, bundling, poster matching, Smart Play, failover, history, Time Machine and player all run their normal code. There is no demo mode in those screens, and a mistake in them shows in the demo too.

| Real provider | Demo provider |
| --- | --- |
| `player_api.php` | written from `catalog.json` at each request |
| `xmltv.php` | calculated from yesterday up to and including seven days ahead |
| posters and logos | files in the APK |
| film and episode streams | Big Buck Bunny, with byte ranges, so seeking works; read from the fetched files |
| live streams | an endless HLS playlist over a loop of one minute |

Two streams fail on purpose: one breaks off, one answers 404. Use them to see Seamless Failover at work.

The demo provider can be switched off, renamed or removed like any source. Removing it brings the button back and starts the scenario of the Time Machine again.

## The video is fetched on request

Since v0.8.1 the video (20 MB) is no longer in the APK. **Demovideo ophalen** under Bronnen fetches it once; starting a demo title without it offers the same and then plays that title. Afterwards every stream works without internet.

- Nothing is fetched without a tap. The files come from StreamCore's own public repository on GitHub, at a fixed published tag. GitHub sees the IP address, as with any download; no title, account or setting is sent.
- Only files with the expected size and SHA-256 are used. A failed attempt keeps the files that were complete.
- The video is stored outside backups and removed together with the demo provider.
- The short trailer of the demo is part of the Metadata Companion and needs no download. Core works without the add-on.

## Together with the Metadata Companion

The demo provider only sends what a provider sends. The [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion) has its own `Demo-data` with ratings, actors, backdrops, film series and a trailer. Switch it on there with **Demo gebruiken**; an API token is not needed. The two halves meet only through the generic add-on connection, exactly as with real data.

Titles in another language, such as "Asphalt King" for Asfaltkoning, join their film when automatic poster matching is on. That is a scenario of its own: compare the catalog before and after.

## Swiping together without a second device

With the demo provider switched on, three demo devices appear under *Wie doen er mee?*: Tablet Kelly, Telefoon Sam and Woonkamer Robin, always marked "(demo)". They accept the invitation, swipe at their own pace and speak the same protocol as paired devices, inside the app. They can only take part with titles of the demo provider.

## What it does not prove

The demo has no slow server, no account limits, no strange encodings and no hundred thousand titles. It does not replace the check with a real provider, and it says nothing about the connection between two physical devices.

## Data, tests and screenshots

The contents, the format and the scenarios are in [Demo-data](../Demo-data/README.md). `DemoProviderTest` runs the ordinary import code over the whole catalog.

The [render harness in the Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop/tools/render) starts the real app with both halves of the demo, checks that every listing finds its film or series, swipes until there is a match, and photographs the screens. `tools/showcase.mjs` turns those into the panels of the README:

```sh
node tools/showcase.mjs <node_modules with @fontsource/inter> <folder with the screens in en/ and nl/>
```
