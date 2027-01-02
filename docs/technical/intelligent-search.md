# Intelligent catalog search · v0.6.6 code 54

[Handbook](../README.md) · How to use it: [Searching](../features/search.md)

*Changed since, in build 163: other titles come from every stored description, not from the last 1,000, and the year of the evidence is compared inside the query. [How it works now](data-and-battery.md#v093--everything-that-is-stored-counts-build-163).*

You remember half of the title, or only the English one. Type it in any order and find the film once.

*Changed since, in v0.9.4: suggestions and results per kind come from [one search engine](#one-search-engine-v094), next to the filtered lists that this page describes.*

## One search engine (v0.9.4)

![Type two letters, get one answer in groups, open the film or the person](../diagrams/tour/search-one.svg)

Every screen asks [`SearchEngine`](../../app/src/main/java/nl/streamcore/SearchEngine.kt) one question and gets all groups in one answer: channels, programmes, movies, series, cast and crew. Why it works this way is in the [design](../development/search-suggestions.md).

- **What it searches.** The cards that the rows also show, one per bundle, with every name of their versions; the titles and people in the [stored descriptions](data-and-battery.md#v093--everything-that-is-stored-counts-build-163); and remembered matches. Programmes are looked up in the guide itself.
- **In memory only.** [The index](../../app/src/main/java/nl/streamcore/SearchIndex.kt) is made when you first search and dropped when memory runs short. Nothing new is written to storage: no table and no migration, and names of people are nowhere readable on the device.
- **Up to date.** A change in the catalog or the descriptions makes a new index, at most once in ten seconds. A source or group that you hide takes effect at once: the old index is dropped before anything is shown.
- **Ranking.** Four levels: the exact name, the start of the name, the start of a word, inside a word. An article in front may be left out. When equal, the title with more votes goes first, or the person with more titles. Groups follow the level of their best hit, then the tab you are in.
- **The full list of a kind** is the filtered list below, with its views and filters.

Measured on a computer with 80,000 invented titles and 198,600 people: 20 to 35 ms per question, and 0.7 seconds to make the index, without the time to read the database. Not measured on a phone.

Guarded by tests of the [ranking](../../app/src/test/java/nl/streamcore/SearchIndexTest.kt), of [a real database](../../app/src/androidTest/java/nl/streamcore/SearchEngineDeviceTest.kt) and of [the whole app](../../app/src/androidTest/java/nl/streamcore/TabViewUiTest.kt).

## Primary category first (v0.9.5 development, build 182)

The owner did not accept the cold-start delay of the combined index. [Search stages](../../app/src/main/java/nl/streamcore/SearchStages.kt) publish fixed zero-result groups, start the active category's scoped SQL selection first, then allow secondary lanes to work independently. This is the existing catalog projection: no new table, unvalidated alias, network lookup or speculative bundle. Title groups preserve the published presentation key, eligible peer count and existing metadata card rendering. Approved aliases use the very same evidence and query keys as the full filtered pages; stored vote ranking is applied when available.

The credits index remains local and is built only for the people lane, not in advance when the field receives focus. A programme search does not await that index. A new query cancels the previous lanes, and a failed lane keeps the other results usable. Warm metadata aliases may not be present in the first native result; they are added when ready. The [staging tests](../../app/src/test/java/nl/streamcore/SearchStagesTest.kt) assert ordering, independent completion and cancellation; real database tests cover visibility and approved alias selection. The indexed projection can still scan a large category. The near-instant target is not a measured physical-device pass.

## The filtered lists (v0.6.6)

![Local query and filter pipeline](../diagrams/intelligent-search.svg)

- Search in any order, case- and accent-insensitive: `potter harry`, `Harry Potter vuurbeker`, `goblet vuurbeker` (when both titles are present in approved local evidence). All terms are required; substrings remain useful for incomplete typing. Compact exact matching and the existing identity normalizer are unchanged.
- The ordinary catalog, count, seamless grouping and detail eligibility share the same search predicate; existing source, country, group, visibility, year, added-date, favorites, watch and metadata filters remain conjunctive. Watchlist/favorites use the same search; EPG and stored history use native title terms. History translations and cross-work alias propagation are not implemented here.
- At most 24 distinct terms from 256 query characters are evaluated for token matching. SQL evaluates terms in scoped, indexed catalog partitions with Room paging; no all-catalog Kotlin load. Substring search is not an FTS inverted index and may scan the scoped rows. The existing 100k integration test exercises reversed terms.
- Aliases are read only from up to 1000 retained encrypted metadata cache stamps and compatible remembered matches. An alias matches the exact source/kind/id/raw title/release date and committed generation, with compatible year evidence. Aliases from conflicting saved external IDs, years or extension identities are excluded. The cache projection is rebuilt on generation/evidence changes, not each keystroke. No credentials, remote search, translated-title inference, or new add-on dependency. An evicted or unapproved alias is not guaranteed findable.
- No changes to identity keys, provider URLs, watch locators, grouping publication, catalog schema or migrations. A search result is never itself evidence of same-work identity or authorization to switch streams.

CI and physical acceptance are separate. Verify mixed-language terms on actual locally approved metadata, filter combinations, empty query, different installments, and navigation after alias arrival. Native full-catalog performance and retained-cache behavior require physical observation. Provider language recognition and reversible title-cleaning rules are next, not part of this increment.


## Code 60 — Search stability and latency

![Stable search publication](../diagrams/stable-search.svg)

Owner recording showed a fixed query alternating between results and a blank loading state. The alias projection previously emitted an empty list before every metadata evidence rebuild, changing the browse scope and recreating the pager. Code 60 publishes complete snapshots atomically and caches unchanged evidence by payload/match stamps and active generations. The unsearched paging flow is retained within the exact browse scope; a 180 ms typing debounce coalesces intermediate searches, while clearing bypasses that delay. Seamless no longer runs an unused physical count; logical count is deferred and uses the managed view. No new search schema: scoped substring queries can still scan rows. Verify time to first page, clearing, fixed-query stability under metadata changes and filters on physical device; no latency guarantee from synthetic CI.


Code 61: confirmed canonical groups spanning provider title languages are counted and summarized as one work when any otherwise eligible member matches a query. Physical source/group/profile/visibility/metadata filters still apply to every included member. Unknown or conflicting identity evidence does not expand search scope. Native physical paging remains bounded.


## Code 62 — Automatic lookup parity and clear search

Detail, visible-card and incremental background lookups use the same bounded candidate retrieval. If a year-filtered response does not contain a compatible exact title, retry without the retrieval year, **not** without the original ranking year. A returned candidate is not an approval. When automatic poster matching is enabled, visible cards now compare original provider evidence and independently confirmed peer posters, just as details and the incremental worker do. A changed known display title requires exact cleaned-title and strong full-poster evidence; arbitrary user-learned markers and contradictory years still require review. Artwork timeouts, failures and incomplete requests do not count as completed missing-poster evidence. The visible lookup rechecks cache state and the active physical locator before committing; explicit matches are not overwritten. The detail worker rechecks cache on acquiring the shared IPC lock.

Visible-card metadata remains opt-in and only runs on stationary visible movie/series items, not while scrolling. Metadata background matching is bounded and does not guarantee every singleton in the catalog is proactively queried. Both paths preserve the independent consent settings and do not change the generic IPC or add-on.

Search clearing uses a single accessible trailing action across catalog/EPG, library, groups, provider management, audit and manual metadata query. Clearing preserves browse filters and uses the existing search state path.

![Automatic lookup parity](../diagrams/automatic-lookup-parity.svg)
