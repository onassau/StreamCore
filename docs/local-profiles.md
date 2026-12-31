# Personal / User Profiles — v0.6.6 (code 50)

<img src="images/showcase/en/profiles.webp" alt="One app, everybody their own. The profiles, and the library of one of them." width="100%">

Everybody gets their own history, library and preferences. The sources are entered once.

![Shared sources, and for each person their own history, library and preferences.](diagrams/tour/profiles.svg)

![Core local profile boundaries](diagrams/local-profiles.svg)

A shared catalog, separate personal experiences. Profiles live in Core and do not require a separate installation, account, network or add-on.

- The original `local-default` ID remains the owner. Its watch progress, legacy positions and favorites migration, original preferences and series observations retain their existing storage names. No Room schema change or copying of personal records.
- From the profile icon (Connections / Library) or central settings, the owner can add and rename up to 12 profiles and grant shared source administration independently. Users may switch profiles. Names are unique, IDs immutable and generated locally. A single committed directory stores profile names, permissions and selected ID; a corrupt directory is not overwritten or silently switched to the owner.
- Switching is blocked during playback, failover, an open series, active imports or other foreground operations. The active ID is persisted before opening a fresh activity task; there is no previous personal screen in the back stack. Pending library writes are joined and watch writes retain their original immutable profile. No automatic playback.
- Profile isolated: favorites, watchlist, watch progress, watched/recent history, series observation and acknowledgement, catalog search filters, layout/density, source selection, continuity/history/series/failover toggles, grouping display, smart ranking mode, audio/subtitle preferences and auto-next.
- Shared: sources/credentials, provider visibility and manual ordering, metadata cache and language, PMII and explicit title matching, technical stream track/startup evidence, catalog timeline and background work. Source administration is guarded in Core actions as well as UI; device-level resource/metadata/timeline settings remain owner-only. Configured background sync still runs irrespective of the selected profile.
- Profile selection is local convenience, not authentication. Anybody with access to the app can currently select the owner profile. Family PIN and enforced age/category policy, statistics, and profile deletion/export lifecycle are not part of this increment. Family Controls & Statistics (including PIN and policy enforcement) is now planned for v1.3.x. Profiles are retained; no destructive removal path.

## Verification

Run the full Android CI and integration workflows. New instrumentation covers directory reopening, duplicate names, stable IDs, owner-only profile changes, source permission persistence, independent preferences and series state; existing library and watch tests verify database scoping (including legacy recovery restricted to owner). Physical checks: create two profiles, play the same title at different positions, change favorites/languages/layouts, switch and restart, verify each resumes independently, confirm source permission and no back navigation into the old profile. No physical UAT or signed publication claimed.
