# Intelligent catalog search · v0.6.6 code 54

*Changed since, in build 163: other titles come from every stored description, not from the last 1,000, and the year of the evidence is compared inside the query. [How it works now](data-and-battery.md#v093--everything-that-is-stored-counts-build-163).*

<img src="images/showcase/en/search.webp" alt="Type it, find it. A film found by title, and its page." width="100%">

You remember half of the title, or only the English one. Type it in any order and find the film once.

![Type words in any order, all known titles are compared, one card is found.](diagrams/tour/search.svg)

Planned for v0.9.5: [one search for films, series, cast and crew](search-suggestions.md), with suggestions while you type.

![Local query and filter pipeline](diagrams/intelligent-search.svg)

- Search in any order, case- and accent-insensitive: `potter harry`, `Harry Potter vuurbeker`, `goblet vuurbeker` (when both titles are present in approved local evidence). All terms are required; substrings remain useful for incomplete typing. Compact exact matching and the existing identity normalizer are unchanged.
- The ordinary catalog, count, seamless grouping and detail eligibility share the same search predicate; existing source, country, group, visibility, year, added-date, favorites, watch and metadata filters remain conjunctive. Watchlist/favorites use the same search; EPG and stored history use native title terms. History translations and cross-work alias propagation are not implemented here.
- At most 24 distinct terms from 256 query characters are evaluated for token matching. SQL evaluates terms in scoped, indexed catalog partitions with Room paging; no all-catalog Kotlin load. Substring search is not an FTS inverted index and may scan the scoped rows. The existing 100k integration test exercises reversed terms.
- Aliases are read only from up to 1000 retained encrypted metadata cache stamps and compatible remembered matches. An alias matches the exact source/kind/id/raw title/release date and committed generation, with compatible year evidence. Aliases from conflicting saved external IDs, years or extension identities are excluded. The cache projection is rebuilt on generation/evidence changes, not each keystroke. No credentials, remote search, translated-title inference, or new add-on dependency. An evicted or unapproved alias is not guaranteed findable.
- No changes to identity keys, provider URLs, watch locators, grouping publication, catalog schema or migrations. A search result is never itself evidence of same-work identity or authorization to switch streams.

CI and physical acceptance are separate. Verify mixed-language terms on actual locally approved metadata, filter combinations, empty query, different installments, and navigation after alias arrival. Native full-catalog performance and retained-cache behavior require physical observation. Provider language recognition and reversible title-cleaning rules are next, not part of this increment.


## Code 60 — Search stability and latency

![Stable search publication](diagrams/stable-search.svg)

Owner recording showed a fixed query alternating between results and a blank loading state. The alias projection previously emitted an empty list before every metadata evidence rebuild, changing the browse scope and recreating the pager. Code 60 publishes complete snapshots atomically and caches unchanged evidence by payload/match stamps and active generations. The unsearched paging flow is retained within the exact browse scope; a 180 ms typing debounce coalesces intermediate searches, while clearing bypasses that delay. Seamless no longer runs an unused physical count; logical count is deferred and uses the managed view. No new search schema: scoped substring queries can still scan rows. Verify time to first page, clearing, fixed-query stability under metadata changes and filters on physical device; no latency guarantee from synthetic CI.


Code 61: confirmed canonical groups spanning provider title languages are counted and summarized as one work when any otherwise eligible member matches a query. Physical source/group/profile/visibility/metadata filters still apply to every included member. Unknown or conflicting identity evidence does not expand search scope. Native physical paging remains bounded.


## Code 62 — Automatic lookup parity and clear search

Detail, visible-card and incremental background lookups use the same bounded candidate retrieval. If a year-filtered response does not contain a compatible exact title, retry without the retrieval year, **not** without the original ranking year. A returned candidate is not an approval. When automatic poster matching is enabled, visible cards now compare original provider evidence and independently confirmed peer posters, just as details and the incremental worker do. A changed known display title requires exact cleaned-title and strong full-poster evidence; arbitrary user-learned markers and contradictory years still require review. Artwork timeouts, failures and incomplete requests do not count as completed missing-poster evidence. The visible lookup rechecks cache state and the active physical locator before committing; explicit matches are not overwritten. The detail worker rechecks cache on acquiring the shared IPC lock.

Visible-card metadata remains opt-in and only runs on stationary visible movie/series items, not while scrolling. Metadata background matching is bounded and does not guarantee every singleton in the catalog is proactively queried. Both paths preserve the independent consent settings and do not change the generic IPC or add-on.

Search clearing uses a single accessible trailing action across catalog/EPG, library, groups, provider management, audit and manual metadata query. Clearing preserves browse filters and uses the existing search state path.

![Automatic lookup parity](diagrams/automatic-lookup-parity.svg)
