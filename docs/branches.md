# StreamCore branching strategy and checkpoints

Owner-requested governance revision, 20 December 2026. **Main is the published baseline; develop is the integrated, technically verified development line.** The owner decides GO/NO-GO and whether physical UAT is required. Green CI never means physical UAT or approval to publish.

![Branching and acceptance strategy](diagrams/branching-strategy.svg)

## Branch names — confirmed by the owner, 30 December 2026

These names apply in all four repositories: StreamCore, Metadata Companion, Synced Devices Mesh and Offline Travel Cinema. This page is the source; the add-ons refer to it.

| Kind of work | Branch name | Example |
| --- | --- | --- |
| New or changed function | `feature/vX.Y.Z-topic` | `feature/v0.9.4-search-suggestions` |
| Bounded correction | `fix/vX.Y.Z-topic` | `fix/v0.9.3-import-message` |
| Documentation, architecture, infrastructure or CI | `chore/topic` | `chore/branch-names` |
| Release candidate | `release/vX.Y.Z` | `release/v0.9.3` |

- `X.Y.Z` is the version the work is meant for, with dots, because each part can have two digits: `v0.6.19` cannot be read as `v0.61.9`. The topic names the feature set, in lowercase with hyphens.
- Branches from before this decision keep their names, such as `feature/v065-catalog-time-machine` without dots.
- A release branch is the one exception: it carries the version only, without a topic. The signing workflow compares its name with `versionName` and stops on anything else.
- An automatically assigned name such as `claude/project-thread-xxxx` is not a name for our branches. A tool or AI session that starts on one makes a branch from `develop` with a name from the table before its first push, and opens the pull request from there.

## Updates of building blocks — owner decision, 30 December 2026

The same in all four repositories. The aim is safety without a pile of branches.

| What | How |
| --- | --- |
| A leak in a library that ships in the app | GitHub warns, and Dependabot opens one pull request. The [dependency graph workflow](../.github/workflows/dependency-graph.yml) sends GitHub the list of libraries, because GitHub cannot read that from a Gradle project by itself. |
| Ordinary updates of libraries, Gradle, Kotlin and Actions | By hand, once per version, together on one branch such as `chore/v0.9.4-updates`, tested with all four apps in the [Ecosystem Integration Gate](ecosystem-gate.md). |
| Branches after a merge | GitHub deletes them by itself. `main`, `develop` and `release/*` stay, because their ruleset forbids deletion. |

- Dependabot opens its pull request against `main`. Make the same change on a `fix/vX.Y.Z-topic` branch from `develop`, and close the pull request of Dependabot; `main` gets it with the release.
- GitHub gives no warning for Actions that are pinned to a full commit, as ours are. Check those in the round of ordinary updates, and add a new commit to the [allowlist](continuous-security.md) first.
- Dependabot makes no pull request for a library that only comes along with another one. The warning is still there, under Security.

## For your own fork

A fork gets the files, not the switches on GitHub. Set these yourself, in each repository that you fork:

1. **Actions**: turn workflows on in the Actions tab; in a fork they are off. Under Settings → Actions → General, allow the Actions in the [allowlist](continuous-security.md).
2. **Rulesets**: import the files from [StreamCore](governance/rulesets/README.md), or from `.github/rulesets/` in an add-on, under Settings → Rules → Rulesets. Do this before step 3: without it, a merge of `develop` into `main` can delete `develop`.
3. **Automatic deletion**: Settings → General → Pull Requests → Automatically delete head branches.
4. **Warnings**: Settings → Advanced Security → Dependency graph, Dependabot alerts and Dependabot security updates. Turn on secret scanning with push protection there too.
5. **Signing**: use your own keys. The names of the environment, its two secrets and the variable with the certificate stand in `.github/workflows/release.yml`. The certificate fingerprints in this repository belong to the owner; replace them where they are pinned. `TEST_SIGNING_KEYSTORE_B64` is optional: without it a test build has a temporary signature.
6. **App ID and name**: choose your own `applicationId`, otherwise your app cannot be installed next to ours.

## Transition · 22 December 2026

Owner GO for consolidation: verified develop at `4f4f063` (v0.6.6 code 80), retained `feature/v067-trailer-intelligence` (PR #23 integrates the trailer foundation and roadmap). Physical UAT is not inferred. Preserve main and the latest signed release branch.

[Current exact archive inventory](governance/archive-plan-v067.json): 14 historical branch heads. The previous 20 December inventory remains historical evidence and is not changed. The new archive workflow refuses to execute until the new feature contains the verified develop and all three trailer/roadmap heads; it also refuses open PR references, moving heads and mismatched tags. Run plan, separately reviewed tag, then separately reviewed retire with confirmation `tag:2026-12-22-v067` or `retire:2026-12-22-v067` as applicable. This is a proposal, not proof of retirement.

The temporary PR branch for this governance update is outside this exact inventory; retire it only with its own verified checkpoint after merge. Do not start v0.6.8 or release from this cleanup.

## Live refs

| Ref | Purpose and rule |
| --- | --- |
| `main` | Default, last officially published source plus reviewed documentation/governance. No unreleased app changes. PR only; both required checks. |
| `develop` | Rolling development integration. Created from v0.6.4 code 48 at `9cd7a60`, both exact push CI green; physical UAT not performed. No direct feature commits. |
| `feature/vX.Y.Z-topic` (earlier `feature/v000-topic`) | One functional increment from verified develop; e.g. `feature/v065-catalog-time-machine`. Fixes before acceptance normally stay on this branch. |
| `fix/vX.Y.Z-topic` (earlier `fix/v000-topic`) | Bounded correction; if a historical scanner rejects an intermediate commit, start from last clean source, preserve failed branch as its own archival checkpoint. Never rewrite history or weaken scanners. |
| `chore/*` | Documentation, architecture, infrastructure or CI. Use PR to appropriate line. Governance-only main changes are allowed; forward-integrate main into develop via PR and recheck. |
| `experiment/*` | Isolated hypotheses; no merge without separate decision. |
| `release/vX.Y.Z` | Reviewed candidate from develop after integration of main history. Full exact push CI, owner approval, protected signing, upgrade and publication; then PR signed source into main. |
| `archive/<original-branch-name>` | Immutable lightweight tag at exact retired head, never a release. Preserve CI links and version evidence. |
| `vX.Y.Z` | Immutable official release tag only after protected signing and publication. |

## Development cadence

1. Owner GO once per work package. Start a feature branch at the last verified develop commit; do not start an unrelated increment from a red predecessor.
2. Implement, document, increment code as required, run existing CI. Repair on the same feature ref; when a contaminated history cannot pass security, create a clean fix ref from a verified parent and preserve the failed ref.
3. Require both exact push workflows green: `Android CI required gates` and `Catalog integration required gate`. Version-specific artifacts attach to the tested SHA, not to an arbitrary branch tip. Record UAT separately: pass, fail, not performed, or explicitly waived.
4. After scope review, use one PR to develop; auto-merge when the owner-authorized scope and required checks are satisfied. Use a merge commit (never squash/rebase accepted milestone history). Require combined-tree checks on the PR, then both push checks on develop. A docs-only check is not a new APK verification. No UAT is inferred.
5. Preserve exact completed heads; archival is optional and not a prerequisite. Create the next already-authorized increment from verified develop. Avoid long-lived parallel feature work where Core contracts are changing. For independent add-ons use separate bounded feature branches based on the agreed Core capability contract; Core retains matching, state and authorization.
6. Release only on explicit owner request, from integrated develop with main history included. Use [release process](release-process.md). A published release is distinct from a development GO. Forward-integrate main documentation/security changes into develop, never direct-push main or move published tags.

## Current baseline and transition

- Main `7515a14`: v0.5.15 signed alpha lineage, unchanged application baseline. Official tag `v0.5.15` at `3f6028f`. Preserve the existing signing environment and official tags.
- Develop `9cd7a60`: v0.6.4 code 48, [Android CI](https://github.com/onassau/StreamCore/actions/runs/50592927165) and [integration](https://github.com/onassau/StreamCore/actions/runs/50592927174) green; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50592927165/artifacts/17352717673). No physical UAT. This is a technical checkpoint, not a release or authorization of v0.6.5.
- Retain the current fix branch until this transition is reviewed, plus the latest signed release branch, main and develop. No new feature started.

## Branch and tag protection

[Proposed rulesets](governance/rulesets/README.md) are ready for owner/admin application. Existing repository rules and protected signing are not modified by this document. The owner-only project uses required PRs, no mandatory second reviewer (0), resolved review threads, exact required status checks and no bypass actors on integration/release lines. Owner GO is recorded separately, not simulated as a review. If a second maintainer is added, consider one independent approval. No force pushes, ref rewrites or deletion of protected integration heads. Keep archive and release tags immutable. Do not alter signing secrets, environment reviewer requirements or visibility.

## Archive plan · 20 December 2026

[Exact machine-readable inventory](governance/archive-plan.json): 38 inactive heads proposed, 12 tips not reachable from the verified develop checkpoint. The original source SHA is retained for each, even if its implementation or documentation was merged elsewhere. Current fix, main, develop and latest release are explicitly excluded.

The [manual archive workflow](../.github/workflows/archive-branches.yml) has three modes: plan (read-only), tag (create and verify immutable checkpoint tags), retire (separate reviewed cleanup). It uses the repository-scoped GitHub Actions token rather than a personal token; historical push workflows are not recursively launched by token-created refs. No signing, release publication, forced branch rewrites or tag overwrite. It refuses moving heads, mismatching tags or open PRs, and only retires a branch after all archive tags have been verified and a deletion-only lease guards its exact remote SHA. Existing rulesets may block deletion; do not bypass them. Run on main only after governance PR and required checks are green. Review plan and tag results before retire.

**Pending execution:** the archive manifest is a proposal, not proof of tags/deletions. Use run evidence and remote refs to update status. Branch URLs may cease to work once retired; SHA links, official release links and archive tag URLs remain. CI artifacts may expire separately.

| Historical head | Exact checkpoint | Reachability from develop |
| --- | --- | --- |
| `chore/devsecops-foundation` | [a3f68c9fe](https://github.com/onassau/StreamCore/commit/a3f68c9fed8d1fd1b79e597c5e54b7d2a7aa0c75) | Separate tip — preserve |
| `chore/personal-library-roadmap` | [10f680e18](https://github.com/onassau/StreamCore/commit/10f680e18908cfedf2867d6f89bd658265eeeba7) | Ancestor |
| `chore/readme-feature-tour` | [054a46c81](https://github.com/onassau/StreamCore/commit/054a46c81a2ae999fd3cfa76af8b7756a09eed03) | Ancestor |
| `chore/v064-core-foundation` | [1fe31a127](https://github.com/onassau/StreamCore/commit/1fe31a12700fc97e7ffd47dac05e0efbefa105ef) | Ancestor |
| `chore/v0512-main-consolidation` | [352d3cbef](https://github.com/onassau/StreamCore/commit/352d3cbef4f551b8606f82d34e211f04ba806710) | Ancestor |
| `chore/v0515-release-documentation` | [29a05dc72](https://github.com/onassau/StreamCore/commit/29a05dc72e9cf7f686768ad445306965a992199d) | Ancestor |
| `experiment/clean-media-titles` | [5e7245452](https://github.com/onassau/StreamCore/commit/5e72454520605b10348b060ea8ac66816b783cdd) | Ancestor |
| `feature/advanced-player-v03` | [689fbc9a4](https://github.com/onassau/StreamCore/commit/689fbc9a49c702162d1e638acd33b30fabc5b67d) | Separate tip — preserve |
| `feature/async-catalog-v02` | [1b8246968](https://github.com/onassau/StreamCore/commit/1b8246968deb5fcdd8896feb880d918792b779d7) | Separate tip — preserve |
| `feature/catalog-management-v04-final` | [a89476994](https://github.com/onassau/StreamCore/commit/a894769946c062b5e2263c4758277c680ce85fde) | Separate tip — preserve |
| `feature/catalog-management-v04` | [df932eb65](https://github.com/onassau/StreamCore/commit/df932eb6549a54508c7b5460c3d002e8f8cede43) | Separate tip — preserve |
| `feature/companion-acceptance` | [d37ce25b0](https://github.com/onassau/StreamCore/commit/d37ce25b0472f61fcd3e23bfa0449bbd72fc28bf) | Ancestor |
| `feature/metadata-v05` | [efd126fd5](https://github.com/onassau/StreamCore/commit/efd126fd58b68b793bcd19167c97f84d02c93280) | Ancestor |
| `feature/metadata-v051` | [567407d66](https://github.com/onassau/StreamCore/commit/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626) | Ancestor |
| `feature/metadata-v052` | [2548904cd](https://github.com/onassau/StreamCore/commit/2548904cd9e13f3c12a31e671212862c433a62e7) | Ancestor |
| `feature/metadata-v053` | [2c3988ad6](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5) | Ancestor |
| `feature/metadata-v054` | [78f2aa05f](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619) | Ancestor |
| `feature/metadata-v055` | [f047f071f](https://github.com/onassau/StreamCore/commit/f047f071fa3f3dc2998543d74709d424179283a1) | Ancestor |
| `feature/v055-metadata` | [25ca7b3d6](https://github.com/onassau/StreamCore/commit/25ca7b3d64954f048efc5829d463b9910f56c986) | Separate tip — preserve |
| `feature/v056-progressive-identity` | [04cbab0d6](https://github.com/onassau/StreamCore/commit/04cbab0d690e6f2033773244029dd0e108536aab) | Separate tip — preserve |
| `feature/v057-grouped-catalog` | [b770390a7](https://github.com/onassau/StreamCore/commit/b770390a7cb49f73d99ae21a912e8ebfbf7b5543) | Separate tip — preserve |
| `feature/v058-tv-navigation` | [a5da1088f](https://github.com/onassau/StreamCore/commit/a5da1088f4133eed5d261ebdaa0b0c648f5464b4) | Ancestor |
| `feature/v059-resource-management` | [d11bdf1dd](https://github.com/onassau/StreamCore/commit/d11bdf1dd7da2f9131bb5c1046aaef3768da7e20) | Ancestor |
| `feature/v060-playback-continuity` | [8f0b7c704](https://github.com/onassau/StreamCore/commit/8f0b7c70427be01209dcd12f0d204ff1d252af46) | Ancestor |
| `feature/v061-seamless-failover` | [f48274353](https://github.com/onassau/StreamCore/commit/f48274353800f6a17b0ae06e1a20b25f56ad33e9) | Ancestor |
| `feature/v062-watch-state-history` | [6b196dac6](https://github.com/onassau/StreamCore/commit/6b196dac6db98f8542ba83729230928a6d05dff9) | Ancestor |
| `feature/v063-series-intelligence` | [1dd6a4a6d](https://github.com/onassau/StreamCore/commit/1dd6a4a6de23b6b759a7ed05bd2de0f97af845c2) | Ancestor |
| `feature/v064-my-library` | [11ce1ccbb](https://github.com/onassau/StreamCore/commit/11ce1ccbb9e26c2c993eab0bf363d6eef8904f6e) | Separate tip — preserve |
| `feature/v0510-integration-acceptance` | [644d7c8c6](https://github.com/onassau/StreamCore/commit/644d7c8c6e63501e1b79c992c80050e1f2e26417) | Ancestor |
| `feature/v0511-seamless-catalog` | [e2d1de210](https://github.com/onassau/StreamCore/commit/e2d1de210f79d7b231c362a0d2190513f8648f28) | Ancestor |
| `feature/v0512-catalog-continuity` | [4459e5f86](https://github.com/onassau/StreamCore/commit/4459e5f86562c4db8c800fd5bef5d45aa410206e) | Ancestor |
| `feature/v0513-smart-playback` | [657bdad21](https://github.com/onassau/StreamCore/commit/657bdad213e65160fb9e6deccdc8449236e98da4) | Ancestor |
| `feature/v0514-catalogus-tweaks` | [b6f390d12](https://github.com/onassau/StreamCore/commit/b6f390d122c3b87ea0b39eb812b8fcf0b5a7f921) | Ancestor |
| `feature/v0515-automatic-poster-matching` | [a36fbf21c](https://github.com/onassau/StreamCore/commit/a36fbf21c8f1e4968adca01bae68167327cf727f) | Ancestor |
| `fix/ci-branch-push` | [afb3f90cc](https://github.com/onassau/StreamCore/commit/afb3f90cc750329bde8c8b63918a371f300491ea) | Ancestor |
| `release/v0.4.3` | [3e57443f2](https://github.com/onassau/StreamCore/commit/3e57443f208ea8c951d7bfad04c82606adc006e6) | Separate tip — preserve |
| `release/v0.4.4` | [075735d66](https://github.com/onassau/StreamCore/commit/075735d661fabcc9e50842481833f6901ae857b4) | Separate tip — preserve |
| `release/v0.5.12` | [2b2555e6e](https://github.com/onassau/StreamCore/commit/2b2555e6ecaadbe18acdac954531b7654e7447e8) | Separate tip — preserve |

## Pre-integration inventory · 24 refs

These are pinned source snapshots. A row is neither a new tag nor evidence that a branch has been deleted. “Separate” means the exact tip is outside both integration parents. Retain that commit even when the underlying app changes were already incorporated. The legacy `feature/metadata-v055` contains later work through v0.5.8. The canonical v0.5.5 snapshot is `feature/v055-metadata`.

| Ref at snapshot | Core | Code | Exact checkpoint | Reachable from |
| --- | --- | ---: | --- | --- |
| [chore/devsecops-foundation](https://github.com/onassau/StreamCore/tree/a3f68c9fed8d1fd1b79e597c5e54b7d2a7aa0c75) | 0.1.0-alpha | 1 | [a3f68c9fed](https://github.com/onassau/StreamCore/commit/a3f68c9fed8d1fd1b79e597c5e54b7d2a7aa0c75) | Separate |
| [experiment/clean-media-titles](https://github.com/onassau/StreamCore/tree/5e72454520605b10348b060ea8ac66816b783cdd) | 0.5.5.3-titleexp.1 | 24 | [5e72454520](https://github.com/onassau/StreamCore/commit/5e72454520605b10348b060ea8ac66816b783cdd) | development |
| [feature/advanced-player-v03](https://github.com/onassau/StreamCore/tree/689fbc9a49c702162d1e638acd33b30fabc5b67d) | 0.3.2-alpha | 7 | [689fbc9a49](https://github.com/onassau/StreamCore/commit/689fbc9a49c702162d1e638acd33b30fabc5b67d) | Separate |
| [feature/async-catalog-v02](https://github.com/onassau/StreamCore/tree/1b8246968deb5fcdd8896feb880d918792b779d7) | 0.2.1-alpha | 4 | [1b8246968d](https://github.com/onassau/StreamCore/commit/1b8246968deb5fcdd8896feb880d918792b779d7) | Separate |
| [feature/catalog-management-v04](https://github.com/onassau/StreamCore/tree/df932eb6549a54508c7b5460c3d002e8f8cede43) | 0.4.0-alpha | 6 | [df932eb654](https://github.com/onassau/StreamCore/commit/df932eb6549a54508c7b5460c3d002e8f8cede43) | Separate |
| [feature/catalog-management-v04-final](https://github.com/onassau/StreamCore/tree/a894769946c062b5e2263c4758277c680ce85fde) | 0.4.3-alpha | 12 | [a894769946](https://github.com/onassau/StreamCore/commit/a894769946c062b5e2263c4758277c680ce85fde) | Separate |
| [feature/companion-acceptance](https://github.com/onassau/StreamCore/tree/d37ce25b0472f61fcd3e23bfa0449bbd72fc28bf) | 0.5.4-alpha | 20 | [d37ce25b04](https://github.com/onassau/StreamCore/commit/d37ce25b0472f61fcd3e23bfa0449bbd72fc28bf) | development |
| [feature/metadata-v05](https://github.com/onassau/StreamCore/tree/efd126fd58b68b793bcd19167c97f84d02c93280) | 0.5.0-alpha.2 | 16 | [efd126fd58](https://github.com/onassau/StreamCore/commit/efd126fd58b68b793bcd19167c97f84d02c93280) | development |
| [feature/metadata-v051](https://github.com/onassau/StreamCore/tree/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626) | 0.5.1-alpha | 17 | [567407d660](https://github.com/onassau/StreamCore/commit/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626) | development |
| [feature/metadata-v052](https://github.com/onassau/StreamCore/tree/2548904cd9e13f3c12a31e671212862c433a62e7) | 0.5.2-alpha | 18 | [2548904cd9](https://github.com/onassau/StreamCore/commit/2548904cd9e13f3c12a31e671212862c433a62e7) | development |
| [feature/metadata-v053](https://github.com/onassau/StreamCore/tree/2c3988ad6767cacf012a03d840905439ce2100a5) | 0.5.3-alpha | 19 | [2c3988ad67](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5) | development |
| [feature/metadata-v054](https://github.com/onassau/StreamCore/tree/78f2aa05f3a588d23662e1401d731b669b9d4619) | 0.5.4-alpha | 20 | [78f2aa05f3](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619) | development |
| [feature/metadata-v055](https://github.com/onassau/StreamCore/tree/f047f071fa3f3dc2998543d74709d424179283a1) | 0.5.8 | 29 | [f047f071fa](https://github.com/onassau/StreamCore/commit/f047f071fa3f3dc2998543d74709d424179283a1) | development |
| [feature/v0510-integration-acceptance](https://github.com/onassau/StreamCore/tree/644d7c8c6e63501e1b79c992c80050e1f2e26417) | 0.5.10 | 31 | [644d7c8c6e](https://github.com/onassau/StreamCore/commit/644d7c8c6e63501e1b79c992c80050e1f2e26417) | development |
| [feature/v0511-seamless-catalog](https://github.com/onassau/StreamCore/tree/e2d1de210f79d7b231c362a0d2190513f8648f28) | 0.5.11 | 32 | [e2d1de210f](https://github.com/onassau/StreamCore/commit/e2d1de210f79d7b231c362a0d2190513f8648f28) | development |
| [feature/v0512-catalog-continuity](https://github.com/onassau/StreamCore/tree/4459e5f86562c4db8c800fd5bef5d45aa410206e) | 0.5.12 | 33 | [4459e5f865](https://github.com/onassau/StreamCore/commit/4459e5f86562c4db8c800fd5bef5d45aa410206e) | development |
| [feature/v055-metadata](https://github.com/onassau/StreamCore/tree/25ca7b3d64954f048efc5829d463b9910f56c986) | 0.5.5.4.1-alpha | 26 | [25ca7b3d64](https://github.com/onassau/StreamCore/commit/25ca7b3d64954f048efc5829d463b9910f56c986) | Separate |
| [feature/v056-progressive-identity](https://github.com/onassau/StreamCore/tree/04cbab0d690e6f2033773244029dd0e108536aab) | 0.5.6 | 27 | [04cbab0d69](https://github.com/onassau/StreamCore/commit/04cbab0d690e6f2033773244029dd0e108536aab) | Separate |
| [feature/v057-grouped-catalog](https://github.com/onassau/StreamCore/tree/b770390a7cb49f73d99ae21a912e8ebfbf7b5543) | 0.5.7 | 28 | [b770390a7c](https://github.com/onassau/StreamCore/commit/b770390a7cb49f73d99ae21a912e8ebfbf7b5543) | Separate |
| [feature/v058-tv-navigation](https://github.com/onassau/StreamCore/tree/a5da1088f4133eed5d261ebdaa0b0c648f5464b4) | 0.5.8 | 29 | [a5da1088f4](https://github.com/onassau/StreamCore/commit/a5da1088f4133eed5d261ebdaa0b0c648f5464b4) | development |
| [feature/v059-resource-management](https://github.com/onassau/StreamCore/tree/d11bdf1dd7da2f9131bb5c1046aaef3768da7e20) | 0.5.9 | 30 | [d11bdf1dd7](https://github.com/onassau/StreamCore/commit/d11bdf1dd7da2f9131bb5c1046aaef3768da7e20) | development |
| [main](https://github.com/onassau/StreamCore/tree/e02edfaee4fb4014e72fd1538cb28139fb43fe56) | 0.1.1-alpha | 2 | [e02edfaee4](https://github.com/onassau/StreamCore/commit/e02edfaee4fb4014e72fd1538cb28139fb43fe56) | main |
| [release/v0.4.3](https://github.com/onassau/StreamCore/tree/3e57443f208ea8c951d7bfad04c82606adc006e6) | 0.4.3 | 13 | [3e57443f20](https://github.com/onassau/StreamCore/commit/3e57443f208ea8c951d7bfad04c82606adc006e6) | Separate |
| [release/v0.4.4](https://github.com/onassau/StreamCore/tree/075735d661fabcc9e50842481833f6901ae857b4) | 0.4.4 | 14 | [075735d661](https://github.com/onassau/StreamCore/commit/075735d661fabcc9e50842481833f6901ae857b4) | Separate |



See [versioning](development/versioning.md), [CI policy](development/ci-policy.md), and [release policy](release-process.md).

## Simplified operating model — 23 December 2026

Owner approved auto-merge (enabled on Core and Companion), one branch for an increment and its fixes, one authorization per work package. Existing required checks, immutable tags, no force push and protected signing remain. No automatic publication. Only enable per-PR auto-merge for reviewed owner-authorized changes. Historical processes above remain evidence where applicable.
