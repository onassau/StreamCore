# StreamCore — Branch project snapshot: v0.5.8

Branch: `feature/v058-tv-navigation` · versionCode 27 · verified parent a706561. Current increment pending CI.

## Current increment — intelligent matching

Core v0.5.5.3-alpha (versionCode 23), companion v0.1.3-alpha (versionCode 4). Explicit opt-in enables automatic lookup when a Movie/Series detail page opens; fresh cache bypasses network, one automatic session at a time, short in-memory negative cache and rate-limit delay. Exact localized/original title and compatible year/kind outrank recency. Unknown year: newest exact plausible result recommended, older matches remain selectable; only a strong unique candidate is automatic. Known-year miss retries once without year. Core-native choices appear before optional posters; maximum 20 displayed candidates, three parallel poster workers, bounded image events, session-correlated validation. Selection cancels other poster jobs, reuses matching prefetched image when available and fetches selected poster/backdrop concurrently. Validated record is saved without a second approval. A separate encrypted identity table (metadata cache Room migration 1→2, maximum 100,000 entries) survives seven-day payload expiry and 1,000-record payload trimming. Pinned companion/opaque ID refresh avoids repeated selection; changed source year or signer requires manual correction. Legacy cache rows are preserved without inventing trusted signer identity. Remove/clear deletes remembered matches; opening manual editing cancels automatic work for that detail view. A primary play button is added near the top; full playback-first redesign and stream tracks are v0.5.5.4. No catalog-wide lookup, new external Core dependency, or service-specific Core implementation. CI and physical performance pending.

Current bounds and limits: first useful metadata/candidate list target 2–5 seconds, selection budget about 5 seconds; not measured. Selected detail response still waits for bounded image work, so slow networks can exceed target. Poster work is optional; cancellation is best effort. API backoff is service-instance scoped, with additional automatic per-title pause in Core; persistent global backoff across process restarts remains open. Positive paired live and synthetic end-to-end tests, migration-on-device, prefetch reuse/cancellation timing, process death, retention review and full playback UI remain acceptance items.

v0.5.5.2-alpha / companion 0.1.2-alpha source [6c330bf](https://github.com/onassau/StreamCore/commit/6c330bfbf26c56bc908d070852f5c48895ccf89e) passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49612311762) and [integration](https://github.com/onassau/StreamCore/actions/runs/49612311770). Prior verified debug ZIPs: [Core](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) and [companion](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915036608). Physical paired UAT remains open.

![Matching flow](diagrams/intelligent-matching.svg)

## Prior increment — headless IPC v2

Core v0.5.5.2-alpha (versionCode 22) and independent companion v0.1.2-alpha (versionCode 3): implemented Messenger IPC v2, explicit service discovery, remembered component/current signing certificate, one-time host authorization and revocation, readiness/capabilities, search, selected details plus automatic artwork, candidate artwork operation and cancellation. Core owns the search and candidate selection UI. Selecting one candidate saves the validated metadata to the existing encrypted cache without a second approval or separate artwork button. Legacy Activity v1 is an explicitly labeled fallback. The app still requires a user-initiated lookup and manual candidate selection in this increment; automatic detail-open lookup, confident auto-selection, parallel candidate poster prefetch/reuse, durable match identity and the playback-first redesign are subsequent work. CI and device acceptance pending.

v0.5.5.1-alpha source [5c16da9](https://github.com/onassau/StreamCore/commit/5c16da93ff98abba659bb5d303ed52d568ebafdb) passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49607974473) and [integration](https://github.com/onassau/StreamCore/actions/runs/49607974462). [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732). Previous companion 0.1.1-alpha [debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16910559875). These are prior verified artifacts, not the new versions.

![Headless service](diagrams/headless-ipc.svg)

[Protocol specification](headless-ipc.md)

## Prior increment

Core v0.5.5.1-alpha, versionCode 21: shared MediaIdentity parser, recognized Unicode country/language prefixes, terminal year and quality annotations, explicit provider year fields, conflict detection, clean Movies/Series card titles, separate indexed local identity for matching, non-destructive Room 7→8 backfill. Raw titles, stream URLs, IDs and existing cache keys retained. Unmarked terminal numeric titles are preserved unless corroborated by provider release evidence. Existing imports need a source sync to retrieve previously ignored standalone year fields. No headless service or automatic candidate matching yet; companion 0.1.1-alpha unchanged. CI/device validation pending.

[Approved plan and acceptance criteria](seamless-metadata-plan.md)

![Target UX](diagrams/seamless-metadata.svg)

## Earlier functional scope

v0.5.4-alpha (versionCode 20) implements the Core portion of Extended Metadata: cast and crew, production companies, descriptive trailers, related titles and opaque external references, plus explicit metadata refresh and manual title/year match correction. The optional version-1 response extra `extended` accepts at most 32 Ki characters of JSON; bounded lists (cast 30, crew 20, companies 20, related 20, trailers 10, identifiers 10). Invalid optional payloads are omitted without invalidating the base record. Approved data is encrypted in the existing cache; old records remain compatible. External reference values and namespaces remain internal and are never rendered as branded UI or passed to another app.

Related titles trigger an explicit, local search of enabled visible committed catalog rows (100 exact normalized-title candidates maximum); known conflicting years are excluded and unknown years remain visible as unknown. Results are unverified candidates; user selects a local item before existing playback or series navigation. Trailer descriptions contain no URL. A separate generic activity action `nl.streamcore.action.METADATA_TRAILER` is offered after user confirmation and opens the Android chooser with title, year, kind, language and trailer name only. No external service URL, external identifier, IPTV source or credentials are passed. There is not yet a compatible operational trailer handler supplied by this repository. Companion authentication, live lookup, API terms/attribution, and additional providers remain blocked/open. No new dependency or database schema migration. No signing or distribution.

![Extended metadata trust boundaries](diagrams/extended-metadata.svg)

v0.5.3-alpha (versionCode 19) adds persistent, provider-neutral metadata filters for Movies and Series within the existing fine-tune panel. All selected criteria are AND-combined: exact genre (case insensitive), minimum rating, minimum votes, runtime range, original language code, and region-qualified certification. Missing or expired values never satisfy a selected predicate. Reset filters restores defaults without clearing catalog, approved metadata, source visibility or layout.

Filtering is performed before Room paging and result counting. Only approved encrypted cache entries (maximum 1,000) are considered; no external lookup or mass enrichment. Newly saved matches include an encrypted catalog identity and metadata language; old records without this optional locator are resolved against committed catalog identity projections in batches of 512, without decrypting stream URLs or artwork. The locator is validated against the existing cache key. Exact source, media ID, title and release date are checked again in SQL; a single bound token parameter and recursive CTE avoid older SQLite bind-variable limits. Unfiltered catalog behavior remains the default. Cache changes, selected metadata language, active catalog generation changes and expiry trigger recalculation. Invalid/corrupt records are excluded. This is a local approved-cache filter, not an external discovery service. No schema migration or new dependency. Legacy identity scan and large-catalog latency require measurement.

![Local metadata filtering flow](diagrams/metadata-filters.svg)

v0.5.2-alpha (versionCode 18) is an isolated development increment on feature/metadata-v052, descended from v0.5.1-alpha d4a2ac2 and alpha.2 repair efd126f. All ancestor and new quality gates must pass before integration/acceptance.

New: full-screen movie and series details via long press, original one-tap playback and favorites retained. Generic optional genres, runtime, original language, region-qualified classification, overview, backdrop, season and episode information. Only explicit approved cached data is displayed; missing fields remain unknown. Actual local versions are derived from enabled, visible, committed catalog rows and a separately approved matching opaque identity; candidate lookup is deliberately bounded to 100 exact normalized-title matches, not a complete availability index. Local episodes are bounded to 200 rows and kept separate from descriptive external episode information (50 maximum). Direct playback/series navigation uses the existing player and source checks. Optional details JSON (48 Ki characters) and inline backdrop (96 KiB, up to 768×512) are backward compatible with existing version-1 responses, encrypted within the existing cache, and do not require a schema migration. No external metadata requests, service-specific UI or live service activation.

v0.5.1-alpha (versionCode 17) is an isolated development increment on feature/metadata-v051, based on the alpha.2 repair efd126f. Its release and acceptance depend on both the alpha.2 repair and the new revision passing all checks.

User-approved cached metadata now enriches movie and series grid/list cards with title, year, rating, vote count and optional inline static JPEG/PNG poster. Missing values are omitted; original catalog identity, filtering, sorting, favorites and one-tap playback are unchanged. Only composed cards observe an indexed cache key; updates, language changes, reset and expiry are reflected without bulk enrichment. Poster transport is optional and backward-compatible (96 KiB compressed, 512×768 max, no URL or network), with existing encrypted 7-day/1,000-row cache and provider artwork fallback. Live external lookup and add-on credential/attribution review remain incomplete.

The v0.4.3 playback and catalog baseline with v0.4.4 artwork compatibility plus the provider-neutral long-press movie/series metadata dialog, user-selected Activity-result contract, encrypted separate Room metadata cache and explicit match approval. Separate review-only metadata companion project with tested network adapter; live requests, token collection and returned external matches are not enabled in the companion. The Core root build does not depend on that project. The previous alpha preview at e5adfa1 includes the accepted v0.4.4 artwork implementation and regression tests; both workflows passed. New in alpha.2: neutral result headings (no provider label rendered), five local metadata language preferences, confirmed global metadata-only cache reset, source/listing/dependency and debug/optimized APK neutrality smoke checks with negative fixtures. New CI, APK and device acceptance are pending.

## Verification and acceptance

Alpha.2 repair, v0.5.1 and v0.5.2 checks are pending. The completed checks below refer only to the previous verified alpha (e5adfa1).

- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49564953177).
- [x] [Android integration](https://github.com/onassau/StreamCore/actions/runs/49564953160).
- [x] [Verified branch debug artifact](https://github.com/onassau/StreamCore/actions/runs/49564953177/artifacts/16893074668).
- No signed distribution of this branch version.
- Android CI (including release unit tests, lint, optimized unsigned variant and isolated companion compilation/synthetic tests) and Android integration passed on the exact source revision. The download is a Core debug APK, not a signed release or an operational metadata add-on. Physical UAT and signing upgrade remain open.

## Build and install

JDK 17, Gradle 8.9, SDK 35. `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` or `gradle :app:assembleRelease` (unsigned). Android 10+. Do not downgrade or uninstall without preserving data.

## Functional roadmap

Verify v0.5.3 and v0.5.4 independently; v0.6 is next after applicable gates. Finish add-on-local attribution and terms review, encrypted companion credentials, explicit lookup and result selection, end-to-end testing and separate distributable APKs. Obtain actual F-Droid review; no guarantee of zero AntiFeatures.

## DevSecOps and engineering maturity roadmap

![Risk-based CI/CD overview](diagrams/ci-pipeline.svg)

[Visual documentation index](diagrams/README.md) · [CI/CD policy and quality gate matrix](ci-policy.md)


Retain existing quality gates and permanent release signing identity. No credentials in source control. Physical acceptance and issue #1 data-preserving signed upgrade remain open. See [current global project plan](https://github.com/onassau/StreamCore/blob/main/docs/project-plan.md) for all future milestones and engineering targets. [Original detailed planning snapshot (historical)](https://github.com/onassau/StreamCore/blob/7273a791ab9f1309b60b4d24a16610980d8c049b/docs/project-plan.md).

## Technical records

[catalog-management.md](docs/catalog-management.md) · [advanced-player.md](docs/advanced-player.md) · [metadata-extension.md](docs/metadata-extension.md). Earlier architecture and UAT documents are historical records; their original scope is retained.

## Owner roadmap decision (2026-12-15)

v0.8 = voluntary support / Buy me a coffee; advanced Live TV and EPG move to v1.1 (optional extensions where appropriate). See [requirements and acceptance](core-neutrality-and-support.md). No branded provider UI in Core. The new alpha.2 uses neutral result labels; current CI remains pending.

Alpha.2 initial Android CI failed at the Core neutrality check (classes4.dex); integration passed. Correction: exact fingerprints of four independently inspected generic URL validation regex strings, with actual DEX string parsing. No broad name or library exemption. Retry pending.

The initial v0.5.1 Android CI (49572174648) failed Compose ProduceStateDoesNotAssignValue lint; integration passed. Poster previews use explicit remembered state and keyed LaunchedEffect instead. The same correction applies to detail backdrops on the v0.5.2 branch. No lint suppression. New verification pending.

## Verified source evidence (2026-12-15)

- v0.5.0-alpha.2: [source efd126f](https://github.com/onassau/StreamCore/commit/efd126fd58b68b793bcd19167c97f84d02c93280), [Android CI](https://github.com/onassau/StreamCore/actions/runs/49571659445), [integration](https://github.com/onassau/StreamCore/actions/runs/49571659694), [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49571659445/artifacts/16897776037). Both workflows passed (including optimized unsigned Core and isolated companion).
- v0.5.1-alpha: [source 567407d](https://github.com/onassau/StreamCore/commit/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626), [Android CI](https://github.com/onassau/StreamCore/actions/runs/49574220036), [integration](https://github.com/onassau/StreamCore/actions/runs/49574219977), [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49574220036/artifacts/16897818025). Both workflows passed (including optimized unsigned Core and isolated companion).
- v0.5.2-alpha: [source c0c3350](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c), [Android CI](https://github.com/onassau/StreamCore/actions/runs/49574247006), [integration](https://github.com/onassau/StreamCore/actions/runs/49574247002), [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49574247006/artifacts/16897422394). Both workflows passed (including optimized unsigned Core and isolated companion).

All three original quality gates completed successfully. Formal v0.5.1 repair history integrated into latest branch. The prior risk-based CI adoption passed at 00b8221, as did documentation-only checks at 2548904. New v0.5.3 application changes require their own gates. See [CI policy](ci-policy.md). Earlier pending statements above describe historical development states, superseded by this evidence.

## Independent companion acceptance increment

Private companion acceptance candidate 0.1.1-alpha (versionCode 2) adds explicit API search, result selection, selected detail fetch and optional bounded artwork, encrypted installation-local bearer token storage, and a separate debug APK artifact. Core application source and version remain unchanged at 0.5.4-alpha (versionCode 20). No token embedded, no live request from CI, no mass enrichment. Real-device verification pending.

Before live lookup, the owner must import an approved official logo as PNG (unmodified branding/aspect ratio; file local, max 512 KiB), enter their own API Read Access Token, and confirm the applicable API terms permit this private integration, including local caching, artwork handling and transfer/display by the separate host with attribution confined to the add-on. The official attribution file could not be retrieved during implementation, so it is not bundled. If host-side branding is required or rights are unclear, leave the integration disabled. The acknowledgment is not legal proof or provider approval. No public distribution or F-Droid submission is authorized.

![Companion lookup acceptance flow](diagrams/companion-acceptance.svg)

Original v0.5.3 (2c3988a) and v0.5.4 (78f2aa0) Android CI and integration workflows passed. New companion and workflow changes require their own verification. Live UAT remains pending.


## Current playback-first increment

Core v0.5.5.4-alpha (versionCode 25) based directly on regular 0395b0b, not the experimental branch. Companion remains 0.1.3-alpha (versionCode 4). Compact poster/title/score/runtime/genres header, local source selection before optional metadata, and a persistent play/continue/episodes action outside the scroll container. Current stream immediately available if enabled and valid. Indexed exact-title local candidates without mandatory external enrichment; reject conflicting year, kind, or approved identities; explicitly distinguish possible and confirmed variants. No automatic stream switch or merge of watch state. Collapsible overview, facts, artwork, cast, crew, companies, trailers, related titles, episode and technical sections. Metadata edit in overflow; smaller 30dp visible favorite circle with 48dp touch target. Capture observed audio/text languages from existing Media3 playback only, store encrypted local bounded 256-entry cache keyed by source/item/stream URL hash, expire after seven days. Unknown until observed, no speculative language based on provider prefix and no extra stream connections. No database migration or companion changes.

No preflight stream inspection in this increment. Track observations are hints from a previous playback session, not a guarantee of current tracks; no observed tracks does not prove absence. Series track availability is per episode. Resolution and codec details remain in player diagnostics, not the new detail cards. Current selection behavior of grid/list playback is unchanged: long press opens details. Full physical UAT, timing measurements, positive IPC scenarios and actual device track inspection remain open. No signed release or publication.

Regular v0.5.5.3-alpha source 0395b0b passed both workflows. [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711) and [companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16925928445). Separate clean-title experiment source 5e72454 also passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49644176360) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49644176628). [Experimental APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Owner acceptance pending; experiment not merged.

[Specification](playback-first-details.md)

![Playback-first details](diagrams/playback-first-details.svg)

## Repair and acceptance

v0.5.5.4.1-alpha, versionCode 26: repairs Kotlin overload conflict in v0.5.5.4 (trackLanguage already formats display names in PlaybackLogic; normalizeTrackLanguageTag now validates stored track tags). Original failed CI 49647483745 and integration 49647483731. Integrates owner-accepted title experiment with a two-parent merge, preserving playback-first UI and original provider title in Technical information. No database or companion change. Combined CI pending.

Owner acceptance 2026-12-15: Clean Media Titles v0.5.5.3-titleexp.1, commit 5e72454, with companion 0.1.3-alpha. Seven of eight device checks passed: Movies grid/list, Series/episodes, land/group filters, normalized metadata lookup, existing matches, favorites/playback. TV/EPG remains open: group-brand prefixes may survive; no broad deletion of channel names. Accepted for integration. [Tested APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Both experimental CI workflows passed.

[Logical catalog entries — proposed follow-up](logical-catalog-entries.md)


CI repair (workflow only): original v0.5.5.4.1 commit 7b817c2 passed debug compilation, lint, unit tests, Core neutrality, companion and Android integration. Android CI failed at APK naming because the previous version regex allowed at most four numeric components; v0.5.5.4.1-alpha has five. Shared fail-closed version parser now accepts 3–6 numeric components with a safe optional prerelease suffix, checks fixtures and literal Gradle versions before Android jobs, and validates actual APK manifest version for both Core and companion. App versionCode 26 and application code unchanged. New workflow validation pending; no previous failed artifact presented as a verified APK.

## Current progressive index increment

Core v0.5.6, versionCode 27, introduces the Progressive Media Identity Index. Companion 0.1.3-alpha is unchanged. Non-destructive catalog Room migration 8→9 adds logical_media (title-bucket evidence checkpoint), logical_member (multi-member relationships with local logical IDs), pending_identity (persistent priority queue). Singleton entries use their original keys, with no membership row. Indexed candidate discovery across all enabled sources, independent of temporary browse filters, reuses kind/identityTitle and releaseYear. No external requests or extra stream connections. The pure matcher distinguishes provisional exact-title/known-year groups and confirmed groups with matching namespaced approved identity and compatible year. Read existing encrypted remembered matches across all five languages and legacy cache evidence in batches; only keyed tokens, not raw external IDs, are used for persisted relationship derivation. No stored URLs, copies of metadata or artwork. Conflicting or uncertain evidence blocks unsafe provisional grouping. Title buckets exceeding 256 candidates fail closed. No TV/episode grouping.

The foreground runner uses actual visible list/grid items (peek, not paging load), plus high-priority detail-open hints. A bounded in-memory inbox and persisted 512-entry queue deduplicate requests, process at most eight title buckets per batch and yield between batches. Catalog gate serializes writes against sync; activity RESUMED, no playback/import/busy state, and a local opt-out toggle control execution. Paused/closed app does not continue indexing in this version. Accepted persisted queue resumes on next foreground run. Catalog generation or source changes clear session deduplication and prune missing rows; metadata changes invalidate session deduplication. Revisited buckets compare current evidence; unchanged generations do not require new relationship writes. Commit rechecks catalog evidence. validatedMembers rechecks current catalog and metadata snapshot before any future use. Cross-database changes can leave stale stored checkpoints until revalidation; these are not consumed by current UI. No automatic global reindex or cross-title alias reconciliation in this increment. Same normalized title is required even for confirmed groups, so different translated titles remain separate until later reconciliation. Independent logical identity and existing filters are preserved. Initial hard row caps: 100k checkpoints and 100k members; 512 queue entries; 256 candidates per title. No measured 50 MiB budget enforcement yet. Grouped SQL paging, stream counts/selection outside browse filters, cross-title reconciliation, full settings/byte-budget/WorkManager and cache refresh policy remain later work.

Added pure matcher fixtures (years, namespaces, conflicting approvals and no transitive bridge); Android tests for persisted queue/reopen, unchanged reimport, conflicting multilingual approvals, metadata TTL independence, disabled/removed source revalidation, oversized buckets and queue cap. Existing 100k catalog regression now processes 65 title buckets, checks raw count and allocated SQLite page delta (coarse regression bound 4 MiB, not total index benchmark). Migration fixture now upgrades schema 1→9 and checks preexisting catalog/favorites/EPG. Strict three-component version policy in early CI, with exact legacy exceptions for 0.5.5.4.1-alpha and 0.5.5.3-titleexp.1. All tests are submitted, not yet reported green. Physical p95 latency, frame jank, battery, fully populated index storage and cross-filter behavior remain acceptance gates.

[Specification](progressive-identity-index.md)

![Progressive index](diagrams/progressive-identity-index.svg)


## 0.5.7 implementation submitted

Core 0.5.7, versionCode 28. Movies/Series grouped browsing uses a SQL CTE: apply the existing physical browse predicates first, join revalidated logical membership, compute logical count and deterministic representative (minimum encoded physical key), then order and page. Existing raw page/count remain available via a persistent Gebundeld/Losse streams toggle. Cards show eligible variant count; long press opens full details and short tap on multi-version card opens a compact chooser (no automatic external lookup). Single-variant quick play retained; TV and EPG unchanged. Stable logical presentation key is separate from original source/item IDs. Favorites, playback history and episodes remain physical. No copying external metadata or artwork to variants.

Room schema 9→10 adds logical_publication (ephemeral validation lease) and logical_review (durable pair-level decisions). PMII algorithm 2. A publication is usable in SQL only if its session token, enabled-source scope and active catalog generation stamp match. After process restart or metadata mutation, existing durable relations stay in storage but temporarily render as singleton rows until revalidated. Metadata cache mutations and snapshots share a coroutine mutex; the catalog transaction rechecks active generations. This deliberately conservative invalidation can temporarily increase the displayed count and cause paging refreshes, especially during repeated metadata changes. No per-bucket cross-database revision optimization yet. Worker remains foreground-only and local. No new requests, no new stream probes. Same normalized title bucket required; unknown years stay separate automatically unless verified evidence supports grouping.

Full detail screen removes the fixed footer and radio selection. Each stream has its own Play/Resume/Open seasons and episodes button, compact source label below, actual observed track hints and a Match action above Play for alternatives. Optional outside-browse toggle defaults off and persists. Actual browse SQL predicates determine within/outside status, with separately labelled counts. All variants require current managed visibility and enabled source; action reloads the physical row and checks its identity before playback. Match popup compares titles/years/source/groups, offers Confirm, Reject, Cancel and Reset. Decisions use stable keyed member identifiers and keyed evidence fingerprints. Confirmation is USER_CONFIRMED, distinct from externally verified CONFIRMED. Rejections and stale reviews block grouping even through a third member; conflict or changed evidence requires review. Known mismatched years, kind or approved identities cannot be confirmed. Rejected/review-required variants are separately reviewable, not playable as alternatives. Manual decision invalidates and requeues the bucket. No new external request from match review. A decision tied to an old normalized title is not yet surfaced in a different title bucket; cross-title alias reconciliation remains open. Source removal clears its decisions; new source identity requires new evidence.

[Current specification](grouped-catalog.md). CI and physical acceptance pending.

Next: 0.5.8 TV Navigation & Browse UX; 0.5.9 Configuration; 0.5.10 Acceptance.


## v0.5.8 implementation submitted

Core 0.5.8, versionCode 29. Companion 0.1.3-alpha unchanged; catalog Room schema 10 unchanged. TV Menu is independent of List/Grid. It reads eligible country/group hierarchy from the existing managed catalog, intersects a nullable country/category navigation scope with all existing raw page/count predicates, and distinguishes country-only selection from an explicitly empty category. Country expansion, selection and menu anchor/key/offset persist per selected source. The panel closes on right-pane user scroll or Back, not menu scroll or layout updates. The channel list/grid state is retained during width changes. Compact TV rows and adaptive grid improve usability with the 43% panel. Existing group filter and raw IDs remain intact. Invalid selections reconcile to an allowed ancestor or all allowed groups; hard exclusions remain authoritative.

Shared metadataCardText uses a star plus one decimal without /10 on list/grid, compact localized vote counts (0–99 exact, >=100 k, >=999950 m), half-up rounding, no trailing decimal zero. Exact counts and /10 stay in the full header and accessibility label; no storage or sorting changes. The full detail header automatically displays the existing bounded cached landscape backdrop with crop and surface gradient above poster and title/rating. Compact chooser skips backdrop; no cached art uses the existing poster/provider-art fallback. Primary Artwork disclosure removed. Individual stream actions, local reviews and safe navigation insets preserved.

Local opt-in Importdiagnostiek shows a last aggregate worker report, queue delay, gate wait, account/preparation, provider/producer duration (includes channel backpressure), per-kind wall time, normalization/encryption, media insert/transactions, progress count, activation/recordSeen/prune, EPG and committed physical counts/rows per second, DB and WAL bytes, plus a separate latest PMII prune duration. Report stays on-device, no credentials, URLs, titles, telemetry or extra provider requests. Timing stages overlap; they must not be summed. Queue delay monotonic input is meaningful only on the same boot. First-usable-page timing, isolated provider/network split, repeated controlled Android import A/B and actual gate delay measurements remain open. No claim that PMII caused the owner-reported regression.

Executed a synthetic in-memory SQLite microbenchmark locally (100,000 rows, 256-row batches, indexed source/kind/generation, three repetitions per condition). Counting every batch: 391 queries, count-time median 969.5 ms (954.7–1000.7), total median 1238.2 ms (1222.2–1267.8). Counting every eighth batch plus final: 49 queries, count-time median 130.3 ms (120.5–135.9), total median 392.1 ms (366.1–396.9). Script tools/benchmark-import-counts.py reproduces the simplified experiment. This isolates repeated COUNT cost, not Android Room, network, encrypted payloads or device import speed. Changed actual media/EPG progress to exact SQL count on first batch, then every eight batches or 750 ms; final activation/cancel still uses exact SQL count, including duplicate IDs. Removed redundant raw-count observation when browsing ungrouped. No mutex or staging semantics weakened. Full device parity target remains unverified.

Added locale/rounding and progress-cadence unit tests, updated compact metadata contract tests, Android fixtures for country-only and empty-category navigation, SQL count/paging intersection and hard visibility, per-source menu preference reopen, exact duplicate-count/staged generation behavior, Compose independent menu/layout and cached backdrop display in full vs compact mode. Existing 100k+ and grouping regressions retained. Submitted to CI; full Android and physical tests pending. Physical menu scroll/anchor retention, large-font and landscape fit and actual import A/B remain open. Grouping presentation experiment remains planned for 0.5.9.

[Current specification](tv-immersive-diagnostics.md).


## Version branch provenance

Canonical development branch: `feature/v058-tv-navigation`. Exact verified application source: [f047f07](https://github.com/onassau/StreamCore/commit/f047f071fa3f3dc2998543d74709d424179283a1). [Android CI](https://github.com/onassau/StreamCore/actions/runs/49684888562) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49684888556) passed on that revision. [Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49684888562/artifacts/16948825398). Physical acceptance pending. This branch's documentation-only commit does not change application source. New branch CI is tracked separately.
