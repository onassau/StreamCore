# StreamCore — Core & add-on roadmap

[Handbook](../README.md)

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

Living roadmap, not a release claim. Updated 1 January 2027. What already works, and what proves it, is in [What works, and how we know](../what-works.md).

![Now v0.9.4, next tidying up, profiles on every device and an encrypted backup, later Android TV and family controls](../diagrams/tour/roadmap.svg)

| App | Published | On `develop` |
| --- | --- | --- |
| StreamCore Core | v0.9.4 (build 178) | v0.9.5 (build 194), physical catalog paging migration |
| Metadata Companion | v0.8.7 (build 29) | The same |
| Synced Devices Mesh | v0.8.2 (build 25) | The same |
| Offline Travel Cinema | v0.1.0 (build 2) | The same |

![How the apps work together](../diagrams/tour/apps.svg)

"Released" means: in a signed release, with green automated checks. It does not mean tested on a physical phone; everything after v0.6.7 still needs that test.

## 1. Immediate priorities

1. **Delivery simplification (Core and all add-ons):** one working branch per increment, no separate branches for corrections/docs, one authorized integration PR, automatic merge after required checks where explicitly approved and configured. No repeated owner GO for already authorized development; report only genuine blockers and release decisions. Keep existing protected release flow until an alternative has been implemented and verified.
2. **Test and publish what is ready:** done on 31 December 2026 with v0.9.3 and the [releases of all add-ons](../compatibility.md). Still open: the owner's round with the signed apps on real devices. v0.9.4, with the new search, followed on 1 January 2027. Next is [v0.9.5](#planned-the-order-until-v10).
3. Finish v0.6.8 title-rule reconciliation, in v0.9.5, and compare posters across different titles. Within one title, up to eight confirmed copies already count. Preserve manually confirmed/rejected evidence and original physical stream identity.
4. Continue remaining Core and add-on roadmap. Separate independent add-on versions; increase each Android versionCode monotonically.

## 2. Core

| SemVer | Feature / milestone | State |
| --- | --- | --- |
| v0.6.7 | Trailer & Companion Experience (local trailer foundation; online discovery not shipped) | Released |
| v0.6.8 | Dynamic Title Rules, Universal Matching, Detailview | Released in v0.8.0, with an index that updates itself for the whole catalog. Open: title rules that reach the bundles, and posters across different titles |
| v0.6.9 | Synced Devices Mesh readiness: generic capability, provider/item intersection, durable logical bundle revisions, validated export/import and local metadata reuse | Released in v0.8.0; [foundation](../history/extension-foundation-implementation.md) |
| v0.6.10 | Catalog discovery: rows by channel and genre | Released in v0.8.0; [scope](../technical/catalog-discovery.md) |
| v0.6.11 | Generic knowledge capability pilot | Released in v0.8.0; [scope](../history/knowledge-capability-ipc.md) |
| v0.6.12 | Channel editor and dependable rows | Released in v0.8.0; [scope](../technical/catalog-discovery.md) |
| v0.6.13 | Single-item knowledge pilot | Released in v0.8.0; [scope](../history/real-knowledge-pilot.md) |
| v0.6.14 | Synchronize confirmed movie bundles with paired devices | Released in v0.8.0; [scope](../technical/bundle-knowledge-sync.md), physical test open |
| v0.6.15 | Trailers through an extension | Released in v0.8.0; [scope](../technical/companion-trailers.md), physical test open |
| v0.6.16 | Cinematic interface | Released in v0.8.0; [scope](../technical/cinematic-interface.md), physical test open |
| v0.6.17 | Settings in groups, add-ons in one place | Released in v0.8.0; [scope](../technical/settings-navigation.md), physical test open. Later: install add-ons from this place |
| v0.6.19 | Metadata push without manual confirmation, films without a year, optional automatic batches | Released in v0.8.0; [sync](../technical/bundle-knowledge-sync.md), physical test open |
| Next | Divide metadata lookups between devices; announce provider refreshes to the other devices | Planned after the physical sync test, in the owner's order |
| v0.6.18 | Corrections from the phone test: rails, playback redirects and errors, full-screen trailers | Released in v0.8.0; [rails](../technical/catalog-discovery.md#v0618-correction), physical test open |
| Next | Series bundles between devices, proven on two devices; descriptions and artwork with automatic sharing | Planned; sharing recognised titles without the button was released in v0.8.0, off by default |
| Next | Faster metadata: text before images (the fixed pause between titles is gone in v0.8.2, the limit of 1,000 titles in [v0.9.3](../technical/data-and-battery.md)) | Proposed; [advice](../technical/metadata-speed-and-people.md) |
| v0.9.8 | Encrypted Backup & Restore | Planned; was "later in v0.6.x" until 29 December 2026, then v0.9.5 and v0.9.6 until 30 December 2026, v0.9.7 until 1 January 2027, see [the order](#planned-the-order-until-v10) |
| v0.7.0 | External collections in the rails, list browser, collection editor, availability, swipe on one device | Released in v0.8.0; [design and phases](../technical/external-discovery-collections.md), physical test open |
| v0.7.1 | Completeness per season and episode, release calendar, more discover filters | Released in v0.8.0; physical test open |
| v0.7.2 | Local suggestions with a reason, as a page, rail and swipe pile | Released in v0.8.0; physical test open |
| v0.7.3 | Cinematic series page; swipe card with metadata and trailers; swipe settings in one place | Released in v0.8.0; physical test open |
| v0.7.4 | Swipe together on own devices, live through Mesh v0.7.0-alpha | Released in v0.8.0; [design and rules](../technical/live-swipe.md), physical test open |
| v0.7.5 | Stream to a TV over open standards with this device as the remote | Released in v0.8.0; [design and limits](../technical/stream-to-device.md), physical test open |
| v0.7.8–v0.7.10 | Film series, demo provider, own order per series | Released in v0.8.0; [film series](../technical/film-series.md), [demo](../technical/demo-provider.md), physical test open |
| v0.8.0 | Guided first start, help on every control, Dutch and English | Released; [scope](../technical/help-and-first-start.md), physical test open |
| Later | Personal lists with an account; swiping with friends outside the household | Planned; [phases](../technical/external-discovery-collections.md#phases) |
| v0.8.1 | Smaller app, demo video on request, voluntary support (no payment SDK, ads or paid gates) | Released; [scope](../technical/core-neutrality-and-support.md), physical test open |
| v0.8.2 | One search result per main genre, related titles as full pages, a page for upcoming films, metadata for the open page first | Released in v0.9.3; [priority](../technical/priority-execution.md), physical test open |
| v0.8.3 | TV guide as one timeline for all channels, a page per programme, more fields of the guide | Released in v0.9.3; brought forward from v1.1.x by the owner; [scope](../technical/tv-guide.md), physical test open |
| v0.8.4 | One metadata engine; ratings from several sources in your own order; metadata kept at most 150 days without a refresh | Released in v0.9.3; [scope](../technical/ratings-and-retention.md), physical test open |
| v0.8.5 | Cast and crew with photos, a filmography per person and how much of it the own catalog has | Released in v0.9.3; [scope](../technical/cast-and-crew.md), [advice before it](../technical/metadata-speed-and-people.md#cast-and-crew), works on the owner's phone |
| v0.8.6 | Watch without internet: films, episodes and seasons on the device through an optional add-on, an Offline library, Save locally | Released in v0.9.3; [scope](../technical/offline.md), physical test open |
| v0.8.8 | Titles made ready on another device through Synced Devices Mesh, also episodes | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/another-device.md), physical test open |
| v0.8.9 | A stored title on the TV over the home network | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/film-night.md), physical test open |
| v0.8.11 | Positions of titles on another device come back after a trip | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/another-device.md), physical test open |
| v0.8.19 | Every list with posters looks up what is on screen before all other work, after the opened title | Released in v0.9.3; [scope](../technical/priority-execution.md#v0819--every-list-with-posters), physical test open |
| v0.8.21 | Back clears an active search, a tap on a tab starts it over, and the featured title has a placeholder while it loads | Released in v0.9.3; [scope](../technical/cinematic-interface.md#starting-over), physical test open |
| v0.8.20 | A score appears once instead of changing from one source to another | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/ratings.md#one-number-not-two-after-each-other), physical test open |
| v0.8.18 | Possible titles on the page of a person open their regular details, can be confirmed there, and are recognised without opening them | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/cast-and-crew.md#a-title-that-may-be-in-your-catalog), physical test open |
| v0.8.17 | Extra subtitles through the Metadata add-on, by themselves or chosen with flags and filters, in the player and on the TV | Released in v0.9.3; [scope](../technical/extra-subtitles.md), test with a real source and on the TV open |
| v0.8.16 | http or https is always in view at a source address, with an offer to try http when https fails | Released in v0.9.3; [scope](../history/catalog-management.md#http-or-https-of-a-source), test on a phone open |
| v0.8.15 | Possible films of a series are recognised without opening them | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#a-film-that-may-be-in-your-catalog), physical test open |
| v0.8.14 | A TV that does not know MKV gets the same picture and sound as MPEG-TS, remembered per TV, with the subtitles of the film | Released in v0.9.3; [scope](../technical/stream-to-device.md#mkv-for-a-tv-that-does-not-know-it), test on the TV open |
| v0.8.13 | A stored film is offered to the TV as what it really is, and a refusal is explained | Released in v0.9.3; [scope](../technical/stream-to-device.md#what-the-tv-is-told), test on the TV open |
| v0.8.12 | A film series continues under the Metadata add-on in use, so it is shown once | Released in v0.9.3; [scope](../technical/film-series.md#storage), physical test open |
| v0.8.10 | A trip that fills itself, three episodes ahead, a check of the sound | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/trips.md#a-trip-that-fills-itself), physical test open |
| v0.8.7 | A trip with a departure check, and a simple screen for children | Released in v0.9.3; [scope](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/trips.md), physical test open |
| v0.9.0 | TV and the TV guide in one tab with shared filters and favorites, a guide that refreshes itself, and "watch from the beginning" from the own catalog | Released in v0.9.3; [how it works](../technical/tv-guide.md), [scope of v0.9.x](#planned-v09x-tv-guide-and-synced-profiles), physical test open |
| v0.9.1 | Rows and lists change in place while metadata and bundles arrive, without the placeholder in between | Released in v0.9.3; [scope](../technical/catalog-continuity.md#v091--rows-that-stay), physical test open |
| v0.9.2 | [Send a film to another device](../technical/watch-on.md), which asks whether to watch there; go on where another device stopped, per profile | Released in v0.9.3; [scope of v0.9.x](#planned-v09x-tv-guide-and-synced-profiles) |
| v0.9.2 | [Every collection of a film, and your own films in it](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#a-film-in-several-collections) | Released in v0.9.3; physical test open |
| v0.9.2 | [Share your changes to a film series](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#share-your-changes) with other profiles and devices | Released in v0.9.3; needs no newer add-on, physical test open |
| v0.9.2 | [The featured title at once](../technical/cinematic-interface.md#the-featured-title), rotating, with a pause while you hold it | Released in v0.9.3; physical test open |
| v0.9.2 | The library, Time Machine and long lists change in place too, by one shared solution | Released in v0.9.3; [scope](../technical/catalog-continuity.md#v092--one-solution-for-every-list), physical test open |
| v0.9.3 | A faster app: importing, opening and browsing the catalog, stored metadata and Featured | Released in v0.9.3; measured on a made-up catalog of real size first, see [the order](#planned-the-order-until-v10) |
| v0.9.4 | [One search for films, series, cast and crew](../features/search.md), with suggestions while you type | Released, build 178; physical test open |
| v0.9.5 | [One engine for every poster card](#planned-one-engine-for-every-poster-card) and one form of storage | Planned |
| Later in v0.9.x | [Profiles that travel](#planned-profiles-that-travel) between devices; richer programme details through the Companion; zapping and reminders | Planned; [scope of v0.9.x](#planned-v09x-tv-guide-and-synced-profiles) |
| Later | [Diagnostics](#planned-diagnostics): a log that you switch on yourself and can share | Planned; version not chosen yet |
| v0.10.x | Advanced Playback & Performance | Planned; the first round of speed is v0.9.3 |
| v0.11.x | Android TV, Accessibility & F-Droid readiness | Planned; was v0.9.x until 28 December 2026. An own app on the TV comes after playing from the phone and the TV guide, see [the order](#planned-watching-on-a-tv) |
| v1.0.0 | Stable Release | Planned |
| v1.1.x | Advanced Live TV & EPG, multiview and timeshift evaluation | Planned |
| v1.2.x | Deep Stream Inspection & Distributed Stream Intelligence (expand the early SDM pilot) | Planned |
| v1.3.x | Family Controls, Parental Controls & Viewing Statistics | Planned |

The precise accelerated Core patch numbers are proposals implementing the owner's priority; the broader release trains retain the [project plan](project-plan.md). Self-hosted media servers are outside scope, and so are media downloads in Core itself; since the owner decision of 28 December 2026 the separate add-on [Offline Travel Cinema](#6-offline-travel-cinema) keeps titles for the road. F-Droid acceptance/classification is not guaranteed.

### Planned: the order until v1.0

Owner decision, 29 December 2026: publish first, then tidy up once, then profiles, then backup. Owner decision, 30 December 2026: a faster app comes before that as v0.9.3, and the planned steps move up one version. Their content and order stay the same. Later that day the owner placed the new search as v0.9.5, after tidying up; profiles become v0.9.6 and backup v0.9.7. Owner decision, 1 January 2027: the search is built first, as v0.9.4, and tidying up becomes v0.9.5; [adding people with a tap](add-people.md) becomes v0.9.7, and backup v0.9.8.

| Step | What it brings | Why here |
| --- | --- | --- |
| v0.9.1 and v0.9.2 | Lists that change in place; watching on another device | Released in v0.9.3 |
| v0.9.3 | A faster app: importing, looking up and bundling titles, browsing, Featured and stored metadata. Solved once in the shared parts, not per screen, with tests on a large catalog and on updates of existing data | Every later step uses these parts, and the release has it at once |
| Ecosystem Integration Gate | The versions of all four apps that will really be published, tested together before the owner's round: StreamCore, Metadata Companion, Synced Devices Mesh and Offline Travel Cinema | Before, each app was tested against older, fixed versions of the others. Built; [what it covers](../ecosystem-gate.md) |
| Test and release | A green gate, one round on the owner's devices, then everything since v0.8.1 and the first release of Offline Travel Cinema | Every extra build makes that round larger. Done on 31 December 2026: v0.9.3, Companion v0.8.6, Mesh v0.8.2 and Offline Travel Cinema v0.1.0 |
| v0.9.4 | [One search for films, series, cast and crew](../features/search.md), grouped by kind, with suggestions while you type; and repairs from the first days with v0.9.3 | Released on 1 January 2027; owner UAT not accepted: initial search waits on the combined index. Next maintenance priority: current category near-instant, independent secondary placeholders/results, same metadata and bundle rules in suggestions and subsequent lists |
| v0.9.5 | [One engine for every poster card](#planned-one-engine-for-every-poster-card). One answer to "is this title in my catalog" on every screen; favorites, watchlist, the watched filter and the Time Machine shown per film instead of per stream; own title rules that reach the bundles. Also the [design of one form of storage](#planned-one-answer-and-one-form-of-storage) for profiles and backup | Profiles can only carry a favorite that belongs to a film |
| v0.9.6 | [Profiles that travel](#planned-profiles-that-travel) | Uses the recognition and the design of v0.9.5 |
| v0.9.7 | [Add people with a tap](add-people.md): hold two phones together, choose what the other one gets, and watch there without setting anything up | A profile has to travel before you can hand it over |
| v0.9.8 | Encrypted Backup & Restore | Uses the same design, so nothing is built or migrated twice |
| v0.10.x | Playback and performance, measured on a large catalog on a real device; public lists by theme in the Companion; series between devices | As planned, with two additions. v0.9.3 brings the first round of speed forward; measuring on a real device and playback stay here |
| v0.11.x | Android TV, accessibility, F-Droid readiness and one security review of all add-ons | As planned |

- **The rest of the TV guide** stays in v0.9.x and may be built beside these steps. Dividing lookups between devices stays in v1.2.x.
- **v0.9.5 changes what is shown, not what is kept.** Every stream keeps its own identity and history. Confirmed and refused matches stay as they are, and a new title rule only reviews the bundles it touches.
- **The backup** is one file with a password of its own: settings, sources, profiles, favorites, positions, title rules and match decisions. Links with add-ons and other devices are made again after a restore, because their keys cannot leave the device. Films of Offline Travel Cinema are not in it.

### Planned: one answer and one form of storage

Owner request, 29 December 2026, now for v0.9.5. It was planned as v0.9.3 until 30 December 2026, and as v0.9.4 until 1 January 2027.

![Now three parts of the app have rules of their own; planned is one recognition, and on top of it one form of storage for profiles and backup](../diagrams/one-answer.svg)

- **One recognition.** Lists, film series, people, related titles and the TV guide ask the same part whether a title is in the catalog. It weighs the evidence, the identity and your decisions, and answers sure, possible or no. A screen may still ask for more certainty than another.
- **One form of what you keep.** Before profiles and backup are built, one design covers both: favorites, watchlist, watched titles, positions, title rules and match decisions, each belonging to a film or episode and to a profile. Profiles that travel (v0.9.6) and Encrypted Backup & Restore (v0.9.8) then build on it.
- **What the design has to settle:** how a title is named so that another device or a restored catalog finds it again; what happens to something that has no match there yet; which of two changes counts, and how a removal is remembered; how the form can grow while older versions still read it; and what never goes along, such as keys and, between devices, accounts.
- **One migration at most.** Existing favorites, history and choices are kept. The design is a page in this documentation with its decisions, before any table changes.

### Planned: one engine for every poster card

Owner decision, 31 December 2026, as part of tidying up, now v0.9.5. Until then v0.9.3 only gets the repair of double cards with two accounts at one provider.

**Now** one part decides which streams form a bundle, but screens fetch that bundle in four ways: the flat list, the rails with Discover, the details, and Continue Watching with the history. Favorites, the watchlist and the Time Machine show a card per stream. So the details can show a bundle that a list misses.

**Planned:** one `CardEngine` in Core. Every screen asks it for cards and only chooses the form: a row, a grid or a list. It uses the existing parts for accounts, bundles and metadata, and is not a second matcher.

- **One card** holds the title, year, score and a reference to the poster; a lasting key, the versions and the accounts of each; whether it is available; and favorite, watchlist, watched and position for the whole bundle.
- **Three questions:** the cards of a list, the card of a stream, and whether a title is in the catalog (sure, possible or no). The last one is the [one recognition](#planned-one-answer-and-one-form-of-storage) above; recommendations use it too.
- **Changes arrive one by one,** so the rest of the screen stays in place. Large lists are read in parts.

| Order | What moves to the engine |
| --- | --- |
| 1 | The engine, the card and the two checks below; foundation in build 183, scoped published-card reads migrated, other direct-read boundaries and cross-screen fixtures expand with each migration |
| 2 | Favorites, watchlist, Continue Watching and history; build 184 centralizes reads and stable history keys; build 185 groups saved canonical movies/series before paging; build 186 adds confirmed favorite/watchlist marks and scoped add/remove; build 187 candidate adds movie watched badges/filter and relative progress read projection; build 188 candidate adds explicit status decision precedence for film badges and watched views; build 189 candidate groups confirmed current day events before paging; historical removal proof remains open; remaining filter/read routes and physical playback acceptance remain open |
| 3 | Time Machine |
| 4 | Film series, people, related titles, the TV guide and recommendations; build 191 migrates linked-title opening for film series, people and external collections; build 192 moves guide channel reads and shared title candidates for recommendations/external recognition; full recognition/card parity remains open |
| 5 | Rails, Discover, Featured and Swipe; build 183 moved published rail reads, build 193 retires direct Featured and Swipe opening paths; full shared card parity remains open |
| 6 | The large lists of Films and Series, together with the details; build 194 moves the existing physical page and look-ahead routes to CardEngine, retaining ViewModel cache ownership. Detail and full card parity remain open |

The bounded metadata-turn and collection repair (build 179) is integrated and exact CI is green. The owner directed the compact reserved process strip correction (build 181, merged after exact green candidate gates), then the search latency repair (build 182 candidate; current category first; other categories progress independently; physical latency acceptance open), before the broader CardEngine migration. Keep this maintenance in v0.9.5; profiles retain v0.9.6. Quota waits retain priority and are not title failures. Guava's security advisory GHSA-xxph-c9ww-hj94, routine dependency updates and investigation of intermittent two-device synchronization are part of v0.9.5, with independent checks. The Raspberry Pi Server add-on remains deferred; the approved v0.9.7 NFC and v0.9.8 backup order is unchanged.

The [CardEngine foundation](../technical/card-engine.md) defines the first read boundary for published cards. It deliberately does not move personal library state or identity decisions yet.

Owner reaffirmed 2 January 2027: feature freeze; no new parallel state or screen-specific matching. Build 190 replaces repeated publication SQL with shared identity-owner predicates, removes the obsolete rail query and strengthens its boundary. [Personal-state contract](../technical/personal-state.md) is the common design for future profile/backup work, not a new storage implementation. Finish shared card model, remaining read routes and removal of old paths before v0.9.6.

Each step removes the old way. Two checks keep screens from going around the engine: one test catalog that must give one card with the same number of versions on every screen, and a check in the build that fails when a screen fetches bundles, sources or cards from the database itself. Existing exceptions stand on a list that may only get shorter.

### Planned: v0.9.x, TV guide and synced profiles

Owner decision, 28 December 2026: everything around the TV guide and the synced profiles belongs to v0.9.x. Release preparation with Android TV, accessibility and F-Droid moves to v0.11.x, the last step before v1.0.0. The numbers v0.9.0 and v0.9.1 may change places, depending on what is ready first.

| Part | What it brings | What exists |
| --- | --- | --- |
| TV and guide | One place at the bottom of the app, with a button next to the search field to change between channels and guide; filters and the group editor stay. Later richer programme details, see the [next steps](../technical/tv-guide.md#next-steps) and the [source order](#planned-tv-programme-details-and-source-order) | [The timeline and a page per programme](../technical/tv-guide.md) |
| Send a film | The other device asks whether to watch there, and starts where you were | Pairing through Synced Devices Mesh, and [making titles ready on another device](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/another-device.md) |
| Synced profiles | A profile has favorites, watched titles and positions on every device, and may have a default device. Somebody can also watch on the device of another by switching to their own profile | [Local profiles](../technical/local-profiles.md), separate on each device |

An app on a TV gets no profile of its own: there you choose which profile is watching. It is part of v0.11.x or later.

### Planned: watching on a TV

Owner decision, 28 December 2026: no own app on a TV yet. First playing from the phone and the TV guide are finished; the TV app moves back. The version numbers of the later steps are open.

| Order | Step | What exists | What is missing |
| --- | --- | --- | --- |
| 1 | Playing from the phone to the TV, dependable for films, episodes and live TV, with subtitles | [Built](../technical/stream-to-device.md); one stored film with a subtitle played on the owner's LG TV | Proof on the TV for MKV as MPEG-TS, live TV, episodes and [extra subtitles](../technical/extra-subtitles.md) |
| 2 (v0.9.x) | TV and guide in one place, richer programme details, refreshing the guide by itself | [One tab, the timeline, a guide that refreshes itself](../technical/tv-guide.md), released in v0.9.3 | The [next steps](../technical/tv-guide.md#next-steps) of the guide |
| Later (v0.11.x) | StreamCore on Android TV | Catalog, player and add-ons of the Android app | Screens for a distance, operation with a remote control, a place in the TV's launcher |
| Later | The phone helps the TV: passing on a source, continuing on every device, one stream per account | Pairing and film knowledge through Synced Devices Mesh; positions of offline titles only | The rest of [the plan](webos-onderzoek.md#de-tv-als-eindapparaat) (Dutch) |
| Later | The guide and zapping with a remote control; titles kept on the TV or a USB drive | The timeline for touch; Offline Travel Cinema on phones and tablets | A version for the TV |
| Later | LG webOS and Samsung Tizen | [Research and trials](webos-onderzoek.md) (Dutch) | A separate web app; a small measuring app on a real TV comes first |

Android TV can use the existing Android app. webOS and Tizen cannot run it and need their own.

### Planned: diagnostics

Owner request, 29 December 2026: switch on a log when something goes wrong, and share it with whoever looks into the problem. Not built yet, and the version is open.

What exists stays: the measurements of the last import, the processes bar with the latest tasks, and the stream information in the player. Each shows its own part, on screen only.

Proposed, still to be decided by the owner:

- **Off by default.** You switch it on, repeat what went wrong, and switch it off again.
- **You share it yourself.** You see the log first, and choose where it goes. StreamCore sends nothing on its own.
- **Without passwords and addresses.** Accounts, keys and addresses of providers are left out when the log is written, not only when it is shared.

To settle before building: whether titles and names of devices may be in it, how much is kept and for how long, and whether the add-ons write in the same log.

## 3. Metadata Companion (TMDB)

| SemVer | Feature | State |
| --- | --- | --- |
| v0.1.7-alpha | Metadata, artwork, secure pairing, adaptive API pacing | Released |
| v0.1.8-alpha | Trailers from Digital Digest and Internet Archive, optional proxy | Released in v0.8.0; physical test open |
| v0.4.0–v0.6.2-alpha | Lists and season schedules, film series, demo data, timelines that update themselves | Released in v0.8.0; physical test open |
| v0.7.0-alpha | One setup page during the first start of StreamCore, adaptive pace | Released in v0.8.0; physical test open |
| v0.8.0 | From book to film and Anniversaries today | Released; [how the lists are made](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/books-and-anniversaries.md), physical test open |
| v0.8.1 | Optimized release: about 10 MB instead of 27 | Released; physical test open |
| Later | Several titles at once | Proposed; [advice](../technical/metadata-speed-and-people.md) |
| Later | Richer details and discovery | Planned |
| v0.8.2 | IMDb ratings and vote counts, with IMDb and TMDB in the order you choose | Released in v0.8.6, with StreamCore v0.8.4; [how it works](../technical/ratings-and-retention.md), [scope](#released-imdb-ratings-and-source-order), physical test open |
| v0.8.3 | Person references, photos and the work of a person, for cast and crew in StreamCore | Released in v0.8.6, with StreamCore v0.8.5; [how it works](../technical/cast-and-crew.md), works on the owner's phone |
| v0.8.4 | Subtitles from OpenSubtitles.com, SubDL and Gestdown, each off by default, with the user's own free key where one is needed | Released in v0.8.6, with StreamCore v0.8.17; [how it works](../technical/extra-subtitles.md), test with real accounts open |
| Later | Details for TV guide programmes and episodes, from sources in the order you choose | Planned; [scope](#planned-tv-programme-details-and-source-order) |
| Later | Distributed API lookups & shared knowledge | Planned |
| v1.0.0 | Stable Release | Planned |

### Released: IMDb ratings and source order

Owner request, 27 December 2026. In the owner's experience, IMDb has better filled ratings and vote counts than TMDB.

- **Only the rating and the number of votes** can come from IMDb. Posters, backdrops, titles, summaries, people, trailers and lists stay with TMDB.
- **Order the sources** the way trailer sources are ordered now: the add-on reports which rating sources are on, and the user puts them in order in StreamCore. The first source that has a rating for the title is used; the next one fills the gap.
- **Rating and votes stay together.** Both come from the same source, with its name shown. They are never averaged or mixed.
- **Generic in Core.** Core handles rating sources as opaque IDs with a label, so another source can be added later without a change in Core. IMDb is asked, stored and enforced in the Companion, off by default, and offered during onboarding.
- **Exact match only.** The link is the IMDb ID that TMDB already supplies with the details. Without that ID the title keeps its TMDB rating; there is no search by title. IMDb adds better scores, not speed; see the [advice on speed and storage](../technical/metadata-speed-and-people.md).
- **Proposed source:** the daily ratings file from the [IMDb Non-Commercial Datasets](https://data.imdb.com/non-commercial-datasets), which holds the title ID, average rating and vote count. StreamCore keeps only scores of titles in the own catalog; the Companion keeps the file, because it does not know the catalog. No title is sent to IMDb. No scraping of the website.

Terms checked on 27 December 2026: possible when each user downloads the file on the own device; not when we ship the scores; strictly read, also not through Mesh, but the owner decided that [paired devices share them](../technical/metadata-speed-and-people.md#owner-decision-27-december-2026). No IMDb logo. See the [conditions and what stays uncertain](../technical/metadata-speed-and-people.md#terms-of-imdb-and-tmdb-checked-27-december-2026).

Built: lists that sort or filter by rating keep TMDB scores. Still to settle: whether [IMDb's terms](https://help.imdb.com/article/imdb/general-information/can-i-use-imdb-data-in-my-software/G5JTRESSHJBBHTGX) allow this in a publicly distributed app (personal and non-commercial use only, no republished database, required attribution, permission can be withdrawn); and the download size on a phone (7 MB in 2023).

### Planned: TV programme details and source order

Owner request, 27 December 2026. A programme in the TV guide gets a richer page: picture, summary, cast, season and episode, also for Dutch channels.

- **Order the sources in StreamCore**, the way trailer sources are ordered now: the add-on reports which sources are on, and the user moves them up or down in Core. The first source that has a part is used; the next one fills the gap. The name of the source is shown with it.
- **Starting order**, which the user can change:

| Order | Source | Used for | Access |
| --- | --- | --- | --- |
| 1 | The user's own guide | Description, episode title and number, picture, when the guide sends them | Already in Core |
| 2 | TMDB | Pictures, cast, information about the programme | Already in the Companion |
| 3 | TVmaze | Episode titles and dates | [Free, CC BY-SA with attribution](https://www.tvmaze.com/api) |
| 4 | TheTVDB | Episode summaries | [A contract, or a paid subscription per user](https://github.com/thetvdb/v4-api); optional |

- **Channel, title and times always come from the guide.** Only the guide knows what is really broadcast. The order decides the rest.
- **Generic in Core.** Core sees the add-on's sources as opaque IDs with a label, so a source can be added later without a change in Core. Each source is asked, stored and enforced in the Companion, off by default, and offered during onboarding.
- **Only for the programme you open.** Nothing is looked up for the whole guide. A lookup sends the programme title and what is needed to find the episode, and the Companion says so before a source is turned on.
- **Match episodes on broadcast date first.** Sources number seasons differently: the same run of a Dutch series is season 15 at one source and 16 at another. An uncertain match shows "not available", never a guess. Daily news and talk shows often have no episode text anywhere.
- **Separate from the order of rating sources.** Posters and details of films and series in the catalog stay with TMDB, as described above.

To settle before building: how well TMDB covers Dutch episodes (not measured yet, needs a test with an API token); what the ShareAlike condition of TVmaze means for data kept on the device; and whether TheTVDB allows a user's own subscription in an open source app, and on what terms.

## 4. Synced Devices Mesh (SDM)

| SemVer | Feature | State |
| --- | --- | --- |
| v0.1.0–v0.4.x | Device identity, QR pairing, encrypted local connection, discovery, connection with Core | Released in v0.8.0; physical test open |
| v0.5.0-alpha | Movie knowledge between Core apps: durable queue, scoped session, confirmation | Released in v0.8.0; physical test open |
| v0.6.0-alpha | Pairing by touch or one scan, descriptions and artwork | Released in v0.8.0; physical test open |
| v0.7.0-alpha | Live rooms for swiping together | Released in v0.8.0; physical test open |
| v0.8.0 | First signed release, pairing during the first start of StreamCore, Dutch and English | Released; physical test open |
| v0.8.1 | Optimized release: about 3 MB instead of 22 | Released; physical test open |
| StreamCore v0.9.2 | [Watch on another device](../technical/watch-on.md): send a film, yes or not now, and continue watching per profile | Released; needs no newer add-on, physical test open |
| Mesh v0.8.2 | [A question goes first](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/technical/bundle-sync.md#what-goes-first), also during a long synchronization | Released; with StreamCore from build 142, physical test open |
| StreamCore v0.9.x | [Profiles that travel](#planned-profiles-that-travel) | Planned |
| StreamCore v0.9.7, with a new Mesh | [Add people with a tap](add-people.md) | Planned |
| Later | Series proven on two devices, descriptions and artwork without a button, dividing lookups with quotas and task takeover | Planned; recognised films without a button were released in v0.8.0, off by default |
| Later | Optional off-LAN connectivity, store-and-forward, conflict review | Planned |
| With Core v0.9.x | Sending a film needs nothing new in Mesh; what the travelling profiles need is not settled | [Scope](#planned-v09x-tv-guide-and-synced-profiles) |
| Later | Optional profile continuity and distributed stream inspection, separately scoped | Planned |
| v1.0.0 | Stable Release | Planned |

### Planned: profiles that travel

Owner request, 28 December 2026, for v0.9.x. Everybody has a profile, most have a device of their own, and anybody can pick up another device and go on in their own profile, for example when a battery is empty.

- **Bring a profile to another device.** Choose it from a linked device instead of typing the name again. Until then the same name means the same person.
- **Favorites, watchlist, finished titles and places** go along with the profile, per part to switch off.
- **A usual device per profile.** You send a film to a person; StreamCore picks the device where that profile is in use, and otherwise the usual one.
- **A TV has no profile of its own.** A later TV app asks who is watching, and shows the favorites of that profile.
- **For any group of people.** The app says "profile", never "family".

A profile is not a login. Protection with a PIN stays a [separate plan](family-controls-statistics-roadmap.md). To settle before building: what happens when two devices change the same list, as part of the [shared design](#planned-one-answer-and-one-form-of-storage), and how to leave a borrowed device without a trace.

### Pilot: enrich a household's authorized IPTV catalog faster

Core remains authoritative. Only exact matching configured provider domains and locally authorized common items may exchange knowledge or claims. See [provider intersection and bundle revisions](../technical/provider-scope-revision.md). Each device retains its own IPTV provider access and local catalog; the add-on supplies optional scoped evidence/transport. No server, mandatory account, telemetry or shared IPTV/API credentials. Prefer explicitly paired local-network devices; no automatic public discovery or WAN exposure.

- Establish a reviewed versioned capability and Android caller/signer authorization. Pair by explicit user consent, mutually authenticated keys, revocable grants, and encrypted transport using reviewed standard libraries/protocols (no custom cryptography).
- Share only permitted metadata results and provenance, canonical external IDs/title/year/type, approved matching evidence and freshness/revision information. No raw stream URLs, provider credentials, account tokens, personal history or children data by default. Share data only where provider terms permit; do not replicate restricted artwork/content.
- Never assume equal provider IDs across sources or devices. Local Core maps compatible evidence to visible authorized streams, rejects ambiguous identities and preserves manual local decisions. No auto-merge across conflicting years/identities.
- For an agreed request key (metadata namespace/type/title or external ID/year/language), reuse a compatible fresh result locally first; coordinate bounded request claims across available paired peers. One eligible device makes the lookup under its own configured credentials and account limits; share permitted result, not credentials. Handle disconnects, expiry and retry with bounded leases and idempotent application. Duplicate work may occur during partitions; never promise exactly-once network calls. Respect upstream cooldown, Retry-After and provider connection limits.
- Incrementally import/reuse results, not full catalog copies; measure local hit rate, calls avoided, completion time, failures and duplicate requests. Retain independent local functioning without the add-on.
- Pilot acceptance: two devices with overlapping authorized catalog, verified local identity reconciliation on actual data; manual rejection preserved; second device receives permitted metadata without redundant fresh lookup; simultaneous demand, disconnect/reconnect, expiry, replay, revocation, different provider IDs, quotas, nonmatching years, no-secret checks and no-addon regression. Synthetic tests plus real-device acceptance; no real API secrets in CI.

Advanced distributed stream inspection remains in v1.2.x. See [Core capability foundation](../technical/core-foundation.md), [import integrity](../technical/stream-import-integrity.md), [distributed intelligence](distributed-stream-intelligence-roadmap.md).

## 5. Community Companion

| SemVer | Feature |
| --- | --- |
| v0.1.x | Secure Friends & Invitations |
| v0.2.x | Shared Watchlists & Recommendations |
| v0.3.x | Mutual Discovery & Swipe to Watch |
| v1.0.0 | Stable Release |

All planned, after SDM readiness and separate authorization. Consent, revocation and Core-local profile eligibility apply.

## 6. Offline Travel Cinema

A separate, optional add-on with its own repository. Owner decision, 28 December 2026. [How it works together with Core](../technical/offline.md).

| Step | Feature | State |
| --- | --- | --- |
| v0.1.0 | One device: films, episodes and seasons, sealed storage, Save locally | Released, with StreamCore v0.8.6; physical test open |
| StreamCore v0.8.7 | A trip with a date, a check before you leave, a simple screen for children | Released; needs no newer add-on, physical test open |
| StreamCore v0.8.8 | Preparing the tablet from your own phone through Synced Devices Mesh, also episodes | Released; needs no newer add-on, physical test open |
| StreamCore v0.8.9 | Film night: a stored title on the TV over the home network | Released; needs no newer add-on, physical test open |
| StreamCore v0.8.10 | Fill a trip by itself, the next episodes ahead, a check of the languages | Released; needs no newer add-on, physical test open |
| StreamCore v0.8.11 | Back home: go on where the other device stopped | Released; needs no newer add-on, physical test open |
| StreamCore v0.8.12 | Every collection once, also after changing the Metadata add-on | Released; needs no newer add-on, physical test open |
| Next | Storage on Android TV | Planned |
| Later | Watching together on two tablets | Planned |

## 7. Potential further add-ons

| Add-on | Scope |
| --- | --- |
| Trailer Companion | Privacy-conscious authorized trailer discovery/playback; no account or tracking; YouTube trailers only open outside StreamCore, by the user's choice, off by default |
| TVDB Companion | Optional series metadata |
| Trakt Companion | Optional watch history and discovery |
| Family Companion | Optional cross-device family-policy transport; local Core enforcement remains independent |

These are feasibility proposals, not development authorization or claims about APIs/licensing. Family policy transport remains optional rather than required for local parental controls.

## 8. Delivery simplification — proposed operating model

- Keep `main` as published source and `develop` as development integration for now; retain immutable version tags. One branch per increment, all corrections on that branch. No per-fix PR or duplicated GO. No automatic archival/deletion of historical refs.
- GitHub Allow auto-merge was explicitly authorized, enabled and verified for Core and Metadata Companion on 23 December; enable it **per authorized PR** after review of scope. Required status checks, no force push, no bypass and signing protection remain unchanged. The setting does not itself merge any PR. Use merge commits; automatic publication is not implied.
- Avoid duplicate full build/release passes where the same source and verified risk class can be safely reused; any workflow redesign needs exact-SHA and combined-tree validation, fail-closed classification, artifact provenance and tested first adoption. Do not remove tests, secret/history scanning, neutrality, APK scans, upgrade tests, immutable tags or certificate pinning to save time. Docs-only updates should not rebuild APKs.
- Official releases retain explicit publication authorization and isolated signing approval with current keys until the replacement flow is reviewed and verified. Do not touch secrets, environment branch policies or repository visibility merely to reduce clicks.
- Future optional refactor: consolidate release orchestration into one dispatch from a verified protected ref, with signing approval as the only interactive gate and publication anchored to the tested SHA. Requires changes to both workflow and environment policy; not effective yet.
- Do not require owner confirmation for every routine authorized development commit; require explicit approval for public release, security-sensitive changes, new credentials/permissions and any irreversible action. Keep the owner informed of true failures instead of asking them to manage GitHub.

Current effective controls: both Core aggregate checks, protected PR integration and release refs, release immutability and protected signing remain in force. Auto-merge is enabled for Core, Metadata Companion and Mesh. Mesh main is protected by active required PR, Android CI aggregate gate, no force push/deletion and no bypass. See [branching](../branches.md), [CI policy](ci-policy.md) and [release process](../release-process.md).

[Synced Devices Mesh repository](https://github.com/onassau/StreamCore-SyncedDevicesMesh) — pairing, encrypted local transport and Core integration work in v0.6.0-alpha; see [bundle sync](../technical/bundle-knowledge-sync.md). The [Mesh IPC v1 contract](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/main/docs/mesh-ipc-v1.md) records the original proposal. Later transport options: optional BLE/mDNS/Wi-Fi/NFC/QR discovery, encrypted local peer sessions, optional user-managed overlay (Tailscale/Headscale/WireGuard), evaluate Iroh/QUIC; signed observations, content addressing, Merkle/delta sync, bounded leases, explicit revocation and local decisions first. No mandatory server/account.

## Cross-platform direction

Android remains the implementation priority. iOS/iPadOS, LG webOS, Samsung Tizen and Windows are future independent adapters; no release milestone or feature parity promised. [Platform-neutral architecture](../technical/platform-architecture.md) defines stable domain semantics, wire conformance, capability negotiation and optionality. Do not rewrite Core merely to preempt future ports.
