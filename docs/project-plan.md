# StreamCore — Detailed project plan

**Latest status (2026-12-15):** v0.4.3 remains latest signed release; v0.4.4 remains latest owner-accepted build. Automated validation of all three metadata previews passed:

v0.5.0-alpha.2 ([efd126f](https://github.com/onassau/StreamCore/commit/efd126fd58b68b793bcd19167c97f84d02c93280)): [CI](https://github.com/onassau/StreamCore/actions/runs/49571659445) and [integration](https://github.com/onassau/StreamCore/actions/runs/49571659694) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49571659445/artifacts/16897776037).

v0.5.1-alpha ([567407d](https://github.com/onassau/StreamCore/commit/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626)): [CI](https://github.com/onassau/StreamCore/actions/runs/49574220036) and [integration](https://github.com/onassau/StreamCore/actions/runs/49574219977) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49574220036/artifacts/16897818025).

v0.5.2-alpha ([c0c3350](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c)): [CI](https://github.com/onassau/StreamCore/actions/runs/49574247006) and [integration](https://github.com/onassau/StreamCore/actions/runs/49574247002) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49574247006/artifacts/16897422394).

The v0.5.1 repair history is merged into feature/metadata-v052 at [00b8221](https://github.com/onassau/StreamCore/commit/00b8221d3b83eed33e46b2df7e57281b8088b6e1), with unchanged application tree; subsequent full risk-based CI adoption passed. External API activation and signed upgrade remain open.

Historical defects: generic URL-regex neutrality false positive and Compose preview-state lint; both repaired and verified.

This is the detailed technical planning snapshot from 15 December 2026. For the short introduction and downloads, see the [README](../README.md). Roadmap items and quality targets are proposals unless marked complete.

**Status update (15 December 2026):** The owner successfully retested EPG on v0.2.1-alpha, importing 93,080 programme records after manual refresh and starting live TV from a channel name. The owner subsequently confirmed that responsiveness during import and cancellation with catalog preservation also passed. The focused checklist is now 13 PASS / 13 (0 failed, 0 pending). This is cumulative acceptance across v0.2.0 and the v0.2.1 retest, not a complete new regression run. Tomorrow's programme accuracy and wider channel/timezone coverage remain unverified. Programme-card actions and automatic EPG scheduling are tracked in [issue #2](https://github.com/onassau/StreamCore/issues/2). Persistent signing remains open in [issue #1](https://github.com/onassau/StreamCore/issues/1). The original UAT data below describes the earlier v0.2.0 test.

**Native Android IPTV player · Local-first media library · Media discovery (planned)**

[![Release Android CI: passed](badges/build.svg)](https://github.com/onassau/StreamCore/actions/runs/49473197033)
[![Release integration tests: passed](badges/integration.svg)](https://github.com/onassau/StreamCore/actions/runs/49473196880)
![Release version](badges/preview.svg)
![Android platform](badges/android.svg)
![Kotlin](badges/kotlin.svg)
![Release stage](badges/stage.svg)

StreamCore is a private, independently developed client for user-supplied, authorized IPTV sources. It combines a scalable local media catalog, native playback and, in future releases, personalized discovery. No channels, subscriptions or provider credentials are bundled. The product direction is a combination of the usability of modern IPTV players, the library experience of media centers and the discovery capabilities of metadata services, without a mandatory cloud account, advertising or application telemetry.

**Current status:** alpha, not production-ready. v0.4.3 is the latest official signed GitHub Release; v0.4.4 is the latest owner-accepted debug build; v0.5.4-alpha is the latest automatically verified Core development milestone. The five primary destinations are Connecties, Movies, Series, TV and EPG. Development is deliberately separated from the baseline branch.

## Contents

- [Current status and download](#current-status-and-download)
- [Implemented features and acceptance](#implemented-features-and-acceptance)
- [Architecture and security](#architecture-and-security)
- [Build and install](#build-and-install)
- [Getting started](#getting-started)
- [Functional roadmap](#functional-roadmap)
- [DevSecOps and engineering maturity roadmap](#devsecops-and-engineering-maturity-roadmap)
- [Quality gates and Definition of Done](#quality-gates-and-definition-of-done)
- [Governance and documentation](#governance-and-documentation)

## Current status and download

The tables below are historical v0.2.1 baseline evidence, not the current release or preview. See [branch index](branches.md) and [current downloads](../README.md).

Status snapshot: **2026-12-15**. The local badges above show the last verified release, not live development status. Build and integration badges link to the successful runs; signed-in users can follow Actions for current status. No third-party badge service, SonarQube account or external status integration is required.

| Branch | Application version | Status |
| --- | --- | --- |
| [main](https://github.com/onassau/StreamCore/tree/main) | 0.1.1-alpha | Build-verified baseline; older catalog architecture, not fully accepted on device |
| [feature/async-catalog-v02](https://github.com/onassau/StreamCore/tree/feature/async-catalog-v02) | 0.2.1-alpha | Historical CI preview; EPG hotfix passed device retest |
| [chore/devsecops-foundation](https://github.com/onassau/StreamCore/tree/chore/devsecops-foundation) | Foundation branch | DevSecOps implementation pending; not an integrated quality platform |

| Build | APK | Evidence |
| --- | --- | --- |
| **0.2.1-alpha** — EPG hotfix, application commit [1992f1a](https://github.com/onassau/StreamCore/commit/1992f1a27059dafc054f2d2b27cdaa22a3be0aea) | [Download ZIP](https://github.com/onassau/StreamCore/actions/runs/49426531185/artifacts/16827297535) | [Android CI #9](https://github.com/onassau/StreamCore/actions/runs/49426531185) PASS; [Integration #3](https://github.com/onassau/StreamCore/actions/runs/49426531211) PASS; [unit/lint reports](https://github.com/onassau/StreamCore/actions/runs/49426531185/artifacts/16826474910); [device reports](https://github.com/onassau/StreamCore/actions/runs/49426531211/artifacts/16827486896) |
| 0.2.0-alpha — application commit [cc0eb8f](https://github.com/onassau/StreamCore/commit/cc0eb8f3a0ec24f3ce681628f08b69f0aa44be6a) | [Download ZIP](https://github.com/onassau/StreamCore/actions/runs/49423092653/artifacts/16826460199) | [CI #7](https://github.com/onassau/StreamCore/actions/runs/49423092653) PASS; [Integration #1](https://github.com/onassau/StreamCore/actions/runs/49423092713) PASS; partial physical-device UAT |
| 0.1.1-alpha — baseline | [Download ZIP](https://github.com/onassau/StreamCore/actions/runs/49421032183/artifacts/16825371661) | [CI #4](https://github.com/onassau/StreamCore/actions/runs/49421032183) PASS |

Artifacts are private, require GitHub authentication and expire. For the latest successful build use [Actions](https://github.com/onassau/StreamCore/actions), select the desired branch and verify that the build and integration workflow refer to the same application revision. A CI artifact is not a signed production release. The evidence links above refer to tested source commits; later documentation-only commits do not constitute a fresh application release.

## Implemented features and acceptance

Legend: **Device PASS** = reported successful physical-device scenario; **CI PASS** = relevant automated workflow passed; **Implemented** = source exists but full acceptance not established; **Planned** = not yet delivered.

| Capability | Preview status |
| --- | --- |
| Native Kotlin / Compose / Material 3, five destinations | Device PASS |
| Provider configuration, multiple source support, source CRUD and opt-in HTTP | Implemented; multi-provider and transport edge cases open |
| Xtream account status, active/max connections, expiry, allowed formats | Device PASS for sampled provider; values are provider snapshots |
| Full get.php / player_api.php / xmltv.php URL recognition and one-click credential extraction | Device PASS for pasted Xtream URL |
| M3U/M3U8 and direct media input | Implemented; broad interoperability open |
| Async catalog ingestion, per-category live counters, persistent catalog | Device PASS |
| Room/SQLite generations, bounded Flow buffer, 256-record batches, WorkManager | CI PASS; device responsiveness and cancellation scenarios PASS; broader background lifecycle acceptance open |
| Paging 3, source/group filters, search and favorites | Device PASS for sampled scenarios |
| Movies, on-demand series episodes and live TV via Media3 | Device PASS for sampled streams; codec/protocol matrix open |
| Existing source configuration migration | Device PASS; complete history and legacy data migration matrix open |
| Playback position persistence | Implemented; resume behavior not fully accepted |
| XMLTV / gzip, exact channel matching and day-based EPG | CI PASS on 0.2.1; physical-device EPG failed on 0.2.0; import/display/channel launch passed on 0.2.1 |
| Encrypted credentials and sensitive media payloads | Implemented; crypto integration tests passed; independent security assessment open |
| Poster grid, ratings, advanced tracks/gestures, discovery, watchlist, Android TV | Planned |

### Physical-device evidence

In the initial v0.2.0 test on 2026-12-15, the owner reported **10 PASS, 1 FAIL, 2 not tested**. Subsequent v0.2.1 testing resolved the EPG failure and confirmed the two remaining scenarios. **Final focused UAT: 13/13 PASS**, not a measure of overall product maturity.

| Catalog | Successfully indexed items |
| --- | ---: |
| TV channels | 10,374 |
| Movies | 58,710 |
| Series | 21,467 |
| **Total (excluding episodes and EPG)** | **90,551** |

The screenshots and user report establish that the previously observed catalog crash did not occur in this test and that the three sampled media types played successfully. They do not establish peak heap usage, exact import throughput or every provider/codec combination. The automated synthetic 100,000-record database test is a separate CI check, not a physical-device performance benchmark.

Open acceptance beyond the focused checklist: wider EPG date/time and channel mapping validation, persistent APK signing and data-preserving upgrades. Also investigate the provider-reported 1/1 connection after playback; a delayed provider status is not proof of a connection leak. See [UAT report](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/uat-v0.2-2026-12-15.md) and [EPG hotfix](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/epg-hotfix.md).

## Architecture and security

The preview uses a bounded producer/consumer pipeline rather than assembling a complete catalog in memory.

```mermaid
flowchart TD
    A["Authorized Xtream / M3U / XMLTV source"] --> B["Streaming parser"]
    W["WorkManager: unique work per source"] --> B
    B --> C["Kotlin Flow: bounded buffer of 64"]
    C --> D["AES-GCM sensitive payloads / batches of 256"]
    D --> E["Room / SQLite staging generation"]
    E --> F["Atomic activation after successful category import"]
    E --> G["Observable staged counts"]
    F --> H["Committed catalog / indexed queries"]
    H --> I["Paging 3 + Compose"]
    H --> J["Media3 playback / on-demand episodes"]
    G --> I
```

- Xtream TV, movie and series generations activate independently; mixed M3U catalogs activate together. EPG is synchronized independently. A failed or cancelled generation should not replace the previous committed catalog.
- Import defaults to one catalog worker at a time across accounts. Network timeouts, Android scheduling constraints and parser limits apply. UI counters distinguish staged records from committed availability; no invented progress percentage.
- Room indexes and Paging 3 avoid loading an entire catalog for normal browsing. Series episodes are retrieved on selection. EPG uses paged channels and programme queries.
- Provider credentials and configuration remain in AES-GCM-encrypted local storage backed by Android Keystore. Sensitive media URLs, logos and descriptions are encrypted in database payloads using a wrapped data key. Catalog titles, categories and identifiers are ordinary SQLite metadata; the whole database is **not** encrypted.
- HTTPS is preferred; HTTP requires explicit per-source consent and remains unencrypted in transit. API redirects are restricted. XMLTV processing disallows external DTD resolution and internal entity declarations in the hotfix. Existing decompression/import limits remain.
- Account information is provider-reported, not a live guarantee. M3U sources may not expose expiry or connection limits. Unknown values stay unknown; zero maximum is not assumed to be unlimited.
- No application telemetry or advertising is intended. Future artwork and metadata requests must be opt-in/configurable with clear destination disclosure, no provider credentials in third-party requests, bounded caching and no mass enrichment during catalog import.
- The implementation is independent; architectural inspiration from M3UAndroid does not include copied GPL source. Any future third-party code or metadata integration requires license and attribution review.

See [Async catalog architecture](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/async-catalog.md) for generation, migration and storage details. Earlier architecture documents describe the original baseline and must not be mistaken for the current preview.

## Build and install

**Stack (preview):** Kotlin 2.1.21, AGP 8.7.3, Gradle 8.9, JDK 17, Android SDK 35, minSdk 29 (Android 10), Compose BOM 2024.12.01, Media3 1.5.1, Room 2.7.1, Paging 3.3.6, WorkManager 2.10.1, Coroutines 1.10.2, OkHttp 4.12.0 and KSP. Consult the branch's Gradle files for authoritative versions.

### GitHub Actions

1. Sign in to GitHub and open a successful run on the intended branch.
2. Download the `StreamCore-debug-apk` artifact ZIP and extract `app-debug.apk`.
3. Install on Android 10+; allow installation from the chosen installer if prompted.
4. Prefer installing over the existing installation. If signatures differ, **do not uninstall blindly**: uninstalling destroys local app data. Debug signing keys may vary between CI runners; persistent signing and encrypted export/restore are roadmap items. A successful Room migration is not automatically downgrade-compatible.

### Local development

Clone the existing private repository, not a new repository.

```bash
git clone https://github.com/onassau/StreamCore.git
cd StreamCore
git switch feature/async-catalog-v02

# JDK 17, Gradle 8.9, Android SDK platform 35 and build-tools 35.0.0 required
gradle --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# With a connected device or emulator (preview branch)
gradle --no-daemon :app:connectedDebugAndroidTest
```

A committed Gradle wrapper is not yet available; Gradle 8.9 is configured in CI. Android Studio can import and sync the project. Local core checks are available via `tools/check-core.sh`; historical core check reports are not a current CI coverage metric.

## Getting started

1. Open Connecties → Bron toevoegen. Select Auto, Xtream, M3U or Direct.
2. Paste a complete playlist link, or enter the server URL, username and password. For recognized Xtream links choose **Gebruik als Xtream-login**. The parser preserves ports, server subpaths and URL-encoded credentials. Do not share real links or credentials in issue reports.
3. Save the source and observe live counters. A new category becomes available after activation; previous committed items remain available during refresh.
4. Browse Movies, Series or TV, use source/group filters, search and favorite items. Series details load episodes on demand.
5. Refresh EPG separately after TV import; provide an optional explicit XMLTV URL or use the provider-derived guide URL. The hotfix passed basic physical-device verification; wider EPG accuracy checks remain open.
6. Refresh provider account status independently when available. Use the source menu to cancel an active import or manage sources.

## Functional roadmap

**Priority:** M = Must, S = Should, C = Could. These are planned capabilities, not promises of delivery on a date. Versions below are milestone targets, not already published releases. Security, tests, migration and documentation are required throughout. Scope may be subdivided into patch/minor releases after acceptance.

### v0.1 — Proof of concept (completed as historical milestone)

- [x] Native Android/Compose shell, five destinations, source management and account metadata.
- [x] Xtream/M3U/direct source adapters, initial media catalog, Media3 wiring and basic EPG.
- [x] Android build pipeline and first installable alpha.
- [x] Initial physical-device test identified catalog crash; 0.1.1 introduced interim streaming/chunked encrypted storage.

### v0.2 / v0.2.1 — Async Catalog Engine & stabilization (historical)

- [x] Streaming parsers, bounded Flow, WorkManager, Room generation-based batch imports, live counters and Paging 3.
- [x] Credential-safe storage, migration, pasted Xtream URL conversion, basic search and favorites.
- [x] CI unit tests/lint/APK, emulator integration and synthetic 100k-record test.
- [x] Reported device import of 90,551 media items and sampled movie/series/live playback.
- [x] XMLTV compatibility hotfix, parser security fixtures, account metadata refresh and attempt timestamp improvements; CI passed.
- [x] **M** Retest actual provider EPG import, current-day display/search and channel launch (v0.2.1). Wider date/time and channel-mapping validation remains open.
- [x] **M** Verify UI tab switching during active import and cancellation without losing the committed catalog (owner-reported PASS).
- [ ] **M** Validate multi-provider accounting, source edit/delete, HTTP consent and provider connection release after stopping playback.
- [ ] **S** Profile actual peak heap, import duration, database size and power usage on representative devices; add redacted diagnostics for failures.

**Exit:** remaining focused UAT completed or explicit documented acceptance of residual risks, no critical regression, same-commit CI and emulator tests green; reviewed merge only after owner approval.

### v0.3 — Advanced Media Player & playback usability (scope agreed)

The owner has limited this milestone to the first advanced-player implementation on [feature/advanced-player-v03](https://github.com/onassau/StreamCore/tree/feature/advanced-player-v03). Both CI workflows passed on application commit [037d38e](https://github.com/onassau/StreamCore/commit/037d38eb036401d96ca36ab69c4dcb09cc97bbd0): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49433809630), [integration](https://github.com/onassau/StreamCore/actions/runs/49433809510). [APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49433809630/artifacts/16831235139) is available. Owner-reported UAT is complete: 12 PASS, 1 PARTIAL (stream diagnostics). Screenshots show working multi-language audio/subtitle selection, language settings and next-episode countdown. Resolution and codec details are visible but FPS and bitrate are missing on the sampled stream. The v0.3 APK retains the old icon and debug signing and is unchanged. The owner requested a separate fourth Stream action. This follow-up is a v0.3.1-alpha patch on the existing v0.3 branch; v0.4 starts only after successful patch validation.

- [ ] **M** Embedded audio/subtitle selection by language and track number, supported status, forced/SDH labels, subtitles off and saved default languages.
- [ ] **M** Hidden left/right quarter brightness and media volume gestures, central horizontal seek, double tap +/-10 seconds and seek bar for seekable media.
- [ ] **M** Fullscreen, automatic or locked orientation, fit/fill/zoom, screen lock and VOD playback speed.
- [ ] **M** Bounded network reconnect, manual retry, useful error state, safe player release and existing connection checks.
- [ ] **M** Next episode with cancellable five-second countdown, periodic VOD position saving and basic stream diagnostics (resolution, codecs, FPS, reported bitrate and retries).
- [ ] **M** Preserve existing catalog, EPG, encryption, provider and Media3 behavior.

**Exit:** successful same-application-revision Android CI and integration workflows, downloadable preview APK and device acceptance of the agreed player scope. Existing regression tests and security controls must remain intact.

Deferred player enhancements are planned for v0.10; see below.

Persistent APK signing ([issue #1](https://github.com/onassau/StreamCore/issues/1)) and EPG usability ([issue #2](https://github.com/onassau/StreamCore/issues/2)) are explicitly deferred by the owner. Signing remains necessary before a stable release, but is not a gate for the v0.3 debug preview. No change to key custody or signing workflow is authorized here. Existing update/reinstall limitations remain.

### v0.3.1 — Stream diagnostics correction (accepted)

- [ ] **M** Separate Stream diagnostics from display/player settings; show source-reported FPS/bitrate when available, measured renderer FPS and recent transfer speed separately, with explicit unknown values. Implementation committed to [feature/advanced-player-v03](https://github.com/onassau/StreamCore/tree/feature/advanced-player-v03) ([c7927a2](https://github.com/onassau/StreamCore/commit/c7927a285e458ae72a1110eb45c19c1cec22ead5)); versionCode 6. Preserve player behavior and existing tests/security.
- [x] **M** Android CI and integration passed on patch commit c7927a2; [download APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49440297855/artifacts/16833248892). [CI](https://github.com/onassau/StreamCore/actions/runs/49440297855) and [integration](https://github.com/onassau/StreamCore/actions/runs/49440297843). Owner explicitly accepted on 2026-12-15.

**Exit:** met; owner accepted the Stream panel.

### v0.3.2 — Automatic immersive landscape (CI verified)

- [x] **M** Hide Android system bars automatically during landscape playback, including rotation and entry in landscape. Portrait fullscreen remains manual. Restore normal bars on leaving playback or returning to portrait. Implemented in [f02884b](https://github.com/onassau/StreamCore/commit/f02884bf32741d6fdcbcd56e31bde6fb298a80d8). VersionCode 7.
- [x] **M** Add regression coverage for fullscreen orientation policy; preserve existing player, catalog, tests and signing.
- [x] **M** Android CI and integration passed on f02884b; [CI](https://github.com/onassau/StreamCore/actions/runs/49444117322), [integration](https://github.com/onassau/StreamCore/actions/runs/49444117325), [APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49444117322/artifacts/16834193511). Direct download published in README and CHANGELOG.md.

**Exit:** met: successful CI/integration and verified APK. Owner waived a separate physical-device retest, not the automated quality gates. The dormant v0.4 branch must not be used as a release source; start v0.4 from the validated v0.3.2 revision. No force-push or branch deletion is needed now.

### v0.4.0 — Catalog Management & Branding (CI verified)

- [x] Nine sort modes, searchable group picker, persisted browse preferences.
- [x] Hierarchical source/type/country/group/item visibility, country overrides, hidden management, selective TV/Movies/Series/EPG sync.
- [x] Non-destructive Room v1→v3 migration and integration tests.
- [x] Approved 192×192 logo as adaptive launcher icon and About artwork. Full-resolution master and device visual check remain open.
- [x] [CI](https://github.com/onassau/StreamCore/actions/runs/49448722324), [integration](https://github.com/onassau/StreamCore/actions/runs/49448722397), [APK](https://github.com/onassau/StreamCore/actions/runs/49448722324/artifacts/16838055023) on 03a279e. Physical UAT identified country labels incorrectly classified as Unknown; v0.4.1 includes the correction.

### v0.4.1 — Region hierarchy and manual ordering (CI verified)

- [x] Implement per-provider/media-type country/region ordering, group order within region, item order within group; manual sort mode, reset and stable identities.
- [x] Correct region inference for common IPTV Unicode separators and explicit country/language/Adult/Multi labels; expandable region headers, filtering, bulk visibility and overrides. Room v4→v5 adds an indexed region table populated by a Kotlin classifier and rebuilds views. Direct eye toggles at region, group and item levels; long press for inheritance. Explicit Unknown rules remain scoped to Unknown. Actual provider separator codepoints and device retest remain pending.
- [x] [CI](https://github.com/onassau/StreamCore/actions/runs/49453355743), [integration](https://github.com/onassau/StreamCore/actions/runs/49453355827), [APK](https://github.com/onassau/StreamCore/actions/runs/49453355743/artifacts/16839047312) on 613e596. Migration, parser and hierarchy regression tests passed.

### v0.4.2 — Grid layout (CI verified)

- [x] Switch list/grid per tab/source, three card densities, adaptive columns and paged items. Movies/series use portrait cards; TV uses compact logo cards. Existing provider artwork or placeholders only; richer posters/metadata remain v0.5. Secure, bounded image loading.
- [x] [CI](https://github.com/onassau/StreamCore/actions/runs/49455025170), [integration](https://github.com/onassau/StreamCore/actions/runs/49455025320), [APK](https://github.com/onassau/StreamCore/actions/runs/49455025170/artifacts/16839258741) on b29c673. Existing tests and new UI/artwork policy tests passed.

### v0.4.2.1 — Browse filter hotfix

- [x] Default provider-added newest first; retain saved sort choices. Expandable country/region group picker, bulk browse-only eye toggles and persistent exclusions; preserve provider visibility and manual ordering.
- [x] Collapse source, favorites, group and sort controls into a single fine-tune panel; show an active-filter summary when collapsed. EPG uses the same source panel. Keep list/grid directly accessible.
- [x] Catalog management settings gear contains separate confirmed reset actions and help; direct visibility and ordering controls remain in the hierarchy.
- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49458888423) passed; [integration](https://github.com/onassau/StreamCore/actions/runs/49458888465) passed on 92eaf03. [APK](https://github.com/onassau/StreamCore/actions/runs/49458888423/artifacts/16842018450). Device UAT pending.

### v0.4.3 — Advanced filters & smart search (CI verified)

- [x] Normalized catalog title search, release-year bounds, rolling 24-hour/7/30/90-day provider-added filters; persistent per-source/type selections and contextual reset. Missing dates are not fabricated. Explicit provider date first; conservative title-year fallback.
- [x] EPG independent source/country/group selection, normalized channel and programme-title search scoped to the selected day, matching programme cards and correct empty state.
- [x] Series collapsible seasons, quick contents/jump, structured numbers first and multilingual title-pattern fallback, specials/unknown sections, shared next-episode ordering.
- [x] Non-destructive schema 5→6→7 migrations, bounded title/year backfill, combined filter, migration, parser, UI and 100k catalog regression coverage.
- [x] [Android CI](https://github.com/onassau/StreamCore/actions/runs/49466568105), [integration](https://github.com/onassau/StreamCore/actions/runs/49466568115), [APK](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223) verified on f8120d5 (versionCode 12). Lint clock correction retains all multilingual tests.
- [ ] Physical device acceptance: search, dates, EPG day/region/programme search, season navigation, layout/filter persistence and actual responsiveness. No measured latency claim.

Deferred beyond these releases: safe sync schedules, global search, saved presets, custom groups, duplicate/version grouping, index tuning, provider priority, incremental updates, expiry alerts, optional exclusion during import and configured failover. Import statistics move to v0.10.x per owner. No change to signing or issues #1/#2.

### v0.4.3 — First non-debug distribution (published)

- [x] Dedicated release branch, versionName 0.4.3, versionCode 13, release-page copy, R8 optimization, versioned APK names and size comparison.
- [x] Preserve source and earlier preview artifacts; prepare non-debug build and separate signing/publication workflow.
- [x] Verify same-commit Android CI, release unit/lint/package checks and integration.
- [x] Owner provisioned permanent signing key, password and pinned SHA-256 certificate. Local encrypted backup created and compared successfully; off-device storage confirmation remains open.
- [x] Owner dispatched [signed release workflow](https://github.com/onassau/StreamCore/actions/runs/49534504811); build, sign, fresh-install and publication succeeded. Tag v0.4.3 points at 6a2ae24d95683ef5d258b6c39404cae3f85fc6a0.
- [x] Update README, current-release badges and changelog to exact verified release URL.
- [ ] Physical acceptance of release and subsequent signed upgrade with data preservation; issue #1 remains open.
- [ ] Modernize deprecated Node.js 20-based GitHub Actions (including setup-java v4) in a separately tested maintenance change.

Store distribution preparation: [requirements and metadata checklist](store-publishing.md). Publisher oNassau, support onassau@vannassau.online, free distribution and MIT licensing confirmed. Play target API 36 migration, third-party license/asset review and explicit authorization to make source public for F-Droid remain separate gates. Website and privacy policy URL pending. No store submission authorized.

### v0.4.4 — Artwork compatibility (owner accepted; not signed/published)

Owner reported Movies posters displaying placeholders in signed v0.4.3; Series, TV and EPG artwork still works. Owner subsequently confirmed that the same signed v0.4.3 installation displayed movie posters again after Movies synchronization, with screenshots. Physical poster retest passed. Exact cause not established; owner subsequently accepted v0.4.4 explicitly on 2026-12-15. Specific additional physical test evidence was not supplied. Candidate 4f175925603bbb1195675e3662ec02adf4001196 on release/v0.4.4, versionCode 14.

- [x] Import up to three distinct valid movie artwork URLs from provider-supplied aliases; encrypted backward-compatible storage and bounded on-error fallback.
- [x] Allow at most three same-origin redirects without cross-origin requests, HTTP downgrade, added credentials or disk caching. Retain all other artwork limits.
- [x] Regression tests for aliases, URL policy, redirects and encrypted payload round-trip. No Room schema migration.
- [x] Same-commit Android CI, release build and integration (candidate 4f17592; no signed publication).
- [x] Owner confirmed Movies artwork recovered in v0.4.3 after synchronization; v0.4.4 subsequently accepted by owner.
- [x] Verify accepted artwork changes integrated into metadata development with same-commit CI/integration. No separate signing/publication authorized.
- [ ] First signed in-place upgrade and data preservation acceptance remain open (issue #1). Keep versionCode monotonic; reserve 15 or higher for v0.5.0.

### v0.5.x — Rich Media Library (planned)

Release increments must preserve the owner-accepted v0.4.4 application changes (4f175925603bbb1195675e3662ec02adf4001196), while the signed upgrade baseline remains v0.4.3 (6a2ae24d95683ef5d258b6c39404cae3f85fc6a0). VersionCode starts at 15 or higher following the v0.4.4 hotfix. No functional merge to main, retain the established release signing identity, and no real provider credentials or user catalog data in tests. Each increment needs same-commit Android CI, integration, an APK and publication before the next release.

#### v0.5.0 — Metadata Foundation (in development)

Owner requested an AntiFeature-free F-Droid candidate plus optional external metadata functionality. Choose provider-neutral Core with a separate companion APK rather than hard-coupled external services in Core. Both independently usable/signed; actual F-Droid review required. No provider-specific names, branding, endpoints, SDKs, package identifiers, promotion or attribution in Core. See [Core neutrality and support design](core-neutrality-and-support.md). Public source requires separate owner permission.

- [x] Review official F-Droid AntiFeatures/inclusion rules and official companion API FAQ, authentication, rate limiting, search and attribution requirements. Actual registration terms, image/cache rights and approved logo/attribution still require review before activation.
- [x] Provider-neutral versioned Activity-result protocol; explicit user selection and confirmation; title/type/year/language only, no source credentials or stream URL. No exported host service, shared UID, dynamic loading or blanket package visibility.
- [x] Separate encrypted Room metadata cache (7 days, max 1,000 records, per-item removal); original database unchanged. Core supports manual approved matches and local provider metadata in long-press movie/series dialog; playback remains one tap. Cache expiry is not a license determination.
- [x] Initial companion project under addons/, independent package/build, HTTP adapter with bounded response, no redirects, bearer auth and 429 backoff; fake network tests. Review-only activity validates requests; network and token collection intentionally disabled until terms/attribution gates.
- [x] Same-commit Android CI, optimized release build, integration and standalone companion compilation/tests passed on 7273a79. [Verified Core debug artifact](https://github.com/onassau/StreamCore/actions/runs/49542586351/artifacts/16881062966); not a signed APK.
- [ ] Finalize approved logo and attribution in companion and presentation within Core, privacy policy/data flow disclosure, encrypted token storage, language selection, explicit real lookup/result selection, cancellation, negative caching, global cache reset.
- [ ] Verify end-to-end companion request/response, no requests without user action, no runtime dependency on companion and no external metadata calls in clean Core; physical UAT and signing upgrade. F-Droid source/dependency/license/AntiFeature review and separate store submission.
- [x] Accepted v0.4.4 artwork changes and regression tests integrated; both workflows passed on e5adfa1.
- [ ] Exit: verified v0.5.0 APKs and accurate distribution documentation. No bulk enrichment.

[Architecture and IPC contract](metadata-extension.md).

#### v0.5.1 — Rich Visual Library (automated verification passed)

[Development source](https://github.com/onassau/StreamCore/commit/d4a2ac273b6288fddca046590781e5ad721c1ed7) · versionCode 17. Local card rendering implemented; no live external service activation or verified distributable yet.

- [ ] Enriched poster/title/year/rating/vote-count cards in list/grid; provider artwork fallback, safe bounded cache and missing-value handling. Respect visibility, filters, ordering and density.

#### v0.5.2 — Media Detail Pages (automated verification passed)

[Verified detail-page source](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c) · versionCode 18. Both workflows passed. Physical UAT and live API remain pending.

- [ ] Movie/series detail views, direct play and favorites retained, overview, genres, runtime, original language, certification, backdrops and season/episode metadata.
- [ ] Available provider versions based on verified local match identities, never on an external streaming availability assertion.

#### v0.5.3 — Metadata Filters (automated verification passed)

Active development: [feature/metadata-v053](https://github.com/onassau/StreamCore/tree/feature/metadata-v053) (v0.5.3-alpha, versionCode 19, [source 2c3988a](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5), CI pending).

v0.5.3-alpha (versionCode 19) implements persistent local metadata filters within Movies/Series fine-tune: genre, minimum rating/votes, runtime range, original language and region-qualified certification. Approved non-expired cache data only; all active predicates must match. Existing visibility, sources, search, ordering and paging retained. New approved records carry an encrypted local identity; legacy records are resolved via bounded local identity projections. Single bound token parameter avoids SQLite variable-count limits. No external API or new dependency; no database schema migration. Android CI/integration, physical acceptance and large-catalog device performance remain pending.

![Local approved metadata filtering flow](diagrams/metadata-filters.svg)

- [ ] Optional cached-metadata filters for genre, rating, minimum vote count, runtime, language and certification within existing fine-tune panel. Explicit unknown handling, no unbounded network fetching.

#### v0.5.4 — Extended Metadata (Core automated verification passed)

Active development: [feature/metadata-v054](https://github.com/onassau/StreamCore/tree/feature/metadata-v054) (v0.5.4-alpha, versionCode 20, [source 78f2aa0](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619), CI pending). Parent v0.5.3-alpha remains under independent verification.

v0.5.4-alpha (versionCode 20) implements Core-side extended metadata: cast, crew, production companies, related titles, trailer descriptions, opaque external references, and manual title/year refresh and match replacement. Optional bounded JSON is encrypted in the existing cache and backward compatible. Related titles use a bounded, user-initiated local candidate search. Trailer opening uses a separate generic chooser action after consent; no URL or external ID is consumed or passed. No operational trailer handler or live external API is supplied yet. Additional providers, secure companion credentials and attribution review remain open.

![Extended metadata trust boundaries](diagrams/extended-metadata.svg)

- [ ] Verify implemented Core-side cast/crew, descriptive trailers, similar-title local candidates, production companies, opaque external IDs, manual metadata refresh and match correction; operational trailer handler remains open.
- [ ] Additional metadata providers only after privacy/license/cost review.

**Exit:** no 90k-request enrichment sweep; image failures never block playback; match ambiguity visible; proper add-on-local attribution and API credential handling. External services optional; commercial rights separate. Streaming availability data must satisfy applicable attribution without violating Core neutrality; otherwise omit the integration. Discovery lists remain v0.7; watch history remains v0.6.

### v0.6 — Personal Library & watch state

- [ ] **M** Recently watched, resume/Continue Watching, watchlist, favorites, watched/unwatched filters and poster progress indicators.
- [ ] **M** Store position, duration, last played, completion state and stable episode identity; persist across restart and source refresh, handle unknown duration.
- [ ] **M** Completion engine: reliable credit markers take precedence; otherwise configurable heuristic (initial proposal: 90% watched or final five minutes for sufficiently long content, adjusted for short episodes). Manual watched/unwatched, reset, replay and remove-from-history controls.
- [ ] **M** Series progress and next unplayed episode; auto-next must respect connection and user settings.
- [ ] **S** Per-profile history/preferences, parental PIN and age filters, watch statistics and individual history deletion.
- [ ] **S** Encrypted configuration/history export and restore; no plaintext credential exports by default.
- [ ] **C** Opt-in independent watch-state sync extension after privacy/license review; conflict resolution and offline-first behavior.

**Exit:** credit heuristic tested for short/long/unknown duration, watch state not incorrectly marked on seek or failed playback, old positions migrate and profiles remain isolated.

### v0.7 — Discovery Engine

- [ ] **M** Separate Discover section within Movies/Series; presets: Popular, In Theatres, Coming Soon, New Releases, Top Rated, Hidden Gems, Critically Acclaimed, New on Streaming; TV: Airing Tonight, New Series, Returning This Week, Currently Airing, completed series.
- [ ] **M** Filters: watched/unwatched/all, local availability, genres, original language, release dates and type (theatrical/digital/TV etc.), country/region, certification, score range, minimum vote count, runtime range and keywords.
- [ ] **M** Sort by popularity, rating, release date and title, ascending/descending where supported; clear all, presets and saved preferences.
- [ ] **M** Generic streaming service and regional availability filters (only where licensed data exists via a separate extension); distinguish metadata availability from local provider availability.
- [ ] **M** Click a discovery result to populate the correct Movies/Series local search, preserving title/year; show available versions rather than implying all discovery items can play.
- [ ] **S** Match metadata IDs/title/year to local catalog automatically with ambiguity handling; filter available-only without sending the entire local catalog externally.
- [ ] **S** Release calendar with list/calendar toggle, date navigation and jump-to-today; actors, directors, production companies, providers and further discover API filters as supported.
- [ ] **S** Detail pages, local watchlist integration, optional notifications for newly available matching media.
- [ ] **C** Recommendations based on local preferences with explainable criteria; opt-in remote enrichment only.

**Exit:** correct distinction between discovery and available content, predictable filters/paging, bounded API calls, privacy and attribution reviewed, graceful offline mode.

### v0.8 — Support StreamCore (voluntary donations)

- [ ] Native, optional, localized support invitation with a subtle local coffee animation; no interrupted playback or repeated prompts.
- [ ] Generic support page in external browser after deliberate action; no payment SDK, tracking, ads, paid features or checkout inside Core. Donation destination requires owner approval and store review.
- [ ] Local-only dismissal/animation preferences, accessibility, reduced-motion and offline tests; no invented payment confirmation.

**Exit:** support is entirely optional, non-invasive and policy-reviewed; Core remains free and fully functional. See [support design and acceptance criteria](core-neutrality-and-support.md).

### v0.9 — Release preparation

- [ ] **M** Android TV layout, D-pad focus/navigation, remote playback controls and adaptive phone/tablet/foldable UI; consider scope split if TV requires a separate target.
- [ ] **M** Stable signing, encrypted backup/restore, schema migrations, update testing from supported releases, reproducible build instructions and documented rollback.
- [ ] **M** Accessibility, offline/error recovery, battery/network behavior, large-catalog benchmarks and security review.
- [ ] **M** Release artifacts, changelog, SBOM, checksums, license/attribution, support and known limitations.
- [ ] **S** Final UX polish, localization, profiles and optional extensions not already completed.

**Exit:** release preparation passes agreed functional, security and performance gates with no unresolved release-blocking defects; final release-candidate validation follows v0.10.

### v0.10.x — Player and engineering refinements (deferred)

- [ ] Extended import statistics by source/type: last attempt, success, duration, imported counts and sanitized errors. Safe scheduling and diagnostics can be evaluated separately.

- [ ] Picture-in-Picture.
- [ ] Subtitle styling, subtitle delay and audio sync where supported.
- [ ] Configurable buffer presets and hardware/software decoder preferences.
- [ ] Extended diagnostics (dropped frames, connection timing and measured throughput).
- [ ] Intro/recap/credit skipping with reliable markers; configurable seek interval and additional aspect-ratio modes.
- [ ] Optional external player, casting and sleep timer after privacy and compatibility review.

**Exit:** agreed refinements validated, full release-candidate regression and security checks repeated. Optional items may be deferred further by the owner.

### v1.0 — Stable Release

- [ ] **M** Owner-approved production scope; full agreed UAT, regression suite and documented provider/device compatibility.
- [ ] **M** Stable versioning, migration/backup strategy, security maintenance process, signed release pipeline and release notes.
- [ ] **M** Maintainable codebase and documented operating limits; no unreviewed critical/high security issue or silent data-loss path.

Optional items do not automatically block 1.0 unless promoted to Must by explicit scope decision.

### v1.1 — Advanced Live TV & EPG (post-v1.0; optional extensions where appropriate)

- [ ] **M** True time-aligned EPG grid with sticky channels/time, Now & Next, quick zap, previous channel and favorite channels.
- [ ] **M** Stream reconnect, channel change releases previous connection, no bypass of account quotas.
- [ ] **S** Programme search, EPG offset/timezone, multiple guide sources, manual channel mapping, mapping confidence and stale-guide indication.
- [ ] **S** Reminders, catch-up/archive and timeshift when provider and permitted playback capabilities support them.
- [ ] **C** DVR and scheduled recording if authorized; storage controls and connection accounting. Multiview only within source quotas and device resources.

**Exit:** plain/gzip EPG fixtures, timezone/DST and mapping tests, physical-provider guide and channel-switch acceptance, resource/connection lifecycle validation.

DVR, scheduled recording, timeshift and multiview may be separately installable extensions; basic TV and EPG stay in Core. No new v1.0 blocking scope.

## DevSecOps and engineering maturity roadmap

![Risk-based CI/CD overview](diagrams/ci-pipeline.svg)

[Visual documentation index](diagrams/README.md) · [CI/CD policy and quality gate matrix](ci-policy.md)


Owner approved [risk-based CI/CD](ci-policy.md) on 2026-12-15; implemented on the active development branch at 00b8221. Initial full adoption validation passed. Risk-based CI adoption at [00b8221](https://github.com/onassau/StreamCore/commit/00b8221d3b83eed33e46b2df7e57281b8088b6e1) passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49578974174) and [integration](https://github.com/onassau/StreamCore/actions/runs/49578974209). Subsequent docs-only checks at [2548904](https://github.com/onassau/StreamCore/commit/2548904cd9e13f3c12a31e671212862c433a62e7) passed [CI](https://github.com/onassau/StreamCore/actions/runs/49581571158) and [integration orchestration](https://github.com/onassau/StreamCore/actions/runs/49581571021); not new APK evidence. Main's older-source documentation portal ignores documentation-only pushes/PRs; historical release branches unchanged.

Security and engineering quality progress in parallel with functional development. Stages below are internal planning levels, not an external maturity certification or a claimed score. Prefer repository-native and local/free tools; do not activate paid services or transfer private code without approval.

| Capability | Current evidence | Target |
| --- | --- | --- |
| Private repository, branch separation | Active | Preserve least privilege and no unreviewed merge |
| GitHub Actions Android CI | Active: unit tests, Lint, debug APK | Required checks on reviewed changes |
| Android emulator integration | Active on preview, 100k synthetic catalog and crypto/XMLTV fixtures | Required device regressions and explicit test reporting |
| Local status badges | README links added | Verified release snapshots with links to exact runs; avoid false green badges |
| Coverage / static analysis | Not integrated | Kover, Detekt, KtLint, enforce baseline and ratchet |
| Secret and dependency scanning | Not integrated | Gitleaks, OSV/appropriate dependency scanning, Dependabot |
| Central quality dashboard | Not integrated | Optional SonarQube Cloud only after private-repo plan/privacy review |
| Governance / backlog | Partially documented | ADR, SECURITY, AGENTS, CONTRIBUTING, templates, labels, CODEOWNERS |
| Release automation / SBOM | Debug artifact only | SemVer tags, signing, CycloneDX SBOM, checksums and changelog |
| Supply-chain assurance | Planned | Pinned actions, verified dependencies, provenance where available |

### M0 — Working foundation (current)

- [x] Private GitHub repo, Kotlin/Gradle configuration, baseline and isolated feature branch.
- [x] CI builds with JDK/SDK configuration, unit tests, Android Lint, APK and report artifacts.
- [x] Separate Android integration workflow on feature branch.
- [x] UAT documentation, 100k-record database fixture, authenticated encryption and XMLTV security fixtures.
- [x] Status badges and branch-specific build/download documentation.
- [ ] Record all outstanding acceptance issues in a structured backlog; temporary CI repair automation is operational tooling, not a required check or assurance guarantee.

### M1 — Repeatability and repository governance (next parallel work package)

- [ ] Commit Gradle wrapper with verified wrapper JAR/distribution checksum; pin versions and document toolchain.
- [ ] Add CONTRIBUTING.md, AGENTS.md, SECURITY.md, CHANGELOG.md, CODEOWNERS, architecture decision records (ADRs), support/bug reporting instructions. MIT project license selected; third-party license and asset review pending.
- [ ] Add bug/feature/security issue workflows and PR template with acceptance, risk, data migration, test evidence and rollback fields; security reports handled privately.
- [ ] Establish labels: component, type, priority P0–P3, status, needs-testing, security and technical debt. Define triage/ready/done and linked acceptance criteria.
- [ ] Document branch naming, review expectations, SemVer/pre-release tags, protected baseline and change approvals.
- [ ] Use minimal GitHub token permissions, avoid persisted checkout credentials where unnecessary, pin third-party Actions to reviewed commit SHAs; review CI trigger and fork policy.
- [ ] Define signing-key custody, backup/recovery and rotation; never commit signing keys or provider/API secrets.

**Gate:** reproducible setup instructions, reviewable PRs, clear ownership and documented key handling.

### M2 — Measured quality and test automation

- [ ] Add Detekt for Kotlin correctness/style and KtLint formatting; baseline existing violations transparently and prohibit newly introduced violations. Do not weaken existing lint/tests.
- [ ] Add Kover unit coverage reports and thresholds; measure initial baseline before choosing enforceable thresholds. Distinguish unit coverage from instrumentation coverage.
- [ ] Publish HTML/XML reports as workflow artifacts; add GitHub-native job summaries and local/static documented metrics. Never show invented coverage.
- [ ] Expand JVM tests for parsers, ordering, identity, watch state and metadata matching; Android tests for Room migrations, paging, cancellation and recovery.
- [ ] Add synthetic/mock HTTP providers for malformed JSON/XML, gzip, redirects, timeouts, transport consent, rate limiting, account metadata and playback lifecycle.
- [ ] Add Compose UI tests, multiple Android API levels and performance benchmarks; track regression budgets from measured baseline.
- [ ] Optional SonarQube Cloud centralized maintainability/duplication/security analysis only after reviewing private-repo pricing, permissions and data handling. GitHub CI remains authoritative without it.

**Gate:** tests, lint, Detekt, KtLint and coverage check are independently visible, run successfully on proposed revision and become blocking after baseline approval.

### M3 — Security and software supply chain

- [ ] Gitleaks on commits and repository history with redacted findings; rotate exposed secrets rather than merely deleting them.
- [ ] Dependabot for Gradle and Actions updates (review changes, CI required, no uncontrolled automerge).
- [ ] Dependency/vulnerability scanning using OSV-compatible tools or suitable equivalent; track CVEs, exploitability, fix availability and expiry of accepted risk.
- [ ] Generate CycloneDX SBOM for runtime dependencies, check third-party license obligations and attribution.
- [ ] Gradle dependency verification/locking, action SHA pinning, minimal permissions and no secret-bearing logs/artifacts.
- [ ] Threat model provider input, untrusted playlists/XML, SSRF-like redirects, cleartext transport, credential leakage, external players, metadata APIs and local storage.
- [ ] Review Keystore lifecycle, backup exclusion, encryption integrity, redaction, cancellation safety and bounded input/response handling.
- [ ] Perform independent security review and document incident handling. GitHub advanced security/code scanning features may require paid private-repo entitlements; use free alternatives where adequate.

**Gate:** no leaked secrets, no unreviewed high/critical vulnerabilities, dependency and license review complete, documented exceptions with owner and expiry.

### M4 — Controlled delivery and operational readiness

- [ ] Require passing unit/lint/build and relevant emulator integration checks; expand required checks for quality/security after implementation.
- [ ] Configure branch protection/rulesets where supported for private repo; review before enabling to avoid locking out maintainers. No direct functional changes to main, no forced history rewrites.
- [ ] SemVer release automation for reviewed tagged commits, version-code monotonicity, changelog/release notes and private GitHub Releases.
- [ ] Sign distributable APK with persistent controlled key; publish SHA-256 checksums, SBOM, reports, tested commit and compatibility notes; debug artifacts clearly separate.
- [ ] Verify signature/update/rollback paths and encrypted restore on supported upgrade versions; fail-safe migrations.
- [ ] Add artifact provenance/attestations where available, retention policy, build reproducibility checks, release approvals and traceable acceptance evidence.
- [ ] Monitor dependency health and regression trends, maintain release runbook, issue triage and vulnerability response cadence.

**Gate:** signed release tied to reviewed commit and green required checks, artifact integrity verifiable, migration and release evidence complete.

### M5 — Continuous improvement

- [ ] Track lead time, deployment frequency (as applicable), change failure rate and recovery time only from actual data; avoid invented maturity percentages.
- [ ] Track real defect escape rates, build reliability, test flakiness, coverage trend, dependency remediation and measured performance budgets.
- [ ] Review architecture, license/privacy policy, threat model, roadmap priorities and residual risk periodically.
- [ ] Automate routine build failure investigation within constrained branches, preserve tests/security, escalate blockers and never auto-merge without authorized policy.

## Quality gates and Definition of Done

Current required process: Android CI and relevant emulator integration workflow successful for the same application revision; documented physical UAT for the release scope. Branch protection and new scanner/coverage enforcement are **not yet active**.

Proposed measurable targets (not present-day metrics):

| Gate | Target after baseline/implementation |
| --- | --- |
| Build / unit / lint / integration | All applicable checks pass; no skipped assertions to obtain green |
| Coverage | Establish measured baseline, ratchet toward ≥70% total unit line coverage and ≥80% new/changed code where measurable |
| Static analysis | No new blocking Detekt/KtLint/Lint findings; zero unresolved critical findings |
| Duplication / maintainability | ≤3% duplication on new code, A ratings where supported by selected analyzer |
| Secrets | Zero confirmed exposed secrets; redact logs and rotate if exposed |
| Dependency/security | No unresolved unaccepted critical/high vulnerabilities; 100% security hotspots reviewed if a hotspot analyzer is used |
| Performance | Preserve bounded batch/paging design; 100k synthetic regression and measured real-device budgets; no OOM/ANR in agreed scenarios |
| Data integrity | Interrupted refresh preserves last committed generation; migrations and restore verified; no credential disclosure |
| Release | Reviewed scope, signed APK, SBOM, checksum, release notes, known limitations and acceptance evidence |

A feature is done only when implementation, appropriate automated tests, security/privacy review, documentation, relevant physical UAT and CI evidence meet the agreed criteria. A green build alone is not functional acceptance. Exceptions must be explicit, risk-assessed, time-limited and owner-approved; do not silently lower thresholds or remove tests.

## Governance and documentation

- [Repository](https://github.com/onassau/StreamCore) · [Actions](https://github.com/onassau/StreamCore/actions) · [Issues](https://github.com/onassau/StreamCore/issues) · [Pull requests](https://github.com/onassau/StreamCore/pulls)
- [Original architecture and decisions](architecture.md) — historical baseline
- [Original acceptance checklist](acceptance.md)
- [Historical local core checks](core-test-results.txt)
- [0.1.1 sync hotfix](https://github.com/onassau/StreamCore/blob/main/docs/sync-hotfix.md)
- [0.2 async catalog design](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/async-catalog.md)
- [0.2 UAT results](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/uat-v0.2-2026-12-15.md)
- [0.2.1 EPG hotfix](https://github.com/onassau/StreamCore/blob/feature/async-catalog-v02/docs/epg-hotfix.md)

This README is the planning baseline, not a guarantee of implementation. Keep statuses, evidence links and version badges updated when milestones change. **Mandatory download publication rule:** every application version (major, minor, patch or hotfix) must have its own row in CHANGELOG.md only; the README retains only the current download and future roadmap, with a direct link to the latest verified non-expired APK artifact for that version. Verify application revision, applicable CI and integration outcomes and artifact availability before linking. Never use an unrelated APK or silently mark a planned version as downloadable; show — or unavailable until verified. Update the changelog, the top-level current-release download and the version badge together when a new build is published. Preserve previous version rows and mark expired links explicitly. No production signing or GitHub Release is implied by debug artifact publication. Report only sanitized diagnostics; do not commit real provider URLs, credentials, subscription IDs or screenshots containing them. Use authorized media sources and respect applicable rights and provider limits.

## Branch documentation governance

Every source branch must maintain a README, branch changelog, project snapshot and status badges that match its actual Gradle version and verified application revision. Keep immutable evidence links and identify debug artifacts, signed releases, deferred candidates and UAT separately. Update branch documents as part of each version's publication workflow; main is the project-wide product/documentation portal, not the current app-source baseline. Historical architecture and UAT records remain intact and clearly scoped. Do not copy a prior branch's current-version download/badges into a new branch. See [branch index and checklist](branches.md).

## Latest verification and independent companion acceptance

v0.5.3-alpha ([2c3988a](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5)): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49583969453) and [integration](https://github.com/onassau/StreamCore/actions/runs/49583969429) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49583969453/artifacts/16902429745).

v0.5.4-alpha ([78f2aa0](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619)): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49585926319) and [integration](https://github.com/onassau/StreamCore/actions/runs/49585926337) passed; [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49585926319/artifacts/16902806963).

Independent companion 0.1.1-alpha (versionCode 2) is implemented on [feature/companion-acceptance](https://github.com/onassau/StreamCore/tree/feature/companion-acceptance), source [d37ce25](https://github.com/onassau/StreamCore/commit/d37ce25b0472f61fcd3e23bfa0449bbd72fc28bf). Private UAT candidate: encrypted token storage, locally imported approved logo and review confirmation, explicit live search and result selection, selected detail fetch and optional bounded artwork, and a separate APK artifact. [New CI run](https://github.com/onassau/StreamCore/actions/runs/49590156210) in progress at last check. Core application source and version remain unchanged. No operational trailer handler or season-level episode fetching yet. Actual API terms must permit the host display/cache and artwork use with add-on-local attribution; if not, live use stays disabled. No public release authorized.

![Companion lookup acceptance flow](diagrams/companion-acceptance.svg)

Earlier pending statements describe historical development states and are superseded by this evidence.

## Owner-approved UAT-driven UX milestone v0.5.5

[Seamless Metadata Experience — implementation plan and acceptance criteria](seamless-metadata-plan.md), before v0.6. Owner approved. Headless IPC verified; intelligent matching implementation submitted.


v0.5.5.1-alpha source 5c16da9 passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49607974473) and [integration](https://github.com/onassau/StreamCore/actions/runs/49607974462); [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732). No new signed release or physical acceptance.

Core v0.5.5.2-alpha (versionCode 22) and independent companion v0.1.2-alpha (versionCode 3) on [feature/metadata-v055](https://github.com/onassau/StreamCore/tree/feature/metadata-v055), [source 6c330bf](https://github.com/onassau/StreamCore/commit/6c330bfbf26c56bc908d070852f5c48895ccf89e), implement explicit bound-service Messenger IPC v2, remembered signer-pinned service, owner pairing, Core-native search/selection, selected artwork and automatic save. CI pending. Automatic detail-open lookup, confident auto-selection, parallel thumbnail prefetch and playback-first redesign remain subsequent increments. Positive paired live UAT and timing measurement remain open.


[Headless IPC specification](headless-ipc.md)

![Headless IPC](diagrams/headless-ipc.svg)


## Current matching increment

v0.5.5.2-alpha / companion 0.1.2-alpha source 6c330bf passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49612311762) and [integration](https://github.com/onassau/StreamCore/actions/runs/49612311770). Prior verified debug ZIPs: [Core](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) and [companion](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915036608). Paired physical UAT pending.

Core v0.5.5.3-alpha (versionCode 23) and companion 0.1.3-alpha (versionCode 4), [source 0395b0b](https://github.com/onassau/StreamCore/commit/0395b0becdd508d2ee722352aadc3e006815f2a1), on [feature/metadata-v055](https://github.com/onassau/StreamCore/tree/feature/metadata-v055): automatic opt-in detail lookup, newest-first plausible matching, three parallel poster workers, selected artwork reuse, encrypted remembered match and refresh after cache expiry. No service-specific implementation in Core. CI and physical timings pending; 2–5 seconds is a target, not a measured result. Full playback-first redesign and stream tracks remain next increment.

[Matching specification](intelligent-matching.md)

![Matching flow](diagrams/intelligent-matching.svg)

## Experimental title cleanup

v0.5.5.3-alpha source 0395b0b passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49640538607) and [Android Integration](https://github.com/onassau/StreamCore/actions/runs/49640538440). [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711). [Companion 0.1.3-alpha debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16925928445). Physical UAT remains pending.

Experimental presentation-only iteration [v0.5.5.3-titleexp.1](https://github.com/onassau/StreamCore/tree/experiment/clean-media-titles), versionCode 24, [source 5e72454](https://github.com/onassau/StreamCore/commit/5e72454520605b10348b060ea8ac66816b783cdd). Shared conservative title-tag stripping extended across UI, preserving raw identity, existing matching, group filters and database schema. New [Android CI](https://github.com/onassau/StreamCore/actions/runs/49644176360) and [integration](https://github.com/onassau/StreamCore/actions/runs/49644176628) pending. Not merged into the active feature branch. Reserve versionCode 24 for this experiment.

[Specification](clean-media-titles.md)

![Clean titles](diagrams/clean-media-titles.svg)

## Playback-first development

Clean-title experiment 5e72454 passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49644176360) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49644176628). [Experimental APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Owner acceptance pending; not merged.

Core v0.5.5.4-alpha (versionCode 25) [source 581882b](https://github.com/onassau/StreamCore/commit/581882bf29bd6ae32a89cb8c52967ac36d9b3808) on feature/metadata-v055, based directly on regular 0395b0b: pinned playback action, local stream selection and confidence labels, observed audio/subtitle hints per stream, collapsible metadata, compact favorite icon. Companion 0.1.3-alpha unchanged. CI pending. No new stream probes or external Core services. Experimental title branch remains independent.

[Specification](playback-first-details.md)

![Playback-first details](diagrams/playback-first-details.svg)

## Owner acceptance and playback repair

Owner acceptance 2026-12-15: clean-title experiment 5e72454 with companion 0.1.3-alpha. 7/8 physical checks passed (Movies grid/list, Series/episodes, filters, metadata search, existing matches, favorites/playback). TV/EPG remains open; group-brand prefix handling requires separate conservative design. Owner accepted integration.

v0.5.5.4 failed both workflows due to conflicting Kotlin trackLanguage overloads. Companion passed. Repair v0.5.5.4.1-alpha, versionCode 26, [source 7b817c2](https://github.com/onassau/StreamCore/commit/7b817c2dba913c056adafc09e2a4db78aeb9fe80), renames the storage normalizer and merges accepted title changes while retaining playback-first UI. Combined CI pending. No new companion or database migration. Catalog-wide one-card-per-title grouping is now planned across v0.5.6–v0.5.9, distinct from existing local stream selection.

[Logical catalog entries plan](logical-catalog-entries.md)

![Logical entries](diagrams/logical-catalog-entries.svg)


## Progressive local identity index — revised design

Viewport-prioritized persistent local matching, optional constrained background continuation, grouped paging after browse filters, and opt-in additional detail variants outside soft filters. Hard visibility and source restrictions remain enforced. No catalog-wide external enrichment. Design only; [specification](logical-catalog-entries.md).

![Progressive local identity index](diagrams/logical-catalog-entries.svg)


CI-only repair at [a706561](https://github.com/onassau/StreamCore/commit/a706561f1a66cd1f89a1516c582829cf859fab10): v0.5.5.4.1-alpha, versionCode 26 unchanged. Original 7b817c2 passed debug build, lint, unit tests, neutrality, companion and integration; Android CI failed at artifact filename version validation (five numeric components). Shared fail-closed parser and early fixture/Gradle checks now support 3–6 components. New workflows pending; optimized release and new artifact not yet verified.


## Versioning convention (supersedes proposed nested version numbers)

New functional increments use sequential three-component versions: **0.5.6** (Progressive Media Identity Index), **0.5.7** (Grouped Catalog & Stream Selection), **0.5.8** (Configuration & Resource Management), **0.5.9** (Integration & Acceptance). Continue with 0.5.10, 0.5.11, etc. as needed. Optional maturity suffixes do not encode functional roadmap steps. Intervening application hotfixes consume the next available patch number and shift future targets if necessary. Existing 0.6.0 and later milestones stay unchanged; historical versions and artifacts remain intact. See [versioning policy](versioning.md).

## Progressive identity index — current implementation

Verified Core 0.5.5.4.1-alpha (a706561, code 26): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49656714205) and [integration](https://github.com/onassau/StreamCore/actions/runs/49656714178) passed. [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16935118991), [companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16934048760). Combined physical UAT pending.

Core v0.5.6 (versionCode 27) [source d2ac86d](https://github.com/onassau/StreamCore/commit/d2ac86d743cdf61a9f47d3e69011bc15653c59ab) on feature/metadata-v055: progressive local identity checkpoints and relationships, conservative same-title matching, persistent bounded queue, visible list/grid and detail priority, foreground-only runner, catalog migration 8→9 and strict three-component version policy. Companion 0.1.3-alpha unchanged. Tests submitted, CI pending. No new network requests. Grouped catalog and cross-filter selection remain v0.5.7; full storage configuration and background continuation remain v0.5.8; 100k full index measurements and UAT remain v0.5.9.

[Specification and tests](progressive-identity-index.md)

![Progressive index](diagrams/progressive-identity-index.svg)


Latest implementation revision 24d5ad1 further bounds legacy metadata evidence reads to eight cache BLOBs per chunk, retaining only compact keyed evidence. VersionCode 27 remains unchanged before first verified artifact; new CI pending.


Core 0.5.6, versionCode 27, exact revision [24d5ad1](https://github.com/onassau/StreamCore/commit/24d5ad1dc9f17b0d7398d76c33eff56cda18decd): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49670747200) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49670747198) passed. [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335); [test and lint reports](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941497124). Physical acceptance remains pending; screenshots alone do not identify installed build. No signed release authorized.


## Revised upcoming increments — owner UX feedback 2026-12-16

| Version | Scope |
| --- | --- |
| 0.5.7 | Grouped Catalog & Stream Selection; per-stream play/resume/episode actions; persistent local match confirm/reject review |
| 0.5.8 | TV Navigation & Browse UX: independent compact country/group menu, single selection, right-scroll dismissal and persisted state |
| 0.5.9 | Configuration & Resource Management (shifted from 0.5.8) |
| 0.5.10 | Integration & Acceptance (shifted from 0.5.9) |
| 0.6.0 | Personal Library & Watch History (unchanged) |

This schedule supersedes earlier planned 0.5.8/0.5.9 assignments; historical versions and artifacts are unchanged. Implementation and acceptance pending. See [TV and stream-card design](tv-and-stream-ux.md).

## Current implementation — grouped catalog

Core v0.5.7 (VersionCode 28), [source 27aa496](https://github.com/onassau/StreamCore/commit/27aa4964943c3d1d5058203931c0aa448df562f4), based on verified 24d5ad1: filter-first grouped SQL paging/counts; revalidated PMII publication; raw view toggle; per-stream play and compact source labels; explicit opt-in cross-filter versions; durable local confirm/reject/reset; schema 9→10. Companion 0.1.3-alpha unchanged. CI and physical acceptance pending; no TV menu or signed release. [Specification](grouped-catalog.md).

![Grouped catalog](diagrams/grouped-catalog.svg)

Next: 0.5.8 TV Navigation & Browse UX; 0.5.9 Configuration & Resource Management; 0.5.10 Integration & Acceptance.


## Owner feedback — grouping presentation and artwork (planned)

0.5.8 restores the automatically visible immersive backdrop in full details (regression from v0.5.4 to playback-first layout; keep compact chooser lightweight). 0.5.9 adds temporary Live SQL / Live UI / Deferred grouping presentation selector, using one PMII engine; 0.5.10 compares and removes unused experimental modes after owner decision. No version changes. Unsafe links and hard visibility always invalidate immediately. See [experiment and artwork design](grouping-presentation-experiment.md).


## Owner feedback — import performance and compact scores

0.5.8 includes an import-throughput investigation (reported v0.5.6 regression; PMII and sync share the catalog mutex, causality unproven) and shared compact catalog rating/vote formatting. Instrument and compare before optimizing; preserve full detail ratings and exact stored values. [Investigation and acceptance](import-performance-and-compact-scores.md).


Core 0.5.7 / VersionCode 28, commit [27aa496](https://github.com/onassau/StreamCore/commit/27aa4964943c3d1d5058203931c0aa448df562f4): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49677454396) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49677454346) passed. [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909). Physical UAT and import throughput investigation remain open; no signed release authorized.

## Current implementation — TV and import diagnostics

Core v0.5.8, VersionCode 29, [source 3b5929a](https://github.com/onassau/StreamCore/commit/3b5929a5c96b1c7c709e706b5e0ec8501be3511d), verified parent 27aa496. Persistent TV country/group menu with independent list/grid layout and right-pane scroll dismissal; compact ratings/vote counts; restored cached immersive backdrop; local opt-in import timings and sampled exact progress counts. Companion and Room schema unchanged. Synthetic 100k SQLite experiment: 391→49 COUNT queries; median COUNT time 969.5→130.3 ms, not an Android throughput benchmark. Android CI, physical UAT and controlled import A/B pending.

[Specification](tv-immersive-diagnostics.md)

![TV and import diagnostics](diagrams/tv-immersive-diagnostics.svg)

Next: 0.5.9 configuration, storage/cache and grouping experiment; 0.5.10 acceptance.


## Feature branch naming — owner convention 2026-12-16

Use `feature/v000-topic`: version first (numeric version components without dots for the current 0.5.x series), lowercase descriptive kebab-case topic second. Examples: `feature/v058-tv-navigation`, `feature/v059-resource-management`, `feature/v0510-integration-acceptance`. Create a separate branch from the verified previous application revision for every new functional version. Keep repair commits on the same unaccepted version branch. Read actual versionName/versionCode from Gradle; keep the version-specific README, changelog, badges, exact tested source and APK evidence aligned before completion. Preserve existing legacy refs and historical artifact URLs; no forced ref updates or renumbering. Do not start 0.5.9 until 0.5.8 is accepted for continuation. This is a documented Definition of Done, not yet an automated branch-name gate.

Active branch: [feature/v058-tv-navigation](https://github.com/onassau/StreamCore/tree/feature/v058-tv-navigation). Both original repair workflows passed at f047f07; physical UAT pending.


## Current implementation — resource management

Core v0.5.9, VersionCode 30, [feature/v059-resource-management](https://github.com/onassau/StreamCore/tree/feature/v059-resource-management), [source da659d1](https://github.com/onassau/StreamCore/commit/da659d10a6bc6d69c670c2363f7c88aa56ae02ee), verified application baseline f047f07 (canonical docs parent a5da1088). Temporary Live SQL / Live UI / Deferred grouping presentation, 25/50/100 MiB soft PMII budget with measured file/estimated index statistics, derived index reset retaining reviews, opt-in constrained local WorkManager queue continuation, seven-day freshness with retained encrypted metadata and trusted detail refresh. Catalog schema 10→11; companion 0.1.3-alpha unchanged. CI and physical acceptance pending; actual index footprint, device A/B, scroll stability and background energy measurements remain open.

[Specification](resource-management.md)

![Resource management](diagrams/resource-management.svg)

Next: v0.5.10 Integration & Acceptance; choose presentation strategy after comparison and remove experimental alternatives.
