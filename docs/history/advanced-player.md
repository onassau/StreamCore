# Advanced player v0.3.0-alpha — first implementation

> **Archive.** This page is kept as a record and is no longer updated. Today's behavior is in the [handbook](../README.md).

- Embedded audio and subtitle selection by language, track number, forced/SDH flags and supported status, with persistent default language preferences.
- Hidden left/right quarter brightness and media volume gestures, central horizontal seek, double tap +/-10 seconds, seek bar for seekable media, fit/fill/zoom, fullscreen, orientation controls, lock, speed.
- Bounded three-attempt network-error recovery, manual retry, stream format/resolution/FPS/bitrate and retry count. No raw stream URLs in UI diagnostics. Existing OkHttp HTTPS/HTTP consent checks retained.
- Next episode with cancellable five-second countdown at actual end, using the loaded series episode list, releasing the current player before invoking existing account/URL checks. Background pause preserved.
- Periodic VOD position save, existing history model unchanged.
- Ordinary debug signing unchanged by owner request; no tags or signed release triggered. Issues #1/#2 intentionally deferred. Existing catalog/EPG schema and import unchanged.

## Acceptance

Unit fixtures cover gesture math, seek boundaries, track labels, retry bounds, next episode ordering. Existing catalog and XMLTV instrumentation suite remains enabled on this branch. Device tests needed for multi-track media, controls, orientation/fullscreen/brightness restoration, live non-seekable streams, connection release, transient failure recovery and automatic episode advancement. A green build does not prove these device scenarios. Still open: PiP, subtitle styling/delay, buffer/decoder presets, actual dropped-frame stats, intro/credit markers, external player/cast and signing. This is the first v0.3 increment, not a feature-complete milestone.

## v0.3 physical-device acceptance — 2026-12-15

Owner reports UAT complete, except stream diagnostics are partially functional: resolution, AVC and E-AC-3 6-channel audio visible; FPS and bitrate missing on sampled media. Screenshots show nine audio tracks, subtitle track 28, selected languages and next-episode countdown. Record 12 PASS / 13, one PARTIAL (diagnostics), no full failures on the focused checklist. User requested a fourth Stream action separate from display/player settings. Do not treat this as comprehensive network recovery or codec coverage. No provider data or screenshots committed. The v0.3.0 APK remains unchanged; the diagnostic correction is a separate v0.3.1-alpha patch on feature/advanced-player-v03. Catalog Management and branding are not part of this patch. v0.4 starts only after successful CI and device validation of v0.3.1. Signing and issues #1/#2 remain deferred.

## v0.3.1 diagnostics correction

Separate Stream dialog. Distinguish declared source FPS and average/peak bitrate from observed renderer output FPS and last transfer sample. The transfer sample is bytes/time reported by the per-player bandwidth meter; it is not the encoded stream bitrate or a speed test. Hide transfer samples older than 15 seconds. Renderer counter samples reset at seek, pause, decoder change and when opening the panel. Dropped video buffers refer to the current decoder. No extra network requests, no stream URLs or credentials in diagnostics. Unknown source values remain unknown. Unit tests cover calculation, resets and absent metadata. Device retest needed on actual media; no claim that all sources provide nominal bitrates.

## v0.3.1 acceptance and v0.3.2 immersive landscape patch

2026-12-15: owner explicitly accepted v0.3.1. All 13 focused v0.3 scenarios are accepted cumulatively. Additional feedback: landscape playback must immediately hide Android status/navigation bars (clock, battery, gesture handle). v0.3.2 derives immersive mode from actual configuration orientation; portrait starts with normal system bars and offers manual fullscreen. Rotation into landscape resets the portrait-only choice, returning to portrait shows system bars. Landscape cannot toggle immersive off; Back exits playback (after unlocking if needed). Edge swipes can temporarily reveal Android system controls. Reapply immersive on window focus/resume and restore bars on leaving playback. Preserve resize mode, playback session, screen cutout safety for controls, orientation preference, credentials, signing and existing regressions. Unit test covers orientation policy; physical system-bar behavior remains untested on this patch. Owner waives additional device UAT before v0.4; CI and artifact verification still required. No catalog or branding changes in this patch.
