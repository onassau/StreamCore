# Streaming to a TV

Status: v0.7.6 (code 106), first test version, on a feature branch. **Not yet tested on a physical TV.** Target: LG OLED55E8PLA (2018, webOS 4.0, Chromium 53). The wider TV plan is in [webos-onderzoek.md](nl/webos-onderzoek.md) (Dutch).

## What the user sees

1. The cast icon in the player, or **Streamen naar TV** in the menu of a film, episode or channel.
2. A list of TVs. Used ones come first, with the date and a StreamCore mark where StreamCore itself runs. An IP address can be typed when the search finds nothing.
3. The TV asks once for permission. After that the title starts where this device stopped.
4. The remote: pause, seek, volume, full screen, subtitles, audio track, next episode, continue on this device, stop. A bar in the app and a notification stay visible.

Starting another title while a TV plays asks where it should play. The next episode follows by itself when that is switched on in the player.

## How it works

| Part | File |
| --- | --- |
| Search, permission, volume, opening the page | `StreamToTv.kt` |
| Page and WebSocket for the TV | `StreamToServer.kt`, `assets/streamto/receiver.html` |
| Messages, subtitle files, device list rules | `StreamToProtocol.kt` |
| Session and its foreground service | `StreamTo.kt`, `StreamToService.kt` |
| Screens | `StreamToUi.kt` |

This device asks the network for LG TVs (SSDP). At the same time it greets the addresses next to it (at most 254, ports 3001 and 3000), because many routers hold back SSDP. Only a webOS greeting counts; nothing about this device is sent and no permission is asked. It then connects to the TV's own remote-control socket and lets its browser open a page that this device serves. The TV then fetches the stream directly from the provider. No add-on is involved.

## Rules

- **One connection per account.** The player here closes before the TV starts, and background work that reads streams stays away while a TV plays. The page retries a few times, because a provider can need a moment to release the former connection.
- **Progress counts as watching here**: the same checkpoints, watched state and next episode, only for the profile that started it. Profiles cannot be switched during a session.
- **Without this device the TV plays on.** The page reconnects every two seconds. Progress made in between is saved when the connection returns.
- The provider's HTTP setting, account status and source state are checked as for local playback.

## Security

- The owner accepted plain HTTP within the home network for this version (25 December 2026). A stream address can contain account details; it crosses the local network unencrypted. The picker says so.
- The server runs only during a session, only on the home-network address, and answers only on a random 128-bit path. Everything else gets a 404.
- The stream address is sent over the WebSocket after the page has opened, so it is not in the browser history. It is never logged.
- Only private IPv4 addresses are contacted. An answer that points to another host is ignored.
- The TV's permission key is stored encrypted. Its self-made certificate is remembered at first contact; another certificate is refused until the user forgets the device.

## Limits

| Subject | Expectation |
| --- | --- |
| SRT and WebVTT files | Shown by the page itself, with timing and size |
| Subtitles inside an MKV | A TV browser often does not report them |
| Other audio tracks | Only what the TV reports; MKV is uncertain |
| Codecs | Decided by the TV; no conversion takes place |
| Full screen | The page asks for it with one OK press; a browser bar may remain |
| Change of Wi-Fi address, or the app being closed by Android | The TV plays on, but the remote has to be opened again |

## Checks

`StreamToTest` covers addresses, discovery, remembered devices, subtitle files, the server's path, and permission, refusal and certificate change against a simulated TV. The page was run with the real server in Chromium 53 (Electron 1.4): start at a position, a failing first address, pause, seek, subtitles, timing, end, error and stop.

Open on the real TV: finding it, the permission question, the browser bar, MKV, live TV, audio tracks, and how long the provider holds a connection.
