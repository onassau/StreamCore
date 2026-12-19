# Controlled Core release

![Release process from accepted feature to signed APK](diagrams/release-governance.svg)

## v0.5.12 · versionCode 33

[Owner acceptance](uat-v0512-2026-12-18.md) covers the original debug build. The tested application and companion trees are preserved. Documentation and CI changes require automation on the combined commit. They do not invalidate the nine functional checks. Any application change requires reassessing the affected tests.

1. Integrate the accepted source and main history by PR. Verify both required jobs and inspect changes to workflows. No force pushes, moving release tags or bypassing tests. Preserve [historical refs](branches.md).
2. Cut `release/v0.5.12` from accepted main. Check the Gradle version and [release notes](releases/v0.5.12.md). Require both [Android CI](https://github.com/onassau/StreamCore/actions/workflows/android.yml) and [catalog integration](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml) to pass as **push** runs for that branch and SHA. A previous branch's run or docs-only pass is insufficient.
3. Review [security evidence](pre-publication-security.md), branch and tag protection, the release inventory, notices, vulnerability and branding rights, and [protected signing](signing.md). The optional companion has an independent approval path. No store submission is included.
4. Only after these checks, run [Signed release APK](https://github.com/onassau/StreamCore/actions/workflows/release.yml) on `release/v0.5.12` with `publish_release` enabled. Review the exact ref and SHA again in the protected environment. This dispatch can publish a public release. Ordinary CI never publishes it.
5. The workflow tests and builds an optimized unsigned Core APK, scans it and signs separately. It checks the pinned certificate and cleans up temporary key material. The API 29 emulator installs the verified v0.4.3 baseline and runs an in-place update with the same signer, package and UID, higher versionCode and successful launch. A missing v0.4.3 baseline blocks v0.5.12. Scans precede upload and publication. Only the final publish job has repository write access.
6. Verify tag, source SHA, public certificate, APK and checksum. Update current README, release links and changelog through a PR. Verify signed device data retention in [#1](https://github.com/onassau/StreamCore/issues/1). Keep the previous signed release available. A corrective release requires a higher code. Never mutate the published tag.

## v0.5.15 · versionCode 39

Owner confirmed protected signing environment, original certificate and secrets, exact release branch policy and administrator bypass disabled. Core alpha release preparation is authorized; the code 39 correction supersedes code 38 following device feedback. Follow the same controlled steps above using `release/v0.5.15` and [release notes](releases/v0.5.15.md). Verify the actual latest published baseline; no companion publishing. Exact merge/release CI and owner review remain required.
