# StreamCore — v0.5.12

<img src="docs/branding/streamcore-logo.webp" alt="StreamCore logo" width="144">

**Catalog Continuity & Detail UX — development preview — CI passed; physical acceptance pending**

![Android CI: passed](docs/badges/build.svg)
![Integration: passed](docs/badges/integration.svg)
![Branch version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

Branch `feature/v0512-catalog-continuity` · application ID `nl.streamcore` · versionCode 33.

StreamCore is a native local-first Android IPTV player for authorized user-supplied media. No subscription service, bundled media, advertisements or app telemetry. Developed by **oNassau** · [Support](mailto:onassau@vannassau.online) · [MIT License](LICENSE).

## Download

**[v0.5.12 Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50326340195/artifacts/17240987924)** · [Companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/50326340195/artifacts/17240815133)

Development artifact only; sign in to GitHub and extract the APK from the ZIP. A debug APK cannot update an installation signed by the permanent release key.

Full CI passed on exact tested source [`9b4e7e3`](https://github.com/onassau/StreamCore/commit/9b4e7e3ba0010b6e4685f50b79101232cd2ad99d): [Android CI](https://github.com/onassau/StreamCore/actions/runs/50326340195) and [catalog integration](https://github.com/onassau/StreamCore/actions/runs/50326340127) (55 instrumentation tests; successful retry after transient KSP resolution failure). Debug/release-variant and companion builds, unit tests, lint, Core neutrality, source and artifact security gates passed. Physical UAT pending; no signed release or v0.6.0 authorization. Android 10+. Preserve local data; do not uninstall or downgrade blindly.

## Current increment — Progressive Media Identity Index

Core v0.5.6, versionCode 27, introduces the Progressive Media Identity Index. Companion 0.1.3-alpha is unchanged. Non-destructive catalog Room migration 8→9 adds logical_media (title-bucket evidence checkpoint), logical_member (multi-member relationships with local logical IDs), pending_identity (persistent priority queue). Singleton entries use their original keys, with no membership row. Indexed candidate discovery across all enabled sources, independent of temporary browse filters, reuses kind/identityTitle and releaseYear. No external requests or extra stream connections. The pure matcher distinguishes provisional exact-title/known-year groups and confirmed groups with matching namespaced approved identity and compatible year. Read existing encrypted remembered matches across all five languages and legacy cache evidence in batches; only keyed tokens, not raw external IDs, are used for persisted relationship derivation. No stored URLs, copies of metadata or artwork. Conflicting or uncertain evidence blocks unsafe provisional grouping. Title buckets exceeding 256 candidates fail closed. No TV/episode grouping.

The foreground runner uses actual visible list/grid items (peek, not paging load), plus high-priority detail-open hints. A bounded in-memory inbox and persisted 512-entry queue deduplicate requests, process at most eight title buckets per batch and yield between batches. Catalog gate serializes writes against sync; activity RESUMED, no playback/import/busy state, and a local opt-out toggle control execution. Paused/closed app does not continue indexing in this version. Accepted persisted queue resumes on next foreground run. Catalog generation or source changes clear session deduplication and prune missing rows; metadata changes invalidate session deduplication. Revisited buckets compare current evidence; unchanged generations do not require new relationship writes. Commit rechecks catalog evidence. validatedMembers rechecks current catalog and metadata snapshot before any future use. Cross-database changes can leave stale stored checkpoints until revalidation; these are not consumed by current UI. No automatic global reindex or cross-title alias reconciliation in this increment. Same normalized title is required even for confirmed groups, so different translated titles remain separate until later reconciliation. Independent logical identity and existing filters are preserved. Initial hard row caps: 100k checkpoints and 100k members; 512 queue entries; 256 candidates per title. No measured 50 MiB budget enforcement yet. Grouped SQL paging, stream counts/selection outside browse filters, cross-title reconciliation, full settings/byte-budget/WorkManager and cache refresh policy remain later work.

Verified parent a706561 (Core 0.5.5.4.1-alpha, code 26): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49656714205) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49656714178) passed. [Previous Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16935118991), [companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16934048760). Combined physical UAT remains open.

[Specification and tests](docs/progressive-identity-index.md)

![Progressive index](docs/diagrams/progressive-identity-index.svg)

## Historical companion acceptance candidate

Private companion acceptance candidate 0.1.1-alpha (versionCode 2) adds explicit API search, result selection, selected detail fetch and optional bounded artwork, encrypted installation-local bearer token storage, and a separate debug APK artifact. Core application source and version remain unchanged at 0.5.4-alpha (versionCode 20). No token embedded, no live request from CI, no mass enrichment. Real-device verification pending.

Before live lookup, the owner must import an approved official logo as PNG (unmodified branding/aspect ratio; file local, max 512 KiB), enter their own API Read Access Token, and confirm the applicable API terms permit this private integration, including local caching, artwork handling and transfer/display by the separate host with attribution confined to the add-on. The official attribution file could not be retrieved during implementation, so it is not bundled. If host-side branding is required or rights are unclear, leave the integration disabled. The acknowledgment is not legal proof or provider approval. No public distribution or F-Droid submission is authorized.

[Independent add-on setup and acceptance](addons/tmdb/README.md)

![Explicit companion lookup and approval flow](docs/diagrams/companion-acceptance.svg)

## Current increment — playback-first details

Core v0.5.5.4.1-alpha (versionCode 25) based directly on regular 0395b0b, not the experimental branch. Companion remains 0.1.3-alpha (versionCode 4). Compact poster/title/score/runtime/genres header, local source selection before optional metadata, and a persistent play/continue/episodes action outside the scroll container. Current stream immediately available if enabled and valid. Indexed exact-title local candidates without mandatory external enrichment; reject conflicting year, kind, or approved identities; explicitly distinguish possible and confirmed variants. No automatic stream switch or merge of watch state. Collapsible overview, facts, artwork, cast, crew, companies, trailers, related titles, episode and technical sections. Metadata edit in overflow; smaller 30dp visible favorite circle with 48dp touch target. Capture observed audio/text languages from existing Media3 playback only, store encrypted local bounded 256-entry cache keyed by source/item/stream URL hash, expire after seven days. Unknown until observed, no speculative language based on provider prefix and no extra stream connections. No database migration or companion changes.

No preflight stream inspection in this increment. Track observations are hints from a previous playback session, not a guarantee of current tracks; no observed tracks does not prove absence. Series track availability is per episode. Resolution and codec details remain in player diagnostics, not the new detail cards. Current selection behavior of grid/list playback is unchanged: long press opens details. Full physical UAT, timing measurements, positive IPC scenarios and actual device track inspection remain open. No signed release or publication.

Regular v0.5.5.3-alpha source 0395b0b passed both workflows. [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711) and [companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16925928445). Separate clean-title experiment source 5e72454 also passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49644176360) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49644176628). [Experimental APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Owner acceptance pending; experiment not merged.

[Specification](docs/playback-first-details.md)

![Playback-first details](docs/diagrams/playback-first-details.svg)

## Prior increment — intelligent matching

Core v0.5.5.3-alpha (versionCode 23), companion v0.1.3-alpha (versionCode 4). Explicit opt-in enables automatic lookup when a Movie/Series detail page opens; fresh cache bypasses network, one automatic session at a time, short in-memory negative cache and rate-limit delay. Exact localized/original title and compatible year/kind outrank recency. Unknown year: newest exact plausible result recommended, older matches remain selectable; only a strong unique candidate is automatic. Known-year miss retries once without year. Core-native choices appear before optional posters; maximum 20 displayed candidates, three parallel poster workers, bounded image events, session-correlated validation. Selection cancels other poster jobs, reuses matching prefetched image when available and fetches selected poster/backdrop concurrently. Validated record is saved without a second approval. A separate encrypted identity table (metadata cache Room migration 1→2, maximum 100,000 entries) survives seven-day payload expiry and 1,000-record payload trimming. Pinned companion/opaque ID refresh avoids repeated selection; changed source year or signer requires manual correction. Legacy cache rows are preserved without inventing trusted signer identity. Remove/clear deletes remembered matches; opening manual editing cancels automatic work for that detail view. A primary play button is added near the top; full playback-first redesign and stream tracks are v0.5.5.4. No catalog-wide lookup, new external Core dependency, or service-specific Core implementation. CI and physical performance pending.

Current bounds and limits: first useful metadata/candidate list target 2–5 seconds, selection budget about 5 seconds; not measured. Selected detail response still waits for bounded image work, so slow networks can exceed target. Poster work is optional; cancellation is best effort. API backoff is service-instance scoped, with additional automatic per-title pause in Core; persistent global backoff across process restarts remains open. Positive paired live and synthetic end-to-end tests, migration-on-device, prefetch reuse/cancellation timing, process death, retention review and full playback UI remain acceptance items.

v0.5.5.2-alpha / companion 0.1.2-alpha source [6c330bf](https://github.com/onassau/StreamCore/commit/6c330bfbf26c56bc908d070852f5c48895ccf89e) passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49612311762) and [integration](https://github.com/onassau/StreamCore/actions/runs/49612311770). Prior verified debug ZIPs: [Core](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) and [companion](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915036608). Physical paired UAT remains open.

[Matching specification](docs/intelligent-matching.md)

![Matching flow](docs/diagrams/intelligent-matching.svg)

## Prior increment — headless IPC v2

Core v0.5.5.2-alpha (versionCode 22) and independent companion v0.1.2-alpha (versionCode 3): implemented Messenger IPC v2, explicit service discovery, remembered component/current signing certificate, one-time host authorization and revocation, readiness/capabilities, search, selected details plus automatic artwork, candidate artwork operation and cancellation. Core owns the search and candidate selection UI. Selecting one candidate saves the validated metadata to the existing encrypted cache without a second approval or separate artwork button. Legacy Activity v1 is an explicitly labeled fallback. The app still requires a user-initiated lookup and manual candidate selection in this increment; automatic detail-open lookup, confident auto-selection, parallel candidate poster prefetch/reuse, durable match identity and the playback-first redesign are subsequent work. CI and device acceptance pending.

v0.5.5.1-alpha source [5c16da9](https://github.com/onassau/StreamCore/commit/5c16da93ff98abba659bb5d303ed52d568ebafdb) passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49607974473) and [integration](https://github.com/onassau/StreamCore/actions/runs/49607974462). [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732). Previous companion 0.1.1-alpha [debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16910559875). These are prior verified artifacts, not the new versions.

[Protocol specification](docs/headless-ipc.md)

![Headless IPC](docs/diagrams/headless-ipc.svg)

## Prior increment

Core v0.5.5.1-alpha, versionCode 21: shared MediaIdentity parser, recognized Unicode country/language prefixes, terminal year and quality annotations, explicit provider year fields, conflict detection, clean Movies/Series card titles, separate indexed local identity for matching, non-destructive Room 7→8 backfill. Raw titles, stream URLs, IDs and existing cache keys retained. Unmarked terminal numeric titles are preserved unless corroborated by provider release evidence. Existing imports need a source sync to retrieve previously ignored standalone year fields. No headless service or automatic candidate matching yet; companion 0.1.1-alpha unchanged. CI/device validation pending.

[Approved seamless metadata plan](docs/seamless-metadata-plan.md)

![Target UX](docs/diagrams/seamless-metadata.svg)

## Earlier implemented functionality

v0.5.4-alpha (versionCode 20) implements the Core portion of Extended Metadata: cast and crew, production companies, descriptive trailers, related titles and opaque external references, plus explicit metadata refresh and manual title/year match correction. The optional version-1 response extra `extended` accepts at most 32 Ki characters of JSON; bounded lists (cast 30, crew 20, companies 20, related 20, trailers 10, identifiers 10). Invalid optional payloads are omitted without invalidating the base record. Approved data is encrypted in the existing cache; old records remain compatible. External reference values and namespaces remain internal and are never rendered as branded UI or passed to another app.

Related titles trigger an explicit, local search of enabled visible committed catalog rows (100 exact normalized-title candidates maximum); known conflicting years are excluded and unknown years remain visible as unknown. Results are unverified candidates; user selects a local item before existing playback or series navigation. Trailer descriptions contain no URL. A separate generic activity action `nl.streamcore.action.METADATA_TRAILER` is offered after user confirmation and opens the Android chooser with title, year, kind, language and trailer name only. No external service URL, external identifier, IPTV source or credentials are passed. There is not yet a compatible operational trailer handler supplied by this repository. Companion authentication, live lookup, API terms/attribution, and additional providers remain blocked/open. No new dependency or database schema migration. No signing or distribution.

![Extended metadata trust boundaries](docs/diagrams/extended-metadata.svg)

v0.5.3-alpha (versionCode 19) adds persistent, provider-neutral metadata filters for Movies and Series within the existing fine-tune panel. All selected criteria are AND-combined: exact genre (case insensitive), minimum rating, minimum votes, runtime range, original language code, and region-qualified certification. Missing or expired values never satisfy a selected predicate. Reset filters restores defaults without clearing catalog, approved metadata, source visibility or layout.

Filtering is performed before Room paging and result counting. Only approved encrypted cache entries (maximum 1,000) are considered; no external lookup or mass enrichment. Newly saved matches include an encrypted catalog identity and metadata language; old records without this optional locator are resolved against committed catalog identity projections in batches of 512, without decrypting stream URLs or artwork. The locator is validated against the existing cache key. Exact source, media ID, title and release date are checked again in SQL; a single bound token parameter and recursive CTE avoid older SQLite bind-variable limits. Unfiltered catalog behavior remains the default. Cache changes, selected metadata language, active catalog generation changes and expiry trigger recalculation. Invalid/corrupt records are excluded. This is a local approved-cache filter, not an external discovery service. No schema migration or new dependency. Legacy identity scan and large-catalog latency require measurement.

![Local metadata filtering flow](docs/diagrams/metadata-filters.svg)

v0.5.2-alpha (versionCode 18) passed both quality gates at c0c3350. The v0.5.1 repair history is integrated; risk-based CI adoption at 00b8221 and docs-only validation at 2548904 both passed. The new v0.5.3 checks are pending.

New: full-screen movie and series details via long press, original one-tap playback and favorites retained. Generic optional genres, runtime, original language, region-qualified classification, overview, backdrop, season and episode information. Only explicit approved cached data is displayed; missing fields remain unknown. Actual local versions are derived from enabled, visible, committed catalog rows and a separately approved matching opaque identity; candidate lookup is deliberately bounded to 100 exact normalized-title matches, not a complete availability index. Local episodes are bounded to 200 rows and kept separate from descriptive external episode information (50 maximum). Direct playback/series navigation uses the existing player and source checks. Optional details JSON (48 Ki characters) and inline backdrop (96 KiB, up to 768×512) are backward compatible with existing version-1 responses, encrypted within the existing cache, and do not require a schema migration. No external metadata requests, service-specific UI or live service activation.

v0.5.1-alpha (versionCode 17) is an isolated development increment on feature/metadata-v051, based on the alpha.2 repair efd126f. Its release and acceptance depend on both the alpha.2 repair and the new revision passing all checks.

User-approved cached metadata now enriches movie and series grid/list cards with title, year, rating, vote count and optional inline static JPEG/PNG poster. Missing values are omitted; original catalog identity, filtering, sorting, favorites and one-tap playback are unchanged. Only composed cards observe an indexed cache key; updates, language changes, reset and expiry are reflected without bulk enrichment. Poster transport is optional and backward-compatible (96 KiB compressed, 512×768 max, no URL or network), with existing encrypted 7-day/1,000-row cache and provider artwork fallback. Live external lookup and add-on credential/attribution review remain incomplete.

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The previous alpha preview at e5adfa1 includes the accepted v0.4.4 artwork implementation and regression tests; both workflows passed. New in alpha.2: neutral result headings (no provider label rendered), five local metadata language preferences, confirmed global metadata-only cache reset, source/listing/dependency and debug/optimized APK neutrality smoke checks with negative fixtures. New CI, APK and device acceptance are pending.

## Build locally

JDK 17, Gradle 8.9, Android SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Optional add-ons have separate build instructions in their own source directories.

## Documentation

[Visual architecture and CI/CD diagrams](docs/diagrams/README.md) · [Risk-based CI/CD](docs/ci-policy.md)

![StreamCore Core and optional metadata add-on architecture](docs/diagrams/metadata-companion.svg)

[Branch changelog](CHANGELOG.md) · [Branch plan and evidence](docs/project-plan.md) · [catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md) · [Signing](docs/signing.md) · [Store readiness](docs/store-publishing.md).

## Next milestone at this stage

Verify v0.5.3 and v0.5.4; measure filter performance. Next functional milestone: v0.6 Personal Library, subject to outstanding metadata acceptance gates. Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

For the current product release and global roadmap, see [main](https://github.com/onassau/StreamCore/tree/main). This repository is private; the download refers to verified v0.5.10 application source 2baea17; badges refer to v0.5.11.

Owner decisions: [Core neutrality, v0.8 voluntary support and v1.1 advanced TV](docs/core-neutrality-and-support.md).

## Repair and owner acceptance

v0.5.5.4.1-alpha, versionCode 26: repairs Kotlin overload conflict in v0.5.5.4 (trackLanguage already formats display names in PlaybackLogic; normalizeTrackLanguageTag now validates stored track tags). Original failed CI 49647483745 and integration 49647483731. Integrates owner-accepted title experiment with a two-parent merge, preserving playback-first UI and original provider title in Technical information. No database or companion change. Combined CI pending.

Owner acceptance 2026-12-15: Clean Media Titles v0.5.5.3-titleexp.1, commit 5e72454, with companion 0.1.3-alpha. Seven of eight device checks passed: Movies grid/list, Series/episodes, land/group filters, normalized metadata lookup, existing matches, favorites/playback. TV/EPG remains open: group-brand prefixes may survive; no broad deletion of channel names. Accepted for integration. [Tested APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Both experimental CI workflows passed.

[Logical catalog entries plan](docs/logical-catalog-entries.md)

## CI packaging repair

CI repair (workflow only): original v0.5.5.4.1 commit 7b817c2 passed debug compilation, lint, unit tests, Core neutrality, companion and Android integration. Android CI failed at APK naming because the previous version regex allowed at most four numeric components; v0.5.5.4.1-alpha has five. Shared fail-closed version parser now accepts 3–6 numeric components with a safe optional prerelease suffix, checks fixtures and literal Gradle versions before Android jobs, and validates actual APK manifest version for both Core and companion. App versionCode 26 and application code unchanged. New workflow validation pending; no previous failed artifact presented as a verified APK.

## Current grouped catalog increment

Core 0.5.7, versionCode 28. Movies/Series grouped browsing uses a SQL CTE: apply the existing physical browse predicates first, join revalidated logical membership, compute logical count and deterministic representative (minimum encoded physical key), then order and page. Existing raw page/count remain available via a persistent Gebundeld/Losse streams toggle. Cards show eligible variant count; long press opens full details and short tap on multi-version card opens a compact chooser (no automatic external lookup). Single-variant quick play retained; TV and EPG unchanged. Stable logical presentation key is separate from original source/item IDs. Favorites, playback history and episodes remain physical. No copying external metadata or artwork to variants.

Full detail screen removes the fixed footer and radio selection. Each stream has its own Play/Resume/Open seasons and episodes button, compact source label below, actual observed track hints and a Match action above Play for alternatives. Optional outside-browse toggle defaults off and persists. Actual browse SQL predicates determine within/outside status, with separately labelled counts. All variants require current managed visibility and enabled source; action reloads the physical row and checks its identity before playback. Match popup compares titles/years/source/groups, offers Confirm, Reject, Cancel and Reset. Decisions use stable keyed member identifiers and keyed evidence fingerprints. Confirmation is USER_CONFIRMED, distinct from externally verified CONFIRMED. Rejections and stale reviews block grouping even through a third member; conflict or changed evidence requires review. Known mismatched years, kind or approved identities cannot be confirmed. Rejected/review-required variants are separately reviewable, not playable as alternatives. Manual decision invalidates and requeues the bucket. No new external request from match review. A decision tied to an old normalized title is not yet surfaced in a different title bucket; cross-title alias reconciliation remains open. Source removal clears its decisions; new source identity requires new evidence.

Verified parent 24d5ad1, Core 0.5.6 (code 27): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49670747200) and [integration](https://github.com/onassau/StreamCore/actions/runs/49670747198) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335). Companion 0.1.3-alpha unchanged.

[Specification](docs/grouped-catalog.md)

![Grouped catalog](docs/diagrams/grouped-catalog.svg)

## Current TV and import increment

Core 0.5.8, versionCode 29. Companion 0.1.3-alpha unchanged; catalog Room schema 10 unchanged. TV Menu is independent of List/Grid. It reads eligible country/group hierarchy from the existing managed catalog, intersects a nullable country/category navigation scope with all existing raw page/count predicates, and distinguishes country-only selection from an explicitly empty category. Country expansion, selection and menu anchor/key/offset persist per selected source. The panel closes on right-pane user scroll or Back, not menu scroll or layout updates. The channel list/grid state is retained during width changes. Compact TV rows and adaptive grid improve usability with the 43% panel. Existing group filter and raw IDs remain intact. Invalid selections reconcile to an allowed ancestor or all allowed groups; hard exclusions remain authoritative.

Shared metadataCardText uses a star plus one decimal without /10 on list/grid, compact localized vote counts (0–99 exact, >=100 k, >=999950 m), half-up rounding, no trailing decimal zero. Exact counts and /10 stay in the full header and accessibility label; no storage or sorting changes. The full detail header automatically displays the existing bounded cached landscape backdrop with crop and surface gradient above poster and title/rating. Compact chooser skips backdrop; no cached art uses the existing poster/provider-art fallback. Primary Artwork disclosure removed. Individual stream actions, local reviews and safe navigation insets preserved.

Executed a synthetic in-memory SQLite microbenchmark locally (100,000 rows, 256-row batches, indexed source/kind/generation, three repetitions per condition). Counting every batch: 391 queries, count-time median 969.5 ms (954.7–1000.7), total median 1238.2 ms (1222.2–1267.8). Counting every eighth batch plus final: 49 queries, count-time median 130.3 ms (120.5–135.9), total median 392.1 ms (366.1–396.9). Script tools/benchmark-import-counts.py reproduces the simplified experiment. This isolates repeated COUNT cost, not Android Room, network, encrypted payloads or device import speed. Changed actual media/EPG progress to exact SQL count on first batch, then every eight batches or 750 ms; final activation/cancel still uses exact SQL count, including duplicate IDs. Removed redundant raw-count observation when browsing ungrouped. No mutex or staging semantics weakened. Full device parity target remains unverified.

Verified parent 27aa496 (Core 0.5.7, code 28): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49677454396) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49677454346) passed. [Previous debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909). Physical UAT pending.

[Specification](docs/tv-immersive-diagnostics.md)

![TV and import diagnostics](docs/diagrams/tv-immersive-diagnostics.svg)


## Current increment

Core 0.5.9, versionCode 30, feature/v059-resource-management. Companion 0.1.3-alpha unchanged. Non-destructive catalog Room migration 10→11 adds logical_publication.publishedAt, a monotonic timestamp valid only in the current publication session. Metadata Room schema unchanged. Existing physical IDs, filters, favorites, playback/episodes and reviews preserved.

Settings > Catalogus & resources > Experimenteel: Live SQL (default), Live UI, Uitgesteld. Raw/grouped toggle independent. Live SQL retains filter-first SQL grouping/count/paging. Live UI uses normal physical paging, projects only the loaded bounded window through currently validated logical memberships, keeps first physical representative in current window order, and requests normal paging access for visible projected cards; no title-only grouping or global in-memory list. The total on the header is physical, the displayed loaded card count is explicitly partial. The projection falls back to singletons while evidence is unavailable, including unusually large source/key sets. Deferred freezes a publication cutoff for the browse query/session, excludes later positive publications, and offers a local apply/refresh button with pending bucket count. New browse queries/reopen apply current published links. Current source scope, catalog generation, evidence session and physical visibility remain authoritative; rejecting a match or metadata/source invalidation can split entries even in Deferred. Session-wide conservative invalidation can temporarily remove other previously published groups; no claim of frozen UI under safety changes. Scroll anchor relies on stable keys and existing Lazy state; exact cross-group anchoring and comparative latency/jank remain physical acceptance tasks. Compact/full stream chooser, outside-filter opt-in and direct physical actions preserved. Quick play rechecks current managed visibility and identity.

PMII budget options 25/50/100 MiB, default 50. Estimate based on UTF-8 field lengths plus index/row overhead allowance; sample once per active batch interval (at most every 2s or changed epoch/budget), charge new growth conservatively between samples. Stop new checkpoint/member expansion when budget would be exceeded, do not erase existing relationships or reviews. Existing validation/explicit reviews can still update; soft cap, not exact allocation guarantee. Statistics on demand: examined rows in checkpoints (not unique lifetime total), title buckets, related physical members, logical groups, pending queue, confidence counts, review and publication record counts (including old sessions), estimated index, actual whole catalog file and WAL size; optional dbstat actual index page measurement when supported. No database VACUUM on the UI path. Reset clears only derived checkpoints/members/publications/queue and rotates safety session; retains all manual decisions, metadata, physical rows and history. SQLite may reuse freed pages without shrinking file. Existing hard caps remain 100k checkpoints/members/reviews, 512 pending, 256 candidates/title.

Optional background continuation defaults off, charging-only defaults on. A unique WorkManager periodic local job (15-minute minimum scheduling interval, OS best effort) processes up to eight already persisted pending buckets per execution; battery/storage-not-low and optional charging constraints. No full catalog sweep, no new network requests, no foreground service or wake lock added. It skips while app foreground, playback/busy, queued/running catalog import or mutex unavailable, checks preferences and foreground state between buckets. Foreground runner remains existing lifecycle-scoped path. Disabling matching or continuation cancels unique background work. In-memory hints not yet committed are not guaranteed to survive process termination. Android force-stop and scheduling restrictions apply. A bucket already processing may finish before yielding; latency and battery measurements pending.

Seven-day TTL is freshness only. Retained encrypted descriptive data, poster/backdrop, ratings and votes remain visible while stale; full details label last-known metadata. Metadata filters use retained last-known approved values, disclosed in UI. Automatic detail lookup refreshes a stale record only via previously trusted remembered exact identity, when existing automatic lookup is enabled. No grid/background refresh, no new service/provider dependency. Existing service validates provider/opaque ID/kind/year and trust; retained art from same match reused when refresh omits it. Legacy payload without durable trusted match requires manual refresh. Failed/cancelled lookup leaves old cache visible; compare-and-set protects newer user changes or removal during request. Evict oldest saved payloads on write at existing 1000-row cap and 100 MiB encrypted payload soft storage limit (not physical SQLite file size), independently of approvals; remembered identities are not silently trimmed at the existing 100k cap (new approval rejected at limit). No age-only deletion by normal save or visual expiry. Explicit metadata deletion still removes match; old payloads already deleted by previous releases cannot be recovered. Freshness duration fixed 7d in this increment, not a new polling schedule.

Verified application baseline f047f07 (Core 0.5.8, code 29): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49684888562) and [integration](https://github.com/onassau/StreamCore/actions/runs/49684888556) passed. [Previous debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49684888562/artifacts/16948825398). Canonical v0.5.8 documentation parent a5da1088 contains identical application source. Owner authorized continuation; physical UAT remains separate.

[Implementation and tests](docs/resource-management.md)

![Resource management](docs/diagrams/resource-management.svg)

## v0.5.9 verification — 2026-12-16

Initial source da659d1 failed Android CI and integration. [Repair 4902ca8](https://github.com/onassau/StreamCore/commit/4902ca8b7b76f993686e7956e79a6934e6d68fc4) adds the missing `Int` return type to Room DAO `matchCount()`; no tests or gates removed. [Android CI](https://github.com/onassau/StreamCore/actions/runs/49690570829) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49690570324) passed on the exact repaired application source. Debug build, lint, unit tests, compiled device tests, emulator integration, Core neutrality, companion validation and APK naming passed. Non-debug release validation was skipped by the risk-based workflow. [Core v0.5.9 debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16950822095) · [Companion 0.1.3-alpha debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16949174950). Physical UAT and release signing/upgrade remain open. No v0.5.10 work authorized. This documentation-only update does not modify the tested application source.

## v0.5.10 — Integration & Acceptance (in progress)

Owner authorized parallel development on 2026-12-16 while v0.5.9 physical UAT remains pending. Core 0.5.10, versionCode 31; companion unchanged. Baseline: verified application 4902ca8, documentation parent d11bdf1. All three presentation strategies remain selectable until measured results and owner decision. Added comparable synthetic catalog first-page/count timings on the existing 100,002-row fixture, plus loaded-window boundary regressions. No schema or runtime grouping behavior changes in this increment. Full CI passed; real-device measurements and owner decision pending. [Acceptance protocol](docs/integration-acceptance.md).

## Verified v0.5.10 evidence — 2026-12-16

Exact tested application source [2baea17](https://github.com/onassau/StreamCore/commit/2baea17cc13d4f6aeaa24eebee64c7aa9d0cd0dc): [Android CI #132](https://github.com/onassau/StreamCore/actions/runs/49726599719) and [Catalog Android integration #85](https://github.com/onassau/StreamCore/actions/runs/49726599585) passed. All applicable gates, including the optimized unsigned non-debug variant, passed. All 52 Android instrumentation tests passed. No source repair, removed tests, or disabled gates. [Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16966728636) · [unchanged companion debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16967015191) · [integration reports and logcat](https://github.com/onassau/StreamCore/actions/runs/49726599585/artifacts/16967032059). Physical UAT and signing remain separate. This documentation commit does not alter tested application or test source.

## v0.5.11 — Seamless Catalog Experience (development)

Owner device feedback: 59,053 physical movie streams; Live SQL and Deferred repeatedly replace visible cards with loading UI, Live UI stays visible but counts physical rows and partial cards. This is a release-blocking UX defect. Owner requests a fourth selectable strategy, no removal of the earlier three. Seamless uses physical paging independent of PMII, targeted validated relation projection with filter-respecting full eligible variant counts for loaded title buckets, physical representative keys and idle anchor repair, nonblocking refresh content, separate lifecycle-scoped provisional title-count snapshot, and moves raw/grouped control to resource settings when selected. The other modes, default and companion remain unchanged. No database migration or new dependencies. Full global deduplication beyond the bounded paging window and physical scroll/refresh acceptance remain open. PMII benchmark timer isolated. CI pending. [Specification](docs/seamless-catalog.md).

## v0.5.12 — Catalog Continuity & Detail UX

Owner UAT v0.5.11: Seamless continuous browsing, live deduplication, scroll and lazy artwork accepted for continuation; metadata fetch revoked unrelated relations, return anchor, detail bottom spacing, large stream cards, review context and density count inconsistency need repair. CI for application e2d1de2 passed ([Android](https://github.com/onassau/StreamCore/actions/runs/49946600308), [integration](https://github.com/onassau/StreamCore/actions/runs/49946600226)). All four modes retained. New increment scopes metadata evidence invalidation to exact active title bucket, retains fail-closed global fallback for unknown locators/legacy eviction/clear, scopes local review, adds return anchor restoration, normalizes display-only preferences out of query keys, compacts stream cards, adds original provider poster/title comparison with optional approved metadata reference, adds bottom breathing space and expanded single-column large grid with synopsis. When merging loaded cards prefer greatest visible fraction, then closest to viewport center, then first physical position. Retain winner for unchanged membership; no reorder on scroll alone. Optional visible-large-card enrichment is off by default, foreground, stationary viewport, one request at a time, known year and unambiguous or trusted remembered match only. Full CI passed on exact tested source [`9b4e7e3`](https://github.com/onassau/StreamCore/commit/9b4e7e3ba0010b6e4685f50b79101232cd2ad99d): [Android CI](https://github.com/onassau/StreamCore/actions/runs/50326340195) and [catalog integration](https://github.com/onassau/StreamCore/actions/runs/50326340127) (55 instrumentation tests; successful retry after transient KSP resolution failure). Debug/release-variant and companion builds, unit tests, lint, Core neutrality, source and artifact security gates passed. Physical UAT pending; no signed release or v0.6.0 authorization. [Specification](docs/catalog-continuity.md).

### Continuous security

Maintained CI workflows include checksum-pinned secret scanning and artifact checks before upload, with incremental log surveillance on the default branch. See [security policy](SECURITY.md) and [continuous security gates](docs/continuous-security.md). Rollout validation is pending; historical artifacts and application acceptance status are unchanged.
