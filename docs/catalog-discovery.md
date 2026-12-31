# Catalog discovery · v0.6.10

<img src="images/showcase/en/cinema.webp" alt="Your list, now a cinema. Rows of posters, a featured film and the series." width="100%">

Rows by channel, rows by genre, or everything in one list. Films and series each remember what you chose.

Since v0.6.16 a profile without a stored choice starts in channel mode, with a [billboard](cinematic-interface.md) above the rails.

![Catalog discovery modes](diagrams/catalog-discovery.svg)

Movies and series each remember a separate display mode. The circular view button to the right of filters opens: **Alles onder elkaar**, **Gegroepeerd per kanaal**, **Genres**. Flat mode preserves the four existing card sizes. Other modes use horizontal poster rails with standard actions, details and stream selection. Channel mode merges language-tagged category names and the new-release/cinema aliases. Genre mode combines provider category labels and exact local retained metadata genres; unknown titles remain reachable. Edit genre labels, aliases, and ordering via the mode menu. Rules are local to the active profile; no external service required.

Since v0.7.0 [external and own collections](external-discovery-collections.md) are rails too. Every rail opens in full, can be swiped, and has its place and visibility in **Categorieën beheren**, per display mode.

Since v0.8.2 a search shows a title in one genre at most: the first genre of its metadata that has a row, otherwise the row with most of its versions. A provider category counts as a genre only when its name says nothing else ("Action & Adventure", not "Studio Family"). All other categories may repeat a title.

## v0.9.2 · New and popular first

Since build 151 the standard order of films and series is **Nieuw en populair**. Before that, rows stood in alphabetical order, and so did the series in them: Xtream sends the date of a series as `last_modified`, not as `added`, and only `added` was read.

| What counts | Share | Where it comes from |
| --- | --- | --- |
| Added or renewed by the provider | 40% | `added`, for series `last_modified`; halves every 45 days. Without a date the year takes its place |
| Year of release | 35% | Halves every three years, so an old title that was uploaded yesterday does not lead |
| Popular | 25% | Number of votes in descriptions that this device already has, compared within one source. Unknown counts just below the middle |

- **Rows** follow the ten best titles in them. Linked channels stay in front, and "Overig" at the end.
- **Featured titles** come from the best of all rows that are shown, then from the top of the first rows.
- **Fixed while on screen.** The moment, the votes and the score of every title are set when a list opens. Metadata, scores and bundles that arrive later move nothing; a synchronized source does, because it brings new dates.
- **Your choice wins**: another sort order, rows that were moved in **Categorieën beheren**, and a genre list of your own. Hiding a row is not moving one.
- **One long list** (**Alles onder elkaar**) has the newest first and does not weigh votes.

## Architecture

An independent local SQL discovery projection applies the existing physical browse predicates and current identity publication lease. It returns lightweight locators, not encrypted media payloads. A confirmed bundle is listed once per rail, potentially in multiple rails; counts describe the full eligible bundle, not just the active rail. When bundling is disabled each physical stream retains a separate card. No new matching policy, network request, IPC, or schema migration. Genres use retained locator-bound metadata and provider labels; not every title has known genres. The rail index is built off the UI thread, retained while switching in a browse session, and refreshed on bounded intervals; poster payloads are read only as cards compose. The existing flat pager is unchanged. Existing opt-in viewport enrichment uses a bounded set of composed rail cards.

## Acceptance

- Movies and series, all three modes; independent preference retention.
- NL/EN/MULTI variants of a provider category merge; cinema and new-release aliases merge. Genres can be edited, reordered, removed and restored.
- Confirmed bundles appear once per rail; unrelated titles stay independent; hidden/excluded source streams never become selectable.
- Search, source, sorting, year, favorite and known metadata filters remain active. Detail navigation returns to the rail.
- Verify with 100k+ real/synthetic entries, cold and warm view switches, horizontal scroll and first-poster latency on physical Android hardware. No latency or physical acceptance measurement is claimed yet.
- Signed release requires existing same-head gates, signing approval and upgrade verification.

## v0.6.12 correction

Channel mappings are user-managed from **Kanalen beheren**: create a display channel, enter aliases or select actual provider categories, reorder or remove mappings. Exact category mappings take precedence over language-neutral aliases; unmatched categories remain visible. Mappings are stored locally per profile and shared by movie and series views.

The original category loader incorrectly used the optional background-read gate. Explicit category browsing now has its own cancellable read-only WAL projection, independent of that gate and Room's optional queue. SQL scans eligible locators once and joins only valid identity publications; Kotlin reduces variant counts, including eligible canonical search peers. No decrypted payloads enter the index. Existing physical visibility, provider, watch, metadata and search predicates remain enforced. First load is bounded to 12 seconds with an independent 15-second UI watchdog; a failed initial read shows retry rather than an indefinite spinner. Existing local genres are retrieved independently. Physical performance and signed upgrade still require verification.

## v0.6.18 correction

The owner's phone showed "Categorieën laden mislukt" in channel and genre mode. `SQLiteCursor` runs the complete statement again for each cursor window it fills, and the default window is 2 MB. Measured on a synthetic catalog of 100,000 films with desktop SQLite: 0.8 seconds for one pass and 14.9 seconds when emulating the repeated windows. A phone is slower, so the 12-second limit always expired. In-memory test databases use another path, which is why no test found it.

The projection now uses one larger window (128 MB of address space, 32 MB on 32-bit devices, of which only used pages take memory). A first read may take 45 seconds and the watchdog 60. The refresh interval is twenty times the last read, between 15 seconds and 5 minutes. A device test reads 24,000 titles from a file database in order. Phone latency is not measured yet.
