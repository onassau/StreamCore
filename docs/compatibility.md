# Which versions work together

This is the overview for StreamCore and all of its add-ons. It lives here because StreamCore defines the contracts between the apps. The add-ons link to this page and do not keep a list of their own.

Development build 179 changes Core scheduling and collection presentation; builds 180–181 change only the process bar and terminal layout and local display preferences. Build 182 separates the local search lanes; build 183 centralizes the published-card read path. These increments do not change IPC contracts, capability versions or add-on requirements. Build 184 centralizes library and history reads without storage/IPC changes; integrated CI passed. Build 185 adds confirmed saved-library grouping; corrected candidate checks passed and merged. Build 186 adds confirmed bundle favorite/watchlist marks and scoped physical writes; candidate CI green and merged. Build 187 adds read-only confirmed watched marks, relative progress and watched-filter tokens. Build 188 adds an optional decision clock to existing encrypted local watch payloads, with backward-compatible decoding and unchanged Room schema, playback offsets and IPC. Build 189 projects confirmed current Time Machine events without schema, IPC or storage changes; candidate CI and physical testing pending. Build 190 removes the obsolete rail query and centralizes publication SQL without schema, IPC, dependency or toolchain change. Build 191 centralizes opening current linked titles with no contract changes. Build 192 centralizes TV guide channel reads and title-candidate selection, without changing contracts. Build 193 centralizes retained Featured and Swipe card opening without changing IPC or storage. Build 194 moves physical page and look-ahead ownership with no schema, IPC or toolchain change.

**Checked up to:** StreamCore build 194 · Metadata Companion build 29 · Synced Devices Mesh build 25 · Offline Travel Cinema build 2.

A version name can cover several builds, so the **build number** decides. You find it in the Settings of StreamCore, and for every app in the Android app info or the name of the download.

## In short

- StreamCore works without any add-on, and every add-on is optional.
- The add-ons do not need each other. The Companion, Mesh and Offline Travel Cinema have no contract between them.
- The newest signed releases belong together: StreamCore v0.9.4, Metadata Companion v0.8.7, Synced Devices Mesh v0.8.2 and Offline Travel Cinema v0.1.0. The apps do not need equal version numbers.
- The signed releases of StreamCore, the Companion and Mesh from v0.8.0 on can be mixed; a new function needs the new version on both sides. Offline Travel Cinema needs StreamCore v0.9.3 or later.
- An older app on one side means that a function is missing. The functions that both sides know keep working, with the exceptions under [What does not work together](#what-does-not-work-together).

## Minimum versions

| App | Works on its own | Oldest signed release that offers everything below | Android |
| --- | --- | --- | --- |
| StreamCore | Yes | v0.9.4 (build 178) | 10 or later |
| Metadata Companion | No, needs StreamCore | v0.8.7 (build 29) | 10 or later |
| Synced Devices Mesh | No, needs StreamCore on every device | v0.8.2 (build 25) | 10 or later |
| Offline Travel Cinema | No, needs StreamCore from build 122 | v0.1.0 (build 2) | 10 or later |

## Signed releases

### StreamCore and Metadata Companion

| | Companion build 11 (v0.1.7-alpha) | Companion builds 21–22 (v0.8.0–v0.8.1) | Companion build 23 (v0.8.2, development) | Companion build 24 (v0.8.3, development) | Companion builds 25–29 (v0.8.4–v0.8.7; 28 is the signed release) |
| --- | --- | --- | --- | --- | --- |
| **StreamCore build 39** (v0.5.15) | Metadata | Metadata | Metadata | Metadata | Metadata |
| **StreamCore build 86** (v0.6.7) | Metadata | Metadata | Metadata | Metadata | Metadata |
| **StreamCore builds 112–113** (v0.8.0–v0.8.1) | Metadata; for lists and trailers StreamCore asks to update the add-on | Everything | Everything except IMDb ratings | Everything except IMDb ratings and people | Everything except IMDb ratings, people and extra subtitles |
| **StreamCore builds 114–115** (v0.8.2–v0.8.3, development) | The same as 112–113 | Everything | Everything except IMDb ratings | Everything except IMDb ratings and people | Everything except IMDb ratings, people and extra subtitles |
| **StreamCore build 120** (v0.8.4, development) | The same as 112–113 | Everything except IMDb ratings | Everything | Everything except people | Everything except people and extra subtitles |
| **StreamCore builds 121–132** (v0.8.5–v0.8.16, development) | The same as 112–113 | Everything except IMDb ratings and people | Everything except people | Everything | Everything except extra subtitles |
| **StreamCore builds 133–178** (v0.8.17–v0.9.4; 169 and 178 are signed releases) | The same as 112–113 | Everything except IMDb ratings, people and extra subtitles | Everything except people and extra subtitles | Everything except extra subtitles | Everything |

A chosen match no longer expires with StreamCore from build 178 or Companion from build 29; one of the two is enough.

"Everything" for Companion builds 25–29: only builds 26–29 with StreamCore from build 146 also shows the smaller collection of a film. In every other combination you see the known series, and your own changes to a collection work with every Companion that knows film series.

Titles without a translation in your language come in English, with a poster you can read, from Companion build 27, with every StreamCore. StreamCore from build 162 also shows the title of your source when the service only has one in another script; that works with every Companion.

"People" means photos, counts and the page of a person. Names and roles are there in every combination.

StreamCore build 13 (v0.4.3) has no connection for this add-on.

### StreamCore and Synced Devices Mesh

| | Mesh builds 21–22 (v0.8.0–v0.8.1) | Mesh builds 23–25 (v0.8.2; 25 is the signed release) |
| --- | --- | --- |
| **StreamCore builds 13, 39 and 86** (v0.4.3, v0.5.15, v0.6.7) | No connection; Mesh does nothing for StreamCore | No connection; Mesh does nothing for StreamCore |
| **StreamCore builds 112–113** (v0.8.0–v0.8.1) | Everything | Everything; nothing goes first |
| **StreamCore builds 114–115 and 120–141** (v0.8.2–v0.9.2, development) | Everything | Everything; nothing goes first |
| **StreamCore builds 142–178** (v0.9.2–v0.9.4; 169 and 178 are signed releases) | Everything; nothing goes first | Everything |

### StreamCore and Offline Travel Cinema

| | Offline Travel Cinema builds 1–2 (v0.1.0; 2 is the signed release) |
| --- | --- |
| **StreamCore builds 13–121** (v0.4.3–v0.8.5) | No connection; the add-on does nothing for StreamCore |
| **StreamCore build 122** (v0.8.6, development) | Everything except a trip, the departure check, the kids screen and titles for another device |
| **StreamCore build 123** (v0.8.7, development) | Everything except titles for another device |
| **StreamCore builds 124–178** (v0.8.8–v0.9.4; 169 and 178 are signed releases) | Everything |

### Two devices with each other

| | Builds that work together |
| --- | --- |
| StreamCore on both devices | 112–115 and 120–174, in any combination. Scores of other sources arrive only from and on builds 120–174, references to people only from and on builds 121–174, titles for another device only from and on builds 124–174, watching on another device only from and on builds 140–163, shared changes to a film series only from and on builds 146–163, and the language of a trip and positions on the other device only from and on builds 127–174 |
| Mesh on both devices | 21–25, in any combination. A question goes first when the device that sends it has build 23 or newer |

## From which build per function

Both sides need at least the build in their column. "Every build from" matters for test builds only: some versions were developed next to each other, so a test build in between can lack the function. All signed releases from v0.8.0 have every function in these tables, except the rows that start at StreamCore build 120 or 121.

### With the Metadata Companion

| Function | Contract | StreamCore | Companion |
| --- | --- | --- | --- |
| Search, details, artwork | Metadata IPC 2, operations 1–5 | 22 (v0.5.5.2-alpha) | 6 (v0.1.5-alpha) ¹ |
| Posters ahead, refresh | `prefetch`, `refresh` | 23 (v0.5.5.3-alpha) | 6 (v0.1.5-alpha) ¹ |
| Trailers inside StreamCore | `stream.v1` | 95 (v0.6.15), every build from 97 | 12 (v0.1.8-alpha) |
| Lists and streaming services | `lists.v1` | 100 (v0.7.0) | 12 (v0.1.8-alpha), every build from 13 |
| Season schedules | `episodes.v1` | 101 (v0.7.1) | 14 (v0.3.0-alpha) |
| Film series | `series.v1` | 108 (v0.7.8) | 16 (v0.5.0-alpha), every build from 17 |
| Film series that stay up to date | `revisions`, optional | 109 (v0.7.9), every build from 110 | 17 (v0.6.0-alpha), every build from 18 |
| The smaller collection of a film as well | `own`, optional in `series.v1` | 146 (v0.9.2) | 26 (v0.8.5) |
| Trailers that open in another app | `link.v1` | 108 (v0.7.8), every build from 111 | 16 (v0.5.0-alpha), every build from 19 |
| Setup in one step | Optional setup extras | 111 (v0.7.11), every build from 112 | 20 (v0.7.0-alpha) |
| Ratings of other sources, such as IMDb | `ratings.v1`, operations 22–23 | 120 (v0.8.4) | 23 (v0.8.2) |
| Photos, films and series of people in the credits | `people.v1`, operation 24 and capability `people` | 121 (v0.8.5) | 24 (v0.8.3) |
| Extra subtitles | `subtitles.v1`, operations 25–27 | 133 (v0.8.17) | 25 (v0.8.4) |
| Lists in the language of the app | `appLanguage`, optional | 112 (v0.8.0) | 20 (v0.7.0-alpha) |

¹ The oldest build in the current Companion repository. Earlier builds came from this repository and are not covered here.

### With Synced Devices Mesh

| Function | Contract | StreamCore | Mesh | Same on the other device |
| --- | --- | --- | --- | --- |
| Test connection with synthetic data | Mesh IPC 1, operations 1 and 90 | 90 (v0.6.11) | 14 (v0.4.2-alpha) | – |
| Synchronize a film | `bundle-sync`, operations 110–114 and 121–125 | 94 (v0.6.14), every build from 96 | 16 (v0.5.0-alpha) | Yes |
| With description and artwork | Operations 126–127, session SCB2 version 2 | 99 (v0.6.19) | 18 (v0.6.0-alpha) | Yes |
| With scores of other sources | Optional fields inside the description | 120 (v0.8.4) | 18 (v0.6.0-alpha) | Yes, otherwise the scores are ignored |
| Swipe together | `live`, operations 115–118 and 130, session SCL1 version 1 | 104 (v0.7.4) | 19 (v0.7.0-alpha) | Yes |
| Setup in one step | Optional setup extras | 111 (v0.7.11), every build from 112 | 20 (v0.8.0-alpha) | – |
| Titles for another device | No new operation; built on 110–114, 121–123 and 125–127 | 124 (v0.8.8) | 18 (v0.6.0-alpha) | Yes, and Offline Travel Cinema on the device that keeps the titles |
| Positions of those titles | Optional field in the answer | 127 (v0.8.11) | 18 (v0.6.0-alpha) | Yes, otherwise they are ignored |
| Watch on another device, and places per profile | No new operation; built on 110–114, 121–123 and 125–127 | 140 (v0.9.2) | 18 (v0.6.0-alpha) | Yes |
| Changes to a film series, shared | No new operation; built on 110–114, 121–123 and 125–127 | 146 (v0.9.2) | 18 (v0.6.0-alpha) | Yes, and an extension with film series on both |
| A question goes before a running synchronization | Optional field `priority` in operation 111 | 142 (v0.9.2) | 23 (v0.8.2) | No |

### With Offline Travel Cinema

| Function | Contract | StreamCore | Offline Travel Cinema |
| --- | --- | --- | --- |
| Make a title available offline, pause, resume, remove | Offline IPC 1, operations 1–5 | 122 (v0.8.6) | 1 (v0.1.0) |
| Play a stored title, and its poster | Operations 6–7 | 122 (v0.8.6) | 1 (v0.1.0) |
| Rules for Wi-Fi and charging | Operation 8 | 122 (v0.8.6) | 1 (v0.1.0) |
| Pass on the content of a stream, also from a certain byte | Operation 50, from the add-on to StreamCore | 122 (v0.8.6) | 1 (v0.1.0) |
| Save locally | `OFFLINE_SAVE` screen of the add-on | 122 (v0.8.6) | 1 (v0.1.0) |
| Trip, departure check and kids screen | No new operation; built on 1–7 | 123 (v0.8.7) | 1 (v0.1.0) |
| Titles that another device asks for | No new operation; built on 1–5 | 124 (v0.8.8) | 1 (v0.1.0) |
| A stored title on a TV in the home network | No new operation; built on 6 | 125 (v0.8.9) | 1 (v0.1.0) |
| Fill a trip, three episodes ahead, check of the sound | No new operation; built on 1–5 | 126 (v0.8.10) | 1 (v0.1.0) |

## Backward compatibility

| Situation | What happens |
| --- | --- |
| Newer StreamCore, older Companion | Known functions keep working. For a missing one StreamCore reports that the add-on needs an update |
| Older StreamCore, newer Companion | Known functions keep working. The Companion offers links to other apps only to a StreamCore that asks for them |
| Newer StreamCore, older Mesh | Known functions keep working. StreamCore asks to update the add-on for synchronizing or swiping |
| StreamCore builds 94–98, Mesh from build 18 | Mesh falls back to the identity of the film, without description and artwork |
| StreamCore from build 99, Mesh builds 16–17 | The same: only the identity is delivered |
| StreamCore from build 142, Mesh builds 16–22 | Mesh refuses the unknown field `priority` before it stores anything; StreamCore asks again without it. Everything arrives, in the order in which it was asked |
| StreamCore from build 140 sends a film to an older StreamCore | The older one finds nothing in common; nothing is stored there, and the sender sees that it was not found |
| StreamCore from build 124 asks an older StreamCore for a title | The older one finds nothing in common; nothing is stored there, and the phone says that it was not found |

Since Metadata IPC 2 and Mesh IPC 1 no operation was removed or renumbered. The contract files between StreamCore and the Companion are identical in every signed release from v0.8.0 on. `RatingsWire.kt` was added in StreamCore build 120 and Companion build 23, `PeopleWire.kt` in StreamCore build 121 and Companion build 24; the existing files did not change. From build 24 a credit in the details has two extra fields, for the person and the photo. Every older StreamCore ignores them.

### What does not work together

- **Mesh builds 16–17 with Mesh builds 18–25.** The session between two devices went from version 1 to 2, and both sides need the same number. Synchronizing fails until both are updated.
- **A different contract number.** Metadata IPC other than 2, or Mesh IPC or Offline IPC other than 1, is refused as incompatible. This never happened between the builds above.
- **A test build next to a signed release.** Contracts match, but the certificate differs, and the test builds of StreamCore, the Companion and Mesh are separate apps. Choose the add-on again in StreamCore and allow access once more.

## What is proven, and what is not

"Works" on this page follows from the source code of both sides. These combinations also ran together in CI:

| Combination | Test |
| --- | --- |
| StreamCore from build 142, Companion 25–26, Mesh 23 and Offline Travel Cinema 1, all four together | **[Ecosystem Integration Gate](ecosystem-gate.md)**, again after every merge to `develop`: the optimized release builds on one emulator, and test builds on two. Also the update from the published StreamCore 113, Companion 22 and Mesh 22 |
| StreamCore 169, Companion 28, Mesh 25 and Offline Travel Cinema 2, the set of 31 December 2026 | The same gate, on the release branch before signing. After signing, every app was installed on an emulator, and StreamCore, the Companion and Mesh also over their v0.8.1 |
| StreamCore 178, Companion 29, Mesh 25 and Offline Travel Cinema 2, the set of 1 January 2027 | The same gate, on the release branches before signing. After signing, StreamCore and the Companion were installed on an emulator over the release before |
| StreamCore 115 with Mesh 21 | **Core and Mesh end-to-end**, two emulators |
| StreamCore 124 and 125 with Mesh 21 | **Core and Mesh end-to-end**, two emulators, also a title for another device; the shelf of the receiving device is a stand-in |
| StreamCore 112 with Mesh 22 | The same workflow, started from the Mesh repository |
| StreamCore 112 with Companion 22 | **Companion integration**: contract files compared, the device tests of StreamCore with the Companion installed |

The code of StreamCore 122 and Offline Travel Cinema 1 ran together by hand on one Android 14 emulator with a test server, not in CI: linking, waiting for Wi-Fi, an interruption, a restart of the device, playing in airplane mode, a whole season, and watching first. [What was tested](technical/offline.md#tested).

Not established:

- StreamCore 123–141 with Offline Travel Cinema 1 together on one device. The contract files are the same as in build 122.
- StreamCore 122 with Offline Travel Cinema 1 on a physical device, with a real provider, or Save locally from the first tap to the file.
- StreamCore 124–141 with Offline Travel Cinema 1 and Mesh together on two devices.
- StreamCore 122–141 with the Companion and Mesh did not run together. Their contract files did not change since build 121; build 133 adds the one for extra subtitles, which older builds of the add-on do not know. Build 146 adds the optional `own`, which it sends only to a Companion that announced it.
- StreamCore 121 with Companion 24 ran together only in the screenshot test on demo data, in one process and with invented people.
- StreamCore 120 with Companion 23 ran together only in the screenshot test on demo data, in one process and with invented scores.
- StreamCore 113–115 with Companion 22 did not run together in CI. The contract files are identical to those of build 112.
- Combinations with StreamCore 39 and 86, and with Companion 11, follow from the code only.
- Two devices with **different** builds were not tested; the end-to-end test installs the same builds on both.
- No test of these combinations on physical devices is on record.
- There is no promise yet about how long an old version stays supported.

## Rules for a contract

1. StreamCore defines the contracts. A new function gets its own operation or feature name, and the other side must be able to lack it.
2. Never change the meaning of an existing operation or reuse its number.
3. Most answers are read strictly: lists, series, trailers and the calls between StreamCore and Mesh refuse an unknown field. **A new field in such an answer breaks older apps**, so it needs a new feature name and may be sent only to an app that asks for it.
4. A higher contract or session number breaks the connection with every older build. Record it under "What does not work together".

## Keeping this page current

Update this page by pull request in this repository:

- when a build adds, changes or drops something in a contract, whichever app it is in;
- when an app needs a newer build of another app;
- when a version is released. Move its builds into the signed ranges;
- when a new add-on arrives: a row under minimum versions, a table per function, and only the relations that really exist.

A change in an add-on without any of these needs no update here, apart from the build number. `tools/docs-check.py` compares "Checked up to" with `docs/versions.json` and fails when a build is newer. Look at the contract first, then change that number and the ranges.

Contracts: [metadata, trailers and lists](technical/headless-ipc.md) · [lists, seasons and series](technical/external-discovery-collections.md) · [trailers](technical/companion-trailers.md) · [film sync](technical/bundle-knowledge-sync.md) · [swiping together](technical/live-swipe.md) · [watch without internet](technical/offline.md) · [version numbers](development/versioning.md)
