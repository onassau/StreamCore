# Logical catalog entries — planned v0.5.5.5 increment

Owner feedback 2026-12-15: repeated series such as Bunt, Tantara, Salish's 12 Games of Christmas and Blade Runner 2099 appear as separate NL/MULTI provider variants. Goal: one catalog card per confidently identified film/series, with all eligible streams selectable in the detail view. v0.5.5.4 already discovers and labels local variants in details; it does not collapse the grid/list. No grouping implementation in the repair.

## Proposed design

- Separate logical presentation identity from physical source/item/stream IDs. Preserve provider rows, URLs, history, favorites, visibility, season and episode mappings. Never rewrite a provider catalog or delete a duplicate stream.
- Strong grouping: identical validated opaque metadata identity and compatible kind/year; absent metadata, exact normalized title plus consistent known year is a provisional group, explicitly labelled and reversible. Unknown/conflicting year or incompatible known identities remain separate. No fuzzy title-only automatic grouping. An approved match on one variant must not silently overwrite another.
- Apply active source, country/group, hidden-item, search, date, favorite and metadata predicates to individual rows before grouping. Select a deterministic representative among eligible variants; consistent ordering and logical item count before Paging, not distinctBy on loaded pages. Keep raw stream count separately. Do not select a hidden/excluded source implicitly.
- Group card shows clean title, year, rating if available, number of eligible variants. Single tap opens details for a multi-version entry; user chooses stream or series version. Keep a setting to show individual streams. Shared descriptive metadata may be reused only for validated equivalent identities, without additional API calls merely to deduplicate.
- Series selection opens the selected provider's season navigation, not a merged episode list; episode-level variant matching is later work. Retain per-stream favorites and history until explicit personal library model in v0.6.
- TV/EPG stays separate; channel names and IDs are not film/series identities. Explore optional safe group-prefix display rule only with provider examples and regression fixtures; avoid deleting meaningful brand names.

## Acceptance

One Bunt 2026 card with both eligible NL/MULTI versions; distinct 2012 and 2025 titles remain distinct; no merging when known IDs conflict; country exclusions cannot be bypassed by selecting a grouped stream; pagination and count agree across boundaries and sorts; 100k fixture and no new API calls; reversible view; existing watch/favorite/stream IDs preserved. Test grouping off/on, same-title remakes, unknown years, conflicting metadata, source disable, visibility and filter combinations. Owner physical acceptance required.