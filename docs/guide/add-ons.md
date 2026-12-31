# Connecting an add-on

<img src="../images/showcase/en/addons.webp" alt="Complete by itself, bigger if you like. The add-ons in the settings, and the groups of settings." width="100%">

StreamCore works without any add-on. Each one adds something of its own, and you can start or stop with it at any time.

![StreamCore on top, with the optional Companion, Mesh and Offline Travel Cinema below, each with one job.](../diagrams/tour/apps.svg)

## What each add-on brings

| Add-on | It brings |
| --- | --- |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop#readme) | Posters and stories, ratings, cast, film series, lists, a release calendar, trailers and subtitles |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop#readme) | Watching on another device, swiping together, and what one device knows on all of them |
| [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop#readme) | Films without internet, trips and a screen for children |

They also work together. With Mesh and Offline Travel Cinema you choose a film on your phone and it gets ready on the tablet.

## Before you begin

Check that the versions fit: [which versions work together](../compatibility.md). A test build of an add-on goes with the test build of StreamCore.

## Connecting

1. Install the add-on from its own page. **Settings > Add-ons > Find add-ons on GitHub** brings you there.
2. Open StreamCore. The card **Add-on found** appears in the **Sources** tab.
3. Select **Trust and pair**. The add-on opens and shows which app is asking.
4. Allow it there.

You are done when the add-on stands in **Settings > Add-ons** as set up.

## What an add-on gets to know

Never a password or the address of a stream. The Companion receives titles to look up, Mesh receives what you share with your own devices, and Offline Travel Cinema receives the film itself, but not where it came from. [Privacy](privacy.md)

## Disconnecting

Choose another add-on or none in **Settings > Add-ons**, or take the permission back in the add-on itself. Remove the add-on and StreamCore goes on with what it has. Films that you made ready offline go away with Offline Travel Cinema.

## Related

[All settings](settings.md) · [How the apps talk to each other](../technical/headless-ipc.md)
