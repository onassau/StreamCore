# StreamCore — Branch changelog

Branch: `feature/v0512-catalog-continuity` · v0.5.12 · versionCode 33.

Current verified build: [v0.5.12 debug ZIP](https://github.com/onassau/StreamCore/actions/runs/50326340195/artifacts/17240987924). [Companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/50326340195/artifacts/17240815133).

| Version | APK | Focus | Highlights |
| --- | --- | --- | --- |
| v0.1.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49418192456/artifacts/16822107264) | First working app | Initial player and provider setup |
| v0.1.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49421032183/artifacts/16825371661) | Sync fix | Streaming and catalog stability hotfix |
| v0.2.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49423092653/artifacts/16826460199) | Fast library | Background sync, live counters, database and paging |
| v0.2.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49426531185/artifacts/16827297535) | Stability ✅ | EPG works; 13/13 focused device tests passed |
| v0.3.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49433809630/artifacts/16831235139) | Better player | Audio/subtitle tracks, gestures, fullscreen, next episode; UAT accepted with diagnostics follow-up |
| v0.3.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49440297855/artifacts/16833248892) | Player fix ✅ | Separate Stream panel, improved diagnostics; CI and device acceptance passed |
| v0.3.2 | [Download](https://github.com/onassau/StreamCore/actions/runs/49444117322/artifacts/16834193511) | Fullscreen fix ✅ | Automatic immersive landscape; manual fullscreen in portrait; CI passed |
| v0.4.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49448722324/artifacts/16838055023) | Catalog management ✅ | Sorting, searchable groups, country visibility, selective sync, new icon; CI passed |
| v0.4.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49453355743/artifacts/16839047312) | Region hierarchy & ordering ✅ | Region recognition, expandable headers, direct visibility toggles and custom country/group/channel order; CI passed |
| v0.4.2 | [Download](https://github.com/onassau/StreamCore/actions/runs/49455025170/artifacts/16839258741) | Grid view ✅ | Adaptive list/grid, three densities, provider artwork, favorites; CI passed |
| v0.4.2.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49458888423/artifacts/16842018450) | Cleaner catalog ✅ | Default newest added, expandable country picker, bulk selection, collapsible search filters, settings menu; CI and integration passed |
| v0.4.3-alpha | [Download](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223) | Smart search & navigation ✅ | Normalized search, year/recent filters, EPG programme search and region filters, multilingual collapsible seasons; CI passed |
| v0.4.3 | [Signed APK](https://github.com/onassau/StreamCore/releases/download/v0.4.3/StreamCore-v0.4.3.apk) | First non-debug release ✅ | 5,039,231 bytes; versionCode 13; R8 optimization; pinned certificate and emulator installation passed; [release evidence](https://github.com/onassau/StreamCore/actions/runs/49534504811) |
| v0.4.4 | [Accepted debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49540487960/artifacts/16881430563) | Owner accepted (not signed/published) | CI/integration passed; owner accepted v0.4.4 on 2026-12-15; detailed device tests not recorded |
| v0.5.0-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49564953177/artifacts/16893074668) | Verified development preview | Core metadata protocol and local cache; accepted artwork compatibility; isolated review-only metadata adapter; CI and integration passed at e5adfa1; no signed release or active live external lookup | 
| v0.5.0-alpha.2 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49571659445/artifacts/16897776037) | Core neutrality & metadata settings | Neutral UI labels, language preferences, confirmed global cache reset and automated source/dependency/APK checks; both workflows passed |
| v0.5.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49574220036/artifacts/16897818025) | Rich Visual Library | Cached enriched title, year, rating, votes, bounded local poster and provider fallback; both workflows passed |
| v0.5.2-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49574247006/artifacts/16897422394) | Media Detail Pages | Generic extended details, backdrop, separate local versions and episode information; both workflows passed |
| v0.5.3-alpha | Pending CI | Advanced Metadata Filters | Approved cache filters before paging/count, persistent scope, exact local identity, no external lookup; pending verification |
| v0.5.4-alpha | Pending CI | Extended Metadata | Cast, crew, companies, related local candidates, descriptive trailers, opaque references and manual match correction; Core implementation pending validation; no operational trailer handler |
| v0.5.5.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732) | Media Identity Normalization | Both CI workflows passed; physical UAT pending |
| v0.5.5.2-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) | Headless IPC v2 | Both workflows passed; paired UAT pending |
| v0.5.5.3-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711) | Intelligent Matching & Poster Prefetch | Both workflows passed; physical UAT pending |
| v0.5.5.4-alpha | CI failed | Playback-first Media Details | Duplicate Kotlin trackLanguage overload |
| v0.5.5.4.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16935118991) | Compile repair and accepted clean titles | Both workflows passed at a706561; physical UAT pending |
| v0.5.6 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335) | Progressive Media Identity Index | Both workflows passed at 24d5ad1; UAT pending |
| v0.5.7 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909) | Grouped Catalog & Stream Selection | Both workflows passed at 27aa496; UAT pending |
| v0.5.8 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49684888562/artifacts/16948825398) | TV Navigation, Immersive Details & Import Diagnostics | Both workflows passed at f047f07 |
| v0.5.9 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16950822095) | Configuration & Resource Management | Both workflows passed at 4902ca8 after Room return-type repair; temporary grouping modes, soft budget, statistics, background work and stale metadata; physical UAT pending |

| v0.5.10 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16966728636) | Integration & Acceptance | Full CI and 52 instrumentation tests passed at 2baea17; comparative synthetic results recorded; owner choice and physical UAT pending |

| v0.5.11 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49946600308/artifacts/17069460275) | Seamless Catalog Experience | Fourth selectable presentation, nonblocking refresh, provisional count, targeted full variant counts, stable keys; physical UAT pending |

| v0.5.12 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/50326340195/artifacts/17240987924) | Catalog Continuity & Detail UX | Scoped invalidation, return anchor, compact stream cards and comparison, expanded view, viewport priority, opt-in enrichment; both CI workflows passed at 9b4e7e3; UAT pending |

Earlier rows are project history, not claims about additional features in this checkout. Debug artifact links expire. Official releases are separately signed. [Complete current changelog](https://github.com/onassau/StreamCore/blob/main/CHANGELOG.md).

## Independent companion

| Version | Status | Scope |
| --- | --- | --- |
| 0.1.1-alpha | CI pending | Secure token, explicit API lookup and selection, optional artwork, private acceptance APK artifact |

Companion 0.1.2-alpha (versionCode 3): independent bound service and authorization UI; separate debug APK pending CI.

Companion 0.1.3-alpha: parallel poster prefetch and opaque identity refresh; separate APK pending CI.


Owner acceptance 2026-12-15: Clean Media Titles v0.5.5.3-titleexp.1, commit 5e72454, with companion 0.1.3-alpha. Seven of eight device checks passed: Movies grid/list, Series/episodes, land/group filters, normalized metadata lookup, existing matches, favorites/playback. TV/EPG remains open: group-brand prefixes may survive; no broad deletion of channel names. Accepted for integration. [Tested APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Both experimental CI workflows passed.


CI repair (workflow only): original v0.5.5.4.1 commit 7b817c2 passed debug compilation, lint, unit tests, Core neutrality, companion and Android integration. Android CI failed at APK naming because the previous version regex allowed at most four numeric components; v0.5.5.4.1-alpha has five. Shared fail-closed version parser now accepts 3–6 numeric components with a safe optional prerelease suffix, checks fixtures and literal Gradle versions before Android jobs, and validates actual APK manifest version for both Core and companion. App versionCode 26 and application code unchanged. New workflow validation pending; no previous failed artifact presented as a verified APK.


## Previous version branch provenance

Canonical v0.5.8 development branch: `feature/v058-tv-navigation`. Exact verified application source: [f047f07](https://github.com/onassau/StreamCore/commit/f047f071fa3f3dc2998543d74709d424179283a1). [Android CI](https://github.com/onassau/StreamCore/actions/runs/49684888562) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49684888556) passed on that revision. [Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49684888562/artifacts/16948825398). Physical acceptance pending. This branch's documentation-only commit does not change application source. New branch CI is tracked separately.

## v0.5.9 verification — 2026-12-16

Initial source da659d1 failed Android CI and integration. [Repair 4902ca8](https://github.com/onassau/StreamCore/commit/4902ca8b7b76f993686e7956e79a6934e6d68fc4) adds the missing `Int` return type to Room DAO `matchCount()`; no tests or gates removed. [Android CI](https://github.com/onassau/StreamCore/actions/runs/49690570829) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49690570324) passed on the exact repaired application source. Debug build, lint, unit tests, compiled device tests, emulator integration, Core neutrality, companion validation and APK naming passed. Non-debug release validation was skipped by the risk-based workflow. [Core v0.5.9 debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16950822095) · [Companion 0.1.3-alpha debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16949174950). Physical UAT and release signing/upgrade remain open. No v0.5.10 work authorized. This documentation-only update does not modify the tested application source.

## v0.5.10 — Integration & Acceptance (in progress)

Owner authorized parallel development on 2026-12-16 while v0.5.9 physical UAT remains pending. Core 0.5.10, versionCode 31; companion unchanged. Baseline: verified application 4902ca8, documentation parent d11bdf1. All three presentation strategies remain selectable until measured results and owner decision. Added comparable synthetic catalog first-page/count timings on the existing 100,002-row fixture, plus loaded-window boundary regressions. No schema or runtime grouping behavior changes in this increment. Full CI passed; real-device measurements and owner decision pending. [Acceptance protocol](docs/integration-acceptance.md).

## Verified v0.5.10 evidence — 2026-12-16

Exact tested application source [2baea17](https://github.com/onassau/StreamCore/commit/2baea17cc13d4f6aeaa24eebee64c7aa9d0cd0dc): [Android CI #132](https://github.com/onassau/StreamCore/actions/runs/49726599719) and [Catalog Android integration #85](https://github.com/onassau/StreamCore/actions/runs/49726599585) passed. All applicable gates, including the optimized unsigned non-debug variant, passed. All 52 Android instrumentation tests passed. No source repair, removed tests, or disabled gates. [Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16966728636) · [unchanged companion debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16967015191) · [integration reports and logcat](https://github.com/onassau/StreamCore/actions/runs/49726599585/artifacts/16967032059). Physical UAT and signing remain separate. This documentation commit does not alter tested application or test source.

## v0.5.11 — Seamless Catalog Experience (development)

Owner device feedback: 59,053 physical movie streams; Live SQL and Deferred repeatedly replace visible cards with loading UI, Live UI stays visible but counts physical rows and partial cards. This is a release-blocking UX defect. Owner requests a fourth selectable strategy, no removal of the earlier three. Seamless uses physical paging independent of PMII, targeted validated relation projection with filter-respecting full eligible variant counts for loaded title buckets, physical representative keys and idle anchor repair, nonblocking refresh content, separate lifecycle-scoped provisional title-count snapshot, and moves raw/grouped control to resource settings when selected. The other modes, default and companion remain unchanged. No database migration or new dependencies. Full global deduplication beyond the bounded paging window and physical scroll/refresh acceptance remain open. PMII benchmark timer isolated. CI pending. [Specification](docs/seamless-catalog.md).

## v0.5.12 — Catalog Continuity & Detail UX

Owner UAT v0.5.11: Seamless continuous browsing, live deduplication, scroll and lazy artwork accepted for continuation; metadata fetch revoked unrelated relations, return anchor, detail bottom spacing, large stream cards, review context and density count inconsistency need repair. CI for application e2d1de2 passed ([Android](https://github.com/onassau/StreamCore/actions/runs/49946600308), [integration](https://github.com/onassau/StreamCore/actions/runs/49946600226)). All four modes retained. New increment scopes metadata evidence invalidation to exact active title bucket, retains fail-closed global fallback for unknown locators/legacy eviction/clear, scopes local review, adds return anchor restoration, normalizes display-only preferences out of query keys, compacts stream cards, adds original provider poster/title comparison with optional approved metadata reference, adds bottom breathing space and expanded single-column large grid with synopsis. When merging loaded cards prefer greatest visible fraction, then closest to viewport center, then first physical position. Retain winner for unchanged membership; no reorder on scroll alone. Optional visible-large-card enrichment is off by default, foreground, stationary viewport, one request at a time, known year and unambiguous or trusted remembered match only. Full CI passed on exact tested source [`9b4e7e3`](https://github.com/onassau/StreamCore/commit/9b4e7e3ba0010b6e4685f50b79101232cd2ad99d): [Android CI](https://github.com/onassau/StreamCore/actions/runs/50326340195) and [catalog integration](https://github.com/onassau/StreamCore/actions/runs/50326340127) (55 instrumentation tests; successful retry after transient KSP resolution failure). Debug/release-variant and companion builds, unit tests, lint, Core neutrality, source and artifact security gates passed. Physical UAT pending; no signed release or v0.6.0 authorization. [Specification](docs/catalog-continuity.md).

### Engineering security hardening (2026-12-18; no version increment)

- Add checksum-pinned Gitleaks and StreamCore-specific source/history scans, pre-upload APK/report gates and incremental CI-log auditing. Preserve existing tests, signing isolation and all four grouping strategies.
- Record completed Termux audit evidence (156 commits; 673 log/artifact archives, zero detected or incomplete). Periodic audit runtime remains separate from the verified active-branch CI gates. Debug APK verified; no signed release authorization.
