# StreamCore product backlog

[Handbook](../README.md)

> **State now, 29 December 2026:** the [roadmap](roadmap.md) has the current order. This list is older; several open boxes are built since, such as the TV guide in v0.8.3 and v0.9.0. Current state: [What works, and how we know](../what-works.md).

The [current plan](project-plan.md) and [acceptance record](../history/uat-v0512-2026-12-18.md) govern sequencing. This is the detailed future scope carried forward from the pre-consolidation roadmap. M = Must, S = Should, C = Could within a proposed milestone. Checkboxes represent planned acceptance, even where an earlier increment provides part of a capability. A target is not authorization to start development.

## Earlier items to keep visible

- Code 55: [title and language recognition](../technical/title-language-recognition.md) implemented in development; verify real-source patterns, all four layouts, owner rollback and no regression of matching/progress before physical acceptance.

- [#1 Signed upgrades](https://github.com/onassau/StreamCore/issues/1) requires a same-key device update with provider data, favorites and resume state intact. Do not discard app data to turn a failed update into a pass.
- [#2 Guide interactions](https://github.com/onassau/StreamCore/issues/2) covers opt-out automatic guide refresh after TV sync, no overlapping imports and distinct current, future and past programme actions. Preserve manual refresh and the previous guide on failure.
- Confirm clean titles separately for TV and EPG. Keep raw source titles for comparison. Measure cold import and repeated sync on equivalent data, matching latency, cache reuse, actual index size, battery use and long-list stability. Compare all four strategies before choosing one. Keep the [100k measurement protocol](../history/integration-acceptance.md).
- Complete a paired positive end-to-end integration test, cancellation/process-death cases and a private live check. Validate the [generic companion protocol](../technical/headless-ipc.md) and service-specific rights independently.

## v0.6 — Personal Library & watch state

Pre-v0.6.4: [Core foundation and capability matrix](../technical/core-foundation.md) is the common design and implementation checkpoint. Add-ons, including Synced Device Knowledge, remain independently scoped.

See the [owner-directed detailed v0.6.x roadmap](personal-library-roadmap.md), including feature sequencing, restart/persistence and centralized settings rules, Seamless Failover, Catalog Time Machine, Offline Cinema, local profiles, generic extension contracts and guardian policies.

**Exit:** completion tested with short/long/unknown duration; old positions migrate without loss; no blind cross-version resume; local profiles are isolated; all authorized Core features function without extensions. Optional transport add-ons have independent lifecycles.

## v0.7 — Discovery Engine

v0.7.0 covers the list browser with presets, genre, period, sort and streaming service, local availability without sending the catalog, links to existing versions, detail pages, the watchlist, optional notifications, and swiping on one device. Remaining items are in the [phases](../technical/external-discovery-collections.md#phases). The boxes below are ticked after the physical test.

- [ ] **S** Individual or mutual swipe-based film/series selection, including age-appropriate lists and opt-in per-contact or household selection sessions through generic optional capabilities. [Design direction](personal-library-roadmap.md#v07x--discovery-and-shared-selection).

- [ ] **M** Separate Discover section within Movies/Series; presets: Popular, In Theatres, Coming Soon, New Releases, Top Rated, Hidden Gems, Critically Acclaimed, New on Streaming; TV: Airing Tonight, New Series, Returning This Week, Currently Airing, completed series.
- [ ] **M** Filters: watched/unwatched/all, local availability, genres, original language, release dates and type (theatrical/digital/TV etc.), country/region, certification, score range, minimum vote count, runtime range and keywords.
- [ ] **M** Sort by popularity, rating, release date and title, ascending/descending where supported; clear all, presets and saved preferences.
- [ ] **M** Generic streaming service and regional availability filters (only where licensed data exists via a separate extension); distinguish metadata availability from local provider availability.
- [ ] **M** Click a discovery result to populate the correct Movies/Series local search, preserving title/year; show available versions rather than implying all discovery items can play.
- [ ] **S** Match metadata IDs/title/year to local catalog automatically with ambiguity handling; filter available-only without sending the entire local catalog externally.
- [ ] **S** Release calendar with list/calendar toggle, date navigation and jump-to-today; actors, directors, production companies, providers and further discover API filters as supported.
- [ ] **S** Detail pages, local watchlist integration, optional notifications for newly available matching media.
- [ ] **C** Recommendations based on local preferences with explainable criteria; opt-in remote enrichment only.

**Exit:** correct distinction between discovery and available content, predictable filters/paging, bounded API calls, privacy and attribution reviewed, graceful offline mode.

## v0.8 — Support StreamCore (voluntary donations)

- [ ] Native, optional, localized support invitation with a subtle local coffee animation; no interrupted playback or repeated prompts.
- [ ] Generic support page in external browser after deliberate action; no payment SDK, tracking, ads, paid features or checkout inside Core. Donation destination requires owner approval and store review.
- [ ] Local-only dismissal/animation preferences, accessibility, reduced-motion and offline tests; no invented payment confirmation.

**Exit:** support is entirely optional, non-invasive and policy-reviewed; Core remains free and fully functional. See [support design and acceptance criteria](../technical/core-neutrality-and-support.md).

## v0.9.x — TV guide and synced profiles

Owner decision, 28 December 2026. See the [roadmap](roadmap.md#planned-v09x-tv-guide-and-synced-profiles).

## v0.11.x — Release preparation (was v0.9)

- [ ] **M** Android TV layout, D-pad focus/navigation, remote playback controls and adaptive phone/tablet/foldable UI; consider scope split if TV requires a separate target.
- [ ] **M** Stable signing, encrypted backup/restore, schema migrations, update testing from supported releases, reproducible build instructions and documented rollback.
- [ ] **M** Accessibility, offline/error recovery, battery/network behavior, large-catalog benchmarks and security review.
- [ ] **M** Release artifacts, changelog, SBOM, checksums, license/attribution, support and known limitations.
- [ ] **S** Final UX polish, localization, profiles and optional extensions not already completed.

**Exit:** release preparation passes agreed functional, security and performance gates with no unresolved release-blocking defects; final release-candidate validation follows v0.11.x, after the player refinements of v0.10.x.

## v0.10.x — Player and engineering refinements (deferred)

- [ ] Extended import statistics by source/type: last attempt, success, duration, imported counts and sanitized errors. Safe scheduling and diagnostics can be evaluated separately.

- [ ] Picture-in-Picture.
- [ ] Subtitle styling, subtitle delay and audio sync where supported.
- [ ] Configurable buffer presets and hardware/software decoder preferences.
- [ ] Extended diagnostics (dropped frames, connection timing and measured throughput).
- [ ] Intro/recap/credit skipping with reliable markers; configurable seek interval and additional aspect-ratio modes.
- [ ] Optional external player, casting to other brands than [LG](../technical/stream-to-device.md) and sleep timer after privacy and compatibility review.

**Exit:** agreed refinements validated, full release-candidate regression and security checks repeated. Optional items may be deferred further by the owner.

## v1.0 — Stable Release

- [ ] **M** Owner-approved production scope; full agreed UAT, regression suite and documented provider/device compatibility.
- [ ] **M** Stable versioning, migration/backup strategy, security maintenance process, signed release pipeline and release notes.
- [ ] **M** Maintainable codebase and documented operating limits; no unreviewed critical/high security issue or silent data-loss path.

Optional items do not automatically block 1.0 unless promoted to Must by explicit scope decision.

## v1.1 — Advanced Live TV & EPG (post-v1.0; optional extensions where appropriate)

- [ ] **M** True time-aligned EPG grid with sticky channels/time, Now & Next, quick zap, previous channel and favorite channels. The aligned grid with sticky channels and time is in development in [v0.8.3](../technical/tv-guide.md), favorite channels in it in [v0.9.0](../features/tv-guide.md#one-tab-two-views); the rest stays here.
- [ ] **M** Stream reconnect, channel change releases previous connection, no bypass of account quotas.
- [ ] **S** Programme search, EPG offset/timezone, multiple guide sources, manual channel mapping, mapping confidence and stale-guide indication.
- [ ] **S** Reminders, catch-up/archive and timeshift when provider and permitted playback capabilities support them.
- [ ] **C** DVR and scheduled recording if authorized; storage controls and connection accounting. Multiview only within source quotas and device resources.

**Exit:** plain/gzip EPG fixtures, timezone/DST and mapping tests, physical-provider guide and channel-switch acceptance, resource/connection lifecycle validation.

DVR, scheduled recording, timeshift and multiview may be separately installable extensions; basic TV and EPG stay in Core. No new v1.0 blocking scope.

## v1.2.x — Distributed Stream Intelligence & Knowledge Orchestration

See the [dedicated roadmap and acceptance matrix](distributed-stream-intelligence-roadmap.md). Planned increments: local DSI, Synced Device Knowledge technical result sharing, distributed job coordination, provider/account slot governance, generic companion lookup deduplication, Technical Intelligence and multi-device UAT. Core remains local-first; external credentials and quota rights are never pooled or distributed. Not a v1.0 blocker; no new add-on or feature implementation authorized yet.

## Engineering backlog alongside product milestones

Preserve the [original engineering checklist](https://github.com/onassau/StreamCore/blob/e02edfaee4fb4014e72fd1538cb28139fb43fe56/docs/project-plan.md#devsecops-and-engineering-maturity-roadmap). The initial private-repository assumptions have changed. See [active gates](ci-policy.md) for what runs today.

- M0–M1. Keep toolchain versions and test records reproducible. Add a verified wrapper, ownership and contribution guidance, issue/PR templates, component/priority labels and documented review rules.
- M2. Introduce Detekt, ktlint and Kover with measured baselines. Extend synthetic transport error cases, Compose coverage, device/API benchmarks and regression budgets. A hosted quality dashboard is optional after privacy review.
- M3. Maintain the pinned scanner, history and archive checks. Review dependency locking, license notices, vulnerability scanning, Dependabot updates, input boundaries and incident response. Inspect the runtime inventory independently of the dependency graph.
- M4–M5. Enforce release provenance and update testing. Exercise encrypted restore and recovery, track flaky tests, defects and recovery time. Keep automated repairs scoped, with tests preserved and explicit release approval.
