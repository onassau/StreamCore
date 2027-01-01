# Searching

<img src="../images/showcase/en/search.webp" alt="Type it, find it. Suggestions while you type, and all results per kind." width="100%">

You remember half of a title, or only who was in it. Type a few letters, and movies, series, cast and crew come up together.

![Type two letters, get one answer in groups, open the film or the person.](../diagrams/tour/search-one.svg)

## Before you begin

- Import at least one [source](../guide/sources.md).
- For cast and crew you also need the [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-information.md). Movies, series and channels are found without it.

## How to search

1. Tap the search field in **Movies**, **Series** or **TV**.
2. Type two letters or more. Results in the tab you are in appear first. The other groups start at zero and fill as their results are ready.
3. Tap a suggestion to open it. A person opens with everything they worked on.
4. Not in the list yet? Tap the search key of the keyboard, or **Show all results**. Every group is now a row that you can swipe.
5. Tap **All** behind a group to see the whole list, with its own views and filters.

You are done when the title or the person you meant is open. Back takes you to your results, at the same place.

## What you may type

![Type words in any order, all known titles are compared, one card is found.](../diagrams/tour/search.svg)

- **Words in any order, and half words.** `potter harry` finds the same as `Harry Potter`. Every word has to be in the name.
- **Without capitals, accents, spaces or hyphens.** `spiderman` finds `Spider-Man`.
- **The title in another language**, when StreamCore knows both and the stored match approves the other title. That comes from the Metadata Companion too. The line under the title then says which other name was found.

Each movie is there once, however many versions or accounts it has. Hidden groups and sources that are off stay out.

## Which group comes first

In the v0.9.5 development candidate the tab you are in always goes first: from **Series**, series stay on top. Other groups remain in place while they fill. Within each group, close title matches come first; approved alternative titles join as the stored evidence is read. The signed v0.9.4 release still waits for the combined index and can move a group with an exact match to the top.

In **TV** you find channels and programmes first, then movies, series and people.

## Choosing how you see the hits

Tap the filter button, or **All** behind the group of your own tab. You get the list with the view button: everything in one list, grouped by channel, or genres. On **TV** you switch between channels and guide the same way.

## Starting over

With the keyboard open, back closes the keyboard. Back once more goes from the list to the results, and then clears the search and returns to the view you had before it. The cross in the field does that at once. Your other filters stay.

## Searching in the guide and the library

In the [TV guide](tv-guide.md) you find programmes as well as channels, and the hits stay on the timeline. The **Library** searches what you keep there.

## Limits

- Somebody can only be found once a title they worked on has its description. The longer StreamCore has been looking up titles, the more people you find.
- Searching asks nothing online. What you type stays on your device.
- New titles and people take part a few seconds after they come in.

## Related

[Browsing](../guide/catalog.md) · [How a search runs](../technical/intelligent-search.md)
