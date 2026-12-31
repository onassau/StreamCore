# Core foundation · pre-v0.6.4

[Handbook](../README.md)

Owner decision: 20 December 2026. **Core stays in charge.** Synced Devices Mesh is the definitive name of the planned household knowledge add-on. This is a bounded technical checkpoint on `chore/v064-core-foundation`, not a new product release. v0.6.3/code 44 remains the development version; the actual v0.6.4 My Library increment gets its own feature branch and versionCode. No new add-on implementation or transport in that historical change. Standalone Synced Devices Mesh protocol foundation is authorized separately on 23 December.

![Shared Core foundation](../diagrams/core-foundation.svg)

[Roadmap](../development/personal-library-roadmap.md) · [Ecosystem target](../diagrams/personal-library-target.svg) · [Architecture](architecture.md)

[Platform-neutral architecture](platform-architecture.md) is mandatory for all new Core/add-on work; Android-specific adapters must not define the shared protocol.

## Decisions and ownership

| Boundary | Core authority | Extension boundary |
| --- | --- | --- |
| Physical media | Local source + kind + provider-local ID, current committed generation, edition/episode and local locator | Never raw URL, URL-derived hash, source credentials, or direct database access |
| Logical media | PMII confirmed/rejected evidence and local grouping; grouping is presentation, not an entitlement | Scoped evidence and provenance only; Core revalidates, no automatic approval by a peer |
| Portable identity | Future explicit opaque scoped token mapped by Core with independent evidence, edition, episode and timeline compatibility; unmatched/ambiguous stays unresolved | No assumption that IDs, generations or hashes are portable; no bulk export by default |
| Personal state | Profile owns library collections, watch state, preferences, acknowledgements and policy | Scoped observations/suggestions; separately displayed peer state; explicit adoption is a Core command |
| Eligibility | Core resolves an active physical item, hard visibility, enabled source, URL safety, account limits and scope; later family policy/offline entitlement joins this decision | No authorization grants from remote matches or playback hints |
| Storage and jobs | Core owns lifecycle, transactions, bounded retention, cancellation and last committed cursor | Add-ons own transport lifecycle, discovery, retry, encryption and remote delivery only |

## Implemented foundation

- `ProfileContext.LOCAL` is the single active profile. It is not a login or security token. Existing watch checkpoint serialization/keys remain compatible; watch reads/writes take that context. Browse preferences preserve the default legacy file and can be namespaced by profile. Other preference and series-observation data are still default-local; split shared observations from per-profile fresh acknowledgements during v0.6.6, before exposing a second profile.
- `LibraryMediaRef` addresses source, media kind and provider-local ID; no credential-bearing locator in library rows. Room schema 14 adds `personal_library_entries` (profile, collection, source, kind, id) and a one-time migration marker. Core repository owns atomic toggle/read; favorites use it in existing cards, filters and details. Watchlist storage is ready but has no UI yet. Local references are not portable IDs; resolving them for playback requires current catalog checks.
- Startup migration retains both legacy stores, imports the union of legacy favorite IDs into the legacy table, and promotes an ID only where exactly one committed physical row exists. Ambiguous/missing IDs are retained for explicit future recovery, not guessed or silently propagated. The marker is committed with the rows, so removal will not be undone by replaying the old store. There is no destructive reset; recovery UI belongs to My Library. Existing encrypted watch and provider data remain unchanged.
- Common playback source/URL/account guard for direct, checked and revalidated failover. Direct playback rechecks active physical rows (history resume already resolves them); provider-only episode playback depends on the checked parent and the currently observed episode list, not a guessed ID. Episode list checks do not add provider probes. Future parental rules are not implemented. Catalog hard visibility and source filters remain authoritative; local playback checks are not a new external entry point.
- Existing Metadata IPC v2 remains separate and unchanged. No general IPC service, new exported component, sync process, universal event bus or remote state ingestion exists.

## Future contracts — design only

Owner decision, 23 December: [provider intersection and generic bundle revisions](provider-scope-revision.md) defines exact-domain and local-item eligibility, independent bundle revisions, versioned capabilities and no-addon regression requirements.

Define the envelope only when the first real transport is authorized: capability/version, bounded payload, opaque event identity, scope-specific origin/profile mapping, logical revision, provenance, tombstone, and type-specific validation. Accept a transaction once per origin + event ID; acknowledgements follow commit, duplicates have no effect. Never use a peer wall clock alone to resolve conflicts; preserve explicit local manual changes and tombstones; make conflicts reviewable. Inbox/outbox, stable cursor, consent and retention are scoped to a granted capability, not shared across add-ons. No current wire schema or API is promised.

Core gateway checks explicit binding and pinned signer/OS caller identity, protocol compatibility, least-privilege scope, local opt-in, profile mapping, bounds, policy/current catalog, and revocation. No caller-supplied profile ID grants access. Missing, revoked, crashed, incompatible or uninstalled add-on means local Core continues; fail closed on external operations. Metadata lookup remains its existing independent capability.

## Add-on dependency matrix

| Planned add-on | Core engine touchpoints | Additional work in the feature branch | Not allowed |
| --- | --- | --- | --- |
| Metadata Companion (existing) | Generic metadata cache, PMII, local confirmed/rejected evidence, artwork/resource management | Keep v2 independent; bounded optional enrichment, attribution and cache provenance | Raw provider credentials, remote autoplay, automatic uncertain confirmation |
| Synced Devices Mesh | Identity evidence, catalog generation/change facts (v0.6.5), optional own-profile watch and preference mapping (v0.6.6+) | Explicit household pairing, encrypted transport, approved knowledge scopes, dedup and conflict review | Assuming shared provider IDs, quotas, source visibility or credentials; automatic sharing of personal history |
| Community | My Library, controlled contact views, scoped watch observations, per-title consent, candidate selection (v0.7.x) | Discovery/invitations, authenticated peer mapping and explicit compare/adopt, revocation | Public broadcasting, automatic local seen state, shared children data by default |
| Self-hosted Server | Local library, identity mapping, catalog changes, backup/export and watch reconciliation | Independent optional server connector, external player mappings, TLS/keys, scopes, quotas | Required server, direct Room access, generic credential export, quota bypass |
| Offline Usage (if justified) | Core download jobs/storage/quota, authorized asset identity, timeline and local playback (v0.6.8) | Review whether a separate add-on is needed; specific optional capability only | DRM/authorization bypass, unauthorised file sharing, dependence for offline Core |
| Family policy transport (optional capability, not yet a named add-on) | Local profile isolation, policy decision, guardian authorization and statistics (v1.3.x; profiles in v0.6.6) | Scoped signed policy proposals, mapping and revocation; independently authorized guardians | Granting admin, loosening local restrictions or resetting local PIN remotely |

## Delivery order and acceptance

| Increment | Shared work that belongs there |
| --- | --- |
| Foundation | Local contracts and compatibility migration; policy convergence; documentation, migration and regression tests |
| 0.6.4 My Library | Query/command UI over collections, watch state and current eligibility; review unresolved legacy references; no remote transport |
| 0.6.5 Catalog Time Machine | Committed generation change events, publication/cursors/retention, no duplicate catalogs |
| 0.6.6 Profiles | Profile switching and full isolation of watch preferences, acknowledgements, caches/views and navigation; shared catalog facts |
| 0.6.7 Trailers & Companion Experience | Generic media extras and trailer action; existing metadata contract compatibility, optional companion UX redesign and feasibility review |
| 0.6.8–10 | Offline authorization, backup/export schema, consolidation and upgrade/physical checks |
| 1.3.x Family | Single local deny/allow policy for every route including library, history, details, search, guide, extras and notifications; profile-isolated statistics |
| Later add-on branches | Implement only the required scoped contract and transport with independent signing/distribution/abuse review; no premature backend |

Regression gates: same-head Android and API-29 integration CI, legacy migration and retry, profile/collection isolation, hidden/removed stream denial, unchanged catalog/grouping/metadata behavior and no-addon operation. Physical UAT is separate and not performed for this checkpoint. No release, signing or merge to main implied. Both [Android CI](https://github.com/onassau/StreamCore/actions/runs/50562211579) and [API-29 integration](https://github.com/onassau/StreamCore/actions/runs/50562211536) passed for `2558f2627368e3340ac6553d7e3023980e637f7a`. Owner authorized v0.6.4 without physical UAT.

## Stream import integrity gate — 20 December 2026

Owner requires real-source validation and reviewed legacy duplicate reconciliation before Synced Devices Mesh or Community Companion applies observations to actual catalog data. See [stream import integrity](stream-import-integrity.md) for the initial movie gate, diagnosis and acceptance criteria. No synthetic green build alone closes the gate.

## Add-on readiness review (proposed checkpoint after v0.6.10)

Before a new transport/add-on implementation, review: identity and real-source import integrity (including legacy reconciliation), profile isolation, enforced local family policy on every path, portable versioned state and restore, capability authorization/consent/provenance/conflict semantics, and zero-add-on operation. The existing Metadata IPC v2 stays independent. The general gateway remains design-only. Synced Devices Mesh is the proposed first new add-on after explicit owner GO; this does not authorize implementation.
