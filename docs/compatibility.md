# Which versions work together

This is the overview for StreamCore and all of its add-ons. It lives here because StreamCore defines the contracts between the apps. The add-ons link to this page and do not keep a list of their own.

**Checked up to:** StreamCore build 121 · Metadata Companion build 24 · Synced Devices Mesh build 22.

A version name can cover several builds, so the **build number** decides. You find it in the Settings of StreamCore, and for every app in the Android app info or the name of the download.

## In short

- StreamCore works without any add-on, and every add-on is optional.
- The add-ons do not need each other. The Companion and Mesh have no contract between them.
- The signed releases v0.8.0 and v0.8.1 of the three apps can be mixed freely. The apps do not need equal version numbers.
- An older app on one side means that a function is missing. The functions that both sides know keep working, with the exceptions under [What does not work together](#what-does-not-work-together).

## Minimum versions

| App | Works on its own | Oldest signed release that offers everything below | Android |
| --- | --- | --- | --- |
| StreamCore | Yes | v0.8.0 (build 112) | 10 or later |
| Metadata Companion | No, needs StreamCore | v0.8.0 (build 21) | 10 or later |
| Synced Devices Mesh | No, needs StreamCore on every device | v0.8.0 (build 21) | 10 or later |

## Signed releases

### StreamCore and Metadata Companion

| | Companion build 11 (v0.1.7-alpha) | Companion builds 21–22 (v0.8.0–v0.8.1) | Companion build 23 (v0.8.2, development) | Companion build 24 (v0.8.3, development) |
| --- | --- | --- | --- | --- |
| **StreamCore build 39** (v0.5.15) | Metadata | Metadata | Metadata | Metadata |
| **StreamCore build 86** (v0.6.7) | Metadata | Metadata | Metadata | Metadata |
| **StreamCore builds 112–113** (v0.8.0–v0.8.1) | Metadata; for lists and trailers StreamCore asks to update the add-on | Everything | Everything except IMDb ratings | Everything except IMDb ratings and people |
| **StreamCore builds 114–115** (v0.8.2–v0.8.3, development) | The same as 112–113 | Everything | Everything except IMDb ratings | Everything except IMDb ratings and people |
| **StreamCore build 120** (v0.8.4, development) | The same as 112–113 | Everything except IMDb ratings | Everything | Everything except people |
| **StreamCore build 121** (v0.8.5, development) | The same as 112–113 | Everything except IMDb ratings and people | Everything except people | Everything |

"People" means photos, counts and the page of a person. Names and roles are there in every combination.

StreamCore build 13 (v0.4.3) has no connection for this add-on.

### StreamCore and Synced Devices Mesh

| | Mesh builds 21–22 (v0.8.0–v0.8.1) |
| --- | --- |
| **StreamCore builds 13, 39 and 86** (v0.4.3, v0.5.15, v0.6.7) | No connection; Mesh does nothing for StreamCore |
| **StreamCore builds 112–113** (v0.8.0–v0.8.1) | Everything |
| **StreamCore builds 114–115 and 120–121** (v0.8.2–v0.8.5, development) | Everything |

### Two devices with each other

| | Builds that work together |
| --- | --- |
| StreamCore on both devices | 112–115 and 120–121, in any combination. Scores of other sources arrive only from and on builds 120–121, references to people only from and on build 121 |
| Mesh on both devices | 21–22, in any combination |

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
| Trailers that open in another app | `link.v1` | 108 (v0.7.8), every build from 111 | 16 (v0.5.0-alpha), every build from 19 |
| Setup in one step | Optional setup extras | 111 (v0.7.11), every build from 112 | 20 (v0.7.0-alpha) |
| Ratings of other sources, such as IMDb | `ratings.v1`, operations 22–23 | 120 (v0.8.4) | 23 (v0.8.2) |
| Photos, films and series of people in the credits | `people.v1`, operation 24 and capability `people` | 121 (v0.8.5) | 24 (v0.8.3) |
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

## Backward compatibility

| Situation | What happens |
| --- | --- |
| Newer StreamCore, older Companion | Known functions keep working. For a missing one StreamCore reports that the add-on needs an update |
| Older StreamCore, newer Companion | Known functions keep working. The Companion offers links to other apps only to a StreamCore that asks for them |
| Newer StreamCore, older Mesh | Known functions keep working. StreamCore asks to update the add-on for synchronizing or swiping |
| StreamCore builds 94–98, Mesh from build 18 | Mesh falls back to the identity of the film, without description and artwork |
| StreamCore from build 99, Mesh builds 16–17 | The same: only the identity is delivered |

Since Metadata IPC 2 and Mesh IPC 1 no operation was removed or renumbered. The contract files between StreamCore and the Companion are identical in v0.8.0, v0.8.1 and the development versions. `RatingsWire.kt` was added in StreamCore build 120 and Companion build 23, `PeopleWire.kt` in StreamCore build 121 and Companion build 24; the existing files did not change. From build 24 a credit in the details has two extra fields, for the person and the photo. Every older StreamCore ignores them.

### What does not work together

- **Mesh builds 16–17 with Mesh builds 18–22.** The session between two devices went from version 1 to 2, and both sides need the same number. Synchronizing fails until both are updated.
- **A different contract number.** Metadata IPC other than 2, or Mesh IPC other than 1, is refused as incompatible. This never happened between the builds above.
- **A test build next to a signed release.** Contracts match, but the certificate differs. Choose the add-on again in StreamCore and allow access once more.

## What is proven, and what is not

"Works" on this page follows from the source code of both sides. These combinations also ran together in CI:

| Combination | Test |
| --- | --- |
| StreamCore 115 with Mesh 21 | **Core and Mesh end-to-end**, two emulators |
| StreamCore 112 with Mesh 22 | The same workflow, started from the Mesh repository |
| StreamCore 112 with Companion 22 | **Companion integration**: contract files compared, the device tests of StreamCore with the Companion installed |

Not established:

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

Contracts: [metadata, trailers and lists](headless-ipc.md) · [lists, seasons and series](external-discovery-collections.md) · [trailers](companion-trailers.md) · [film sync](bundle-knowledge-sync.md) · [swiping together](live-swipe.md) · [version numbers](versioning.md)
