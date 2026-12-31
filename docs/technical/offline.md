# Watching without internet: the StreamCore half

[Handbook](../README.md) · How to use it: [Making titles available offline](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/make-available-offline.md)

StreamCore opens the stream and hands over the content; Offline Travel Cinema stores it. This page describes what StreamCore does.

![StreamCore opens the stream of your provider; the add-on stores the film and gives it back to the player](../diagrams/offline.svg)

## How it works

StreamCore defines Offline IPC 1: `IOfflineCall.aidl` and `OfflineWire.kt`, identical in both apps. The add-on asks for a title by an opaque id. StreamCore makes the address at that moment, opens it and returns a pipe with the content. The id, the card and the errors hold no address, server name or account.

- `OfflineShelf` keeps the link with the add-on and the list on screen. `OfflineUi` holds the menus, the library and the settings.
- `OfflineHost` opens streams in a process of its own (`:offline`). Android puts a process that showed a screen to sleep a minute after the screen goes off, and this one never shows a screen.
- What stands behind an id is kept encrypted. For an account that is the source and the stream, without user name or password.
- Both apps pin the signing certificate of the other and check it on every call.
- `OfflineTrip` holds the trip, the check and the sums; `OfflineTripUi` and `KidsScreen` show them. The check uses the same player and the same file descriptor as watching.
- `OfflineAway` holds the wishes and the answers, encrypted on the device, and does the work on the receiving side: on screen, and otherwise with WorkManager. `OfflineAwayUi` shows them. A wish is an ordinary [bundle](bundle-knowledge-sync.md) of Mesh, so linking, trust, queueing and retries are the same. Its tokens are made under a key derived for this purpose. An older StreamCore therefore finds nothing in common and stops, instead of taking a wish for metadata.
- `OfflineAhead` keeps the series that stay ahead, encrypted, and works out what to add and what may go; WorkManager gives it a turn without a screen. `OfflineFill` holds the sums of the suggestion and the check of the sound. `OfflineExtrasUi` shows them.
- Playback uses a seekable file descriptor of the add-on. Nothing is unsealed on disk.

Storage, keys and the queue are described in the [architecture of the add-on](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/technical/architecture.md).

## Tested

Unit tests cover the contract, the tickets and the choice of the title on the device. The screenshot test shows every state on demo data. Both apps ran together on an Android 14 emulator with a test server: linking, the size beforehand, waiting for Wi-Fi, an interruption and a restart of the device, playing in airplane mode, a whole season, and stopping when somebody watches.

The trip, the choice of titles for a child and the arrival have unit tests. A device test runs the departure check with a real player on a film that plays, on a file that is no film and on one that breaks off.

For another device, unit tests cover the messages, the revisions and the states, and a device test checks that a wish finds the same title and leaves no metadata. The screenshot test follows a film and a season from the button to the answer, and a wish that arrives. The workflow with two emulators and the real Mesh sends a film and two episodes, one of which does not exist there; the shelf of the receiving device is a stand-in in that test.

For filling by itself, unit tests cover the next episodes, what may go, the turns of the suggestion and the languages. The screenshot test switches on a series, watches an episode, fills a trip and answers the question about the sound, on demo data and with a shelf in memory.

**Not tested: a physical phone with this version, a real provider, smooth playback (the emulator is too slow), Save locally from the first tap to the file, leaving the kids screen with a real screen lock, the languages of real streams before they are fetched, the next episode that comes in while StreamCore is closed, and a wish between two physical devices or with the real add-on on the receiving side.** Earlier trial apps of the owner on a phone did show a transfer of seven hours at night and playback from sealed storage.
