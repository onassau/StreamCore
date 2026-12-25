<img src="docs/branding/streamcore-logo.webp" alt="StreamCore" width="144">

# StreamCore

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalog integration (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)
[![Signed release v0.6.7](docs/badges/preview.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.6.7)
[![Development version v0.7.8](docs/badges/development.svg)](https://github.com/onassau/StreamCore/tree/develop)

[Lees in het Nederlands](docs/nl/README.md)

**The IPTV Media Library for Android.** Turn your IPTV subscriptions into a rich, intelligent streaming experience: discover live TV, movies and series, merge duplicate titles across providers, compare stream versions, automate metadata enrichment and resume viewing seamlessly. Fine-grained control and automation are built for the way you actually watch.

StreamCore organizes and plays streams from authorized IPTV sources. It is not a content provider, media downloader, or self-hosted media server; the library catalogs access to streams, not ownership of media.

[**Try the development version v0.7.8 (build 108)**](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) · [Released version v0.6.7](https://github.com/onassau/StreamCore/releases/tag/v0.6.7) · [What’s new](CHANGELOG.md)

Android 10 or later. Free and open source. No ads or StreamCore account.

## Versions

| App | Signed release | Development version | Test build |
| --- | --- | --- | --- |
| [StreamCore](https://github.com/onassau/StreamCore/tree/develop) | [v0.6.7 (build 86)](https://github.com/onassau/StreamCore/releases/tag/v0.6.7) | **v0.7.8 (build 108)** | [latest from develop](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop) | [v0.1.7-alpha (build 11)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.1.7-alpha) | **v0.4.0-alpha (build 15)** | [latest from develop](https://github.com/onassau/StreamCore-MetadataCompanion/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop) | none yet | **v0.5.0-alpha (build 17)** | [latest from develop](https://github.com/onassau/StreamCore-SyncedDevicesMesh/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |

A test build is a debug build, not a release. Open the newest successful run and download the APK under **Artifacts**; this needs a GitHub login. Every test build has its own temporary signature, so Android will not install it over the release or over another test build. Removing the installed app also deletes its local data.

## Start watching

1. Choose the development version or the released version above and install the APK.
2. Add your own provider account (Xtream), playlist (M3U or M3U8) or direct stream. StreamCore comes without channels or subscriptions.
3. Choose what to sync. For programme times, sync your TV channels first, then the guide (EPG).

**Latest signed release: v0.6.7 (build 86), 22 December 2026.** Signing, certificate pinning, emulator upgrade and security scans completed successfully. Physical re-acceptance was waived; real-provider MKV behavior remains unverified. [Release notes](docs/releases/v0.6.7.md) · [All releases](https://github.com/onassau/StreamCore/releases).

> **You are reading the development documentation (v0.7.8).** The screens below show the development version, with fictional titles; the drawn pictures are illustrations. The new look, trailers and device sync are not in the signed download yet and still need testing on a physical phone. For the released app, see the [main branch](https://github.com/onassau/StreamCore/blob/main/README.md). The app interface is currently mostly in Dutch.

[Getting started and user guides](docs/README.md) · [Settings reference](docs/guide/settings.md) · [Troubleshooting](docs/guide/troubleshooting.md)

## What’s on tonight?

Search for a team, show or channel. See what’s on now and what starts next, then open the channel from the guide. Star the channels you watch most and hide groups you never use.

<table><tr>
<td align="center"><img src="docs/images/guide.webp" alt="TV guide with channels and programme times" width="230"><br><sub>TV guide</sub></td>
<td align="center"><img src="docs/images/tv.webp" alt="List of TV channels with the current programme" width="230"><br><sub>Live TV</sub></td>
</tr></table>

## Browse your way

Movies and series open with a **billboard**: up to five titles from your own catalog, large on screen. Swipe through them, play, or open the details. Below it, posters are arranged in rows by channel or by genre.

<table><tr>
<td align="center"><img src="docs/images/movies.webp" alt="Billboard with the film Northbound above a poster row" width="230"><br><sub>Billboard</sub></td>
<td align="center"><img src="docs/images/rails.webp" alt="Poster rows New Releases and Drama" width="230"><br><sub>Rows by channel or genre</sub></td>
<td align="center"><img src="docs/images/series.webp" alt="Billboard with the series Harborline" width="230"><br><sub>Series</sub></td>
</tr></table>

Create your own rows by linking channels and genres. Prefer a plain catalog? Switch to a large list, small list, large grid or small grid. StreamCore remembers your choice, and you can narrow the list by year or show recent additions first.

[Cinematic interface](docs/cinematic-interface.md) · [Catalog discovery](docs/catalog-discovery.md) · [Display modes](docs/catalogus-tweaks.md)

## One film, three versions

When three copies of a film appear in your library, **Seamless** can bring them together. If you’re looking at the middle cover when that happens, it stays in view. All three versions are still there.

![Three copies become one card. The most visible cover, B, stays in place.](docs/diagrams/tour/seamless.svg)

Turn bundling on or off in catalog settings. Optional **Automatic Poster Matching** compares original artwork on your device, including language banners; it keeps uncertain matches for review.

## Pick the version you want

Want English audio with Dutch subtitles? Open the film to compare versions. StreamCore remembers the languages it found when you played each one. If it hasn’t seen a track yet, it says so.

<table><tr>
<td align="center"><img src="docs/images/details.webp" alt="Details of the film Northbound with a large picture" width="230"><br><sub>Details</sub></td>
<td align="center"><img src="docs/images/streams.webp" alt="Three versions of Northbound with a recommended one" width="230"><br><sub>Choose a version</sub></td>
</tr></table>

An optional add-on can fill in posters, ratings and story details. You can browse, choose a stream and watch with StreamCore alone.

## Let StreamCore choose

Prefer Dutch audio to a sharper picture? **Smart Play** learns which tracks are available as you watch. It compares confirmed versions on your device and explains its pick. Switch between **Balanced**, **Picture quality** and **Data saver**, or press play on any version yourself.

![A Dutch-language version ranks above a 4K version. Each has a play button.](docs/diagrams/tour/smart-play.svg)

**Tap** a movie to play it. With a ready connected add-on, tapping opens details instead. **Hold** for direct playback or use **ⓘ** to compare versions. With bundling on and Smart Play off, choose the stream yourself. Smart Play uses known observations; optional detail inspection is a separate, explicitly enabled feature in v0.6.7.

## Pick up where you left off

Open **My Library** for Continue Watching, Watchlist, Favorites, Recently Watched and Watched. Bookmark a film or series while browsing, then return to it later. Your lists and playback progress stay on your device. [My Library](docs/my-library.md).

Resume a film at the last saved position. Switch audio or subtitles while watching. Swipe up or down on the left to adjust brightness, or on the right to change the volume.

<table><tr>
<td align="center"><img src="docs/images/library.webp" alt="Continue watching list with progress bars" width="230"><br><sub>Continue watching</sub></td>
<td align="center"><img src="docs/images/episodes.webp" alt="Episodes of Harborline with season progress" width="230"><br><sub>Episodes and progress</sub></td>
</tr></table>

![Northbound paused at 42 minutes with English audio and Dutch subtitles](docs/diagrams/tour/player.svg)

Watching a series? Choose a season and episode, or let the next episode start automatically.

Optional [Seamless Failover](docs/seamless-failover.md) attempts recovery from a connection interruption and checks an alternative film version before resuming.

Open Watch History to see recent physical versions, mark a film watched or unwatched, and remove local watch state. The Movies catalog can be filtered by watched status. [Watch State & History](docs/watch-state-history.md).

Series Intelligence shows episode, season and series progress, recommends the next unambiguous unwatched episode, and highlights newly observed available episodes. [Series Intelligence](docs/series-intelligence.md).

## Watch the trailer first

Open a film or series and play its trailer inside StreamCore. The optional Metadata Companion finds it and passes only the picture and sound to StreamCore, which never connects to a trailer source itself. Each source is your choice and off by default. Two sources are searched **on your device**. You can also choose to open YouTube trailers outside StreamCore, in the YouTube app or your browser. Leave that off and StreamCore does not show them. [What each source sees](docs/companion-trailers.md#youtube).

<table><tr>
<td align="center"><img src="docs/images/settings-trailers.webp" alt="Trailer settings with external sources switched off" width="230"><br><sub>Off until you turn it on</sub></td>
</tr></table>

Trailers need StreamCore v0.6.15 and Companion v0.1.8-alpha, both in development. Coverage differs per title. [How it works and who sees what](docs/companion-trailers.md).

## Confirm once, use it on all your devices

Confirmed which film a bundle is? Choose **Synchroniseren met apparaten** in its menu. With the optional Synced Devices Mesh add-on, your paired devices apply it to the same film from the same provider. Your own choices on a device always win. No titles, stream addresses, passwords or viewing history are sent. [Device sync](docs/bundle-knowledge-sync.md) · [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh).

## Personal profiles

Share one catalog with the household while keeping individual watchlists, favorites, viewing progress and playback preferences. Choose your local profile from Connections, Library or Settings. [Personal profiles](docs/local-profiles.md).

## Catalog Time Machine

See what was added, changed, removed or returned on each successful catalog activation. Browse by day, source and media type, with the existing display modes. Optional startup synchronization is configured per source. [Catalog Time Machine](docs/catalog-time-machine.md).

## Catalog import integrity

Portion imports check exact movie endpoints within a source and group. Different URLs remain selectable; import diagnostics reveal potential aliases for review. [Scope and validation](docs/stream-import-integrity.md).

Settings → Import diagnostics also offers a local read-only movie catalog audit with examples; no provider calls or changes.

Search films and series using title words in any order, including locally retained approved title translations. [Intelligent search](docs/intelligent-search.md).

The Time Machine now opens in a compact day view; owner diagnostics separate technical changes and known provider-date-only churn from added, returned and removed physical records. [Time Machine](docs/catalog-time-machine.md).

## New since v0.6.7, in development

| Version | What changes for you |
| --- | --- |
| v0.7.0 | Lists and collections between your own categories, with what is available, and swiping to choose together |
| v0.7.1 | Which episodes are missing per season, and a release calendar |
| v0.7.2 | "Voor jou": suggestions from your own catalog, with the reason, calculated on the device |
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

## Optional add-ons and what’s new in v0.6.7

- **Metadata Companion:** install the separate [signed Metadata Companion v0.1.7-alpha (build 11)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.1.7-alpha) and connect it from a compatible Core build. It supplies optional posters, ratings and story information using your own service credentials; Core works independently. Full compatibility is tested against Core build 86, not promised for every older signed version.
- **Search and matching:** title-word search and local, persistent matching use the same confirmed groups as browsing. Recent evaluations and unchanged artwork are reused; conflicting evidence still needs review.
- **Stream details:** opt-in, bounded MKV header inspection can discover audio and subtitle tracks for individual versions without playing them; unsupported or incomplete reads remain unknown. Real-provider behavior still needs physical verification.
- **Settings and background work:** export/import selected preferences as JSON (not credentials, viewing data or a full backup). Prioritized metadata work, shared rate-limit cooldown and independently controlled process visibility/execution reduce redundant work.
- **Trailers:** v0.6.7 plays local trailer files only. Online trailers are part of the development version.

[Metadata reliability](docs/metadata-reliability.md) · [Priority execution](docs/priority-execution.md) · [Release history](CHANGELOG.md)

## Privacy and modularity by design

Features first, without advertising, tracking, paid feature gates or a required account. Catalogs, matching decisions, viewing state and preferences are local-first. The generic Core remains independently useful; optional service-specific add-ons supply richer functionality through scoped interfaces. This separation is deliberately designed around F-Droid AntiFeatures: users can choose external integrations rather than inherit their dependencies. F-Droid acceptance/classification is not yet confirmed.

**StreamCore and its add-ons stay strictly separate.** StreamCore itself knows no external service. You choose in the add-on which services you use; everything is off by default. What you leave off is not passed to StreamCore, so you do not see it there either. Opening another app or website is your own choice, and our apps never track you or show ads. [The full principle](AGENTS.md#non-negotiable-architecture).

Optional services have their own terms and privacy practices; only use authorized IPTV access.

## Where StreamCore is going — roadmap

The goal is an IPTV experience that goes well beyond a conventional channel list. Planned capabilities include richer discovery and recommendations, Android TV optimization, advanced live TV and EPG, and family profiles with controls and viewing statistics.

**Synced Devices Mesh** already shares confirmed films in the development version. Next: automatic distribution without the button, and series. **Distributed Stream Intelligence (v1.2.x)** aims to divide metadata lookups and stream analysis across paired devices, with respect for account limits, local consent and privacy. Each device stays useful on its own.

These are planned capabilities, not claims about the released APK. [Core and add-on roadmap](docs/roadmap.md) · [Engineering project plan](docs/project-plan.md) · [Distributed intelligence](docs/distributed-stream-intelligence-roadmap.md) · [Family controls and statistics](docs/family-controls-statistics-roadmap.md).

## Help

[Getting started](docs/README.md) · [Help with updates](docs/signing.md) · [Report a problem](https://github.com/onassau/StreamCore/issues) · [Developer guide](AGENTS.md) · [MIT license](LICENSE)

Made by **oNassau**.
