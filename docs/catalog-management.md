# Catalog Management v0.4 — development log

Base: CI-verified v0.3.2-alpha (f02884b), separate feature/catalog-management-v04-final branch. Debug signing and deferred issues unchanged.

## Increment 1: browsing

- SQL-backed alphabetical ascending/descending order, deterministic source/ID tie-breaks. No full-catalog materialization.
- Searchable group picker with committed-row counts; all groups/reset and selected group visible.
- Persist source, group, title sort and favorites-only choice per media kind and source. No credentials in preferences.
- Existing paging, favorites, search, guide and import generation behavior preserved. No schema migration in this increment.
- Instrumentation tests for ordering, group counts, staging isolation and preference scope; existing 100k test retained.

Still open: provider order and real date metadata, country/group/item visibility rules including EPG, selective synchronization, branding, additional regression tests. Do not publish this partial increment as complete v0.4. CI and device tests pending.
