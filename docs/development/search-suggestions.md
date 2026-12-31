# One search for films, series, cast and crew

*Planned for [v0.9.5](roadmap.md#planned-the-order-until-v10), by owner decision of 30 December 2026. Not built.* [Documentation home](../README.md)

![Drawn proposal: suggestions while typing, an exact name that puts the person on top, all results per kind, and the page of a person](../images/search-plan.webp)

*A drawn proposal with the invented titles and people of the demo, not the app.*

One search field finds films, series, cast and crew together, and suggests them while you type. How search works today is in [intelligent search](../technical/intelligent-search.md).

## What comes first

1. **The tab you are in.** From Films: films, then series, then cast and crew. From TV, channels and programmes come first; from Films and Series they are left out.
2. **Except for an exact match elsewhere.** When the text is exactly the name of a series or a person, and of nothing in the current tab, that group goes on top.
3. **Within a group: how well it fits.** The exact name, then names that begin with the text, then names with a word that begins with it. When equal, the better known one goes first.
4. **Inside a word counts least.** A group with only such hits goes below groups that fit better.

| Text, from Films | Groups |
| --- | --- |
| nacht | Films, series, cast and crew |
| nachtdienst | Series: exactly the name of a series |
| noor zandmeester | Cast and crew: exactly the name of a person |
| zee | Cast and crew (Odette **Zee**wind), then films (Zand**zee**) |

Capitals, accents, punctuation and word order do not matter, as today. An article at the start may be left out. Another title of the same film, such as the English one, counts too.

## On the screen

- **While typing**, from two letters: the best three per group. The page below stays where it was.
- **After the search key**: a row per group. Its arrow opens the full list of that kind, with the existing views and filters.
- A title opens its normal details, a person the [existing page](../technical/cast-and-crew.md). Back returns to the text.
- Every film appears once, however many streams or accounts it has. Hidden groups and switched-off sources take no part.

## How it stays central and fast

- **One search engine in Core.** Every screen asks it the same question and gets all groups in one answer, so the order does not change while you look.
- **An index of words**, updated after an import and when metadata arrives, only for what changed. It can always be rebuilt from the catalog and the stored metadata. Names of cast and crew come from the central metadata index, not from a second list.
- **Hits inside a word** are looked up separately, as today, when the index finds too little.
- **Typing asks nothing online.** The text stays on the device.
- Names are readable in the index, as titles already are in the catalog. All other metadata stays encrypted, and names disappear together with the metadata they came from.

A trial on a computer, with 80,177 invented titles and 400,000 invented names: 26 ms at two letters, 2.1 ms at three and 0.9 ms at four, against 69 ms for reading everything. The index took 53 MB. It still has to be measured in the app and on a phone.

## Limits and a second step

- Somebody can only be found once a title they worked on has metadata.
- Second step, proposed: after the search key, the add-on may look up a missing person online once. The Companion already searches people for lists; Core cannot ask for it yet.
