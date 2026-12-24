# Movie bundle knowledge sync

![Bundle knowledge sync](diagrams/bundle-knowledge-sync.svg)

Open a movie bundle and choose **Synchroniseren met apparaten**. StreamCore finds the confirmed identity in that bundle, and a compatible installed add-on delivers it to your paired devices. The receiving StreamCore applies it automatically when it has the same item from the same provider and no local decision contradicts it.

First use needs three explicit steps: pair the devices in the add-on, choose the add-on in StreamCore, and allow StreamCore in the add-on. After that the add-on does not have to be opened. The button is the way to start a sync in this version; automatic distribution after every new confirmation is on the [roadmap](roadmap.md).

## Responsibilities

| Component | Owns |
| --- | --- |
| StreamCore | Catalog, bundles, matching, confirmations, export decision, receive policy, transaction, status UI |
| Knowledge add-on | Pairing, device trust, discovery, encrypted transport, signatures, delivery queue, retries |
| Metadata companion | Optional metadata lookups. Not involved in this exchange; received knowledge is kept without it |

StreamCore discovers the capability by its service action. No add-on package name occurs in the code. Without an add-on the action is not shown and nothing else changes.

## Contract v1

All calls use a bound `Messenger`, version 1 and a UUID per request. Both sides check the caller UID and the pinned signer on every message.

| Direction | Operation | Content |
| --- | --- | --- |
| Core to add-on (`MESH_SERVICE`) | 110 capabilities | Empty |
| | 111 sync | Opaque bundle reference, optional device handles |
| | 112 status | Opaque bundle reference |
| | 113 devices | Returns `handle, state, time, local label` |
| | 114 presence | Core is on screen; delivery may run |
| Add-on to Core (`KNOWLEDGE_HOST`) | 121 export | Reference and session key; returns at most 64 entries |
| | 122 providers | Opaque provider tokens; returns the common ones |
| | 123 overlap | Opaque item tokens; returns the locally accessible ones |
| | 124 apply | Verified entries; returns counts after the commit |
| | 125 progress | Device states for one reference |

The earlier STATUS, synthetic and single-item operations are unchanged. An older add-on answers the new operations with an error, which StreamCore shows as "update the add-on".

An entry holds two session-bound tokens, kind, year, basis (`CONFIRMED` or `RELATED`) and the external identity. It never holds a title, provider address, stream URL, credential, profile, favorite or viewing history. Tokens are keyed with a fresh key per session and bundle, so they cannot be compared across sessions.

## Which knowledge is shared

- Only an identity that was confirmed manually on this device. Automatic, derived, legacy and received matches are never exported as a confirmation.
- The confirmation may be on any stream of the bundle and in any metadata language. Two different confirmations in one bundle stop the export until you review them.
- `CONFIRMED` is the stream you confirmed. `RELATED` is a stream that local evidence already ties to the same identity. Streams that are only possibly the same are left out, so a receiver never becomes more certain than the sender.
- Rejected matches are not transmitted. They stay local and block incoming knowledge on the device where they were made.
- Movies are the supported scope. The storage and contract also accept series.

## Provider scope and profiles

An exchange needs an exactly equal provider hostname on both devices, and then an equal item: kind, year and provider title. Title variants are separate items. The scope belongs to the device's configured sources, not to the active profile, so a tablet used with profile "Kelly" can receive knowledge from a phone with another profile. Profile data is not read or sent.

## Receive policy

| Local situation | Result |
| --- | --- |
| No identity | Applied |
| Equal automatic match | Upgraded by a direct confirmation, otherwise unchanged |
| Equal confirmation or equal received knowledge | Already synchronized |
| Different identity, or a rejected stream relation | Kept; shown as "Aandacht vereist" |
| You chose to keep your own match earlier | Refused silently |

The policy is a pure function. All writes for one bundle are committed in one transaction, after a compare with the evidence that was read and a new check of catalog and scope. Affected bundles are regrouped after the commit. Received identities have their own origin (`PEER`, `PEER_RELATED`): stronger than automatic matching, weaker than your own confirmation. An audit table stores only time, outcome and count.

## Status

Planned, waiting, active, sent, applied and already synchronized are separate states. "Synchronized" appears only when the receiving StreamCore reported its commit. A delivered message without that answer returns to waiting. Requests and states survive restarts.

## Tests

| Layer | Where | Command |
| --- | --- | --- |
| Policy, wire, status text | `BundleKnowledgePolicyTest` | `gradle :app:testDebugUnitTest` |
| Storage, migration, export, apply, conflict, restart | `BundleKnowledgeDeviceTest` | `gradle :app:connectedDebugAndroidTest` |
| Real apps on two isolated emulators | `tools/e2e`, `KnowledgeE2eTest` | Workflow **Core and Mesh end-to-end** |

The end-to-end workflow takes exact commits of both apps, builds them, pairs two emulators once and then drives the StreamCore user interface. Its report records commits, versions, contract versions and every scenario. `tools/e2e/mesh-ref` holds the Mesh commit used for StreamCore pull requests. To run it by hand on two running emulators, use the commands in the workflow file.

The emulators cannot see each other on a network. A debug-only adapter in the Mesh test build connects them through forwarded ports; release builds do not contain it. The workflow therefore does **not** prove Wi-Fi discovery, Bluetooth, vendor battery management or a real provider catalog. Those need a [physical check](#physical-check).

## Physical check

1. Install both APKs on two devices on the same Wi-Fi, with the same provider.
2. Pair the devices in the add-on. On both, open StreamCore, Settings, Kennissynchronisatie, choose the add-on and allow access.
3. On device 1, confirm a movie match through **Zoeken binnen StreamCore**, then choose **Synchroniseren met apparaten**.
4. Open StreamCore on device 2. Device 1 should show "Kennis toegepast" and device 2 the matched movie.
5. Repeat with device 2 in flight mode, then reconnect it.
