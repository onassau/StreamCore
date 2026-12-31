# StreamCore architecture

**Signed release: [v0.8.1 (build 113)](../releases/v0.8.1.md). Development: v0.9.3 (build 167).** [What works, and how we know](../what-works.md) · [User documentation](../README.md) · [All diagrams](../diagrams/README.md).

![StreamCore with the optional Companion, Mesh and Offline Travel Cinema, each with one job](../diagrams/tour/apps.svg)

The same in more detail:

![StreamCore, your sources, your TV and the three optional add-ons](../diagrams/system-map-v092.svg)

| Part | Owns | Does not do |
| --- | --- | --- |
| StreamCore Core | Sources, encrypted catalog, bundles, matching, library, profiles, playback and every decision | Contact metadata services, trailer sources or other devices |
| Metadata Companion (optional) | Your API token, metadata and artwork requests, trailer search and streaming | See stream addresses, provider accounts or viewing history |
| Synced Devices Mesh (optional) | Pairing, encrypted local transport, delivery queue, signatures | Keep a catalog, or decide what Core applies |
| Offline Travel Cinema (optional) | Queue, rules for Wi-Fi and charging, sealed storage of titles | Use the internet, or see an address, account or viewing history |

Core finds add-ons by capability and pins the reviewed signer. Each capability has its own consent. Without add-ons, browsing and playback work unchanged.

## What changed since v0.6.7

| Version | Change | Specification |
| --- | --- | --- |
| v0.9.2 (development) | A film in several collections, and own films in a collection; optional `own` in `series.v1`; catalog schema 20 | [Film series](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#a-film-in-several-collections) |
| v0.9.2 (development) | Shared changes to a film series: the newest state per series as an ordinary Mesh bundle under a key of its own; no new operation in Mesh IPC 1 | [Film series](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#share-your-changes) |
| v0.9.2 (development) | Watching on another device: a question, a reply and a place as ordinary Mesh bundles under a key of their own; no new operation in Mesh IPC 1 | [Watch on another device](watch-on.md) |
| v0.9.0 (development) | TV and guide share one tab and one browse scope; programmes compared with the own catalog; the guide follows a TV sync in the same job; no schema change | [TV guide](tv-guide.md) |
| v0.8.11 (development) | The answer to a wish may hold positions; an older version does not read them, no new operation in Mesh IPC 1 | [On another device](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/another-device.md) |
| v0.8.10 (development) | Titles that get ready by themselves: series that stay three episodes ahead, a suggestion for a trip, and a check of the sound beforehand; all in Core, no new operation in Offline IPC 1 | [A trip that fills itself](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/trips.md#a-trip-that-fills-itself) |
| v0.8.9 (development) | A stored title as a source for Stream to TV: the server of the session reads it in parts through the file that the add-on lends; no new operation in Offline IPC 1 | [On the TV](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/film-night.md) |
| v0.8.8 (development) | Titles made ready on another device: a wish and an answer as ordinary Mesh bundles under a key of their own; no new operation in Mesh IPC 1 or Offline IPC 1 | [On another device](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/another-device.md) |
| v0.8.7 (development) | A trip, a departure check with the real player and a screen for children; all in Core, no new operation in Offline IPC 1 | [Watch without internet](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/trips.md) |
| v0.8.6 (development) | Offline IPC 1: a stream service in a process of its own passes content to an optional add-on; the player reads a sealed title through a file descriptor | [Watch without internet](offline.md) |
| v0.8.5 (development) | Opaque person references in credits; the work of a person as sealed text (metadata cache schema 8), compared with the catalog by the matching of the lists | [Cast and crew](cast-and-crew.md) |
| v0.8.4 (development) | One `MetadataEngine` behind all lookups; ratings of several sources next to the record (metadata cache schema 7); age limit of 150 days | [Ratings and retention](ratings-and-retention.md) |
| v0.8.3 (development) | TV guide on one time axis with a programme page; optional XMLTV fields in the encrypted part of a programme | [TV guide](tv-guide.md) |
| v0.8.2 (development) | One search result per main genre, related titles as full pages, one metadata queue ordered by what is on screen | [Priority](priority-execution.md) · [Discovery](catalog-discovery.md) |
| v0.8.1 | Demo video fetched on request instead of shipped; support note in the settings | [Demo](../guide/demo.md#the-video-is-fetched-on-request) · [Support](core-neutrality-and-support.md) |
| v0.8.0 | Guided first start, help on every control, app language; add-ons paired during the first start | [Help and first start](help-and-first-start.md) · [Language](app-language.md) |
| v0.6.8 | Reversible title rules, clearer details, local poster choice | [Title rules](title-rules-detail.md) |
| v0.6.9 | Provider scope and durable bundle revisions; catalog schema 16 | [Scope and revisions](provider-scope-revision.md) |
| v0.6.10–v0.6.12 | Poster rails by channel and genre, with own mappings | [Discovery](catalog-discovery.md) |
| v0.6.11–v0.6.13 | Generic knowledge capability and single-item pilot | [Capability](../history/knowledge-capability-ipc.md) · [Pilot](../history/real-knowledge-pilot.md) |
| v0.6.14 | Movie bundle sync with protected local decisions; metadata cache schema 4 | [Bundle sync](bundle-knowledge-sync.md) |
| v0.6.15 | Trailers as a temporary content stream from the extension | [Trailers](companion-trailers.md) |
| v0.6.16 | Billboard, full-width artwork and bounded image memory | [Cinematic interface](cinematic-interface.md) |
| v0.6.17 | Settings in groups and pages; no stored value changed | [Settings navigation](settings-navigation.md) |
| v0.7.9 | Demo provider: a fictional Xtream source answered inside the app; no new permission, transport or IPC | [Demo provider](demo-provider.md) |
| v0.7.8 | Film series with progress and story order, generic contract `series.v1`; catalog schema 19 | [Film series](film-series.md) |
| v0.7.10 | Own order per series, suggestions for new films, check interval; optional `revisions` in `series.v1`; no schema change | [Film series](film-series.md) |
| v0.7.0 | Collection engine, generic list contract `lists.v1`, swipe sessions; catalog schema 17, metadata cache schema 6 | [External collections](external-discovery-collections.md) |
| v0.7.1 | Season schedules `episodes.v1`, episode comparison and calendar; catalog schema 18 | [External collections](external-discovery-collections.md) |
| v0.7.2 | Rule-based local suggestions as a collection source; no schema change | [External collections](external-discovery-collections.md) |
| v0.7.3 | Series page with season tabs; one shared player for the swipe pile; swipe settings per profile | [External collections](external-discovery-collections.md) |
| v0.7.4 | Live rooms: Core owns the session, Mesh carries opaque frames; operations 115–118 and event 130; no schema change | [Swiping together](live-swipe.md) |
| v0.7.5 | Stream to a TV over DLNA or FCast; a small server in Core passes on subtitles and, when needed, the stream during a session; no add-on, no schema change | [Streaming to a TV](stream-to-device.md) |
| v0.6.19 | Push of current metadata to paired devices, one-scan token resolver, optional batches | [Knowledge sync](bundle-knowledge-sync.md) |
| v0.6.18 | Rail index read in one query pass; playback redirects under the source policy; full-screen trailer window | [Catalog discovery](catalog-discovery.md#v0618-correction) |

Earlier foundations: [Core authority and capability contracts](core-foundation.md) · [Playback Continuity](playback-continuity.md) · [v0.5.15 system map](../diagrams/system-map-v0515.svg).

## Implementation map

Start in [Core](../../app/src/main/java/nl/streamcore). The accepted build targets Android 10+ (API 29), compiles and targets API 35, and uses the existing package `nl.streamcore`.

| Change area | Entry points and invariants | First regression checks |
| --- | --- | --- |
| Source and import | `Provider`, `M3u`, `CatalogWorker`, `CatalogEngine`, `Store`, `CatalogCrypto`. Keep sensitive fields encrypted, batch imports and switch active generations only on success. Never probe playback to test an account. | CatalogIntegrationTest, CatalogMigrationTest, XmltvIntegrationTest |
| Persistence | `CatalogDb` schema 18 holds season schedules, catalog, guide, visibility, favorites, library, history, change log, reviews, bundle revisions, derived identity relations, collections, external titles with their links, and swipe sessions. `MetadataCacheDb` schema 6 separates retained encrypted payloads from remembered matches and holds the knowledge requests and decisions. Playback observations use backward-compatible encrypted files. Migration 11→12 adds encrypted derived poster evidence; original physical records and reviews remain. | CatalogMigrationTest, MetadataFoundationTest, ResourceManagementDeviceTest |
| Identity | `ProgressiveIdentityDb`, `ProgressiveIdentityIndex`, `ProgressiveIdentityRunner` and `IdentityPublication`. Invalidate the affected title bucket before changing evidence. Unknown locators or a full clear invalidate the session. | ProgressiveIdentityIndexTest, GroupedCatalogTest, MatchReviewTest |
| Browsing | `CatalogRails`, `CinematicBillboard`, `CinematicStage`, `CatalogBrowseScope`, `GroupingPresentation`, `SeamlessCatalog`, `CatalogGrid` and `MediaDetailsDialog`. Preserve stable keys and pixel offset. Revalidate physical visibility and generation for each chosen stream. | CatalogReturnAnchorTest, SeamlessCatalogTest, SeamlessCatalogDeviceTest, CatalogLayoutUiTest |
| Metadata | `MetadataServiceClient`, `IntelligentMatching`, `RememberedMetadataMatch` and `VisibleCardEnrichment`. Keep optional service data separate from local grouping decisions. | MetadataContractTest, IntelligentMatchingTest, MetadataHeadlessTest |
| Settings | `SettingsScreen` (groups, pages, navigator), `SettingsNavigation`. Keep one list of pages; hide device settings from other profiles. | SettingsNavigationTest, CatalogSettingsUiTest |
| Trailers | `TrailerRemote`, `TrailerSettings`, `ipc/ExtrasWire`. Accept only content URIs from the pinned package; never open a trailer source from Core. | TrailerPreferencesTest, TrailerRankingTest |
| Device knowledge | `KnowledgeSync`, `BundleKnowledge`, `BundleWire`, `KnowledgeStorage`. Local confirmations and refusals win; received knowledge is never exported as a confirmation. | BundleKnowledgePolicyTest, KnowledgeWireTest, two-device workflow |
| Playback | `CatalogActions` and `StreamResolver` select a physical source. `AdvancedPlayback`, `PlaybackSession`, `StreamTrackSnapshot` and `Store` record bounded observations from that player. | StreamResolverTest, SmartPlaybackDeviceTest, GroupedCatalogTest, PlaybackLogicTest |

[JVM tests](../../app/src/test/java/nl/streamcore) · [Device tests](../../app/src/androidTest/java/nl/streamcore) · [Maintainer guide](../../AGENTS.md)

## Optional integration boundary

![Paired service and reply validation](../diagrams/headless-ipc.svg)

1. Core runs alone. Names, SDKs, tokens, endpoints, branding and attribution specific to an external metadata provider stay in a separately built [add-on project](../../addons). Never compile one into Core. Review any integration and distribution channel separately.
2. Select a service and authorize the host in the companion once. The host pins the component and signer set. The service verifies caller UID, package and signing identity. Re-pair after signer changes. Revocation and clearing a Core preference are separate actions.
3. [IPC v2](headless-ipc.md) uses an explicit bound Messenger service. Search sends title, kind, year and language. UUIDs correlate bounded responses with a request or session. Opaque handles select details, static artwork and prefetch. Trusted matches can refresh by opaque ID. No playlist, stream URL, account credential or viewing history is sent to the extension. Keep the legacy interactive path compatible.
4. Core presents matches. Prefer a unique high-confidence identity. With no year, rank recent plausible exact matches first and keep older choices available. Three poster workers can prefetch and reuse artwork. Keep ambiguous choices manual. The 2–5 second target is a goal. Playback always requires user action.
5. The seven-day freshness threshold keeps approved stale descriptions and images available during refresh. Deleting a match is explicit. Optional enrichment in all four movie/series layouts waits for 450 ms of stillness, considers up to 12 visible cards and cancels on scroll. No whole-library external lookup. See [resource controls](resource-management.md) and [scoped invalidation](catalog-continuity.md).

## Grouping and selection

Only Seamless projects movies and series when bundling is enabled. Poster matching is optional and local; see [evidence and cross-checks](automatic-poster-matching.md). The [four-mode comparison](../diagrams/grouping-modes.svg) records the v0.5.12 experiment. [Stream selection](smart-playback.md) separates identity, playback eligibility and device preferences. PMII uses a soft 50 MiB budget (25/50/100 MiB). Background continuation is off by default and initially requires charging when enabled. Seamless works on a bounded window. A title can recur outside it. Rejecting a match, hiding a source or changing generation takes priority over display stability.

## Historical decisions · initial alpha

The original ADRs below describe the first implementation. Room replaced the early catalog snapshot approach. Distribution now uses the [controlled release process](../release-process.md).

## Architecture decisions
- ADR-001: Native Kotlin / Compose / Material 3 with pinned dependencies. Debug APK pipeline first; production signing is out of scope.
- ADR-002: Local-first. Encrypted JSON snapshots rather than Room in the first alpha, with no external backend. Migration to indexed Room/FTS is planned before large catalog production use.
- ADR-003: Xtream account metadata is authoritative only as provider-reported timestamped data; unsupported values remain unknown. No stream probing to discover concurrency limits. A finite known aggregate excludes duplicate credentials on the same base URL.
- ADR-004: Media3 player uses one playback instance at a time; release when leaving player, pause on background. The provider may delay releasing its connection counter.
- ADR-005: HTTPS default; per-source explicit HTTP opt-in. Credentials in queries and paths are considered secrets. API redirects limited to same host/port, no HTTPS downgrade. Media client blocks non-HTTPS requests for HTTPS-only sources. No application request logging. OS/library logging and external media hosts need further security review.
- ADR-006: Direct streams are not opened for validation, preventing accidental connection consumption. Account API requests and playlist/EPG retrieval are separated from playback.
- ADR-007: UI uses simple lists and day-based horizontal programme cards initially. Adaptive tablet/TV layouts, artwork and truly time-aligned EPG grid remain follow-up work.
