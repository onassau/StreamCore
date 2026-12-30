# Repository rulesets — proposed configuration

These JSON payloads are **not evidence of an applied configuration**. Review existing settings at https://github.com/onassau/StreamCore/settings/rules before applying. Existing protections may overlap; never remove or weaken an existing rule to make a run green. Use a signed-in repository admin and the native GitHub Rulesets UI or GH CLI. No additional bypass actors, no signing changes.

| Payload | Scope |
| --- | --- |
| [integration-release.json](integration-release.json) | main, develop, release/*: require PR, merge commit, resolved threads, two stable checks, up-to-date branch, block removal and force updates. |
| [working-branches.json](working-branches.json) | feature/*, fix/*, hotfix/*, chore/*, experiment/*: block force updates, allow ordinary development and reviewed archival retirement. |
| [immutable-tags.json](immutable-tags.json) | archive/** and v*: prevent tag updates or deletion; creation remains allowed. |

Use the two check names exactly. Where GitHub offers a source restriction, select the verified GitHub Actions app for each check; do not guess an integration ID. Solo workflow: zero required second approvals while retaining PR review and owner GO in the record. An additional maintainer can warrant an independent approval. Do not enable a rule that requires self-review impossible on a solo repository. Do not enable linear history alongside merge-commit-only rules.

CLI application (after reviewing existing rules; each creates a new named rule, never overwrites one):
```sh
gh api repos/onassau/StreamCore/rulesets
gh api --method POST repos/onassau/StreamCore/rulesets --input docs/governance/rulesets/integration-release.json
gh api --method POST repos/onassau/StreamCore/rulesets --input docs/governance/rulesets/working-branches.json
gh api --method POST repos/onassau/StreamCore/rulesets --input docs/governance/rulesets/immutable-tags.json
```
If a name already exists, inspect it instead of creating duplicates. Apply tag protection before archival tags; retire historical release branches before enabling the release deletion rule, or leave protected older release branches with their archive tags. Do not disable existing deletion protection.

Smoke check: use a disposable feature PR targeting develop, confirm two required gates and merge policy in the PR UI, and verify rule coverage for main, develop and release/* and tag patterns. Never test destructive controls on real release refs. Confirm signing environment remains restricted to approved release refs with required owner review.

Official reference: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets
