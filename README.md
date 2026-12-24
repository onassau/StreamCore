<img src="docs/branding/streamcore-logo.webp" alt="StreamCore" width="144">

# StreamCore

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalog integration (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)
[![Signed release v0.6.7](docs/badges/preview.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.6.7)
![Release status](docs/badges/stage.svg)

[Lees in het Nederlands](docs/nl/README.md)

**The IPTV Media Library for Android.** Turn your IPTV subscriptions into a rich, intelligent streaming experience: discover live TV, movies and series, merge duplicate titles across providers, compare stream versions, automate metadata enrichment and resume viewing seamlessly. Fine-grained control and automation are built for the way you actually watch.

StreamCore organizes and plays streams from authorized IPTV sources. It is not a content provider, media downloader, or self-hosted media server; the library catalogs access to streams, not ownership of media.

[**Download StreamCore for Android**](https://github.com/onassau/StreamCore/releases/tag/v0.6.7) · [What’s new](CHANGELOG.md)

Android 10 or later. Free and open source. No ads or StreamCore account.

## Start watching

1. Download the **APK** under **Assets** on the release page and install it.
2. Add your own provider account (Xtream), playlist (M3U or M3U8) or direct stream. StreamCore comes without channels or subscriptions.
3. Choose what to sync. For programme times, sync your TV channels first, then the guide (EPG).

**Latest signed release: v0.6.7 (build 86), 22 December 2026.** Signing, certificate pinning, emulator upgrade and security scans completed successfully. Physical re-acceptance was waived; real-provider MKV behavior remains unverified. [Release notes](docs/releases/v0.6.7.md) · [All releases](https://github.com/onassau/StreamCore/releases). Illustrations use fictional media.

[Getting started and user guides](docs/README.md) · [Settings reference](docs/guide/settings.md) · [Troubleshooting](docs/guide/troubleshooting.md)

## What’s on tonight?

Search for a team, show or channel. See what’s on now and what starts next, then open the channel from the guide. Star the channels you watch most and hide groups you never use.

![A TV guide showing the cup final on Arena, followed by highlights](docs/diagrams/tour/guide.svg)

## Browse your way

Use a list to scan titles quickly, or switch to posters. The large list also shows a short summary when available.

![Large list, small list, large grid and small grid](docs/diagrams/tour/grid.svg)

Choose large list, small list, large grid or small grid directly using four icons. [Catalogus tweaks](docs/catalogus-tweaks.md).

Narrow the list by year or show recent additions first. StreamCore remembers your filters.

**In development (v0.6.12):** discover movies and series by channel or genre in horizontal poster rows, with customizable channel and genre mappings. [Catalog discovery](docs/catalog-discovery.md).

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

**Tap** a movie to play it. With a ready connected add-on, tapping opens details instead. **Hold** for direct playback or use **ⓘ** to compare versions. With bundling on and Smart Play off, choose the stream yourself. Smart Play uses known observations; optional detail inspection is a separate, explicitly enabled feature in v0.6.7.

## Pick up where you left off

Open **My Library** for Continue Watching, Watchlist, Favorites, Recently Watched and Watched. Bookmark a film or series while browsing, then return to it later. Your lists and playback progress stay on your device. [My Library](docs/my-library.md).

Resume a film at the last saved position. Switch audio or subtitles while watching. Swipe up or down on the left to adjust brightness, or on the right to change the volume.

![Northbound paused at 42 minutes with English audio and Dutch subtitles](docs/diagrams/tour/player.svg)

Watching a series? Choose a season and episode, or let the next episode start automatically.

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

Search films and series using title words in any order, including locally retained approved title translations. [Intelligent search](docs/intelligent-search.md).

The Time Machine now opens in a compact day view; owner diagnostics separate technical changes and known provider-date-only churn from added, returned and removed physical records. [Time Machine](docs/catalog-time-machine.md).

## Optional add-ons and what’s new in v0.6.7

- **Metadata Companion:** install the separate [signed Metadata Companion v0.1.7-alpha (build 11)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.1.7-alpha) and connect it from a compatible Core build. It supplies optional posters, ratings and story information using your own service credentials; Core works independently. Full compatibility is tested against Core build 86, not promised for every older signed version.
- **Search and matching:** title-word search and local, persistent matching use the same confirmed groups as browsing. Recent evaluations and unchanged artwork are reused; conflicting evidence still needs review.
- **Stream details:** opt-in, bounded MKV header inspection can discover audio and subtitle tracks for individual versions without playing them; unsupported or incomplete reads remain unknown. Real-provider behavior still needs physical verification.
- **Settings and background work:** export/import selected preferences as JSON (not credentials, viewing data or a full backup). Prioritized metadata work, shared rate-limit cooldown and independently controlled process visibility/execution reduce redundant work.
- **Trailers:** play local files, or let an optional paired extension find trailers. StreamCore itself never connects to trailer sources, and YouTube or Google are not used. Online trailers are in development and not in the current signed release. [How it works](docs/companion-trailers.md).

[Metadata reliability](docs/metadata-reliability.md) · [Priority execution](docs/priority-execution.md) · [Release history](CHANGELOG.md)

## Privacy and modularity by design

Features first, without advertising, tracking, paid feature gates or a required account. Catalogs, matching decisions, viewing state and preferences are local-first. The generic Core remains independently useful; optional service-specific add-ons supply richer functionality through scoped interfaces. This separation is deliberately designed around F-Droid AntiFeatures: users can choose external integrations rather than inherit their dependencies. F-Droid acceptance/classification is not yet confirmed. Optional services have their own terms and privacy practices; only use authorized IPTV access.

## Where StreamCore is going — roadmap

The goal is an IPTV experience that goes well beyond a conventional channel list. Planned capabilities include richer discovery and recommendations, integrated trailer discovery and playback, Android TV optimization, advanced live TV and EPG, and family profiles with controls and viewing statistics.

**Synced Devices Mesh and Distributed Stream Intelligence (v1.2.x)** aim to coordinate optional metadata lookups and stream analysis across paired devices. Reuse verified observations instead of repeating provider and metadata API requests; respect per-account limits, local consent, and privacy. Devices remain useful independently.

These are planned capabilities, not claims about the released APK. [Core and add-on roadmap](docs/roadmap.md) · [Engineering project plan](docs/project-plan.md) · [Distributed intelligence](docs/distributed-stream-intelligence-roadmap.md) · [Family controls and statistics](docs/family-controls-statistics-roadmap.md).

## Help

[Getting started](docs/README.md) · [Help with updates](docs/signing.md) · [Report a problem](https://github.com/onassau/StreamCore/issues) · [Developer guide](AGENTS.md) · [MIT license](LICENSE)

Made by **oNassau**.
