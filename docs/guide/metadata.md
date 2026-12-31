# Optional metadata

[Documentation home](../README.md)

<img src="../images/showcase/en/addon.webp" alt="Works alone, shines together. The same film without and with the optional Metadata Companion." width="100%">

StreamCore works without it. With the optional Companion a file name becomes a film: poster, story, cast, ratings and trailers.

![StreamCore on top, with the three optional add-ons below, each with one job.](../diagrams/tour/apps.svg)

Core works without a metadata add-on. An optional compatible companion can provide posters, descriptions, ratings and other details. It is installed and authorized independently; the Core APK does not contain a service-specific SDK or token.

![Pairing and bounded enrichment](../diagrams/metadata-pairing-v0515.svg)

## Pair before importing
1. Install a compatible companion from its own trusted distribution.
2. Open Settings → **Add-ons** → **Metadata**, before or after adding sources.
3. Select the discovered service and use its pairing/setup action. Authorize Core in the companion.
4. Use the connection/status action to check the protocol and authorization. If a signer changes, pair again after verifying the new app.

Configuration and status do not require a playlist or send media/account details. Cancel pairing if the selected package is unexpected.

## Choose automatic enrichment
Enable visible-card lookup if desired. In all four movie/series layouts, pause scrolling: after 450 ms of stillness, the foreground worker considers up to 12 distinct visible items, one request at a time. Scroll again to cancel the obsolete session. Ambiguous choices are not automatically accepted; open details to resolve them. Detail lookup is separately opt-in.

Approved cached information stays visible when stale and can refresh after seven days. Since v0.8.4 it is removed after 150 days without a refresh; your match stays. When the companion offers more than one source of ratings, [you choose which one counts](../ratings-and-retention.md). No bulk external catalog lookup is implied. With the optional feature disabled or companion unavailable, original provider artwork and local playback remain usable.

Search sends title, kind, year and language to the selected companion; not stream URLs, credentials or viewing history. The companion may contact its own external service under its own policy.

## Cast and crew
*Development version (StreamCore v0.8.5 and Companion v0.8.3).* The details show people with a photo and what you have of them: 🎞️ 3/16 means 3 of the 16 films. Tap somebody for all their films and series. [What the numbers mean](../cast-and-crew.md).

## Trailers
*Development version (StreamCore v0.6.15 and Companion v0.1.8-alpha).* Open Settings → **Add-ons** → **Trailers**, turn on external trailer sources, pair the Companion separately from metadata and enable a source there. Trailers then appear in the details of a film or series.

![A trailer without exposing your search](../diagrams/companion-trailers.svg)

The search runs on your device. When fetching its list or playing a trailer, the source sees your IP address unless you set a proxy in the Companion. [Privacy and coverage](../companion-trailers.md).

[Local matching](catalog.md) · [Troubleshooting](troubleshooting.md) · [IPC protocol](../headless-ipc.md).
