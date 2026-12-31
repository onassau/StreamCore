# v0.2.1 EPG compatibility hotfix

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Observed EPG IllegalStateException on device, 0 programmes. Root cause not proven without redacted diagnostic data. Existing parser explicitly threw IllegalStateException on any DOCDECL, including ordinary XMLTV external DTD declarations. This patch accepts only inert tv/SYSTEM declarations while keeping DTD processing disabled; no external fetch or internal entity subset is allowed. Reject non-TV root, invalid XML and empty matched guide refresh without replacing active guide. Add device fixtures for plain, gzip, normal external declaration and internal entity rejection. Keep existing decompression limits. Also refresh account metadata after import phase changes and record catalog attempt at start. No Room schema or playback changes. Re-test using authorized provider.
