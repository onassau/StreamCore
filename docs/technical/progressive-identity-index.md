# Progressive Media Identity Index — v0.5.6

[Handbook](../README.md)

> **State now, 29 December 2026:** this page records v0.5.6. The index now covers the whole catalog, uses posters and joins titles in different languages through a proven identity; see [codes 57 to 61](automatic-poster-matching.md). Current state: [What works, and how we know](../what-works.md).

Core v0.5.6, versionCode 27, introduces the Progressive Media Identity Index. Companion 0.1.3-alpha is unchanged. Non-destructive catalog Room migration 8→9 adds logical_media (title-bucket evidence checkpoint), logical_member (multi-member relationships with local logical IDs), pending_identity (persistent priority queue). Singleton entries use their original keys, with no membership row. Indexed candidate discovery across all enabled sources, independent of temporary browse filters, reuses kind/identityTitle and releaseYear. No external requests or extra stream connections. The pure matcher distinguishes provisional exact-title/known-year groups and confirmed groups with matching namespaced approved identity and compatible year. Read existing encrypted remembered matches across all five languages and legacy cache evidence in batches; only keyed tokens, not raw external IDs, are used for persisted relationship derivation. No stored URLs, copies of metadata or artwork. Conflicting or uncertain evidence blocks unsafe provisional grouping. Title buckets exceeding 256 candidates fail closed. No TV/episode grouping.

![Implemented index](../diagrams/progressive-identity-index.svg)

## Runner, lifecycle and evidence

The foreground runner uses actual visible list/grid items (peek, not paging load), plus high-priority detail-open hints. A bounded in-memory inbox and persisted 512-entry queue deduplicate requests, process at most eight title buckets per batch and yield between batches. Catalog gate serializes writes against sync; activity RESUMED, no playback/import/busy state, and a local opt-out toggle control execution. Paused/closed app does not continue indexing in this version. Accepted persisted queue resumes on next foreground run. Catalog generation or source changes clear session deduplication and prune missing rows; metadata changes invalidate session deduplication. Revisited buckets compare current evidence; unchanged generations do not require new relationship writes. Commit rechecks catalog evidence. validatedMembers rechecks current catalog and metadata snapshot before any future use. Cross-database changes can leave stale stored checkpoints until revalidation; these are not consumed by current UI. No automatic global reindex or cross-title alias reconciliation in this increment. Same normalized title is required even for confirmed groups, so different translated titles remain separate until later reconciliation. Independent logical identity and existing filters are preserved. Initial hard row caps: 100k checkpoints and 100k members; 512 queue entries; 256 candidates per title. No measured 50 MiB budget enforcement yet. Grouped SQL paging, stream counts/selection outside browse filters, cross-title reconciliation, full settings/byte-budget/WorkManager and cache refresh policy remain later work.

## Tests and verification

Added pure matcher fixtures (years, namespaces, conflicting approvals and no transitive bridge); Android tests for persisted queue/reopen, unchanged reimport, conflicting multilingual approvals, metadata TTL independence, disabled/removed source revalidation, oversized buckets and queue cap. Existing 100k catalog regression now processes 65 title buckets, checks raw count and allocated SQLite page delta (coarse regression bound 4 MiB, not total index benchmark). Migration fixture now upgrades schema 1→9 and checks preexisting catalog/favorites/EPG. Strict three-component version policy in early CI, with exact legacy exceptions for 0.5.5.4.1-alpha and 0.5.5.3-titleexp.1. All tests are submitted, not yet reported green. Physical p95 latency, frame jank, battery, fully populated index storage and cross-filter behavior remain acceptance gates.

Verified parent a706561 (Core 0.5.5.4.1-alpha, code 26): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49656714205) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49656714178) passed. [Previous Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16935118991), [companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16934048760). Combined physical UAT remains open.

## Roadmap

0.5.7 Grouped Catalog & Stream Selection; 0.5.8 Configuration & Resource Management (including storage/cache policy review); 0.5.9 Integration & Acceptance. Subsequent application fixes consume the next available patch version. No official release authorized.


Implementation hardening before first accepted APK: encrypted remembered identities are read in batches of up to 128 keys; legacy cache BLOBs (which may contain artwork) are read in chunks of at most eight and reduced immediately to compact keyed evidence. No legacy payloads are accumulated across chunks. All evidence is still read within a coherent metadata transaction. This is the same unaccepted v0.5.6/versionCode 27 implementation; CI restarts on the hardened revision.

## 0.5.7 consumer

Room schema 9→10 adds logical_publication (ephemeral validation lease) and logical_review (durable pair-level decisions). PMII algorithm 2. A publication is usable in SQL only if its session token, enabled-source scope and active catalog generation stamp match. After process restart or metadata mutation, existing durable relations stay in storage but temporarily render as singleton rows until revalidated. Metadata cache mutations and snapshots share a coroutine mutex; the catalog transaction rechecks active generations. This deliberately conservative invalidation can temporarily increase the displayed count and cause paging refreshes, especially during repeated metadata changes. No per-bucket cross-database revision optimization yet. Worker remains foreground-only and local. No new requests, no new stream probes. Same normalized title bucket required; unknown years stay separate automatically unless verified evidence supports grouping.

[Grouped catalog specification](../history/grouped-catalog.md).
