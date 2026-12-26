<img src="docs/images/showcase/en/hero.webp" alt="StreamCore. IPTV, the way it should be. Powerful, no ads, no nonsense." width="100%">

# StreamCore

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalog integration (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)
[![Signed release v0.6.7](docs/badges/preview.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.6.7)
[![Development version v0.8.0](docs/badges/development.svg)](https://github.com/onassau/StreamCore/tree/develop)

[Lees in het Nederlands](docs/nl/README.md)

**The IPTV Media Library for Android.** You already pay for IPTV. StreamCore turns that endless list into something you want to open every evening: big pictures, one card per film, the right version in one tap, and a fair way to choose together.

[**Try the development version v0.8.0**](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) · [Signed release v0.6.7](https://github.com/onassau/StreamCore/releases/tag/v0.6.7) · [What’s new](CHANGELOG.md) · [Architecture](docs/architecture.md)

Android 10 or later. Free and open source. No ads, no tracking, no StreamCore account.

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

Winter came out first, but the story starts in spring. Switch between **Op jaartal** and **Tijdlijn** and see it at once. Each collection shows what you have, what you have seen and what is next. [Film series](docs/film-series.md)

<img src="docs/images/showcase/en/together.webp" alt="Stop scrolling, start swiping. An invitation to two devices, a film card and seven matches." width="100%">

### Friday night, solved in three minutes

Swipe alone, pass one phone around, or invite the other devices in the house. The pile holds only films that everybody can play. Nobody sees who refused what until all are done. [Swipe together](docs/live-swipe.md)

<img src="docs/images/showcase/en/series.webp" alt="Pick up right where you left off. A series page with seasons and episodes." width="100%">

### Your series know where you are

Progress per episode and season, the next episode, episodes that your provider lacks, and a calendar with what is coming. **Library** keeps Continue Watching, your watchlist and favorites, per person with [personal profiles](docs/local-profiles.md). [Series Intelligence](docs/series-intelligence.md)

<img src="docs/images/showcase/en/tv.webp" alt="What is on right now? TV channels with the current programme and a TV guide." width="100%">

### Live TV without the zapping

Search for a team, a show or a channel, and open it straight from the guide. Star what you watch, hide what you never use. Or send it to the [big screen](docs/stream-to-device.md) and use your phone as the remote.

<img src="docs/images/showcase/en/addon.webp" alt="Works alone, shines together. The same film without and with the optional Metadata Companion." width="100%">

### Three apps, and you choose which

StreamCore is complete by itself. The optional [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion) adds ratings, cast, film series and trailers. The optional [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh) connects your own devices directly. Neither ever receives your stream addresses, passwords or viewing history. [How the apps work together](docs/architecture.md)

<img src="docs/images/showcase/en/demo.webp" alt="No subscription? Try it anyway. One button fills the app with the demo provider." width="100%">

### See for yourself, right now

The demo provider is inside the app: bundles, film series, channels, a guide and even people to swipe with. All titles are fictional and every stream plays Big Buck Bunny. The panels on this page show exactly that demo. [About the demo provider](docs/demo-provider.md)

## And there is more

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

1. Choose a version below and install the APK.
2. Choose your language and name, then follow the tour with the demo (development version), or add your own provider account (Xtream), playlist (M3U or M3U8) or direct stream. StreamCore comes without real channels or subscriptions.
3. Choose what to sync. For programme times, sync your TV channels first, then the guide (EPG).

[Getting started and user guides](docs/README.md) · [Settings reference](docs/guide/settings.md) · [Troubleshooting](docs/guide/troubleshooting.md)

## Versions

| App | Signed release | Development version | Test build |
| --- | --- | --- | --- |
| [StreamCore](https://github.com/onassau/StreamCore/tree/develop) | [v0.6.7 (build 86)](https://github.com/onassau/StreamCore/releases/tag/v0.6.7) | **v0.8.0 (build 112)** | [latest from develop](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop) | [v0.1.7-alpha (build 11)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.1.7-alpha) | **v0.7.0-alpha (build 20)** | [latest from develop](https://github.com/onassau/StreamCore-MetadataCompanion/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop) | none yet | **v0.8.0-alpha (build 20)** | [latest from develop](https://github.com/onassau/StreamCore-SyncedDevicesMesh/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |

A test build is a debug build, not a release. Open the newest successful run and download the APK under **Artifacts**; this needs a GitHub login. Every test build has its own temporary signature, so Android will not install it over the release or over another test build. Removing the installed app also deletes its local data.

**Latest signed release: v0.6.7 (build 86), 22 December 2026.** Signing, certificate pinning, emulator upgrade and security scans completed successfully. Physical re-acceptance was waived; real-provider MKV behavior remains unverified. [Release notes](docs/releases/v0.6.7.md) · [All releases](https://github.com/onassau/StreamCore/releases).

> **You are reading the development documentation (v0.8.0).** The panels show the real app on a test system, with the demo provider; the drawn pictures are illustrations. Most of this is not in the signed download yet and still needs testing on a physical phone. For the released app, see the [main branch](https://github.com/onassau/StreamCore/blob/main/README.md). The app is available in Dutch and English.

StreamCore organizes and plays streams from authorized IPTV sources. It is not a content provider, media downloader, or self-hosted media server.

## New since v0.6.7, in development

| Version | What changes for you |
| --- | --- |
| v0.8.0 | [A guided first start, help on anything you tap](docs/help-and-first-start.md), and the whole app in Dutch or English |
| v0.7.9 | Try everything without a subscription: a complete demo provider inside the app |
| v0.7.8 | Film series with your progress, by release or by the timeline of the story |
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
