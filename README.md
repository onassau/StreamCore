# StreamCore — Android IPTV player

**0.1.0-alpha · native Android · local-first · no ads · no telemetry**

StreamCore is a client for user-supplied, authorized IPTV sources. It does not contain channels, credentials, subscription services or external metadata APIs. The app has five Material 3 destinations: Connecties, Movies, Series, TV and EPG.

## Build and install

Requirements: JDK 17, Gradle 8.9, Android SDK platform 35 and Build Tools 35.0.0. The project's dependency versions are pinned. The Gradle wrapper JAR is not included because it could not be downloaded in the authoring environment.

### Recommended: GitHub Actions (private repository)

1. Create an empty private repository named `streamcore` on GitHub (no initial README).
2. Extract this ZIP and open the `streamcore` directory in a terminal.
3. With the GitHub CLI installed and authenticated, run:

```bash
git init -b main
git add .
git commit -m "Initial StreamCore Android alpha"
gh repo create streamcore --private --source=. --remote=origin --push
```

If you already created the repository in step 1, use `git remote add origin https://github.com/YOUR-ACCOUNT/streamcore.git` and `git push -u origin main` instead of `gh repo create`.

4. Open Actions → Android CI → latest successful run → Artifacts → `StreamCore-debug-apk`. Download the ZIP, extract `app-debug.apk` and install it on Android after granting the installer permission to install unknown apps.

The workflow runs unit tests and lint before compiling the debug APK. No production signing key or credentials are supplied. GitHub-hosted CI debug keys may change between builds; uninstalling a differently signed APK deletes local app data. For stable upgrades configure a persistent release signing key locally or through appropriately scoped CI secrets. Do not commit keys.

### Android Studio / local build

Open this directory as a project in Android Studio, select JDK 17 and install SDK 35. With Gradle 8.9 available:

```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Optional: `gradle wrapper --gradle-version 8.9` to generate a wrapper. Open the Android Studio Gradle tool window to sync and run on a connected device. The debug APK requires Android 10 or later.

## How to use

- Connecties → Bron toevoegen → Auto, Xtream, M3U or Direct. Use a URL with scheme (`https://` preferred); legacy `http://` requires explicit consent.
- Xtream: base URL, username and password, or a full `get.php` / `player_api.php` URL. M3U: playlist URL; HLS manifests become a single stream. Direct: a known media URL (for extensionless direct streams select Direct explicitly).
- Add an optional XMLTV EPG URL, otherwise try Xtream XMLTV or a playlist's EPG header. Save and sync. Account status, active/max connections, expiry and timestamp appear per source when supported.
- Movies, Series and TV have source/group filters, search and favorites. Series details load episodes on demand. Playback supports Media3 controls and VOD resume. EPG matches exact `tvg-id`/Xtream EPG channel IDs and shows day-based programme cards.
- Refresh account status independently, or refresh complete catalogs using the top action. Sources and catalog snapshots survive app restarts in encrypted local files.

## Implemented and not yet validated

- Implemented: multi-source CRUD, Xtream API, M3U/HLS detection, account metadata, VOD/live/series catalogs, on-demand episodes, XMLTV/GZIP parsing, five screens, Media3 playback wiring, favorites and VOD position, encrypted storage, CI workflow.
- Verified in the authoring environment: 12 standalone Kotlin checks (`tools/check-core.sh`) for the pure model/M3U core. See `docs/core-test-results.txt`.
- Not verified: Android Gradle build, device UI, Media3 decoding, TLS/provider interoperability, encrypted storage on real devices, CI execution. No Android SDK/Gradle or dependency internet access was available. This is source code, not a compiled APK.
- Account data is provider-reported; M3U-only accounts may not expose expiry or connections. 0 as maximum is not interpreted as unlimited; totals are shown only when all enabled distinct accounts provide a finite positive maximum. Status is a snapshot, not a real-time guarantee.
- M3U movie/episode classification is heuristic. Xtream is an unofficial family of compatible endpoints and response shapes may differ. API redirects across hosts are rejected by design. HLS VOD detected as a standalone URL is grouped under TV in this alpha unless explicitly classified otherwise. Plain HTTP is opt-in. Media libraries may contain credential-bearing URLs; encrypted storage protects them at rest, but transport and third-party media library behavior require device testing.
- Planned: Room + FTS, per-account deduplicated requests, background sync with WorkManager, fully aligned scrolling EPG grid, manual mappings, poster grids/artwork, adaptive navigation rail, Android TV remote support, stable release signing, PiP, casting, catch-up, detailed playback diagnostics, notifications, failover, export/import, benchmarking and integration tests. Current JSON snapshot storage is intentionally a small alpha implementation, not validated for 100k+ media items.

## Documentation

- [Architecture and decisions](docs/architecture.md)
- [Acceptance checklist](docs/acceptance.md)
- [Local core checks](docs/core-test-results.txt)
