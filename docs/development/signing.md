# Signing and update continuity

[Handbook](../README.md)

The [official v0.4.3 APK](https://github.com/onassau/StreamCore/releases/tag/v0.4.3) established the signing identity of `nl.streamcore`. Keep the existing private key and independently recoverable encrypted backup. The historical alias `streamcore-preview` is still used by production signing. Never generate a replacement to resolve an update problem.

## Check a download

Download the APK, `SHA256SUMS`, `certificate-sha256.txt` and `source-commit.txt` from the same official release. Use Android SDK Build Tools to inspect the APK. For v0.5.15, run in that directory

```sh
sha256sum -c SHA256SUMS
apksigner verify --verbose --print-certs StreamCore-v0.5.15.apk
```

Require one signer with certificate SHA-256 `6dbff9d6d88efc16f5c5a46c120c46e565b87c0e1d84b1036d49cd4b05093c93`. Compare the source commit to the tag. A debug build can use a different key. If Android refuses an update, preserve the existing installation and data. Check certificates, package, increasing versionCode and the installation error first. No downgrade or uninstall as a workaround.

## Release operator

1. Use the [controlled release procedure](../release-process.md). Retain the public repository variable `STREAMCORE_PREVIEW_CERT_SHA256` and compare it with the certificate above. Confirm the original key backup on an independent medium.
2. Restrict [streamcore-signing](https://github.com/onassau/StreamCore/settings/environments) to the exact approved **branch** `release/v0.5.15`. Require owner review, disable administrator bypass. A sole owner dispatching and reviewing must be eligible to review. Where independent reviewers are available, separate these duties.
3. Only this protected environment may hold `STREAMCORE_SIGNING_KEYSTORE_B64` and `STREAMCORE_SIGNING_KEYSTORE_PASSWORD`. Remove legacy signing secrets from repository scope. Never paste key material into a chat, a GitHub issue, command arguments, workflow inputs, logs or git. Do not run old preview or release workflows to test keys.
4. The owner checks workflow changes, the exact SHA, CI evidence and release assets before dispatch and again before approving access. The protected job signs without checking out source. The upstream build and subsequent validation do not receive the key. Forks must use a separate signing identity and package for independent distribution.

## Test builds

Every repository has one key for its test builds, apart from the release key. Android CI signs the debug APK with it, so a newer test build installs over an older one and keeps its data.

- The key is the repository secret `TEST_SIGNING_KEYSTORE_B64`. Its certificate is pinned in `tools/test-signing-certificate.txt`, and another key stops the build.
- Without the secret, as in a fork or a Dependabot run, the APK has a temporary signature and the run shows a warning. Such a build does not install over another one.
- The secret is available to every workflow run on a branch of this repository. It must therefore never sign a release, and the release key never signs a test build.
- When the key is lost or leaked, make a new one, replace the secret and the certificate, and remove the installed test app once.

## Baseline verification · 18 December 2026

[Signed build](https://github.com/onassau/StreamCore/actions/runs/49534504811) · [source 6a2ae24](https://github.com/onassau/StreamCore/commit/6a2ae24d95683ef5d258b6c39404cae3f85fc6a0). All four downloaded v0.4.3 assets matched their GitHub digests. The APK matched SHA256SUMS (`376b9aa15fecc2fae844eb445cf68d9cf690dd25861968280cd245e5a034237c`). Build Tools 35.0.0 confirmed one v3 signer matching the fingerprint above. Source marker and tag agreed. The archive scan inspected 326 entries with no signals. This validates the public baseline. Local key availability, protected settings and new signed upgrade evidence are separate.

Track the real-device update in [issue #1](https://github.com/onassau/StreamCore/issues/1). Only the installation of a signed APK over the previous signed version can demonstrate app-level retention in that path.
