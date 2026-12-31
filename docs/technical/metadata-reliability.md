# Metadata reliability · v0.6.7 code 86

[Handbook](../README.md)

*Changed since, in build 161: an answer holds for 7 days instead of 24 hours, "no certain match" is remembered for work that starts by itself, and the streams of the title are part of the question. See [less data and battery](data-and-battery.md).*

The previous Companion guard allowed 45 API attempts per rolling minute and returned rate_limit on locally refused requests. This was not proof of upstream HTTP 429. Core now waits and retries the same IPC operation on a rate response, keeps the title in the active queue, and records the failed attempt separately. A cancellable wait still yields to higher priority; moving out of the viewport drops the obsolete viewport plan, not a negative match. A real failure remains an error. Companion adds adaptive spacing, starting at 2000 ms with 100 ms increments, manual override and conservative local rolling ceiling. HTTP Retry-After always wins. The optional v2 apiIntervalMs request (0 = auto) / response (learned interval) is backward compatible; no provider credentials cross IPC. Artwork CDN limits remain separate.

MKV detail inspection is opt-in and operates on each exposed physical film variant and the opened episode, never all series episodes. Reuse fresh playback observations; inspect sequentially while resumed, cancel on close or playback. Accept validated 206 ranges and a bounded prefix of HTTP 200 when a provider ignores Range; validate redirects (maximum three, no HTTPS downgrade), no credential forwarding. Auto uses the nearest-rank P95 of the last 100 successful required header sizes, rounded up in 64 KiB steps, initial 1 MiB. Incremental parsing can grow to 4 MiB maximum; manual 64 KiB–4 MiB hard budget, up to 20 seconds total and at most two sequential range bodies. Partial reads and non-MKV containers are unknown, not empty tracks. Real provider behavior remains unverified.

Portable JSON schema 1 exports allowlisted device-owner preferences and safe display controls, and validates all values before merge. It excludes credentials, source identities/URLs, provider-specific navigation and labels, pairing pins, approval/trust state, local content/file references, cache/history, learned values and custom title markings. Import requires confirmation and reopens the app. It is not a full device backup.

Physical release acceptance must include real-source rate retry, one-connection behavior, settings round trip and upgrade on both signed APKs.

## Completed evaluation admission

A separate bounded persistent Room ledger stores completed metadata evaluations for 24 hours, across P0–P4 and process restarts. Confirmed bundles may share a result only when the current publication and member evidence agree. No successful marker for throttling, timeouts, cancel, incomplete poster evidence or an unsuccessful guarded write. Original poster fingerprints are reused until locator/evidence/algorithm changes; unchanged completed bundle snapshots and their valid publications are reused instead of rerunning matching. Local evidence checks precede new queue admission and are repeated at execution. Explicit manual requests remain available. No provider URLs, tokens or passwords are exported.

## Owner feedback · 22 December 2026

Owner accepted Core code 85 and Companion code 10 physical UAT except MKV inspection, and explicitly waived repeat physical UAT for the next green release candidate. Follow-up screenshots show transient search splits and unprocessed recommended matches. Code 86 applies the same authoritative publication to search and normal grids, retains membership during a window refresh, and removes search-only ephemeral attachments. The old evaluation-v2 markers are invalidated; only an actual empty candidate search receives a negative per-stream marker. A unique exact recommended match with unknown source year and known candidate year after built-in cleanup can be accepted; learned rewrites, conflicting years and competing candidates remain manual. New real-provider behavior is not claimed to have passed physical UAT.
