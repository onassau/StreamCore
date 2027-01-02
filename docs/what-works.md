# What works, and how we know

*Updated 1 January 2027, for the signed release v0.9.4 (build 178).* [Handbook](README.md) · [Roadmap](development/roadmap.md)

This page is the one place that says what StreamCore can do today, what proves it, and which decisions hold. Older design pages stand in the [archive](history/README.md) and describe the moment they were written. **Where a page disagrees with this one, this one counts**; where this page disagrees with the code or a test, the code counts and this page needs a correction.

![Five steps, each recorded on its own: built, checked, on develop, released, tried for real](diagrams/proven.svg)

- [What works today](#what-works-today)
- [Tried on a real device](#tried-on-a-real-device)
- [Decisions that hold](#decisions-that-hold)
- [Not built, and known limits](#not-built-and-known-limits)
- [Older pages, and what to read instead](#older-pages-and-what-to-read-instead)

## The current system

![Your sources go into StreamCore, which recognises, plays and decides. Three optional add-ons connect to services, to your own devices and to sealed storage](diagrams/system-map-v092.svg)

What each app owns, and what it never sees, is in the [architecture](technical/architecture.md). Which builds fit together is in the [compatibility overview](compatibility.md).

## What works today

Everything in these tables is built and on `develop`. **Released** means that it is in a signed release: v0.9.4 is the newest one. **Develop** means that it is only in the test version. The last column links the automated tests that guard it: they run on every change to the app, in [Android CI](https://github.com/onassau/StreamCore/actions/workflows/android.yml) and, for tests on a device, in the [catalog integration](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml) on an emulator. A test on a real device is a separate matter, [listed below](#tried-on-a-real-device).

### Catalog and recognition

<img src="images/showcase/en/bundle.webp" alt="Several copies of one film become one card" width="100%">

| What works | Since | State | Guarded by |
| --- | --- | --- | --- |
| Import of playlists and accounts next to the old catalog, which stays in use until the new one is complete; tested with more than 100,000 titles | v0.2.0 | Released | [Catalog](../app/src/androidTest/java/nl/streamcore/CatalogIntegrationTest.kt), [upgrades of the database](../app/src/androidTest/java/nl/streamcore/CatalogMigrationTest.kt), [the same stream twice](../app/src/test/java/nl/streamcore/MovieImportIntegrityTest.kt) |
| A change to the sources stays, whatever reads the list at that moment | v0.9.3 | Released | [On a device](../app/src/androidTest/java/nl/streamcore/StoreDeviceTest.kt) |
| Copies of one film in one card, over all providers and in the background | v0.5.6, whole catalog since v0.6.6 | Released | [Index](../app/src/androidTest/java/nl/streamcore/ProgressiveIdentityIndexTest.kt), [grouping rules](../app/src/test/java/nl/streamcore/IdentityGroupingTest.kt) |
| **The index keeps itself up to date**: a change in a source or a match only reviews the groups it touches | v0.6.6 | Released | [Index](../app/src/androidTest/java/nl/streamcore/ProgressiveIdentityIndexTest.kt) |
| **Titles in different languages in one card**, when both are linked to the same work with the same year | v0.6.6 | Released | [Index](../app/src/androidTest/java/nl/streamcore/ProgressiveIdentityIndexTest.kt), [which identity wins](../app/src/test/java/nl/streamcore/CanonicalMatchingTest.kt) |
| The featured title of an earlier visit at once, before the rows are read; the new ones follow, rotate and pause while held | v0.9.2 | Released | [Order](../app/src/test/java/nl/streamcore/CinematicStageTest.kt), [turning and holding](../app/src/androidTest/java/nl/streamcore/CinematicBillboardUiTest.kt), [hidden titles](../app/src/androidTest/java/nl/streamcore/CatalogContinuityUiTest.kt) |
| A synchronization that waits for Wi-Fi or the charger holds up nothing: metadata, bundling and profiles go on, and synchronizing by hand goes first | v0.9.2 | Released | [Waiting](../app/src/test/java/nl/streamcore/WaitingSyncTest.kt) |
| A synchronization goes on when Android refuses its notification in the background | v0.9.2 | Released | [On a device](../app/src/androidTest/java/nl/streamcore/BackgroundSyncDeviceTest.kt) |
| Posters as evidence, also with a banner or another crop; up to eight confirmed copies help to choose the metadata | v0.5.15, v0.6.6 | Released | [Poster comparison](../app/src/test/java/nl/streamcore/PosterMatchingTest.kt) |
| Your own title rules for names, languages and lookups | v0.6.8 | Released | [Rules](../app/src/test/java/nl/streamcore/TitlePatternRulesTest.kt), [on a device](../app/src/androidTest/java/nl/streamcore/TitleRulesDeviceTest.kt) |
| Catalog Time Machine: what was added, changed, removed or came back | v0.6.5 | Released | [Time Machine](../app/src/androidTest/java/nl/streamcore/CatalogTimelineDeviceTest.kt) |
| New and popular films and series first, in the featured titles, in every row and for the rows; your own order stays | v0.9.2 | Released | [Ranking](../app/src/test/java/nl/streamcore/CatalogRankingTest.kt), [dates and years](../app/src/androidTest/java/nl/streamcore/CatalogIntegrationTest.kt) |
| Lists that stay in place while posters and bundles arrive | v0.9.1, every list since v0.9.2 | Released | [Every view](../app/src/androidTest/java/nl/streamcore/CatalogViewsContinuityTest.kt), [on screen](../app/src/androidTest/java/nl/streamcore/CatalogContinuityUiTest.kt), [titles that change group](../app/src/androidTest/java/nl/streamcore/GroupsThatMoveTest.kt), [long lists](../app/src/androidTest/java/nl/streamcore/LargeCatalogRailTest.kt) |
| A tab that comes back the way it was left and starts over at a second tap; a view for the hits of a search, that goes away with the search | v0.9.3 | Released | [The whole app](../app/src/androidTest/java/nl/streamcore/TabViewUiTest.kt), [search field](../app/src/androidTest/java/nl/streamcore/SearchBackUiTest.kt) |
| Importing, opening, scrolling, searching and bundling a large catalog with far less reading, with the same titles in the same order | v0.9.3 | Released | [Every filter and order](../app/src/androidTest/java/nl/streamcore/CatalogSelectionTest.kt), [import](../app/src/test/java/nl/streamcore/ImportPipelineTest.kt), [what is known of all titles](../app/src/androidTest/java/nl/streamcore/KnownTitlesDeviceTest.kt), [measured](technical/speed.md) |
| Posters and descriptions that stay on the device: nothing is downloaded twice in a week, and no answer is asked for again without a reason | v0.9.3 | Released | [Pictures, descriptions, answers and bundles](../app/src/androidTest/java/nl/streamcore/KeptOnDeviceTest.kt); [measured](technical/data-and-battery.md) with a made-up provider. The battery of a phone is not measured |
| Filters, recommendations and search on another title that use every stored description, up to 50,000 | v0.9.3 | Released | [All of them](../app/src/androidTest/java/nl/streamcore/KnownTitlesDeviceTest.kt); [measured](technical/data-and-battery.md#v093--everything-that-is-stored-counts-build-163) on a computer, not on a phone |
| One search for movies, series, channels, programmes, cast and crew, with suggestions while you type and a row per kind | v0.9.4 | Released | [Ranking](../app/src/test/java/nl/streamcore/SearchIndexTest.kt), [a real database](../app/src/androidTest/java/nl/streamcore/SearchEngineDeviceTest.kt), [the whole app](../app/src/androidTest/java/nl/streamcore/TabViewUiTest.kt); [measured](technical/intelligent-search.md#one-search-engine-v094) on a computer, not on a phone |
| Saved favorites/watchlist canonical movie and series read cards | v0.9.5 (build 185) | Merged after continuity repair and exact green candidate gates; physical acceptance remains open | [Room fixture](../app/src/androidTest/java/nl/streamcore/SavedLibraryCardDeviceTest.kt) |
| Confirmed saved bundle favorite/watchlist marks and scoped add/remove | v0.9.5 (build 186) | Merged after all five exact checks passed; integrated and physical acceptance separate | [Room fixture](../app/src/androidTest/java/nl/streamcore/SavedLibraryCardDeviceTest.kt) |
| Confirmed movie watched badge/filter and relative progress | v0.9.5 (build 187) | Merged PR #161; all five exact candidate checks passed, integrated CI separate; resume and explicit history writes remain physical | [Projection tests](../app/src/test/java/nl/streamcore/LibraryCardProjectionTest.kt) |
| Explicit watched/unwatched film decisions | v0.9.5 (build 188) | Development candidate; 10 isolated JVM tests passed; all five candidate checks green; merged PR #162, integration and physical acceptance separate; no raw histories rewritten across versions | [Watch tests](../app/src/test/java/nl/streamcore/WatchProgressTest.kt) |
| Physical catalog paging and look-ahead | v0.9.5 (build 194) | Candidate; four local boundary fixtures and four static parity checks passed; production WAL regression migrated, Android CI pending | [WAL regression](../app/src/androidTest/java/nl/streamcore/CatalogAvailabilityTest.kt) |
| Shared Featured and Swipe card opening | v0.9.5 (build 193) | Five exact candidate checks green; predecessor integration and physical acceptance separate | [Card engine fixture](../app/src/androidTest/java/nl/streamcore/CardEngineDeviceTest.kt), [Featured continuity](../app/src/androidTest/java/nl/streamcore/CatalogContinuityUiTest.kt) |
| Shared TV guide channels and title-candidate read | v0.9.5 (build 192) | Candidate; three exact guide DAO argument checks and five local architecture fixtures passed; Room parity tests extended, Android CI pending | [Guide parity](../app/src/androidTest/java/nl/streamcore/CatalogIntegrationTest.kt), [candidate scope](../app/src/androidTest/java/nl/streamcore/CardEngineDeviceTest.kt) |
| Shared opening of linked film-series, people and collection cards | v0.9.5 (build 191) | Five exact candidate checks green; predecessor integration separate | [Device fixture](../app/src/androidTest/java/nl/streamcore/PeopleDeviceTest.kt) |
| Shared publication predicates and retired legacy rail read | v0.9.5 (build 190) | Merged PR #164 after five exact candidate checks and green b189 integration; own integration separate | [Contract](technical/card-engine.md), [grouped-catalog parity](../app/src/androidTest/java/nl/streamcore/GroupedCatalogTest.kt) |
| Confirmed current Time Machine day cards | v0.9.5 (build 189) | Merged PR #163 after five exact candidate checks and green b188 integration; raw history retained, physical UAT separate | [Room fixture](../app/src/androidTest/java/nl/streamcore/CatalogTimelineDeviceTest.kt) |
| Library/history shared read boundary, stable published movie keys without changing physical watch entries | v0.9.5 (build 184) | Merged; integrated CI green; physical acceptance remains open | [Parity tests](../app/src/test/java/nl/streamcore/LibraryCardProjectionTest.kt) |
| Shared published-card reader and exact physical locator revalidation for rails, search and card opening | v0.9.5 (build 183) | Merged after exact green candidate gates; integrated CI, broader screen and library migration open | [Engine](../app/src/main/java/nl/streamcore/CardEngine.kt), [card parity](../app/src/test/java/nl/streamcore/CardEngineTest.kt), [database](../app/src/androidTest/java/nl/streamcore/CardEngineDeviceTest.kt) |
| Active-category-first search, zero-result secondary placeholders, approved aliases shared with full browse pages | v0.9.5 (build 182) | Development candidate; CI and physical latency acceptance pending | [Staged answers](../app/src/test/java/nl/streamcore/SearchStagesTest.kt), [local database](../app/src/androidTest/java/nl/streamcore/SearchEngineDeviceTest.kt) |
| Engine-owned metadata turns, collection P1/P2 and release labels | v0.9.5 (build 179) | Develop; exact integrated CI green; physical test pending | [Queue](../app/src/test/java/nl/streamcore/CollectionQueueTest.kt), [priority](../app/src/test/java/nl/streamcore/PriorityExecutionTest.kt), [dates](../app/src/test/java/nl/streamcore/FilmSeriesTest.kt) |
| Versions that join on the page of a collection or category moments after their match, with the next titles looked up ahead | v0.9.3 | Released | [On screen](../app/src/androidTest/java/nl/streamcore/CatalogContinuityUiTest.kt), [the rows](../app/src/test/java/nl/streamcore/CatalogContinuityTest.kt), [looking ahead](../app/src/test/java/nl/streamcore/OnScreenPostersTest.kt) |
| What is on screen goes first, then 25 to 300 titles below it, depending on the charger, Wi-Fi and the battery; what you scrolled past makes way | v0.9.3 | Released | [The queue](../app/src/androidTest/java/nl/streamcore/ProgressiveIdentityRunnerTest.kt), [how far](../app/src/test/java/nl/streamcore/OnScreenPostersTest.kt), [reading on after the list](../app/src/androidTest/java/nl/streamcore/CatalogSelectionTest.kt) |
| A stored film on the TV uses no account; on the charger the synchronizations that are due start then | v0.9.3 | Released | [When](../app/src/test/java/nl/streamcore/StreamToTest.kt), [order](../app/src/test/java/nl/streamcore/PriorityExecutionTest.kt). Not tried with a real TV yet |
| A TV that no longer plays keeps the phone awake for minutes instead of hours | v0.9.3 | Released | [Rules](../app/src/test/java/nl/streamcore/StreamToTest.kt). The battery of a phone is not measured |
| Films with the same match slide together in every list within moments, also in the flat list of Films and while other posters are still loading | v0.9.3 | Released | [The queue](../app/src/androidTest/java/nl/streamcore/ProgressiveIdentityRunnerTest.kt), [on screen](../app/src/androidTest/java/nl/streamcore/FlatListContinuityTest.kt) |
| A title you can read: in your language, else in English, else the one of your source | v0.9.3 | Released | [Titles](../app/src/test/java/nl/streamcore/MediaIdentityTest.kt) |
| The first suggestion taken by itself when it clearly fits; real doubt stays a choice | v0.9.3 | Released | [Matching rules](../app/src/test/java/nl/streamcore/IntelligentMatchingTest.kt) |
| A confirmed match is stored although the add-on forgot its results, and **Try again** repeats the choice | v0.9.4 (build 178) | Released, not tried on a device | [Asking again](../app/src/test/java/nl/streamcore/IntelligentMatchingTest.kt), [both apps together](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/tools/render/java/nl/streamcore/KeptChoiceTest.kt) |
| A wrong version taken out of a bundle and kept out, also under another name; films with the same name under **Other versions** | v0.9.4 (build 174) | Released, not tried on a device | [Taking out, staying out and coming back](../app/src/androidTest/java/nl/streamcore/WrongMatchDeviceTest.kt), [numbers and words](../app/src/test/java/nl/streamcore/IntelligentMatchingTest.kt) |

How it is built: [the index](technical/progressive-identity-index.md), [posters and matching](technical/automatic-poster-matching.md), [title rules](technical/title-rules-detail.md), [lists that stay](technical/catalog-continuity.md), [speed](technical/speed.md).

![Search in two languages finds the same card, because both titles are linked to the same work](diagrams/canonical-cross-title.svg)

### Knowing more about a title

What it looks like is shown at the [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop#readme), because these functions belong to that add-on.

| What works | Since | State | Guarded by |
| --- | --- | --- | --- |
| Details, artwork and filters through the Companion, only after your consent | v0.5.0 | Released | [Connection](../app/src/androidTest/java/nl/streamcore/MetadataHeadlessTest.kt), [storage](../app/src/androidTest/java/nl/streamcore/MetadataFoundationTest.kt) |
| What is on screen goes first, in every list with posters | v0.8.2, every list since v0.8.19 | Released | [Order](../app/src/test/java/nl/streamcore/PriorityExecutionTest.kt), [on screen](../app/src/androidTest/java/nl/streamcore/OnScreenPostersUiTest.kt) |
| What StreamCore does in three groups with a switch each, and work between devices in the process bar | v0.9.2 | Released | [Bar and groups](../app/src/test/java/nl/streamcore/ProcessQueueTest.kt), [switches](../app/src/androidTest/java/nl/streamcore/ProcessGroupUiTest.kt) |
| The process bar stands whole at the bottom of every page over the whole screen, on Android 15 and later too | v0.9.2 | Released | [Shared window](../app/src/test/java/nl/streamcore/FullScreenDialogTest.kt), [position](../app/src/androidTest/java/nl/streamcore/FullScreenDialogUiTest.kt) |
| Fixed, compact process strip reserves its own space; only the terminal overlays content. Stable active slot, hide and restore | v0.9.5 (build 181) | Merged after exact green candidate CI; integrated CI and physical test separate | [Layout and preference](../app/src/androidTest/java/nl/streamcore/ProcessDockUiTest.kt), [slots](../app/src/test/java/nl/streamcore/ProcessTraceTest.kt) |
| One engine for all automatic lookups; metadata goes after 150 days without a refresh | v0.8.4 | Released | [Ratings and age](../app/src/androidTest/java/nl/streamcore/RatingsDeviceTest.kt) |
| Ratings from the source you put first | v0.8.4 | Released | [Ratings](../app/src/test/java/nl/streamcore/TitleRatingsTest.kt) |
| Cast and crew, and how much of somebody's work you have; sections that open and close from v0.9.4 | v0.8.5 | Released | [People](../app/src/androidTest/java/nl/streamcore/PeopleDeviceTest.kt), [counting](../app/src/test/java/nl/streamcore/PeopleTest.kt), [sections](../app/src/androidTest/java/nl/streamcore/GroupsThatMoveTest.kt) |
| Film series in order of release or of the story | v0.7.8 | Released | [Film series](../app/src/androidTest/java/nl/streamcore/FilmSeriesDeviceTest.kt) |
| All collections of a film, and your own choice of films in one | v0.9.2 | Released | [Rules](../app/src/test/java/nl/streamcore/FilmSeriesTest.kt), [storage](../app/src/androidTest/java/nl/streamcore/FilmSeriesDeviceTest.kt) |
| The overview of collections works through its collections by itself, and keeps its place when you come back | v0.9.4 | Released | [Order](../app/src/test/java/nl/streamcore/CollectionQueueTest.kt), [the way back](../app/src/androidTest/java/nl/streamcore/CollectionOverviewUiTest.kt) |
| Lists, calendar and suggestions, compared with your own catalog | v0.7.0 | Released | [Collections](../app/src/androidTest/java/nl/streamcore/CollectionDeviceTest.kt), [suggestions](../app/src/test/java/nl/streamcore/RecommendationTest.kt) |
| Trailers through an add-on | v0.6.15 | Released | [Trailers](../app/src/androidTest/java/nl/streamcore/TrailerPlaybackDeviceTest.kt) |

How it is built: [priority](technical/priority-execution.md), [ratings and storage](technical/ratings-and-retention.md), [cast and crew](technical/cast-and-crew.md), [film series](technical/film-series.md), [lists](technical/external-discovery-collections.md), [trailers](technical/companion-trailers.md).

### Watching

| Channels | Guide |
| --- | --- |
| <img src="images/tv.webp" alt="The TV tab with channels" width="260"> | <img src="images/guide.webp" alt="The same tab with the guide" width="260"> |

| What works | Since | State | Guarded by |
| --- | --- | --- | --- |
| Smart Play picks a stream; after an error the next one follows at the same place | v0.5.13, v0.6.1 | Released | [Playback](../app/src/androidTest/java/nl/streamcore/SmartPlaybackDeviceTest.kt), [failover](../app/src/test/java/nl/streamcore/SeamlessFailoverTest.kt) |
| The same stream through two accounts of one provider: recognised, started through the account with room, switched in the player at the same place | v0.9.3 | Released | [Rules](../app/src/test/java/nl/streamcore/StreamAccountsTest.kt), [in the app](../app/src/androidTest/java/nl/streamcore/StreamAccountsUiTest.kt) |
| One provider with several accounts: every stream once in lists, counts, bundles, guide, Time Machine and library, and one card in Sources | v0.9.3 | Released | [The catalog](../app/src/androidTest/java/nl/streamcore/AccountCatalogDeviceTest.kt), [bundles in lists and rows](../app/src/androidTest/java/nl/streamcore/AccountBundlesUiTest.kt), [in the app](../app/src/androidTest/java/nl/streamcore/StreamAccountsUiTest.kt), with made-up accounts |
| Resume, history, watchlist and favorites, per profile | v0.6.0, v0.6.4, v0.6.6 | Released | [Library](../app/src/androidTest/java/nl/streamcore/MyLibraryDeviceTest.kt), [positions](../app/src/androidTest/java/nl/streamcore/WatchProgressDeviceTest.kt), [profiles](../app/src/androidTest/java/nl/streamcore/LocalProfilesDeviceTest.kt) |
| Next episode, and which episodes are missing | v0.6.3, v0.7.1 | Released | [Series](../app/src/androidTest/java/nl/streamcore/SeriesIntelligenceDeviceTest.kt) |
| A series opens with its seasons, what is complete and its cast; sources in the background, and no free connection needed | v0.9.4 | Released | [Seasons](../app/src/test/java/nl/streamcore/SeriesSeasonsTest.kt), [with every connection taken](../app/src/androidTest/java/nl/streamcore/StreamAccountsUiTest.kt) |
| TV and guide in one tab, a page per programme, "watch from the beginning" from your own catalog, a search that keeps the timeline | v0.8.3, v0.9.0, v0.9.2 | Released | [Guide on screen](../app/src/androidTest/java/nl/streamcore/TvGuideUiTest.kt), [guide files](../app/src/androidTest/java/nl/streamcore/XmltvIntegrationTest.kt), [own catalog](../app/src/test/java/nl/streamcore/GuideCatalogMatchTest.kt) |
| Extra subtitles through the Companion, in the player and on the TV | v0.8.17 | Released | [Subtitles](../app/src/test/java/nl/streamcore/ExtraSubtitlesTest.kt) |
| Stream to a TV with this device as the remote; MKV offered as MPEG-TS where the TV needs it | v0.7.5, v0.8.14 | Released | [Streaming](../app/src/test/java/nl/streamcore/StreamToTest.kt), [MPEG-TS](../app/src/test/java/nl/streamcore/MkvToTsTest.kt) |

How it is built: [Smart Play](technical/smart-playback.md), [library](technical/my-library.md), [profiles](technical/local-profiles.md), [TV and guide](technical/tv-guide.md), [subtitles](technical/extra-subtitles.md), [streaming to a TV](technical/stream-to-device.md).

### More devices, and without internet

What it looks like is shown at [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop#readme) and [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop#readme).

| What works | Since | State | Guarded by |
| --- | --- | --- | --- |
| Paired devices share recognised films, with description and artwork when you press the button | v0.6.14, v0.6.19 | Released | [Sync](../app/src/androidTest/java/nl/streamcore/BundleKnowledgeDeviceTest.kt), [two emulators with the real Mesh](https://github.com/onassau/StreamCore/actions/workflows/knowledge-mesh-e2e.yml) |
| **Recognised films shared without the button**: only the identity, off until you switch it on | v0.6.19 | Released | [Sync](../app/src/androidTest/java/nl/streamcore/BundleKnowledgeDeviceTest.kt) |
| Swipe together, on one device or on several | v0.7.0, v0.7.4 | Released | [Rules](../app/src/test/java/nl/streamcore/LiveSwipeEngineTest.kt), [catalog](../app/src/androidTest/java/nl/streamcore/LiveCatalogDeviceTest.kt) |
| Send a film to another device, and continue per profile | v0.9.2 | Released | [Messages](../app/src/test/java/nl/streamcore/WatchOnTest.kt), [both sides on screen](../app/src/androidTest/java/nl/streamcore/WatchOnUiTest.kt), [two emulators](https://github.com/onassau/StreamCore/actions/workflows/knowledge-mesh-e2e.yml) |
| Your own films and order in a series, shared with other profiles and devices when you switch it on | v0.9.2 | Released | [Message](../app/src/test/java/nl/streamcore/SeriesShareTest.kt), [profiles and devices](../app/src/androidTest/java/nl/streamcore/SeriesShareDeviceTest.kt), [two emulators](https://github.com/onassau/StreamCore/actions/workflows/knowledge-mesh-e2e.yml) |
| A question to another device goes before a running synchronization | v0.9.2 with Mesh v0.8.2 | Released | [Order in StreamCore](../app/src/test/java/nl/streamcore/WatchOnTest.kt), [measured in Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/technical/bundle-sync.md#what-goes-first), [two emulators](https://github.com/onassau/StreamCore/actions/workflows/knowledge-mesh-e2e.yml) |
| Films and episodes on the device, trips, a kids screen | v0.8.6, v0.8.7, v0.8.10 | Released | [Contract](../app/src/test/java/nl/streamcore/OfflineTest.kt), [trips](../app/src/test/java/nl/streamcore/OfflineTripTest.kt), [departure check](../app/src/androidTest/java/nl/streamcore/OfflineCheckDeviceTest.kt) |
| Titles made ready on another device | v0.8.8 | Released | [Messages](../app/src/test/java/nl/streamcore/OfflineAwayTest.kt) |

The two emulators are linked by a debug bridge. That proves the messages and the rules, not Wi-Fi or Bluetooth between two phones.

How it is built: [sync between devices](technical/bundle-knowledge-sync.md), [swiping together](technical/live-swipe.md), [watch on another device](technical/watch-on.md), [offline](technical/offline.md).

## Tried on a real device

This is the complete record. A feature that is not in it has only been tested automatically, also when it is released.

| Date | What | Result |
| --- | --- | --- |
| 18 December 2026 | v0.5.12: browsing, grouping, metadata, playback and favorites | [9 of 9 passed](history/uat-v0512-2026-12-18.md) |
| December 2026 | Trial apps for offline films, on a phone | [A transfer of seven hours at night, and playback from sealed storage](technical/offline.md#tested) |
| 28 December 2026 | v0.8.5: cast and crew, with real titles and the owner's own catalog | [Photos, counts and the page of a person worked](technical/cast-and-crew.md#tested) |
| 28 December 2026 | A film with a subtitle to an LG TV over DLNA | [It played](technical/stream-to-device.md#checks). Live TV, episodes and MKV as MPEG-TS are open |

Phone tests of v0.6.17 and later versions found faults that were then corrected; the [changelog](../CHANGELOG.md) has them. A correction counts as tried only after a new test. The next round is on the [roadmap](development/roadmap.md#planned-the-order-until-v10).

## Decisions that hold

| Decision | Since | Where |
| --- | --- | --- |
| **Core is complete by itself and generic.** It names no external service; services live in add-ons | 25 December 2026 | [Neutrality](technical/core-neutrality-and-support.md), checked in [CI](../tools/check-core-neutrality.py) |
| **Core takes every decision.** An add-on delivers facts. Consent is off until you switch it on | 20 December 2026 | [Core foundation](technical/core-foundation.md) |
| **Add-ons are pinned to their signature**, checked on every call | v0.5.x | [Architecture](technical/architecture.md) |
| **Your confirmation or refusal always wins** over an automatic match | v0.5.x | [Matching](technical/automatic-poster-matching.md#identity-rules) |
| **Every stream keeps its own identity and history.** A bundle is a view on top of it | v0.5.6 | [The index](technical/progressive-identity-index.md) |
| **Different titles are only joined by a proven identity**, never because they look alike | v0.6.6 | [Cross-title identities](technical/automatic-poster-matching.md#code-61--cross-title-canonical-identities) |
| **Devices only share knowledge about a source they both have** | 23 December 2026 | [Provider scope](technical/provider-scope-revision.md) |
| **Paired devices are trusted** and may share all metadata they fetched | 24 and 27 December 2026 | [Sync](technical/bundle-knowledge-sync.md), [owner decision](technical/metadata-speed-and-people.md#owner-decision-27-december-2026) |
| **No address, account or password travels** to an add-on or another device | v0.5.x | [Watch on another device](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/watch-on.md#what-travels), [offline](technical/offline.md) |
| **What is on screen goes first**, after the title you opened | 27 and 28 December 2026 | [Priority](technical/priority-execution.md#v0819--every-list-with-posters) |
| **A stored film on the TV is the moment to catch up**, on the charger; looking further ahead keeps the visible posters first (owner decisions, 31 December 2026) | v0.9.3 | [When the phone works](features/speed-and-data.md#when-your-phone-works-and-when-it-rests) |
| **One engine for all automatic metadata**; a score is never an average of sources | v0.8.4 | [Ratings](technical/ratings-and-retention.md) |
| **Lists change in place**, through shared parts that every new screen uses | v0.9.1 and v0.9.2 | [Lists that stay](technical/catalog-continuity.md#v092--one-solution-for-every-list) |
| **Speed is solved in the shared parts and compared with the slower, plain query**, not per screen | v0.9.3 | [Speed](technical/speed.md) |
| **A poster or answer holds for 7 days**, sooner when the title gets other streams; versions are compared again only after a change; 50,000 descriptions stay (owner decisions, 30 December 2026) | v0.9.3 | [Less data and battery](technical/data-and-battery.md) |
| **A placeholder shows what is loading or not available** | 27 December 2026 | [Maintainer guide](../AGENTS.md) |
| **Downloads only in Offline Travel Cinema**, in sealed storage; Core stays a player | 28 December 2026 | [Offline](technical/offline.md) |
| **A profile is recognised by its name**; a TV gets no profile of its own | 28 December 2026 | [Watch on another device](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/watch-on.md#continue-watching-everywhere-per-profile), [roadmap](development/roadmap.md#planned-profiles-that-travel) |
| **No own TV app** before playing from the phone and the guide are finished | 28 December 2026 | [Roadmap](development/roadmap.md#planned-watching-on-a-tv) |
| **Android first, with contracts that other platforms can follow** | 20 December 2026 | [Platforms](technical/platform-architecture.md) |
| **No ads, no tracking, no paid parts** | From the start | [Support](technical/core-neutrality-and-support.md) |
| **The order until v1.0**: publish, tidy up, profiles, backup | 29 December 2026 | [Roadmap](development/roadmap.md#planned-the-order-until-v10) |

## Not built, and known limits

| Subject | Now | Plan |
| --- | --- | --- |
| "Is this title in my catalog?" | Lists, related titles, the TV guide and recommendations each have rules of their own, so one screen can be sure where another is not | [v0.9.5](development/roadmap.md#planned-one-answer-and-one-form-of-storage) |
| Poster cards and bundles | One part decides which streams belong together, but screens fetch a bundle in four ways, so details can show one that a list misses | [v0.9.5](development/roadmap.md#planned-one-engine-for-every-poster-card) |
| Favorites, watchlist, the watched filter and the Time Machine | Belong to one stream, not to the film | [v0.9.5](development/roadmap.md#planned-one-answer-and-one-form-of-storage) |
| Your own title rules | Change names and lookups, but do not bring streams together in a bundle | [v0.9.5](development/roadmap.md#planned-the-order-until-v10) |
| Posters across different titles | Compared only within one title; other titles need a proven identity | [Roadmap](development/roadmap.md#1-immediate-priorities) |
| The index | At most 100,000 titles, 256 copies per title | Measured on a large real catalog in v0.10.x |
| Favorites and watched titles on other devices | Positions only, per profile | [v0.9.6](development/roadmap.md#planned-profiles-that-travel) |
| Encrypted backup | Not built; there is an export of settings | [v0.9.8](development/roadmap.md#planned-the-order-until-v10) |
| Series between devices | Built, never proven on two devices | [v0.10.x](development/roadmap.md#planned-the-order-until-v10) |
| Dividing lookups between devices | A trial only | [v1.2.x](development/distributed-stream-intelligence-roadmap.md) |

## Older pages, and what to read instead

These pages stay, because they explain why something was made. Their statements about what is open or planned belong to their own date.

| Page | Written for | What changed since |
| --- | --- | --- |
| [Progressive identity index](technical/progressive-identity-index.md) | v0.5.6 | Whole catalog, posters and cross-title identities: [codes 57 to 61](technical/automatic-poster-matching.md) |
| [Integration and acceptance](history/integration-acceptance.md) | v0.5.10 | The tests that it proposes run in CI; times on a real device were never recorded |
| [Seamless metadata](history/seamless-metadata-plan.md) | v0.5.5 | Built; now one engine, see [priority](technical/priority-execution.md) |
| [Generic extension foundation](history/extension-foundation-implementation.md) | v0.6.9 | Sending and receiving are built since v0.6.14: [sync between devices](technical/bundle-knowledge-sync.md) |
| [Stream import integrity](technical/stream-import-integrity.md) | 20 December 2026 | The owner confirmed the check on 23 December 2026 and let the work go on: [record](history/real-knowledge-pilot.md) |
| [Knowledge pilot](history/knowledge-capability-ipc.md) and [single-item pilot](history/real-knowledge-pilot.md) | v0.6.11, v0.6.13 | Replaced for daily use by [sync between devices](technical/bundle-knowledge-sync.md) |
| [Project plan](development/project-plan.md) and [product backlog](development/product-backlog.md) | v0.8.1 and earlier | The [roadmap](development/roadmap.md) has the current order |
| [Personal Library roadmap](development/personal-library-roadmap.md) | 19 December 2026 | Version numbers moved; the [roadmap](development/roadmap.md) counts |

## Keeping this page true

A change that adds, releases or corrects a function also changes its row here, in the same pull request. `tools/docs-check.py` fails when a linked test or page no longer exists. Only a result that the owner reports goes into [Tried on a real device](#tried-on-a-real-device).
