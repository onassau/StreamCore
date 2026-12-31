# Streaming to a TV

<img src="../images/showcase/en/tvscreen.webp" alt="The big screen, your phone is the remote. Stream to TV in the menu of a film, and the remote on the phone." width="100%">

Pick the TV on your own Wi-Fi and press play. Pause, volume and subtitles stay in your hand.

![Choose the TV, the film plays there, your phone is the remote.](../diagrams/tour/tv-screen.svg)

## Before you begin

- Your TV and your phone are on the same Wi-Fi.
- The TV can play media from your network. This is often called DLNA, SmartShare or media sharing, and sometimes has to be switched on.

## Playing on the TV

1. Select the cast icon in the player, or **Stream to TV** in the three dots of a film, episode or channel.
2. Pick your TV. Screens you used before come first. **Share whole screen (Miracast/WiDi)** opens Android's own Miracast/WiDi setting, if the device has one.
3. The title starts where this device stopped, and the remote opens.
4. Use the remote for pause, seeking, volume, subtitles and the next episode. **Continue on this device** brings the film back. A bar in the app and a notification stay visible.

Starting another title while a TV plays asks where it should play. The next episode follows by itself when that is switched on in the player.

## Limits

| Subject | What to expect |
| --- | --- |
| SRT and WebVTT files | Sent as SRT with the title. Another file or timing restarts the title at the same place. FCast shows none |
| Audio tracks and subtitles inside a file | A film that you [made ready offline](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/film-night.md): chosen on the remote. Otherwise DLNA has no command for them. On a webOS TV the remote sends the TV's own arrow keys |
| Codecs | Decided by the TV. Only the file around picture and sound can change, from MKV to MPEG-TS |
| Live TV | Sent as MPEG-TS, not as HLS |
| Change of Wi-Fi address, or the app being closed by Android | The remote has to be opened again |

## When it does not work

### My TV is not in the list

**Cause.** It is on another network, off, or sharing media is switched off on the TV.

**Solution.** Switch the TV on, check that both use the same Wi-Fi, and switch on media sharing in the settings of the TV. Then select **Search again**. You can also enter the IP address of the TV.

### The TV refuses the film

**Cause.** The TV does not know the kind of file or the sound, such as DTS or TrueHD.

**Solution.** StreamCore says what kind of file it is. Choose another version of the film. Many TVs do not know MKV; StreamCore converts that by itself, and remembers it per TV. The three dots next to the TV let you choose it by hand.

## Which TVs

It should work with most smart TVs of the last years. It was tried on one: an LG OLED from 2018, where a film with a subtitle played on 28 December 2026. Converting MKV has not been confirmed on a TV yet.

## Related

[Film night with a film that is ready offline](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/film-night.md) · [How it works inside](../technical/stream-to-device.md)
