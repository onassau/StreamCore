# Watch and resume

[Documentation home](../README.md)

<img src="../images/showcase/en/bundle.webp" alt="Six streams, one film. A film card with six versions, and the list of streams with a recommended one." width="100%">

Tap play and the version that fits you starts. You can always see why, and choose another one yourself.

![Three copies become one card. The most visible cover, B, stays in place.](../diagrams/tour/seamless.svg)

## Choose a stream
Open a movie or episode; use the play button on the version you want. The player remembers the last position where applicable. Switch audio or subtitles from the player controls. Swipe vertically on the left for brightness and on the right for volume; rotate or use fullscreen as appropriate. Series offer season and episode navigation, including next-episode playback.

## Two accounts at one provider
Add both as a source. StreamCore starts a title through the account that has room, and the account button in the player switches while you watch. [How it works](../stream-accounts.md).

## Smart playback
![Selection and playback flow](../diagrams/smart-playback-v0515.svg)

Enable Smart playback in Catalog & resources. Confirmed, eligible streams within active filters can be scored based on available evidence and the selected profile.

| Profile | Emphasis |
| --- | --- |
| Balanced | Combined observed characteristics |
| Picture quality | Higher observed picture quality |
| Data saver | Lower observed data use |

Unknown tracks or quality are not treated as verified values. StreamCore learns from real playback; it does not open extra streams to test. Scores are a local ranking, not a quality guarantee. Select a stream's play button to override the recommendation. Turning smart playback off hides scores, recommendations and group play; source eligibility still applies.

## Languages
Enable language and subtitle preferences separately from smart playback. Set first and second audio preferences and first and second subtitle preferences. Example: English then original audio; English then Dutch subtitles. The actual player chooses the first available preferred track, then the second; absent preferences fall back to normal player selection. Original audio requires evidence that identifies it. Manual selection remains possible.

If smart playback is enabled, known language observations also contribute to ranking. A source's language label is not proof of available audio or subtitles.

[Settings](settings.md) · [Technical scoring rules](../smart-playback.md) · [Player troubleshooting](troubleshooting.md).

## Development: v0.6.0

Open Continue Watching in Movies or Series (history icon); choose Resume or Restart. Settings → Verder kijken enables or pauses durable position collection. See [development scope](../playback-continuity.md).
