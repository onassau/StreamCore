# Swiping together on your own devices · v0.7.4

<img src="images/showcase/en/together.webp" alt="Stop scrolling, start swiping. An invitation to two devices, a film card and matches." width="100%">

Nobody has to scroll for the others. Everyone swipes on their own device, and what you all like is a match.

![Three people like the same film on their own device; that film is the match.](diagrams/tour/together.svg)

Status: v0.7.4 (code 104) with Synced Devices Mesh v0.7.0-alpha (code 19), released in v0.8.0. Unit tests, device tests and a run with two emulators use synthetic titles. Two physical phones on Wi-Fi are not tested yet.

![One room, one host, choices that arrive live](diagrams/live-swipe.svg)

## What the user does

1. **Ontdekken → Swipe en kies**. Under *Wie doen er mee?* the paired devices are listed. Choose one or more and press **Uitnodigen**.
2. The other device shows *Samen swipen met …?* StreamCore must be open, or Mesh shows a notification that opens it.
3. The host sees who joined and how many titles everybody can play, and presses **Start**.
4. Everyone swipes at the same time. Above the pile each device shows how far the others are. A title that everybody likes appears at once as a match. Who refused what stays hidden until all are done.

There is nothing to configure in the swipe itself. The gear opens **Voorkeuren → Swipen**; the host's options decide the pile. A guest's own age limit also applies on the guest's device.

## Rules

- **One person per device.** People who share a device take turns, as before; that mode is unchanged and needs no add-on.
- **Only common titles.** A title takes part when every device has it, active and visible, from a provider with the same configured address. This is the owner's existing rule for all provider-related exchange.
- **Own choices first.** A swipe is shown and saved on the device before it is sent. Nothing in the pile waits for the network.
- **Everyone decides only for themselves.** The host accepts votes from a guest for that guest only, whatever number the message has.
- **Losing the connection does not stop anyone.** Both sides exchange their complete choices when they meet again. This also works after a restart of either app.
- A device can join until the host presses Start. After that only participants can return.

## Architecture

| Part | Owner | Contents |
| --- | --- | --- |
| Room, participants, pile, votes, matches | Core: `LiveSwipeEngine.kt` | One state machine for host and guest; stored in the existing encrypted swipe session |
| Messages | Core: `LiveSwipeWire.kt` | Strict binary format, version 1, at most 48 KB; anything else is ignored |
| Common titles | Core: `LiveCatalog` in `LiveSwipe.kt` | One pass over the catalog with keyed codes; visibility checked for each hit |
| Screens | Core: `LiveSwipeScreen.kt`, `SwipeScreen.kt` | Lobby, invitation, progress, match |
| Connection | Mesh: `MeshLive.kt` | Lasting channel over the existing pinned TLS 1.3 session; opaque frames |

The host connects everybody: guests talk to the host only, and the host passes votes on. Up to eight people can take part.

### Decisions

| | Decision | Consequence |
| --- | --- | --- |
| L-1 | Core owns the session, Mesh only carries frames | Mesh cannot read or change a choice, and another transport can be added later |
| L-2 | A full state after every connection, single votes in between | A lost message never matters; no acknowledgements or clocks |
| L-3 | Titles travel as codes under a random key per room, per provider | No titles, provider addresses, accounts or profile names leave the device |
| L-4 | A separate confirmation in Mesh | Earlier consent covered metadata, not choices; synchronization keeps working without the new one |
| L-5 | The pile is drawn from the user's own votes only | A vote of someone else never rebuilds the cards while a finger moves them |

### Local contract with the add-on

Operations 115 (attach), 116 (open room), 117 (send frame) and 118 (close room), and event 130 from the add-on: connected, disconnected, data or refused. An older Mesh answers "rejected", and Core offers to update it. Without Mesh nothing about this is visible.

## Privacy

Choices go directly and encrypted from device to device on the local network. There is no server and no account. The other devices learn: which of the offered codes they share, each participant's choices, and the names that this household gave its devices. Profile names, the watchlist, watch history and titles that are not in common are not sent.

## Evidence

| Behavior | Proof |
| --- | --- |
| Common pile, votes, matches, undo, loss, restart of host and guest, declining | `LiveSwipeEngineTest`: three devices in memory |
| Damaged and oversized messages | `LiveSwipeEngineTest` |
| Codes, visibility and age limit | `LiveCatalogDeviceTest` |
| Channel order, replacement, refusal, waiting invitation, limits | Mesh `LiveHubTest` over real sockets |
| Discovery, TLS, reconnect, revocation, consent | Mesh `MeshSyncEngineDeviceTest` |
| Both apps on two devices | Workflow **Core and Mesh end-to-end**, scenario *swipe one pile live* |
| Wi-Fi between physical phones, smoothness on a phone | **Open** |
