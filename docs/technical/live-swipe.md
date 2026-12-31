# Live swiping: the StreamCore half

[Handbook](../README.md) · How to use it: [Swiping together](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/swipe-together.md)

StreamCore owns the room, the pile and the votes; Mesh carries the messages.

![One room, one host, choices that arrive live](../diagrams/live-swipe.svg)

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
