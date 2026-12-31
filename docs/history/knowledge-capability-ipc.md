# Generic local knowledge capability IPC pilot

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

> This page describes the original diagnostic pilot, which remains available under "Diagnose". Real movie knowledge uses [bundle knowledge sync](../technical/bundle-knowledge-sync.md).

![IPC pilot](../diagrams/knowledge-capability-ipc.svg)

Core discovers the generic MESH_SERVICE action (not any add-on package name). Owner explicitly reviews current signer set, then launches an explicit setup activity for result. The host independently confirms the calling APK. One local Messenger request at a time with five-second timeout, exact correlation, current component/signer and unique UID checks. No discovery or binding unless owner opens settings and chooses a capability. Core's normal behavior is independent.

STATUS verifies protocol version and advertises production ready=false. Operation 90 is a bounded synthetic-only diagnostic: up to sixteen event ID/locale/fixed fixture records delivered from the verified remote lab journal into an isolated Core diagnostic receipt store with at most 256 records, no metadata/cache/catalog updates and no ACK to delete the source journal. Core validates exact fixed fixture shape, rejects duplicates, and persists idempotently; removes receipts on local unlink. No provider, real catalog IDs, credentials or profile history. No production operation exposed or called in this pilot. Real-source import integrity and scope/revision revalidation remain mandatory before genuine catalog data may move or be applied. No physical two-device result claimed.

UI: Settings → Add-ons → Synchronisatie tussen apparaten → select add-on and confirm signer → confirm host access → check IPC → receive synthetic knowledge after two-device LAN lab exchange.
