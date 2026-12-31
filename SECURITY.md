# Security policy

StreamCore is under active development. Historical APKs and branches are not maintained as supported releases. Report suspected security issues privately to onassau@vannassau.online; do not post credentials, provider URLs, private keys, live catalog exports or exploitable details in public issues. When private vulnerability reporting is enabled, use the repository Security tab instead. Include affected version/commit, minimal synthetic reproduction and impact. Never send live provider or metadata credentials.

## Distribution and signing

Only verified official releases with their published SHA-256 checksums, pinned signing certificate and source commit are distribution candidates. Debug and unsigned builds are not production releases. Signing keys remain outside Git; never regenerate an existing key simply to fix an upgrade. Signing is a privileged operation and requires an owner-managed protected environment or local signing. See [publication checklist](docs/history/pre-publication-security.md).

## Continuous security

Current maintained workflows include Gitleaks and project-specific source/history checks, pre-upload artifact gates and a bounded incremental CI-log audit. Findings and errors fail closed; raw secrets are not published. See [continuous security](docs/continuous-security.md). Historical branches and tags are not automatically migrated or maintained; no clean scan guarantees absence of every vulnerability. Newly changed gates require successful CI validation.
