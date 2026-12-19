# Catalogus tweaks · v0.5.14 · code 35

Owner-authorized development follow-up to the verified v0.5.13 test build. Not a signed release or a claim of device acceptance.

![Four direct catalog modes](diagrams/catalogus-tweaks.svg)

- Four mutually exclusive icons: large list (expanded artwork and summary), small list, normal grid and compact grid. Legacy expanded grid maps to large list; the old separate stream counter is removed. Preserve source, sort and filters.
- Slim films bundelen: persistent, independent toggle for the Seamless movie/series projection. Off shows physical catalog rows without deleting identity relations.
- Slim afspelen: persistent toggle; off removes ranking, recommendations and group play. A grouped movie opens the manual version chooser, including without a companion. Explicit stream play still passes visibility, transport and account checks.
- Voorkeur taal & ondertiteling: independent switch and two ordered choices each. Existing primary preferences migrate implicitly; secondary defaults to automatic. Original audio is resolved only from known local metadata; if missing, try the next preference, then normal player selection. No external query. Ranking only uses observed tracks, with half weight for a secondary match. The user can override actual tracks in the player.
- Lokale media-identiteitsindex (PMII): collapsed on entry. Budget, background controls and statistics remain accessible. Main-settings local matching switch is the same persisted index enablement flag; disabling preserves existing relations.
- Navigation: retain the active catalog, pager, scroll state, episode sections and detail context in memory behind playback. Hide the detail dialog during playback/episodes and reopen it with retained scroll and section state. Direct playback returns directly to its origin, including TV and EPG. Process death is outside this in-memory guarantee.

## Acceptance

1. Switch all four modes on movies, series and TV. Verify filter and sort preservation, no redundant stream count, no lost metadata artwork, and readable controls.
2. Disable grouping, verify individual physical entries; re-enable and verify grouping. Disable smart playback with grouping enabled: tap a grouped title without an add-on, choose a stream manually, no recommendation/score/group play. Re-enable, confirm ranking and safety controls.
3. Set audio EN/original and subtitles EN/NL. Test both first-choice and fallback tracks, missing original metadata, and the language toggle independently of the smart toggle. Manual track override remains available.
4. Open settings: PMII is collapsed. Expand it, verify both matching switches reflect the same state and disabling does not erase relationships.
5. Scroll deep in movies (list and grid), open details, start a stream, return to the same details, then return to the original catalog position. Repeat for series → details → seasons/episodes → player, TV country/category and EPG. Repeat after player rotation and with direct play.
6. Verify all existing import, identity, manual version, metadata and security regression gates. Record exact head, CI evidence and physical acceptance separately.
