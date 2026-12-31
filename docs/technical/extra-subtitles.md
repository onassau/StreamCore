# Extra subtitles: the StreamCore half

[Handbook](../README.md) · How to use it: [Extra subtitles](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/extra-subtitles.md)

The Companion looks for subtitles; StreamCore chooses, stores and shows them.

## How it works

`subtitles.v1` (`SubtitlesWire.kt`, identical in both apps) has three operations: sources that are on (25), search (26) and the text of one offer (27). An offer carries an opaque reference that is valid as long as the connection. The answer is always text, never an address. StreamCore knows sources only by an ID and a label from the add-on.

| Part | File |
| --- | --- |
| Languages, flags, order, storage, automatic choice | `ExtraSubtitles.kt` |
| The list, the settings page, the lines over the picture | `ExtraSubtitlesUi.kt` |
| The TV | `StreamTo.kt` |
| Sources, accounts, unpacking and character sets | `SubtitleProviders.kt`, `SubtitleSources.kt`, `SubtitleText.kt` in the Companion |

A failure is never shown as "nothing found": not reachable, used up for now and refused key each have their own text. A file from a source is read with limits (512 KB packed, 2 MB text) and only accepted when it really holds subtitles.

## Tested, and what is open

- Unit tests for flags, the order, the filters, when nothing should happen, the lines on screen and the storage. The Companion tests its sources with invented answers.
- The real StreamCore with the real service of the Companion on demo data: automatic for a film and an episode, choosing by hand, filters, and what is kept.
- **Open:** a real account at each source, a physical phone, and a TV. The build environment cannot reach the sources.
