# Connect your media

[Documentation home](../README.md)

<img src="../images/showcase/en/sources.webp" alt="Subscription in, library out. The sources of the app, and the films that came from them." width="100%">

Add the account, playlist or stream you already have. StreamCore fetches what you choose and keeps it on your device.

![Enter your source, choose what to fetch, and get a sorted library.](../diagrams/tour/sources.svg)

## Before you begin
You need access to your own authorized media. Use HTTPS where supported; HTTP requires an explicit per-source opt-in and does not protect credentials in transit. Never post playlist URLs or login details in issue reports.

## Add a connection
Open **Connection** and add a source. Choose an Xtream-compatible server with your account details, an M3U/M3U8 playlist or a direct stream. Use the address and credentials provided by your service. Give the connection a recognizable name. If using optional metadata, you can [pair the companion](metadata.md) before adding the first source.

## Synchronize the catalog
Choose the media types you want to import (movies, series, TV). Imports run in batches; wait for completion and check the counts. An unsuccessful or cancelled refresh preserves the previous active catalog generation. Disable sources or groups you do not want in your current browsing scope.

For programme information, sync TV; since v0.9.0 the guide follows by itself. Open **TV** and choose the guide with the button next to the filters to browse current/upcoming programmes and open a channel. Since v0.8.3 it is [one timeline for all channels](../tv-guide.md). Programme availability, regional groups, poster art and reported connection limits depend on your source. Unknown account data is not guessed or tested by opening streams.

## Two accounts at one provider
Add each account as a source. Since v0.9.3 (build 160) **Sources** shows one provider with its accounts in it, and every stream stands in the catalog once, whichever account gives access to it. The first enabled account in the list shows it; the others are used when that one has no room. [How it works](../stream-accounts.md).

## Manage multiple sources
Use distinct names and configure visibility/order by source, country or group. Filtered versions can optionally be shown in detail; disabled and hard-hidden sources remain excluded. All playback still resolves a specific original stream.

[Catalog browsing](catalog.md) · [Import troubleshooting](troubleshooting.md) · [Technical import design](../async-catalog.md).
