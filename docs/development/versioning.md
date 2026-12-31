# Versioning policy

[Handbook](../README.md)

Owner direction, 2026-12-15 (revised): use a simple three-component version number, MAJOR.MINOR.PATCH, for StreamCore. During 0.x initial development, increment PATCH for each functional development increment or application hotfix (0.5.6, 0.5.7, 0.5.8, 0.5.9, 0.5.10, 0.5.11, etc.). Do not routinely nest numeric components or use numbered pre-releases to represent functional milestones. An optional -alpha, -beta or -rc suffix may indicate maturity when useful; exceptional deviations require an explicit reason and owner agreement. This is a project-specific pre-1.0 convention using SemVer syntax; after stable 1.0.0 apply SemVer compatibility semantics to the documented public API/IPC contract.

| Target | Scope |
| --- | --- |
| 0.5.6 | Progressive Media Identity Index: persistent relations, local matching, runner and queue |
| 0.5.7 | Grouped Catalog & Stream Selection: grouped paging, counts, optional cross-filter detail variants, per-stream play and persistent match review |
| 0.5.8 | TV Navigation & Browse UX: compact menu, filter-respecting selection and persistent navigation state |
| 0.5.9 | Configuration & Resource Management: settings, storage budgets, background work, statistics and proposed cache-policy review |
| 0.5.10 | Integration & Acceptance: 100k+ items, regression, storage and performance measurements |
| 0.5.11 | Seamless Catalog Experience, fourth selectable strategy and nonblocking browse |
| 0.5.12 | Catalog Continuity & Detail UX, code 33, physical UAT 9/9 |
| 0.5.13 | [Smart Playback](../technical/smart-playback.md), code 34, Seamless only, physical acceptance pending |
| 0.5.14 | [Catalogus tweaks](../history/catalogus-tweaks.md), code 35 verified, code 36 consolidation fix CI passed; physical acceptance pending |
| 0.5.15 | [Automatic Poster Matching](../technical/automatic-poster-matching.md), codes 37/38 CI verified, code 39 signed alpha published; CI and upgrade passed; physical acceptance open |

| 0.6.0 | [Playback Continuity](../technical/playback-continuity.md), code 41, corrected CI green; [v0.6.x roadmap](personal-library-roadmap.md) |

| 0.6.1 | [Seamless Failover](../technical/seamless-failover.md), code 42 CI green on d0a9094; owner authorized proceeding without UAT |
| 0.6.2 | [Watch State & History](../technical/watch-state-history.md), code 43 CI green on 0e7a58a; owner authorized proceeding without UAT |
| 0.6.3 | [Series Intelligence](../technical/series-intelligence.md), code 44, CI green at 9d2baff; physical UAT not performed |
| 0.6.4 | [My Library](../technical/my-library.md), code 45 CI green at cd3a56b; code 48 owner feedback correction on a clean fix branch from the verified code 45 commit; foundation green at 2558f26 |

Which builds of StreamCore and the add-ons work together stands in [compatibility](../compatibility.md). The apps have independent version numbers.

These increments describe development history. Only GitHub Releases establishes publication. If an intervening application fix consumes a version, advance subsequent milestones to the next available patch number; do not add another numeric level. 0.5.10 and later are valid versions, not decimal numbers. Retain the roadmap for 0.6.0 Personal Library, 0.7.0 Discovery, 0.8.0 voluntary donations and later milestones.

- Android versionCode increases independently for every new distributable application revision within its application ID. After code 33 the next distributable application revision requires at least 34. Companions retain independent versionName/versionCode and change only when their source changes.
- CI-only fixes with identical app source need not change application version. Commit SHA and workflow run identify the build. Do not equate development numbering with acceptance or authorization to publish.
- Preserve historical tags, APK names, branches, version codes, changelog rows and CI evidence. Historical 0.5.5.4.1-alpha is a legacy exception; no rename/rebuild solely for numbering.
- The CI policy gate checks three-component SemVer syntax for new versions, with narrowly documented exceptions. The existing artifact filename validator remains a safety check. Implemented in v0.5.6 as the early Gradle version policy gate; exact historical exceptions are listed in tools/apk-version.py.
- Reference: https://semver.org/ (SemVer 2.0.0; initial development allows a project-specific convention).


## Owner feedback — grouping presentation and artwork (history)

0.5.8 restores the automatically visible immersive backdrop in full details (regression from v0.5.4 to playback-first layout; keep compact chooser lightweight). 0.5.9 adds temporary Live SQL / Live UI / Deferred grouping presentation selector, using one PMII engine; 0.5.10 compared those modes. 0.5.11 added Seamless. Keep all four until a separate owner decision. No version changes. Unsafe links and hard visibility always invalidate immediately. See [experiment and artwork design](../history/grouping-presentation-experiment.md).


## Feature branch naming — owner convention 2026-12-16

Since 30 December 2026 the version is written with dots, `feature/vX.Y.Z-topic`; see [branch names](../branches.md#branch-names--confirmed-by-the-owner-30-december-2026). The text below describes the earlier notation.

Use `feature/v000-topic`: version first (numeric version components without dots for the current 0.5.x series), lowercase descriptive kebab-case topic second. Examples: `feature/v058-tv-navigation`, `feature/v059-resource-management`, `feature/v0510-integration-acceptance`. Create a separate branch from the verified previous application revision for every new functional version. Keep repair commits on the same unaccepted version branch. Read actual versionName/versionCode from Gradle; keep the version-specific README, changelog, badges, exact tested source and APK evidence aligned before completion. Preserve existing legacy refs and historical artifact URLs; no forced ref updates or renumbering. Start the next functional version only after authorization. This is a documented Definition of Done, not yet an automated branch-name gate.

Owner direction 2026-12-17: keep all four strategies until physical acceptance and owner choice. No premature strategy removal. Next 0.6.0 remains gated.

2026-12-17 owner UAT: v0.5.12 Catalog Continuity & Detail UX before v0.6.0; retain four modes during further validation. No release authorization.

## Main consolidation — v0.5.12

Owner UAT passed 9/9 on 18 December 2026. Preserve both parent histories and frozen historical branch heads. Integrate using a reviewed `chore/v0512-main-consolidation` PR with full CI and no app change; main becomes the last accepted baseline. `release/v0.5.12` is reserved for the fully gated official signed Core release. No v0.6.0 feature work has been started. See [release process](../release-process.md).

## Owner decision · 18–19 December 2026

The four-mode experiment ends with v0.5.12. [PR #3](https://github.com/onassau/StreamCore/pull/3) preserved both histories. Keep signing and publication on the controlled release branch. Use `feature/v0513-smart-playback` for v0.5.13 (code 34), with Seamless as the sole presentation and the local playback resolver. The feature branch needs separate physical acceptance. The v0.6 line remains on hold pending owner review of the user-facing README.

## Branching governance revision — 20 December 2026

The owner-requested [branch strategy](../branches.md) uses `develop` as the next-increment integration baseline and `main` as the published application lineage. Archive old branches only after their exact historical heads are preserved as immutable archive tags, with separate review before retirement. This supersedes older references to main as the next-development starting point; SemVer, versionCode, official tag, exact CI and signing policies are unchanged.
