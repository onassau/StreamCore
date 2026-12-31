# v0.6.7 — native local trailers and optional companion readiness

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Owner GO on 22 December 2026 to proceed with trailers after green v0.6.6 code 80 at 900e254. Physical UAT is not recorded as passed. Android CI #283 and Catalog integration #233 successfully completed.

Initial implementation slice:
- Remove runtime external trailer chooser; preserve the unused descriptive v1 intent builder for compatibility fixtures. Trailer descriptions never start external playback.
- Local document picker, explicit link, profile-scoped persistence, confirmed canonical identity where published; physical fallback distinguishes source, ID, title and year. Metadata identity changes conservatively invalidate the old link.
- Separate local Media3 progressive player, content-only data source; no watch-state recording, IPTV connection or external playback. No adaptive remote playlist resolution.
- Optional v2 operation 8 carries bounded provider descriptors only, separated from legacy metadata status and token requirements. Existing status/cancel semantics preserved. Independent trailer host consent and opt-in per registered source; readiness deliberately false until live discovery/playback authorization is implemented.
- Core provider order persists by profile and paired application; no service names or endpoint configuration in Core.
- Existing Companion home retains metadata, credentials, terms, attribution and pairing. A separate trailer-source setup screen is first stage, not the final Material3 onboarding.
- Existing Companion public artifact policy unchanged. No signed release or publication.

Pending: Digital Digest/Archive network adapters, measured catalogue coverage, safe playback grants, verified authorization/rights, offline transfer pilot, full onboarding modernization and exact-head Android/Companion CI plus physical UAT. This slice is not yet a full v0.6.7 acceptance.
