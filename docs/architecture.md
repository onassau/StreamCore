# StreamCore — Software Architecture Description (v0.1 alpha)

> Historical initial-alpha baseline document. For actual v0.5.0-alpha scope and verification see [branch project snapshot](project-plan.md) and [README](../README.md). Historical requirements and results are preserved.


## Context and scope
Native Android media client. User configures their own authorized sources. No central account service, cloud, ads, analytics or bundled media. Target Android 10+, SDK 35. App ID `nl.streamcore` is provisional.

## Logical view

```mermaid
flowchart TD
  UI[Compose / Material 3: 5 destinations] --> VM[MainModel / UI state]
  VM --> P[Provider gateway]
  VM --> S[Encrypted local snapshots]
  P --> X[Xtream JSON API]
  P --> M[M3U / HLS parser]
  P --> E[XMLTV / GZIP parser]
  UI --> A[Media3 player]
  A --> R[Authorized media origin]
  S --> K[Android Keystore / AES-GCM]
```

## Implementation mapping
| Component | Responsibility |
|---|---|
| Model.kt | Source, account, media, programme types; validated URI handling, Xtream URI construction and expiry conversion |
| M3u.kt | Pure Kotlin parser, relative paths, classification, HLS distinction, EPG discovery, deduplication |
| Provider.kt | Account/catalog/series API, bounded HTTP, XMLTV and GZIP parser |
| Store.kt | Atomic encrypted config, cached snapshots, favorites and positions; backup disabled |
| MainActivity.kt | ViewModel orchestration, Compose screens, UI navigation, Media3 playback lifecycle |

## Architecture decisions
- ADR-001: Native Kotlin / Compose / Material 3 with pinned dependencies. Debug APK pipeline first; production signing is out of scope.
- ADR-002: Local-first. Encrypted JSON snapshots rather than Room in the first alpha, with no external backend. Migration to indexed Room/FTS is planned before large catalog production use.
- ADR-003: Xtream account metadata is authoritative only as provider-reported timestamped data; unsupported values remain unknown. No stream probing to discover concurrency limits. A finite known aggregate excludes duplicate credentials on the same base URL.
- ADR-004: Media3 player uses one playback instance at a time; release when leaving player, pause on background. The provider may delay releasing its connection counter.
- ADR-005: HTTPS default; per-source explicit HTTP opt-in. Credentials in queries and paths are considered secrets. API redirects limited to same host/port, no HTTPS downgrade. Media client blocks non-HTTPS requests for HTTPS-only sources. No application request logging. OS/library logging and external media hosts need further security review.
- ADR-006: Direct streams are not opened for validation, preventing accidental connection consumption. Account API requests and playlist/EPG retrieval are separated from playback.
- ADR-007: UI uses simple lists and day-based horizontal programme cards initially. Adaptive tablet/TV layouts, artwork and truly time-aligned EPG grid remain follow-up work.

## Risks
Unofficial Xtream variants, provider rate limits, large playlists/EPG memory footprint, missing metadata, incompatible codecs and cleartext legacy providers. API requests are sequential and bounded; snapshots are retained on errors where possible. Catalog warning states may be partial. No DRM circumvention or bundled streams.

## Current modular metadata architecture (v0.5.2 development)

![Core and optional companion separation](diagrams/metadata-companion.svg)

This visual is a later architecture increment; it does not replace the historical initial-alpha view above. See [current metadata architecture](metadata-extension.md) and [visual documentation](diagrams/README.md).
