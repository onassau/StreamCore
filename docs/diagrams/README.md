# StreamCore — visual documentation

Reusable, version-controlled SVG diagrams for the project's architecture and engineering policies. These are source-controlled illustrations, not screenshots or test evidence.

## Risk-based pipeline

![Change classification, parallel applicable jobs and full release path](ci-pipeline.svg)

[CI policy](../ci-policy.md)

## Quality gate matrix

![Required checks for each change category](ci-quality-gates.svg)

[CI policy and text matrix](../ci-policy.md)

## Modular metadata architecture

![Independent optional metadata companion with explicit request, approved result and local cache](metadata-companion.svg)

[Metadata architecture and contract](../metadata-extension.md)

## Diagram maintenance

- Keep SVG source under docs/diagrams/ and embed using relative Markdown image links.
- Use readable labels, accessible title/description, high contrast, no remote images, scripts, fonts or external services.
- Keep diagrams synchronized with the implementation and ADRs. Distinguish planned capability, actual implementation, test evidence and acceptance.
- Retain generic Core terminology. Service-specific brands and details belong in add-on documentation only.
- Do not use phone screenshots of discussions as canonical project diagrams. Use fictional data for UI illustrations and label them as concepts, not screenshots.
- For significant architecture, security, CI/CD, data-flow or navigation changes, update the relevant visual(s) alongside the Markdown documentation in the same commit.

## Local metadata filtering

![Approved cache to paged catalog results](metadata-filters.svg)

[Metadata architecture and filter behavior](../metadata-extension.md). Development increment v0.5.3, validation pending.

## Extended metadata

![Extended metadata trust boundaries and explicit actions](extended-metadata.svg)

[Metadata architecture and optional fields](../metadata-extension.md). Core increment v0.5.4; verification and operational trailer handler pending.

## Companion acceptance flow

![Explicit lookup, result selection and second approval](companion-acceptance.svg)

Private acceptance candidate, CI and physical verification pending.

## Seamless metadata target flow

![One-time setup and Core-only matching](seamless-metadata.svg)

[Owner-approved v0.5.5 plan](../seamless-metadata-plan.md). First identity increment submitted; headless flow remains planned.

## Headless metadata service

![Headless metadata IPC v2](headless-ipc.svg)

[Protocol specification](../headless-ipc.md). Implementation submitted, validation pending.

## Intelligent matching and poster prefetch

![Matching flow](intelligent-matching.svg)

[Specification and acceptance gates](../intelligent-matching.md).

## Playback-first media details

![Playback-first details](playback-first-details.svg)

[Specification](../playback-first-details.md).

## Logical catalog entries (planned)

![Logical entries](logical-catalog-entries.svg)

[Design and acceptance criteria](../logical-catalog-entries.md).

## Progressive identity index (implementation)

![Progressive index](progressive-identity-index.svg)

[Specification](../progressive-identity-index.md). CI and physical measurement pending.

## Grouped catalog and stream selection

![Grouped catalog](grouped-catalog.svg)

[Specification](../grouped-catalog.md). CI and physical acceptance pending.

## TV navigation, immersive details and diagnostics

![TV and import diagnostics](tv-immersive-diagnostics.svg)

[Specification](../tv-immersive-diagnostics.md). Android and physical acceptance pending.

## Configuration & Resource Management

![Resource management](resource-management.svg)

[Specification](../resource-management.md).

## Integration & Acceptance

![Acceptance workflow](integration-acceptance.svg)

[Measurement protocol and decision gate](../integration-acceptance.md). Measurements and owner decision pending.

## Seamless catalog

![Seamless presentation flow](seamless-catalog.svg)

[Specification and acceptance](../seamless-catalog.md). CI and physical measurements pending.

## Catalog continuity

![Scoped identity invalidation and viewport priority](catalog-continuity.svg)

[Specification](../catalog-continuity.md).
