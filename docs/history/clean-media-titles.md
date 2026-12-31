# Clean media titles — experimental UI iteration

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Experimental presentation-only increment v0.5.5.3-titleexp.1 (versionCode 24), based on source 0395b0b, separate branch experiment/clean-media-titles. Centralize the existing conservative title-tag vocabulary in RegionClassifier and extract the same prefix stripping logic from MediaIdentity. Movie/series normalization, release-year evidence, query/identity keys and cache keys remain unchanged. TV and episode display strips recognized explicit leading pipe-delimited tags without stripping numbers or quality labels. Apply to grid/list, series heading, playback and next episode, EPG channel/programme labels, local versions and episodes, related local results, and catalog manager item labels. Original provider title remains available on demand in media details. Keep provider group labels visible separately; do not infer actual audio/subtitles from country labels. No changes to import, database schema, persisted catalog, source or stream IDs, grouping, filters, sorting, matching algorithm, companion or API. Unknown/unmarked tokens are deliberately retained. Existing group parser's more permissive delimiters (colon, compact dash, bracket, full country names) are not automatically used for actual media titles because these may be legitimate title content.

![Title normalization boundary](../diagrams/clean-media-titles.svg)

## Regression and acceptance

- Unit fixtures use examples from owner screenshots and exercise every media kind, preserved original titles, numeric titles, unknown tags, year evidence, category classification and episode parsing. Existing matching and region tests remain intact.
- Compose grid test checks clean title and independent year, unchanged group label and play/favorite behavior.
- New branch triggers fail-closed full CI. Physical verification needed for list/grid, player, EPG, series, duplicate local streams and existing matches. No merge into feature/metadata-v055 until the parent and experimental revision pass and owner accepts the presentation. VersionCode 24 reserved for this experiment; subsequent main development build should use a higher version code if distributing both. A debug APK may not replace a differently signed APK. No release signing or publication.
- This iteration is based on a still-under-verification parent; a red inherited gate is not proof of a title regression. Compare exact commit runs.

## Owner acceptance

Owner acceptance 2026-12-15: Clean Media Titles v0.5.5.3-titleexp.1, commit 5e72454, with companion 0.1.3-alpha. Seven of eight device checks passed: Movies grid/list, Series/episodes, land/group filters, normalized metadata lookup, existing matches, favorites/playback. TV/EPG remains open: group-brand prefixes may survive; no broad deletion of channel names. Accepted for integration. [Tested APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Both experimental CI workflows passed.
