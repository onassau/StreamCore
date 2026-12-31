# Catalog Continuity & Detail UX — v0.5.12

[Handbook](../README.md)

![Scoped invalidation](../diagrams/catalog-continuity.svg)

Owner physical acceptance v0.5.11: PASS continuous Seamless browse, live grouping, scroll and artwork; FAIL return-to-position and preservation after metadata; detail UX needs improvement. Actual filtered catalog: 1059 streams, 890/1059 reported films during session revocation; Deathstalker observed 3 vs 4 variants across density/screens, not controlled for concurrent matching. CI on e2d1de2 passed; physical acceptance remains partial. Core code 33, companion unchanged, all four modes selectable, no migration.

## Identity correctness
Production save/remove paths now supply the catalog DB and exact cache locator. Under the existing serialized publication lease, look up exact active source/id/raw title/date/kind and unpublish just its indexed bucket before evidence changes; enqueue that bucket and wake runner without clearing recent unrelated work. If locator unavailable, global session fallback. Legacy payload eviction without durable remembered evidence also rotates the global lease before commit; cache clear remains global. CAS rejection does not revoke relations. Local reviews modify and unpublish one bucket atomically; retain rejection, conflicts, source/generation/visibility checks. Scope safety over stale UI. Existing conservative restart/unknown identity behavior remains. No cross-database atomicity claim: if write fails after unpublication affected bucket remains safely invalidated and queued.

## Browse and detail UX
Display layout/density no longer recreates query scope. Capture first visible stable card and pixel offset before detail; both dismiss/back paths restore by surviving key or merged member; fallback to bounded index if missing. Exact restoration is conditional on anchor still being available in loaded window; changed filters or removed entries cannot guarantee exact return. Retain all four modes. On merge, choose representative from loaded group members by viewport-visible fraction (vertical clipping in full-width viewport), then distance to viewport center, then physical order. If no visible member use first; unchanged membership keeps previous representative even as user scrolls. Output stays in representative's physical order; other cards retain relative order. No ranking per scroll frame. Exact screen-pixel stability across reflow is not guaranteed. Existing validated full eligible count and accessIndex preserved; no identity or playback authorization change.

Compact right-column play/review buttons have 48dp touch targets and accessible labels. Add bottom safe-area plus 48dp scroll content space. Review shows candidate and current original raw provider title, original artwork, year/source/group, plus existing reference approved metadata (if available). Local confirmation/rejection/reset remains distinct from choosing external metadata; never transfer external match merely from local review. Comparison scrolls horizontally on narrow screens. Large grid for Movies/Series becomes single-column expanded row with approved synopsis or provider description.

## Optional visible-card enrichment
Separate explicit preference default off. Only large Movies/Series grid, resumed lifecycle, no detail or import, stationary viewport for 1.2s, max 12 visible cards per snapshot; shared detail mutex, single connection, 1.5s between completed requests, bounded recent attempts, rate-limit backoff. Cancel on scroll, view/language/visible-set change. No catalog scan. Known year and existing exact unambiguous matching rule or trusted remembered match only. Unknown/ambiguous results require normal manual review. Cached fresh and untrusted legacy stale entries skipped. Generic companion IPC only; no external provider-specific Core dependency. Existing CAS protection retained. No promise that every visible card can be enriched; depends on service, metadata, dwell time and match confidence. Global unique paging outside bounded window remains open.

## Verification
Extend existing tests: unrelated group survives metadata save/remove; global clear rotates; scoped review preserves unrelated publication while deferred cutoff honors positive delay; anchor merge/fallback; visibility ranking, no visible member, unchanged membership and clipping; use accessibility labels for condensed actions (same behavioral assertions). Full CI passed on exact tested source [`9b4e7e3`](https://github.com/onassau/StreamCore/commit/9b4e7e3ba0010b6e4685f50b79101232cd2ad99d): [Android CI](https://github.com/onassau/StreamCore/actions/runs/50326340195) and [catalog integration](https://github.com/onassau/StreamCore/actions/runs/50326340127) (55 instrumentation tests; successful retry after transient KSP resolution failure). Debug/release-variant and companion builds, unit tests, lint, Core neutrality, source and artifact security gates passed. [Owner physical UAT 9/9 PASS](../history/uat-v0512-2026-12-18.md). Signed release and v0.6.0 remain separate gates. UAT: metadata on one title must not reset other groups; both back buttons restore anchor; prominent visible member survives merge; no bottom clipping; review compare original posters/title; same variant count across density under stable PMII snapshot; verify large synopsis, opt-in/cancellation, playback/favorites. No v0.6 development in this increment.

## v0.9.1 — Rows that stay

v0.5.11 and v0.5.12 made the flat list keep its cards during a refresh. The rows per channel and genre came later (v0.6.10) and did not have that. While searching they started over each time metadata revealed another title that also matches the search, and v0.8.19 and v0.8.20 made that metadata arrive sooner and more often.

- **What starts a list over** is what the user asked for: kind, sources, search, filters, order and profile (`CatalogBrowseScope.request()`). What the app works out itself is read behind the list that is shown: titles found under another name, resolved metadata filters, the current minute, a new identity session, a finished import, favorites and manual order.
- **What disappears at once** did not change: hiding a title or category and moving a category to another country clear the rows immediately. Every card still comes from a row that passed the filters, and playback checks its stream again.
- **Reads come in groups.** After a change the next read waits four times as long as the last one took, between 0.6 and 15 seconds. A failed refresh leaves the rows as they are; only a first read reports an error.
- **Bundles that are being compared again.** Saving metadata withdraws the bundle of that title until the comparison is done. A bundle that disappears is kept on screen for at most 20 seconds; a real split therefore shows a little later. Applies to presentation only.
- **The same card.** A card is known by the stream that it shows, not by its bundle, so it keeps its picture when versions join. Cards and rows appear, move and leave with short animations, and the poster that others join swells by 4%.

Verified on 29 December 2026: the previous version returned to the placeholder 6 times in a simulated search on demo data while 10 titles got their metadata, this one 0 times. Tests cover new matches, a new session, an import, hiding and another search. Smoothness on a physical phone and with a large catalog is not measured.

## v0.9.2 — One solution for every list

![What happens to the list on your screen](../diagrams/lists-that-stay.svg)

v0.9.1 covered the rows and the lists of Films, Series, search and Discover. The library and Time Machine had their own way of reading and the same fault. They now use the shared parts in `CatalogContinuity.kt`:

| Shared part | For | What it does |
| --- | --- | --- |
| `CatalogBrowseScope.request()` | the catalog | Separates what the user asked for from what the app works out itself |
| `rememberKept` | a result that is read as a whole: history, a card of Time Machine | Keeps the last result until the next read replaces it, also when that read fails. What somebody does is read at once. What the app finds out never cancels a read, and waits four times as long as the last one took |
| `rememberKeptPages`, `keptPager` | a list in pages: watchlist and favorites | Titles found under another name are added at the same place |
| `inPlace()` | every list in pages that Room reads | Reads again from the place on screen. Room counts that place from the pages it still holds; once the first pages were dropped, a synchronization moved a long list |
| `BundleHold` | rows, lists and history | Keeps a bundle for at most 20 seconds while it is compared again |
| `quietly`, `joined` | every card | The same short animations everywhere |

Hiding a title or category and moving a category to another country are read at once.

**A new screen** uses one of these parts, and gets one line in `CatalogViewsContinuityTest`. That test shows the real screen, lets imports, metadata and bundles arrive on a busy database, and looks at every picture that is drawn. `CatalogViewRulesTest` reads the code of all screens and fails when what a screen shows depends on something the app found out, when a list in pages is not read again from its place, or when a refresh pushes a list down. It knows one exception, the safety check of trailers, which shows no list.

Reviewed and left as they were, because they already keep their content: film series, the release calendar, and the pages of Discover that read from the shared rails.

Verified on 29 December 2026 in a simulated Android: the tests of continue watching, recently watched and a watchlist of 400 titles fail on v0.9.1 and pass on this version. The code of Time Machine in v0.9.1 is refused by the rules; its screen test and that of a short watchlist passed on both. Not measured on a physical phone.

## v0.9.2 — Cards that change group

![A title that is recognised turns green in its place and then moves to its group](../diagrams/card-to-its-group.svg)

The page of a person puts titles in groups: in your catalog, maybe, not, and still to come. While the page is open the maybes are looked up one by one, so titles change group all the time. Until build 148 that page had no animation, and a grid follows its first card: when that card went to another group, the page went along.

- **The card first, the group later.** The card shows its new state at once. The groups follow 1.2 seconds after the first change, with everything that was found until then, and wait while somebody scrolls (`rememberSettled`).
- **The page stays where it is.** When the first card on screen changes group, the cards that go leave first and the rest closes up. Half a second later they are in their new group (`cardsThatStay`). In every other case the cards move in one step.
- **The same movement everywhere.** Film series used their own animation and the page of a person none; now every card in a list uses `quietly`. A card takes 420 ms to reach its new place instead of 260.
- **Room for the lines under a poster** (`CardLines`). A card that was still being read had no lines, and the line with year and score came later. Each time the row grew and everything below moved.

`GroupsThatMoveTest` shows the page, lets titles be recognised and measures frame by frame where the cards are drawn. Without the step in between, the page follows the card and the test fails. `CatalogViewRulesTest` fails for a new list of titles without the shared animation.

Verified on 29 December 2026 in a simulated Android. Not measured on a physical phone.

## v0.9.3 — Bundles that join right away

Build 158. Two cards of the same film got the same score and stayed two cards, on a page of Discover: a collection, an opened category or For you. Three causes, all older than v0.9.3:

- **The page did not read again.** It starts from the rows of the catalog under it, and only a finished import, another filter or a hidden title made it read. Now a new bundle does too.
- **The page did not have its titles compared.** Only the catalog offered what is on screen to the index. A match does queue its own title; a stream that was matched earlier waited for the phone to be idle.
- **A complete read takes its time.** On purpose a large catalog is read again after 15 seconds at the earliest, and after minutes when a read is slow. `withNewBundles` now puts the bundles that were made since the last read into the rows on screen, from one small query (`membersSince`). The complete read still follows and has the last word, also about bundles that fall apart.

`CatalogContinuityUiTest` opens a page with the rows of another and makes a bundle, and has a collection compared by the real index. Both fail without the change. Verified in a simulated Android on 30 December 2026; not measured on a physical phone.

## v0.9.3 — A match is compared at once

Build 162. In the flat list of Films two cards with the same match stayed apart, while the details of both already showed all their streams.

- **A match waited for posters of other titles.** One loop, `ProgressiveIdentityRunner`, compares titles. For every title it first collects the posters of the provider, up to 24 seconds, and it stops while titles on screen are looked up. A match now has its own lane, `compareJustMatched`: it takes the titles that `MetadataCache` queued with `queuedAt = 0` and compares them without any request to a server. Posters that are missing are collected afterwards, in the ordinary queue. Two titles of which the posters never arrive were together after 23.6 seconds; `ProgressiveIdentityRunnerTest` now fails above 5 seconds.
- **The flat list only read again every five seconds or more**, with a query over all its titles. `withNewMembers` puts new bundles into the cards on screen from a small query about the loaded streams (`loadedMembers`), only after a change and at most every 800 ms. The complete read has the last word. The rails of Discover and the catalog did this already.

Measured in a simulated Android on 30 December 2026, not on a physical phone.


## v0.9.3 — One answer to "which sources"

Build 164. With two accounts at one provider no bundle showed in Films and Series, neither in the flat list nor in the rows. The details did show them.

A bundle only counts for the exact set of sources it was made over: the `sourceScope` of its publication. Since build 160 the screen offers two accounts at one provider as one choice, and it calculated that scope from the choices instead of from the sources. The scope then never matched, so every version stayed a card of its own. The earlier tests of bundles used separate providers and did not see it.

`bundleSources` and `bundleScope` in `IdentityPublication.kt` now give the only answer: every source that is on, both accounts included. The two loops that make bundles, Films, Series, Discover, Swipe, My library, the details, own trailers and chosen posters all take it from there. A new screen must do the same and never use the sources it offers as a choice.

`AccountBundlesUiTest` starts the whole app with two accounts at one provider and three versions of a film and of a series, gives them the same match, runs the loop that bundles, and expects one card in the list and in the rows. Without the change it finds the bundle in the database and still three cards.

## v0.9.3 — One identifier, one card

Build 168. In a genre a film could still stand twice, with the same poster and title. Two causes in `ProgressiveIdentityIndex`, both older than v0.9.3:

- **The extension was part of the identity.** The identity of a bundle was made from the package and the certificate of the extension, the metadata provider and the identifier. The release and the test version of the Companion, or a match from a paired device, then gave the same film two identities. Within one title that even counted as a conflict. A match of an earlier extension is not looked up again, so this stayed. The identity is now the provider and the identifier. Which extension a match came from stays with the match, and still decides whether it may be refreshed or replaced.
- **One version without a match kept a whole group apart.** Versions with the same title and year form a provisional group while one of them has no match. Such a group had no identity, so it stood next to the same film under a translated title. It now takes the identifier of its members, if they have exactly one and nothing contradicts it.

What playback may use does not get wider: members of a provisional group keep that confidence, and a version without an identifier of its own is offered as possible, never as a version to switch to.

The name of a bundle changes once by this. `trailerBundle` moves a trailer file that the user linked to the earlier name. `ALGORITHM` went to 8, so every title is compared once more, locally: when it comes on the screen, and in the background where that work is switched on.

`ProgressiveIdentityIndexTest.oneIdentifierIsOneCardWhoeverVouchedForIt` has five versions with matches of two extensions, of a paired device and of nobody. Verified in a simulated Android on 31 December 2026, not on a physical phone.
