# v0.5.5 — Seamless Metadata Experience (owner approved)

Owner UAT, 2026-12-15. Status: owner approved; headless IPC automated verification passed; intelligent matching CI passed; playback-first implementation submitted. Baseline: Core 0.5.4-alpha and companion 0.1.1-alpha, source d37ce25. The owner demonstrated live search, artwork download, result return and rendering of related titles for Safe House (2025). This is a focused successful live scenario, not full UAT.

![Target interaction flow](diagrams/seamless-metadata.svg)

## Objectives

One-time setup and explicit enablement of automatic metadata on opening Movies/Series details. Remain in Core thereafter. Zero additional taps for a reliable unique match; one candidate-selection tap when multiple plausible matches remain. Playback is always explicit, available immediately, independent of metadata success. Do not query an entire catalog, trigger lookups on every visible grid item, or require an add-on for basic playback.

## 0.5.5.1 — identity and title hygiene (CI passed)

- Preserve raw provider title, stable item IDs, stream URLs, groups, favorites, watch positions and source identity. Separate display title, metadata lookup title, release-year evidence and comparison key.
- Normalize Unicode whitespace and separators before parsing anchored, recognized language/region prefixes (including repeated tags, spaces, vertical bar variants); do not strip arbitrary words or numeric movie names. Remove recognized terminal year annotations and unambiguous quality/edition tags only from lookup/display. Preserve the raw title in technical details. No duplicate year in card UI.
- Existing metadataQuery already strips a restricted ASCII prefix followed by pipe or box-drawing bar. UAT shows an unstripped prefix; capture exact raw characters and installed revision in a reproducible fixture. Cause not proven.
- Existing import only accepts complete ISO release dates from release_date/releaseDate; catalogReleaseYear recognizes bracketed years and a trailing dash-year. Add validated explicit year fields when available (separate year, never fabricate Jan 1), terminal year conventions with numeric-title safeguards, and evidence/conflict handling. Do not derive release year from added date, sync date, current year or selected year filter. Missing/conflicting evidence is unknown. A year filter does not manufacture evidence. No 2026-specific exclusion was found in the inspected year parser.
- Use the same parsed identity for local related-title and version search and year filters, with migration/backfill and performance tests as needed. Do not rewrite raw imported titles.

## 0.5.5.2 — provider-neutral service protocol v2 (CI passed)

- Introduce an independently versioned, asynchronous bound-service contract (AIDL or Messenger; evaluate before implementation). Discover compatible services via generic intent action, remember owner-selected explicit component and signing identity; never hardcode a vendor package. Negotiate version and capabilities. Pair/authorize caller identity on the add-on side using UID/package/signature checks; do not assume common signing certificates. Verify remembered component/signature, handle removal/update, disconnection and timeouts. Avoid a hidden Activity workaround.
- Setup UI remains in add-on only for credential/consent/configuration/diagnostics. Add-on returns generic setup-required state; Core launches setup only on user action. Normal lookup never launches an add-on Activity. Keep existing protocol v1 as a clearly labeled manual fallback.
- Generic operations: readiness, search, selected-candidate details/artwork, cancellation. Carry request ID, query/title aliases, optional year, kind, language; candidate handle is opaque and scoped to the selected service/request. No source identity, URLs, credentials or history cross IPC. Return bounded candidate summaries, details, poster/backdrop bytes and explicit error/retry states. Validate caller, schema, request correlation, bounds and image formats; avoid Binder transaction limit using small payloads or scoped bounded streaming for artwork. No executable data or remote URLs in Core.
- User opts in to automatic queries and preferred extension once. Service-specific names, tokens, endpoints, implementation and attribution remain in add-on. For design, use the owner's stated single-product data-exchange assumption; this is not independently verified provider permission or a public distribution approval.

## 0.5.5.3 — matching and persistence (CI passed)

- On opening detail screen, show local data and playback immediately; consult cache and remembered match before any request. If no fresh data, issue one deduplicated cancellable request. Use year when reliable; when no match, retry once without year and rank original/localized titles and known release evidence. No guessed year. Never auto-select merely because the first result is popular or the list contains one weak candidate.
- Auto-accept only one defensible exact/alias identity with compatible known year and kind, or a uniquely strong exact identity when year unknown and no plausible ambiguity. When the source year is unknown, rank plausible same-title/kind candidates newest released first and highlight the newest as recommended, retaining older releases as selectable alternatives; never prioritize an unrelated title merely for recency. A known year takes precedence. Multiple plausible candidates or low confidence: compact Core-native cards (poster thumbnail, title, year, rating, short description); one tap selects, fetches details and artwork automatically, validates, saves and updates the detail screen. Prefetch bounded thumbnail posters concurrently for the displayed choices while selection is available; prioritize the recommended candidate, reuse its already fetched image and cancel remaining requests after selection. Do not block the choices on artwork. Unrelated search results do not force a choice. Zero matches: edit title/year or retry, no blocked playback.
- Separate durable, encrypted user/automatic match identity from expiring metadata payloads, subject to permitted retention; current cache TTL seven days and cap 1000 must not erase the user's selection or cause repeated matching. Refresh by known opaque ID when allowed; do not silently replace approved matches. Provide undo, manual correction, forget/reset, negative-cache TTL and explicit refresh. Design migration from existing encrypted v1 records without changing raw catalog identity; if retention constraints prohibit durable external ID, document alternate behavior.
- Bound concurrency, retries, rate limits, response size and storage. Deduplicate in-flight lookups. Cancel stale work on navigation; prevent late writes for wrong item. No automatic cross-provider fallback or bulk enrichment.

## 0.5.5.4 — playback-first detail UI (implementation submitted)

- Compact header with clean title, year, rating, runtime, genres and artwork. Primary Play/Continue Watching or Episodes action visible immediately, with sticky bottom action when scrolling. Keep play and explicit source choice separate from metadata.
- Local source versions near top; find possible local variants using normalized title + kind + year evidence, not requiring a separate metadata lookup for each. Distinguish confirmed identity vs plausible local candidate; never merge remakes, versions or watch state by title alone. Show source and known quality/edition information; selection remains explicit.
- Show audio/subtitle tracks per stream, not metadata original language. Use available trustworthy provider track data or cached actual Media3 track inspection, labeled with provenance/recency. Unknown is visible as unknown. Do not open all streams automatically: respect active connection limits, network and playback. Optional explicit bounded preflight for selected source when needed; release connection on cancel/finish. Record real tracks during normal playback. Provider title language tag is only a hint, not proof of available audio/subs.
- Overview, cast/crew and related items secondary, compact/collapsible sections rather than long button walls. Move refresh/change/remove metadata into overflow. Reduce favorite overlay visual footprint while maintaining accessible touch target. Existing one-tap grid playback remains unless owner chooses a different navigation preference.

## Acceptance and engineering gates

- Target: 0 extra taps after opening details for a strong match; 1 selection tap for ambiguity; no companion UI after setup; no additional save or artwork taps. Playback remains reachable without scroll or lookup completion. Target 2–5 seconds from detail opening to first useful metadata or candidate list on a normal network, approximately 5 seconds for the user to select when needed, and measure post-selection update independently (target 2–5 seconds, ideally immediate artwork reuse). Measure p50/p95 and cache hit/miss separately; external network may exceed targets. Cache path target <=300 ms on owner device, to be measured, not a guarantee.
- Fixtures: Safe House 2025 prefixed/unprefixed; Unicode separators; bare/parenthesized/bracketed years; 2026; no year; 1917/2012/2001: A Space Odyssey; multiple plausible remakes; translated titles; missing/conflicting year; unrelated search results; wrong token; missing companion; rate limit; cancellation, process death, malformed payload; cache migration and refresh; mixed audio/subtitle availability, source connection limits; no companion and offline playback.
- Synthetic unit and IPC integration across separately installed APKs, device UI checks, 100k catalog regression, release/R8 and neutrality gates at milestone, no live token in CI. Physical UAT with movie, series, ambiguous match, missing year and real stream tracks.
- Documentation: versioned protocol, privacy boundaries, cache and identity ADRs, updated visuals, changelogs, exact CI/artifact links. Implement in small increments and verify both components; no official signing/publication without owner authorization. Defer v0.6 until this UX increment and remaining acceptance gates are addressed.

## First increment scope

Core v0.5.5.1-alpha, versionCode 21: shared MediaIdentity parser, recognized Unicode country/language prefixes, terminal year and quality annotations, explicit provider year fields, conflict detection, clean Movies/Series card titles, separate indexed local identity for matching, non-destructive Room 7→8 backfill. Raw titles, stream URLs, IDs and existing cache keys retained. Unmarked terminal numeric titles are preserved unless corroborated by provider release evidence. Existing imports need a source sync to retrieve previously ignored standalone year fields. No headless service or automatic candidate matching yet; companion 0.1.1-alpha unchanged. Automated verification passed at 5c16da9; physical UAT pending.

## Headless increment scope

Core v0.5.5.2-alpha (versionCode 22) and independent companion v0.1.2-alpha (versionCode 3): implemented Messenger IPC v2, explicit service discovery, remembered component/current signing certificate, one-time host authorization and revocation, readiness/capabilities, search, selected details plus automatic artwork, candidate artwork operation and cancellation. Core owns the search and candidate selection UI. Selecting one candidate saves the validated metadata to the existing encrypted cache without a second approval or separate artwork button. Legacy Activity v1 is an explicitly labeled fallback. The app still requires a user-initiated lookup and manual candidate selection in this increment; automatic detail-open lookup, confident auto-selection, parallel candidate poster prefetch/reuse, durable match identity and the playback-first redesign are subsequent work. CI and device acceptance pending.

v0.5.5.1-alpha source [5c16da9](https://github.com/onassau/StreamCore/commit/5c16da93ff98abba659bb5d303ed52d568ebafdb) passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49607974473) and [integration](https://github.com/onassau/StreamCore/actions/runs/49607974462). [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732). Previous companion 0.1.1-alpha [debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16910559875). These are prior verified artifacts, not the new versions.

![Headless IPC architecture](diagrams/headless-ipc.svg)

[Protocol specification and test scope](headless-ipc.md).

## Current matching increment

Core v0.5.5.3-alpha (versionCode 23), companion v0.1.3-alpha (versionCode 4). Explicit opt-in enables automatic lookup when a Movie/Series detail page opens; fresh cache bypasses network, one automatic session at a time, short in-memory negative cache and rate-limit delay. Exact localized/original title and compatible year/kind outrank recency. Unknown year: newest exact plausible result recommended, older matches remain selectable; only a strong unique candidate is automatic. Known-year miss retries once without year. Core-native choices appear before optional posters; maximum 20 displayed candidates, three parallel poster workers, bounded image events, session-correlated validation. Selection cancels other poster jobs, reuses matching prefetched image when available and fetches selected poster/backdrop concurrently. Validated record is saved without a second approval. A separate encrypted identity table (metadata cache Room migration 1→2, maximum 100,000 entries) survives seven-day payload expiry and 1,000-record payload trimming. Pinned companion/opaque ID refresh avoids repeated selection; changed source year or signer requires manual correction. Legacy cache rows are preserved without inventing trusted signer identity. Remove/clear deletes remembered matches; opening manual editing cancels automatic work for that detail view. A primary play button is added near the top; full playback-first redesign and stream tracks are v0.5.5.4. No catalog-wide lookup, new external Core dependency, or service-specific Core implementation. CI and physical performance pending.

Current bounds and limits: first useful metadata/candidate list target 2–5 seconds, selection budget about 5 seconds; not measured. Selected detail response still waits for bounded image work, so slow networks can exceed target. Poster work is optional; cancellation is best effort. API backoff is service-instance scoped, with additional automatic per-title pause in Core; persistent global backoff across process restarts remains open. Positive paired live and synthetic end-to-end tests, migration-on-device, prefetch reuse/cancellation timing, process death, retention review and full playback UI remain acceptance items.

v0.5.5.2-alpha / companion 0.1.2-alpha source [6c330bf](https://github.com/onassau/StreamCore/commit/6c330bfbf26c56bc908d070852f5c48895ccf89e) passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49612311762) and [integration](https://github.com/onassau/StreamCore/actions/runs/49612311770). Prior verified debug ZIPs: [Core](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) and [companion](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915036608). Physical paired UAT remains open.

[Matching specification](intelligent-matching.md)

![Matching flow](diagrams/intelligent-matching.svg)


## Playback-first scope

Core v0.5.5.4-alpha (versionCode 25) based directly on regular 0395b0b, not the experimental branch. Companion remains 0.1.3-alpha (versionCode 4). Compact poster/title/score/runtime/genres header, local source selection before optional metadata, and a persistent play/continue/episodes action outside the scroll container. Current stream immediately available if enabled and valid. Indexed exact-title local candidates without mandatory external enrichment; reject conflicting year, kind, or approved identities; explicitly distinguish possible and confirmed variants. No automatic stream switch or merge of watch state. Collapsible overview, facts, artwork, cast, crew, companies, trailers, related titles, episode and technical sections. Metadata edit in overflow; smaller 30dp visible favorite circle with 48dp touch target. Capture observed audio/text languages from existing Media3 playback only, store encrypted local bounded 256-entry cache keyed by source/item/stream URL hash, expire after seven days. Unknown until observed, no speculative language based on provider prefix and no extra stream connections. No database migration or companion changes.

No preflight stream inspection in this increment. Track observations are hints from a previous playback session, not a guarantee of current tracks; no observed tracks does not prove absence. Series track availability is per episode. Resolution and codec details remain in player diagnostics, not the new detail cards. Current selection behavior of grid/list playback is unchanged: long press opens details. Full physical UAT, timing measurements, positive IPC scenarios and actual device track inspection remain open. No signed release or publication.

[Specification](playback-first-details.md)

## Repair and grouping feedback

v0.5.5.4.1-alpha, versionCode 26: repairs Kotlin overload conflict in v0.5.5.4 (trackLanguage already formats display names in PlaybackLogic; normalizeTrackLanguageTag now validates stored track tags). Original failed CI 49647483745 and integration 49647483731. Integrates owner-accepted title experiment with a two-parent merge, preserving playback-first UI and original provider title in Technical information. No database or companion change. Combined CI pending.

Owner acceptance 2026-12-15: Clean Media Titles v0.5.5.3-titleexp.1, commit 5e72454, with companion 0.1.3-alpha. Seven of eight device checks passed: Movies grid/list, Series/episodes, land/group filters, normalized metadata lookup, existing matches, favorites/playback. TV/EPG remains open: group-brand prefixes may survive; no broad deletion of channel names. Accepted for integration. [Tested APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Both experimental CI workflows passed.

[Logical catalog entries — planned v0.5.6–v0.5.9](logical-catalog-entries.md)


## Progressive local identity index — revised design

Viewport-prioritized persistent local matching, optional constrained background continuation, grouped paging after browse filters, and opt-in additional detail variants outside soft filters. Hard visibility and source restrictions remain enforced. No catalog-wide external enrichment. Design only; [specification](logical-catalog-entries.md).


## Versioning convention (supersedes proposed nested version numbers)

New functional increments use sequential three-component versions: **0.5.6** (Progressive Media Identity Index), **0.5.7** (Grouped Catalog & Stream Selection), **0.5.8** (Configuration & Resource Management), **0.5.9** (Integration & Acceptance). Continue with 0.5.10, 0.5.11, etc. as needed. Optional maturity suffixes do not encode functional roadmap steps. Intervening application hotfixes consume the next available patch number and shift future targets if necessary. Existing 0.6.0 and later milestones stay unchanged; historical versions and artifacts remain intact. See [versioning policy](versioning.md).
