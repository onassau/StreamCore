# Watch State & History · v0.6.2 · versionCode 43

[Handbook](../README.md)

[Roadmap](../development/personal-library-roadmap.md) · [Playback Continuity](playback-continuity.md)

![Local watch state](../diagrams/watch-state-history.svg)

- Settings → Profiel en privacy → Verder kijken en geschiedenis → Kijkgeschiedenis, independently persistent and on by default. Off hides history and watched filter and stops new history observations without deleting previous entries. Continuity remains separately configurable.
- Actual player end after observed playback marks the physical stream watched. No percentage or elapsed-position heuristic. Manual watched/unwatched and removal are available in movie details/history; marking unwatched resets the checkpoint.
- Recent is actual observed playback, sorted by last played. Watched and unwatched history lists sort by local revision. The movie catalog has All / Watched / Unwatched filters, before grouped presentation and pagination; a group can therefore contain only matching physical versions. Counts and eligible stream selection use the same predicates. Episode entries are physical; series-wide history is v0.6.3.
- Encrypted payload schema 2 extends existing Room v13 rows; schema 1 defaults to not marked watched, retains checkpoint and last played. Revision, explicit status, recorded flag and deletion tombstone are local, profile-scoped, physical locator-bound. A deleted checkpoint blocks old legacy fallback for that physical ID; new playback can recreate history. No IPC, external identifiers, raw URLs, or companion dependency. No database migration is required.
- Current eligible movie rows are revalidated before filter tokens are produced, including current generation. History hides disabled/hidden movie entries and episodes whose parent is unavailable. Actual playback revalidates the locator and source.
- Removal clears the semantic watch state and resume; encrypted tombstone remains. No history transfer between variants or automatic sharing.

## Acceptance

Automated: legacy payload decoding, encrypted round-trip, physical identity, monotonic revisions, tombstone recreation and no-addon catalog filter parity. Physical: restart, mark/reset/remove, actual end vs interrupted playback, all layouts and filters, no-addon, and prior continuity/failover regressions. Owner explicitly authorized proceeding without v0.6.1 physical UAT. This is not a recorded UAT pass. [Android CI](https://github.com/onassau/StreamCore/actions/runs/50558363261) and [integration](https://github.com/onassau/StreamCore/actions/runs/50558363265) completed successfully at 0e7a58a. [Test APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50558363261/artifacts/17338546613). Owner authorized v0.6.3 without physical UAT; no physical pass claimed.
