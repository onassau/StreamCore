# Playback-first media details — v0.5.5.4

Core v0.5.5.4-alpha (versionCode 25) based directly on regular 0395b0b, not the experimental branch. Companion remains 0.1.3-alpha (versionCode 4). Compact poster/title/score/runtime/genres header, local source selection before optional metadata, and a persistent play/continue/episodes action outside the scroll container. Current stream immediately available if enabled and valid. Indexed exact-title local candidates without mandatory external enrichment; reject conflicting year, kind, or approved identities; explicitly distinguish possible and confirmed variants. No automatic stream switch or merge of watch state. Collapsible overview, facts, artwork, cast, crew, companies, trailers, related titles, episode and technical sections. Metadata edit in overflow; smaller 30dp visible favorite circle with 48dp touch target. Capture observed audio/text languages from existing Media3 playback only, store encrypted local bounded 256-entry cache keyed by source/item/stream URL hash, expire after seven days. Unknown until observed, no speculative language based on provider prefix and no extra stream connections. No database migration or companion changes.

![Playback-first detail screen](diagrams/playback-first-details.svg)

## Validation and limitations

No preflight stream inspection in this increment. Track observations are hints from a previous playback session, not a guarantee of current tracks; no observed tracks does not prove absence. Series track availability is per episode. Resolution and codec details remain in player diagnostics, not the new detail cards. Current selection behavior of grid/list playback is unchanged: long press opens details. Full physical UAT, timing measurements, positive IPC scenarios and actual device track inspection remain open. No signed release or publication.

Regular v0.5.5.3-alpha source 0395b0b passed both workflows. [Core debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711) and [companion 0.1.3-alpha](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16925928445). Separate clean-title experiment source 5e72454 also passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/49644176360) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49644176628). [Experimental APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Owner acceptance pending; experiment not merged.

Added unit fixtures for stream candidate classification, conflicting years and approved identities, source and URL policy, track language bounds, key isolation and expiry. Compose fixtures cover local stream selection, explicit unknown/observed tracks and expandable sections. Existing CI neutrality, regression and optimized release checks remain. No experimental title parser changes included. Test the exact artifact on device before acceptance.

## Repair and accepted title integration

v0.5.5.4.1-alpha, versionCode 26: repairs Kotlin overload conflict in v0.5.5.4 (trackLanguage already formats display names in PlaybackLogic; normalizeTrackLanguageTag now validates stored track tags). Original failed CI 49647483745 and integration 49647483731. Integrates owner-accepted title experiment with a two-parent merge, preserving playback-first UI and original provider title in Technical information. No database or companion change. Combined CI pending.

Owner acceptance 2026-12-15: Clean Media Titles v0.5.5.3-titleexp.1, commit 5e72454, with companion 0.1.3-alpha. Seven of eight device checks passed: Movies grid/list, Series/episodes, land/group filters, normalized metadata lookup, existing matches, favorites/playback. TV/EPG remains open: group-brand prefixes may survive; no broad deletion of channel names. Accepted for integration. [Tested APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Both experimental CI workflows passed.


## Owner feedback — planned superseding UX in 0.5.7

Replace fixed footer and radio selection in full details with explicit per-version play/resume/open episodes actions inside scrollable cards. Show source label below each button, compact track information, and Match review above Play for unconfirmed alternatives. Test system navigation insets. See [design](tv-and-stream-ux.md). Historical 0.5.5.4 implementation remains recorded above.
