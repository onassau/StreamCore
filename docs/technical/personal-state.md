# One personal-state contract

[Card engine](card-engine.md) · [Roadmap](../development/roadmap.md#planned-one-answer-and-one-form-of-storage)

Design baseline for v0.9.5 (owner-directed consolidation, 2 January 2027). This is a contract for the later profile and backup increments, not a feature announcement or a new storage implementation. Do not start a parallel synchronization store or convert the database in v0.9.5.

## Ownership and identities

- Catalog and identity engines own physical availability and matching decisions. CardEngine projects current cards and marks, not a second matcher or authoritative storage. A presentation key is never playback authorization.
- A personal-state record belongs to exactly one profile, a typed title (movie, series, episode) and a field. Stable portable profile identifiers must be mapped explicitly to local profiles; display names and the special local profile are not cross-device identifiers.
- A local physical locator (source, kind, id, active evidence/generation) is not portable. A confirmed, namespaced metadata identity or explicitly validated provider-scope identity is a portable recognition candidate; a local canonical key alone does not establish equivalence on another catalog. A normalized title/year or poster is evidence, not authorization. An episode requires a confirmed parent and unambiguous episode identity; never equate a series and an episode. Unknown/ambiguous state stays unresolved and can be re-evaluated, never silently applied to a guess.
- Favorite, watchlist, watched decision, playback checkpoint, title rule and match decision remain distinct facts. Source credentials, URLs, encryption keys, peer trust and account mappings must not cross devices as personal state. Backup has separate explicit local encrypted-export scope; never embed live credentials in a portable record.

## State and conflicts

| Field | Local truth and future merge requirement |
| --- | --- |
| Favorite / watchlist | Independent membership per profile and title; explicit removal must be representable as a tombstone, not disappearance. Preserve physical references for recovery. |
| Watched / unwatched | A deliberate decision or real completion is a separate event from a checkpoint. Build 188's optional local `seenDecisionAt` distinguishes those events from playback updates; zero is neutral for old records. It is not a cross-device clock or a synchronization protocol. |
| Position | Physical playback identity, relative progress for display, checkpoint revision. Never transplant a raw resume offset to a different stream without validated compatible media/timeline. |
| Title rules / match decisions | Scoped, versioned user decisions and supporting evidence. Explicit rejections and confirmations survive recomputation. A conflict stays pending review rather than authorizing a new match. |

The later portable envelope needs a version, profile identity, typed title identity/evidence, field identifier, stable operation identifier, origin and causal revision, and explicit value or tombstone. Decide the concrete serializer/clock only when both profile transfer and restore are designed against this contract. A per-field deterministic merge must be idempotent and order-independent: causally newer explicit intent wins; concurrent conflicting explicit intent needs a documented deterministic rule or review, not wall-clock ordering across devices. A genuine local deletion must not be resurrected by an older import. Unknown fields/versions must be preserved or rejected safely, not silently rewritten; older local watch payloads already decode with neutral decision markers.

## Migration and acceptance

Keep all existing encrypted local payloads, physical history, matching evidence and profile scopes. One transactionally validated migration at most, if a later implementation actually needs one; before it, record export/import schema, conflict fixtures, downgrade/unknown-version handling, limits, scoped cryptographic boundaries and recovery behavior. No new Room schema or IPC change is authorized by this page. The v0.9.6 profile increment and v0.9.8 backup increment must share the same personal-state contract, not duplicate matching or serialization policy.

Tests before implementation acceptance: same title on two profiles is isolated; same title across authorized catalogs resolves only with validated evidence; unresolved state survives round-trip; duplicate/out-of-order operations and tombstones converge; conflicting decisions and rejected matches stay safe; physical resume offsets, disabled sources and credentials never leak across boundaries; old encrypted state remains readable. Physical device and restore acceptance remain separate from CI.
