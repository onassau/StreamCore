# UAT — StreamCore v0.2.0-alpha

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

- Date: 2026-12-15 (Europe/Amsterdam)
- Tested application commit: cc0eb8f3a0ec24f3ce681628f08b69f0aa44be6a
- Android CI: [#7](https://github.com/onassau/StreamCore/actions/runs/49423092653), successful
- Android integration: [#1](https://github.com/onassau/StreamCore/actions/runs/49423092713), successful
- Test APK: [artifact 16826460199](https://github.com/onassau/StreamCore/actions/runs/49423092653/artifacts/16826460199)
- Evidence: user-reported physical Android acceptance test, not independently observed.
- Result: 10 PASS / 13 total; 2 not tested; 1 reported failure. 76.9% of this checklist accepted.
- Decision: partial functional acceptance; keep feature branch separate from main until outstanding acceptance criteria are reviewed.

| Criterion | Status | User-reported result |
|---|---|---|
| Installation | PASS | APK installs and app opens |
| Migration | PASS | Existing source configuration retained |
| URL parser | PASS | Paste entire M3U URL and convert to Xtream |
| Account | PASS | Status, connection counts and expiry checked |
| Synchronization | PASS | Live increasing TV, Movies and Series counts |
| Responsiveness | NOT TESTED | Switch tabs during import |
| Persistence | PASS | Close/reopen app and check catalog |
| Movies | PASS | Select and play movie |
| Series | PASS | Open series, select and play episode |
| Live TV | PASS | Open and play channel |
| EPG | FAIL | 0 programmes; IllegalStateException shown during separate sync |
| Search | PASS | Search, filter and add favorites |
| Recovery | NOT TESTED | Cancel import without losing prior catalog |

## Remaining acceptance scenarios

1. Responsiveness: start refresh and switch between Connections, Movies, Series and TV while counts increase. Verify UI remains responsive and import continues.
2. EPG: after TV catalog import, refresh EPG separately. Verify matched channels and programme times for today and tomorrow; verify no empty or incorrect mappings for sampled supported channels.
3. Recovery: note committed catalog counts, begin a new refresh, cancel before the selected category is activated, restart app. Previously committed category must remain available. Categories committed before cancellation may legitimately have updated counts.

This focused UAT does not establish migration of every historical record, playback resume, multiple-provider behavior, all protocol/codec combinations, security penetration testing, peak heap profiling, or the full original acceptance checklist in acceptance.md. No provider URLs, credentials or subscription identifiers recorded. No production release or merge authorized by these results.

## Screenshot evidence received after initial report

- 10,374 TV channels, 58,710 movies and 21,467 series: 90,551 committed media items, excluding episodes and EPG.
- Screens show increasing staging counts, a rendered movie frame, and the populated movie and series lists. Exact throughput cannot be established from minute-only timestamps.
- EPG remains empty and reports IllegalStateException. Account metadata was initially unknown during import, then displayed after completion; last attempt initially read not yet. Account displayed 1/1 after playback, which alone does not prove a connection leak.
- Two acceptance scenarios remain untested (tab switching during import and cancellation). No provider identifiers or screenshots containing provider data committed.

## v0.2.1-alpha retest (15 December 2026)

- Application revision: 1992f1a27059dafc054f2d2b27cdaa22a3be0aea; owner-reported physical Android test with screenshots. EPG imported 93,080 records after manual refresh following TV sync. Current-day channel search, programme display and tapping channel name to start live TV passed. Programme tiles are not clickable (usability issue, not an import failure).
- Updated focused acceptance: **11 PASS / 13, 0 current functional failures, 2 not tested (responsiveness during import and cancellation)**. This supersedes the earlier EPG failure for the tested scenario only. Tomorrow's schedule, timezone accuracy and broad mapping coverage have not been independently checked.
- 90,551 media items + 93,080 programme records = 183,631 indexed records. Account metadata visible; provider reported 0/1 active connections before playback.
- Upgrade installation failed and required reinstall, losing local configuration; separate [issue #1](https://github.com/onassau/StreamCore/issues/1). The earlier migration PASS is not proof of upgrade compatibility across signing keys.
- EPG auto-refresh and programme interactions: [issue #2](https://github.com/onassau/StreamCore/issues/2).
- No provider identifiers or screenshots committed. No release or merge authorized by this retest.

## Final focused UAT update — 15 December 2026

The owner explicitly reported PASS for responsiveness during synchronization and PASS for cancellation with catalog preservation. Combined with earlier acceptance and the successful v0.2.1 EPG retest, the focused checklist is complete: **13 PASS / 13, 0 FAIL, 0 pending**. Earlier failed/open results above are historical evidence, superseded for the tested scenarios. This is cumulative owner-reported acceptance, not independent observation or a complete rerun of every scenario on the final APK. The signing-related upgrade failure remains open in issue #1, EPG usability in issue #2, and wider EPG accuracy, multi-provider, security, performance and compatibility validation are not established. No release approval or merge is implied.
