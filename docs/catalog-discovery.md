# Catalog discovery · v0.6.10

![Catalog discovery modes](diagrams/catalog-discovery.svg)

Movies and series each remember a separate display mode. The circular view button to the right of filters opens: **Alles onder elkaar**, **Gegroepeerd per kanaal**, **Genres**. Flat mode preserves the four existing card sizes. Other modes use horizontal poster rails with standard actions, details and stream selection. Channel mode merges language-tagged category names and the new-release/cinema aliases. Genre mode combines provider category labels and exact local retained metadata genres; unknown titles remain reachable. Edit genre labels, aliases, and ordering via the mode menu. Rules are local to the active profile; no external service required.

## Architecture

An independent local SQL discovery projection applies the existing physical browse predicates and current identity publication lease. It returns lightweight locators, not encrypted media payloads. A confirmed bundle is listed once per rail, potentially in multiple rails; counts describe the full eligible bundle, not just the active rail. When bundling is disabled each physical stream retains a separate card. No new matching policy, network request, IPC, or schema migration. Genres use retained locator-bound metadata and provider labels; not every title has known genres. The rail index is built off the UI thread, retained while switching in a browse session, and refreshed on bounded intervals; poster payloads are read only as cards compose. The existing flat pager is unchanged. Existing opt-in viewport enrichment uses a bounded set of composed rail cards.

## Acceptance

- Movies and series, all three modes; independent preference retention.
- NL/EN/MULTI variants of a provider category merge; cinema and new-release aliases merge. Genres can be edited, reordered, removed and restored.
- Confirmed bundles appear once per rail; unrelated titles stay independent; hidden/excluded source streams never become selectable.
- Search, source, sorting, year, favorite and known metadata filters remain active. Detail navigation returns to the rail.
- Verify with 100k+ real/synthetic entries, cold and warm view switches, horizontal scroll and first-poster latency on physical Android hardware. No latency or physical acceptance measurement is claimed yet.
- Signed release requires existing same-head gates, signing approval and upgrade verification.
