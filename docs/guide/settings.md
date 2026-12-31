# Settings reference

[Documentation home](../README.md)

<img src="../images/showcase/en/settings.webp" alt="Seven groups, no maze. The settings, and one group folded open." width="100%">

Everything stands in seven groups. Open one, tap a subject, and use the arrow to go back.

![Open a group, tap a subject, switch it on or off.](../diagrams/tour/settings.svg)

Settings open as one full screen. At the top you start help or the tour and choose the [app language](../app-language.md); English shows the same groups in English. [Presets and defaults](../help-and-first-start.md#presets). From top to bottom: back, import/export and close; the installed version; and groups you can fold open. Tap a line to go one level deeper; back always returns to where you were. The released v0.6.7 has the same options in an older, ungrouped list.

<table><tr>
<td align="center"><img src="../images/settings.webp" alt="Settings with seven closed groups" width="200"><br><sub>Groups</sub></td>
<td align="center"><img src="../images/settings-groups.webp" alt="A group folded open with its pages" width="200"><br><sub>Folded open</sub></td>
<td align="center"><img src="../images/settings-page.webp" alt="The page Extra subtitles with a back button" width="200"><br><sub>One level deeper</sub></td>
<td align="center"><img src="../images/settings-addons.webp" alt="The add-ons group" width="200"><br><sub>Add-ons</sub></td>
</tr></table>

| Group | Pages |
| --- | --- |
| Profiel en privacy | Profiles · continue watching, history, series progress and connection recovery · screenshots |
| Voorkeuren | Audio, subtitle and metadata language · Smart Play and scores |
| Uiterlijk | Combine versions of a title · process bar · reset search filters (from a catalog tab) |
| Metadata, trailers en processen | Automatic metadata and cache · stream information (MKV) · trailers · pace, and a switch for what is needed now, up next and in the background |
| Catalogus en herkenning | Title and poster recognition (PMII) · title rules · import diagnostics |
| Synchronisatie | Sources at startup · Catalog Time Machine · between devices |
| Add-ons | Choose and pair an add-on for metadata, trailers or device sync, or search for one on GitHub |

A configured add-on shows a small "ingesteld ✅". Pages that change the whole device are visible to the owner profile only. The GitHub link opens your browser; StreamCore itself contacts nothing. Export contains no accounts, keys, provider addresses or catalog data.

Changes are independent unless noted.

| Setting | Enabled | Disabled / other choices |
| --- | --- | --- |
| Smart film bundling | Confirmed movies/series are presented together in Seamless | Physical entries remain separate; stored evidence is not erased |
| Local stream matching (PMII) | Uses and develops local identity evidence | Pauses automatic matching; existing stored decisions are not implicitly deleted |
| Automatic Poster Matching | Automatic (default since v0.8.0) may confirm strong compatible groups | Off: no visual decisions; Observe: suggestions only. Requires PMII |
| Smart playback | Ranks confirmed eligible versions; group play and recommendation | Manual stream selection; no scoring or recommendation |
| Language & subtitle preferences | Two ordered audio and subtitle choices influence actual playback and, if enabled, smart ranking | Normal player selection, without preference scoring |
| Metadata pairing/status | Choose and authorize compatible companion | Core still works without it |
| Visible metadata lookup | Bounded foreground lookup when browsing | Off by default; no automatic visible lookups |
| Detail metadata lookup | Optional enrichment when opening details | No automatic detail lookup |

## PMII advanced controls
Open settings and statistics only when needed. The soft storage budget can be 25, 50 (default) or 100 MiB. At the estimated limit, derived-index growth pauses; it is not a guaranteed limit for the full app storage. Existing decisions remain. Processing outside the app is on since v0.8.0 and only runs while charging. Statistics show local processing/storage information, not external analytics.

**Stored pictures** sets how much space posters and backdrops may take: 256 MB, 512 MB (default), 1 GB or 2 GB. They are encrypted. When it is full, the pictures you have not seen for the longest time go first. See [less data and battery](../data-and-battery.md).

## Reset and privacy
Reset match decisions only when necessary. Clearing metadata removes cached enrichment according to the selected action; it is not the same as removing a source or resetting local identity decisions. Revoking companion authorization is separate from clearing its Core preference. Avoid clearing all app data for routine troubleshooting.

[Catalog](catalog.md) · [Metadata](metadata.md) · [Resource limits](../resource-management.md).

## Catalog Time Machine

Open Settings → Synchronisatie → Catalog Time Machine or the clock in Sources/Library to configure recording and retention. **Bronnen bij opstarten** in the same group sets startup types per provider, minimum interval, unmetered network and charging. Clear history independently of your catalog and watch state. [Details](../catalog-time-machine.md).

## Local profiles

Select or manage profiles from Settings, Sources or Library. Profile settings survive restart. The owner can grant shared source administration; device-level resource, metadata and timeline policies remain global and owner-managed. Current profile selection is not PIN-protected. [Profile scope](../local-profiles.md).
