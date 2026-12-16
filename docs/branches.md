# StreamCore — Branch documentation and verification index

Updated 15 December 2026. `main` is the project-wide product and roadmap portal, with an intentionally older application baseline. The official released source is the immutable v0.4.3 tag. All other branches have version-specific documentation.

| Branch | App version | versionCode | Status | Tested source | Documentation update |
| --- | --- | ---: | --- | --- | --- |
| [chore/devsecops-foundation](https://github.com/onassau/StreamCore/tree/chore/devsecops-foundation) | 0.1.0-alpha | 1 | Initial engineering baseline; CI only | [c7b4fed](https://github.com/onassau/StreamCore/commit/c7b4fed) | [a3f68c9](https://github.com/onassau/StreamCore/commit/a3f68c9) |
| [feature/async-catalog-v02](https://github.com/onassau/StreamCore/tree/feature/async-catalog-v02) | 0.2.1-alpha | 4 | Historical preview, both gates passed | [8052d69](https://github.com/onassau/StreamCore/commit/8052d69) | [1b82469](https://github.com/onassau/StreamCore/commit/1b82469) |
| [feature/advanced-player-v03](https://github.com/onassau/StreamCore/tree/feature/advanced-player-v03) | 0.3.2-alpha | 7 | Historical preview, both gates passed | [f02884b](https://github.com/onassau/StreamCore/commit/f02884b) | [689fbc9](https://github.com/onassau/StreamCore/commit/689fbc9) |
| [feature/catalog-management-v04](https://github.com/onassau/StreamCore/tree/feature/catalog-management-v04) | 0.4.0-alpha | 6 | Superseded early experiment; not final catalog management | [8b3a1dd](https://github.com/onassau/StreamCore/commit/8b3a1dd) | [df932eb](https://github.com/onassau/StreamCore/commit/df932eb) |
| [feature/catalog-management-v04-final](https://github.com/onassau/StreamCore/tree/feature/catalog-management-v04-final) | 0.4.3-alpha | 12 | Historical verified preview | [f8120d5](https://github.com/onassau/StreamCore/commit/f8120d5) | [a894769](https://github.com/onassau/StreamCore/commit/a894769) |
| [release/v0.4.3](https://github.com/onassau/StreamCore/tree/release/v0.4.3) | 0.4.3 | 13 | Official signed release; tag unchanged | [6a2ae24](https://github.com/onassau/StreamCore/commit/6a2ae24) | [3e57443](https://github.com/onassau/StreamCore/commit/3e57443) |
| [release/v0.4.4](https://github.com/onassau/StreamCore/tree/release/v0.4.4) | 0.4.4 | 14 | CI verified, owner accepted 2026-12-15; no signed release | [4f17592](https://github.com/onassau/StreamCore/commit/4f17592) | [5799a46](https://github.com/onassau/StreamCore/commit/5799a46) |
| [feature/metadata-v05](https://github.com/onassau/StreamCore/tree/feature/metadata-v05) | 0.5.0-alpha.2 | 16 | Both workflows passed; unsigned debug preview | [efd126f](https://github.com/onassau/StreamCore/commit/efd126fd58b68b793bcd19167c97f84d02c93280) | Frozen verified source |
| [feature/metadata-v051](https://github.com/onassau/StreamCore/tree/feature/metadata-v051) | 0.5.1-alpha | 17 | Both workflows passed; unsigned debug preview | [567407d](https://github.com/onassau/StreamCore/commit/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626) | Frozen verified source |
| [feature/metadata-v052](https://github.com/onassau/StreamCore/tree/feature/metadata-v052) | 0.5.2-alpha | 18 | Both workflows passed; unsigned debug preview | [c0c3350](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c) | [00b8221](https://github.com/onassau/StreamCore/commit/00b8221d3b83eed33e46b2df7e57281b8088b6e1) (merge + CI adoption passed) |
| [feature/metadata-v053](https://github.com/onassau/StreamCore/tree/feature/metadata-v053) | 0.5.3-alpha | 19 | Both workflows passed; unsigned debug preview | [2c3988a](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5) | Frozen verified source |
| [feature/metadata-v054](https://github.com/onassau/StreamCore/tree/feature/metadata-v054) | 0.5.4-alpha | 20 | Both workflows passed; unsigned debug preview | [78f2aa0](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619) | Frozen verified source |
| [feature/companion-acceptance](https://github.com/onassau/StreamCore/tree/feature/companion-acceptance) | Core 0.5.4-alpha / companion 0.1.1-alpha | 20 / 2 | Companion acceptance build pending | [78f2aa0](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619) (Core) | [d37ce25](https://github.com/onassau/StreamCore/commit/d37ce25b0472f61fcd3e23bfa0449bbd72fc28bf) |

The documentation-only commits do not change app source or the verified APKs. Under the new policy documentation-only changes on the active development branch avoid Android builds; historical branches keep their original workflow. existing evidence always points at the exact original tested source. Older versions can have lower versionCode values and incompatible schemas; do not install them over a newer version.

## Publication checklist for every branch

- Read versionName/versionCode from app/build.gradle.kts and inspect actual implementation.
- README: current branch version, status, features actually present, known limits, one verified branch download, branch-specific build/integration/version badges.
- CHANGELOG: preserve history through this milestone, distinguish debug previews and signed releases, link exact non-expired artifacts; no historical download list in README.
- Project snapshot: branch-specific scope, tested SHA, CI evidence, explicit physical UAT status, next milestone; global roadmap belongs on main.
- Preserve historical architecture/acceptance documents with clear scope. Never silently rewrite earlier evidence.
- Signed release: update docs without moving the published tag; keep signed asset identity and source commit pinned. Release publication needs reviewed exact-source gates and owner authorization.
- No green badge or download link without verified evidence. Do not inherit stale version links from the parent branch.
- Do not merge functional changes to main merely to synchronize documentation.

Future versions should satisfy this checklist before publication. This is a documented procedure, not yet an automated enforcement rule.

| [feature/metadata-v055](https://github.com/onassau/StreamCore/tree/feature/metadata-v055) | 0.5.7 / companion 0.1.3-alpha | 28 / 4 | Grouped catalog CI passed; physical UAT pending | [24d5ad1](https://github.com/onassau/StreamCore/commit/24d5ad1dc9f17b0d7398d76c33eff56cda18decd) | [27aa496](https://github.com/onassau/StreamCore/commit/27aa4964943c3d1d5058203931c0aa448df562f4) |

| [experiment/clean-media-titles](https://github.com/onassau/StreamCore/tree/experiment/clean-media-titles) | 0.5.5.3-titleexp.1 | 24 | Owner accepted 7/8; TV/EPG open; integrated in 7b817c2 | 0395b0b (parent) | [5e72454](https://github.com/onassau/StreamCore/commit/5e72454520605b10348b060ea8ac66816b783cdd) |


New development versions follow the [versioning policy](versioning.md): sequential three-component patch increments during 0.x; next targets 0.5.6–0.5.9. Historical branch and artifact names remain unchanged.


Core 0.5.6, versionCode 27, exact revision [24d5ad1](https://github.com/onassau/StreamCore/commit/24d5ad1dc9f17b0d7398d76c33eff56cda18decd): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49670747200) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49670747198) passed. [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335); [test and lint reports](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941497124). Physical acceptance remains pending; screenshots alone do not identify installed build. No signed release authorized.


Core 0.5.7 / VersionCode 28, commit [27aa496](https://github.com/onassau/StreamCore/commit/27aa4964943c3d1d5058203931c0aa448df562f4): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49677454396) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49677454346) passed. [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909). Physical UAT and import throughput investigation remain open; no signed release authorized.
