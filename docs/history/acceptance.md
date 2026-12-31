# Acceptance checklist — run on real Android after successful CI

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

> [v0.5.12 owner acceptance, 9/9 passed](uat-v0512-2026-12-18.md) · [Release verification](../release-process.md). The checklist below is retained from the initial alpha.


## Build
- [ ] Gradle resolves all dependencies, Kotlin/Compose compile and Android lint passes.
- [ ] Debug APK installs on Android 10+; test at least one current Android device and a foldable.

## Connecties
- [ ] Add two authorized Xtream providers; account status, active/max, expiry and last checked timestamp match API.
- [ ] Add the same Xtream account via get.php; totals do not double count.
- [ ] Add a regular M3U playlist without account API; show unknown rather than fictional values.
- [ ] Add HLS master/media playlist: one playable item, no variant/segment pseudochannels.
- [ ] Add direct stream; no connection consumed before playback.
- [ ] Edit, disable, enable, remove sources; verify persistence after force stop.
- [ ] HTTP rejected without explicit opt-in; HTTPS-only HLS rejects HTTP subresources.
- [ ] Offline/error states preserve existing catalog and mark failed refresh.

## Media / EPG
- [ ] Catalog grouping, provider filters, search and favorites work across multiple sources.
- [ ] Xtream movie and episode playback; resume position after closing player.
- [ ] Switch live channels; previous connection released by provider.
- [ ] XMLTV plain and gzip, timezone conversion, exact channel matching, date navigation.
- [ ] Malformed XML and oversized data rejected; test memory footprint with large catalogs.
- [ ] Verify Media3 playback controls, rotation, background pause and network-error retry.

## Privacy and security
- [ ] No advertising or telemetry traffic.
- [ ] Local files encrypted; credentials absent from UI overview and app logs; inspect library/OS logs too.
- [ ] Verify TLS failures rejected and API redirects constrained.
- [ ] Verify no exported activities beyond launcher, no unnecessary permissions, no backup of secrets.
