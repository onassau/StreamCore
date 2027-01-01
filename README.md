<img src="docs/images/showcase/en/hero.webp" alt="StreamCore. IPTV, the way it should be. Powerful, no ads, no nonsense." width="100%">

# StreamCore

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Signed release](docs/badges/release.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.9.3)
[![Development version](docs/badges/development.svg)](https://github.com/onassau/StreamCore/tree/develop)
[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalog integration (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)

[Lees in het Nederlands](docs/nl/README.md)

You already have an IPTV subscription. StreamCore turns its endless list into something you want to open every evening: big posters, one card per film, a clear TV guide, and your place kept in everything you watch. For Android phones and tablets, version 10 or later. Free and open source, in English and Dutch.

<!-- version -->
| | Stable | In development |
| --- | --- | --- |
| Branch | [`main`](https://github.com/onassau/StreamCore/tree/main) | [`develop`](https://github.com/onassau/StreamCore/tree/develop) |
| Version | **v0.9.3** (build 169) | **v0.9.4** (build 175) |
| Get it | [**Download the app**](https://github.com/onassau/StreamCore/releases/tag/v0.9.3) | [Test build](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| What’s new | [Changes in v0.9.3](CHANGELOG.md#v093--a-faster-app-signed-release--build-169) | [Changes in v0.9.4](CHANGELOG.md#v094--one-search-for-everything-in-development--build-175) |
<!-- /version -->

New here? Go to [Get started](#get-started). Test builds install next to the stable app: [how that works](docs/guide/installation.md#test-builds).

| | |
| --- | --- |
| **One card per film** | The copies in your list become one card, and every version is still there |
| **The show goes on** | A stream breaks off? StreamCore can go on with another version |
| **Live TV with a guide** | What is on now, what comes next, and one search for all channels |
| **Yours only** | No ads, no tracking, no account. Everything stays on your device |

## What StreamCore does for you

<img src="docs/images/showcase/en/bundle.webp" alt="Four streams, one film. A film page, and its list of streams with the recommended one on top." width="100%">

### One film, one card

Your provider lists the same film again and again: in 4K, in HD, and once more at your other provider. StreamCore puts those copies together. **Smart play** then picks the version that fits you: the best picture, the least data, or a balance of both. You always see why, and you can choose another one yourself.

![Three copies become one card. The most visible cover, B, stays in place.](docs/diagrams/tour/seamless.svg)

[Read more about bundles and Smart play](docs/features/bundles.md) · In the app: **Settings > Appearance > Bundle films and series**

<img src="docs/images/showcase/en/failover.webp" alt="A stream breaks, your evening does not. The versions of a film, and the switch in the settings." width="100%">

### A stream breaks. Your evening does not

Switch on **Seamless Failover** and StreamCore looks for another version of the same film when a stream stops. It goes on where you were.

![A stream stops, the next version is checked, and the film goes on.](docs/diagrams/tour/failover.svg)

[Read more about failover](docs/features/failover.md) · In the app: **Settings > Profile and privacy > Continue watching and history**

<img src="docs/images/showcase/en/cinema.webp" alt="Your list, now a cinema. Rows of posters, a featured film and the series." width="100%">

### Your list, now a cinema

One title in the spotlight, rows of posters below it. Sort them by channel or by genre, put your favorite row on top, or choose one plain list. What is new and popular comes first.

![Four views: large list, small list, large grid and small grid.](docs/diagrams/tour/grid.svg)

[Read more about browsing](docs/guide/catalog.md) · In the app: the round button next to the search field

<img src="docs/images/showcase/en/search.webp" alt="Type it, find it. Suggestions while you type, and all results per kind." width="100%">

### Type it, find it

Half a title, or only the name of an actor? From the second letter you see movies, series and people together. Tap the one you mean, or open everything that fits. For people you add the free Metadata Companion.

![Type two letters, get one answer in groups, open the film or the person.](docs/diagrams/tour/search-one.svg)

[Read more about searching](docs/features/search.md) · In the app: the search field in **Movies**, **Series** and **TV**

<img src="docs/images/showcase/en/tv.webp" alt="What is on right now? TV channels with the current programme and a TV guide." width="100%">

### Live TV without the zapping

See at once what is on and what comes next. One button switches between your channels and the guide. Search for a team or a show and open it straight away. Tuned in halfway through a film? If you have it in your own catalog, watch it from the beginning.

![A list of channels, and the same channels with what is on now and next.](docs/diagrams/tour/tv.svg)

[Read more about the TV guide](docs/features/tv-guide.md) · In the app: the **TV** tab

<img src="docs/images/showcase/en/tvscreen.webp" alt="The big screen, your phone is the remote. Stream to TV in the menu of a film, and the remote on the phone." width="100%">

### The big screen, with your phone as the remote

Send a film, an episode or a channel to the TV on your own Wi-Fi. Pause, volume and subtitles stay in your hand. Works with most smart TVs, without an extra box.

![Choose the TV, the film plays there, your phone is the remote.](docs/diagrams/tour/tv-screen.svg)

[Read more about streaming to a TV](docs/features/stream-to-tv.md) · In the app: the cast icon in the player, or the three dots of a title

<img src="docs/images/showcase/en/series.webp" alt="Pick up right where you left off. A series page with seasons and episodes." width="100%">

### Your series know where you are

Open a series and the next episode is ready. You see what you watched, where you stopped, and which episodes are new at your provider.

![A season with seen, half-seen and missing episodes, and one button to continue.](docs/diagrams/tour/series.svg)

[Read more about series](docs/features/series.md) · In the app: **Settings > Profile and privacy > Continue watching and history**

<img src="docs/images/showcase/en/library.webp" alt="Never look for it again. The library of one person, and a series page." width="100%">

### Never look for it again

What you started, starred or saved for later stands in one tab. Tap it and go on at the same minute.

![Stop halfway, find the title in your library, go on at the same place.](docs/diagrams/tour/library.svg)

[Read more about your library](docs/features/library.md) · In the app: the **Library** tab

<img src="docs/images/showcase/en/profiles.webp" alt="One app, everybody their own. The profiles, and the library of one of them." width="100%">

### One app, everybody their own

Make a profile for everyone who watches along. Each has their own history, favorites and languages. The subscription is entered once.

![Shared sources, and for each person their own history, library and preferences.](docs/diagrams/tour/profiles.svg)

[Read more about profiles](docs/features/profiles.md) · In the app: **Settings > Profile and privacy > Profiles**

<img src="docs/images/showcase/en/swipe.webp" alt="Stop scrolling, start swiping. A film card, and the films that were liked." width="100%">

### What shall we watch?

Swipe through a pile of films from your own catalog. Do it alone, or pass the phone around. What everybody likes is your film for tonight. Still in doubt? **Pick one for me**.

![Everybody swipes in turn on one phone; what all of you like is the film.](docs/diagrams/tour/swipe.svg)

[Read more about swiping and suggestions](docs/features/discover.md) · In the app: the compass icon, then **Swipe and choose**

<img src="docs/images/showcase/en/accounts.webp" alt="Two accounts, one clean catalog. One provider with two accounts, and a film whose stream shows once." width="100%">

### Two accounts, and still one of everything

Two accounts at the same provider do not double your list. Every stream shows once, and plays through the account that is free.

![One film that two accounts can play; the first is in use, so the second plays it.](docs/diagrams/tour/accounts.svg)

[Read more about two accounts](docs/features/two-accounts.md) · In the app: the **Sources** tab

<img src="docs/images/showcase/en/timemachine.webp" alt="See what your provider changed. The Time Machine with the changes of a day, and the films." width="100%">

### See what your provider changed

Providers add and remove titles without telling you. The **Time Machine** shows it day by day: new, changed, gone or back again.

![Yesterday three films; today one is the same, one changed, one is new and one is gone.](docs/diagrams/tour/time-machine.svg)

[Read more about the Time Machine](docs/features/time-machine.md) · In the app: the clock icon

<img src="docs/images/showcase/en/help.webp" alt="Not sure? Just tap it. The settings with Explanation on top, and the screen that waits for a tap." width="100%">

### Not sure? Just tap it

Choose **Explanation** and tap anything on the screen. The app tells you in plain words what it does. The first start shows you around, step by step.

![Tap anything, it lights up, and a short text tells what it does.](docs/diagrams/tour/help.svg)

[Read more about help and the first start](docs/guide/first-start.md) · In the app: **Settings > Explanation**

## Make it bigger with add-ons

<img src="docs/images/showcase/en/addons.webp" alt="Complete by itself, bigger if you like. The add-ons in the settings, and the groups of settings." width="100%">

StreamCore is complete by itself. Three optional apps each add something of their own. You choose which ones, and each has its own page with everything it brings.

![StreamCore on top, with the optional Companion, Mesh and Offline Travel Cinema below, each with one job.](docs/diagrams/tour/apps.svg)

| Add-on | What it brings |
| --- | --- |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop#readme) | Stories, ratings, cast, film series in the right order, lists, trailers and subtitles |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop#readme) | Your own phones and tablets as one team: start here, finish there, and swipe together on every device |
| [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop#readme) | Films and episodes for the plane, the car and the campsite, without internet |

[How to connect an add-on](docs/guide/add-ons.md) · In the app: **Settings > Add-ons**

## Everything it can do

| Feature | Where you find it |
| --- | --- |
| [One card per film](docs/features/bundles.md) | **Settings > Appearance > Bundle films and series** |
| [Smart play](docs/features/bundles.md#smart-play): best picture, balanced or data saver | **Settings > Preferences > Smart play and scores** |
| [Failover](docs/features/failover.md) to another version | **Settings > Profile and privacy > Continue watching and history** |
| [Audio and subtitle languages](docs/guide/playback.md#languages) you prefer | **Settings > Preferences > Languages and subtitles** |
| [Rows by channel or genre](docs/guide/catalog.md), or one list | The round button next to the search field |
| [Search](docs/features/search.md) for movies, series and people, with suggestions | The search field in every tab |
| [TV and guide](docs/features/tv-guide.md) | The **TV** tab |
| [Stream to a TV](docs/features/stream-to-tv.md) | The cast icon in the player |
| [Series progress](docs/features/series.md) and new episodes | The **Series** tab |
| [Library](docs/features/library.md): continue, watchlist, favorites | The **Library** tab |
| [Profiles](docs/features/profiles.md) | **Settings > Profile and privacy > Profiles** |
| [Suggestions, own collections and swiping](docs/features/discover.md) | The compass icon |
| [Two accounts at one provider](docs/features/two-accounts.md) | The **Sources** tab |
| [Time Machine](docs/features/time-machine.md) | The clock icon |
| [Less data and battery](docs/features/speed-and-data.md) | **Settings > Metadata, trailers and processes** |
| [English or Dutch](docs/guide/language.md) | At the top of the settings |
| [Demo provider](docs/guide/demo.md) | The **Sources** tab |

[All settings, group by group](docs/guide/settings.md)

## Get started

<img src="docs/images/showcase/en/demo.webp" alt="No subscription? Try it anyway. One button fills the app with the demo provider." width="100%">

No subscription at hand? The demo fills the app with 49 invented films, 15 series and 14 channels. The pictures on this page use it.

![Install the app, add a source or the demo, and watch.](docs/diagrams/tour/start.svg)

1. **Install.** [Download StreamCore v0.9.3](https://github.com/onassau/StreamCore/releases/tag/v0.9.3) and open the file on your phone or tablet.
2. **Add your subscription.** Enter the account or playlist of your provider, or choose the demo.
3. **Watch.** StreamCore fetches your films, series and channels and tidies them up.

[Step by step](docs/guide/installation.md) · [Connect your subscription](docs/guide/sources.md) · [Something does not work?](docs/guide/troubleshooting.md)

StreamCore plays the sources that you enter yourself. It does not come with channels, films or a subscription.

## Latest release notes

**v0.8.1 (build 113), stable, 26**v0.9.3 (build 169), stable, 31 December 2026**

Everything since v0.8.1 in one release:

- Importing, opening, scrolling and searching a large catalog is faster.
- Posters and descriptions stay on your device, so scrolling uses less data.
- Versions of a film join while you look, and two accounts at one provider show every stream once.
- TV and the guide share one tab, with the guide as a timeline.
- New and popular titles come first, and a tab stays the way you left it.
- MKV films also play on a TV that does not know MKV.
- With the add-ons: photos of the cast, extra subtitles, sending a film to another device, and films without internet.

[The full release notes](docs/releases/v0.9.3.md). The release before this one is [v0.8.1](docs/releases/v0.8.1.md).

ically with invented titles. What was tried on a real phone or TV is [listed honestly](docs/what-works.md#tried-on-a-real-device). [All changes, version by version](CHANGELOG.md)

## Privacy

<img src="docs/images/showcase/en/privacy.webp" alt="Yours, and it stays that way. The add-ons, all optional, and the settings." width="100%">

No ads, no tracking, no StreamCore account. Your catalog, history and passwords stay on your device. Everything that asks something outside is a switch, and starts off.

![Catalog, history, passwords and choices stay on your device; only what you switch on asks something outside.](docs/diagrams/tour/privacy.svg)

[What StreamCore keeps and what it sends](docs/guide/privacy.md)

## The handbook

| Chapter | For |
| --- | --- |
| [1. Getting started](docs/README.md#1-getting-started) | Installing, your subscription, the first evening |
| [2. Everything you can do](docs/README.md#2-everything-you-can-do) | One page per feature |
| [3. Settings and help](docs/README.md#3-settings-and-help) | Every switch, and what to do when something fails |
| [4. How it works](docs/README.md#4-how-it-works) | The technical side, for the curious |
| [5. Building along](docs/README.md#5-building-along) | For developers |

[Which versions work together](docs/compatibility.md) · [What is coming](docs/development/roadmap.md) · [Report a problem](https://github.com/onassau/StreamCore/issues) · [Support the project](SUPPORT.md) · [MIT license](LICENSE)

> The panels show the real app with invented titles and providers; the drawn pictures are illustrations.

Made by **oNassau**.
