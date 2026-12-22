# Settings reference

[Documentation home](../README.md)

Most catalog controls live in **Catalog & resources** (Dutch: Catalogus & resources). Changes are independent unless noted. The selected view and preferences are retained; opening the PMII advanced section is a UI action, not an activation.

| Setting | Enabled | Disabled / other choices |
| --- | --- | --- |
| Smart film bundling | Confirmed movies/series are presented together in Seamless | Physical entries remain separate; stored evidence is not erased |
| Local stream matching (PMII) | Uses and develops local identity evidence | Pauses automatic matching; existing stored decisions are not implicitly deleted |
| Automatic Poster Matching | Automatic may confirm strong compatible groups | Off (default): no visual decisions; Observe: suggestions only. Requires PMII |
| Smart playback | Ranks confirmed eligible versions; group play and recommendation | Manual stream selection; no scoring or recommendation |
| Language & subtitle preferences | Two ordered audio and subtitle choices influence actual playback and, if enabled, smart ranking | Normal player selection, without preference scoring |
| Metadata pairing/status | Choose and authorize compatible companion | Core still works without it |
| Visible metadata lookup | Bounded foreground lookup when browsing | Off by default; no automatic visible lookups |
| Detail metadata lookup | Optional enrichment when opening details | No automatic detail lookup |

## PMII advanced controls
Open settings and statistics only when needed. The soft storage budget can be 25, 50 (default) or 100 MiB. At the estimated limit, derived-index growth pauses; it is not a guaranteed limit for the full app storage. Existing decisions remain. Background queue continuation is opt-in and initially requires charging when enabled. Statistics show local processing/storage information, not external analytics.

## Reset and privacy
Reset match decisions only when necessary. Clearing metadata removes cached enrichment according to the selected action; it is not the same as removing a source or resetting local identity decisions. Revoking companion authorization is separate from clearing its Core preference. Avoid clearing all app data for routine troubleshooting.

[Catalog](catalog.md) · [Metadata](metadata.md) · [Resource limits](../resource-management.md).

## Catalog Time Machine

Open Settings → Catalog Time Machine or the clock in Connections/My Library. Configure startup types per provider, minimum interval, unmetered network, charging and retention. Clear history independently of your catalog and watch state. [Details](../catalog-time-machine.md).

## Local profiles

Select or manage profiles from Settings, Connections or Library. Profile settings survive restart. The owner can grant shared source administration; device-level resource, metadata and timeline policies remain global and owner-managed. Current profile selection is not PIN-protected. [Profile scope](../local-profiles.md).
