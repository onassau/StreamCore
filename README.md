<img src="docs/branding/streamcore-logo.webp" alt="StreamCore" width="144">

# StreamCore — v0.6.6

**Personal / User Profiles · Development / Alpha**

[![Android CI](docs/badges/build.svg)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalog integration](docs/badges/integration.svg)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)
![Core version](docs/badges/preview.svg)
![Stage](docs/badges/stage.svg)

[Lees in het Nederlands](docs/nl/README.md)

**Live TV, movies and series in one Android app.** Check what’s on tonight, find a film everyone wants to watch or pick up the episode you paused yesterday.

[**Download StreamCore for Android**](https://github.com/onassau/StreamCore/releases/tag/v0.5.15) · [What’s new](CHANGELOG.md)

Android 10 or later. Free and open source. No ads or StreamCore account.

## Start watching

1. Download the **APK** under **Assets** on the release page and install it.
2. Add your own provider account (Xtream), playlist (M3U or M3U8) or direct stream. StreamCore comes without channels or subscriptions.
3. Choose what to sync. For programme times, sync your TV channels first, then the guide (EPG).

The signed download remains v0.5.15 (19 December 2026). This branch develops v0.6.6, not yet signed or accepted. Automated upgrade verification passed; full physical acceptance of build 39 is not recorded. Illustrations use fictional media.

[Getting started and user guides](docs/README.md) · [Settings reference](docs/guide/settings.md) · [Troubleshooting](docs/guide/troubleshooting.md)

## What’s on tonight?

Search for a team, show or channel. See what’s on now and what starts next, then open the channel from the guide. Star the channels you watch most and hide groups you never use.

![A TV guide showing the cup final on Arena, followed by highlights](docs/diagrams/tour/guide.svg)

## Browse your way

Use a list to scan titles quickly, or switch to posters. The large list also shows a short summary when available.

![Large list, small list, large grid and small grid](docs/diagrams/tour/grid.svg)

Choose large list, small list, large grid or small grid directly using four icons. [Catalogus tweaks](docs/catalogus-tweaks.md).

Narrow the list by year or show recent additions first. StreamCore remembers your filters.

## One film, three versions

When three copies of a film appear in your library, **Seamless** can bring them together. If you’re looking at the middle cover when that happens, it stays in view. All three versions are still there.

![Three copies become one card. The most visible cover, B, stays in place.](docs/diagrams/tour/seamless.svg)

Turn bundling on or off in catalog settings. Optional **Automatic Poster Matching** compares original artwork on your device, including language banners; it keeps uncertain matches for review.

## Pick the version you want

Want English audio with Dutch subtitles? Open the film to compare versions. StreamCore remembers the languages it found when you played each one. If it hasn’t seen a track yet, it says so.

![Two versions of Northbound with different audio and subtitle options](docs/diagrams/tour/details.svg)

An optional add-on can fill in posters, ratings and story details. You can browse, choose a stream and watch with StreamCore alone.

## Let StreamCore choose

Prefer Dutch audio to a sharper picture? **Smart Play** learns which tracks are available as you watch. It compares confirmed versions on your device and explains its pick. Switch between **Balanced**, **Picture quality** and **Data saver**, or press play on any version yourself.

![A Dutch-language version ranks above a 4K version. Each has a play button.](docs/diagrams/tour/smart-play.svg)

**Tap** a movie to play it. With a ready connected add-on, tapping opens details instead. **Hold** for direct playback or use **ⓘ** to compare versions. With bundling on and Smart Play off, choose the stream yourself. No extra streams are opened to test them.

## Pick up where you left off

Open **My Library** for Continue Watching, Watchlist, Favorites, Recently Watched and Watched. Bookmark a film or series while browsing, then return to it later. Your lists and playback progress stay on your device. [My Library](docs/my-library.md).

Resume a film at the last saved position. Switch audio or subtitles while watching. Swipe up or down on the left to adjust brightness, or on the right to change the volume.

![Northbound paused at 42 minutes with English audio and Dutch subtitles](docs/diagrams/tour/player.svg)

Watching a series? Choose a season and episode, or let the next episode start automatically.

---

[Help with updates](docs/signing.md) · [Report a problem](https://github.com/onassau/StreamCore/issues) · [Developer guide](AGENTS.md) · [MIT license](LICENSE)

Made by **oNassau**.

Optional [Seamless Failover](docs/seamless-failover.md) attempts recovery from a connection interruption and checks an alternative film version before resuming.

Open Watch History to see recent physical versions, mark a film watched or unwatched, and remove local watch state. The Movies catalog can be filtered by watched status. [Watch State & History](docs/watch-state-history.md).

Series Intelligence shows episode, season and series progress, recommends the next unambiguous unwatched episode, and highlights newly observed available episodes. [Series Intelligence](docs/series-intelligence.md).

## Personal profiles

Share one catalog with the household while keeping individual watchlists, favorites, viewing progress and playback preferences. Choose your local profile from Connections, Library or Settings. [Personal profiles](docs/local-profiles.md).

## Catalog Time Machine

See what was added, changed, removed or returned on each successful catalog activation. Browse by day, source and media type, with the existing display modes. Optional startup synchronization is configured per source. [Catalog Time Machine](docs/catalog-time-machine.md).

## Catalog import integrity

Portion imports check exact movie endpoints within a source and group. Different URLs remain selectable; import diagnostics reveal potential aliases for review. [Scope and validation](docs/stream-import-integrity.md).

Settings → Import diagnostics also offers a local read-only movie catalog audit with examples; no provider calls or changes.

[20 December feedback — Core presentation and outstanding acceptance](docs/feedback-2026-12-20.md)

Search films and series using title words in any order, including locally retained approved title translations. [Intelligent search](docs/intelligent-search.md).

The Time Machine now opens in a compact day view; owner diagnostics separate technical changes and known provider-date-only churn from added, returned and removed physical records. [Time Machine](docs/catalog-time-machine.md).
