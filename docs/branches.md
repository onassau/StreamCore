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
| [feature/metadata-v05](https://github.com/onassau/StreamCore/tree/feature/metadata-v05) | 0.5.0-alpha.2 | 16 | Integration passed; CI repair pending | [e5adfa1](https://github.com/onassau/StreamCore/commit/e5adfa1) (previous alpha) | [efd126f](https://github.com/onassau/StreamCore/commit/efd126f) (repair) |
| [feature/metadata-v051](https://github.com/onassau/StreamCore/tree/feature/metadata-v051) | 0.5.1-alpha | 17 | Initial integration passed; lint repair pending | — | [567407d](https://github.com/onassau/StreamCore/commit/567407d) (repair) |
| [feature/metadata-v052](https://github.com/onassau/StreamCore/tree/feature/metadata-v052) | 0.5.2-alpha | 18 | Isolated detail pages, CI pending | — | [c0c3350](https://github.com/onassau/StreamCore/commit/c0c3350) |

The documentation-only commits do not change app source or the verified APKs. They may trigger fresh CI runs; existing evidence always points at the exact original tested source. Older versions can have lower versionCode values and incompatible schemas; do not install them over a newer version.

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
