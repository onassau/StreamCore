# Seamless Failover · v0.6.1 · versionCode 42

[Playback Continuity](playback-continuity.md) · [Roadmap](personal-library-roadmap.md)

<img src="images/showcase/en/failover.webp" alt="A stream breaks, your evening does not. The versions of a film, and its page." width="100%">

A stream can break off at the best moment. When you switch this on, StreamCore checks another version and goes on where you were.

![A stream stops, the next version is checked, and the film goes on.](diagrams/tour/failover.svg)

In Settings → Profiel en privacy → Verder kijken en geschiedenis, turn on **Seamless Failover** (default off). It is stored locally, not enabled by an add-on. Existing same-stream recovery remains available with the feature off; the stricter error classifier avoids retrying authorization or unsupported media as network outages.

![Sequential failover](diagrams/seamless-failover.svg)

> **Since v0.9.3 (build 159):** the same stream through another account of the provider counts as a confirmed alternative, and comes after every other version. Its place is shared; see [one stream, several accounts](stream-accounts.md).

## Recovery behavior

1. Preserve the last position observed during actual playback. Retry a transient connection failure at 1, 2 and 4 seconds, at most three times in a playback session; an opt-in mid-playback buffering stall lasting 25 seconds enters the same budget. Explicit manual retry is available, not an automatic loop. HTTP 408/500/502/503/504 are transient candidates; HTTP 401/403/429, certificate/cleartext policy, decoder and unknown errors do not trigger recovery. One decoder error does since v0.9.2 (build 155): when Android takes the decoder back for something else (Media3 code 4006), the same stream is asked again in the same three attempts. It never leads to another stream and is not counted against this one. Opt-in movie/episode loading has no additional Media3 load retries.
2. After retries are exhausted, look for a distinct, locally confirmed movie alternative in the exact original browse scope. Unknown, rejected, conflicting, hidden, filtered, disabled or unsafe candidates are excluded. Alternatives are never probed in parallel. Poster-only confirmation allows a manual offer, not automatic transfer.
3. Automatic offer requires a known matching release year, no explicit edition/cut markers, a previously observed physical checkpoint with known duration within one second of the current film and a valid target time. Matching durations are a heuristic, not evidence that cuts are identical. A short cancellable notice precedes switching; uncertain candidates require explicit acceptance.
4. The old player is disposed and its in-flight HTTP calls cancelled before any new playback is created. Wait briefly, revalidate the physical rows and PMII relation/filter scope, and check a fresh account status for Xtream (bounded to 12 seconds). A full/expired/blocked account or unavailable account check stops the switch. No concurrent media probe, no account bypass. M3U providers may not expose quota information; only one Core player is used.
5. The alternative prepares **paused**, then checks its actual seekability and duration. If the timeline matches the previous observation within one second, resume around the original checkpoint; otherwise ask whether to start at zero or explicitly seek (only if seekable and in bounds). Closing or cancelling never marks the alternative watched or writes its checkpoint until real playback. One alternative per user-initiated session; a failed alternative does not recurse. Backgrounding aborts pending automatic recovery; restart does not autoplay.

The original and alternative keep independent physical watch entries. Core never copies the original watch history to a different stream; any alternative checkpoint comes only from actual playback. No DB migration, external AI or add-on. Cross-episode alternatives and logical season identity are deferred until Series Intelligence; individual episodes already use bounded same-stream reconnect. Live TV retains existing same-stream behavior; no TV failover in this increment. Continue Watching or another entry lacking a complete browse scope cannot automatically switch to another physical stream.

## Acceptance

- With the feature off, no alternate stream opens; toggle survives restart.
- Simulate connection loss during a movie/episode. Three retries, one bounded alternative for eligible movies, explicit cancel. No background restart or loop.
- Confirm a distinct film release with a known observed equal duration; check switch notice and actual resumed timestamp; reject an unknown/different cut or restart explicitly. Old checkpoint remains and alternative progress is written only on actual playback.
- Try same title different year, rejected/possible relation, filtered/hidden provider, expired/full account and HTTP/security failures: no unauthorized automatic alternative.
- Test one-connection provider and verify previous connection is freed before the next media request. Test background/close during account check and failed alternative. This is physical acceptance, not inferred from unit tests.
- JVM tests cover classification, candidate eligibility and timeline risk. Android integration/CI and physical network fault-injection independent; no physical acceptance claimed yet.


## Automated verification · 20 December 2026

Exact application source [d0a9094](https://github.com/onassau/StreamCore/commit/d0a90947b4e902bb4d75c33b27452ad730fd15fc), versionCode 42: [Android CI](https://github.com/onassau/StreamCore/actions/runs/50556483228) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/50556483311) completed successfully, including required gates, independent companion and optimized unsigned release checks. [StreamCore Test APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/50556483228/artifacts/17337761762) is the side-by-side debug variant, not the signed Core release. Physical network interruption, handoff and provider connection-quota acceptance remain open. No v0.6.2 implementation or signed publication yet.
