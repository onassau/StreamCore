# Building StreamCore

[Handbook](../README.md) · [Maintainer guide](../../AGENTS.md) · [Tests and checks](ci-policy.md)

StreamCore is a native Android app in Kotlin with Jetpack Compose and Media3. Each add-on is an app of its own, in its own repository.

## Before you begin

- JDK 17
- Android SDK 35
- Gradle 8.9

## Building and testing

```sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The app stands in `app/build/outputs/apk/debug/`. It installs next to the release as **StreamCore Test**.

The other checks, which GitHub runs for every change:

```sh
python3 tools/test_security_scan.py
python3 tools/ci-impact.py --self-test
python3 tools/apk-version.py --self-test
python3 tools/docs-check.py
```

## Pictures and drawings of the documentation

| What | Tool |
| --- | --- |
| Product panels | `node tools/showcase.mjs <fonts> <screens>` |
| Drawings | `python3 tools/explain.py` |
| Screens | [The real app with the demo provider](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/tools/render/README.md), in the Companion repository |
| Version tables and badges | `python3 tools/docs-check.py --write`, from `docs/versions.json` |

## Working with AI

The rules for changes made with AI, also in your own fork, are in the [maintainer guide](../../AGENTS.md). Every change goes through the same checks and the same review.

## Next

[Branches](../branches.md) · [Versioning](versioning.md) · [Releasing](../release-process.md)
