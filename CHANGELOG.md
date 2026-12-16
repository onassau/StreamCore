# StreamCore changelog

**[Latest signed release — v0.4.3](https://github.com/onassau/StreamCore/releases/tag/v0.4.3)** · Android CI, integration, signing and emulator fresh-install passed; device UAT pending.

Each app version, including every patch and hotfix, has its own row. Install the signed APK directly on Android 10+. Historical preview links refer to ZIP artifacts that expire; extract their APK before installing. GitHub login is required. The signed release is a durable release asset. Debug signing may require reinstalling; doing so removes local data.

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
| v0.5.0-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49564953177/artifacts/16893074668) | Metadata foundation (verified development preview) | Accepted artwork compatibility, generic metadata IPC and local cache; Android CI/integration passed on e5adfa1; external lookup remains disabled |
| v0.5.0-alpha.2 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49571659445/artifacts/16897776037) | Core neutrality & settings | Android CI and integration passed on [efd126f](https://github.com/onassau/StreamCore/commit/efd126fd58b68b793bcd19167c97f84d02c93280); no signed release or physical UAT acceptance |
| v0.5.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49574220036/artifacts/16897818025) | Rich Visual Library | Android CI and integration passed on [567407d](https://github.com/onassau/StreamCore/commit/567407d660001a7a8ea9b3ae8d0b2d3d0faf5626); no signed release or physical UAT acceptance |
| v0.5.2-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49574247006/artifacts/16897422394) | Media Detail Pages | Android CI and integration passed on [c0c3350](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c); no signed release or physical UAT acceptance |
| v0.5.3-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49583969453/artifacts/16902429745) | Advanced Metadata Filters | Android CI and integration passed on [2c3988a](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5); no signed release or physical UAT acceptance |
| v0.5.4-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49585926319/artifacts/16902806963) | Extended Metadata | Android CI and integration passed on [78f2aa0](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619); no signed release or physical UAT acceptance |

## Publication rule

Keep the full project release history here only; each branch maintains its own scope-specific changelog and current artifact link. The README links to the current release and changelog, not older APKs. Publish the exact version's signed APK under GitHub Releases after release verification; debug artifacts remain explicitly labeled previews. Link only after applicable CI and integration checks pass and the artifact is available. Keep previous versions and mark expired artifacts explicitly. Update the top-level download link and badges together. Planned milestones are listed in the [README roadmap](README.md#whats-next). v0.4.1–0.4.3 are separate sequential releases. A dash means not yet verified/downloadable. For all branch documentation, see [branch documentation policy](docs/branches.md).

## Independent companion

| Version | Status | Scope |
| --- | --- | --- |
| 0.1.1-alpha | CI pending | Secure token, explicit API lookup and selection, optional artwork, private acceptance APK artifact |

| v0.5.5.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732) | Media Identity Normalization | Android CI and integration passed on 5c16da9 |
| v0.5.5.2-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) | Headless IPC v2 | Both workflows passed; [companion 0.1.2-alpha](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915036608) |
| v0.5.5.3-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711) | Intelligent Matching & Poster Prefetch | Both workflows passed; physical UAT pending |

Companion 0.1.2-alpha (versionCode 3): headless service, private acceptance build pending CI.

Companion 0.1.3-alpha (versionCode 4): prefetch and refresh; private acceptance build pending CI.

| v0.5.5.3-titleexp.1 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528) | Experimental clean titles | Both workflows passed; owner acceptance pending |

| v0.5.5.4-alpha | CI failed | Playback-first Media Details | Conflicting trackLanguage overload |
| v0.5.5.4.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16935118991) | Compile repair and accepted clean titles | Both workflows passed at a706561; physical UAT pending |
| v0.5.6 | [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335) | Progressive Media Identity Index | Both workflows passed at 24d5ad1; physical UAT pending |


Owner acceptance 2026-12-15: clean-title experiment 5e72454 with companion 0.1.3-alpha. 7/8 physical checks passed (Movies grid/list, Series/episodes, filters, metadata search, existing matches, favorites/playback). TV/EPG remains open; group-brand prefix handling requires separate conservative design. Owner accepted integration.


CI-only repair at [a706561](https://github.com/onassau/StreamCore/commit/a706561f1a66cd1f89a1516c582829cf859fab10): v0.5.5.4.1-alpha, versionCode 26 unchanged. Original 7b817c2 passed debug build, lint, unit tests, neutrality, companion and integration; Android CI failed at artifact filename version validation (five numeric components). Shared fail-closed parser and early fixture/Gradle checks now support 3–6 components. New workflows pending; optimized release and new artifact not yet verified.


Latest implementation revision 24d5ad1 further bounds legacy metadata evidence reads to eight cache BLOBs per chunk, retaining only compact keyed evidence. VersionCode 27 remains unchanged before first verified artifact; new CI pending.


Core 0.5.6, versionCode 27, exact revision [24d5ad1](https://github.com/onassau/StreamCore/commit/24d5ad1dc9f17b0d7398d76c33eff56cda18decd): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49670747200) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49670747198) passed. [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335); [test and lint reports](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941497124). Physical acceptance remains pending; screenshots alone do not identify installed build. No signed release authorized.

| v0.5.7 | [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909) | Grouped Catalog & Stream Selection | Both workflows passed at 27aa496; UAT pending |


Core 0.5.7 / VersionCode 28, commit [27aa496](https://github.com/onassau/StreamCore/commit/27aa4964943c3d1d5058203931c0aa448df562f4): [Android CI](https://github.com/onassau/StreamCore/actions/runs/49677454396) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49677454346) passed. [Debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909). Physical UAT and import throughput investigation remain open; no signed release authorized.

| v0.5.8 | Pending CI | TV Navigation, Immersive Details & Import Diagnostics | [Source 3b5929a](https://github.com/onassau/StreamCore/commit/3b5929a5c96b1c7c709e706b5e0ec8501be3511d) |


v0.5.9 — Configuration & Resource Management · VersionCode 30 · [source da659d1](https://github.com/onassau/StreamCore/commit/da659d10a6bc6d69c670c2363f7c88aa56ae02ee) · CI pending.
