# Watching on another device: the StreamCore half

[Handbook](../README.md) · How to use it: [Watching on another device](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/watch-on.md)

StreamCore writes and reads the question, the reply and the place; Mesh carries them.

## The contract

There is no new operation in Mesh IPC 1. A question and its reply ask for [the highest priority](bundle-knowledge-sync.md#what-goes-first); a place travels in the background. A message is an ordinary bundle of the [film sync](bundle-knowledge-sync.md) with namespace `streamcore.watch` and as external identity `ask`, `answer` or `place`. The tokens are made with a key of their own, `HMAC-SHA256(session key, "SC-WATCH-ON-1")`, so an older StreamCore finds nothing in common and stores nothing. The content is JSON.

| Message | Fields |
| --- | --- |
| `ask` | `v` 1, `id` (UUID), `rev`, `at`, `from`, `stop`, `position`, `duration`, `episode` for a series |
| `answer` | `v` 1, `id`, `rev`, `reply`: `WATCHING`, `LATER` or `UNABLE` |
| `place` | `v` 1, `device` (random), `from`, `at`, `seen`, `who`, `position`, `duration`, `episode` |

- Times are in milliseconds. `episode` is season and number, such as `1x2`.
- The highest `rev` of a question counts. `stop` takes it back.
- **Open for other receivers.** A reader ignores fields that it does not know, and only needs to understand `ask` and send `answer`. A TV app or another kind of device can take part later without a change for the apps of today. None exists yet.
- [Shared changes to a film series](film-series.md#between-devices) travel in the same way since v0.9.2 (build 146), with a namespace and a key of their own.

`WatchOn.kt` holds the messages and rules, `WatchOnUi.kt` the screens. What is sent and received is stored encrypted on the device and left out of backups.

## Tested

Unit tests cover the messages, the twelve hours, taking back, replies, places and profiles. Device tests cover both sides on screen, and that an older key finds nothing. The workflow with two emulators and the real Mesh sends a film, accepts it, and hears back where it stopped. Not yet tested on physical devices, with a real provider, or with an app that Android has put to sleep.
