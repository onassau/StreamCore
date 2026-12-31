# TV and the TV guide

<img src="../images/showcase/en/tv.webp" alt="What is on right now? TV channels with the current programme and a TV guide." width="100%">

See what is on, what comes next and what you missed. One button switches between the channels and the timeline.

![A TV guide with what is on now and what is next on three channels.](../diagrams/tour/guide.svg)

## One tab, two views

The button next to the search field and the filters has two halves: **Channels** (channels) and **TV guide** (the guide). One tap switches, and the half that is on is filled. Both show the same channels:

| Shared by both views | Only in one view |
| --- | --- |
| Source, search text, favorites | Channels: list or covers and their size |
| Group and countries, **Menu** with countries and categories | Guide: the day and the time |
| Order and advanced filters | |

Searching in the guide finds programmes as well as channels. **Manage groups** (manage groups) stands behind the three dots at the end of the button and does the same in both views. While you type a search, the button makes way for a wider search field; tap the filters and it comes back (v0.9.3, build 166). Clearing the search returns to the view from before it. StreamCore remembers the view, also when you start the tab over.

## The timeline

All channels stand below each other on one time axis. The channels stay at the left, the hours at the top, and a swipe in any row moves everything together.

| You do | You get |
| --- | --- |
| Tap a channel | The channel plays |
| Tap a programme | Its page: times, description and what comes next |
| Swipe sideways | Earlier or later on the same day |
| Choose a day | The same time on that day, up to a week ahead |
| Tap **Now** | Today, at the line that marks the time |
| Search | The same timeline with only the channels that have a hit. It goes to the first hit on now or still to come; hits have a bright edge, the rest is dimmed |
| Look at a row of dots | Time in which no channel has a hit takes the width of a few dots, with the number of hours above it, so hits that are hours apart stand close together. This starts from an hour and a half |
| Tap the dots | What is on in those hours, in every row at once |
| Tap a time with an arrow at the edge of a row | The hit of that channel that is earlier or later that day |
| Clear the search | All channels again, at the time where you were |

<img src="../images/guide-search.webp" alt="A search in the guide: hits with a bright edge on the same timeline, and a time with an arrow that leads to an earlier hit" width="260">

<img src="../images/guide-folds.webp" alt="Hours without a hit shown as a few dots, right before the hit of tonight" width="260">

A channel that is found by its name keeps its whole day, so then nothing is folded.

Blue is on now, dark is over. Only a live channel can be played, so the page of a programme that is over or still to come offers the channel, not the programme.

## Watch from the beginning

Live TV is halfway when you find it. When the same title is in your own catalog, its block carries a round arrow and its page offers **Watch from the beginning** (watch from the beginning), or the episodes of a series. A tap on the title opens its details.

| What the guide says | What you see |
| --- | --- |
| The same title, and the same year or one year next to it, 40 minutes or longer | In your catalog |
| The same title, but a year is missing on one side, 60 minutes or longer | Possibly in your catalog |
| The same title with an episode number or episode title | The series, never a film |
| The same title without episode information | The series, possibly |
| Another year | Nothing |

StreamCore compares only the guide with your own visible catalog. It asks no add-on and no service, and sends nothing.

## The guide follows the channels

After every sync that brings in TV channels, StreamCore fetches the guide of that source once. It does not when the guide was part of that sync, when you import a trial portion, or when the source has no guide address. Switch it off per source where you choose what syncs at the start of the app. A failed guide leaves the channels and the previous guide as they are.

## What the guide of your source decides

Title and times are required. A guide may also send a description, picture, episode title and number, genre and year. StreamCore shows what is there and says so when it is not. Did you update from v0.8.2 or older? Refresh the guide once, so older programmes get more than their description.

A hole in the guide is shown as **No information**. When two programmes overlap, the next one ends the previous one, so every block stands under its real time.

## Good to know

One place for channels and guide is new in the signed release v0.9.3. In v0.8.1 the guide has a tab of its own.

## Related

[Connecting your subscription](../guide/sources.md) · [Streaming to a TV](stream-to-tv.md) · [The guide, the technical side](../technical/tv-guide.md)
