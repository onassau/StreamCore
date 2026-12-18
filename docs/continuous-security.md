# Continuous security gates

Adoption 2026-12-18; CI validation pending. This change does not change application versions or acceptance status. Keep all existing tests and the risk-based quality matrix.

## On each push and pull request

Android CI's existing impact job runs the scanner's regression tests, validates a full (non-shallow) Git checkout and scans every commit reachable from the checked-out revision with Gitleaks and StreamCore-specific added-line URL detection. This covers intermediate commits in multi-commit pushes and PR histories, not just the final tree. Docs-only pushes still execute the lightweight source gate; applicable Android builds remain determined by the existing impact classifier. Historical refs remain frozen and are not newly claimed to be covered by the per-revision gate.

Gitleaks 8.30.1 is downloaded from its exact upstream release and verified against the pinned SHA-256 asset digest, then extracted without archive-controlled paths. The verified archive is reused within a runner job only; the engine's positive and negative controls run on every invocation. Use the upstream default rules explicitly, no repository Gitleaks ignore file or inline allow comments. Custom URL checks detect concrete credential query/userinfo, provider stream paths and private-network URLs. Narrow synthetic URL exceptions are explicit fixture values on reserved example.test hosts only; arbitrary test files and high-entropy tokens are not exempt. Fixture signals are not evidence of live credentials. The first executed v0.5.12 source gate found one credential-URL signal in commit `69bcc52`, a reserved-host artwork URL in `CatalogIntegrationTest.movieArtworkAlternativesRemainEncryptedAndBackwardCompatible`. It deliberately contains a synthetic token to prove artwork alternatives are encrypted. The exception matches only the exact HTTPS fixture bytes; changed hosts, paths, token values, extra query fields, or userinfo remain subject to the gate. Both signing workflow scanner digests are updated whenever the scanner changes. Gate exit 1 is a detection; exit 2 is an error/incomplete scan. No raw matched values, source lines, logs, or scanner stderr are published.

## Before every supported artifact upload

Scan the exact APK, reports, checksums and candidate directories being uploaded. The gate recursively inspects nested ZIPs/APKs, including printable ASCII/UTF-16LE strings in binaries, without extracting attacker-controlled filenames. Recognize sensitive private-key/keystore/database/playlist filenames. Gzip resources inside APKs (including the public suffix data in OkHttp 4.12.0) are decompressed within the same depth, member and expansion limits and scanned recursively, never ignored. Gzip magic is also recognized without an extension; corrupt or type-mismatched gzip fails closed. Corrupt, encrypted, unsupported archives or reached depth/size/member limits fail closed. Required APK absence fails; absent optional failure reports are permitted because there is no content to upload. Failure-report uploads still run after test errors, but only if their own scan succeeds. A scanner failure fails the existing job/required gate and prevents its upload; no test is weakened.

Signing jobs do not checkout repository code. After the signing-secret step has ended and temporary key material was cleaned up, the read-only runner fetches the scanner from the exact selected commit and checks its separately pinned content digest before execution. The signing environment, certificate pinning, checksum checks, same-commit release requirements and emulator installation/upgrade checks are unchanged. Re-scan signed candidates before upload and final publication. When changing the scanner, update its SHA-256 in both privileged signing workflows; never bypass the digest check. Historical workflows and unreviewed preview tags must not be re-run.

## Incremental log surveillance

The default-branch workflow `security-log-audit.yml` runs daily after public visibility, or by explicit manual dispatch on main. Unattended runs skip on a private repository; no budget is consumed by running log scans while private. Read-only access; no workflow-run trigger or execution of downloaded logs. A bounded batch checks up to 60 new completed log attempts, including reruns, with the same archive scanner. The historical starting baseline lists exactly 243 attempt IDs, reconciled against the owner-provided Termux transcript and GitHub inventory. Each subsequent successful run stores only attempt IDs and aggregate counts in a scanned checkpoint; unavailable/flagged/incomplete attempts fail the audit and are not marked clean. GitHub-confirmed jobs with no executed steps, or an exact attempt explicitly marked startup_failure with zero jobs, are recorded separately as no executed steps. A missing log without that metadata is an incomplete scan. A failed or expired checkpoint is never treated as proof of clean logs. Scan backlog is explicit; manually dispatch if needed. CI logs may be visible before retrospective scanning; keep masking, least privilege and no console credential output.

Full retained-log/artifact re-audits remain an explicit owner-triggered Termux operation using the existing resumable audit script, avoiding routine repeated downloads of all historical archives. The periodic scanner is deliberately not a replacement for vulnerability/dependency/license review, binary reverse engineering, release-asset provenance or publication approval.

## Repository Actions allowlist

Keep the repository Actions setting restricted to owner actions and the following exact third-party action references. Keep the full-length commit SHA requirement enabled. The action path is part of the match: for Gradle, use `gradle/actions/setup-gradle@<SHA>`, not just the repository name. Paste the comma-separated list into Settings > Actions > General > Allow or block specified actions and reusable workflows (without opening access to all GitHub or Marketplace actions).

<!-- actions-allowlist:start -->
```text
actions/checkout@11d5960a326750d5838078e36cf38b85af677262,
actions/download-artifact@d3f86a106a0bac45b974a628896c90dbdf5c8093,
actions/setup-java@cf277c60eb25467037889841efdb72551f06f6c3,
actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02,
gradle/actions/setup-gradle@ed408507eac070d1f99cc633dbcf757c94c7933a,
reactivecircus/android-emulator-runner@a421e43855164a8197daf9d8d40fe71c6996bb0d
```
<!-- actions-allowlist:end -->

The scanner regression suite checks that the documented allowlist exactly matches the current workflow references, including subpaths and full SHAs. This is a local drift check, not an inspection of the live repository setting. If a workflow fails at startup before any job executes, inspect its run-summary annotations and reconcile exact references in the repository configuration; do not broaden the allowlist. Once corrected, manually dispatch both non-signing validation workflows on the active development branch (or push a reviewed CI change, which forces full validation). A no-job startup failure is not a successful build and may not support rerunning failed jobs.

## Validation and governance

Local: `python3 tools/test_security_scan.py` and YAML structure checks. The authentic engine download and GitHub Actions runner execution must still pass before declaring the revised pipeline green. Require `Android CI required gates` and (on current functional branches) `Catalog integration required gate` in rulesets when supported. Review changes to CI/scanner/allowlists as high risk; no automatic signing or publishing. The legacy main application baseline is unchanged, and historical source/branch evidence is preserved. The main integration gates will align with current development when the accepted branches converge.

Initial automatic adoption runs returned startup_failure and listed no jobs (active branch Android CI 50319715749 and integration 50319718067; legacy main Android CI 50319719740). The runner-side scanner and application quality gates are not yet verified; the repository API did not expose the initial startup failure cause. After public visibility, the Android CI run 50320075158 on 6f5201c showed an explicit startup annotation: the Gradle setup action's subpath was missing from the repository allowlist. The exact action references above correct the documented configuration; runner validation is still required. Do not treat this as a green CI result.
