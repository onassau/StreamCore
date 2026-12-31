# Store publishing readiness — StreamCore

[Handbook](../README.md)

The repository is public. Core v0.5.12 (versionCode 33) passed owner acceptance. GitHub publication, add-on distribution and store submissions have separate gates.

## Product identity
- App name: StreamCore
- Application ID: nl.streamcore (keep stable; verify namespace ownership/availability before registering).
- Category proposal: Video Players & Editors (Google Play); Multimedia (F-Droid).
- Current [signed release](https://github.com/onassau/StreamCore/releases/tag/v0.4.3): 0.4.3, versionCode 13, minSdk 29, compile/targetSdk 35; GitHub APK 5,039,231 bytes. Store submission pending.
- Default listing language: English; Dutch localization included. App UI is currently Dutch.
- Publisher: **oNassau** (owner-approved listing name; store account legal identity and verification remain separate).
- Support email: **onassau@vannassau.online**.
- Distribution: **free**, without ads or in-app purchases. Owner-approved.
- Project license: **MIT**; see [LICENSE](../../LICENSE). Third-party dependencies and assets retain their respective licenses; review and required notices remain open.
- Website/public support URL: not yet determined. Privacy policy URL: pending. Do not infer either from the email domain.
- Owner-approved settings: [store-metadata.yml](../store-metadata.yml).
- Google Play requires target API 36 for new mobile apps as of 31 August 2026; migrate SDK/toolchain and test Android 16 separately before submission.
- New Play apps use signed AAB and Play App Signing. A permanent GitHub release key is now established. Decide whether to import that same app-signing key into Play App Signing before enrollment; use a distinct upload key for Play. Do not disclose keys. F-Droid normally signs its own builds; reproducible-build route may allow developer signature.

## Listing assets
Fastlane listing text and changelog for en-US and nl-NL supplied. Still needed: final 512x512 Play icon, 1024x500 feature graphic, at least two real phone screenshots (no provider credentials, copyrighted programme artwork or unauthorized content), optional tablet/TV screenshots only when supported. Use synthetic demo catalog. Review logo and third-party asset rights.

## Google Play Console
- Verified developer account (personal/organization), contact information, country and distribution regions; developer verification/package registration as applicable.
- App name (30 chars), short description (80), full description (4000), category/tags, support email, privacy policy publicly accessible and linked in app.
- App content: ads, app access/reviewer instructions (authorized demo source), target audience, IARC content rating, Data safety, foreground service dataSync declaration and any additional applicable declarations. No app-hosted content or subscription. User-provided IPTV sources may contain adult/copyrighted material; answer questionnaires based on actual capabilities, not assumed age ratings.
- Audit data flows: source credentials/requests, EPG, artwork, provider servers and local storage. No app analytics/ads; not sufficient alone to assert no data collected/shared. Document HTTP opt-in and third-party source handling. No account creation in app; account deletion policy applicability to be checked.
- Confirm rights, avoid screenshots/listing suggesting unauthorized streaming. If new personal developer account subject to policy, closed test with at least 12 opted-in testers continuously for 14 days before production access.

## Official F-Droid
- Distribution architecture: Core must contain no service-specific names, logos, endpoints, SDKs, credentials, packages or promotion; only provider-neutral extension protocol. Optional add-ons use separate package/build and are not required for playback. Review NonFreeNet, NonFreeAdd, NonFreeDep, NonFreeAssets, TetheredNet and other actual flags with maintainers; no guarantee of zero AntiFeatures. See [metadata architecture](../history/metadata-extension.md). If needed, separate source repositories or F-Droid build exclusions; do not hide behavior or promote non-free extensions in Core.
- MIT license selected and added to the project. Source is now public by owner decision. Official F-Droid inclusion is still a separate review: confirm build recipe, free toolchain and dependencies, license/artwork provenance, neutrality and store-specific policy. No inclusion or AntiFeatures claim. No automatic store submission or visibility change.
- Public source, release tag, buildable source with free dependencies/toolchain, license/copyright notices, issue tracker and F-Droid build recipe; review reproducibility and AntiFeatures against actual code. No embedded proprietary SDKs or credentials.
- Fastlane listing titles, summary, full description, changelogs, icon/screenshots and optional feature graphic. F-Droid metadata fields include Categories, License, AuthorName, AuthorEmail, AuthorWebSite, WebSite, SourceCode, IssueTracker, Changelog, RepoType, Repo, Builds, update-check metadata. Optional verified donation/translation links. v0.8 adds a generic voluntary support invitation; external destination requires owner approval and store review, with no payment SDK or tracking. See [Core neutrality and support](../technical/core-neutrality-and-support.md).
- A private self-hosted F-Droid-compatible repository is a separate distribution option, not inclusion in official F-Droid.

## Official references
- https://support.google.com/googleplay/android-developer/answer/9859152
- https://support.google.com/googleplay/android-developer/answer/9866151
- https://support.google.com/googleplay/android-developer/answer/11926878
- https://support.google.com/googleplay/android-developer/answer/9859455
- https://support.google.com/googleplay/android-developer/answer/9842756
- https://support.google.com/googleplay/android-developer/answer/14151465
- https://f-droid.org/en/docs/Inclusion_Policy/
- https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/
- https://f-droid.org/en/docs/All_About_Descriptions_Graphics_and_Screenshots/
