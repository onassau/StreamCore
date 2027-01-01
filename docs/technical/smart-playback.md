# Smart Playback · v0.5.13 · 34

[Handbook](../README.md) · How to use it: [Bundles and Smart play](../features/bundles.md)

Good picture, your language, or less data: choose what matters, and the version that fits is on top.

This page explains how StreamCore picks a version. It was written for v0.5.13 and brought up to date since; [the settings](../guide/settings.md) show what you can choose today.

This is a Core feature. No new permission, provider request, companion release or database migration is needed. The [v0.5.12 acceptance record](../history/uat-v0512-2026-12-18.md) remains specific to that build.

![Illustrative movie choice with fictional scores and audio preferences](../diagrams/tour/smart-play.svg)

## Entry actions

| Input | Movie | Series |
| --- | --- | --- |
| Tap with a paired, ready integration | Full details | Full details |
| Tap without one | Play | Choose a season and episode |
| Hold | Play without checking an add-on | Open episodes directly |
| Info button | Details, versions and manual review | Details, versions and manual review |
| Play on the page | The recommended stream | The next episode of the source in use |
| A season | Not applicable | The episodes of that season |
| Play on a version | That specific stream | That specific series source |

TV, guide and episode controls keep their direct behavior. A series container has no playable episode URL. Never pick an arbitrary episode. Favorite actions are independent.

Reading the episodes of a series is a request for a list, not a stream. Since v0.9.4 it therefore never looks at how many connections are in use; only an episode that starts to play does. `SeriesSeasons.kt` keeps a list for five minutes in memory, so the page of the series and the page of its episodes ask the provider once.

`CatalogActions.kt` routes list and grid identically. A tap checks the locally selected component, signer, UID and IPC status with a 1.2 second budget. A busy authorized companion can still open local details. Missing, unpaired, unconfigured, incompatible or timed-out services fall back to playback. The status check sends no search data. Detail enrichment still requires its own settings. A newer action cancels a late result. Dismissing a card or leaving the foreground prevents delayed playback.

## Catalog and identity

`SeamlessCatalog` is the only movie and series projection. Old `presentation` and `grouped_catalog` preferences are ignored. Matching can still be paused. Keep the 160-row paging window, most-visible representative, stable item keys, provisional totals, scope-specific review invalidation, return anchor and separate background opt-in. The old projection lives in `src/sharedTest` for regression comparison. SQL membership logic still supports counts and regression tests.

1. Re-read the active, visible physical row. Check source, year, title identity, URL and transport policy. Reapply the active browse predicates. A single physical card plays itself.
2. For grouped films or an explicit smart choice, ask `ProgressiveIdentityIndex.candidatesFor` for the bounded title bucket. Consider only the current physical stream and compatible confirmed or explicitly user-confirmed versions. Provisional grouping alone is insufficient. A manual confirmation works without an add-on. Possible matches, rejected or stale decisions, conflicting years and other filters never qualify automatically.
3. Rank only eligible versions. Respect reported expiry, inactive states and full connection counts. Connection and status observations expire after one minute. Zero or unknown limits are neutral. Recheck the winning row and account before handing it to the player. A changed or hidden choice fails closed. No parallel tests, mid-play switching or speculative connection retries.
4. The version button bypasses ranking, including when a user explicitly reveals another filter group. Hard visibility, source, transport and account checks still apply. The selected stream keeps its own resume position.

## Reading the score

`StreamResolver.kt` starts at 50, clips to 0–100 and keeps the current version on ties. The score is a preference heuristic. It is neither a measured quality percentage nor evidence of title identity. A title hint is labeled as such. Missing observations contribute zero.

| Signal | Weight or rule |
| --- | --- |
| Observed preferred audio / subtitles | +16 / +10. Half that weight is deducted for a known miss. Unknown language stays neutral. The player and resolver share preferences. |
| Resume position | +15 on the same physical stream |
| Video | Four height bands. Balanced adds 2 per band, picture quality 5. Data saver favors smaller streams and penalizes high reported bitrates. A title hint has half weight. |
| Display and decoder | Observed HDR earns 3 on HDR displays and loses 6 on SDR. Successful codec support earns 2, or 4 for multichannel audio in quality mode. Unsupported tracks or decoder errors cost 65. |
| Network | A recent real transfer rate below 1.3 times the reported video bitrate costs 24. Ignore samples older than two minutes. |
| Playback | Smooth start +8, a sustained stall −14, failure −32. Source history from two to twelve other samples contributes up to 6 either way. Device decoder errors never count against a provider. |

`AdvancedPlayback` observes normal playback only. `PlaybackSession` ignores initial buffering and seeks, records eight seconds of play or at least 2.5 seconds of rebuffering and retains the most severe outcome per session. A recent transfer is a hint, especially after changing networks. Track lists may change with adaptive streams. Account availability cannot be guaranteed without connecting.

`Store` uses encrypted app-private files, with 256 recent track snapshots and 256 movie sessions at most. Stream keys include a digest of source, ID and URL. The new history stores opaque keys, time, outcome and rate only. Entries older than seven days are ignored and pruned on write. The clear action removes track and playback measurements without erasing favorites or positions. Previous track JSON remains readable.

## Separate test install

The release application ID remains `nl.streamcore`. The Android CI debug build after #159 uses `nl.streamcore.uat` and the launcher name **StreamCore Test**. The emulator checks both. Android keeps its providers, playback positions and favorites separate. A test installation starts empty. Use authorized test sources. Never remove the original app or copy its private files to fix a signature error.

The [accepted v0.5.12 build #150](https://github.com/onassau/StreamCore/actions/runs/50326340195) and [initial v0.5.13 build #159](https://github.com/onassau/StreamCore/actions/runs/50462531603) had the same package and different verified debug signers. Subsequent CI debug signers can differ again. The companion authorizes one host at a time. Pairing the test app can replace the prior pairing. To preserve the existing pairing, test without an add-on or use a separate device for that check. The signed release path retains its own certificate and upgrade tests.

## Build verification · 19 December 2026

[Test APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/50463479232/artifacts/17300301820) · [Android CI #164](https://github.com/onassau/StreamCore/actions/runs/50463479232) · [Integration #114](https://github.com/onassau/StreamCore/actions/runs/50463479204) · [Tested commit 4f535c3](https://github.com/onassau/StreamCore/commit/4f535c36fec0f2f984654f2b10456b17e86b6247)

Both push workflows passed for the same source. The Android 10 emulator completed 60 tests with no failures or skips. 85 debug and 85 release unit tests passed. The separate test label, package and gestures are covered. The gesture tests use simulated integration availability. Check real pairing and playback on a device before merging.

Both downloads matched their GitHub archive digests. The test APK verifies as `nl.streamcore.uat` (StreamCore Test, 0.5.13, code 34). The optimized unsigned build keeps `nl.streamcore` (StreamCore, 0.5.13, code 34). Only the debug ZIP is for installation. It expires on GitHub and may require sign-in. These hashes apply only to this test build.

- ZIP SHA-256 `a54b2f8cb25e76707eeda38df037ddf3a9e14224b7198e2ddd33653a7d20dca9`
- APK SHA-256 `6b16ab437c3b1598a46e39256924d971b03d3582ca8051bfb696aa04888c4068`
- Debug certificate SHA-256 `ace1a237c8beee47e432f13dd2a7c250ec69fd21999886e95cbb6c108a7e7463`

## Acceptance on a device

Use the new build only. No repeat of the four-mode v0.5.12 comparison.

- Leave earlier installations in place. Add an authorized test source in StreamCore Test. Check automatic grouping, scroll restoration, list, compact grid and expanded view.
- Without a configured add-on, tap and hold a film. Check direct playback. Open Info, compare versions and explicitly play the second stream.
- With a paired add-on, tap for full details and hold for direct playback. Disable the add-on and repeat. Check favorites and series navigation independently.
- Confirm two versions of one film. Play each with different tracks, then change the preferred language and profile. Check the recommendation, reason, manual override and resume position.
- Hide or reject one version. A full account or a version outside current filters cannot win. Clear measurements and confirm positions and favorites remain.

[Architecture](architecture.md) · [Test policy](../development/ci-policy.md) · [Earlier grouping experiment](../history/grouping-presentation-experiment.md)
