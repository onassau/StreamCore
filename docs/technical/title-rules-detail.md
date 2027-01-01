# v0.6.8 · Title patterns and detail experience (build 87)

[Handbook](../README.md)

> **State now, 29 December 2026:** released in v0.8.0. That title rules do not bring streams together in a bundle is still true, and planned for [v0.9.5](../development/roadmap.md#planned-the-order-until-v10). Current state: [What works, and how we know](../what-works.md).

Owner requested a low-overhead single Core development increment on 23 December 2026. No new Companion or signing work.

## Rule register
Settings → Catalogus en herkenning → Titelregels (device owner). Existing approved literal edge markers are preserved. Add a literal substring or the supported bounded capture forms `*[*]*`, `*(*)*`, `* 19##*`, `* 20##*`. Choose audio/subtitle provider claim, possible alternate title, year, or removal only; each supports an independent removal checkbox. Rules persist in the existing local registry, max 32; literals precede wildcard captures. No arbitrary regex. Preview original ranges in green or strikethrough error color and derived query fields. Provider claims are not measured tracks. Alternate title is exposed as a manual metadata search choice. Conflicting years still require review; user rules never overwrite raw title, IDs, confirmed/rejected logical decisions, or watch data.

The physical catalog identity index remains unchanged. Custom-rule based cross-bucket reconciliation/reindexing must preserve historical decisions, old generation stamps and physical locator compatibility; not a claimed feature of build 87. Existing confirmed canonical metadata matching remains active. Broad bare-year patterns are opt-in because e.g. Blade Runner 2049 is a valid title.

## Detail acceptance
- Open movie detail: available streams initially collapsed, compact play chooser remains open. Details switch controls nonpreferred language badges; omitted count is shown separately.
- Same exact indexed title with a different known year: local, enabled, visible candidates only, newest first; confirmed logical peers deduplicated, unconfirmed same-year candidates remain individual. Tap opens nested details, back restores parent.
- Process queue is a measured sibling rather than overlay; scroll content can end above the bar. Test gesture nav and expanded terminal.
- Tap original artwork in a confirmed stream card for selected provider / current / metadata poster. Current preserves current choice; provider choice persists encrypted local references for currently confirmed group members, revalidated on render. Metadata choice restores default metadata rendering. No raw image URL is stored. Future group members and multi-reference poster similarity are not implemented here.
- Related-title card uses compact dashed styling and exact title/year local artwork when available; does not assert availability from external metadata.
- Successful manual metadata match closes the parent popup. Failure/cancellation must not close it.

Run Android and Catalog integration CI on exact feature head. Device acceptance remains open. No signed release is implied.

Exact correction 932c455: Android CI #335 and integration #285 succeeded. Compact language rows retain one known language if none matches the preferences. Physical acceptance not performed; dynamic reindex and expanded confirmed-poster references remain open.
