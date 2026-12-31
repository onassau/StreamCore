# Watch without internet

*Development version (v0.8.6, v0.8.7 for a trip, v0.8.8 for another device, v0.8.9 for the TV, v0.8.10 for filling by itself, v0.8.11 for positions that come back, v0.8.13 for what a TV is told, and v0.8.14 for a TV without MKV), with the optional add-on [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema).* [Documentation home](README.md)

<img src="images/showcase/en/offline.webp" alt="On the road without internet. A film that is ready, the Offline library and the screen for a child." width="100%">

Put it on your device at home and watch it on the plane. The children get a simple screen with only their own films.

![StreamCore opens the stream of your provider; the add-on stores the film and gives it back to the player](diagrams/offline.svg)

Put films and episodes on your phone or tablet at home, and watch them on the plane, in the car or on the campsite.

![A film that is ready, a season on its way, and the Offline library](images/offline.webp)

*Invented titles of the demo.*

## What you see

- **In the three dots of every film, version and episode**: **Make available offline**, with the real size as soon as it is known. After that one quiet line shows the progress and then **ready**; tap it to pause or remove. The three dots of a season take the whole season; StreamCore tells the size and the free space first.
- **Play as always.** StreamCore uses the title on the device when it is ready, and continues where you were.
- **The Offline library** shows what is ready, what is on its way and how much space it takes. Without internet StreamCore opens there.
- **Settings → Add-ons → Watch without internet**: Wi-Fi only (on by default), only while charging, and Save locally.

Without the add-on none of this is visible.

## A trip

![Planning a trip, the departure check, and the screen for a child](images/travel.webp)

**Plan.** In the Offline library, tap **Plan a trip**. Choose when you leave and how long you are on the road. Two bars tell whether there is enough to watch and whether it fits. While the length of a title is not known yet, a film counts as 100 minutes and an episode as 30, and the total gets a "±". What you make available offline from then on comes along by itself.

**Check.** The **departure check** plays a piece at the start, the middle and the end of every title, without sound or picture on the screen. It reads from the device only, so the result is the same in airplane mode. You see the length and the languages of the audio, and whether the battery needs the charger. A title that this device cannot play is found at home. The result belongs to that one file: a title that is fetched again is checked again.

**Kids screen.** An adult chooses which titles may be seen; nothing appears there by itself. The child sees those posters, large, and one button that goes on where it was. During the trip it tells how many episodes still fit before you arrive. It stays after a restart of the app. The lock in the corner asks for the screen lock of the device; without a screen lock you hold it for three seconds. It closes off StreamCore, not the device: pin the app in Android if your child should stay in it.

**Back home.** After the arrival time you keep everything, or remove the titles of the trip in one go. Nothing goes by itself.

The trip and the checks are kept encrypted on this device. The add-on does not know about them.

## A trip that fills itself

![Three episodes ahead, a suggestion for the trip, and a warning about the sound](images/fill.webp)

**Fill the trip for me.** On the trip page StreamCore makes a suggestion for the time that is still open. It takes turns between what is on the device already, the next episodes and the films you did not finish, your watchlist and your favorites, so that no single series fills the trip. Films you have seen stay out. Everything is chosen except what is known to lack the wished sound; tap a title to change that. The size follows title by title, because the provider sees no more than one connection.

**Always three episodes ahead.** In the three dots of a season. The next three episodes that you did not watch are ready. When you have watched one, the next is added. With StreamCore open that happens at once; otherwise Android gives a turn when there is a network. The rules for Wi-Fi and charging count as always, and in a hotel its Wi-Fi is Wi-Fi. Two things to know:

- **Watched episodes stay**, unless you switch on **Take watched episodes off this device**. Then only what you watched after that moment goes, and nothing goes while a stored title plays.
- **An episode that you remove yourself does not come back**, until you switch it off and on again.

StreamCore knows where you are from the positions of your own profile, so remembering positions must be on.

**The right sound.** Choose a language on the trip page; without it, the language you set in the player counts. For a film StreamCore reads the first part of the stream before it is fetched, at most once a week and never while the account is in use. If the sound is missing, it looks at the confirmed versions of the same film and offers the one that has it. For a season only the first episode is checked. Languages can be read from MKV files. For other files, and for a track without a language, StreamCore does not know, and then it asks nothing.

## On another device

![Choosing a tablet for a film and for a season, and the progress for each device](images/away.webp)

Choose on your phone what the tablet must have. The tablet fetches it itself.

**What you need.** Offline Travel Cinema on the tablet, and [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh) on both devices, linked once. Both have StreamCore from build 124 and the same source. A phone that keeps nothing itself needs no Offline Travel Cinema: switch on **Make titles available on another device** at the synchronization settings.

**Choose.** In the three dots of a film, tap **Make available on another device**. The three dots of a season have it too: the next three episodes, or the whole season. On the trip page one button sends every title of the trip. The trip itself goes along, so the departure check and the kids screen are ready on the tablet; a trip that is already planned there stays.

**Follow.** A line at the film and the Offline library tell for each device what is ready. The answer comes when something changes, not for every percent. Take a title off the list to stop fetching it there. What is ready stays until somebody removes it on the tablet.

**When.** The devices find each other when both are on and reachable; until then the wish waits. If StreamCore is closed on the tablet, Android decides when it may work, and that can take a while. The rules of the tablet for Wi-Fi and charging count there.

**Back home.** When something was finished on the tablet, or nobody has watched for ten minutes, its next answer also tells where it stopped. The Offline library on your phone shows that at the tablet, with **Continue here**. One tap takes the positions of that tablet over. It never happens by itself, because somebody else may have been watching. What you watched on the phone later stays. This counts for titles that you asked for, until three weeks after you asked, and needs StreamCore build 127 on both.

**On the tablet** the owner can switch off **My other devices may make titles available here**.

| You see | Meaning |
| --- | --- |
| Waiting until this device can be reached | The tablet is off, elsewhere, or not linked any more |
| Watching offline is not set up there yet | Offline Travel Cinema is missing or not linked there, or the owner switched this off |
| Not found | The tablet does not have this source or title, or its StreamCore is older than build 124 |
| The rest is not available there | The source of the tablet does not have those episodes |

What travels: which title, as a token that only means something to a device with the same source; the numbers of the episodes; and the name, departure, length and chosen language of the trip. Back come the states and, for those titles only, how far they were watched and when. No address, account, password or video. Titles are never copied from tablet to tablet.

## On the TV

![A film that is ready, the button for the TV, and the remote](images/film-night.webp)

Make a film ready during the day and watch it on the TV in the evening. The device that keeps the film gives it to the TV over your own Wi-Fi. Your provider and your internet are not involved.

**Play.** Open the title in the Offline library, tap **Play on the TV** and choose the screen. **Stream to TV** in the three dots of a film does the same: StreamCore uses the title on the device when it is ready. The next stored episode follows by itself. How a TV is found and which TVs work is in [Streaming to a TV](stream-to-device.md).

**What it needs.** Good Wi-Fi, and the device stays on and at home, preferably on the charger. Its screen may be off. The TV must know the format of the file: the picture and the sound are never changed. An MKV for a TV that does not know MKV is [repacked while it plays](stream-to-device.md#mkv-for-a-tv-that-does-not-know-it). When the TV refuses a film, StreamCore tells what kind of file it is and whether the TV fetched it. **Tested once on a physical LG TV, which refused the film; v0.8.13 answers that and has not been tested on a TV yet.**

**What happens to the file.** It leaves the sealed storage in parts, only while the TV plays, at a random address that ends with the session. It crosses your own network unencrypted, because TVs do not offer anything else. It is not stored on the TV.

**Your account stays free.** Making other titles ready goes on during the film, and somebody else can watch through the same account.

## Rules

| Rule | How |
| --- | --- |
| Watching comes first | A transfer through the account that somebody watches with stops at once, and continues afterwards |
| One connection | One title at a time |
| An interruption costs little | It goes on where it stopped when the server supports that, otherwise it starts again |
| A half title does not count | Ready only when the length is right and the file is not protected |
| Titles stay until you remove them | No expiry, no need to go online |
| Not possible | Live TV, protected or segmented streams (HLS), and servers that do not tell the size |

**Save locally** is off by default. Switch it on in the settings. It writes a title that is ready as an ordinary file to a place you choose, after your screen lock. Only store what you are allowed to keep.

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

Storage, keys and the queue are described in the [architecture of the add-on](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/architecture.md).

## Tested

Unit tests cover the contract, the tickets and the choice of the title on the device. The screenshot test shows every state on demo data. Both apps ran together on an Android 14 emulator with a test server: linking, the size beforehand, waiting for Wi-Fi, an interruption and a restart of the device, playing in airplane mode, a whole season, and stopping when somebody watches.

The trip, the choice of titles for a child and the arrival have unit tests. A device test runs the departure check with a real player on a film that plays, on a file that is no film and on one that breaks off.

For another device, unit tests cover the messages, the revisions and the states, and a device test checks that a wish finds the same title and leaves no metadata. The screenshot test follows a film and a season from the button to the answer, and a wish that arrives. The workflow with two emulators and the real Mesh sends a film and two episodes, one of which does not exist there; the shelf of the receiving device is a stand-in in that test.

For filling by itself, unit tests cover the next episodes, what may go, the turns of the suggestion and the languages. The screenshot test switches on a series, watches an episode, fills a trip and answers the question about the sound, on demo data and with a shelf in memory.

**Not tested: a physical phone with this version, a real provider, smooth playback (the emulator is too slow), Save locally from the first tap to the file, leaving the kids screen with a real screen lock, the languages of real streams before they are fetched, the next episode that comes in while StreamCore is closed, and a wish between two physical devices or with the real add-on on the receiving side.** Earlier trial apps of the owner on a phone did show a transfer of seven hours at night and playback from sealed storage.
