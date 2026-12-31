# StreamCore visual guide

## Drawings of the README

![Three copies become one card](tour/seamless.svg)

Every section of the README, and every page for users, has one product panel and one drawing in this style, in English and Dutch. The drawings live in [tour](tour/) and come from `tools/explain.py`; the older ones were drawn by hand. The panels come from `tools/showcase.mjs`.

## Current system · v0.9.2 development

![StreamCore, your sources, your TV and the three optional add-ons](system-map-v092.svg)

[What works, and how we know](../what-works.md) · [Architecture](../architecture.md)

## v0.9.3 development

![How much of the time is left, per action](speed-v093.svg)

[What was measured and how it works](../speed.md).

## Before a release

![Four apps, one tested set](ecosystem-gate.svg)

[Ecosystem Integration Gate](../ecosystem-gate.md)

## v0.9.2 development

![What happens to the list on your screen](lists-that-stay.svg)

[Catalog continuity](../catalog-continuity.md#v092--one-solution-for-every-list)

![How a recognised title goes to its group](card-to-its-group.svg)

[Cards that change group](../catalog-continuity.md#v092--cards-that-change-group)

## v0.8.5 development

![How the counts under a person are made](cast-and-crew.svg)

[Cast and crew](../cast-and-crew.md)

## v0.7.0 development

![External collections](external-collections.svg)

[Design and acceptance](../external-discovery-collections.md)

## v0.6.17 development

![Settings groups, pages and add-ons](settings-navigation.svg)

[Settings navigation](../settings-navigation.md)

## System of v0.6.16 (unchanged in v0.6.17)

![StreamCore, your sources and the two optional add-ons](system-map-v0616.svg)

[Architecture](../architecture.md) · [Released v0.6.7 map](system-map-v067.svg)

## App screens

The screens in [images](../images/) come from the app's own code at v0.6.16 (settings: v0.6.17), rendered at phone size on a simulated Android 14 device with fictional sources, titles and artwork. They are not photos of a physical phone and prove no performance or device behavior. Replace them when the interface changes. Never use a real source, title or account.

## v0.6.15 development

![Trailer lookup and playback](companion-trailers.svg)

[Privacy, IPC and coverage](../companion-trailers.md)

## v0.6.14 development

![Bundle knowledge sync](bundle-knowledge-sync.svg)

[Contract, policy and tests](../bundle-knowledge-sync.md)

## v0.6.10 development

![Catalog discovery](catalog-discovery.svg)

[Specification and acceptance](../catalog-discovery.md)

## v0.6.7 development

![Priority execution](priority-execution.svg)

[Specification](../priority-execution.md)

## v0.6.6 development

![Automatic lookup parity](automatic-lookup-parity.svg)

[Search and metadata](../intelligent-search.md)

![Title and language recognition](title-language-recognition.svg)

![Reversible title rules](title-rule-lifecycle.svg)

[Specification and storage boundaries](../title-language-recognition.md)


![Personal profiles](local-profiles.svg)

[Specification](../local-profiles.md)

## v0.6.4 development

![My Library](my-library.svg)

[Specification](../my-library.md)

## Before v0.6.4 — Core foundation

![Core authority and optional capabilities](core-foundation.svg)

[Decision record](../core-foundation.md) · [Ecosystem target](personal-library-target.svg)

## v0.6.3 development

![Series Intelligence](series-intelligence.svg)

[Specification](../series-intelligence.md)

## v0.6.2 development

![Watch State & History](watch-state-history.svg)

[Specification](../watch-state-history.md)

## v0.6.1 development

![Seamless Failover](seamless-failover.svg)

[Specification](../seamless-failover.md)

## v0.6.0 development

![Playback Continuity](playback-continuity.svg)

[Specification](../playback-continuity.md) · [Future target architecture](personal-library-target.svg)

Start with the current system map above; the v0.5.15 map and flows below describe earlier versions. The [architecture](../architecture.md), [plan](../project-plan.md) and [owner test record](../uat-v0512-2026-12-18.md) distinguish behavior, future scope and verified results.

## User illustrations

The [English tour](../../README.md) and [Dutch tour](../nl/README.md) use [local illustrations](tour/) with fictional titles. Keep the guide, poster sizes, grouping example, version choice and player close to their descriptions. Keep internal diagrams, CI reports and release checks in the technical documentation. Distinguish upcoming features from the current signed download.

## Earlier system · v0.5.15

![Current system map](system-map-v0515.svg)

[Architecture](../architecture.md) · [User documentation](../README.md)

## Catalog modes and navigation

![Four modes and return flow](catalogus-tweaks.svg)

## Optional metadata

![Metadata pairing and cache](metadata-pairing-v0515.svg)

## Automatic Poster Matching · v0.5.15

![Local image evidence](automatic-poster-matching.svg)

[Scope and acceptance](../automatic-poster-matching.md)

## Smart Playback · current behavior

![Stream choices by language and previous playback](smart-playback-v0515.svg)

[Recommendation rules and manual override](../smart-playback.md) · [Device checks](../smart-playback.md#acceptance-on-a-device)

## Historical choice of modes · through v0.5.12

Only Seamless remains active in v0.5.13.

![Live SQL, Live UI, Deferred and Seamless](grouping-modes.svg)

[Catalog continuity](../catalog-continuity.md) · [Settings and budgets](../resource-management.md)

## Historical application baseline · v0.5.12

![Sources, local catalog, grouping, playback and optional integration](system-map-v0512.svg)

[Maintainer guide](../../AGENTS.md) · [IPC v2 contract](../headless-ipc.md)

## Prepare a release

![Release process and protected signing](release-governance.svg)

[Release checklist](../release-process.md) · [Quality gates](../ci-policy.md)

## Earlier diagrams by topic

The diagrams below describe individual increments. Design proposals and experiments remain as historical context. The three-mode comparison predates Seamless.

| Topic | Visuals |
| --- | --- |
| Automation | [Pipeline](ci-pipeline.svg) · [Quality matrix](ci-quality-gates.svg) · [Measurement protocol](integration-acceptance.svg) |
| Generic metadata | [Interactive v1](metadata-companion.svg) · [Earlier selection flow](companion-acceptance.svg) · [Design](seamless-metadata.svg) · [Headless v2](headless-ipc.svg) |
| Local metadata | [Filters](metadata-filters.svg) · [Extended fields](extended-metadata.svg) · [Matching](intelligent-matching.svg) · [Clean titles](clean-media-titles.svg) |
| Identity | [Logical entries proposal](logical-catalog-entries.svg) · [Progressive index](progressive-identity-index.svg) · [Grouped streams](grouped-catalog.svg) |
| Browsing | [Three-mode experiment](grouping-presentation-experiment.svg) · [Budgets](resource-management.svg) · [Seamless](seamless-catalog.svg) · [Scoped invalidation](catalog-continuity.svg) |
| Details and TV | [Playback-first](playback-first-details.svg) · [TV proposal](tv-and-stream-ux.svg) · [Navigation and diagnostics](tv-immersive-diagnostics.svg) |

## Maintenance

Keep readable high-contrast SVGs here with titles, descriptions, relative links and no scripts or remote assets. Use synthetic data for UI concepts and identify them as illustrations. Service-specific brands belong in add-on material. Update visuals alongside changes to architecture, data flow, navigation, security or delivery. Record tests separately from designs.

## Catalogus tweaks · v0.5.14 (development)

![Four display modes](catalogus-tweaks.svg)

[Feature scope and device acceptance](../catalogus-tweaks.md).

## Branching governance

![Development integration, release and immutable archives](branching-strategy.svg)

[Branch inventory and policy](../branches.md) · [Rulesets](../governance/rulesets/README.md)

## Catalog Time Machine · v0.6.5

![Atomic catalog generation delta](catalog-time-machine.svg)

[Specification](../catalog-time-machine.md).

## Stream import integrity

![Scoped movie endpoint admission](stream-import-integrity.svg)

[Diagnosis and acceptance gate](../stream-import-integrity.md).

![Owner-only movie catalog audit](movie-catalog-audit.svg)

## Compact Core presentation

![Compact shared presentation](feedback-ui.svg)

[Feedback register](../feedback-2026-12-20.md).

- [Intelligent search — local token and alias eligibility](intelligent-search.svg)

## Catalog Time Machine · v0.6.6 code 56

![Compact day view and technical diagnostics](catalog-time-machine-day-view.svg)

[Specification and open title-level scope](../catalog-time-machine.md).

- [Metadata priority and minimized work (code 65)](metadata-priorities.svg)

## v1.2.x — Distributed Stream Intelligence (proposal)

![Distributed inspection and enrichment coordination](distributed-stream-intelligence.svg)

[Roadmap and acceptance](../distributed-stream-intelligence-roadmap.md).

## Trailers, Extras & Companion Experience (planned)

[Architecture](trailers-extras-companion.svg) · [Scope](../trailers-extras-companion.md).

