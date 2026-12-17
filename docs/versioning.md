# Versioning policy

Owner direction, 2026-12-15 (revised): use a simple three-component version number, MAJOR.MINOR.PATCH, for StreamCore. During 0.x initial development, increment PATCH for each functional development increment or application hotfix (0.5.6, 0.5.7, 0.5.8, 0.5.9, 0.5.10, 0.5.11, etc.). Do not routinely nest numeric components or use numbered pre-releases to represent functional milestones. An optional -alpha, -beta or -rc suffix may indicate maturity when useful; exceptional deviations require an explicit reason and owner agreement. This is a project-specific pre-1.0 convention using SemVer syntax; after stable 1.0.0 apply SemVer compatibility semantics to the documented public API/IPC contract.

| Target | Scope |
| --- | --- |
| 0.5.6 | Progressive Media Identity Index: persistent relations, local matching, runner and queue |
| 0.5.7 | Grouped Catalog & Stream Selection: grouped paging, counts, optional cross-filter detail variants, per-stream play and persistent match review |
| 0.5.8 | TV Navigation & Browse UX: compact menu, filter-respecting selection and persistent navigation state |
| 0.5.9 | Configuration & Resource Management: settings, storage budgets, background work, statistics and proposed cache-policy review |
| 0.5.10 | Integration & Acceptance: 100k+ items, regression, storage and performance measurements |
| 0.5.11 | Seamless Catalog Experience: fourth selectable strategy, nonblocking browse, owner UAT |

These are planned development targets, not published releases. If an intervening application fix consumes a version, advance subsequent milestones to the next available patch number; do not add another numeric level. 0.5.10 and later are valid versions, not decimal numbers. Retain the roadmap for 0.6.0 Personal Library, 0.7.0 Discovery, 0.8.0 voluntary donations and later milestones.

- Android versionCode increases independently for every new distributable application revision within its application ID. Next Core revision uses at least 27, following current code 26. Companions retain independent versionName/versionCode and change only when their source changes.
- CI-only fixes with identical app source need not change application version. Commit SHA and workflow run identify the build. Do not equate development numbering with acceptance or authorization to publish.
- Preserve historical tags, APK names, branches, version codes, changelog rows and CI evidence. Current 0.5.5.4.1-alpha is a legacy exception; no rename/rebuild solely for numbering.
- Future CI policy gate checks three-component SemVer syntax for new versions, with narrowly documented exceptions. The existing artifact filename validator remains a safety check. Implemented in v0.5.6 as the early Gradle version policy gate; exact historical exceptions are listed in tools/apk-version.py.
- Reference: https://semver.org/ (SemVer 2.0.0; initial development allows a project-specific convention).


## Owner feedback — grouping presentation and artwork (planned)

0.5.8 restores the automatically visible immersive backdrop in full details (regression from v0.5.4 to playback-first layout; keep compact chooser lightweight). 0.5.9 adds temporary Live SQL / Live UI / Deferred grouping presentation selector, using one PMII engine; 0.5.10 compares and removes unused experimental modes after owner decision. No version changes. Unsafe links and hard visibility always invalidate immediately. See [experiment and artwork design](grouping-presentation-experiment.md).


## Feature branch naming — owner convention 2026-12-16

Use `feature/v000-topic`: version first (numeric version components without dots for the current 0.5.x series), lowercase descriptive kebab-case topic second. Examples: `feature/v058-tv-navigation`, `feature/v059-resource-management`, `feature/v0510-integration-acceptance`. Create a separate branch from the verified previous application revision for every new functional version. Keep repair commits on the same unaccepted version branch. Read actual versionName/versionCode from Gradle; keep the version-specific README, changelog, badges, exact tested source and APK evidence aligned before completion. Preserve existing legacy refs and historical artifact URLs; no forced ref updates or renumbering. Do not start 0.5.9 until 0.5.8 is accepted for continuation. This is a documented Definition of Done, not yet an automated branch-name gate.

Owner direction 2026-12-17: keep all four strategies until physical acceptance and owner choice. No premature strategy removal. Next 0.6.0 remains gated.

2026-12-17 owner UAT: v0.5.12 Catalog Continuity & Detail UX before v0.6.0; retain four modes during further validation. No release authorization.
