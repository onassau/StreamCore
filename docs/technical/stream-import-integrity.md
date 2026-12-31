# Stream import integrity — Core quality gate

[Handbook](../README.md)

> **State now, 29 December 2026:** the owner confirmed the check of the import on 23 December 2026 and let the work on Mesh go on; see the [record](../history/real-knowledge-pilot.md). The rules for importing on this page still hold. Current state: [What works, and how we know](../what-works.md).

Owner decision, 20 December 2026: no Synced Device Knowledge or Community Companion implementation until physical-stream import identity is demonstrated, including repeated portion imports on the owner’s real source. Green synthetic CI is necessary, not sufficient.

![Movie import integrity](../diagrams/stream-import-integrity.svg)

## Root cause and limits

The existing portion limiter accepts unseen local IDs. The existing primary key (source, generation, id) prevents duplicate *IDs*, not duplicate endpoints. M3U IDs incorporate the original title and URL; renaming an identical endpoint yields another ID. Xtream movie IDs derive from provider stream_id, and its URL is constructed using that ID; two provider IDs can consequently yield different URLs even when the underlying video is identical. Portion activation keeps previous committed IDs, so it can accumulate these aliases. Prior ID-only tests did not establish endpoint uniqueness. There is no captured owner provider response proving which cause affected the reported titles.

## Initial correction (v0.6.6 code 51, separate fix branch)

- Movie admission checks physical ID and exact full valid HTTP(S) URL within the same local source and original group label before consuming a portion slot. Duplicate endpoints under another ID are not staged. Existing committed ID wins during additive imports; first admitted ID wins during full import. No normalization of URL path/query/credentials, no network probes. Different groups or sources remain separate; exact same title with a different endpoint is a candidate, not a confirmed duplicate.
- Both M3U and Xtream pass through the same Core movie admission gate. Series parent, episodes, TV and EPG retain their current semantics; never apply film aliases to these kinds without their own identity rules.
- Read existing active movies in 256-row pages; retain only IDs and local domain-separated HMACs of scoped endpoint/title in memory. No plaintext endpoint or reusable fingerprint in diagnostics/export. Work remains bounded by the imported catalog; additional cost includes decrypting each active movie during each portion. No additional DB schema or persistent index in this correction.
- Additive imports preserve existing rows (including existing historical aliases), selected IDs and personal state. Audit the legacy aliases; no automatic deletion, transfer of watch state, membership, ratings, or confirmation. A subsequent full refresh can discard absent provider IDs under normal replacement semantics; it may select a different representative. Explicit reconciliation/alias mapping and state preservation must be reviewed before claiming full legacy cleanup.
- Original group labels are not stable provider category IDs: the current model does not retain those IDs. A duplicated group label may be ambiguous. Category-ID provenance and reconciliation are open if real provider diagnostics show conflicts.
- Existing opt-in Settings → Catalogus en herkenning → Importdiagnostiek now reports aggregate counts: existing URL aliases, rejected new URL aliases, skipped known IDs, same-name/group with differing endpoint candidates, and missing/uncomparable endpoints. A successful full import reports the newly scanned set, not legacy alias count. A portion reports the initial active set plus candidates seen within the read boundary; no claim to audit the unread tail. Counts are row observations, not number of unique films or proof of byte-identical media. No provider URLs, credentials, titles or provider IDs leave Core. Existing detail comparison gives an exact comparison and an owner-controlled scrollable URL locally.

## Owner-only local movie audit (code 52, separate follow-up)

Settings → Catalogus en herkenning → Importdiagnostiek → Filmcatalogus controleren. Choose a configured source, optionally enter a title, then launch the local check. The audit scans the active committed movie generation, including hidden rows, in 256-row pages; the catalog mutex and generation recheck reject inconsistent snapshots. It is cancellable and may briefly hold up imports. The operation reads the database and decrypts individual rows locally; no provider calls, writes, automatic merges or persisted report. Counts cover the whole selected source even with a search filter.

Two separate example lists show the original title and group, local reference, verified numeric provider ID if available and local first-seen date. Up to 100 comparisons of each type, compared with the first observed representative, not every possible pair; title filter checks either member of a recorded pair. Same-title/different-URL remains non-conclusive. Unknown URL rows counted separately. Protected owner-only dialog, no full URL, fingerprint, credentials or export. Use existing private playback/details comparison for further review. A new scan is needed after a catalog change. Existing aliases remain untouched, and safe historical reconciliation remains open.

![Owner audit](../diagrams/movie-catalog-audit.svg)

## Mandatory acceptance before new add-ons

1. Exact-commit Android CI and integration green; ID repetition, M3U rename, distinct IDs/same URL, same title/different URL, distinct group/source, distinct query, bounded quota, and encrypted committed-generation seeding.
2. On the owner device with authorized real source: enable Importdiagnostiek, select movies only, import successive portions until the old case is reproduced or the provider catalog is exhausted. Record only aggregate counts manually or from the separate aggregate Importdiagnostiek report without credentials. The detailed owner audit uses a protected window; report local reference pairs manually if needed. Verify the same exact endpoint does not appear twice as a newly imported movie within a group, that repeated imports stop growing on unchanged input, and that actual independent variants remain accessible.
3. For reported same-group title candidates (e.g. Zip Wire), compare provider/local IDs and complete URLs in the private comparison panel. If different URLs, do not infer equality: provider can reuse content under different IDs, rotate endpoints or serve different editions. Escalate to a scoped provider-response audit or user-authorized content evidence; no blind parallel playback probes and no title-only merging.
4. Check existing duplicate cleanup in a separate reviewed reconciliation: preserve profile watch progress, collections, family policy, confirmed/rejected evidence and historical Time Machine records; unresolved references remain reviewable. After full refresh, compare totals and deltas, no false addition on retries, no lost independent versions. Validate 100k performance and migration/upgrade.
5. Owner explicitly signs off the real-source findings and known limits. If provider evidence is unavailable, the gate stays open; continue local investigation/Core work, not new add-on transport.

The correction proves exact endpoint admission only when its CI and physical tests pass. It cannot prove that different URLs serve different content, that a URL never changes content over time, or that all old aliases have been safely reconciled.

## Reconciliation decision framework (design, not implemented)

Use separate evidence levels: (1) same physical provider ID, (2) exact scoped endpoint, (3) alternative endpoint with evidence of a compatible logical title/edition, and (4) verified equivalent media/timeline. The first two support import admission, but neither proves immutable content. A full authorized provider listing is needed before declaring a previously imported ID absent; a portion's unread tail cannot prove removal. Never treat a renamed, reordered, relabeled or incomplete provider list as identity evidence on its own.

Before deduplicating historical rows, review the complete local reference graph: every profile's library collections and watch checkpoints, watched/manual overrides and deletion tombstones, provider visibility/manual ordering, observed playback quality and track knowledge, PMII confirmation and rejection, cached metadata and Time Machine history. Record an explicit source/target pair with its exact current generation and evidence. Revalidate under the catalog mutation gate, preserve old event history and unresolved references, refuse conflicting scope/policy/timeline and never replace private data of one profile with another's. In particular, do not transfer child approval to an unreviewed alternate endpoint. Any durable alias mapping needs a reviewed schema/migration, idempotent application and rollback/retry tests. No sync transport should export these unresolved physical identifiers as portable knowledge.

Different URLs with similar title, duration, resolution or artwork remain candidates. Use provider provenance and authorized observations from normal playback where available; do not generate parallel streams merely to obtain a match. If no definitive evidence is available, retain both versions and keep their knowledge separate. This is safe even if it is not possible to classify every provider-side alias.

## Owner acceptance update — 23 December 2026

The owner stated that import integrity had been checked and explicitly authorized proceeding with real scoped knowledge exchange. The actual counts, provider-specific details and independent physical verification were not supplied in this chat; do not invent them. Proceed with a bounded owner-selected pilot; continue to reject ambiguous items, preserve local access and explicit decisions, and independently accept the two-device workflow before expanding scope.
