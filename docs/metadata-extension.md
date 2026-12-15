# Metadata extension architecture — v0.5.0

Decision: keep StreamCore Core (nl.streamcore) fully functional without extensions. Core must contain no service-specific names, branding, endpoints, credentials, SDKs, package IDs, promotion or attribution. See [Core neutrality policy](core-neutrality-and-support.md). MIT source remains private until owner explicitly approves public source access. F-Droid maintainers decide actual AntiFeatures; audit dependencies, assets, provider URLs, known vulnerabilities and promotion. No guarantee of acceptance or zero flags.

## Architecture overview

![Provider-neutral Core with independent optional companion, explicit IPC and approved encrypted cache](diagrams/metadata-companion.svg)

The diagram shows the implemented interactive boundary and the intended external lookup path; live external lookup and secure credential storage are not yet enabled.

## Initial working contract (version 1)
The host exposes no exported metadata service. It invokes a user-selected installed activity with action nl.streamcore.action.METADATA_LOOKUP only after an explicit user gesture. Android's activity result mechanism returns a response; no shared UID, dynamic code, broad package enumeration or storage permissions. Compatible apps may be independently signed, avoiding a shared signature permission that would break when F-Droid signs the base app differently. This is a deliberately interactive protocol, not yet background enrichment.

Request extras: version (int=1), nonce (random UUID), title (max 200 chars, editable), kind (MOVIE/SERIES), year (int, 0 unknown), language (BCP47 subset). No provider ID, URL, source name, account credentials, device identifier, catalog dump or watch state. Response: same version/nonce, kind, provider label (max 100), externalId (max 128), title, year (0 unknown), overview (max 2000), optional rating (double 0–10), optional votes (int >=0). Host checks result, kind, bounds and nonce; result is untrusted metadata, displayed for explicit confirmation. No URLs or executable data accepted. Provider labels are untrusted; Core UI must use neutral labels, and provider-specific branding and attribution stay in the add-on. Query/match mismatch warns instead of silently linking. User can remove cache item. Separate encrypted Room cache, 7-day TTL, 1,000-row cap; no existing catalog migration. No automatic external request, no hardcoded external metadata service endpoint in Core. Cache expiry is a design limit, not a claim of third-party license compliance.

## Isolated companion adapter (implemented; review-only)
Separate Gradle project under addons/; not part of root Core build. Service-specific architecture, activation gates, authentication, terms and attribution belong in its own documentation. The adapter is compiled and tested separately; live requests are not enabled. If a service requires branded attribution in Core, do not activate that integration until a compliant design is approved. No promotion or installation links in Core.

Official references:
- https://f-droid.org/en/docs/Anti-Features/
- https://f-droid.org/en/docs/Inclusion_Policy/
- https://developer.android.com/training/package-visibility/declaring
- https://developer.android.com/privacy-and-security/security-tips

No store submission, publication or change of repository visibility in this increment. Same-commit Core CI and integration, standalone companion compilation/tests, and release optimization checks passed on 7273a791ab9f1309b60b4d24a16610980d8c049b. Live lookup and distribution remain pending. Existing signed v0.4.3 remains latest; versionCode 15 is reserved for v0.5.0-alpha. Candidate v0.4.4 stays separate pending review.

## v0.5.3 filter design and implementation (pending CI)

v0.5.3-alpha (versionCode 19) implements persistent local metadata filters within Movies/Series fine-tune: genre, minimum rating/votes, runtime range, original language and region-qualified certification. Approved non-expired cache data only; all active predicates must match. Existing visibility, sources, search, ordering and paging retained. New approved records carry an encrypted local identity; legacy records are resolved via bounded local identity projections. Single bound token parameter avoids SQLite variable-count limits. No external API or new dependency; no database schema migration. Android CI/integration, physical acceptance and large-catalog device performance remain pending.

![Local metadata filtering flow](diagrams/metadata-filters.svg)

The local SQL predicate was independently exercised with 90,000 synthetic rows and 1,000 matches on SQLite 3.46.1 in a desktop/container environment: expected counts 1,000 (active), 0 (no approved matches), and 90,000 (inactive) verified; this is not Android/Room or device performance evidence.

## v0.5.4 extended metadata (Core implementation; verification pending)

v0.5.4-alpha (versionCode 20) implements Core-side extended metadata: cast, crew, production companies, related titles, trailer descriptions, opaque external references, and manual title/year refresh and match replacement. Optional bounded JSON is encrypted in the existing cache and backward compatible. Related titles use a bounded, user-initiated local candidate search. Trailer opening uses a separate generic chooser action after consent; no URL or external ID is consumed or passed. No operational trailer handler or live external API is supplied yet. Additional providers, secure companion credentials and attribution review remain open.

![Extended metadata trust boundaries](diagrams/extended-metadata.svg)

[Current detailed contract and source documentation](https://github.com/onassau/StreamCore/blob/78f2aa05f3a588d23662e1401d731b669b9d4619/docs/metadata-extension.md).

## Current independent companion acceptance increment

v0.5.3-alpha ([2c3988a](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5)): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49583969453) and [integration](https://github.com/onassau/StreamCore/actions/runs/49583969429) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49583969453/artifacts/16902429745).

v0.5.4-alpha ([78f2aa0](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619)): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49585926319) and [integration](https://github.com/onassau/StreamCore/actions/runs/49585926337) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49585926319/artifacts/16902806963).

Independent companion 0.1.1-alpha (versionCode 2) is implemented on [feature/companion-acceptance](https://github.com/onassau/StreamCore/tree/feature/companion-acceptance), source [d37ce25](https://github.com/onassau/StreamCore/commit/d37ce25b0472f61fcd3e23bfa0449bbd72fc28bf). Private UAT candidate: encrypted token storage, locally imported approved logo and review confirmation, explicit live search and result selection, selected detail fetch and optional bounded artwork, and a separate APK artifact. [New CI run](https://github.com/onassau/StreamCore/actions/runs/49590156210) in progress at last check. Core application source and version remain unchanged. No operational trailer handler or season-level episode fetching yet. Actual API terms must permit the host display/cache and artwork use with add-on-local attribution; if not, live use stays disabled. No public release authorized.

![Companion lookup acceptance flow](diagrams/companion-acceptance.svg)

## Version 2 headless service (implementation submitted)

v0.5.5.1-alpha source 5c16da9 passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49607974473) and [integration](https://github.com/onassau/StreamCore/actions/runs/49607974462); [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732). No new signed release or physical acceptance.

Core v0.5.5.2-alpha (versionCode 22) and independent companion v0.1.2-alpha (versionCode 3) on [feature/metadata-v055](https://github.com/onassau/StreamCore/tree/feature/metadata-v055), [source 6c330bf](https://github.com/onassau/StreamCore/commit/6c330bfbf26c56bc908d070852f5c48895ccf89e), implement explicit bound-service Messenger IPC v2, remembered signer-pinned service, owner pairing, Core-native search/selection, selected artwork and automatic save. CI pending. Automatic detail-open lookup, confident auto-selection, parallel thumbnail prefetch and playback-first redesign remain subsequent increments. Positive paired live UAT and timing measurement remain open.

![Headless IPC](diagrams/headless-ipc.svg)

[Protocol specification](headless-ipc.md). Earlier v1-only descriptions are historical.

## Intelligent matching increment

v0.5.5.2-alpha / companion 0.1.2-alpha source 6c330bf passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49612311762) and [integration](https://github.com/onassau/StreamCore/actions/runs/49612311770). Prior verified debug ZIPs: [Core](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) and [companion](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915036608). Paired physical UAT pending.

Core v0.5.5.3-alpha (versionCode 23) and companion 0.1.3-alpha (versionCode 4), [source 0395b0b](https://github.com/onassau/StreamCore/commit/0395b0becdd508d2ee722352aadc3e006815f2a1), on [feature/metadata-v055](https://github.com/onassau/StreamCore/tree/feature/metadata-v055): automatic opt-in detail lookup, newest-first plausible matching, three parallel poster workers, selected artwork reuse, encrypted remembered match and refresh after cache expiry. No service-specific implementation in Core. CI and physical timings pending; 2–5 seconds is a target, not a measured result. Full playback-first redesign and stream tracks remain next increment.

[Matching specification](intelligent-matching.md)

![Matching flow](diagrams/intelligent-matching.svg)
