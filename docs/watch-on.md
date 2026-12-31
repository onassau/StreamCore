# Watch on another device

*Development version v0.9.2 (build 140), with the optional add-on [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh).* [Documentation index](README.md)

<img src="images/showcase/en/watch.webp" alt="Start here, finish there. Choosing a device for a film, and the question on that device." width="100%">

Your battery is empty, or somebody else wants to watch it. Send the film, and the other device goes on at the same minute.

![Send a film, the tablet asks, and it goes on where you were.](diagrams/tour/watch.svg)

Start a film on your phone and go on with it on the tablet. Or pick something on the couch and send it to somebody else's device, who says yes or not now.

![Sending a film, the question on the other device, and where the other devices are](images/watch-on.webp)

*Invented titles of the demo.*

## Send a film

**What you need.** Synced Devices Mesh on both devices, linked once, and StreamCore from build 140 on both. Both have the same source. Mesh needs no update, but from its v0.8.2 (build 23), with StreamCore from build 142, a question goes first when your devices are still exchanging something else.

1. In the three dots of a film or episode, tap **Watch on another device**. While something plays, the same devices are in the list behind **Stream to**.
2. Pick the device and tap **Send**. When you send from the player, it stops here first: many sources allow one stream at a time. **Continue watching here instead** takes you back.
3. The other device asks **Watch here?**, with the poster, your device and where you were. The choices are **Yes, continue watching**, **From the beginning** and **Not now**. Nothing ever plays by itself. A question that was taken back, answered or is older than twelve hours starts nothing, and the same question arriving twice is asked once.
4. You see the reply at the film.

When StreamCore is not on screen there, or something else is playing, the question comes as a notification with the same choices. It waits for twelve hours; after that nobody is asked any more. **Cancel** takes it back.

| You see | Meaning |
| --- | --- |
| Waiting until this device can be reached | It is off, elsewhere, or not linked any more |
| On the screen there, waiting for a reply | The question arrived |
| Continues playing there | Somebody said yes |
| Not now, says someone there | Somebody said no; you can send it again |
| Not found: the title is missing there, or StreamCore is too old | The device does not have this source or title, or its StreamCore is older than build 140 |
| This device accepts nothing right now | The kids screen is on there, or the owner switched receiving off |

After a yes, the other device tells you where it stopped, up to three weeks later. So you can go on where you left off together.

The owner of a device can switch off **Receive films from my other devices** in Settings → Add-ons → Synchronization between devices.

## Continue watching everywhere, per profile

In **Settings → Profile and privacy → Profiles**, every profile can switch on **Continue watching on my other devices**. It is off until you choose it, and it counts for that profile only.

Profiles belong to one device. StreamCore recognises you by the **name of the profile**: "Sam" on the phone and "Sam" on the tablet are the same person. Switch it on in both. The first profile of every StreamCore is called "Owner"; give it a name of your own first, otherwise everybody's first profile would be the same person.

Your library then shows **On your other devices** above Continue watching, and the details of a film show where you were, with **Continue here**. The place of a film that somebody else watched never appears in your list, unless you sent that film.

Nothing is changed by itself: your own positions stay until you tap **Continue here**.

## What travels

| Message | Holds |
| --- | --- |
| Question | Which title, the episode number, the position and length, the time, and the name of the sending device |
| Reply | Yes, not now, or could not be opened |
| Place | Which title, the episode number, position and length, whether it is finished, the time, the name of the device, and a code made from the name of the profile |

The title travels as a token that only means something to a device with the same source. No address, account, password, title or video is sent; the other device plays from its own source. Everything goes directly and encrypted between linked devices. The code of a profile is not a secret: a linked device that knows the name can recognise it.

## Limits

- Films and episodes that StreamCore knows by number. No live TV.
- Both devices need the same source. The other device never borrows yours.
- The devices find each other when both are on and reachable. If StreamCore is closed there, Android decides when it may work, and the question can come later.
- Favorites, your watchlist and what you finished do not travel yet, and a profile is not created on another device by itself. See the [roadmap](roadmap.md#4-synced-devices-mesh-sdm).

## The contract

There is no new operation in Mesh IPC 1. A question and its reply ask for [the highest priority](bundle-knowledge-sync.md#what-goes-first); a place travels in the background. A message is an ordinary bundle of the [film sync](bundle-knowledge-sync.md) with namespace `streamcore.watch` and as external identity `ask`, `answer` or `place`. The tokens are made with a key of their own, `HMAC-SHA256(session key, "SC-WATCH-ON-1")`, so an older StreamCore finds nothing in common and stores nothing. The content is JSON.

| Message | Fields |
| --- | --- |
| `ask` | `v` 1, `id` (UUID), `rev`, `at`, `from`, `stop`, `position`, `duration`, `episode` for a series |
| `answer` | `v` 1, `id`, `rev`, `reply`: `WATCHING`, `LATER` or `UNABLE` |
| `place` | `v` 1, `device` (random), `from`, `at`, `seen`, `who`, `position`, `duration`, `episode` |

- Times are in milliseconds. `episode` is season and number, such as `1x2`.
- The highest `rev` of a question counts. `stop` takes it back.
- **Open for other receivers.** A reader ignores fields that it does not know, and only needs to understand `ask` and send `answer`. A TV app or another kind of device can take part later without a change for the apps of today. None exists yet.
- [Shared changes to a film series](film-series.md#between-devices) travel in the same way since v0.9.2 (build 146), with a namespace and a key of their own.

`WatchOn.kt` holds the messages and rules, `WatchOnUi.kt` the screens. What is sent and received is stored encrypted on the device and left out of backups.

## Tested

Unit tests cover the messages, the twelve hours, taking back, replies, places and profiles. Device tests cover both sides on screen, and that an older key finds nothing. The workflow with two emulators and the real Mesh sends a film, accepts it, and hears back where it stopped. Not yet tested on physical devices, with a real provider, or with an app that Android has put to sleep.
