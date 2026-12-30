# StreamCore documentation

**Current signed release: [v0.8.1 (build 113)](releases/v0.8.1.md)** · Android 10+ · Alpha/Early Access.

[Download](https://github.com/onassau/StreamCore/releases/tag/v0.8.1) · [What's new](../CHANGELOG.md) · [Nederlandse handleiding](nl/handleiding.md)

Since v0.6.7 the signed release has a [guided first start and help](help-and-first-start.md), the [app language](app-language.md), the [demo provider](demo-provider.md), [external collections and swipe](external-discovery-collections.md), [film series](film-series.md), the [cinematic interface](cinematic-interface.md), [trailers through an extension](companion-trailers.md) and [device sync](bundle-knowledge-sync.md). All of it still needs testing on a physical phone.

![How StreamCore, your sources, your TV and the three add-ons work together](diagrams/system-map-v092.svg)

StreamCore plays your own authorized sources. Start without integrations; add optional features when you need them.

## Getting started
- [Which versions work together](compatibility.md) — StreamCore and the add-ons, per build.
- [Install and update](guide/installation.md) — APK, compatibility, first launch and updates.
- [Connect your media](guide/sources.md) — playlists, accounts, synchronization and TV guide.
- [Browse your library](guide/catalog.md) — movies, series, TV, filters, layout and matching.
- [Watch and resume](guide/playback.md) — select streams, languages and smart playback.
- [Optional metadata](guide/metadata.md) — connect a companion before import, configure enrichment.
- [Watch on another device](watch-on.md) — send a film to a linked device, and continue watching everywhere per profile.
- [One stream, several accounts](stream-accounts.md) — two accounts at one provider: every stream once, which account has room, and switching while you watch.
- [Watch without internet](offline.md) — films and episodes on your device, with an optional add-on.
- [Cast and crew](cast-and-crew.md) — photos, all films and series of a person, and how many you have.
- [Ratings and how long metadata is kept](ratings-and-retention.md) — order the sources of ratings; what goes after 150 days and what stays.

## Configuration and help
- [Settings reference](guide/settings.md) — what each switch does, defaults and dependencies.
- [Troubleshooting](guide/troubleshooting.md) — diagnose import, matching, metadata, playback and updates.
- [Privacy, trust and support](core-neutrality-and-support.md) — boundaries and distribution. [Support the project](../SUPPORT.md).
- [Release notes and verification](releases/v0.8.1.md) — known limits and exact build evidence.

## Developer documentation
- [What works, and how we know](what-works.md) — every function with its tests, what was tried on a real device, the decisions that hold and the known limits. Start here.
- [Title and language recognition](title-language-recognition.md) — interpretation, grouped labels, reversible rules and schema boundaries.
- [Architecture](architecture.md) · [Visual system map and diagrams](diagrams/README.md)
- [Seamless browsing](seamless-catalog.md) · [PMII](progressive-identity-index.md) · [Poster matching](automatic-poster-matching.md)
- [Smart playback](smart-playback.md) · [Catalog settings](catalogus-tweaks.md) · [IPC contract](headless-ipc.md)
- [Help and first start](help-and-first-start.md) · [App language](app-language.md)
- [Settings navigation](settings-navigation.md) · [Cinematic interface](cinematic-interface.md) · [Catalog discovery](catalog-discovery.md)
- [Swiping together on your own devices](live-swipe.md) — room, messages, privacy, tests
- [Extra subtitles](extra-subtitles.md) — subtitles in your language when the stream has none, with flags, filters and preferences.
- [Streaming to a TV](stream-to-device.md) — remote, rules, security, limits
- [Bundle knowledge sync between devices](bundle-knowledge-sync.md) — contract, receive policy, tests
- [Cinematic interface](cinematic-interface.md) — stage, billboard, motion and limits
- [Resource management](resource-management.md) · [Catalog continuity](catalog-continuity.md) · [Speed](speed.md) — what was measured, how it works, how to repeat it · [Less data and battery](data-and-battery.md) — what stays on the device and when something is fetched again
- [Contributor instructions](../AGENTS.md) · [CI policy](ci-policy.md) · [Ecosystem Integration Gate](ecosystem-gate.md) · [Release process](release-process.md) · [Signing](signing.md)
- [Personal Library & extension roadmap](personal-library-roadmap.md) · [Trailers & Companion UX](trailers-extras-companion.md) · [Private trailers via an extension](companion-trailers.md) · [Family Controls & Statistics v1.3.x](family-controls-statistics-roadmap.md) · [Roadmap](roadmap.md) · [Project plan](project-plan.md) · [Backlog](product-backlog.md) · [Versioning](versioning.md) · [Branch history](branches.md)

Technical specifications for previous versions remain available as historical design records; the current release guide takes precedence for everyday behavior.
