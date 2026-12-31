# v1.3.x — Family Controls & Statistics

[Handbook](../README.md)

Owner direction, 22 December 2026: the former v0.6.7 scope is moved in full to a post-stable release train. Planned only. v0.6.6 user profiles remain local personalization, not authenticated parental protection. v0.6.7 is now [Trailers, Extras & Companion Experience](../history/trailers-extras-companion.md). v1.2.x [Distributed Stream Intelligence](distributed-stream-intelligence-roadmap.md) remains unchanged.

Candidate engineering increments, not promised PATCH-feature releases:
1. Profile Security & PIN — authenticated owner/guardian and protected profile switching; durable local authorization and PIN attempt bounds.
2. Family Policy Engine — Core-owned age/category/source eligibility; conservative unknown-age handling for configured child policy; no addon can loosen local restrictions.
3. Universal Content Protection — same decision on catalog, search, history, My Library, details, EPG, Time Machine, notifications, extras, offline and alternate playback paths; no data leaks.
4. Personal Viewing Statistics — isolated actual observed playback time and completion, no artificial contribution from seeking/pausing/failover or trailers; persistent, bounded, privacy-conscious.
5. Family Management — compact central settings and profile management; optional individual exceptions, temporary approval, time limits and schedules subject to scope review; no blanket access to another adult's history.
6. Optional Family Policy Extension Readiness — signed/versioned scoped proposals, independently trusted guardian/child mapping, conflict and revocation tests, offline last valid policy; no remote PIN reset or automatic admin escalation. Transport separate, no standalone mandatory addon.

Core-only operation, migration from existing local profiles, real-device tests, exact-head CI, upgrade and security review required. Feature release versioning follows SemVer after stable v1.0; use v1.3.0 target with compatible patches, or allocate a future minor for separately released new functionality. No implementation authorized here.
