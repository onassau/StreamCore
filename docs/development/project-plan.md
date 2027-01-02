# StreamCore — project plan and engineering roadmap

[Handbook](../README.md)

> **State now, 29 December 2026:** the [roadmap](roadmap.md) has the current order. This page keeps the history and the reasons. Current state: [What works, and how we know](../what-works.md).

**Development candidate: 2 January 2027 — v0.9.5, versionCode 194.** Build 194 moves physical paging and look-ahead ownership to CardEngine without changing the existing fast committed-snapshot reader, cache lifetime or paging configuration. Build 191 merged via PR #165 at 6fe6e09 after b190 integrated green; b192 and b193 five exact candidate checks green; integration separately. Build 193 candidate retires direct Featured/Swipe card opening; b190 merged at cb2788d after all exact and predecessor checks green, b191 five exact checks green. Build 192 candidate moves guide-channel and hit-interval reads to CardEngine and shares title-candidate selection without ranking/matching changes. Build 191 candidate migrates linked-title opening for series, people and collections to CardEngine with existing matching intact. Owner reaffirmed feature freeze: consolidate shared publication predicates, remove legacy rail path, enforce boundaries and design common personal state (build 190 candidate). Time Machine day-card candidate: confirmed current new/returning events group before paging while raw facts remain intact. Saved-library canonical read: confirmed movies/series group before paging, with profile/collection and visibility preserved. First b185 candidate failed two watchlist continuity tests; the corrected publication-session refresh passed all five gates and PR #159 merged at c3881f1. Build 186 adds confirmed eligible bundle favorite/watchlist marks and atomic scoped physical actions; all five exact checks passed and PR #160 merged at 7cd3a982. Build 187 candidate adds confirmed movie watched/filter and relative progress projection without transferring physical resume offsets; build 188 candidate adds explicit decision-clock precedence without rewriting other physical entries. Build 187 merged via PR #161 at c644f26 after all five exact checks and build 186 integrated gates passed; build 188 candidate checks all green, integration separate; no toolchain upgrade. Owner deferred routine toolchain upgrades on 2 January; keep existing compatible Gradle/Kotlin/AGP for roadmap work, no security or CI waiver. Build 184 merged at 3668903, integrated Android 53229192849, Catalog 53229192837, Ecosystem 53229192865 and dependency graph 53229192858 all green. Build 183 shares published card readers, merged via PR #157 at 0832845 after all exact candidate checks and build 182 integrated checks passed; its own integrated CI remains separate. Build 182 implements primary-category-first search; owner latency acceptance remains separate. Build 181 fixed the process bar and terminal, passed the exact candidate gates and merged into develop. Build 179 contains the bounded metadata turn and collection repair and passed integrated CI. Build 180 was an unpublished candidate. The broader consolidation scope remains planned; v0.9.6 is reserved for roaming profiles.

**Baseline: 1 January 2027 — v0.9.4, versionCode 178, signed release published.** [Release notes](../releases/v0.9.4.md) · [Release](https://github.com/onassau/StreamCore/releases/tag/v0.9.4). On the same day: Metadata Companion v0.8.7 (versionCode 29).

**Baseline before that: 31 December 2026 — v0.9.3, versionCode 169.** [Release notes](../releases/v0.9.3.md) · [Release](https://github.com/onassau/StreamCore/releases/tag/v0.9.3). On the same day: Metadata Companion v0.8.6 (versionCode 28), Synced Devices Mesh v0.8.2 (versionCode 25) and the first release of Offline Travel Cinema, v0.1.0 (versionCode 2).

**Baseline before that: 26 December 2026 — v0.8.1, versionCode 113.** [Release notes](../releases/v0.8.1.md) · [Release](https://github.com/onassau/StreamCore/releases/tag/v0.8.1). The Companion and Mesh have a signed v0.8.1 as well (both versionCode 22). The previous signed release is [v0.8.0](../releases/v0.8.0.md), versionCode 112.

**Open: physical test of everything since v0.6.7.** [First start and help](../technical/help-and-first-start.md), [film series](../technical/film-series.md), [external collections](../technical/external-discovery-collections.md), [swiping together](../technical/live-swipe.md), [streaming to a TV](../technical/stream-to-device.md) and [trailers](../technical/companion-trailers.md).

**v0.6.19, versionCode 99.** Synchronizing from the detail view never worked on the owner's phone and tablet. It now shares the metadata a device has, without manual confirmation; pairing by touch or one scan is in Mesh v0.6.0-alpha. Physical retest is open.

**v0.6.18, versionCode 98.** Corrections from the owner's phone test of v0.6.17: rails failed to load, playback stopped with error 2004 and trailers had no full screen. Physical retest is open.

**Development line: 24 December 2026 — v0.6.17, versionCode 97, on `develop`.** Trailers through the Companion, the cinematic interface and grouped settings are integrated with all required checks green. Physical phone acceptance is open for v0.6.14 to v0.6.17. No release has been made from it. [Current roadmap](roadmap.md).

## Product vision

Product direction (owner decision, 22 December 2026; since 28 December 2026 the separate add-on [Offline Travel Cinema](../technical/offline.md) may keep titles for the road): StreamCore is an IPTV Media Library, not a media downloader, Plex/Jellyfin/Silo-style server or content provider. Its selling point is a feature-rich IPTV streaming experience with automation, rich optional metadata, control over viewing and local-first, privacy-preserving multi-device optimization. Core stays generic and independently usable; F-Droid AntiFeatures motivate separately optional service integrations, not a guarantee of acceptance. No advertising, tracking or paid feature gates. Planned multi-device knowledge coordination must minimize duplicate provider/API calls and respect quotas. Earlier offline-media download/self-hosted server ideas are not current product scope; do not implement or advertise them without a new explicit owner decision. Roadmap features may be featured prominently as planned, never as released.


![Current architecture, v0.6.16 development](../diagrams/system-map-v0616.svg)

## Baseline and technical scope

| Area | Implemented baseline / technical record |
| --- | --- |
| Providers, catalog, playback | Authorized user-configured sources, batched import, transactional active generation, Room/Paging, encrypted sensitive URLs and credentials, native Media3 player. [Architecture](../technical/architecture.md), [async catalog](../technical/async-catalog.md), [advanced player](../history/advanced-player.md), [catalog management](../history/catalog-management.md). |
| TV and streaming | Persistent country/group filters, EPG, immersive details, import diagnostics. [TV navigation](../history/tv-immersive-diagnostics.md), [import performance](../history/import-performance-and-compact-scores.md). |
| Metadata | Generic opt-in IPC, approved local cache, remembered matching, provider-neutral Core, independent companion. [Metadata](../history/metadata-extension.md), [headless IPC](../technical/headless-ipc.md), [matching](../history/intelligent-matching.md). |
| Identity | Bounded PMII, persisted logical memberships, evidence revalidation, specific stream selection. [PMII](../technical/progressive-identity-index.md), [grouped catalog](../history/grouped-catalog.md). |
| Catalog experience | Seamless (other modes historical), scoped invalidation, four display layouts, viewport priority, return anchor, optional foreground enrichment. [Resource management](../technical/resource-management.md), [Seamless](../technical/seamless-catalog.md), [continuity](../technical/catalog-continuity.md). |
| Verification | 100k synthetic catalog regression coverage; original CI at 9b4e7e3 passed full non-debug build, neutrality, companion and security checks. Physical UAT is limited to the recorded owner tests. [Integration acceptance](../history/integration-acceptance.md), [UAT](../history/uat-v0512-2026-12-18.md). |

## Roadmap and priorities

Development code 57: [automatic poster matching](../technical/automatic-poster-matching.md) and [compact Time Machine cards](../technical/catalog-time-machine.md). More permissive bounded visual identity decisions, metadata reuse, diagnostic menu; Room 15 unchanged, PMII algorithm 4. Code 56 exact feature CI green; code 57 pending verification. Title-level Time Machine availability and real-source reconciliation remain open.

[Detailed backlog, acceptance criteria and engineering work](product-backlog.md) · [Change history](../../CHANGELOG.md). Advanced Live TV moved to v1.1 or optional extensions. Voluntary support now occupies v0.8. Earlier 0.5.5 experimental numbering is historical.

| Milestone | Scope and dependency |
| --- | --- |
| 0.5.12 consolidation/release | Owner-accepted historical milestone; superseded by signed v0.5.15. Four original grouping options remain historical. |
| 0.5.13 Smart Playback | [Smart Playback](../technical/smart-playback.md) on a separate feature branch, code 34. Seamless only, direct play, optional detail integration, local version recommendations and manual override. Requires its own device acceptance. |
| 0.5.14 Catalogus tweaks | [Catalogus tweaks](../history/catalogus-tweaks.md), code 35 verified; code 36 consolidates matching settings on a clean fix branch from code 45. Both code 36 CI workflows passed; device acceptance pending. |
| 0.5.15 Automatic Poster Matching | [Scope](../technical/automatic-poster-matching.md), codes 37/38 CI verified; code 39 aligns banner variants and cross-checks existing groups. Signed code 39 CI, signing and emulator upgrade passed; full physical acceptance open. |
| 0.6.x Personal Library | [Owner-directed incremental roadmap](personal-library-roadmap.md): Playback Continuity, Seamless Failover, Watch State, Series Intelligence, My Library, Time Machine, Profiles, Trailers/Extras & Companion Experience, Backup and Consolidation (older Offline Cinema download concept superseded by current IPTV streaming scope). Owner authorized 0.6.1 after corrected code 41 CI passed. Code 42 passed both applicable workflows on d0a9094; owner authorized proceeding without its physical UAT. v0.6.2 code 43 CI green on 0e7a58a; owner authorized proceeding without UAT; v0.6.3 code 44 CI green at 9d2baff; owner authorized Core foundation before 0.6.4 without physical UAT. [Pre-0.6.4 Core foundation](../technical/core-foundation.md) on `chore/v064-core-foundation`; CI green at 2558f26; owner authorized [v0.6.4 My Library](../technical/my-library.md) (code 45) without physical UAT. Code 45 CI green at cd3a56b; owner feedback correction code 48 on a clean fix branch from code 45; CI pending. No feature renumbering or add-on development. Later phases provisional. |
| 0.7.0 Discovery | Local and optional integration-powered discovery, swipe-based individual/mutual selection, explicit consent and generic Core boundaries. |
| 0.8.0 Voluntary support | Delivered in v0.8.1. Optional, unobtrusive support; no payment SDK, advertising, tracking or paid feature gates. [Core neutrality](../technical/core-neutrality-and-support.md). |
| 0.9.x TV guide and synced profiles | [Scope](roadmap.md#planned-v09x-tv-guide-and-synced-profiles). Owner decision, 28 December 2026. |
| 0.10.0 Player refinements and statistics | Playback robustness, import statistics and user control. |
| 0.11.0 Release preparation / Android TV | Adaptive navigation, accessibility, distribution readiness and reproducibility. Moved from 0.9.0. |
| 1.0.0 Stable | Compatibility/governance, repeatable signed releases and validated quality targets. |
| 1.1.0 Advanced Live TV/EPG | Deferred DVR/timeshift/multiview evaluation as separately scoped optional functionality. |
| 1.2.x Distributed Stream Intelligence & Knowledge Orchestration | [Dedicated release train](distributed-stream-intelligence-roadmap.md): local Deep Stream Inspection, optional Synced Devices Mesh, distributed deduplication and provider/account quota governance, generic companion lookup coordination and shared technical intelligence. Gated by real-source integrity acceptance; no v1.0 blocker. |
| 1.3.x Family Controls & Statistics | [Dedicated release train](family-controls-statistics-roadmap.md): profile authentication/PIN, centralized family eligibility, family management and profile-isolated statistics; optional authenticated policy distribution. Moved from v0.6.7 by owner. |

Do not infer completion of planned work from this roadmap. Open: global unique title paging beyond bounded windows; further device/provider coverage; signed physical upgrade/data preservation; dependency and licensing/source provenance review; F-Droid recipe/AntiFeatures review, no guarantee of acceptance; periodic audit operational monitoring. The owner selected Seamless for v0.5.13.

## Definition of Done / governance

![Delivery governance](../diagrams/release-governance.svg)

1. A versioned feature branch with reviewed design/specification, tests, no credential data and generic Core.
2. Applicable CI gates success on the exact tested source: lint/unit/neutrality, emulator integration, independent companions and release variant where required; mandatory source/history and pre-upload artifact security scans.
3. Record owner physical UAT (test-by-test, scope and limitations) or explicit owner GO without physical UAT for development integration. Main remains the published lineage, not a rolling development branch.
4. Integrate histories through PR; no force push, no tag mutation, no silent test removal. Keep historical branch heads in the [branch index](../branches.md).
5. Release branch only; same-commit full push CI, owner-controlled protected environment, certificate and previous release upgrade, final artifact scanning. Do not confuse a non-debug unsigned candidate with a distributable APK. [Release checklist](../release-process.md).
6. Update concise README, changelog, project plan, specs and local SVG diagrams; link exact tests and artifacts. Historical documentation retained on frozen refs; do not imply old downloads are current.

## Technical and visual documentation

[Visual index](../diagrams/README.md) · [AI/fork maintainer guide](../../AGENTS.md) · [Versioning](versioning.md) · [CI quality matrix](ci-policy.md) · [Continuous security](../continuous-security.md) · [Pre-publication checklist](../history/pre-publication-security.md) · [Store publishing](store-publishing.md) · [Signing](signing.md) · [Acceptance history](../history/acceptance.md).

Earlier plans, baseline measurements and detailed historical proposals remain readable at [pre-consolidation main e02edfa](https://github.com/onassau/StreamCore/blob/e02edfaee4fb4014e72fd1538cb28139fb43fe56/docs/project-plan.md) and the [v0.5.12 development snapshot](https://github.com/onassau/StreamCore/blob/4459e5f86562c4db8c800fd5bef5d45aa410206e/docs/project-plan.md); see CHANGELOG for verified version history. Neither historical document overrides the current accepted baseline or explicit owner decisions.

## Branch governance transition — 20 December 2026

[Current branching strategy](../branches.md) and [verified archive inventory](../governance/archive-plan.json). Main remains the published v0.5.15 baseline. Develop is initialized at verified v0.6.4 code 48 (`9cd7a60`); exact push CI green, physical UAT not performed. Branch retirement and proposed rulesets require separately confirmed execution, not assumed complete. No new feature or signed publication is authorized by this governance change.

## Development increment v0.6.5

[Catalog Time Machine](../technical/catalog-time-machine.md), code 49: source/type-scoped atomic delta publication, retention, local history and optional startup sync. Owner GO without physical UAT of v0.6.4; Push CI green on d8cbcac. PR #14 merged into develop at 5dbdf46, both exact merge push workflows green. Owner GO without physical UAT. Main remains signed v0.5.15.

## Development increment v0.6.6

[Personal / User Profiles](../technical/local-profiles.md), code 50: local profile directory and isolation, source administration permissions and fresh profile sessions. PR #15 integrated at 291ddf46; exact merge [Android CI](https://github.com/onassau/StreamCore/actions/runs/50631792479) and [integration](https://github.com/onassau/StreamCore/actions/runs/50631792451) green. No new add-ons or release.

## Stream import integrity gate — 20 December 2026

Owner requires real-source validation and reviewed legacy duplicate reconciliation before Synced Devices Mesh or Community Companion implementation. See [stream import integrity](../technical/stream-import-integrity.md) for the initial movie gate, diagnosis and acceptance criteria. No synthetic green build alone closes the gate.

Code 51 exact movie admission push CI green at 85acabd; code 52 owner-only local movie audit push CI green at c098cba, integrated via PR #17. The real-source and safe reconciliation gate remains open.

[20 December feedback — Core presentation and outstanding acceptance](../history/feedback-2026-12-20.md)

Code 53 compact Core UX passed both exact push CI gates and integrated via PR #18. Code 54 focuses on [intelligent catalog search](../technical/intelligent-search.md); provider language claims, reversible normalization rules, variant summaries and Time Machine redesign follow separately. Real-source reconciliation remains a mandatory gate before add-on implementation.

### v0.6.6 code 58 — canonical local matching

Owner requested universal matching on the existing feature branch, before accepting v0.6.6. See [policy and physical acceptance](../technical/automatic-poster-matching.md#v066-code-58--universal-local-reconciliation). Build 57 Android #245 and integration #195 passed. Code 58: independent provenance, bounded catalog-wide bucket discovery, local reconciliation and diagnostics. Do not merge to develop or start v0.6.7 until exact CI and owner physical acceptance.

Code 59 exact source [f252f28](https://github.com/onassau/StreamCore/commit/f252f28aefc72d8564c4f2b4a06fa110331a11e3) passed Android #247 and integration #197 (83 device tests). [UAT debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50693515037/artifacts/17394180755). Physical owner acceptance remains open; signed release not authorized. This evidence-only documentation revision does not alter application/test source.
