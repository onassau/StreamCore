# Watch without internet

*Development version (v0.8.6), with the optional add-on [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema).* [Documentation home](README.md)

![StreamCore opens the stream of your provider; the add-on stores the film and gives it back to the player](diagrams/offline.svg)

Put films and episodes on your phone or tablet at home, and watch them on the plane, in the car or on the campsite.

![A film that is ready, a season on its way, and the Offline library](images/offline.webp)

*Invented titles of the demo.*

## What you see

- **One button at every film and episode**, with the real size as soon as it is known. The same button shows the progress and then **ready**. At a series one tap takes the whole season; it tells the size and the free space first.
- **Play as always.** StreamCore uses the title on the device when it is ready, and continues where you were.
- **The Offline library** shows what is ready, what is on its way and how much space it takes. Without internet StreamCore opens there.
- **Settings → Add-ons → Watch without internet**: Wi-Fi only (on by default), only while charging, and Save locally.

Without the add-on none of this is visible.

## Rules

| Rule | How |
| --- | --- |
| Watching comes first | A transfer through the account that somebody watches with stops at once, and continues afterwards |
| One connection | One title at a time |
| An interruption costs little | It goes on where it stopped when the server supports that, otherwise it starts again |
| A half title does not count | Ready only when the length is right and the file is not protected |
| Titles stay until you remove them | No expiry, no need to go online |
| Not possible | Live TV, protected or segmented streams (HLS), and servers that do not tell the size |

**Save locally** is off by default. Switch it on in the settings, or tap the airplane in the Offline library five times. It writes a title that is ready as an ordinary file to a place you choose, after your screen lock. Only store what you are allowed to keep.

## How it works

StreamCore defines Offline IPC 1: `IOfflineCall.aidl` and `OfflineWire.kt`, identical in both apps. The add-on asks for a title by an opaque id. StreamCore makes the address at that moment, opens it and returns a pipe with the content. The id, the card and the errors hold no address, server name or account.

- `OfflineShelf` keeps the link with the add-on and the list on screen. `OfflineUi` holds the button, the library and the settings.
- `OfflineHost` opens streams in a process of its own (`:offline`). Android puts a process that showed a screen to sleep a minute after the screen goes off, and this one never shows a screen.
- What stands behind an id is kept encrypted. For an account that is the source and the stream, without user name or password.
- Both apps pin the signing certificate of the other and check it on every call.
- Playback uses a seekable file descriptor of the add-on. Nothing is unsealed on disk.

Storage, keys and the queue are described in the [architecture of the add-on](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/architecture.md).

## Tested

Unit tests cover the contract, the tickets and the choice of the title on the device. The screenshot test shows every state on demo data. Both apps ran together on an Android 14 emulator with a test server: linking, the size beforehand, waiting for Wi-Fi, an interruption and a restart of the device, playing in airplane mode, a whole season, and stopping when somebody watches.

**Not tested: a physical phone with this version, a real provider, smooth playback (the emulator is too slow), and Save locally from the first tap to the file.** Earlier trial apps of the owner on a phone did show a transfer of seven hours at night and playback from sealed storage.
