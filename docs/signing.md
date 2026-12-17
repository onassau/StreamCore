# Persistent preview signing — issue #1

> **Security migration (2026-12-17):** historical instructions below record the old private repository setup, not the current signing contract. Do NOT add signing keys as repository-level secrets. Before making the repository public, verify the existing offline backup and remove legacy repository-level signing secrets. Future remote signing requires the protected environment `streamcore-signing` with restricted release refs and owner approval; provision environment-only `STREAMCORE_SIGNING_KEYSTORE_B64` and `STREAMCORE_SIGNING_KEYSTORE_PASSWORD` using the existing key. The public fingerprint variable is unchanged. If environment protection is unavailable, sign locally. See [pre-publication checklist](pre-publication-security.md). Do not regenerate the key. Historical workflows intentionally remain as historical snapshots and must not be used for new signing until migrated.

The current debug APKs may have different signing certificates between CI runners. A new permanent key cannot sign an update compatible with an unrelated previous key. The first signed preview may require one final reinstall; keep your original provider URL safely available and do not uninstall until you are ready. No signature bypass, plaintext export or change to Android backup policy is proposed.

## One-time setup (owner only)

Use a trusted computer with JDK 17, GitHub CLI and OpenSSL. Run from a private terminal, not CI or chat. Create the key outside the repository and keep an encrypted offline backup of the file and password. If a key already exists, do not overwrite or regenerate it.

~~~bash
gh auth login
umask 077
mkdir -p "$HOME/.streamcore-signing"
KEY="$HOME/.streamcore-signing/preview.p12"
test ! -e "$KEY" || { echo "Key already exists; stop and use the existing key."; exit 1; }
keytool -genkeypair -storetype PKCS12 -keystore "$KEY" \
  -alias streamcore-preview -keyalg RSA -keysize 3072 -validity 10000 \
  -dname "CN=StreamCore Preview"
~~~

Enter a strong password when prompted by keytool. PKCS12 uses the same password for the key and store. Do not lose the key; its private material cannot be recreated from a signed APK. Back it up before continuing.

~~~bash
set -o pipefail
KEY="$HOME/.streamcore-signing/preview.p12"
base64 < "$KEY" | tr -d '\n' | gh secret set STREAMCORE_PREVIEW_KEYSTORE_B64 --repo onassau/StreamCore
gh secret set STREAMCORE_PREVIEW_KEYSTORE_PASSWORD --repo onassau/StreamCore
CERT=$(keytool -exportcert -alias streamcore-preview -keystore "$KEY" | openssl dgst -sha256 -r | awk '{print $1}') || { echo "Certificate export failed"; exit 1; }
[[ "$CERT" =~ ^[0-9a-fA-F]{64}$ ]] || { echo "Could not derive certificate fingerprint"; exit 1; }
gh variable set STREAMCORE_PREVIEW_CERT_SHA256 --body "$CERT" --repo onassau/StreamCore
~~~

Enter the same password at the second command and when keytool requests it. The SHA-256 certificate fingerprint is public metadata, not a secret. The key and password must not be sent in chat, committed, embedded in a build file or printed. Check secret names in Settings → Secrets and variables → Actions. Never enable shell tracing while handling secrets.

This workflow uses repository secrets to support GitHub Free private repositories. These secrets are not intrinsically scoped to a tag; restrict repository/workflow write access to trusted maintainers. The workflow only consumes the secrets in a separate signing job on a deliberate preview tag. For stronger GitHub environment-level restrictions, review plan entitlement first; no paid integration is required or enabled here. The owner should review the tagged source and workflow before provisioning or triggering signing. If this trust model is unsuitable, sign locally instead.

## Publish a preview

The signed preview workflow is separate from the existing debug CI and device integration workflows. It runs only when a new lightweight tag matching preview-v* is pushed. Do not create the tag until both ordinary CI workflows have passed on the exact current preview branch head and signing setup is complete. For the first preview, the application version is still 0.2.1-alpha (versionCode 4).

~~~bash
git fetch origin
git switch feature/async-catalog-v02
git pull --ff-only
# Review the current commit and confirm both CI workflows passed.
git tag preview-v0.2.1-alpha
git push origin refs/tags/preview-v0.2.1-alpha
~~~

For subsequent previews, increment versionCode and versionName in app/build.gradle.kts and use the matching new tag. Never move or reuse tags to hide changes. Only the owner should create distribution tags. A normal push does not invoke signing.

The workflow checks the tagged commit is the current preview head and has successful Android CI and integration push runs. It builds a non-debuggable unsigned release APK without secrets, then signs on a separate runner using Android Build Tools, checks the pinned certificate and publishes an intermediate candidate. A final emulator job installs the candidate; after the first successful signed preview, it downloads the previous successful signed APK, compares the signing identity and increasing versionCode, installs the previous APK and upgrades with adb install -r, verifies the same Android UID and launches the app. No uninstall is allowed. Only after these checks is the StreamCore-signed-preview artifact published with SHA256SUMS, certificate fingerprint and source commit. The first signed preview establishes the baseline and does not demonstrate upgrade compatibility. Intermediate artifacts are not distributable builds.

Previous artifacts expire; the workflow deliberately fails rather than silently skipping the upgrade test if a prior successful run exists but its APK cannot be retrieved. Keep a trusted offline copy of every signed distribution artifact and plan durable private releases before expiration. Recovery of an expired previous artifact requires an explicitly reviewed workflow change, not a skipped assertion. No official GitHub Release is created by this pipeline yet.

## Device acceptance before closing issue #1

- Verify the original debug certificates using apksigner verify --print-certs on the two APK files if still available. ADB install -r can provide the exact package-manager error. Root cause remains likely rather than proven until checked.
- Install the first persistent-key preview (one-time reinstall may be unavoidable), add an authorized source, sync catalog, add a favorite and record a playback position.
- Install the next persistent-key preview over it, without uninstalling. Confirm provider credentials still work, catalog, favorites and playback positions remain, and the new version is displayed. The CI smoke test verifies installation/UID, not actual app-level data preservation.
- Compare fingerprints from two distinct successful signed workflow runs; preserve evidence and close issue #1 only when all acceptance requirements are met.
- Encrypted configuration export/import is separate follow-up work; it is not delivered by signing alone.

References: [Android app signing](https://developer.android.com/studio/publish/app-signing), [apksigner](https://developer.android.com/tools/apksigner), [GitHub Actions secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets).

## Current status

Workflow and smoke test source added. No permanent signing key created or uploaded by the development assistant; owner provisioning and signed workflow execution remain required. Normal CI/debug APK flow is unchanged.

## First official release (v0.4.3)

The release workflow is separate from signed-preview.yml and uses the existing persistent key contract (do not create a replacement if already provisioned). The branch release/v0.4.3 sets versionName to 0.4.3 and versionCode to 13.

After Android CI and integration pass on its exact head, and the owner has provisioned and backed up the key and pinned fingerprint as above:

1. Open [Signed release APK](https://github.com/onassau/StreamCore/actions/workflows/release.yml) in GitHub.
2. Select **Run workflow**, choose branch **release/v0.4.3**, tick the explicit release confirmation, and run.
3. Review the workflow results and the resulting [GitHub Releases page](https://github.com/onassau/StreamCore/releases). No tag needs to be created manually.

The workflow checks the branch/version and successful ordinary CI gates, builds without secrets, signs and verifies the certificate in a separate job, performs emulator installation (and same-signer upgrade from the previous official release when available), then creates a lightweight version tag pointing at the tested commit and publishes the versioned APK (StreamCore-v0.4.3.apk), SHA256SUMS, certificate fingerprint and source commit to a durable private GitHub Release. It refuses to overwrite an existing release or move a tag. GitHub CLI uploads assets before publishing; inspect any failed draft before retrying. The unsigned candidate artifact from ordinary CI is **not installable or distributable**. The first official release does not prove upgrades from debug builds. Do not close issue #1 until an actual subsequent signed upgrade and app data preservation are tested. Future app versions must use versionCode >=14.

## First signed release evidence — 2026-12-15

The owner provisioned the permanent key from Android/Termux. [Signed release workflow](https://github.com/onassau/StreamCore/actions/runs/49534504811) completed successfully; [v0.4.3](https://github.com/onassau/StreamCore/releases/tag/v0.4.3) is published from 6a2ae24d95683ef5d258b6c39404cae3f85fc6a0. The first signed APK is 5,039,231 bytes. This establishes the signed baseline; there was no prior official signed APK to upgrade. Device acceptance and data-preserving signed upgrade remain open. Local encrypted backup creation and byte-for-byte comparison were confirmed; confirm independent off-device storage. Do not regenerate the signing key.

> Branch note: v0.5.0-alpha is not signed or published. Do not use the historical v0.4.3 dispatch instructions to publish this branch.
