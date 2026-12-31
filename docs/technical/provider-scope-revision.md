# Generic add-on foundation — provider scope & logical bundle revisions

[Handbook](../README.md)

Owner decision, 23 December 2026. **Core is the product; add-ons are optional capabilities.** This is a normative design and acceptance contract for subsequent implementation, not a released feature or wire API.

Amended by the owner on 24 December 2026: paired devices are trusted, so a user may push the metadata a device has, with description and artwork, without a manual confirmation. The provider and item intersection below stays mandatory. See [bundle knowledge sync](bundle-knowledge-sync.md).

![Provider overlap and bundle revision](../diagrams/provider-scope-revision.svg)

## Provider intersection — deny by default

1. Only a configured, enabled, locally authorized IPTV source is eligible. Determine its provider domain from the user's configured endpoint, not a stream CDN, artwork host, redirect destination or metadata API.
2. Compare the exact canonical DNS hostname: case-insensitive ASCII/IDNA form, remove a single terminal root dot. Do not equate different subdomains, aliases or registrable parent domains, nor infer a provider from a title or a provider ID. Unknown, malformed, IP-only or local-file endpoints have no eligible shared domain until an explicit reviewed mapping exists. Never extract or share URL userinfo, path, query, fragments, credentials or account IDs.
3. Same domain is necessary, **not sufficient**: two subscriptions on that domain may have different access. Intersect locally active eligible items, independently validated on each device. Only exchange observations/claims for common authorized provider scope and overlapping items; filter before sending and recheck before applying. Use exact kind, compatible year/edition/episode and identity evidence; stream capabilities require the matching physical variant, not just movie identity. Respect source and account limits and policy. A locally inaccessible item must never be materialized from a peer.
4. Negotiate the intersection privately over an explicitly paired mutually authenticated encrypted session. Future scope tokens must be opaque, domain-separated and derived with high-entropy authenticated shared key material (e.g. HMAC); never a bare hash of a guessable domain or a public household ID. Scope identifiers are pair/session-bound as appropriate and not global provider identifiers. No plaintext domains or catalog inventories in discovery, logs or exported packs. Before item matching, negotiate scoped opaque item identifiers; document what the trusted peer learns, handle ambiguity conservatively, and avoid sending non-overlap titles. Concrete key establishment, inventory protocol and rotation remain implementation work; do not activate provider exchange until verified.
5. Apply only permitted bounded observations, never a full remote catalog, stream URLs, credentials, viewing data or personal profiles. Revocation, provider disable/removal, authorization changes or generation changes invalidate pending requests and claims; recheck live eligibility before a local commit. Existing local user decisions and local access are authoritative. Reuse local cache first; network failure must not block local work.

The rules apply to stream knowledge, metadata enrichment, and distributed work coordination. A bundle spanning multiple providers locally remains valid; only its independently eligible members can participate in their matching provider scope. Provider domains are neither authorization grants nor universal media identities.

## Bundle identity and revision — generic Core, not Mesh-specific

Core already persists logical member IDs and title-bucket publication evidence (`LogicalMember`, `LogicalPublication`), plus active source generations. `IdentityPublication.scopedChanges` is an in-memory change signal, **not** a durable per-bundle version. Add these semantics in the generic Core increment:

| Field / concept | Semantics |
| --- | --- |
| `logicalId` | Stable local identity of a movie/series bundle; persistent across ordinary refreshes. Not presumed equal across devices. Preserve existing identity semantics through reviewed migrations. |
| `revision` | Persistent per-logical-ID positive integer. Increment atomically on meaningful material changes (membership, confirmed identity/evidence, selected artwork, metadata snapshot or relevant invalidation); never for reads, repeated equal results or cosmetic UI events. |
| `catalogGeneration` | Existing committed provider-source snapshot, independent of bundle revision; may advance without a bundle change. |
| `contentFingerprint` | Versioned deterministic digest of a specifically defined canonical representation of permitted content, not a raw URL/hash of credentials. Equal local revisions alone never imply equal cross-device content. A full local digest is not automatically portable; compare only agreed scoped content. |
| `schemaVersion` / `capabilityVersion` | Independent data/protocol versions for safe compatibility negotiation; app releases retain SemVer. |

Example: a movie with two streams at revision 7 gains a confirmed NL stream → revision 8; a correction of the selected poster → revision 9. Reprocessing an identical bundle leaves revision 9. A peer's revision 12 is not evidence that its data is newer or more accurate. Version changes are not permission changes.

Persist revisions together with affected identity/membership snapshots in a transaction. Define stable merge/split aliases, lineage and invalidation/tombstones, never reuse retired IDs or silently reassign ambiguous user state. Favorite/watch progress remains profile-local and intentionally independent. Expose bounded change queries/cursors and an optimistic expected-revision check for capability proposals. On stale revision, re-resolve and revalidate or return conflict; never overwrite explicit local choices. Resolve externally identified media only through current local evidence.

## Capability architecture

Core owns storage, policy, matching, playback, scheduling, provider scope, consent and safe application. Every new add-on is implemented against generic versioned capability contracts, not hardcoded vendor classes or package dependencies. Core discovers and pins explicitly opted-in compatible Android services; verify caller/signer, negotiate supported capability versions, and grant least privilege. Each capability can be individually enabled/revoked. No capability or add-on is required for catalog import/browsing, local matching, playback, library or locally available features. Unsupported versions, no service, crash, timeout, uninstallation and offline state all degrade to local Core behavior; one unavailable capability must not disable others. Existing Metadata IPC v2 remains independently supported. External credentials and provider-specific logic stay in their respective components.

## Implementation and acceptance (not yet complete)

The 0.6.9 development increment adds tested-in-CI candidate primitives for domain/token/intersection and transactional revision storage; see [implementation boundaries](../history/extension-foundation-implementation.md). Actual catalog publication, identity evidence snapshot, capability gateway and secure transport remain open. No peer observations are applied.

- Core 0.6.9 proposed: exact domain normalization and local overlap gate; stable transactional bundle revisions/change feed, safe migration and generic capability validation. Do not infer completion from a design document.
- Mesh 0.2.x/0.3.x: scope-aware protocol preparation; authenticated private provider/item intersection before any automatic transfer. Existing 0.2.0 manual pack prototype is unscoped lab data only, not authorized for provider catalog data.
- Mesh 0.4.x/0.5.x: scope-bound task key/lease/result and host IPC; validate real-source catalog integrity and legacy duplicates before applying remote evidence.
- Regression tests: same domain with different case/root dot matches; distinct subdomains, malformed/unconfigured domain, missing local item, incompatible year/type/variant, removed/disabled provider, revoked peer and stale generation deny. Same-domain different subscription only exchanges overlapping eligible items. No raw endpoints/IDs/secrets, no dictionary-guessable public token, no new catalog rows from peer payloads. Revision stable on no-op, monotonic on change, atomic on cancellation/restart, merge/split preserves explicit state. Reject stale, duplicate, incompatible and unauthorized requests. Verify zero/some/all addons and removal/crash/timeout independently; Android IPC and physical devices required for acceptance, no test result claimed here.
