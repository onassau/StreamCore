# Risk-based CI/CD

[Handbook](../README.md)

Owner-approved 15 December 2026. Active development branch feature/metadata-v052 is the adoption point; historical branches and tags remain frozen. Historical adoption record; current active pipeline includes mandatory continuous security gates. No signing/publication occurs on ordinary CI.

## Pipeline overview

![Risk-based pipeline: applicable parallel checks and official release gates](../diagrams/ci-pipeline.svg)

## Change impact matrix

![Core, emulator integration, companion and release validation by change category](../diagrams/ci-quality-gates.svg)

| Change impact | Core debug / lint / unit / neutrality | Emulator integration | Independent companion | Optimized unsigned Core |
| --- | --- | --- | --- | --- |
| Ordinary Core source / resource / tests | Required | Required | No | No |
| Metadata IPC/contract/cache/visual boundary | Required | Required | Required | No |
| Add-on implementation alone | No | Required | Required | No |
| Store listing | Required | No | No | No |
| Docs/README/changelog only | No | No | No | No |
| Gradle, manifest, native code, security XML, R8, CI/tooling, unknown path | Required | Required | Required | Required |
| Release branch/tag, new branch, manual dispatch, unavailable diff | Required | Required | Required | Required |

The shared Python classifier compares actual Git snapshots (push before versus checked-out HEAD; PR base versus tested merge HEAD). Full fetch, no rename detection (both paths checked), exact commit validation, conservative fallback. It runs embedded policy fixtures in both workflows. The exact classifier blob 101876f56c9b4b7801fb7ad5b30c33dd5c6e03ea passed its fixtures locally plus real temporary Git repository tests for docs-only push, release, manual dispatch, new branch, multi-commit Core push and PR.

Android CI keeps debug build/unit/lint, compiled device tests, source/listing/dependency/APK neutrality, and debug artifact on applicable Core changes. Optimized release tests/lint/R8/neutrality, non-debug/package/size checks and unsigned artifact remain mandatory for high-risk changes. Independent companion jobs run concurrently with Core when required, enumerate standalone Gradle projects, compile/test/lint with synthetic responses only. Emulator integration remains in its existing workflow, with no removal of device tests or 100k catalog regression. The [Ecosystem Integration Gate](../ecosystem-gate.md) runs the current versions of all four apps together, after every merge to develop and before a release.

Each workflow has an always-evaluated required-gates job that fails if a required upstream job does not succeed or the classifier fails. A deliberately skipped non-applicable job is not a test pass. Documentation-only successful orchestration does not establish a newly tested APK; keep last verified source and artifact evidence. Do not treat successful orchestration after docs-only pushes as curing earlier failed source builds. Release branches always force full validation even for documentation changes, preserving same-commit release evidence. Manual Run workflow forces full verification. Release signing, certificate pinning, checksum, previous signed upgrade smoke, and owner-approved publishing are unchanged. No branch protection rules were modified; if enabled later, use the stable required-gates job names.

A workflow change itself is high-risk and must pass all checks in the initial adoption run. Routine subsequent Core commits can omit optimized release and companion checks where irrelevant. Version changes in app/build.gradle.kts intentionally force full verification (milestone boundaries). Measure runner minutes and wall-clock over subsequent commits; no measured saving yet.

## Continuous secret and artifact security — 18 December 2026

See [continuous security gates](../continuous-security.md) for per-revision Gitleaks, provider-specific detection, pre-upload artifact gates, signing isolation and the bounded scheduled log audit. Source scanning runs even on docs-only changes, without introducing Android builds for those changes. The established quality gates and change-impact classification remain intact; no version bump or release authorization. Original source run [#150](https://github.com/onassau/StreamCore/actions/runs/50326340195) validated the scanner on GitHub runners.

## Current accepted baseline and security gates

[Continuous security](../continuous-security.md) adds fail-closed source/history scans on every ordinary Android CI run (including docs-only) and exact artifact scans before any upload, plus protected signing and daily incremental log audits. [Release workflow](../release-process.md) is isolated from ordinary builds. [v0.5.12 owner UAT](../history/uat-v0512-2026-12-18.md) passed. Use stable required names `Android CI required gates` and `Catalog integration required gate`; repository rulesets are owner-managed and must be verified before signing/publication. Never bypass them.

## Debug artifact naming

Core debug CI names the downloadable GitHub Actions ZIP `StreamCore-v<versionName>-b<versionCode>-debug-apk.zip` and the contained file `StreamCore-v<versionName>-b<versionCode>-debug.apk`. Both values come from the built APK manifest, validated by `tools/apk-version.py`. The artifact name omits the ZIP extension in upload-artifact because GitHub adds it on download. Invalid or missing manifest version fields fail the build; the APK keeps its contents and gets the fixed [test signature](signing.md#test-builds). Signed releases and companion artifact conventions remain independent.

## Release evidence and public artifacts

Full optimized builds use the release runtime resolution graph to generate a component inventory in CycloneDX 1.5 JSON and a TSV of license declarations found in cached Maven POM files. Both files are scanned with the unsigned candidate. A REVIEW row requires investigation. The inventory includes platform selections and transitive libraries before shrinking. It does not cover build tools, prove actual APK inclusion, assess vulnerabilities or grant distribution rights.

Companion compilation, unit tests, lint, signature checks, emulator checks and pre-upload scans stay mandatory where applicable. The companion APK ZIP is restricted to private, non-PR runs. Public validation publishes test reports without a companion APK. Older retained artifacts have an independent review lifecycle. The archive-tag filter applies only to commits containing the filter. See [retiring branches](../branches.md).

## Branch protection and archive governance — 20 December 2026

See [branch strategy](../branches.md) and [proposed repository rulesets](../governance/rulesets/README.md). Both named aggregate gates are required on main, develop and release lines, with strict combined-tree PR validation and push CI on the integrated revision. The manual archive workflow is separate from build/release workflows, defaults to read-only plan, uses a scoped repository token only for confirmed archive phases and never signs or publishes. Historical archive ref events from this token do not launch historical push workflows. No effective repository setting is inferred from configuration files; verify in GitHub settings. No existing rule or security gate is weakened.

The API 29 emulator runs with a 96 MB app heap (`tools/emulator-heap.sh`). Its image sometimes started the app runtime before the heap size was set, and then gave every app 16 MB, less than any supported phone. The test with 24,000 titles then failed by chance. The size of that test did not change.
