# StreamCore Metadata for TMDB (review project)

Separate Android application, package nl.streamcore.metadata.tmdb. Not included in the root StreamCore build. No APK from this directory is currently intended for distribution. The base app remains fully usable without it.

Build locally with JDK 17, Android SDK 35 and Gradle 8.9: `gradle -p addons/tmdb :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.

This increment implements the search adapter with a fixed HTTPS production origin, bearer authentication, bounded responses, no redirects and local rate-limit backoff. Tests use synthetic responses and a loopback mock server, never real credentials. The activity validates the versioned request and shows a review-only message. It does not collect a key, call TMDB or return a match yet.

Activation gates: verify actual API terms accepted during registration, approved logo and attribution placement including host presentation, privacy disclosures, encrypted token storage, explicit lookup and result selection, cancellation and integration tests. Use the user's API Read Access Token only in the companion; no token in the core. No claim that this is a distributable F-Droid add-on or that the core is guaranteed free of AntiFeatures. Before submitting Core, consider a separate public source repository for the companion or explicit source exclusions required by maintainers.

Owner decision: all service-specific names, branding, credentials, API endpoints, configuration and required attribution belong in this add-on. Do not send branded UI or require the Core host to render service-specific attribution. If the applicable API terms require host-side branding, keep the integration disabled until a compliant design is approved; no license or attribution workaround. The Core app and store listing must remain generic. No live activation yet.
