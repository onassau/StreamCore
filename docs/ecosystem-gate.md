# Ecosystem Integration Gate

StreamCore, the Metadata Companion, Synced Devices Mesh and Offline Travel Cinema are four apps with four repositories. Each has its own checks. This gate checks what none of them can: whether the four versions that people will get next work **together**.

![From four repositories to one tested set](diagrams/ecosystem-gate.svg)

## Which versions

Nobody writes the versions down. `tools/gate/resolve.py` reads them from the repositories when the check starts:

1. The app whose release branch or pull request starts the check: exactly that commit.
2. Every other app: the highest build number above the published one, on `develop` or on a release branch.
3. An app without a newer build: the published, signed APK itself, because that is what people keep.

Before this gate, StreamCore tested against an old copy of the Companion in its own repository and against a fixed commit of Mesh. Those checks were green for combinations that nobody would publish.

## What it checks

| Part | How | What it proves |
| --- | --- | --- |
| Contracts | The contract files of an add-on that is still to be published are the same as in StreamCore | Both sides speak the same language |
| Two devices | [The end-to-end workflow](technical/bundle-knowledge-sync.md) with test builds on two Android 14 emulators, real calls between the apps, each app with its own certificate | Synchronizing, swiping, watching on another device, a film that the real Offline Travel Cinema keeps for another device, an app with a wrong certificate, a missing add-on |
| Release builds | The optimized builds on one emulator, used only through the screen: `tools/gate/release_set.py` | Linking all add-ons from the first start, details from the Companion, an answer from Mesh, a kept film that plays without internet, a restart of the device, removal of all add-ons |
| Update | The published APKs first, then the new ones over them | Links and the place in a film survive; a new add-on links afterwards |

When an emulator itself breaks down, everything runs once more on new ones, and the report says so. That only happens when its process on the computer has ended (`tools/e2e/device_gone.sh`), which no app can cause. Any other failure counts at once.

The two kinds of builds complement each other. A test build can be looked into; a release build is what people install, and the optimizer can break something there that every other check misses.

## When it runs

- On every release branch. The signing workflow of StreamCore refuses a commit without a green gate. It also refuses when another commit of an add-on would be published by then: the gate then has to run again.
- After every merge to `develop`, so a problem shows up long before a release.
- On pull requests that change the gate itself.
- By hand, with any combination of commits: **Actions → Ecosystem Integration Gate → Run workflow**.

## What it does not prove

- The signature of the release. The gate signs with keys that it throws away; the real certificate is checked in the [signing workflow](release-process.md) of each app, together with an update from the previous signed version.
- Wi-Fi discovery, Bluetooth, NFC and the camera between two devices. Two emulators cannot see each other, so the test builds reach each other through the computer.
- A real provider, a physical phone or a TV. That is the test by the owner, after a green gate.
