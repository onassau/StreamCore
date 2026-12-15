# StreamCore changelog

**[Latest verified preview — v0.4.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223)** · CI and integration passed; device UAT pending.

Each app version, including every patch and hotfix, has its own row. Download the ZIP, extract the APK and install on Android 10+. GitHub login is required. Artifacts expire; the listed artifacts were verified available on 2026-12-15. Debug signing may require reinstalling; doing so removes local data.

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

| v0.4.3 | — | First non-debug release | Release candidate 6a2ae24; versionCode 13; R8 optimization and versioned APK filename; release validation, persistent signing and publication pending |

## Publication rule

Keep the full historical version table here only. The README links to the current release and changelog, not older APKs. Publish the exact version's signed APK under GitHub Releases after release verification; debug artifacts remain explicitly labeled previews. Link only after applicable CI and integration checks pass and the artifact is available. Keep previous versions and mark expired artifacts explicitly. Update the top-level download link and badges together. Planned milestones are listed in the [README roadmap](README.md#whats-next). v0.4.1–0.4.3 are separate sequential releases. A dash means not yet verified/downloadable.
