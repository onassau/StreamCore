# v0.6.6 / code 65 – UAT feedback increment

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

This is a development build, not a release or acceptance claim. Core compatibility and existing companion IPC remain unchanged.

## Behavior
- Publication leases survive process recreation. Global invalidation persists a new lease before mutation. Active catalog generation and source scope still gate publication. Original poster fingerprints can be reused across import generations only when their physical source, ID, title, artwork locator and algorithm still agree. Removed entries are pruned. Since code 67, a refresh transaction keeps unchanged publication snapshots and invalidates only affected buckets, which are incrementally republished from retained matching evidence. Changed image bytes at an unchanged URL are checked when new artwork is observed.
- Detail lookup interrupts the optional foreground sweep; stationary visible items plus up to 50 already loaded subsequent items are processed in view order, with the old viewport cancelled on scroll. The catalog sweep walks the current media type before the remaining movie/series catalog; it remains bounded by storage and work constraints. P2 does not force the entire paging window into memory.
- Candidate artwork, dashed borders and explicit review actions are shared across manual and automatic suggestions. Metadata candidate rejection is scoped to the current search session (opaque candidate handles cannot be durable identities); confirmed matches are durable. Existing localized and original-title fields participate in ranking; broader alternate-title lists require companion contract review.
- Library filters are collapsed initially. Confirmed published movie identities group history cards; progress stays per physical stream and tapping opens movie details. Provisional and unrelated identities do not bundle. Existing profile data and per-stream history actions remain intact.
- Shared artwork crossfade and animated card size. No new artwork sources.
- Minimized metadata is opt-in. The existing WorkManager worker uses network, battery, storage and configured charging constraints; no new permissions, exemption or add-on. Explicit exit cancels scheduled work; opening the app enables the configured policy again. Android may defer execution.

## UAT / outstanding
1. Open Back in Action and compare the confirmed EN/MULTI group and NL outlier; verify metadata for supported subset and separate explicit review.
2. Open Revelations and The Twister; verify direct metadata priority, and compare translated-title candidates; inspect diagnostics if automatic ranking still needs confirmation.
3. Restart, then refresh provider: unchanged group is available immediately after restart; an unchanged refresh should preserve the published group without repeat image downloads where locator unchanged. Validate changed or rejected evidence remains isolated.
4. Scroll rapidly: latest visible items precede lookahead, and active category precedes other categories. Validate no regression in initial paging or playback.
5. Check suggested posters, readable label, dashed outline and four actions; reject/restore within the current search, confirm and restart.
6. Library: toggle filters, select each section and media type, inspect grouped Revelations progress and open details.
7. Minimize with metadata enabled and disabled; inspect status and WorkManager constraints, then explicitly exit; confirm no background metadata after exit. Android battery settings remain user-controlled.
8. Verify ZIP/APK manifest-derived names, all existing tests and CI before physical UAT.

Code 66 adds search-only attached outlier cards: only unique review-allowed possible peers already in the current filtered paging window, with a dashed outline and link to the host details. The confirmed version count is unchanged; explicit rejections and ambiguous hosts stay separate. Background selection prefers the largest visually compatible cluster and rate suppression is per reference. Code 67 preserves unaffected publications atomically during refresh: compare keyed catalog payload fingerprints and title/year/category in the activation transaction, unpublish only new, removed, changed or legacy-token buckets, then update the surviving publication stamp. Legacy missing tokens fail closed; an image changing at an unchanged URL is checked on fresh observation. No unsupported match inference.
