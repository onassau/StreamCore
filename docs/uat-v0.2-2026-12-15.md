# UAT — StreamCore v0.2.0-alpha

- Date: 2026-12-15 (Europe/Amsterdam)
- Tested application commit: cc0eb8f3a0ec24f3ce681628f08b69f0aa44be6a
- Android CI: [#7](https://github.com/onassau/StreamCore/actions/runs/49423092653), successful
- Android integration: [#1](https://github.com/onassau/StreamCore/actions/runs/49423092713), successful
- Test APK: [artifact 16826460199](https://github.com/onassau/StreamCore/actions/runs/49423092653/artifacts/16826460199)
- Evidence: user-reported physical Android acceptance test, not independently observed.
- Result: 10 PASS / 13 total; 3 not tested; 0 reported failures. 76.9% of this checklist accepted.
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
| EPG | NOT TESTED | Separately sync and inspect guide |
| Search | PASS | Search, filter and add favorites |
| Recovery | NOT TESTED | Cancel import without losing prior catalog |

## Remaining acceptance scenarios

1. Responsiveness: start refresh and switch between Connections, Movies, Series and TV while counts increase. Verify UI remains responsive and import continues.
2. EPG: after TV catalog import, refresh EPG separately. Verify matched channels and programme times for today and tomorrow; verify no empty or incorrect mappings for sampled supported channels.
3. Recovery: note committed catalog counts, begin a new refresh, cancel before the selected category is activated, restart app. Previously committed category must remain available. Categories committed before cancellation may legitimately have updated counts.

This focused UAT does not establish migration of every historical record, playback resume, multiple-provider behavior, all protocol/codec combinations, security penetration testing, peak heap profiling, or the full original acceptance checklist in acceptance.md. No provider URLs, credentials or subscription identifiers recorded. No production release or merge authorized by these results.
