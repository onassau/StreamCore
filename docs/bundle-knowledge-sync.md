# Movie bundle knowledge sync

<img src="images/showcase/en/sync.webp" alt="Confirm once, known everywhere. A film page, and two devices that received the film." width="100%">

You sorted out a film once. One press, and your other devices know it too.

![Press once at a film, both devices compare, and both know it.](diagrams/tour/sync.svg)

![Bundle knowledge sync](diagrams/bundle-knowledge-sync.svg)

Open a movie bundle and choose **Synchroniseren met apparaten**. StreamCore takes the metadata it shows for that movie, and a compatible installed add-on delivers it to your paired devices. The receiving StreamCore applies it when it has the same item from the same provider. Nothing has to be confirmed first.

Owner decision, 24 December 2026: paired devices are trusted. Pressing synchronize is the decision; earlier versions required a manual confirmation per film.

First use needs three explicit steps: pair the devices in the add-on, choose the add-on in StreamCore, and allow StreamCore in the add-on. After that the add-on does not have to be opened. With **Automatisch synchroniseren** (off by default) no button is needed either.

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
| | 126 content | Whether the user pushed this reference, and its description and artwork (at most 400 KB) |
| | 127 apply with content | As 124, plus the push flag and the content |

The earlier STATUS, synthetic and single-item operations are unchanged. An older add-on answers the new operations with an error, which StreamCore shows as "update the add-on".

An entry holds two session-bound tokens, kind, year, basis (`CONFIRMED` or `RELATED`) and the external identity. Content is the stored metadata record: official title, text, rating and images. Neither holds a provider title, provider address, stream URL, credential, profile, favorite or viewing history. Tokens are keyed with a fresh key per session and bundle, so they cannot be compared across sessions.

## Which knowledge is shared

- The identity that this device has now: confirmed, automatic, received earlier, or only a chosen description. The surest one in the bundle wins; at equal certainty the opened stream.
- `CONFIRMED` is a stream you confirmed yourself. Everything else is `RELATED`, so a receiver always knows how sure the sender was. Streams that are only possibly the same are left out.
- A provider title without a year is fine. Equal listings of one film count as one item and are updated together.
- Description and artwork follow the identity when both devices use the same metadata language, also without a metadata add-on on the receiver.
- Rejected matches are not transmitted. They stay local and block incoming knowledge on the device where they were made.
- Movies are the supported scope. The storage and contract also accept series.

## Provider scope and profiles

An exchange needs an exactly equal provider hostname on both devices, and then an equal item: kind, year and provider title. Title variants are separate items. The scope belongs to the device's configured sources, not to the active profile, so a tablet used with profile "Kelly" can receive knowledge from a phone with another profile. Profile data is not read or sent.

## Receive policy

| Local situation | You pressed synchronize | Automatic mode |
| --- | --- | --- |
| No identity | Applied | Applied |
| Equal identity | Already synchronized, or upgraded by a confirmation | The same |
| Different automatic or received identity | Replaced | Kept |
| Different identity confirmed here by hand, or a rejected stream relation | Kept; shown as "Aandacht vereist" | Kept |
| You chose to keep your own match earlier | Refused silently | Refused silently |

The policy is a pure function. All writes for one bundle are committed in one transaction, after a compare with the evidence that was read and a new check of catalog and scope. Affected bundles are regrouped after the commit. Received identities have their own origin (`PEER`, `PEER_RELATED`): stronger than automatic matching, weaker than your own confirmation. An audit table stores only time, outcome and count.

The receiver compares tokens with its whole catalog in one pass and reuses the result for the final step. 200,000 titles take less than a second on a desktop JVM; the time on a phone has not been measured.

## Automatic mode

Settings, Add-ons, **Synchronisatie tussen apparaten**, **Automatisch synchroniseren**. While StreamCore is open it shares every own match in batches of 64, first the existing ones, then new ones as they are found. At most four batches wait, so an absent device cannot fill the queue. Received matches are not passed on. Batches carry identities only; the receiver gets the description through its own metadata add-on.

Dividing metadata lookups between devices and announcing a provider refresh are not built yet; see the [roadmap](roadmap.md).

## Status

Planned, waiting, active, sent, applied and already synchronized are separate states. "Synchronized" appears only when the receiving StreamCore reported its commit. A delivered message without that answer returns to waiting. Requests and states survive restarts.

## What goes first

StreamCore gives Mesh a number with every request, in the optional field `priority` of operation 111. It decides about the order only.

| Priority | Requests |
| --- | --- |
| 2 | "Watch here?" and the reply to it |
| 1 | A title that you synchronize yourself, or ask another device to make ready |
| 0, not sent | Automatic batches, where somebody stopped, and reports about offline titles |

Mesh before v0.8.2 (build 23) does not know the field and answers `INVALID` before it stores anything. StreamCore then asks again without it. [What Mesh does with it](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/bundle-sync.md#what-goes-first).

## Trust

StreamCore, Metadata Companion and Mesh are signed with different keys on purpose. StreamCore contains no fixed add-on name or certificate. The user chooses an add-on once, and StreamCore stores its component and complete current signer set. Every call checks these again, together with the calling user id. A different certificate means: not chosen, no data, and StreamCore works on without the add-on. Mesh checks StreamCore in the same way. [Both sides compared](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/host-ipc-pilot.md#trust-between-separately-signed-apps).

After replacing a test build of an add-on by its signed release, choose it again and allow access once more.

## Tests

| Layer | Where | Command |
| --- | --- | --- |
| Policy, wire, status text | `BundleKnowledgePolicyTest` | `gradle :app:testDebugUnitTest` |
| Storage, migration, export, apply, conflict, restart | `BundleKnowledgeDeviceTest` | `gradle :app:connectedDebugAndroidTest` |
| Package, user id and certificate of a caller | `SigningIdentityDeviceTest` | `gradle :app:connectedDebugAndroidTest` |
| Real apps on two isolated emulators | `tools/e2e`, `KnowledgeE2eTest` | Workflow **Core and Mesh end-to-end** |

The end-to-end workflow takes exact commits of all four apps, builds them, gives every app its own throwaway certificate, pairs two emulators once and then drives the StreamCore user interface. It also replaces each app by a counterfeit with the right package name and another certificate, and expects a refusal. Its report records commits, versions, contract versions and every scenario. The add-ons are the versions that would be published now, see [the ecosystem gate](ecosystem-gate.md). To run it by hand on two running emulators, use the commands in the workflow file.

The emulators cannot see each other on a network. A debug-only adapter in the Mesh test build connects them through forwarded ports; release builds do not contain it. The workflow therefore does **not** prove Wi-Fi discovery, Bluetooth, vendor battery management or a real provider catalog. Those need a [physical check](#physical-check).

## Physical check

1. Install both APKs on two devices on the same Wi-Fi, with the same provider.
2. Pair the devices in the add-on: hold them together, or scan one code. On both, open StreamCore, Settings, Add-ons, Synchronisatie tussen apparaten, choose the add-on and allow access.
3. On device 1, open a movie with metadata and choose **Synchroniseren met apparaten**.
4. Keep StreamCore open on device 2. Device 1 should show "Kennis toegepast" and device 2 the description of the movie.
5. Repeat with device 2 in flight mode, then reconnect it.
