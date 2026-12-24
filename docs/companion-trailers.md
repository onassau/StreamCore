# Private trailers through an extension — Core v0.6.15 / Companion v0.1.8-alpha

Implements discovery and embedded playback on top of the [local foundation](uat-v067-foundation.md). Development build; physical UAT is pending. No YouTube, Google video endpoint, web view, tracker or P2P is used anywhere in this path.

![A trailer without exposing your search](diagrams/companion-trailers.svg)

## Who sees what

| Party | Receives |
| --- | --- |
| StreamCore Core | Titles and source labels, and a temporary `content://` stream. Core opens no connection to a trailer source. |
| Trailer source, list update | IP address and the fact that its public list is fetched (at most daily while in use). No title, year or identifier. |
| Trailer source, playback | IP address and the trailer that is played. |
| Existing metadata service | At most one extra detail request per confirmed title, to learn the English/original title. Only with metadata already configured and paired. |

With a SOCKS proxy configured in the extension (for example Tor through Orbot), sources see the proxy address instead. Names are resolved by the proxy, and a missing proxy means no connection: there is no direct fallback. This applies to trailer traffic, not to metadata.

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
| 8 | EXTRAS_STATUS | — | descriptors, `features=stream.v1` |
| 9 | SEARCH | titles (1–4), kind, year, language, optional opaque externalId of the same extension | at most 12 results and an outcome per source |
| 10 | OPEN | result reference (UUID) | content URI, `video/mp4` or `application/x-mpegURL` |
| 11 | RELEASE | — | cancels work and withdraws streams of this client |

Core accepts a URI only if its authority belongs to the pinned package. The player refuses any other origin, including inside a playlist. The playlist is rebuilt by the extension from byte ranges; it never contains a source link. Older combinations report that an update is needed.

## Sources and measured coverage (24 December 2026)

| Source | List | Strength |
| --- | --- | --- |
| Digital Digest (PeerTube) | 1,151 trailers, about 6 MB on first fetch, then one page | Releases since early 2024 |
| Internet Archive | 10,273 trailers, about 1 MB | Older and classic films, some recent |

A hand-picked panel of 71 titles gave 53 with a trailer (75%): 26 from the first source, 42 from the second. The matches were read once by hand and no wrong title was seen. This is an indication, not a coverage promise; the panel leans towards well-known English titles. All three Dutch films in it, and older series such as Breaking Bad, had none.

Rejected: YouTube-based indexes (owner decision), and the iTunes Search API, which returned no films for any tested query.

Rights differ per upload and are often not stated by the source. Trailers are therefore streamed only: there is no download or offline option.
