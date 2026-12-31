<img src="docs/images/showcase/en/hero.webp" alt="StreamCore. IPTV, the way it should be. Powerful, no ads, no nonsense." width="100%">

# StreamCore

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalog integration (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)
[![Signed release](docs/badges/release.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.8.1)
[![Development version](docs/badges/development.svg)](https://github.com/onassau/StreamCore/tree/develop)

[Lees in het Nederlands](docs/nl/README.md)

**The IPTV Media Library for Android.** You already pay for IPTV. StreamCore turns that endless list into something you want to open every evening: big pictures, one card per film, the right version in one tap, and a fair way to choose together.

[**Download the signed release v0.8.1**](https://github.com/onassau/StreamCore/releases/tag/v0.8.1) · [Test builds](#versions) · [What’s new](CHANGELOG.md) · [Architecture](docs/architecture.md)

Android 10 or later. Free and open source. No ads, no tracking, no StreamCore account. In Dutch and English.

| | |
| --- | --- |
| **One card per film** | Six copies in your list become one card, with every version still there |
| **It picks, you decide** | Smart Play ranks the versions and gives its reason |
| **Choose together** | Everybody swipes on their own device; a shared like is a match |
| **Yours only** | Catalog, history and choices stay on your device |

<img src="docs/images/showcase/en/bundle.webp" alt="Six streams, one film. A film card with six versions, and the list of streams with a recommended one." width="100%">

### One film, six streams, zero clutter

**Seamless** brings the copies of a film together across languages, qualities and providers. **Smart Play** learns which audio and subtitles each version really has and puts the best one on top: **Balanced**, **Picture quality** or **Data saver**. Does a stream break off? Optional **Seamless Failover** checks another version and continues where you were.

![Three copies become one card. The most visible cover, B, stays in place.](docs/diagrams/tour/seamless.svg)

[Smart Play](docs/smart-playback.md) · [Poster matching](docs/automatic-poster-matching.md) · [Seamless Failover](docs/seamless-failover.md)

<img src="docs/images/showcase/en/order.webp" alt="The whole story in the right order. A film series by release and by the timeline of the story." width="100%">

### Every film of the series, and the one you miss

Winter came out first, but the story starts in spring. Switch between **By year** and **Timeline** and see it at once, or drag the films into an order of your own under **My order**. Each collection shows what you have, what you have seen and what is next.

![Four films by release and the same four by the timeline of the story.](docs/diagrams/tour/order.svg)

[Film series](docs/film-series.md)

<img src="docs/images/showcase/en/together.webp" alt="Stop scrolling, start swiping. An invitation to two devices, a film card and seven matches." width="100%">

### Friday night, solved in three minutes

Swipe alone, pass one phone around, or invite the other devices in the house. The pile holds only films that everybody can play. Nobody sees who refused what until all are done.

![Three people like the same film on their own device; that film is the match.](docs/diagrams/tour/together.svg)

[Swipe together](docs/live-swipe.md)

<img src="docs/images/showcase/en/series.webp" alt="Pick up right where you left off. A series page with seasons and episodes." width="100%">

### Your series know where you are

Progress per episode and season, the next episode, episodes that your provider lacks, and a calendar with what is coming. **Library** keeps Continue Watching, your watchlist and favorites, per person with [personal profiles](docs/local-profiles.md).

![A season with seen, half-seen and missing episodes, and one button to continue.](docs/diagrams/tour/series.svg)

[Series Intelligence](docs/series-intelligence.md)

<img src="docs/images/showcase/en/tv.webp" alt="What is on right now? TV channels with the current programme and a TV guide." width="100%">

### Live TV without the zapping

Search for a team, a show or a channel, and open it straight from the guide. Star what you watch, hide what you never use. Tuned in halfway? If the film is in your own catalog too, watch it from the beginning. Or send it to the big screen and use your phone as the remote.

![A list of channels, and the same channels with what is on now and next.](docs/diagrams/tour/tv.svg)

[TV guide](docs/tv-guide.md) · [Connect a guide](docs/guide/sources.md) · [Stream to a TV](docs/stream-to-device.md)

<img src="docs/images/showcase/en/watch.webp" alt="Start here, finish there. Choosing a device for a film, and the question on that device." width="100%">

### Start on your phone, finish on the tablet

Send a film to another device in the house. It asks once whether to watch, and goes on at the minute where you were. Every profile can also continue on any linked device. Development version, with the optional Synced Devices Mesh.

![Send a film, the tablet asks, and it goes on where you were.](docs/diagrams/tour/watch.svg)

[Watch on another device](docs/watch-on.md)

<img src="docs/images/showcase/en/subtitles.webp" alt="Your language, even when the stream has none. A list of found subtitles, and the preferences." width="100%">

### Subtitles in your own language

The stream has none, or not in your language? One tap finds them, with flags and filters, in the player and on the TV. Development version, with the optional Metadata Companion.

![Choose your language, one tap finds subtitles, and they stand under the film.](docs/diagrams/tour/subtitles.svg)

[Extra subtitles](docs/extra-subtitles.md)

<img src="docs/images/showcase/en/cast.webp" alt="Where do I know them from? The cast of a film, and everything of one person." width="100%">

### “Where do I know them from?”

Tap a face under the film. You see all their films and series, and how many of them you already have. Development version, with the optional Metadata Companion.

![Tap a face, see all the work, and how much of it you have.](docs/diagrams/tour/cast.svg)

[Cast and crew](docs/cast-and-crew.md)

<img src="docs/images/showcase/en/accounts.webp" alt="Two accounts, one clean catalog. One provider with two accounts, and a film whose stream shows once." width="100%">

### Two accounts, and still one of everything

Two accounts at the same provider do not double your list. Every stream shows once, and plays through the account that has room. Development version.

![One film that two accounts can play; the first is in use, so the second plays it.](docs/diagrams/tour/accounts.svg)

[One stream, several accounts](docs/stream-accounts.md)

<img src="docs/images/showcase/en/addon.webp" alt="Works alone, shines together. The same film without and with the optional Metadata Companion." width="100%">

### Four apps, and you choose which

StreamCore is complete by itself. The optional [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion) adds ratings, cast, film series and trailers. The optional [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh) connects your own devices directly. The optional [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema), still a test version, keeps films and episodes for the road. None of them ever receives your stream addresses or passwords. Where you stopped only goes to your own devices, and only for something you switched on or sent there.

![StreamCore on top, with the optional Companion, Mesh and Offline Travel Cinema below, each with one job.](docs/diagrams/tour/apps.svg)

[How the apps work together](docs/architecture.md) · [What works, and how we know](docs/what-works.md)

<img src="docs/images/showcase/en/demo.webp" alt="No subscription? Try it anyway. One button fills the app with the demo provider." width="100%">

### See for yourself, right now

The demo provider is inside the app: bundles, film series, channels, a guide and even people to swipe with. All titles are fictional and every stream plays Big Buck Bunny. That video is fetched once from this repository, when you ask for it. The panels on this page show exactly that demo.

![An empty app, and one tap later 49 films, 15 series and 14 channels.](docs/diagrams/tour/demo.svg)

[About the demo provider](docs/demo-provider.md)

## And there is more

<img src="docs/images/showcase/en/timemachine.webp" alt="See what your provider changed. The Time Machine with the changes of a day, and the films." width="100%">

Your provider changes its catalog without telling you. The Time Machine shows it per day.

![Yesterday three films; today one is the same, one changed, one is new and one is gone.](docs/diagrams/tour/time-machine.svg)

| | |
| --- | --- |
| [Catalog Time Machine](docs/catalog-time-machine.md) | What your provider added, changed, removed or brought back, day by day |
| [Trailers in the app](docs/companion-trailers.md) | Every source is your choice and off by default |
| [Intelligent search](docs/intelligent-search.md) | Title words in any order, also in translated titles |
| [Lists and collections](docs/external-discovery-collections.md) | Popular, new or your own, compared with your catalog on your device |
| [Device sync](docs/bundle-knowledge-sync.md) | Confirm a film once, use it on all your devices |
| [Your own rows](docs/catalog-discovery.md) | Channels and genres the way you like them, or a plain list or grid |
| [Safe imports](docs/stream-import-integrity.md) | Exact checks, no silent merging, diagnostics that explain |

## Start watching

<img src="docs/images/showcase/en/start.webp" alt="Installed, filled, watching. The app with its first catalog, and films in the spotlight." width="100%">

Install, add a source or the demo, and watch.

![Install the app, add a source or the demo, and watch.](docs/diagrams/tour/start.svg)

1. Install the [signed release v0.8.1](https://github.com/onassau/StreamCore/releases/tag/v0.8.1).
2. Choose your language and name, then follow the tour with the demo, or add your own provider account (Xtream), playlist (M3U or M3U8) or direct stream. StreamCore comes without real channels or subscriptions.
3. Choose what to sync. For programme times, sync your TV channels first, then the guide (EPG); since v0.9.0 the guide follows by itself.

[Getting started and user guides](docs/README.md) · [Settings reference](docs/guide/settings.md) · [Troubleshooting](docs/guide/troubleshooting.md)

## Versions

<!-- versions -->
| App | Signed release | Development version | Test build |
| --- | --- | --- | --- |
| [StreamCore](https://github.com/onassau/StreamCore/tree/develop) | [v0.8.1 (build 113)](https://github.com/onassau/StreamCore/releases/tag/v0.8.1) | **v0.9.3 (build 164)** | [latest from develop](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop) | [v0.8.1 (build 22)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.1) | **v0.8.6 (build 28)** | [latest from develop](https://github.com/onassau/StreamCore-MetadataCompanion/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop) | [v0.8.1 (build 22)](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.1) | **v0.8.2 (build 24)** | [latest from develop](https://github.com/onassau/StreamCore-SyncedDevicesMesh/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop) | not yet | **v0.1.0 (build 2)** | [latest from develop](https://github.com/onassau/StreamCore-OfflineTravelCinema/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
<!-- /versions -->

![Tested, then signed after approval by the owner, then an update for your installed app.](docs/diagrams/tour/versions.svg)

A test build is a debug build, not a release. Open the newest successful run and download the APK under **Artifacts**; this needs a GitHub login. It installs next to the release as a separate app, **StreamCore Test**. All test builds have [the same test signature](docs/signing.md#test-builds), so a newer one installs over an older one and keeps your data. An older test build with a temporary signature has to be removed once. Removing the installed app also deletes its local data.

**Latest signed release: v0.8.1 (build 113), 26 December 2026.** Signing, certificate check, emulator upgrade from v0.8.0 and security scans succeeded. Updating keeps your sources, library, history and settings. What is new since v0.6.7 still needs testing on a physical phone and with real providers. [Release notes](docs/releases/v0.8.1.md) · [All releases](https://github.com/onassau/StreamCore/releases)

> The panels show the real app on a test system, with the demo provider; the drawn pictures are illustrations.

**Which versions work together?** StreamCore works without add-ons, and the signed releases from v0.8.0 can be mixed. [Compatibility per build](docs/compatibility.md)

StreamCore organizes and plays streams from authorized IPTV sources. It is not a content provider, media downloader, or self-hosted media server. Keeping a film for the road is the job of a separate, optional add-on: [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema).

## New since v0.6.7

| Version | What changes for you |
| --- | --- |
| v0.9.3 (development) | [A faster app](docs/speed.md): importing, opening, scrolling and searching a large catalog, and bundling in the background; [less data](docs/data-and-battery.md) while scrolling; measured on a computer, not yet on a phone |
| v0.9.2 (development) | [Watch on another device](docs/watch-on.md): send a film to a linked phone or tablet, which asks whether to watch and starts where you were; every profile can continue watching everywhere |
| v0.9.2 (development) | [The featured title is there at once](docs/cinematic-interface.md#the-featured-title) when you open films or series, the titles keep rotating with a bar that shows the time, and resting your finger pauses them |
| v0.9.2 (development) | [Every collection of a film](docs/film-series.md#a-film-in-several-collections), the best known on top, and [your own films in it](docs/film-series.md#your-own-films-in-a-collection): add what you miss, leave out what you do not want, and [share it](docs/film-series.md#share-your-changes) with other profiles and devices if you like |
| v0.9.2 (development) | [The library and Time Machine stay put too](docs/catalog-continuity.md#v092--one-solution-for-every-list), by the same rules as Films, Series and Discover |
| v0.9.1 (development) | [A list that stays put](docs/catalog-continuity.md#v091--rows-that-stay): new information and bundles change the posters concerned, with a small animation, instead of building the screen again |
| v0.9.0 (development) | [TV and guide in one place](docs/tv-guide.md): one button switches between channels and timeline, with your favorites and filters in both, and a film that is halfway on TV [starts from the beginning](docs/tv-guide.md#watch-from-the-beginning) when your own catalog has it |
| v0.8.21 (development) | [Back clears your search, a tab starts over](docs/cinematic-interface.md#starting-over): one press or tap brings you to the top without filters, and the featured title shows what is coming while it loads |
| v0.8.20 (development) | A [score](docs/ratings-and-retention.md#one-number-not-two-after-each-other) appears once, from the source you prefer, instead of changing a few seconds later |
| v0.8.19 (development) | [Every list with posters goes first](docs/priority-execution.md#v0819--every-list-with-posters): after the title you opened, the posters on your screen get their information before all other work, also in Discover and your library |
| v0.8.18 (development) | [Possible titles of an actor](docs/cast-and-crew.md#a-title-that-may-be-in-your-catalog): they open their normal details with the question whether it is the same title, and most are recognised by themselves |
| v0.8.17 (development) | [Subtitles in your language](docs/extra-subtitles.md), also when the stream has none: fetched through the Metadata Companion, chosen with flags and filters, in the player and on the TV |
| v0.8.16 (development) | [http or https in view](docs/catalog-management.md#http-or-https-of-a-source): you see at once when an app changed a pasted address, and correct it with one tap |
| v0.8.15 (development) | [Possible films recognised by themselves](docs/film-series.md#a-film-that-may-be-in-your-catalog): a series looks up every film that may be in your catalog, so you no longer open them one by one |
| v0.8.14 (development) | [MKV on every TV](docs/stream-to-device.md#mkv-for-a-tv-that-does-not-know-it): your phone repacks the film while it plays, without loss, remembers which TV needs it, and sends the subtitles from the film along |
| v0.8.13 (development) | [Film night explains itself](docs/stream-to-device.md#what-the-tv-is-told): the TV hears what a stored film really is, and you see why when it refuses |
| v0.8.12 (development) | [Every collection once](docs/film-series.md#storage), also after changing the Metadata add-on |
| v0.8.11 (development) | [Back home, where you were](docs/offline.md#on-another-device): go on where the tablet stopped, with one tap |
| v0.8.10 (development) | [Your trip fills itself](docs/offline.md#a-trip-that-fills-itself): a suggestion for the whole journey, the next three episodes always ready, and a warning when your language is missing |
| v0.8.9 (development) | [Film night on the TV](docs/offline.md#on-the-tv): a film that is ready plays on the TV over your own Wi-Fi, without your provider |
| v0.8.8 (development) | [Ready on the tablet, chosen on your phone](docs/offline.md#on-another-device): films, episodes or your whole trip, with a report when they are ready |
| v0.8.7 (development) | [Ready for the trip](docs/offline.md#a-trip): plan what comes along, check that it really plays, and a simple screen for children |
| v0.8.6 (development) | [Watch without internet](docs/offline.md): put films and episodes on your device beforehand, with the optional add-on Offline Travel Cinema |
| v0.8.5 (development) | [Cast and crew with photos](docs/cast-and-crew.md): tap somebody for all their films and series, and see how many your catalog has |
| v0.8.4 (development) | [Ratings from the source you prefer](docs/ratings-and-retention.md), in the order you choose, also on your paired devices |
| v0.8.3 (development) | The [TV guide as one timeline](docs/tv-guide.md) for all channels, with a page for every programme |
| v0.8.2 (development) | A film once per search, related titles with play and details, [a page for films that are still to come](docs/film-series.md#a-film-that-is-still-to-come), and [metadata for the open page first](docs/priority-execution.md) |
| v0.8.1 | A download of about 10 MB instead of 29; you fetch the [demo video](docs/demo-provider.md#the-video-is-fetched-on-request) with one tap |
| v0.8.0 | [A guided first start, help on anything you tap](docs/help-and-first-start.md), and the whole app in Dutch or English |
| v0.7.10 | [Your own order for a film series](docs/film-series.md#own-order-and-suggestions), and a suggested place for a new film |
| v0.7.9 | Try everything without a subscription: a complete demo provider inside the app |
| v0.7.8 | Film series with your progress, by release or by the timeline of the story |
| v0.7.0 | Lists and collections between your own categories, with what is available, and swiping to choose together |
| v0.7.1 | Which episodes are missing per season, and a release calendar |
| v0.7.2 | "For you": suggestions from your own catalog, with the reason, calculated on the device |
| v0.7.3 | A cinematic series page with seasons as tabs, and swiping with full details and trailers you slide on or off |
| v0.7.4 | Swipe together, each on your own device: live progress and an instant match, directly between your devices |
| v0.7.5 | Stream to a TV over DLNA or FCast and use your phone as the remote; test version |
| v0.6.17 | Settings in clear groups, with all add-on setup in one place |
| v0.6.19 | Press synchronize and paired devices receive the metadata; automatic sharing as an option |
| v0.6.18 | Rails for very large catalogs, streams that move to another server, and full-screen trailers |
| v0.6.16 | Cinematic interface: billboard, large pictures and one dark theme |
| v0.6.15 | Trailers inside StreamCore through the optional Companion |
| v0.6.14 | Share confirmed film recognition with your paired devices |
| v0.6.10–v0.6.12 | Poster rows by channel and genre, with your own links |
| v0.6.8 | Title rules, clearer details and local poster choice |

[All changes](CHANGELOG.md) · [How the apps work together](docs/architecture.md)

## Privacy and modularity by design

<img src="docs/images/showcase/en/privacy.webp" alt="Yours, and it stays that way. The add-ons, all optional, and the settings." width="100%">

Your catalog, history and passwords stay on your device. Everything that asks something outside is a switch, and starts off.

![Catalog, history, passwords and choices stay on your device; only what you switch on asks something outside.](docs/diagrams/tour/privacy.svg)

Features first, without advertising, tracking, paid feature gates or a required account. Catalogs, matching decisions, viewing state and preferences are local-first. The generic Core remains independently useful; optional service-specific add-ons supply richer functionality through scoped interfaces. This separation is deliberately designed around F-Droid AntiFeatures: users can choose external integrations rather than inherit their dependencies. F-Droid acceptance/classification is not yet confirmed.

**StreamCore and its add-ons stay strictly separate.** StreamCore itself knows no external service. You choose in the add-on which services you use; everything is off by default. What you leave off is not passed to StreamCore, so you do not see it there either. Opening another app or website is your own choice, and our apps never track you or show ads. [The full principle](AGENTS.md#non-negotiable-architecture).

Optional services have their own terms and privacy practices; only use authorized IPTV access.

## Where StreamCore is going — roadmap

![Now v0.8.1, next the TV guide, profiles on every device and an encrypted backup, later Android TV and family controls.](docs/diagrams/tour/roadmap.svg)

The goal is an IPTV experience that goes well beyond a conventional channel list. Planned capabilities include richer discovery and recommendations, Android TV optimization, advanced live TV and EPG, and family profiles with controls and viewing statistics.

**Synced Devices Mesh** already shares confirmed films. Next: automatic distribution without the button, and series. **Distributed Stream Intelligence (v1.2.x)** aims to divide metadata lookups and stream analysis across paired devices, with respect for account limits, local consent and privacy. Each device stays useful on its own.

These are planned capabilities, not claims about the released APK. [Core and add-on roadmap](docs/roadmap.md) · [Engineering project plan](docs/project-plan.md) · [Distributed intelligence](docs/distributed-stream-intelligence-roadmap.md) · [Family controls and statistics](docs/family-controls-statistics-roadmap.md).

## Help

[Getting started](docs/README.md) · [Help with updates](docs/signing.md) · [Report a problem](https://github.com/onassau/StreamCore/issues) · [Developer guide](AGENTS.md) · [MIT license](LICENSE)

Made by **oNassau**.
