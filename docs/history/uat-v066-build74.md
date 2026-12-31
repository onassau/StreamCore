# Code 74 — physical first, secondary screen chrome

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

Code 73 Android CI failed at restricted API lint; device CI failed the real concurrent-writer test (8-second timeout). Code 74 removes the restricted observer and reads the validated, bound physical window SQL through the framework WAL reader instead of Room's coroutine transaction connection. Neither the timeout test nor existing gates are weakened. The tests now exercise the same physical reader as production; 100k ordering comparisons remain in place. The exact device cause is not yet established.

Physical entries render before the optional Seamless projection is enabled (first frame + 200 ms). Matching and metadata continue with their existing P0–P4 scheduling; eligibility, explicit review decisions and cryptographic storage remain unchanged. No schema migration. No full catalog materialization.

Back-navigation screens hide both root bars: details (including episodes), provider management, artwork, settings, series episodes, Time Machine and library opened from a catalog. Root tabs restore their navigation when the child closes. The queue retains its animation and adds a fixed right-hand settings shortcut. The six display stops are Off, P0, P1, P2, P3 and P4 (plus sync); old preferences migrate to equivalent maximum priority. Display only; no scheduling changes.

Verify exact Android and device CI, then upgrade without clearing data. Open Movies, Series and TV repeatedly during background activity; observe physical rows before grouping and stable navigation. Open and close each child screen and settings from the process bar; verify each slider stop and restart persistence. Do not merge to develop or advance v0.6.7 before owner acceptance.

Code 75 follow-up: code 74 debug build, lint and unit tests passed; the device regression still timed out. An independent native read-only SQLite database handle replaces the shared framework pool for file-backed browsing. In-memory fixtures retain the shared read path. The same 8-second gate now records writer-entry versus read timeout separately. Exact UAT remains pending.
