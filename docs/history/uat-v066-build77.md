# v0.6.6 code 77 — live process diagnostics and acceptance refinements

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Owner GO: 22 December 2026. Preserve the feature branch and existing UAT gate; no merge or v0.6.7.

![Runtime queue and terminal](../diagrams/process-diagnostics-v066.svg)

## Scope

- Structured, bounded, in-process trace of the real viewport metadata loop, detail and manual metadata lookups, foreground and minimized identity matching, artwork collection, and catalog synchronization. Display three recent events, active events and up to three upcoming scheduler candidates per selected priority. The viewport and persistent identity queues are independent producers; their upcoming windows are not a guarantee of inter-queue ordering.
- The terminal overlays the catalog; the completed/queued rows fade from 97% background opacity to 37%, and text from 100% to 80%. View pause freezes a snapshot. Execution pause is session-scoped, blocks new automatic admissions, and never suspends a database transaction while holding a mutex. In-flight work may finish; explicit manual sync/search/play remain available. No persisted log reader yet.
- Existing generic IPC statuses (including rate limit/retry, rejected, busy and timeout) reach the trace without exposing identifiers, exception messages or signing information. The installed companion is the existing optional metadata service, no new wire protocol or addon dependency. Artwork collection may return incomplete when individual calls fail.
- Release the shared metadata gate while waiting for detail-review input; retain the session and guarded cache write. Share automatic rate-limit suppression across lanes. Viewport demand only blocks background work while actual metadata work is admitted; counts reset on empty/cancelled viewports. Preserve the existing pending age and real priority when observing provider artwork; prioritize the current category before older category work. Unchanged encoded posters retain the decoded bitmap to avoid redundant crossfade.
- Do not recommend equal-title candidates by recency; keep alternatives available and allow the existing safe visual ranking. Show current provider art beside candidate art. Localized/original title evidence is accepted only under existing safety rules. Existing explicit and legacy decisions remain protected.
- Restore the collapsed round Time Machine filter control, priority bar on detail/back screens and live zero-level preview in settings. Show ordered track badges and original-language labels from known metadata only; provider claims are still claims.
- The Process Log Explorer (persistent history, searchable/filterable event types, failure/priority/time filters and scrubbed export) is a later scope.

## Acceptance

1. Reproduce stationary viewport and category changes; check queue counts, actual phases, back-off and cancellation; metadata review must not keep the mutex locked.
2. Pause display and observe work continue; pause execution and let in-flight work settle. Resume even if the process bar is hidden via Settings. Catalog navigation remains usable. Check operations and priority ordering in the terminal.
3. With a matching fixture for Ad Vitam (different years), ensure no recency recommendation and only independently supported poster selection; verify Sult original-title alias and alternative-language poster scenarios. Confirm explicit decisions are unchanged.
4. Verify detail bar with gesture and three-button navigation, settings zero counters, compact/expanded Time Machine controls, preference badges and original audio language when known.
5. Exact-commit Android CI, Catalog Android integration, and physical acceptance remain required. No claim of live API verification or successful physical UAT.

Code 77: Android CI #269 (50924661640) compiled but failed Compose ProduceStateDoesNotAssignValue lint. Independent Companion and security/version gates passed. Code 78 corrects state assignment with lifecycle-scoped LaunchedEffect; full same-commit validation remains mandatory.

Code 78: Android CI 50925574131 green; integration 50925574253 failed two CatalogLayoutUiTest checks expecting the former concatenated audio/subtitle labels. Code 79 retains badges, puts the label inline, tags each language group and asserts displayed badge values/unknown state and observed-original vs provider claim. All previous playback/review/disclosure assertions remain. Exact new CI and owner UAT pending.
