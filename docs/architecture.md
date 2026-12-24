# StreamCore architecture

**Released version v0.6.7 (build 86).** [User documentation](README.md) · [Release evidence](releases/v0.6.7.md) · [Development architecture](https://github.com/onassau/StreamCore/blob/develop/docs/architecture.md).

![StreamCore, your sources and the optional Companion](diagrams/system-map-v067.svg)

| Part | Owns | Does not do |
| --- | --- | --- |
| StreamCore Core | Sources, encrypted catalog, bundles, matching, library, profiles, playback and every decision | Contact metadata services |
| Metadata Companion (optional) | Your API token, metadata and artwork requests | See stream addresses, provider accounts or viewing history |

Online trailers and synchronization between devices are not part of this release.

Foundations: [Core authority, identity, profiles and capability contracts](core-foundation.md) · [Playback Continuity](playback-continuity.md) · [Priority execution](priority-execution.md) · [v0.5.15 system map](diagrams/system-map-v0515.svg).

## Implementation map

Start in [Core](../app/src/main/java/nl/streamcore/). The accepted build targets Android 10+ (API 29), compiles and targets API 35, and uses the existing package `nl.streamcore`.

| Change area | Entry points and invariants | First regression checks |
| --- | --- | --- |
| Source and import | `Provider`, `M3u`, `CatalogWorker`, `CatalogEngine`, `Store`, `CatalogCrypto`. Keep sensitive fields encrypted, batch imports and switch active generations only on success. Never probe playback to test an account. | CatalogIntegrationTest, CatalogMigrationTest, XmltvIntegrationTest |
| Persistence | `CatalogDb` schema 15 holds catalog, guide, visibility, favorites, library, history, change log, reviews and derived identity relations. `MetadataCacheDb` schema 3 separates retained encrypted payloads from remembered matches. Playback observations use backward-compatible encrypted files. Migration 11→12 adds encrypted derived poster evidence; original physical records and reviews remain. | CatalogMigrationTest, MetadataFoundationTest, ResourceManagementDeviceTest |
| Identity | `ProgressiveIdentityDb`, `ProgressiveIdentityIndex`, `ProgressiveIdentityRunner` and `IdentityPublication`. Invalidate the affected title bucket before changing evidence. Unknown locators or a full clear invalidate the session. | ProgressiveIdentityIndexTest, GroupedCatalogTest, MatchReviewTest |
| Browsing | `CatalogBrowseScope`, `GroupingPresentation`, `SeamlessCatalog`, `CatalogGrid` and `MediaDetailsDialog`. Preserve stable keys and pixel offset. Revalidate physical visibility and generation for each chosen stream. | CatalogReturnAnchorTest, SeamlessCatalogTest, SeamlessCatalogDeviceTest, CatalogLayoutUiTest |
| Metadata | `MetadataServiceClient`, `IntelligentMatching`, `RememberedMetadataMatch` and `VisibleCardEnrichment`. Keep optional service data separate from local grouping decisions. | MetadataContractTest, IntelligentMatchingTest, MetadataHeadlessTest |
| Playback | `CatalogActions` and `StreamResolver` select a physical source. `AdvancedPlayback`, `PlaybackSession`, `StreamTrackSnapshot` and `Store` record bounded observations from that player. | StreamResolverTest, SmartPlaybackDeviceTest, GroupedCatalogTest, PlaybackLogicTest |

[JVM tests](../app/src/test/java/nl/streamcore/) · [Device tests](../app/src/androidTest/java/nl/streamcore/) · [Maintainer guide](../AGENTS.md)

## Optional integration boundary

![Paired service and reply validation](diagrams/headless-ipc.svg)

1. Core runs alone. Names, SDKs, tokens, endpoints, branding and attribution specific to an external metadata provider stay in a separately built [add-on project](../addons/). Never compile one into Core. Review any integration and distribution channel separately.
2. Select a service and authorize the host in the companion once. The host pins the component and signer set. The service verifies caller UID, package and signing identity. Re-pair after signer changes. Revocation and clearing a Core preference are separate actions.
3. [IPC v2](headless-ipc.md) uses an explicit bound Messenger service. Search sends title, kind, year and language. UUIDs correlate bounded responses with a request or session. Opaque handles select details, static artwork and prefetch. Trusted matches can refresh by opaque ID. No playlist, stream URL, account credential or viewing history is sent to the extension. Keep the legacy interactive path compatible.
4. Core presents matches. Prefer a unique high-confidence identity. With no year, rank recent plausible exact matches first and keep older choices available. Three poster workers can prefetch and reuse artwork. Keep ambiguous choices manual. The 2–5 second target is a goal. Playback always requires user action.
5. The seven-day freshness threshold keeps approved stale descriptions and images available during refresh. Deleting a match is explicit. Optional enrichment in all four movie/series layouts waits for 450 ms of stillness, considers up to 12 visible cards and cancels on scroll. No whole-library external lookup. See [resource controls](resource-management.md) and [scoped invalidation](catalog-continuity.md).

## Grouping and selection

Only Seamless projects movies and series when bundling is enabled. Poster matching is optional and local; see [evidence and cross-checks](automatic-poster-matching.md). The [four-mode comparison](diagrams/grouping-modes.svg) records the v0.5.12 experiment. [Stream selection](smart-playback.md) separates identity, playback eligibility and device preferences. PMII uses a soft 50 MiB budget (25/50/100 MiB). Background continuation is off by default and initially requires charging when enabled. Seamless works on a bounded window. A title can recur outside it. Rejecting a match, hiding a source or changing generation takes priority over display stability.

## Historical decisions · initial alpha

The original ADRs below describe the first implementation. Room replaced the early catalog snapshot approach. Distribution now uses the [controlled release process](release-process.md).

## Architecture decisions
- ADR-001: Native Kotlin / Compose / Material 3 with pinned dependencies. Debug APK pipeline first; production signing is out of scope.
- ADR-002: Local-first. Encrypted JSON snapshots rather than Room in the first alpha, with no external backend. Migration to indexed Room/FTS is planned before large catalog production use.
- ADR-003: Xtream account metadata is authoritative only as provider-reported timestamped data; unsupported values remain unknown. No stream probing to discover concurrency limits. A finite known aggregate excludes duplicate credentials on the same base URL.
- ADR-004: Media3 player uses one playback instance at a time; release when leaving player, pause on background. The provider may delay releasing its connection counter.
- ADR-005: HTTPS default; per-source explicit HTTP opt-in. Credentials in queries and paths are considered secrets. API redirects limited to same host/port, no HTTPS downgrade. Media client blocks non-HTTPS requests for HTTPS-only sources. No application request logging. OS/library logging and external media hosts need further security review.
- ADR-006: Direct streams are not opened for validation, preventing accidental connection consumption. Account API requests and playlist/EPG retrieval are separated from playback.
- ADR-007: UI uses simple lists and day-based horizontal programme cards initially. Adaptive tablet/TV layouts, artwork and truly time-aligned EPG grid remain follow-up work.
