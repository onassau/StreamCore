# Logical catalog entries — progressive local identity index (planned 0.5.6–0.5.9)

Owner feedback 2026-12-15: deduplicate Movies/Series progressively as the user browses; remember relations persistently; optionally expose additional stream variants outside browse country filters in the detail view. Long press opens full metadata details. The earlier v0.5.5.4 implementation finds local alternatives on detail open but does not collapse list/grid. This revision is a design, not an implemented feature.

![Progressive local identity index](diagrams/logical-catalog-entries.svg)

## Identity and storage

Reuse the existing catalog (kind, identityTitle) index, releaseYear, MediaIdentity/RegionClassifier, and encrypted remembered metadata identities. Do not duplicate the title parser, copy metadata or artwork, store URLs in the index, or modify physical rows. Keep original source/item IDs, favorites, watch positions, season/episode mappings and provider generation semantics.

Proposed Room tables: logical_media (stable local ID, kind, normalized identity, compatible year, confidence, algorithm version); logical_member (source/item key, logical ID, evidence revision, last validated catalog generation); pending_identity (deduplicated key, priority and checkpoint). Use compact surrogate keys and indexed joins, not all pairwise relations. External opaque identities must stay protected under the existing metadata encryption policy; no raw external ID in a new plaintext index. Unprocessed entries retain singleton fallback keys. Never infer equivalence from similar poster or title alone.

Verified equivalence: identical approved, namespaced opaque metadata identity and compatible kind/year. Provisional grouping: exact normalized title and equal known year, with no incompatible approved identities or conflicting evidence anywhere in that group. Unknown year remains separate unless a confirmed identity supports grouping. Do not propagate confidence transitively through unknown members. Conflict splits or suspends grouping, without touching physical stream state. Reuse shared metadata only for confirmed equivalents. No automatic changes to approved matches.

## Progressive execution

Use the visible viewport (not every composed or prefetched card) to offer deduplicated keys to a bounded application-scoped coroutine queue; prioritize opened details, visible rows, then nearby rows. Query the existing index for candidates across active catalog generations and enabled sources regardless of current soft browse filters. Batch local work, checkpoint commits, coalesce invalidations and yield during sync/playback or resource pressure. Avoid per-row network requests, database N+1 scans, or a hot busy loop. Keep the queue bounded, e.g. 512 pending keys, with visible work prioritized. Initial tuning: batches of 64–256 keys, one writer, measured before expanding.

Optional WorkManager continuation for already queued keys or incremental local catalog sweep when the app is not visible, with battery/storage-not-low constraints and optional charging-only mode. Unique work, idempotent batches, resumable checkpoints. Android scheduling is best effort, not a nonstop service. No persistent foreground service or wake lock merely for indexing. No new external metadata requests, artwork downloads, or stream probes triggered by scrolling or indexing. Existing explicitly enabled detail lookup remains separate. Core remains provider-neutral and offline-capable.

Persist membership until evidence changes; no seven-day expiry for the relationship itself. Reconcile source sync generation, row deletion, title/year edits, approved match changes, source removal, parser version updates and reset. Revalidate at read/selection and transaction commit to prevent stale or wrong links. A sync with unchanged identity should not force full rebuild. Retain source/item keys only for active membership, invalidate changed groups; delete orphaned rows. Separate index reset from metadata reset, with dependent evidence invalidation.

## Filter scopes and presentation

1. Browse predicates apply to physical rows before SQL grouping/count/paging. An entry appears only if at least one member matches current filters. Do not use distinctBy on loaded pages. Choose deterministic eligible representative and stable paging key, coalesce changes to avoid scroll jumps, preserve raw count separately.
2. Detail membership may include variants outside temporary country/group/source selection when an explicit user option is enabled. Show eligible count plus separately labelled extra count (e.g. 2 within filters + 2 outside). Include only compatible active members from enabled, authorized sources. Never bypass explicit provider visibility rules, disabled/removed sources, access restrictions, or user-hidden items. Outside-filter variants require explicit selection; never autoplay them. Detail lookup can resolve current entry immediately from existing index while worker catches up.
3. Grouped cards: title/year, variant count. Long press remains full details/metadata; short tap on multi-version card opens a compact stream/series chooser; single eligible variant retains quick play. Settings allow raw stream view. Favorite/history remain physical until personal-library design in v0.6. Series opens chosen provider season navigation; no automatic episode merges. TV/EPG excluded from VOD grouping.

## Proposed settings and resource budgets

Independent toggles: progressive local matching (on after validation), grouped catalog display (on after validation), include outside browse filters in details (off until opted in), continue local indexing while app closed (off by default; optional charging-only), reset/rebuild index. Disabling matching stops queued/background work but retains existing index unless explicitly cleared; raw view always available.

Initial disk estimate only: roughly 100–300 bytes per physical member including amortized indexes/group overhead (10–30 MB per 100k members; actual SQLite pages, WAL and source-key lengths may increase this). Target <=50 MiB additional steady-state DB size at 100k VOD rows, configurable 25/50/100 MiB soft budget with measured file sizes, checkpointed WAL and reclaim plan. At budget pause expansion rather than silently erase confirmed relations; reset/cleanup available. No duplicate artwork or synopsis. Measure actual overhead; never claim an estimate is a benchmark.

## Acceptance

- 100k synthetic catalog; viewport enqueue nonblocking, no frame/network stall; compare p95 page latency and frame jank against baseline, target <=10% p95 regression, no extra external requests.
- Same title/year NL and MULTI group; same title different year, unknown-year unresolved, conflicting confirmed IDs or kind remain separate. Verify grouping stability across pages, sort and all filters, deterministic count, scroll anchor, restart, source sync and invalidation.
- Two visible and two soft-filtered variants show 2+2 when enabled, never expose hard-hidden/disabled/removed sources, explicit selection only. Long press opens full metadata; single tap multi-version chooser; raw mode reversible.
- Interrupted runner resumes idempotently; bounded queue, storage budget, cancellation, no extra network or playback connections; battery and sync/playback yield. Device timing/storage/energy measurement before declaring acceptance. All existing IPC, neutrality and catalog regression gates retained.
- Stage after repair CI: (a) persistent local relation index and worker, (b) SQL grouped paging/count and detail scopes, (c) settings, UI and 100k regression/UAT. No implementation or release in this design revision.


## Versioning convention (supersedes proposed nested version numbers)

New functional increments use sequential three-component versions: **0.5.6** (Progressive Media Identity Index), **0.5.7** (Grouped Catalog & Stream Selection), **0.5.8** (Configuration & Resource Management), **0.5.9** (Integration & Acceptance). Continue with 0.5.10, 0.5.11, etc. as needed. Optional maturity suffixes do not encode functional roadmap steps. Intervening application hotfixes consume the next available patch number and shift future targets if necessary. Existing 0.6.0 and later milestones stay unchanged; historical versions and artifacts remain intact. See [versioning policy](versioning.md).

## v0.5.6 implementation status

Core v0.5.6, versionCode 27, introduces the Progressive Media Identity Index. Companion 0.1.3-alpha is unchanged. Non-destructive catalog Room migration 8→9 adds logical_media (title-bucket evidence checkpoint), logical_member (multi-member relationships with local logical IDs), pending_identity (persistent priority queue). Singleton entries use their original keys, with no membership row. Indexed candidate discovery across all enabled sources, independent of temporary browse filters, reuses kind/identityTitle and releaseYear. No external requests or extra stream connections. The pure matcher distinguishes provisional exact-title/known-year groups and confirmed groups with matching namespaced approved identity and compatible year. Read existing encrypted remembered matches across all five languages and legacy cache evidence in batches; only keyed tokens, not raw external IDs, are used for persisted relationship derivation. No stored URLs, copies of metadata or artwork. Conflicting or uncertain evidence blocks unsafe provisional grouping. Title buckets exceeding 256 candidates fail closed. No TV/episode grouping.

The foreground runner uses actual visible list/grid items (peek, not paging load), plus high-priority detail-open hints. A bounded in-memory inbox and persisted 512-entry queue deduplicate requests, process at most eight title buckets per batch and yield between batches. Catalog gate serializes writes against sync; activity RESUMED, no playback/import/busy state, and a local opt-out toggle control execution. Paused/closed app does not continue indexing in this version. Accepted persisted queue resumes on next foreground run. Catalog generation or source changes clear session deduplication and prune missing rows; metadata changes invalidate session deduplication. Revisited buckets compare current evidence; unchanged generations do not require new relationship writes. Commit rechecks catalog evidence. validatedMembers rechecks current catalog and metadata snapshot before any future use. Cross-database changes can leave stale stored checkpoints until revalidation; these are not consumed by current UI. No automatic global reindex or cross-title alias reconciliation in this increment. Same normalized title is required even for confirmed groups, so different translated titles remain separate until later reconciliation. Independent logical identity and existing filters are preserved. Initial hard row caps: 100k checkpoints and 100k members; 512 queue entries; 256 candidates per title. No measured 50 MiB budget enforcement yet. Grouped SQL paging, stream counts/selection outside browse filters, cross-title reconciliation, full settings/byte-budget/WorkManager and cache refresh policy remain later work.

[Actual implementation and tests](progressive-identity-index.md). The design diagram above remains the full target, not a claim that subsequent increments are implemented.


Implementation hardening before first accepted APK: encrypted remembered identities are read in batches of up to 128 keys; legacy cache BLOBs (which may contain artwork) are read in chunks of at most eight and reduced immediately to compact keyed evidence. No legacy payloads are accumulated across chunks. All evidence is still read within a coherent metadata transaction. This is the same unaccepted v0.5.6/versionCode 27 implementation; CI restarts on the hardened revision.


## Revised upcoming increments — owner UX feedback 2026-12-16

| Version | Scope |
| --- | --- |
| 0.5.7 | Grouped Catalog & Stream Selection; per-stream play/resume/episode actions; persistent local match confirm/reject review |
| 0.5.8 | TV Navigation & Browse UX: independent compact country/group menu, single selection, right-scroll dismissal and persisted state |
| 0.5.9 | Configuration & Resource Management (shifted from 0.5.8) |
| 0.5.10 | Integration & Acceptance (shifted from 0.5.9) |
| 0.6.0 | Personal Library & Watch History (unchanged) |

This schedule supersedes earlier planned 0.5.8/0.5.9 assignments; historical versions and artifacts are unchanged. Implementation and acceptance pending. See [TV and stream-card design](tv-and-stream-ux.md).

For 0.5.7, incorporate persisted local review outcomes into grouping before enabling grouped browsing. Rejection cannot be bypassed transitively; user-confirmed equivalence is distinct from verified external identity. No external lookup from the worker or from local confirmation.


## 0.5.7 implementation submitted

Core 0.5.7, versionCode 28. Movies/Series grouped browsing uses a SQL CTE: apply the existing physical browse predicates first, join revalidated logical membership, compute logical count and deterministic representative (minimum encoded physical key), then order and page. Existing raw page/count remain available via a persistent Gebundeld/Losse streams toggle. Cards show eligible variant count; long press opens full details and short tap on multi-version card opens a compact chooser (no automatic external lookup). Single-variant quick play retained; TV and EPG unchanged. Stable logical presentation key is separate from original source/item IDs. Favorites, playback history and episodes remain physical. No copying external metadata or artwork to variants.

Room schema 9→10 adds logical_publication (ephemeral validation lease) and logical_review (durable pair-level decisions). PMII algorithm 2. A publication is usable in SQL only if its session token, enabled-source scope and active catalog generation stamp match. After process restart or metadata mutation, existing durable relations stay in storage but temporarily render as singleton rows until revalidated. Metadata cache mutations and snapshots share a coroutine mutex; the catalog transaction rechecks active generations. This deliberately conservative invalidation can temporarily increase the displayed count and cause paging refreshes, especially during repeated metadata changes. No per-bucket cross-database revision optimization yet. Worker remains foreground-only and local. No new requests, no new stream probes. Same normalized title bucket required; unknown years stay separate automatically unless verified evidence supports grouping.

Full detail screen removes the fixed footer and radio selection. Each stream has its own Play/Resume/Open seasons and episodes button, compact source label below, actual observed track hints and a Match action above Play for alternatives. Optional outside-browse toggle defaults off and persists. Actual browse SQL predicates determine within/outside status, with separately labelled counts. All variants require current managed visibility and enabled source; action reloads the physical row and checks its identity before playback. Match popup compares titles/years/source/groups, offers Confirm, Reject, Cancel and Reset. Decisions use stable keyed member identifiers and keyed evidence fingerprints. Confirmation is USER_CONFIRMED, distinct from externally verified CONFIRMED. Rejections and stale reviews block grouping even through a third member; conflict or changed evidence requires review. Known mismatched years, kind or approved identities cannot be confirmed. Rejected/review-required variants are separately reviewable, not playable as alternatives. Manual decision invalidates and requeues the bucket. No new external request from match review. A decision tied to an old normalized title is not yet surfaced in a different title bucket; cross-title alias reconciliation remains open. Source removal clears its decisions; new source identity requires new evidence.

[Current specification](grouped-catalog.md). CI and physical acceptance pending.
