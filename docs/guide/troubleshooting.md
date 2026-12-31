# Troubleshooting

[Documentation home](../README.md)

<img src="../images/showcase/en/help.webp" alt="Not sure? Just tap it. The settings with Explanation on top, and the screen that waits for a tap." width="100%">

Start with Explanation in the settings: tap what puzzles you and the app tells what it does. The table below is for when something does not work.

![Tap anything, it lights up, and a short text tells what it does.](../diagrams/tour/help.svg)

Start by checking the app version and reproducing one problem at a time. Keep your existing installation and source data.

| Symptom | Check or action |
| --- | --- |
| APK will not update | Verify official package, signer and versionCode; don't uninstall. See [installation](installation.md). |
| Empty catalog after sync | Check source and media-type selection, account eligibility, active filters, connectivity and import result. Retry the affected type rather than clearing all data. |
| Missing programme times | Sync TV then EPG; check whether your provider supplies the guide and matching channel identifiers. |
| Duplicated movie | Check bundling and PMII, poster mode, active filters and whether the versions have entered the bounded window. Open detail for matching evidence. |
| Posters look identical but no auto-match | Observe does not confirm; Automatic needs original artwork, compatible identity, complete cross-pair evidence and no rejection. A metadata poster alone cannot confirm a stream pair. Review manually if certain. |
| Different films incorrectly grouped | Use the pencil and reject the pair; recheck the catalog. Report reproducible false positives using fictional/sanitized examples. |
| Metadata not loading on scroll | Pair and check status; enable visible-card lookup; stop scrolling on a movie/series view. Uncertain matches, throttles, cache freshness and unavailable companion can prevent a new result. |
| Scores or group play missing | Check Smart playback; only confirmed eligible versions participate. Use a stream's own play button. |
| Wrong language | Check preferences and actual available player tracks. Unknown tracks do not guarantee availability; switch manually. |
| Back returns to an unexpected place | Note source tab, filters, view, detail/episode steps and whether Android killed the process. In-memory history cannot restore a terminated process. |
| Playback fails | Try an authorized different version manually, check account/connection limits and network. Do not start multiple test streams simultaneously. |

## Report an issue
Use [GitHub Issues](https://github.com/onassau/StreamCore/issues). Include Android version, device model, StreamCore version/code, whether signed or test APK, steps, expected vs actual, feature settings and sanitized screenshots. For optional integrations, report their version and status too. Remove credentials, tokens, playlist URLs, source details and private media/history before sharing. Alpha device/provider coverage is limited; see [known limitations](../releases/v0.5.15.md).
