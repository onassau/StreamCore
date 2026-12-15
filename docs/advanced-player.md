# Advanced player v0.3.0-alpha — first implementation

- Embedded audio and subtitle selection by language, track number, forced/SDH flags and supported status, with persistent default language preferences.
- Hidden left/right quarter brightness and media volume gestures, central horizontal seek, double tap +/-10 seconds, seek bar for seekable media, fit/fill/zoom, fullscreen, orientation controls, lock, speed.
- Bounded three-attempt network-error recovery, manual retry, stream format/resolution/FPS/bitrate and retry count. No raw stream URLs in UI diagnostics. Existing OkHttp HTTPS/HTTP consent checks retained.
- Next episode with cancellable five-second countdown at actual end, using the loaded series episode list, releasing the current player before invoking existing account/URL checks. Background pause preserved.
- Periodic VOD position save, existing history model unchanged.
- Ordinary debug signing unchanged by owner request; no tags or signed release triggered. Issues #1/#2 intentionally deferred. Existing catalog/EPG schema and import unchanged.

## Acceptance

Unit fixtures cover gesture math, seek boundaries, track labels, retry bounds, next episode ordering. Existing catalog and XMLTV instrumentation suite remains enabled on this branch. Device tests needed for multi-track media, controls, orientation/fullscreen/brightness restoration, live non-seekable streams, connection release, transient failure recovery and automatic episode advancement. A green build does not prove these device scenarios. Still open: PiP, subtitle styling/delay, buffer/decoder presets, actual dropped-frame stats, intro/credit markers, external player/cast and signing. This is the first v0.3 increment, not a feature-complete milestone.
