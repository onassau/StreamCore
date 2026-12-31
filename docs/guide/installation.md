# Install and update StreamCore

[Documentation home](../README.md)

<img src="../images/showcase/en/start.webp" alt="Installed, filled, watching. The app with its first catalog, and films in the spotlight." width="100%">

Download the signed APK, open it, and follow the tour. You can look around with the demo before you add anything of your own.

![Install the app, add a source or the demo, and watch.](../diagrams/tour/start.svg)

## Requirements
- Android 10 or later (phone or tablet).
- An authorized playlist, provider login or stream address of your own.
- Internet access for remote sources. No StreamCore account or companion is needed.

## Install
1. Open [v0.8.1 on GitHub Releases](https://github.com/onassau/StreamCore/releases/tag/v0.8.1).
2. Under Assets, download **StreamCore-v0.8.1.apk**.
3. Open it from Downloads. If Android asks, allow installs from that particular trusted browser or file manager; turn that allowance off afterwards if desired.
4. Open StreamCore. Follow [Connect your media](sources.md).

This is a signed release that still needs testing on physical phones. Use the official APK rather than an Actions debug/test ZIP. No TV channels or subscriptions are supplied.

## Upgrade without losing your library
Install the newer official APK over the existing official installation. The Android package and signing certificate must match, and versionCode must not decrease. Do not uninstall to work around an update error: removal can delete app-local data. The signed release pipeline tested the upgrade from v0.8.0 to v0.8.1 on an emulator; it does not prove preservation on every physical device.

For manual integrity verification see [Signing](../signing.md). The release supplies an APK checksum, certificate fingerprint and source revision. If verification fails, stop and download from the official release again.

## Next steps
[Connect sources](sources.md) · [Browse](catalog.md) · [Troubleshooting](troubleshooting.md).
