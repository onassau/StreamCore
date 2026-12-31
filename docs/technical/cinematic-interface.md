# Cinematic interface · v0.6.16

[Handbook](../README.md) · How to use it: [Browsing](../guide/catalog.md)

Your own list looks like a cinema: large pictures, quiet buttons, and nothing that jumps.

Artwork is the interface: large pictures run behind the information, chrome stays quiet, and movement follows the finger.

<table><tr>
<td align="center"><img src="../images/movies.webp" alt="Billboard above a poster row" width="200"><br><sub>Movies</sub></td>
<td align="center"><img src="../images/rails.webp" alt="Poster rows by channel" width="200"><br><sub>Rows</sub></td>
<td align="center"><img src="../images/details.webp" alt="Details with a full-width picture" width="200"><br><sub>Details</sub></td>
<td align="center"><img src="../images/episodes.webp" alt="Series page with episodes" width="200"><br><sub>Series</sub></td>
</tr></table>

Real app screens with fictional titles.

## What the viewer sees

- **Stage.** One picture behind the status bar, title bar, search field and content. It fades into the background, drifts slower than the content and disappears while scrolling.
- **Series page** (v0.7.3). One page: picture, title, facts, play or continue, and the seasons as tabs that stay visible while scrolling. Only the chosen season is listed; it opens at the season you are in. An episode shows its number, title, length, summary and progress, and opens with the same picture. Display options are behind one small button.
- **Billboard.** Up to five titles that already have a local backdrop: since v0.9.2 (build 151) the [newest and most popular](catalog-discovery.md#v092--new-and-popular-first) of all rails, then the top of the first four. Swipe, play or open details. It keeps rotating, and it makes way while searching: see [the featured title](#the-featured-title).
- **Details.** Picture behind the back button, title and poster; the bar becomes solid when text scrolls underneath. Landscape keeps title and actions visible on a phone.
- **Flat lists and series.** A softer picture of the first title in view, or of the opened series.
- **Theme.** Near-black in every system mode. The former light palette is no longer used.

- **While loading** (v0.8.21). The place of the billboard shows the shape of the picture, title, facts, text, buttons and dots, with the words "Loading featured movie…". It stays until the first title is ready, also when the rails are there already. Since v0.9.2 you only see it when there is no title from an earlier visit.

## The featured title

Since v0.9.2 (build 148) films and series do not wait for their featured title.

| Moment | What you see |
| --- | --- |
| You open films or series | The title that was kept from your previous visit, with its picture and both buttons; the rows below it are still loading |
| The new titles are ready | The same title. The new ones are placed before it, so it is the last one in the line |
| Its turn is over | The first new title, with a short fade |
| Your next visit | The first new title of this visit: every visit starts with another one |

- **Kept is only which stream it was**, per profile and for films and series apart. Title, picture and text come from the catalog and the accepted metadata on this device. A title that is hidden, filtered out, or gone from the source is not shown.
- **Five titles at most**, the kept one included. A title that is also among the new ones appears once.
- **Seven seconds each, round and round.** The wide bar fills while a turn runs. A swipe starts the turn of the title that you swiped to.
- **Resting your finger pauses it.** The bar waits, and goes on when you let go. After such a hold, letting go does not press the button underneath.
- **It stands still** while details are open, in help mode, with Android's animations off and with a screen reader that reads by touch. The bar is then simply full.

## A page over the whole screen

Details, an episode, a person, a collection and its editor, a title outside your catalog, a program of the TV guide, the picture viewer and the two catalog managers each have a window of their own. Since v0.9.2 (build 154) they all open through [one shared window](../../app/src/main/java/nl/streamcore/FullScreenDialog.kt).

From Android 15 the height of the screen includes the status bar and the navigation bar. Android still placed these windows below the status bar, so the lowest strip fell off the screen, with the process bar in it. The shared window takes the whole screen there, and the page itself keeps clear of the bars, the camera and the keyboard. On older versions of Android nothing changes. A [test](../../app/src/test/java/nl/streamcore/FullScreenDialogTest.kt) fails when a new page opens a window of its own instead.

## Starting over

Since v0.8.21 there are two ways back to the start.

**Back in an active search** clears the text and starts the list at its top. While the keyboard is open, the first press only closes the keyboard and your words stay; the next one clears them. (From v0.8.21 to build 142 one press did both.) After that, back leaves the page or the app as before. A search that StreamCore opened for one title still closes as a whole.

Since v0.9.3 (build 166) it also brings back the view from before the search, when you chose another one for the hits.

**A tap on the tab that you are already in** starts it over. Coming from another tab, you find it the way you left it, with its view, search, filters and place in the list (owner request, 31 December 2026, build 166; from v0.8.21 to build 165 every tap started over). The first tap on a tab after opening the app starts it over too. What starts over:

| Starts over | Stays |
| --- | --- |
| Search text, scroll position, opened filter panel | Countries that are switched off |
| Source: all sources | Your genres, channels, own collections and the order of the rows |
| Group, favorites, years, period, metadata filters, watched or not | List or covers and their size |
| Order: newest first | What the provider manager hides |
| View of films and series: rows of channels | Everything of the other tabs |

On TV, the choice between channels and guide stays (v0.9.0), and the guide returns to today and now. The library opens at Continue watching, or at Offline when there is no internet and something is stored. Going back from the library to films or series is not a tap on a tab, so that list stays where it was.

While there is text in the search field of films, series or TV, the field takes the room of the buttons for the view while you type (v0.9.0). The filter button stays. Since build 166 a tap on it, or on the search key of the keyboard, ends the typing: the field gets smaller and the buttons for the view come back, so the hits can be shown as one list, per channel or per genre, and on TV as channels or guide. That choice lasts as long as the search.

## Rules

- No extra lookup, IPC or network request for a backdrop. Only accepted, locally retained metadata counts.
- Without metadata, the first title uses the same authorized provider poster as its card. Without any artwork the stage shows brand light. No add-on is required.
- The billboard is built from the published rail index. When eligibility changes, both disappear together; every title is read back through the same physical row check as a card. Playing uses the normal checked route.

## Speed

- Scroll, page and parallax are read in the draw phase and do not recompose the catalog.
- Bounded RAM caches hold card visuals, backdrops and at most 400 resolved rail cards per rail index. Nothing decoded is written to disk. The observed metadata row still corrects or removes a remembered card.
- The billboard height is reserved from the first frame, so rails do not jump when artwork arrives.

## Known limit

The metadata contract accepts backdrops up to 768×512 and 96 KB. On a high-density phone that is visibly softer than a native-resolution picture. Larger artwork needs a separate contract change in Core and the add-on.

## Acceptance

Unit tests cover crop, fade, billboard selection, the place of the kept title and landscape height; device tests cover the billboard actions, rotating and pausing, a kept title that was hidden, its placeholder, back in a search and what a tab keeps. Frame times and first-picture latency on a physical phone with a large catalog have not been measured.
