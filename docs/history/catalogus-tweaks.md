# Catalogus tweaks · v0.5.14 · code 36 (settings consolidation fix)

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Current release: [v0.5.15](../releases/v0.5.15.md). This page records the original increment; consult the [current settings](../guide/settings.md) and [user guide](../README.md) for subsequent changes.

Owner-authorized development follow-up to the verified v0.5.13 test build. Not a signed release or a claim of device acceptance.

![Four direct catalog modes](../diagrams/catalogus-tweaks.svg)

- Four mutually exclusive icons: large list (expanded artwork and summary), small list, normal grid and compact grid. Legacy expanded grid maps to large list; the old separate stream counter is removed. Preserve source, sort and filters.
- Slim films en series bundelen: persistent, independent toggle for the Seamless movie/series projection. Off shows physical catalog rows without deleting identity relations.
- Slim afspelen: persistent toggle; off removes ranking, recommendations and group play. A grouped movie opens the manual version chooser, including without a companion. Explicit stream play still passes visibility, transport and account checks.
- Voorkeur taal & ondertiteling: independent switch and two ordered choices each. Existing primary preferences migrate implicitly; secondary defaults to automatic. Original audio is resolved only from known local metadata; if missing, try the next preference, then normal player selection. No external query. Ranking only uses observed tracks, with half weight for a secondary match. The user can override actual tracks in the player.
- Lokale streammatching (PMII): one canonical switch in Titels en posters herkennen (v0.6.7: Catalogus & resources) for automatic local matching and the persistent identity index. Index budget, background controls and statistics are collapsed on entry. Disabling pauses automatic matching without deleting existing relations or changing catalog bundling. The redundant top-level settings switch is removed; the original persisted flag remains unchanged.
- Navigation: retain the active catalog, pager, scroll state, episode sections and detail context in memory behind playback. Hide the detail dialog during playback/episodes and reopen it with retained scroll and section state. Direct playback returns directly to its origin, including TV and EPG. Process death is outside this in-memory guarantee.

## Verified test build · 19 December 2026

Historical code 35, preceding the consolidation fix. Local optimized unsigned release unit tests, lint and assembly also completed successfully (86 release unit tests). Code 36 requires its own CI evidence.

[StreamCore Test APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/50503196545/artifacts/17316141072) · [Android CI #167](https://github.com/onassau/StreamCore/actions/runs/50503196545) · [integration #117](https://github.com/onassau/StreamCore/actions/runs/50503196551) · [exact source 4ef3ae8](https://github.com/onassau/StreamCore/commit/4ef3ae86e466784e871cc5e97c39d7c8e1fcc309)

Both applicable push gates passed, including debug lint, unit tests, compiled device tests, Core neutrality, pre-upload scans and emulator integration. Local debug unit tests: 86 passed. GitHub reports ZIP SHA-256 `4146d38ba94e2a1c7a40f179635c73357438afbd21f0126ebe956263d0aa21f6`. The first source commit 031d2f9 failed Android lint; 4ef3ae8 corrected explicit Compose state assignment. Integration passed on both commits. Under the impact policy the final ordinary Core fix skipped the optimized unsigned and independent companion jobs; the test APK is not a signed release. Physical UAT remains open.

## Acceptance

1. Switch all four modes on movies, series and TV. Verify filter and sort preservation, no redundant stream count, no lost metadata artwork, and readable controls.
2. Disable grouping, verify individual physical entries; re-enable and verify grouping. Disable smart playback with grouping enabled: tap a grouped title without an add-on, choose a stream manually, no recommendation/score/group play. Re-enable, confirm ranking and safety controls.
3. Set audio EN/original and subtitles EN/NL. Test both first-choice and fallback tracks, missing original metadata, and the language toggle independently of the smart toggle. Manual track override remains available.
4. Open settings: PMII is collapsed. Expand it, verify there is only one matching switch, disabling does not erase relationships or change bundling, and the top-level settings dialog has no duplicate switch.
5. Scroll deep in movies (list and grid), open details, start a stream, return to the same details, then return to the original catalog position. Repeat for series → details → seasons/episodes → player, TV country/category and EPG. Repeat after player rotation and with direct play.
6. Verify all existing import, identity, manual version, metadata and security regression gates. Record exact head, CI evidence and physical acceptance separately.
