# StreamCore handbook

[What StreamCore does, in pictures](../README.md) · [What changed](../CHANGELOG.md) · [Nederlandse handleiding](nl/handleiding.md)

This handbook reads from front to back: first you install StreamCore, then you discover what it can do, then you look up a switch or solve a problem. The last two chapters are for people who want to know how it works inside.

![How StreamCore, your sources, your TV and the three add-ons work together](diagrams/system-map-v092.svg)

## 1. Getting started

| Page | You learn |
| --- | --- |
| [Installing StreamCore](guide/installation.md) | Download, update, test builds, and all versions |
| [Connecting your subscription](guide/sources.md) | Accounts, playlists and synchronizing |
| [The first start and help](guide/first-start.md) | The tour, and an explanation of anything you tap |
| [Trying the demo](guide/demo.md) | Look around without a subscription |
| [Choosing the language](guide/language.md) | English or Dutch |
| [Connecting an add-on](guide/add-ons.md) | What the three add-ons bring, and how to pair one |

## 2. Everything you can do

| Page | You learn |
| --- | --- |
| [Browsing films, series and channels](guide/catalog.md) | Rows, lists, filters and details |
| [Watching and the player](guide/playback.md) | Languages, resuming and gestures |
| [Bundles and Smart play](features/bundles.md) | One card per film, and the version that fits you |
| [Failover](features/failover.md) | What happens when a stream breaks off |
| [TV and the TV guide](features/tv-guide.md) | What is on, and watching from the beginning |
| [Streaming to a TV](features/stream-to-tv.md) | The big screen, with your phone as the remote |
| [Series](features/series.md) | Progress, new episodes and what comes next |
| [Library](features/library.md) | Continue watching, watchlist and favorites |
| [Profiles](features/profiles.md) | Everybody their own history and choices |
| [Searching](features/search.md) | Movies, series and people, with suggestions |
| [Discover and swipe](features/discover.md) | Suggestions, own collections and choosing together |
| [Two accounts at one provider](features/two-accounts.md) | Every stream once, through the account that is free |
| [Time Machine](features/time-machine.md) | What your provider added and removed |
| [Less data and battery](features/speed-and-data.md) | What stays on your device |

What an add-on brings is described at that add-on: [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/README.md), [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/README.md) and [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/README.md).

## 3. Settings and help

| Page | You learn |
| --- | --- |
| [All settings](guide/settings.md) | Every group, every switch and what it does |
| [Privacy](guide/privacy.md) | What stays on your device and what leaves it |
| [Troubleshooting](guide/troubleshooting.md) | A symptom, the cause and what to do |
| [Which versions work together](compatibility.md) | StreamCore and the add-ons, per build |
| [What works, and how we know](what-works.md) | What is tested, and what was tried on a real device |
| [Security of StreamCore](../SECURITY.md) | Reporting a weakness |

## 4. How it works

Start with the [architecture](technical/architecture.md); it shows how the parts belong together. The [diagrams](diagrams/README.md) stand together on one page.

**The catalog**

| Page | Explains |
| --- | --- |
| [Core foundation](technical/core-foundation.md) | The decisions everything else builds on |
| [Reading a catalog](technical/async-catalog.md) | How a large list comes in without blocking the app |
| [Import integrity](technical/stream-import-integrity.md) | Why the numbers are right |
| [Provider scope and revisions](technical/provider-scope-revision.md) | What belongs to which provider |
| [Accounts and streams](technical/stream-accounts.md) | How one stream is recognised through two accounts |
| [Catalog discovery](technical/catalog-discovery.md) | Rows, genres, and what is new and popular |
| [Search](technical/intelligent-search.md) | How a query runs |
| [Time Machine](technical/catalog-time-machine.md) | How changes are recorded |
| [The TV guide](technical/tv-guide.md) | Programmes, times and matching with your catalog |
| [Speed](technical/speed.md) | What was measured and how to repeat it |

**One card per title**

| Page | Explains |
| --- | --- |
| [Logical catalog entries](technical/logical-catalog-entries.md) | What a title is, apart from its streams |
| [Title and language recognition](technical/title-language-recognition.md) | Reading a file name |
| [Title rules](technical/title-rules-detail.md) | Your own rules on top |
| [Progressive identity index](technical/progressive-identity-index.md) | How versions are compared in the background |
| [Poster matching](technical/automatic-poster-matching.md) | When two posters are the same |
| [Seamless catalog](technical/seamless-catalog.md) | How the list stays put while cards join |
| [Catalog continuity](technical/catalog-continuity.md) | One solution for every list |

**Watching**

| Page | Explains |
| --- | --- |
| [Smart playback](technical/smart-playback.md) | How a score is made |
| [Failover](technical/seamless-failover.md) | Recovery, step by step |
| [Playback continuity](technical/playback-continuity.md) | Where a position is kept |
| [Watch state and history](technical/watch-state-history.md) | Seen, half seen, unseen |
| [Series](technical/series-intelligence.md) | The next episode |
| [Library](technical/my-library.md) | What the sections contain |
| [Profiles](technical/local-profiles.md) | What is shared and what is not |
| [Streaming to a device](technical/stream-to-device.md) | DLNA, FCast and converting MKV |

**The app**

| Page | Explains |
| --- | --- |
| [Cinematic interface](technical/cinematic-interface.md) | Motion, the spotlight and the edges of the screen |
| [Settings navigation](technical/settings-navigation.md) | How the settings are built |
| [Help and first start](technical/help-and-first-start.md) | The files behind the explanation |
| [App language](technical/app-language.md) | How a text is translated |
| [Demo provider](technical/demo-provider.md) | A complete provider inside the app |
| [Priorities](technical/priority-execution.md) | What goes first |
| [Resource management](technical/resource-management.md) | Limits in the background |
| [Data and battery](technical/data-and-battery.md) | What is fetched again, and when |

**Working with add-ons**

| Page | Explains |
| --- | --- |
| [Core and add-ons apart](technical/core-neutrality-and-support.md) | The border between the apps |
| [The connection](technical/headless-ipc.md) | How the apps talk to each other |
| [Metadata, reliability](technical/metadata-reliability.md) and [speed](technical/metadata-speed-and-people.md) | Lookups and people |
| [Film series](technical/film-series.md) · [Collections](technical/external-discovery-collections.md) · [Cast and crew](technical/cast-and-crew.md) | Core's half of the Companion features |
| [Ratings](technical/ratings-and-retention.md) · [Subtitles](technical/extra-subtitles.md) · [Trailers](technical/companion-trailers.md) | Core's half of the Companion features |
| [Knowledge sync](technical/bundle-knowledge-sync.md) · [Live swiping](technical/live-swipe.md) · [Watch on another device](technical/watch-on.md) | Core's half of the Mesh features |
| [Watching without internet](technical/offline.md) | Core's half of Offline Travel Cinema |
| [Platform architecture](technical/platform-architecture.md) | What stays the same outside Android |

## 5. Building along

| Page | Explains |
| --- | --- |
| [Building StreamCore](development/building.md) | From source to app |
| [Maintainer guide](../AGENTS.md) | The rules for every change |
| [Branches](branches.md) · [Versioning](development/versioning.md) | Names and numbers |
| [Tests and checks](development/ci-policy.md) · [All apps together](ecosystem-gate.md) | What has to be green |
| [Security checks](continuous-security.md) | What is scanned |
| [Releasing](release-process.md) · [Signing](development/signing.md) · [Stores](development/store-publishing.md) | From test build to release |
| [Roadmap](development/roadmap.md) · [Project plan](development/project-plan.md) · [Backlog](development/product-backlog.md) | What is coming |
| [Personal library](development/personal-library-roadmap.md) · [Shared knowledge](development/distributed-stream-intelligence-roadmap.md) · [Family controls](development/family-controls-statistics-roadmap.md) · [Design of the search](development/search-suggestions.md) · [Add people with a tap](development/add-people.md) · [webOS research (Dutch)](development/webos-onderzoek.md) | Plans per subject |
| [Protection of the branches](governance/rulesets/README.md) | The rules on GitHub |
| [Release notes](releases/README.md) | What was written with each release |
| [Archive](history/README.md) | Earlier designs and test reports, kept as a record |
