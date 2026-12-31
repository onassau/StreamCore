# Catalog Management v0.4 — development log

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Base: CI-verified v0.3.2-alpha (f02884b), separate feature/catalog-management-v04-final branch. Debug signing and deferred issues unchanged.

## Increment 1: browsing

- SQL-backed alphabetical ascending/descending order, deterministic source/ID tie-breaks. No full-catalog materialization.
- Searchable group picker with committed-row counts; all groups/reset and selected group visible.
- Persist source, group, title sort and favorites-only choice per media kind and source. No credentials in preferences.
- Existing paging, favorites, search, guide and import generation behavior preserved. No schema migration in this increment.
- Instrumentation tests for ordering, group counts, staging isolation and preference scope; existing 100k test retained.

Still open: provider order and real date metadata, country/group/item visibility rules including EPG, selective synchronization, full-resolution branding assets and additional regression tests. Do not publish this partial increment as complete v0.4. CI and device tests pending.

## Increment 2: branding

- Use the approved repository WebP (192×192, Git blob db93cbff1f17baf8b77e7a5fab452a8bdd917f4e), not an AI redraw. Added to drawable-nodpi and development documentation. Adaptive launcher and round icon use a dark background and inset foreground; minimum supported Android version is 29, so no pre-26 launcher fallback is needed. About dialog shows the artwork. Existing notification icon and package ID remain unchanged.
- The original 1254×1254 artwork exists in the conversation but the connector exposes an image pointer rather than its raw bytes; the committed asset is the existing lower-resolution preview. Full-resolution master upload and visual checks on real launchers (including small text and masking) remain open. No claim of visual acceptance.

## Increment 3: sorting metadata and non-destructive migration

- Nine sort modes: title A–Z/Z–A, provider order (per source), explicit provider-added date, explicit release date, and locally first-seen date, each date both directions. Unknown values sort last; stable title/source/id tie-breaks. Source order uses stable source IDs when multiple providers are selected.
- Provider order is the sequence of accepted records during the latest successful import, not an ID or a date. Explicit Xtream added seconds and complete release_date/releaseDate ISO dates are parsed conservatively; M3U dates remain unknown when not supplied. First-seen means the first successful activation on this device after tracking became available, retained across generations and removal/reappearance until source deletion/reset. Old records have unknown first-seen values, never fabricated timestamps. No staging record is marked seen before activation.
- Room v1→v2 migration adds three nullable metadata columns and a source/id identity table. Existing encrypted payloads, active catalog, EPG and favorites are preserved; destructive fallback is not used. A v1 SQLite fixture, sort/refresh instrumentation tests and parser tests were added. Existing 100k test retained. CI pending.
- Still open: provider visibility hierarchy, group/country/item rules and overrides, manage-hidden UI, selective sync, grid/year filters, broader performance and visual branding validation. This is not a complete v0.4 release.

## Increment 4: provider visibility management

- Provider menu → Catalogus beheren → TV/Movies/Series → country → groups or paged media. Hide/show/inherit at type, country, group and item levels. Most specific rule wins. View hidden items, reverse individual rules or reset type rules and country corrections. No deletion of media, favorites or guide records. Rules keyed by source/type/stable ID or exact category; changed provider IDs cannot be automatically reconciled without reliable identity evidence. Source deletion or changed credentials clear its rules.
- Country inference is conservative: explicit prefix before pipe or colon, selected recognized country codes, UK→GB, INT/WORLD→International, EN (language) and unknown labels remain Unknown. Group-level manual country correction available. SQL views apply effective rules consistently to normal catalog pages, counts, group picker and EPG channel pages; source import totals remain raw. No materialization of all media in UI.
- Room v2→v3 adds rule and country tables plus classified/managed views; no destructive migration. Existing v1→latest fixture and visibility precedence/refresh tests extended. CI pending. Group/item custom ordering, robust ID-change reconciliation, selective sync, grid/year filters and further branding validation still open.

## Increment 5: selective synchronization

- Per-source menu accepts any non-empty combination of TV, Movies, Series, EPG. Xtream requests selected catalog categories only, M3U must download its complete playlist and filters the streaming import before activation. Series always includes the EPISODE kind. EPG runs last if selected. Other active generations are unchanged. Existing whole-catalog and EPG-only entry points and queued WorkManager data remain compatible. Same per-source unique-work and cancellation rules. Invalid bitmasks fail rather than broaden scope.
- Added selection unit tests, selective activation preservation and hidden TV/EPG coverage. These exercise selection logic and database behavior, not a live provider. Safe schedules and per-category historical attempt/success/duration statistics still open.

## CI repair: migration test compilation

The integration runs 49446706326, 49447410901 and 49447550156 failed before device tests could execute. The latest and initial failing job logs identify CatalogMigrationTest.kt: RoomDatabase is not compatible with the Closeable.use overload in this toolchain, cascading into runBlocking inference errors. Use an explicit Unit return and close Room in finally before deleting the test database. All migration assertions and production migrations remain unchanged. Android CI now also assembles the instrumentation APK to catch compilation regressions before device execution; the emulator workflow remains mandatory. Runtime validation is pending on this fix.

## v0.4.1 — manual order

Owner split the remaining features into v0.4.1 ordering, v0.4.2 grid and v0.4.3 filters. Import statistics deferred to v0.10.x. Manual ordering is scoped per source/kind; item order is within exact group. Provider manager actions move one position up/down or to the top, and reset all custom ranks for the chosen kind separately from visibility. Catalog manual sort applies ranks; the group picker follows ranks in this mode. Unranked groups sort alphabetically after ranked groups; unranked media follow provider order then title/ID after ranked media. Hidden items participate in ordering and remain stored. Existing EPG ordering is unchanged. Room 3→4 adds a rank table and view; SQLite seeds identity-only ranks on editing, no full catalog loaded in UI. Ranks survive successful refresh and new records append; removed identities retain ranks until source reset. Tests cover moves, refresh, visibility, reset and migration. Physical UAT and CI pending. No grid or advanced filter changes in this patch.

## v0.4.1 owner UAT correction: region hierarchy

Owner observed NL, BE, DE and IE groups all classified Unknown on v0.4.0. Screenshots cannot establish exact Unicode codepoints; ASCII-only separator detection was insufficient for common IPTV labels. Normalize common Unicode vertical separators, nonbreaking whitespace, brackets and spaced dashes, recognize explicit country codes and selected country names, and expose EN, MULTI, ADULT, INT and regional buckets as non-country categories. AR is ambiguous and remains a provider-label bucket. Preserve group names, IDs, manual overrides and explicit visibility rules; a previous Unknown rule remains scoped to Unknown, not silently broadened to recognized countries. No resync needed for the computed views. M3U group-title and Xtream category names are free text; no universal naming convention. References: https://uniplayer.net/docs/specs/m3u/ and https://github.com/Yokomoko/Strata-IPTV .

Expandable region headers include visibility rules and ordering; selection filters and search are retained. Rank country/region first, group within region, item within group. Room v4→v5 rebuilds views without deleting data or ranks. Existing group ranks are retained within their new region. Added Unicode and hierarchy integration coverage. Actual provider codepoints and device UI retest remain pending.

## v0.4.1 CI repair and direct visibility controls

Runs 49452182755 and 49452182782 failed in KSP: SQLite parser stack overflow while preparing the deeply nested classification view, followed by missing-view errors. Replace the nested SQL with a small pure Kotlin RegionClassifier and a group_regions table keyed by source/type/exact category. Each bounded catalog batch inserts distinct group mappings transactionally; migration 4→5 classifies existing distinct groups with bound SQL parameters. Visibility and ordering use simple indexed joins, manual overrides take precedence, and original labels/IDs/encrypted media stay unchanged. No skip-query-verification, destructive migration or weakened quality gate. Schema 5 was never released successfully before this repair.

Each country/region, group and individual media row has a direct eye toggle. Long press opens the existing show/hide/inherit rules; descendant exceptions remain intentional and effective counts show their impact. Groups are indented under expandable headers. Existing sort actions and hierarchical ranks retained. Unit and integration coverage includes separator variants, direct rule behavior, activation isolation, and ordering. CI and device UI retest remain pending.

## v0.4.2 — Visual catalog experience

Base v0.4.1 613e596 passed CI and integration (49453355743 / 49453355827); provider-specific UAT remains pending. v0.4.2 uses adaptive LazyVerticalGrid and existing LazyColumn/Paging data with stable source/id keys. Persist list/grid and three density levels per source and media kind, default to the existing list. Layout-only changes do not recreate the paging query. Portrait movie/series artwork and compact 16:9 TV cards, placeholders on missing/failed images, favorites and playback actions retained. Existing provider URLs only; no TMDB or new metadata service. Coil 2.7.0 uses a shared bounded memory cache, six concurrent requests (three per host), encoded response limit 8 MiB, timeouts, disabled redirects and no cookies/credential headers. Validate URL against source HTTPS/explicit HTTP policy; cache keys hashed. Persistent disk artwork cache intentionally deferred because provider URLs and thumbnails may be sensitive. No catalog DB schema change. New policy and Compose controls tests, extended preference round-trip; existing migration/100k/crypto tests unchanged. Physical rendering, provider artwork coverage and actual performance still require UAT. CI pending. No v0.4.3 filters in this increment.

Adaptive minimum cell widths are 144/100/72 dp, allowing approximately 2/3/4 columns at 328 dp of content width. Narrower and wider windows adapt automatically. UI test also checks grid-card playback and favorite actions independently with no network artwork.

## v0.4.2.1 — Browse hotfix

Owner requested provider-added descending by default and collapsible countries/regions in the group picker, with a bulk selection eye. Built on the verified v0.4.2 grid baseline; versionCode 11, next v0.4.3 must use 12 or higher. Missing/invalid sort preference defaults to ADDED_NEW, existing stored choices remain unchanged (older implicit A–Z values cannot be distinguished from explicit ones). Missing provider timestamps sort last using existing SQL. Browse picker groups by stored classified region (honors overrides), retains manual hierarchy ordering in manual sort, supports per-region and all-region eye toggles, search and single-group quick selection. Region exclusions persist separately per kind/source; no provider visibility mutation, no hidden media can be resurrected by browse selection. Group selection is scoped to country; region toggles clear single-group selection. Same SQL filters applied to counts and Paging results. No database schema change. New unit and integration coverage. Physical UAT and CI pending.

### Owner UI refinement (v0.4.2.1)

Source and favorites chips in TV, Movies and Series are now in a collapsed-by-default panel directly under the search field, controlled by a Tune icon on its right. EPG uses the same component for its source selector (no new EPG favorites filter). Active source/favorite selection remains in effect when collapsed, shown by an accent and compact summary. Existing group/sort and list/grid controls remain directly available. Provider catalog management replaces the two reset controls with one context-specific settings gear; separate visibility/country reset, manual ordering reset and help, with existing confirmation dialogs preserved. Persistent instructional paragraph moved to help; existing hierarchy and eye/sort actions stay unchanged. No schema changes or security changes. UI regression tests cover collapse/expand, retention of active choices and dispatch of gear menu actions. CI pending.

Owner follow-up: group/region selection and ordering also belong inside the same collapsed fine-tune panel, below source/favorite chips. Full-width group and sort controls avoid competing for narrow-screen width. Collapsed state retains all active selections and shows a compact summary of non-default filters/sort; default added-descending does not count as active. Result count and list/grid remain visible. EPG still uses only its source filters. Added Compose regression test for group and sort controls hidden initially, accessible on expansion, and retained on collapse/reopen. No version or schema change within the still-unreleased v0.4.2.1 hotfix.

## v0.4.3 increment: EPG and season navigation (owner UAT)

- EPG fine-tune uses the existing expandable RegionGroupPicker, TV region overrides and effective provider visibility; available groups have guide data overlapping the selected day. Browse-only exclusions/source/group persist separately from TV. No new permanent provider rules. Both channel titles and programme titles match normalized local text within the selected day. Programme-only searches display matching programme cards rather than requiring users to scroll past unrelated times; channel matches retain their schedule. Distinguish no matching results from a missing EPG import.
- Introduced SearchNormalizer (Unicode NFKD, diacritic/case/separator removal, ampersand → and). Room v5→v6 adds normalizedTitle to existing catalog and programme records with a 500-row keyset backfill, preserves original titles, encrypted payloads, active generations and IDs. Existing batch constructors populate normalized text. This is the shared foundation for the forthcoming general catalogue search; year/recent filters and general normalized browsing are not yet completed. No full-text index claimed: substring matching still requires validation at scale.
- Series episode detail uses collapsible season headers and a quick contents dialog; initially opens first section and allows jumping to another. Positive structured provider season/episode numbers take precedence, fallback recognizes S01E02, 1x02, Season/Seizoen + Episode/Aflevering, explicit S00 specials; unclassified episodes remain separate, not dropped. Next-episode ordering uses the same parser. User said TV; Lost screenshot interpreted as Series, live-TV navigation unchanged. New unit and integration/migration assertions added. Device UAT and CI pending; do not publish v0.4.3 until remaining originally agreed filters are complete and both gates pass.

Development version bumped to 0.4.3-alpha (versionCode 12), not a published release. Added legacy EPG backfill and Compose season/EPG filter interaction coverage; prefer initially opening first numbered season rather than specials. General catalog year/recent filters and normalized browse queries remain open.

Multilingual season parsing: Unicode case-insensitive season/episode aliases in Dutch, English, German, French, Spanish, Portuguese, Italian, Polish, Turkish, Nordic languages, Czech/Slovak, Romanian, Cyrillic, Greek, Arabic/Persian and selected East Asian patterns. Supports number-before-label, T02E07/T02C07, and standalone season labels; explicit structured numbers retain priority. Regression examples use synthetic titles; not all provider conventions are guaranteed. UI labels remain Dutch. CI pending.

## v0.4.3 completion candidate

Android CI 49463623851 failed one multilingual parser test while integration 49463623845 passed. Prioritize complete number-before-label season/episode patterns (e.g. 2. Sezon 7. Bölüm) without removing any test. General catalog count and page queries share normalized substring search, inclusive year bounds and rolling provider-added time bounds (24h/7/30/90 days). Missing metadata excluded only with active filter; future added timestamps excluded. Explicit release date wins, conservative parenthesized/bracketed or trailing dash year fallback, no fabricated date. Room 6→7 adds nullable releaseYear with bounded legacy backfill; encrypted payloads unchanged. Persist per source/kind, advanced dialog within collapsed fine-tune, active summary, contextual confirmed reset retains layout and permanent visibility. EPG/season improvements retained. Added combined filter, 100k search, migration and unit regression checks. CI and physical UAT pending. No claim of indexed substring search or measured device latency.

## http or https of a source

Development version v0.8.16 (code 132). Messaging apps and keyboards can turn `http://` into `https://` in an address you copy, while many providers only answer on http.

- The form shows http or https as a choice in front of the address and of the EPG address, outside the hidden field. A scheme in pasted text sets the choice; text without one leaves it. Another scheme is refused, as before.
- An https address that is pasted, or that stands there while http is allowed, gets a message with **Change to http** and **https is right**. Opening an existing source shows none.
- An http address counts as the permission for http. The checkbox then is on and cannot be turned off. With https it stays a choice of its own, for providers that hand streams over to http.
- When the import of an https source fails and it never delivered anything, its card offers to try http. After a confirmation the address becomes http, a guide on the same server moves along, and the import starts again. There is no offer when the server name was not found, which often just means no internet, or when the source already has a catalog, because a changed address clears it.
- A direct stream is not fetched during an import, so it gets the choice and the message but not the offer.
