# Trailers: the StreamCore half

[Handbook](../README.md) · How to use it: [Trailers](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/trailers.md)

The Companion finds and streams a trailer; StreamCore asks for it and plays it.

## Flow

1. Trailers are off by default. The owner enables them in Core, pairs separately from metadata, and enables each source in the extension.
2. Opening a film or series sends up to four titles, kind, year and language to the paired extension. It searches a list stored on the device.
3. A trailer needs the complete title and a matching year. Sequels, remakes, music-only uploads and entries without year evidence are rejected. A missing trailer is preferred over a wrong one.
4. On tap, the extension resolves one file, checks size and length, and grants the paired app read access to an unguessable URI. Bytes are streamed through a proxy file descriptor and are not stored. Closing the details withdraws access.
5. Core plays it in its own embedded player, outside watch history and provider connection counts. Since v0.6.18 it opens full screen, follows rotation and has a full-screen button.

## IPC

Additive to v2; `MetadataWire` is unchanged. `ExtrasWire.kt` is identical in both repositories.

| what | Operation | Request | Response |
| --- | --- | --- | --- |
| 8 | EXTRAS_STATUS | optional `features=link.v1` | descriptors of enabled sources only, `features=stream.v1,link.v1` |
| 9 | SEARCH | titles (1–4), kind, year, language, optional opaque externalId of the same extension, optional `features=link.v1` | at most 12 results and an outcome per source |
| 10 | OPEN | result reference (UUID) | content URI, `video/mp4` or `application/x-mpegURL`; for a result marked `external`: an immutable PendingIntent in `link` |
| 11 | RELEASE | — | cancels work and withdraws streams of this client |

Core accepts a URI only if its authority belongs to the pinned package. The player refuses any other origin, including inside a playlist. The playlist is rebuilt by the extension from byte ranges; it never contains a source link. Older combinations report that an update is needed.
