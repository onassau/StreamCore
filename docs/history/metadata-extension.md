# Metadata extension architecture — v0.5.0

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

> Historical foundation and subsequent increments. For v0.5.12 start with the [architecture](../technical/architecture.md), [bound service protocol](../technical/headless-ipc.md) and [current cache policy](../technical/resource-management.md).

Decision: keep StreamCore Core (nl.streamcore) fully functional without extensions. Core must contain no service-specific names, branding, endpoints, credentials, SDKs, package IDs, promotion or attribution. See [Core neutrality policy](../technical/core-neutrality-and-support.md). MIT source remains private until owner explicitly approves public source access. F-Droid maintainers decide actual AntiFeatures; audit dependencies, assets, provider URLs, known vulnerabilities and promotion. No guarantee of acceptance or zero flags.

## Architecture overview

![Provider-neutral Core with independent optional companion, explicit IPC and approved encrypted cache](../diagrams/metadata-companion.svg)

The diagram shows the implemented interactive boundary and the intended external lookup path; live external lookup and secure credential storage are not yet enabled.

## Initial working contract (version 1)
The host exposes no exported metadata service. It invokes a user-selected installed activity with action nl.streamcore.action.METADATA_LOOKUP only after an explicit user gesture. Android's activity result mechanism returns a response; no shared UID, dynamic code, broad package enumeration or storage permissions. Compatible apps may be independently signed, avoiding a shared signature permission that would break when F-Droid signs the base app differently. This is a deliberately interactive protocol, not yet background enrichment.

Request extras: version (int=1), nonce (random UUID), title (max 200 chars, editable), kind (MOVIE/SERIES), year (int, 0 unknown), language (BCP47 subset). No provider ID, URL, source name, account credentials, device identifier, catalog dump or watch state. Response: same version/nonce, kind, provider label (max 100), externalId (max 128), title, year (0 unknown), overview (max 2000), optional rating (double 0–10), optional votes (int >=0). Host checks result, kind, bounds and nonce; result is untrusted metadata, displayed for explicit confirmation. No URLs or executable data accepted. Provider labels are untrusted; Core UI must use neutral labels, and provider-specific branding and attribution stay in the add-on. Query/match mismatch warns instead of silently linking. User can remove cache item. Separate encrypted Room cache, 7-day TTL, 1,000-row cap; no existing catalog migration. No automatic external request, no service-specific endpoint in core. Cache expiry is a design limit, not a claim of third-party license compliance.

## Isolated companion adapter (implemented; review-only)
Separate Gradle project under addons/; not part of root Core build. Service-specific architecture, activation gates, authentication, terms and attribution belong in its own documentation. The adapter is compiled and tested separately; live requests are not enabled. If a service requires branded attribution in Core, do not activate that integration until a compliant design is approved. No promotion or installation links in Core.

Official references:
- https://f-droid.org/en/docs/Anti-Features/
- https://f-droid.org/en/docs/Inclusion_Policy/
- https://developer.android.com/training/package-visibility/declaring
- https://developer.android.com/privacy-and-security/security-tips

No store submission, publication or change of repository visibility in this increment. Same-commit Core CI and integration, standalone companion compilation/tests, and release optimization checks passed on 7273a791ab9f1309b60b4d24a16610980d8c049b. Live lookup and distribution remain pending. Existing signed v0.4.3 remains latest; versionCode 15 is reserved for v0.5.0-alpha. Owner accepted v0.4.4 on 2026-12-15; its artwork code and tests are integrated here, pending combined verification.

## Alpha.2 settings and neutrality increment (pending verification)

Core uses neutral result headings. Opaque external identity fields remain internal to the versioned contract and encrypted cache; content titles and descriptions are data, not fixed service branding. Language preferences are local and new lookups/cache keys are language-scoped. Global cache deletion is explicit and leaves the catalog, playback positions and source configuration unchanged. CI checks known prohibited identifiers in Core source, store listing, resolved runtime dependency report and unpacked debug/release APK strings (ASCII and UTF-16), with negative fixtures. This is a smoke gate, not a complete license/behavior/asset audit. Live API activation remains blocked on valid attribution and API terms.

### Neutrality gate correction
The failed alpha.2 run 49568561895 flagged classes4.dex. Independent inspection of the previous verified APK (e5adfa1) identified four generic AndroidX URL/TLD recognition regex strings listing registered .imdb and .netflix top-level domains, not service integrations. The checker now reads actual DEX string tables and exempts only those four exact SHA-256 fingerprints in DEX, with negative fixtures. Other source, APK assets, dependency and store-listing checks remain enforced. New CI verification pending; no claim of F-Droid classification.

## v0.5.1 visual library contract extension

User-approved cached metadata now enriches movie and series grid/list cards with title, year, rating, vote count and optional inline static JPEG/PNG poster. Missing values are omitted; original catalog identity, filtering, sorting, favorites and one-tap playback are unchanged. Only composed cards observe an indexed cache key; updates, language changes, reset and expiry are reflected without bulk enrichment. Poster transport is optional and backward-compatible (96 KiB compressed, 512×768 max, no URL or network), with existing encrypted 7-day/1,000-row cache and provider artwork fallback. Live external lookup and add-on credential/attribution review remain incomplete.

The optional Activity result extra `poster` is a byte array, accepted only after image bounds/type validation and stored as encrypted Base64 with the approved record. Missing or invalid poster falls back to existing provider artwork. No new Room schema or external endpoint. Existing response contract remains valid without poster. License obligations must be resolved by each extension; this increment does not activate a live service.

## v0.5.2 details extension (pending verification)

New: full-screen movie and series details via long press, original one-tap playback and favorites retained. Generic optional genres, runtime, original language, region-qualified classification, overview, backdrop, season and episode information. Only explicit approved cached data is displayed; missing fields remain unknown. Actual local versions are derived from enabled, visible, committed catalog rows and a separately approved matching opaque identity; candidate lookup is deliberately bounded to 100 exact normalized-title matches, not a complete availability index. Local episodes are bounded to 200 rows and kept separate from descriptive external episode information (50 maximum). Direct playback/series navigation uses the existing player and source checks. Optional details JSON (48 Ki characters) and inline backdrop (96 KiB, up to 768×512) are backward compatible with existing version-1 responses, encrypted within the existing cache, and do not require a schema migration. No external metadata requests, service-specific UI or live service activation.

The `details` JSON extra accepts genres (20 × 60 chars), runtime (1–1440 minutes), originalLanguage, certification, certificationRegion, seasons, and episodes (50 records with season, number, title, optional overview and runtime). Optional `backdrop` byte array follows the same static image and size constraints as posters, with landscape bounds. No URI grants or remote URLs are consumed. Invalid optional detail payloads are omitted; previous responses continue working. The local versions list never treats a title match alone as verified. No add-on is required for basic details or playback.

All three development versions have passed Android CI and integration at their verified source revisions listed in [branch evidence](../development/project-plan.md). The new CI policy is separately pending validation; live API remains disabled.

## v0.5.3 local metadata filters (pending verification)

*Changed since, in build 163: a filter uses every stored description instead of at most 1,000. [How it works now](../technical/data-and-battery.md#v093--everything-that-is-stored-counts-build-163).*

v0.5.3-alpha (versionCode 19) adds persistent, provider-neutral metadata filters for Movies and Series within the existing fine-tune panel. All selected criteria are AND-combined: exact genre (case insensitive), minimum rating, minimum votes, runtime range, original language code, and region-qualified certification. Missing or expired values never satisfy a selected predicate. Reset filters restores defaults without clearing catalog, approved metadata, source visibility or layout.

Filtering is performed before Room paging and result counting. Only approved encrypted cache entries (maximum 1,000) are considered; no external lookup or mass enrichment. Newly saved matches include an encrypted catalog identity and metadata language; old records without this optional locator are resolved against committed catalog identity projections in batches of 512, without decrypting stream URLs or artwork. The locator is validated against the existing cache key. Exact source, media ID, title and release date are checked again in SQL; a single bound token parameter and recursive CTE avoid older SQLite bind-variable limits. Unfiltered catalog behavior remains the default. Cache changes, selected metadata language, active catalog generation changes and expiry trigger recalculation. Invalid/corrupt records are excluded. This is a local approved-cache filter, not an external discovery service. No schema migration or new dependency. Legacy identity scan and large-catalog latency require measurement.

![Metadata filter data flow](../diagrams/metadata-filters.svg)

## v0.5.4 extended metadata (Core implementation pending verification)

v0.5.4-alpha (versionCode 20) implements the Core portion of Extended Metadata: cast and crew, production companies, descriptive trailers, related titles and opaque external references, plus explicit metadata refresh and manual title/year match correction. The optional version-1 response extra `extended` accepts at most 32 Ki characters of JSON; bounded lists (cast 30, crew 20, companies 20, related 20, trailers 10, identifiers 10). Invalid optional payloads are omitted without invalidating the base record. Approved data is encrypted in the existing cache; old records remain compatible. External reference values and namespaces remain internal and are never rendered as branded UI or passed to another app.

Related titles are compared with enabled visible committed catalog rows (100 exact normalized-title candidates maximum). The same title, kind and year counts as found and offers playback and the regular details page; accepted metadata may supply a year that the stream lacks. A candidate without a known year is only possible, and a conflicting year is excluded; both lead to the catalog search with the title filled in. Trailer descriptions contain no URL. A separate generic activity action `nl.streamcore.action.METADATA_TRAILER` is offered after user confirmation and opens the Android chooser with title, year, kind, language and trailer name only. No external service URL, external identifier, IPTV source or credentials are passed. There is not yet a compatible operational trailer handler supplied by this repository. Companion authentication, live lookup, API terms/attribution, and additional providers remain blocked/open. No new dependency or database schema migration. No signing or distribution.

![Extended metadata trust boundaries](../diagrams/extended-metadata.svg)

### Optional extended response fields

| Field | Shape |
| --- | --- |
| cast, crew | Array of {name, role} |
| companies | Array of strings |
| related | Array of {title, kind, year?} |
| trailers | Array of {title, language?} (descriptive only) |
| identifiers | Array of {namespace, value} (opaque; encrypted, not rendered) |

Trailer action extras: version, title, kind, year (0 unknown), language, trailerTitle. This is a one-way explicit chooser handoff; no URL, component, package name or URI grant. Existing lookup companions do not automatically become trailer handlers. Service-specific adapters must implement and document this independently after review.

## Private companion acceptance increment

Private companion acceptance candidate 0.1.1-alpha (versionCode 2) adds explicit API search, result selection, selected detail fetch and optional bounded artwork, encrypted installation-local bearer token storage, and a separate debug APK artifact. Core application source and version remain unchanged at 0.5.4-alpha (versionCode 20). No token embedded, no live request from CI, no mass enrichment. Real-device verification pending.

Before live lookup, the owner must import an approved official logo as PNG (unmodified branding/aspect ratio; file local, max 512 KiB), enter their own API Read Access Token, and confirm the applicable API terms permit this private integration, including local caching, artwork handling and transfer/display by the separate host with attribution confined to the add-on. The official attribution file could not be retrieved during implementation, so it is not bundled. If host-side branding is required or rights are unclear, leave the integration disabled. The acknowledgment is not legal proof or provider approval. No public distribution or F-Droid submission is authorized.

![Companion lookup acceptance flow](../diagrams/companion-acceptance.svg)

No new Core code or IPC fields were introduced. Service-specific setup lives in the add-on. Older review-only descriptions are historical; this increment includes a locally gated live path. No operational trailer handler or season/episode detail fetch yet.

## Version 2 headless service (implementation submitted)

Core v0.5.5.2-alpha (versionCode 22) and independent companion v0.1.2-alpha (versionCode 3): implemented Messenger IPC v2, explicit service discovery, remembered component/current signing certificate, one-time host authorization and revocation, readiness/capabilities, search, selected details plus automatic artwork, candidate artwork operation and cancellation. Core owns the search and candidate selection UI. Selecting one candidate saves the validated metadata to the existing encrypted cache without a second approval or separate artwork button. Legacy Activity v1 is an explicitly labeled fallback. The app still requires a user-initiated lookup and manual candidate selection in this increment; automatic detail-open lookup, confident auto-selection, parallel candidate poster prefetch/reuse, durable match identity and the playback-first redesign are subsequent work. CI and device acceptance pending.

![Headless IPC](../diagrams/headless-ipc.svg)

[Protocol specification](../technical/headless-ipc.md). Earlier v1-only descriptions are historical.

## Intelligent matching

Core v0.5.5.3-alpha (versionCode 23), companion v0.1.3-alpha (versionCode 4). Explicit opt-in enables automatic lookup when a Movie/Series detail page opens; fresh cache bypasses network, one automatic session at a time, short in-memory negative cache and rate-limit delay. Exact localized/original title and compatible year/kind outrank recency. Unknown year: newest exact plausible result recommended, older matches remain selectable; only a strong unique candidate is automatic. Known-year miss retries once without year. Core-native choices appear before optional posters; maximum 20 displayed candidates, three parallel poster workers, bounded image events, session-correlated validation. Selection cancels other poster jobs, reuses matching prefetched image when available and fetches selected poster/backdrop concurrently. Validated record is saved without a second approval. A separate encrypted identity table (metadata cache Room migration 1→2, maximum 100,000 entries) survives seven-day payload expiry and 1,000-record payload trimming. Pinned companion/opaque ID refresh avoids repeated selection; changed source year or signer requires manual correction. Legacy cache rows are preserved without inventing trusted signer identity. Remove/clear deletes remembered matches; opening manual editing cancels automatic work for that detail view. A primary play button is added near the top; full playback-first redesign and stream tracks are v0.5.5.4. No catalog-wide lookup, new external Core dependency, or service-specific Core implementation. CI and physical performance pending.

[Matching specification](intelligent-matching.md)

![Matching flow](../diagrams/intelligent-matching.svg)
