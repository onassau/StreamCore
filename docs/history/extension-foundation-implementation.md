# Generic extension foundation (0.6.9 development)

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

> **State now, 29 December 2026:** this page records v0.6.9. Sending and receiving bundles between devices is built since v0.6.14 and released; see [sync between devices](../technical/bundle-knowledge-sync.md). Current state: [What works, and how we know](../what-works.md).

Core owns local authorization. ProviderIntersection is a pure helper: exact ASCII DNS configured host, HTTP(S), no subdomain collapse, no IP or ambiguous Unicode endpoints; already IDNA-encoded hosts supported. Only eligible, canonical item tokens may be intersected, and live authorization must be rechecked before a commit. Tokens use HMAC-SHA256 with a 32-byte authenticated-session secret supplied by the future transport; that secret must not be public or derived from a household ID. Canonical encoding is 32-bit big-endian byte length followed by UTF-8 bytes for each field. Provider token fields: SC-SCOPE-PROVIDER-1, hostname. Item token fields: SC-SCOPE-ITEM-1, provider token, canonical item identity. The helper is not private-set-intersection networking and does not establish secrets.

BundleRevisionRepository is a Room-backed local CAS storage primitive (schema 16, non-destructive migration). A matching expected revision and changed fingerprint allocates the next revision; equal content is a no-op; retired IDs cannot be reused. It supports nesting in an outer Room transaction. The canonical snapshot builder, actual publication/migration of existing bundles, alias lineage, bounded retention/change feed, and capability gateway are not yet implemented. No revisions are allocated to existing bundles by the migration. Core works independently of these optional pathways.

Verification: unit fixtures for domain and intersection; Android fixture for durable store/reopen, conflict, rollback, retirement and kind isolation; migration fixture asserts old committed catalog remains. Not physical UAT or proof of a functioning Mesh. No external service or permissions added.
