# Bundles and Smart play

<img src="../images/showcase/en/bundle.webp" alt="Four streams, one film. A film page, and its list of streams with the recommended one on top." width="100%">

Your provider lists the same film more than once. StreamCore makes one card of it, and picks the version that fits you.

![Three copies become one card. The most visible cover, B, stays in place.](../diagrams/tour/seamless.svg)

## Bundles

A bundle is one card with all versions of a film or series behind it. Nothing is thrown away: open the details and look under **Available streams**.

- Versions join while you look. The card you see most of stays in place.
- It works across providers, and [across two accounts at one provider](two-accounts.md).
- A count such as **4 versions** stands under the card.

### How versions are recognised

StreamCore reads the title and the year, leaves out labels such as `4K` and `NL`, and compares the posters. All of that happens on your device.

By itself StreamCore joins versions whose cleaned title is the same. A version with another name, such as *Asphalt King* next to *Asfaltkoning*, or with an unusual label, needs to be known as the same film first. The [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-information.md) does that.

In doubt StreamCore leaves them apart. You decide with the pencil in the details: the same title, or not. Your answer always wins and can be changed.

### Taking a wrong version out

Sometimes two films share a name, and one of them ends up in the bundle of the other.

Before you begin: the film has a match, so you see its description in the details.

1. Open the film and look under **Available streams**.
2. Open the menu at the version that does not belong.
3. Choose **Review / change match**, and then **Refuse**.

You are done when the version is gone from the list and stands under **Other versions**, with "Taken out of this bundle by you".

- StreamCore looks the film up again, but never gives it the refused match by itself.
- **Other versions** also shows films with the same name that never were in the bundle, each with its year or "Year unknown".
- Changed your mind? Open the menu there and choose **It is the same title after all**.
- A refusal stays on this device. It is not sent to your other devices.

### Switching bundles off

**Settings > Appearance > Bundle films and series**. You then see every stream as a card. Decisions that were made stay stored.

## Smart play

![An example with invented scores: three versions, and the one that fits best on top.](../diagrams/tour/smart-play.svg)

**Smart play** starts the version with the highest score, and shows why it is on top.

| Choice | It prefers |
| --- | --- |
| Balanced | A good picture that plays smoothly |
| Picture quality | The sharpest version your screen can show |
| Data saver | Smaller versions |

What counts: your languages, picture and sound, whether your device can play it, how smoothly it played before, where you stopped, and whether the account has room. StreamCore learns from what you play. It never opens extra streams to test them.

Set it next to the **Smart play** button, or in **Settings > Preferences > Smart play and scores**. The play button of a version always starts exactly that version.

## Limits

- A score is a preference, not a measurement of quality. What is not known counts as neutral.
- The list you scroll through is compared piece by piece, so a card can still join while you look.

## Related

[Failover](failover.md) · [Watching and the player](../guide/playback.md) · How it works: [the score](../technical/smart-playback.md), [posters](../technical/automatic-poster-matching.md), [cards that stay put](../technical/catalog-continuity.md)
