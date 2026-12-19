# StreamCore branches and checkpoints

Use `main` for the latest accepted code. Start the next approved increment there. On 18 December 2026 the integration parents were [main e02edfa](https://github.com/onassau/StreamCore/commit/e02edfaee4fb4014e72fd1538cb28139fb43fe56) and [development 4459e5f](https://github.com/onassau/StreamCore/commit/4459e5f86562c4db8c800fd5bef5d45aa410206e). The latter documents [tested 9b4e7e3](https://github.com/onassau/StreamCore/commit/9b4e7e3ba0010b6e4685f50b79101232cd2ad99d). A branch tip may include later documentation. See [verified builds](../CHANGELOG.md) and [earlier CI evidence](https://github.com/onassau/StreamCore/blob/e02edfaee4fb4014e72fd1538cb28139fb43fe56/docs/branches.md).

| Ref | Purpose |
| --- | --- |
| `main` | Accepted baseline. Integrate with a PR, green required checks and owner acceptance. |
| `feature/v000-topic` | One version per branch. Latest signed increment is v0.5.15; see [release evidence](releases/v0.5.15.md). Personal Library is on hold. |
| `fix/*`, `chore/*`, `experiment/*` | Repairs, technical work and isolated trials. Keep pre-acceptance repairs on the same feature branch. |
| `release/vX.Y.Z` | Reviewed candidate from accepted main. Verify both full push runs on its exact tip before signing. |
| `archive/*` tags | Historical checkpoints only. Verify each object ID before retiring a matching inactive head. |
| `vX.Y.Z` tags | Official immutable distribution. [v0.4.3](https://github.com/onassau/StreamCore/releases/tag/v0.4.3) points to [6a2ae24](https://github.com/onassau/StreamCore/commit/6a2ae24d95683ef5d258b6c39404cae3f85fc6a0), not the later documentation tip. |

The immutable `v0.5.15` tag points to [3f6028f](https://github.com/onassau/StreamCore/commit/3f6028f3b53d7174486d2f2d27ec28e17c8ae973); main and release received that source before documentation updates.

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

## Retiring branches safely

Aim for two to four active branches. Keep main, the current development branch, a release branch when needed and an exceptional repair branch. Review open PRs and compare the current SHA with this table. For each frozen head, plan `archive/<original-branch-name>` at the exact recorded commit, confirm the remote tag object and preserve historical CI and artifact links. Never overwrite an existing checkpoint. Expiring CI artifacts are separate from source retention.

The maintained build workflows ignore `archive/**` tags. Old tags run the workflow files at the historical revision, which may have unrestricted push triggers or outdated signing steps. Check those revisions and Actions restrictions before creating tags. Avoid historical reruns and leave unverified or moved refs intact. Branch deletion requires a separate reviewed cleanup. See [versioning](versioning.md) and [release policy](release-process.md).
