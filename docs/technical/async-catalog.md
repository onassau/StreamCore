# StreamCore 0.2.0-alpha — asynchronous catalog

[Handbook](../README.md)

Independent design; no GPL source copied. Inspired by the architectural principles observed in M3UAndroid (GPL-3.0), not a fork. The provider parsers were adapted from StreamCore's own v0.1.1.

## Pipeline

User-initiated unique WorkManager request per source; one catalog worker at a time across accounts using a process-wide mutex. Foreground data-sync service supports long imports; Android foreground restrictions and cancellation/network timeouts still apply. Work input contains only local source ID and operation type. Provider callbacks feed a bounded coroutine Flow (64 records); the consumer encrypts payloads and inserts up to 256 records per transaction. Progress is an exact count of staged unique records, separately from visible committed counts. No guessed percentage. Xtream TV, movies, series activate separately; M3U mixed types activate together; EPG is separately refreshed. A failed or cancelled generation is discarded; active generations remain. Abandoned rows are pruned on the next import.

Catalog titles, categories and identifiers are SQLite metadata; URLs, logos, descriptions and EPG descriptions are authenticated AES-GCM ciphertext. A random 256-bit data key is wrapped by the existing Android Keystore-protected storage. Account credentials and full provider configuration remain in that storage. No credentials in WorkManager input or diagnostic messages. App backup remains disabled. No network security relaxation.

Room flows provide counts and progress. Paging 3 limits loaded catalog pages; EPG channel pages and programme queries are separate. Series episodes are resolved on selection. Favorites and playback positions are retained with existing stable IDs. M3U series grouping is upserted by stable series ID. A complete pasted Xtream URL can fill server, user and password locally; HTTP remains opt-in.

Migration: read legacy encrypted snapshot chunks individually, stage media and programmes, activate in a Room transaction and record migration, then remove old snapshots. The original unchunked v0.1.0 snapshot may require a full JSON read during one-time migration. Source configuration and history are retained. Data cannot be downgraded transparently to the old version after successful migration; back up by retaining the original installation/data before upgrading if rollback is essential.

## Validation

Android CI builds and runs core tests and lint. Catalog Android integration workflow runs device tests including 100,000 synthetic entries, 40-row paging, encrypted URLs, deduplication and abandoned generation preservation. These tests are not evidence of live provider compatibility, peak heap profiling, real-device background behavior or APK signing continuity. Existing debug signing may differ between CI runners; uninstalling loses data. Do not remove the previous installation until the signing/update strategy is understood.
