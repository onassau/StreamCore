# StreamCore — Core & add-on roadmap

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

Owner direction, 23 December 2026: simplify delivery first; then prioritize Synced Devices Mesh over other new feature trains. This is a living roadmap, not a release claim. Core v0.6.7 (build 86) and Metadata Companion v0.1.7-alpha (build 11) are published. Core v0.6.8 (build 87) is in development; Corrected feature SHA 932c455 passed Android CI #335 and catalog integration #285; universal rule reindex and multi-reference poster matching remain open.

## 1. Immediate priorities

1. **Delivery simplification (Core and all add-ons):** one working branch per increment, no separate branches for corrections/docs, one authorized integration PR, automatic merge after required checks where explicitly approved and configured. No repeated owner GO for already authorized development; report only genuine blockers and release decisions. Keep existing protected release flow until an alternative has been implemented and verified.
2. Finish v0.6.8 title-rule reconciliation, multi-reference poster matching and regression fixes. Preserve manually confirmed/rejected evidence and original physical stream identity.
3. **Synced Devices Mesh v0.1.0 pilot and generic Core readiness** immediately thereafter, before backup/discovery and other new product milestones. Validate real-source import integrity and legacy duplicates locally; do not treat green synthetic tests as physical acceptance.
4. Continue remaining Core and add-on roadmap. Separate independent add-on versions; increase each Android versionCode monotonically.

## 2. Core

| SemVer | Feature / milestone | State |
| --- | --- | --- |
| v0.6.7 | Trailer & Companion Experience (local trailer foundation; online discovery not shipped) | Released |
| v0.6.8 | Dynamic Title Rules, Universal Matching, Detailview | In development |
| v0.6.9 | Synced Devices Mesh readiness: generic capability, validated export/import, dedup and local metadata reuse | Proposed accelerated increment |
| v0.6.10 | Encrypted Backup & Restore | Planned, proposed shifted from v0.6.9 |
| v0.6.11 | Personal Library Consolidation & add-on readiness validation | Planned, proposed shifted from v0.6.10 |
| v0.7.x | Discovery Engine, Recommendations & Swipe to Watch | Planned |
| v0.8.x | Voluntary Support (no payment SDM, ads or paid gates) | Planned |
| v0.9.x | Android TV, Accessibility & F-Droid readiness | Planned |
| v0.10.x | Advanced Playback & Performance | Planned |
| v1.0.0 | Stable Release | Planned |
| v1.1.x | Advanced Live TV & EPG, multiview and timeshift evaluation | Planned |
| v1.2.x | Deep Stream Inspection & Distributed Stream Intelligence (expand the early SDM pilot) | Planned |
| v1.3.x | Family Controls, Parental Controls & Viewing Statistics | Planned |

The precise accelerated Core patch numbers are proposals implementing the owner's priority; the broader release trains retain the [project plan](project-plan.md). Media downloads and self-hosted media servers are outside scope. F-Droid acceptance/classification is not guaranteed.

## 3. Metadata Companion (TMDB)

| SemVer | Feature | State |
| --- | --- | --- |
| v0.1.7-alpha | Metadata, artwork, secure pairing, adaptive API pacing | Released |
| v0.2.x | Metadata enrichment & discovery | Planned |
| v0.3.x | Trailer integration | Planned |
| v0.4.x | Distributed API lookups & shared knowledge | Planned; minimal generic integration may be pulled forward for SDM pilot |
| v1.0.0 | Stable Release | Planned |

## 4. Synced Devices Mesh (SDM) — next add-on

| SemVer | Feature | State |
| --- | --- | --- |
| v0.1.0-alpha | Secure household pairing, local encrypted transport, shared approved metadata/matching knowledge, bounded deduplication pilot | In development |
| v0.2.x | Shared catalog knowledge, incremental deltas, conflict review and reconciliation | Planned |
| v0.3.x | Optional playback continuity & explicitly mapped profiles | Planned |
| v0.4.x | Distributed metadata lookup orchestration, quotas and request leases | Planned; basic dedup/reuse already in pilot |
| v0.5.x | Distributed Stream Inspection & resource orchestration | Planned |
| v1.0.0 | Stable Release | Planned |

### Pilot: enrich a household's authorized IPTV catalog faster

Core remains authoritative. Each device retains its own IPTV provider access and local catalog; the add-on supplies optional scoped evidence/transport. No server, mandatory account, telemetry or shared IPTV/API credentials. Prefer explicitly paired local-network devices; no automatic public discovery or WAN exposure.

- Establish a reviewed versioned capability and Android caller/signer authorization. Pair by explicit user consent, mutually authenticated keys, revocable grants, and encrypted transport using reviewed standard libraries/protocols (no custom cryptography).
- Share only permitted metadata results and provenance, canonical external IDs/title/year/type, approved matching evidence and freshness/revision information. No raw stream URLs, provider credentials, account tokens, personal history or children data by default. Share data only where provider terms permit; do not replicate restricted artwork/content.
- Never assume equal provider IDs across sources or devices. Local Core maps compatible evidence to visible authorized streams, rejects ambiguous identities and preserves manual local decisions. No auto-merge across conflicting years/identities.
- For an agreed request key (metadata namespace/type/title or external ID/year/language), reuse a compatible fresh result locally first; coordinate bounded request claims across available paired peers. One eligible device makes the lookup under its own configured credentials and account limits; share permitted result, not credentials. Handle disconnects, expiry and retry with bounded leases and idempotent application. Duplicate work may occur during partitions; never promise exactly-once network calls. Respect upstream cooldown, Retry-After and provider connection limits.
- Incrementally import/reuse results, not full catalog copies; measure local hit rate, calls avoided, completion time, failures and duplicate requests. Retain independent local functioning without the add-on.
- Pilot acceptance: two devices with overlapping authorized catalog, verified local identity reconciliation on actual data; manual rejection preserved; second device receives permitted metadata without redundant fresh lookup; simultaneous demand, disconnect/reconnect, expiry, replay, revocation, different provider IDs, quotas, nonmatching years, no-secret checks and no-addon regression. Synthetic tests plus real-device acceptance; no real API secrets in CI.

Advanced distributed stream inspection remains in v1.2.x. See [Core capability foundation](core-foundation.md), [import integrity](stream-import-integrity.md), [distributed intelligence](distributed-stream-intelligence-roadmap.md).

## 5. Community Companion

| SemVer | Feature |
| --- | --- |
| v0.1.x | Secure Friends & Invitations |
| v0.2.x | Shared Watchlists & Recommendations |
| v0.3.x | Mutual Discovery & Swipe to Watch |
| v1.0.0 | Stable Release |

All planned, after SDM readiness and separate authorization. Consent, revocation and Core-local profile eligibility apply.

## 6. Potential further add-ons

| Add-on | Scope |
| --- | --- |
| Trailer Companion | Privacy-conscious authorized trailer discovery/playback; no mandatory YouTube/Google |
| TVDB Companion | Optional series metadata |
| IMDb Companion | Optional movie metadata and ratings |
| Trakt Companion | Optional watch history and discovery |
| Family Companion | Optional cross-device family-policy transport; local Core enforcement remains independent |

These are feasibility proposals, not development authorization or claims about APIs/licensing. Family policy transport remains optional rather than required for local parental controls.

## 7. Delivery simplification — proposed operating model

- Keep `main` as published source and `develop` as development integration for now; retain immutable version tags. One branch per increment, all corrections on that branch. No per-fix PR or duplicated GO. No automatic archival/deletion of historical refs.
- GitHub Allow auto-merge was explicitly authorized, enabled and verified for Core and Metadata Companion on 23 December; enable it **per authorized PR** after review of scope. Required status checks, no force push, no bypass and signing protection remain unchanged. The setting does not itself merge any PR. Use merge commits; automatic publication is not implied.
- Avoid duplicate full build/release passes where the same source and verified risk class can be safely reused; any workflow redesign needs exact-SHA and combined-tree validation, fail-closed classification, artifact provenance and tested first adoption. Do not remove tests, secret/history scanning, neutrality, APK scans, upgrade tests, immutable tags or certificate pinning to save time. Docs-only updates should not rebuild APKs.
- Official releases retain explicit publication authorization and isolated signing approval with current keys until the replacement flow is reviewed and verified. Do not touch secrets, environment branch policies or repository visibility merely to reduce clicks.
- Future optional refactor: consolidate release orchestration into one dispatch from a verified protected ref, with signing approval as the only interactive gate and publication anchored to the tested SHA. Requires changes to both workflow and environment policy; not effective yet.
- Do not require owner confirmation for every routine authorized development commit; require explicit approval for public release, security-sensitive changes, new credentials/permissions and any irreversible action. Keep the owner informed of true failures instead of asking them to manage GitHub.

Current effective controls: both Core aggregate checks, protected PR integration and release refs, release immutability and protected signing remain in force. Auto-merge is now enabled for Core and Companion. New Mesh repository has a separate foundation workflow; do not activate auto-merge until mandatory branch checks are configured. See [branching](branches.md), [CI policy](ci-policy.md) and [release process](release-process.md).

[Synced Devices Mesh repository](https://github.com/onassau/StreamCore-SyncedDevicesMesh) — standalone v0.1.0-alpha protocol foundation on `feature/v010-mesh-foundation`; pairing, secure transport, persistence and Core integration are not implemented yet. Transport proposal: optional BLE/mDNS/Wi-Fi/NFC/QR discovery, encrypted local peer sessions, optional user-managed overlay (Tailscale/Headscale/WireGuard), evaluate Iroh/QUIC; signed observations, content addressing, Merkle/delta sync, bounded leases, explicit revocation and local decisions first. No mandatory server/account.
