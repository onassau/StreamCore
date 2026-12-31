# Controlled Core release

![Release process from accepted feature to signed APK](diagrams/release-governance.svg)

## The four apps together — 29 December 2026

The [Ecosystem Integration Gate](ecosystem-gate.md) has to be green for the exact release commit. It tests the versions of all four apps that would be published at that moment. The signing workflow checks this, and stops when an add-on has moved on since. Publish the add-ons first and StreamCore last, so that the last gate runs on what people really get.

## Current branch flow — 20 December 2026

The [new branch policy](branches.md) keeps `main` on the published lineage. Integrate accepted feature increments via PR on `develop`, including current main governance/history, then cut `release/vX.Y.Z` from reviewed develop. Run the existing full exact push CI, owner signoff, protected signing, upgrade and publication checks. After publication integrate the signed source into main by PR and validate that the official tag remains the signed source. Forward-integrate main governance changes into develop. The signing environment and publication workflow are unchanged. Historical procedures below retain their original ordering for those releases.

## v0.5.12 · versionCode 33

[Owner acceptance](history/uat-v0512-2026-12-18.md) covers the original debug build. The tested application and companion trees are preserved. Documentation and CI changes require automation on the combined commit. They do not invalidate the nine functional checks. Any application change requires reassessing the affected tests.

1. Integrate the accepted source and main history by PR. Verify both required jobs and inspect changes to workflows. No force pushes, moving release tags or bypassing tests. Preserve [historical refs](branches.md).
2. Cut `release/v0.5.12` from accepted main. Check the Gradle version and [release notes](releases/v0.5.12.md). Require both [Android CI](https://github.com/onassau/StreamCore/actions/workflows/android.yml) and [catalog integration](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml) to pass as **push** runs for that branch and SHA. A previous branch's run or docs-only pass is insufficient.
3. Review [security evidence](history/pre-publication-security.md), branch and tag protection, the release inventory, notices, vulnerability and branding rights, and [protected signing](development/signing.md). The optional companion has an independent approval path. No store submission is included.
4. Only after these checks, run [Signed release APK](https://github.com/onassau/StreamCore/actions/workflows/release.yml) on `release/v0.5.12` with `publish_release` enabled. Review the exact ref and SHA again in the protected environment. This dispatch can publish a public release. Ordinary CI never publishes it.
5. The workflow tests and builds an optimized unsigned Core APK, scans it and signs separately. It checks the pinned certificate and cleans up temporary key material. The API 29 emulator installs the verified v0.4.3 baseline and runs an in-place update with the same signer, package and UID, higher versionCode and successful launch. A missing v0.4.3 baseline blocks v0.5.12. Scans precede upload and publication. Only the final publish job has repository write access.
6. Verify tag, source SHA, public certificate, APK and checksum. Update current README, release links and changelog through a PR. Verify signed device data retention in [#1](https://github.com/onassau/StreamCore/issues/1). Keep the previous signed release available. A corrective release requires a higher code. Never mutate the published tag.

## v0.5.15 · versionCode 39

Published 19 December 2026. The owner confirmed the protected environment and approved signing; [release workflow #2](https://github.com/onassau/StreamCore/actions/runs/50534562633) completed build, signing, upgrade from v0.4.3 and publication. [Exact evidence and assets](releases/v0.5.15.md). Subsequent docs-only branch changes do not modify the signed source tag or APK. Full code 39 physical acceptance remains open. No companion publication.

## Owner-directed simplification — 23 December 2026

The goal is one release operation plus protected signing approval. Until a safe single-dispatch replacement is verified, automation handles existing branch preparation/PR steps under scoped owner release authorization; the owner retains signing approval. Do not widen signing-environment access, skip exact CI, or remove upgrade/certificate/artifact checks. Auto-merge for authorized PRs does not imply publication.
