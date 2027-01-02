# Installing StreamCore

<img src="../images/showcase/en/start.webp" alt="Installed, filled, watching. The app with its first catalog, and films in the spotlight." width="100%">

Download the app, open it and follow the tour. You can look around with the demo before you add anything of your own.

![Install the app, add a source or the demo, and watch.](../diagrams/tour/start.svg)

## Before you begin

- A phone or tablet with Android 10 or later.
- Your own subscription: an account, a playlist or a stream address. None yet? Use the [demo](demo.md).
- No StreamCore account is needed, and no add-on.

## Installing

1. Open [StreamCore v0.9.4](https://github.com/onassau/StreamCore/releases/tag/v0.9.4) on your phone or tablet.
2. Under **Assets**, select **StreamCore-v0.9.4.apk** to download it.
3. Open the file. If Android asks, allow your browser or file manager to install apps. You can take that back afterwards.
4. Open StreamCore and follow the [first start](first-start.md).

You are done when the first page asks for your source. Go on with [connecting your subscription](sources.md).

## Updating

Install the newer version over the one you have. Your sources, profiles and history stay.

> Never remove the app to get past an error while updating. Removing it deletes everything it keeps on your device.

StreamCore asks nobody whether there is a newer version. Look at the [changelog](../../CHANGELOG.md) or follow the [releases on GitHub](https://github.com/onassau/StreamCore/releases).

## Test builds

The development version has the newest functions first, and faults too. It is not a release.

- It installs next to the stable app, as **StreamCore Test**, and starts empty.
- Sign in at GitHub, open the newest successful run from the table below, and download the app under **Artifacts**.
- A newer test build installs over an older one and keeps its data. A test build from before 28 December 2026 has another signature and has to be removed once.
- Add-ons have test builds of their own. Which ones fit together is in [the compatibility overview](../compatibility.md).

![Tested, then signed after approval by the owner, then an update for your installed app.](../diagrams/tour/versions.svg)

## All apps and versions

<!-- versions -->
| App | Signed release | Development version | Test build |
| --- | --- | --- | --- |
| [StreamCore](https://github.com/onassau/StreamCore/tree/develop) | [v0.9.4 (build 178)](https://github.com/onassau/StreamCore/releases/tag/v0.9.4) | **v0.9.5 (build 185)** | [latest from develop](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop) | [v0.8.7 (build 29)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.7) | **v0.8.7 (build 29)** | [latest from develop](https://github.com/onassau/StreamCore-MetadataCompanion/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop) | [v0.8.2 (build 25)](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.2) | **v0.8.2 (build 25)** | [latest from develop](https://github.com/onassau/StreamCore-SyncedDevicesMesh/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop) | [v0.1.0 (build 2)](https://github.com/onassau/StreamCore-OfflineTravelCinema/releases/tag/v0.1.0) | **v0.1.0 (build 2)** | [latest from develop](https://github.com/onassau/StreamCore-OfflineTravelCinema/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
<!-- /versions -->

## Checking the download

Every release comes with a checksum and the fingerprint of its certificate. [How to compare them](../development/signing.md). If they differ, do not install the file, and download it again from the official page.

The update from v0.9.3 to v0.9.4 was tested on an emulator, not on every phone.

## Removing StreamCore

Remove it like any other app. Everything it kept on your device goes with it. Android may ask separately about each add-on.

## Related

[Connecting your subscription](sources.md) · [Connecting an add-on](add-ons.md) · [Troubleshooting](troubleshooting.md)
