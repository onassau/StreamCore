# Temporary grouping presentation experiment and immersive details

Owner feedback 2026-12-16. Planned, not implemented. Baseline 0.5.7 commit 27aa496: PMII runs during browsing, publishes validated local relations, and Room invalidates SQL paging/counts; grouped/raw toggle exists. There is no separate presentation timing strategy. All modes below reuse the same conservative PMII matcher, persistent reviews and eligibility predicates. No additional external lookups or stream probes.

## Delivery

- 0.5.8 TV Navigation & Browse UX: restore immersive full-details artwork as a visual regression correction, alongside existing TV scope. Keep compact stream chooser lightweight. Preserve all per-version actions and safe insets.
- 0.5.9 Configuration & Resource Management: temporary experimental grouping presentation selector with three modes. Compare on real catalogs before selecting a permanent strategy.
- 0.5.10 Integration & Acceptance: record comparative measurements, owner decision, and remove unused strategy code, configuration and instrumentation (or defer removal to next available patch if acceptance requires more testing). Retain raw/ungrouped browsing as independent useful feature unless owner decides otherwise. No version shift.

## Grouping presentation experiment

Settings > Experimental > Catalog grouping, visible for Movies and Series only. Persist mode across restart. Existing grouped/raw switch remains independent. Default is baseline live SQL; changing strategy starts a new browse presentation session, preserving eligible query and anchor where possible.

| Mode | Presentation | Counting |
| --- | --- | --- |
| Live SQL | Current filter-first SQL grouping, immediate Room paging/count invalidation after validated publication. | Exact logical and physical counts from same predicate set. |
| Live UI | Keep physical paging (bounded loaded window), project currently loaded rows through the already validated logical membership, collapse matching loaded cards in place. Never use distinctBy(title), request additional pages merely to find duplicates, or maintain an unbounded Compose-side catalog. Preserve physical page keys, logical anchor, stable representative and explicit stream selection; a group can span pages. | Physical total is exact; loaded logical count is explicitly labelled as partial, never represented as catalog total. If an exact catalog logical total is available from shared SQL, label it separately. |
| Deferred | Use a stable publication snapshot for the current browse session. Positive new relationships are recorded continuously but only enter the displayed grouped query after explicit refresh/reopen or a deliberate new query session. Do not fetch network metadata or resync merely to apply grouping. | Logical count and paging refer to the same snapshot; indicate that new matches are available. |

Safety overrides experiment: all modes honor hard-hidden/disabled sources, source changes, known conflicting evidence, explicit rejection and changed identity immediately. Deferred means delay *new positive grouping*, never delay invalidation of unsafe relationships or visibility changes. In live UI, maintain a map of current validated logical memberships, no merge based solely on title and no persistent duplicate matching engine. Unloaded variants remain selectable through revalidated local details, including opt-in outside temporary filters. No guessed language/edition. Bound memory by paging window and release stale UI projections. Stable ID/offset anchor restoration is best effort; compare jumps explicitly. No external API or playback differences between modes.

## Immersive full details

Source audit: v0.5.4 MediaDetailsDialog calls DetailsBackdrop directly near the top of its scroll content. By v0.5.6 (24d5ad1), it is conditional inside collapsed DetailSection("Artwork"); 0.5.7 retains that layout. This is a playback-first UI regression in presentation, not evidence that backdrop data was removed. Restore prominent automatically visible backdrop as part of the full detail header: full-width landscape art, crop with intentional focal point, subtle surface gradient/scrim for readable foreground title/poster/year/rating; keep the original poster distinct. Header scrolls normally, no large fixed footer, stream actions immediately below, no duplicate collapsed Artwork section for the primary backdrop. If no valid cached backdrop, use existing poster/provider artwork or neutral surface without empty image area or new mandatory fetch. Reuse existing generic MetadataVisual/decoded bounded artwork, cancel stale decode on identity change, no provider-specific strings or URL behavior in Core. Compact chooser can keep smaller poster header to prioritize playback. Ensure readable large fonts, contrast, gesture/three-button insets, orientation and no art-induced layout thrash. No new UI action required to reveal primary backdrop.

## Comparative acceptance

Use same catalog, enabled sources, filters, sort, viewport and PMII seed for all strategies; run cold and warm scenarios. Capture physical count and logical count separately, time to first useful page, time from valid relation publication to visible grouping, frame jank, p50/p95 paging/scroll latency, memory, number of refreshes, unexpected anchor displacement in pixels/items and duplicate/missing cards across page boundaries. Include 100k+ fixture, rapid scrolling, 2+ streams across pages, explicit reject while browsing, changed generation, hidden source, user refresh, grid/list and restart. Never claim exact loaded-window logical total. Record user preference separately from automated data and compare quality tradeoffs. All modes must preserve direct physical playback and favorites/history. Remove experiment on owner choice; do not retain three permanent engines.

Artwork acceptance: backdrop visible without tapping a disclosure when cached; poster/title/rating legible; no duplicate primary artwork panel; stream buttons accessible without fixed clipping; offline/no-art fallback; compact chooser remains compact. Capture device screenshots for UAT. Core-neutrality and existing gates remain required.


## Owner feedback — import performance and compact scores

0.5.8 includes an import-throughput investigation (reported v0.5.6 regression; PMII and sync share the catalog mutex, causality unproven) and shared compact catalog rating/vote formatting. Instrument and compare before optimizing; preserve full detail ratings and exact stored values. [Investigation and acceptance](import-performance-and-compact-scores.md).


## 0.5.8 artwork implementation

Shared metadataCardText uses a star plus one decimal without /10 on list/grid, compact localized vote counts (0–99 exact, >=100 k, >=999950 m), half-up rounding, no trailing decimal zero. Exact counts and /10 stay in the full header and accessibility label; no storage or sorting changes. The full detail header automatically displays the existing bounded cached landscape backdrop with crop and surface gradient above poster and title/rating. Compact chooser skips backdrop; no cached art uses the existing poster/provider-art fallback. Primary Artwork disclosure removed. Individual stream actions, local reviews and safe navigation insets preserved.

Grouping strategy experiment remains planned for 0.5.9. [Implementation](tv-immersive-diagnostics.md).
