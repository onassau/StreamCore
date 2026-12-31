# 0.1.1-alpha sync resilience

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Device report: account metadata loads; catalog sync terminates app. No Logcat available. Memory pressure is suspected, not proven. Stream responses, checkpoint each catalog category, persist encrypted 256-record chunks via atomic manifest, separate EPG import, preserve previous data on errors, redact diagnostics. EPG is available from EPG refresh or source menu, filters to matched channels. Legacy snapshots are read and migrated on write. Limits: 150k items per imported category/playlist, 100k matched programmes, 128 MiB catalog/XML, 64 MiB M3U, 8 MiB small endpoints; exceeded limits fail explicitly. Physical device test required. No signing key changes. Room/paging planned for still larger catalogs.
