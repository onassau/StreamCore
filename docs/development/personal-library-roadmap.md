# Personal Library & connected ecosystem — v0.6.x

[Handbook](../README.md)

Owner direction: 19 December 2026. A flexible product roadmap, not a promise that every future component ships in the same release. Insert owner-prioritized increments and renumber subsequent milestones; do not mutate published tags. Core v0.5.15 remains the signed baseline. [Backlog](product-backlog.md) · [Architecture](../technical/architecture.md) · [Core foundation and add-on capability matrix](../technical/core-foundation.md).

![Target architecture, proposed extension boundaries](../diagrams/personal-library-target.svg)

## Universal design rules

- Every durable feature must survive process death, application restart and compatible signed updates: configuration, progress, preferences, queues, review decisions and last successful sync cursors must be stored locally. In-memory navigation anchors are not durable state; UI restoration after process death is an explicit test where applicable. Do not autonomously resume playback on startup.
- Settings live in the central settings menu, grouped in independently toggleable sections with clear descriptions, disabled subordinate controls, retained choices and collapsed advanced controls. Open sections intentionally; never add a scattered second setting for the same feature. Defaults, off behavior and reset semantics are documented.
- Core works with **zero, some or all add-ons**. No mandatory account, server, cloud, external API, SDK, telemetry or companion. Local profiles, personal library, watch-state, eligibility, parental policy, catalog identity and playback remain Core responsibilities. No add-on can remove local functionality, override hard-hidden/source/account limits or bypass local parental controls.
- **Core and add-ons stay strictly separate** (owner decision, 25 December 2026). Core knows no external service and no address of one. Consent lives in the add-on, off by default. What is off there is not passed to Core and is not shown. Opening another app or a website is the user's own choice, with a link from fetched metadata; Core never receives the address. No app of ours tracks or advertises. [Full principle](../../AGENTS.md#non-negotiable-architecture).
- Each increment includes persistence/restart, opt-out, migration, no-addon, security, physical UAT and regressions. Use signed upgrade testing before publishing. Separate proposed from shipped.

## Foundation checkpoint before v0.6.4

Owner-approved `chore/v064-core-foundation`: central identity and profile context, profile-scoped library storage, migration, local playback policy, and documented future capability contracts. No feature increment or new add-on is implemented here. [Decision record and delivery sequence](../technical/core-foundation.md).

## Planned increments

| Version (provisional after v0.6.1) | Milestone | Scope |
| --- | --- | --- |
| 0.6.0 | Playback Continuity | Local per-profile physical checkpoint, resume/restart, duration, last played, Continue Watching, progress bars; preserve old positions. |
| 0.6.1 | Seamless Failover | Bounded same-source reconnect, safe alternative resolution via PMII, release previous stream first; retain checkpoint. |
| 0.6.2 | Watch State & History | Recently watched, observed completion, seen/unseen, reset/remove history, filter; neutral versioned state model with tombstones. |
| 0.6.3 | Series Intelligence | Stable series/episode identity, next unplayed episode, season progress, newly available episodes. |
| 0.6.4 | [My Library](../technical/my-library.md) | Continue Watching, Watchlist, Favorites, Recently Watched, Watched; reuse catalog UI; generic shared/compare state, local-only works. |
| 0.6.5 | [Catalog Time Machine](../technical/catalog-time-machine.md) | Durable per-sync/per-day change timeline, selectable sync-on-start, collapsible browsable change sections with watchlist/favorite/seen actions. |
| 0.6.6 | [Personal / User Profiles](../technical/local-profiles.md) | Local profiles, independent permissions, history, preferences and filters; shared underlying catalog. |
| 0.6.7 | [Trailers, Extras & Companion Experience](../history/trailers-extras-companion.md) | Generic extras, native in-app trailer playback and bounded offline trailer pilot using authorized local/direct sources; existing metadata companion, privacy-first onboarding UI, no automatic external app. Since 25 December 2026 the user can choose in the Companion to [open YouTube trailers outside StreamCore](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/trailers.md#youtube). |
| 0.6.8 | Offline Cinema | My Library offline media, download manager, availability/storage settings; authorized sources only, scope and add-on feasibility review. |
| 0.6.9 | Backup & Restore ([now planned for v0.9.7](roadmap.md#planned-the-order-until-v10)) | Versioned encrypted optional export of profiles, history, preferences, matches and configuration; credentials excluded by default. |
| 0.6.10 | Personal Library Consolidation | Performance, privacy, compatibility, end-to-end migration/upgrade, physical UAT and signed release. |

### Seamless Failover

Opt-in in central playback settings. During an active movie/episode, classify failure and use a bounded retry policy; never retry authorization, security, unsupported media or exhausted quota as if it were a transient outage. Save the last valid checkpoint. After exhausting same-stream recovery, consider only confirmed, in-scope, eligible physical alternatives with compatible episode, edition and timeline. Release the old player/connection before opening another; do not probe parallel streams or circumvent quotas. Unknown or materially different durations/cuts require explicit choice, not a blind seek; retain the old checkpoint when switching fails. Display a concise switch status, allow cancellation and prevent loops. Live TV failover requires separate validation. No restart-triggered autoplay or repeated failover.

### Catalog Time Machine

Opt-in sync on application start per provider/media type, with configurable minimum interval, manual refresh, WorkManager uniqueness and network/resource constraints. A full endpoint listing may be required: a provider is not assumed to expose incremental changes. Compute compact committed-generation deltas, not duplicate catalogs. Capture added, removed, changed and reappeared physical streams, newly available logical titles, new confirmed alternative/quality hints and episodes where the provider supplies evidence. Record provider timestamps separately from first observed dates. Initial import is baseline rather than artificially new media; failed/cancelled/partial sync must not create removals or advance a successful cursor. Use transactional delta publication associated with a successful active generation, no duplicate events on retry. Show latest successful sync and day buckets in local timezone, plus since previous successful sync for selected scope; handle previous sessions and date boundaries. Section cards expand to existing catalog-like list/grid with actual playable entries and watchlist/favorite/seen actions. For removed titles show unavailable tombstones rather than stale URLs or playback buttons. Preserve history through restart; adjustable retention, bounded storage, clear change history without deleting watched state. Do not probe streams merely to verify resolution or episode counts; label provider hints.

### Trailers, Extras & Companion Experience

Owner direction, 22 December 2026: replace the former v0.6.7 Family milestone with [trailer feasibility, generic media extras and a Companion UX redesign](../history/trailers-extras-companion.md). Preserve all existing metadata and profile behavior. Owner refinement: native in-app playback, no automatic external app handoff or Google dependency in Core; a bounded offline trailer pilot prepares Offline Cinema. Third-party source availability remains conditional. [Digital Digest / Internet Archive live API evidence, provider registry and screenshot-led onboarding](../history/trailer-provider-feasibility.md). Implementation, particularly any new IPC, awaits scope approval and the v0.6.6 acceptance gate.

### Offline Cinema

Explore authorized, finite on-demand transfers (including existing media-library/local files) before deciding whether Core's generic download manager suffices or an optional Offline Usage extension is justified. M3U/Xtream do not guarantee download rights, seekable finite assets, manifests, all tracks or lossless remux. Respect source/provider restrictions and DRM; never defeat DRM, access control or download prohibition. Do not record live TV in this phase. Prefer supported existing containers or Media3 offline representations; MKV remux only where tracks/container/license/device support allows, no unnecessary transcoding. Preserve available authorized audio/subtitle tracks, local media metadata, integrity and timeline. Settings: Wi-Fi-only option, charging, storage directory/quota, quality/track selection, explicit download/cancel/retry/delete, sufficient space, offline indicator, delete-after-watch option only if chosen. Durable job state and partial file cleanup, verify complete files before playback. Offline playback uses local file without provider connection and reconciles checkpoint only when media version is compatible. Do not share media files or credentials with contacts. Store/F-Droid review independent; no promise of universal download support.

## Generic extension-ready Core contracts (proposal; no IPC exposed until reviewed)

Separate transport from semantics, use capability negotiation and pinned explicit IPC authorization, versioned bounded DTOs, caller identity checks, independent capability scopes, revocation and no-op behavior when absent. Existing metadata IPC remains independent. Generic contacts are opaque locally stored peer IDs/display names: Core does not know how contacts are discovered or authenticated across devices. Core owns display, local consent, selected per-title contacts and changes to local watch state. Add-ons own transport and discovery, not authoritative direct database access.

- **Watch State & History / Series Intelligence:** event ID, local profile ID, versioned media locator and identity evidence, episode/edition and duration compatibility, observed position/seen state, timestamp/logical revision, provenance, deletion tombstone. No raw stream URLs, credentials, device IDs or unapproved external IDs. Stable local IDs need an explicit scope-specific mapping, never assume provider IDs match devices. Retry idempotently; deterministic conflict rules, clock skew and respect manual changes. Separate local and inbound state; sharing doesn't automatically mark your own content as seen. Core can compare or explicitly adopt per-selected-person state. No transitive sharing or overwriting via weak match.
- **Synced Device Knowledge:** authorized household pairs/group membership (provider identity is explicitly mapped, never assumed). Share selected metadata and origin/provenance, confirmed grouping/decision evidence, optionally own profile state if opted in and mapped, without credentials or raw URLs. Revalidate imported evidence against locally present authorized catalog and license/attribution. Source-local IDs/generations, visibility and quotas stay local; no remote confirmation of poster-only uncertain identity. No blanket external metadata enrichment initiated by remote devices. The planned [v1.2.x coordination scope](distributed-stream-intelligence-roadmap.md) permits only explicitly opted-in, bounded, locally authorized lookup intents and shareable technical results, with per-account quotas, no credential sharing and local validation. Existing local-only behavior is unchanged. Encryption, revocation, conflict and deduplication are add-on transport responsibilities with Core-side validation.
- **Community:** select specific trusted contacts per film/series and explicitly share permitted watch state/history. Contact invitations via QR/share link/LAN or other transport belong to the extension; Core sees generic contact/capability identity only. My Library may compare selected members' progress and display separate, opt-in shared categories or suggestions. Incoming updates never silently change local watched status; explicit opt-in adoption with provenance. No broadcasting default, no social graph leakage, no automatic children sharing, consent/revoke and local data removal.
- **Self-hosted Server:** optional independent Docker/NAS/Proxmox service via add-on, may cooperate with authorized Synced Device Knowledge/Community integrations. Generic connectors for Jellyfin, TV, external scripts, Home Assistant; source/provider-scoped mapping and watch-state reconciliation instead of assuming StreamCore is the only player. Future central indexing, backup, connection coordination, transcoding/DVR/remote UI are separate review/scope, do not bypass provider quotas. No server dependency or mandatory subscription; authentication, TLS/keys, scopes, audit, hard resource limits and local-first fallback. Source credentials never passed via generic watch-state IPC.
- **Family policies (v1.3.x):** Core locally enforces age/category visibility, including hiding 18+ in child views/search/details/Time Machine/offline/library; define deny/unknown-age behavior conservatively for configured child policy. PIN-protected admin controls, local profile isolation. Optional authenticated authorized guardian policy sync via generic scoped capability (Community or household add-on), signed/versioned policies, explicit trusted child mapping and revocation; no peer may grant itself admin rights or loosen local restrictions. Offline retains last valid restriction; clear conflict rules. No remote reset of local PIN or bypass from images, notifications, exports or alternative playback routes.

A security/abuse threat model, schema/version and protocol tests precede any live transport. Add-on release/signing/distribution independently reviewed; neither store acceptance nor legal rights are inferred.

## v0.7.x — Discovery and shared selection

**v0.7.0 builds the first part:** external collections, list browser, editor, availability and swiping on one device, for one or more people. [Design, decisions, phases and acceptance](../technical/external-discovery-collections.md). Each person rates on their own; local profiles and named guests take turns. Swiping between devices or with friends still needs the consent and transport design below.

Add voluntary swiping film/series selection: individual offline/local mode with discoverable media supplied by Core or optional metadata capabilities; two separately consenting profiles/peers can independently accept/skip a bounded candidate list and reveal mutually liked titles. Synced Device Knowledge or Community handles transport for remote players; no public ranking, mandatory account or blind external watch history export. Filter available and age-appropriate titles for each profile; distinguish discovery from playable local media. Reusable generic selection-session/candidate identity DTOs, idempotent votes, explicit start/leave and expiry. Implementation after 0.6.x foundations; no forced add-on.

## Proposed add-on readiness review after v0.6.10

Before a new transport branch, review the [Core capability readiness criteria](../technical/core-foundation.md#add-on-readiness-review-proposed-checkpoint-after-v0610). The mandatory real-source import integrity gate below remains a separate explicit prerequisite. Do not start new add-on code merely because the roadmap advances.

## v1.3.x — Family Controls & Statistics

[Dedicated Family release train](family-controls-statistics-roadmap.md). Owner moved the entire former 0.6.7 family scope here: PIN protection, local role and eligibility policies, family management and isolated viewing statistics, with optional authenticated policy distribution readiness. Profiles remain in 0.6.6; there is no parental enforcement claim before implementation.


## Stream import integrity gate — 20 December 2026

Owner requires real-source validation and reviewed legacy duplicate reconciliation before Synced Device Knowledge or Community Companion implementation. See [stream import integrity](../technical/stream-import-integrity.md) for the initial movie gate, diagnosis and acceptance criteria. No synthetic green build alone closes the gate.

## Planned in-app help and contextual onboarding (increment to be scheduled)

- Central help page: explain every button, icon, gesture and setting, with feature name and the practical answer to “Wat kan ik hiermee?”.
- User-started, repeatable walkthrough per page: spotlight the actual control and provide a short feature/function description, next/back and skip/close. Never require onboarding or obstruct ordinary navigation.
- Use one shared help definition per feature, with localized text, accessibility/descriptions, and visibility tied to the active Core capabilities, profile, and optional add-ons. Keep help versioned with the UI; no telemetry or network dependency.
- Implementation and acceptance require a separate owner-approved increment.
