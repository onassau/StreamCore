# Install and update StreamCore

[Documentation home](../README.md)

## Requirements
- Android 10 or later (phone or tablet).
- An authorized playlist, provider login or stream address of your own.
- Internet access for remote sources. No StreamCore account or companion is needed.

## Install
1. Open [v0.5.15 on GitHub Releases](https://github.com/onassau/StreamCore/releases/tag/v0.5.15).
2. Under Assets, download **StreamCore-v0.5.15.apk**. If the repository is private, access must be granted by its owner.
3. Open it from Downloads. If Android asks, allow installs from that particular trusted browser or file manager; turn that allowance off afterwards if desired.
4. Open StreamCore. Follow [Connect your media](sources.md).

This is signed alpha software. Use the official APK rather than an Actions debug/test ZIP. No TV channels or subscriptions are supplied.

## Upgrade without losing your library
Install the newer official APK over the existing official installation. The Android package and signing certificate must match, and versionCode must not decrease. Do not uninstall to work around an update error: removal can delete app-local data. The signed release pipeline tested upgrading from v0.4.3 to v0.5.15 on an emulator; it does not prove preservation on every physical device.

For manual integrity verification see [Signing](../signing.md). The release supplies an APK checksum, certificate fingerprint and source revision. If verification fails, stop and download from the official release again.

## Next steps
[Connect sources](sources.md) · [Browse](catalog.md) · [Troubleshooting](troubleshooting.md).
