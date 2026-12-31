# Streaming to a TV

<img src="images/showcase/en/tvscreen.webp" alt="The big screen, your phone is the remote. Choosing a TV, and the remote on the phone." width="100%">

Pick the TV on your own Wi-Fi and press play. Pause, volume and subtitles stay in your hand.

![Choose the TV, the film plays there, your phone is the remote.](diagrams/tour/tv-screen.svg)

Status: v0.7.7 (code 107), test version, released in v0.8.0. **First test on a physical LG TV (28 December 2026): it was found and took the command, but refused a stored film. v0.8.13 answers that. Later that day a film with a subtitle played on the same TV.** First target: LG OLED55E8PLA (2018, webOS 4.0). The wider TV plan is in [webos-onderzoek.md](nl/webos-onderzoek.md) (Dutch).

## What the user sees

1. The cast icon in the player, or **Streamen naar TV** in the menu of a film, episode or channel.
2. A list of screens. Used ones come first, with the date. An IP address can be typed when the search finds nothing. **Heel scherm delen** opens Android's own Miracast/WiDi setting, if the device has one.
3. The title starts where this device stopped.
4. The remote: pause, seek, volume, subtitles, next episode, continue on this device, stop. A bar in the app and a notification stay visible.

Starting another title while a TV plays asks where it should play. The next episode follows by itself when that is switched on in the player.

## Ways to play, in this order

| Way | When | Who fetches the stream |
| --- | --- | --- |
| DLNA (UPnP AV) | The TV has a media renderer; most TVs do | The TV |
| DLNA through this device | The provider refuses the TV, or it cannot read the address | This device passes it on |
| DLNA, converted by this device | An MKV, on a TV that refuses MKV | This device, from its storage or passed on, as MPEG-TS |
| FCast | A free FCast receiver answers | The receiver |
| From this device | A title that is ready offline. The same players, but always with an address of this device | This device, from its own storage |
| Page in the TV browser | Only a webOS TV, as the last resort | The TV |

The next way is tried when a title does not start. What worked is remembered per screen and tried first. **Andere manier proberen** in the remote does the same by hand. LG's own library also uses DLNA for webOS 4.0, which is why it comes first.

**Left out on purpose: Google Cast.** It is possible without Google's software, but a receiver loads its player from Google and needs a Google app code. Core contains no service-specific names, addresses or codes. If it is ever wanted, it belongs in an add-on.

## Parts

| Part | File |
| --- | --- |
| Search (SSDP, direct questions to neighbours, mDNS) | `StreamToFind.kt` |
| DLNA player | `StreamToDlna.kt` |
| FCast receiver | `StreamToFcast.kt` |
| Subtitles, passing on a stream, the page | `StreamToServer.kt`, `assets/streamto/receiver.html` |
| webOS permission, remote keys, opening the page | `StreamToTv.kt` |
| Device list rules, subtitle files | `StreamToProtocol.kt` |
| MKV as MPEG-TS, and reading a stream like a file | `MkvToTs.kt` |
| Tracks, index and subtitles of an MKV | `Mkv.kt` |
| What a stored file really is, and the explanation after a refusal | `StreamToFormat.kt` |
| Session, order of ways, foreground service | `StreamTo.kt`, `StreamToLink.kt`, `StreamToService.kt` |
| Screens | `StreamToUi.kt` |

No add-on, account, cloud or library is involved.

## Rules

- **One connection per account.** The player here closes before the TV starts, background work that reads streams stays away, and a stream that is passed on uses one connection at a time.
- **A stored title uses no account.** It leaves the connection to others; see [On the TV](offline.md#on-the-tv). What worked for it is not remembered as the way for streams.
- **Progress counts as watching here**: the same checkpoints, watched state and next episode, only for the profile that started it. Profiles cannot be switched during a session.
- **Without this device the TV plays on**, unless this device passes the stream on or keeps the title. During a session it keeps the processor and Wi-Fi awake.
- A player that says it plays, but shows no length and no moving clock, is treated as not started.
- The provider's HTTP setting, account status and source state are checked as for local playback.

## What the TV is told

- **A stored title is recognised by its first bytes**, not by the name that the provider gave it: MKV, WebM, MP4, MOV, AVI, WMV, MPEG and TS. A stream that is not stored keeps the name of the provider, because looking inside would take a second connection.
- **The TV's own list decides the name.** Some call MKV `video/x-mkv` instead of `video/x-matroska`. DLNA asks for that list once (`GetProtocolInfo`); without an answer the usual name is used.
- **The description and the answer to the request say the same**, with the size of the file.
- **A TV that works on a title and then stops three times in a row has given up.** The next way follows at once, instead of after 40 seconds.
- **After a refusal of a stored title** the app tells the kind of file, the picture and the sound, and how much the TV fetched. Nothing fetched points at the network. This is shown on the screen only and holds no title, address or account.

LG's own list for [webOS 4.0](https://webostv.developer.lge.com/develop/specifications/video-audio-40) has DTS only for MKV and AVI, leaves out TrueHD and AV1, and allows only Dolby Digital, Dolby Digital Plus and AAC as sound with 4K.

## MKV for a TV that does not know it

Many TVs know the picture (H.264, H.265) and the sound (Dolby Digital, AAC) but not the MKV file around them. This device then gives the same film as MPEG-TS.

- **Nothing is decoded or made anew.** Every picture and every piece of sound goes over byte for byte. That costs little power and no quality.
- **Made while the TV reads.** The index in the MKV cuts the film into parts of a few seconds. Each part gets a fixed place with a little room to spare, filled up with empty packets. The length is therefore known at the start, and the TV can jump to any place.
- **A stream too.** The film of a provider passes through this device over one connection. The provider has to allow reading from any place; otherwise this way is skipped.
- **Per TV.** `takes MKV` is unknown, yes or no. It is learned from what really played, or chosen in the three dots next to the TV. The TV's own list decides only for the session. A TV that is known to refuse MKV is not asked again, because it would show its error each time.
- **The page in the TV browser** gets the converted film as well: at once when the TV is known to refuse MKV, and as second choice for a stored title when nothing is known.
- **What fits:** H.264, H.265 or MPEG-2 with Dolby Digital, Dolby Digital Plus, AAC or MP3, at most eight sounds. **What does not:** DTS, TrueHD, Opus, FLAC and other pictures, an MKV without an index, and an encrypted or compressed one. Tracks that do not fit are left out when another sound remains. Subtitles are not in the MPEG-TS; they go separately, see below.

### Subtitles and sound of a stored MKV

- **Subtitles** in text (SRT, ASS/SSA, WebVTT) are read from the file and sent like a subtitle file: SRT over DLNA, directly to the page in the TV browser. Most files name the place of every line in their index, so little is read. Otherwise the whole film goes by first; the remote shows how far it is, and the film can start without them.
- **Which ones:** the first and second subtitle language of the player, or else the language of the app. None when subtitles are off in the player. When the sound is already in a wished language, only the ones for foreign parts. A choice on the remote holds for the next episode.
- **Sound:** a chosen sound goes out alone as MPEG-TS, so the TV has nothing else to start with.
- **Not possible:** subtitles stored as pictures (PGS, VobSub), and subtitles inside a stream of the provider. Those lie spread over the whole film, and reading ahead would need a second connection. Store the film first.

`MkvToTsTest` checks the subtitles with and without an index, the choice of language, that nothing is lost or changed, the order and the clocks, reading any place, and a provider with one connection. Two generated films (H.264 with B-frames, AAC and Dolby Digital; H.265 with Dolby Digital Plus) were converted and decoded with FFmpeg: every picture and sound was identical to the original.

## Security

- The owner accepted plain HTTP within the home network (25 December 2026). A stream address can contain account details; with DLNA and FCast it crosses the local network unencrypted. The picker says so.
- The server runs only during a session, only on the home-network address, and answers only on a random 128-bit path. A stream that is passed on gets such an address too, so the TV does not see the provider.
- Only private IPv4 addresses are contacted. A description or command address on another host is ignored, and XML with a document type is refused.
- Stream addresses are never logged.
- The TV's permission key, needed for remote keys and the page, is stored encrypted. Its self-made certificate is remembered at first contact.

## Limits

| Subject | Expectation |
| --- | --- |
| SRT and WebVTT files | Sent as SRT with the title. Another file or timing restarts the title at the same place. FCast shows none |
| Audio tracks and subtitles inside a file | A stored MKV: chosen on the remote, see above. Otherwise DLNA has no command for them. On a webOS TV the remote sends the TV's own arrow keys |
| Codecs | Decided by the TV. Only the file around picture and sound can change, from MKV to MPEG-TS |
| Live TV | Sent as MPEG-TS, not as HLS |
| Change of Wi-Fi address, or the app being closed by Android | The remote has to be opened again |

## Checks

`StreamToTest` covers stored titles (any part, closing, no provider address, a wrong name of the provider, a TV that gives up), addresses, discovery, mDNS, remembered devices, subtitle files, passing on with ranges and HLS lists, DLNA, FCast, and webOS permission against simulated devices.

The whole session was also run against GMediaRender, an independent DLNA player, on a separate network: finding it, start at a position, pause, seek, new subtitles at the same place, end, changing to another way, and falling back when the provider refuses the TV.

On 28 December 2026 a film with a subtitle played on the owner's LG TV. Which form the film had was not recorded.

Open on the real TV: MKV as it is and converted, live TV, subtitle files, subtitles from a stored MKV, the arrow keys, and how long the provider holds a connection. FCast has not been tested with a real receiver.
