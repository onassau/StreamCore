# Cast and crew

*Development version (v0.8.5, possible titles since v0.8.18).* [Documentation home](README.md)

<img src="images/showcase/en/cast.webp" alt="Where do I know them from? The cast of a film, and everything of one person." width="100%">

You recognise a face and wonder where from. Tap it for all their films and series, with a count of what you already have.

![Tap a face, see all the work, and how much of it you have.](diagrams/tour/cast.svg)

![Names, roles and photo paths come with the details of a title; one request per person gives all films and series; your phone counts them against your own catalog](diagrams/cast-and-crew.svg)

The details of a film or series show the people who made it, with a round photo, their role and what you have of them. Tap somebody for all their films and series.

| The people in a film | Everything of one person |
| --- | --- |
| ![Row of people with a photo, a role and counts](images/cast.webp) | ![Page of a person with a large photo, totals and posters](images/person.webp) |

*Invented people and titles of the demo.*

## What the numbers mean

**🎞️ 3/16 🎬 6/7**: your catalog has 3 of the 16 films and 6 of the 7 series.

- **Every title counts once.** Somebody who played in a film and also directed it has one film. Cast and crew are counted together.
- **The first number is what you certainly have.** The rules are the same as for lists: your own decision, then an accepted match, then the same title and year. A title that is only possibly the same does not count. Several streams of one film are one film. Switched-off sources do not count.
- **The second number is everything that is out.** Titles that are still to come, or have no date, are on the page but not in the count.
- **Talk shows, news and a word of thanks are left out.** Being a guest is not a role, and would make the number of series meaningless.
- The numbers follow your catalog. They can grow while titles are still being recognized.

Leaving out talk shows, news and unreleased titles is a proposal of the project; the owner has not decided on it yet.

## The page of a person

First what is in your catalog, then what may be in it, then what is not, then what is still to come. The most popular titles come first, and you can choose films or series. A title that you have opens its normal details. Another title opens a page with its summary, trailers and its own cast, from where you can put it on the watchlist. Back returns to the person, and then to the title you came from.

What is still loading keeps its place. A dash means that the numbers are not available. Somebody without a photo gets initials.

## A title that may be in your catalog

A source often names a film without a year, or a year beside the one of the metadata. Then the name fits, but does not prove which film it is, and the card says **Mogelijk beschikbaar**. Since v0.8.18:

- **The page looks them up itself**, one at a time and only while it is open: the same check as for [a film of a series](film-series.md#a-film-that-may-be-in-your-catalog). The title that is being checked shows **Controleren…**. Only a certain match counts. It follows your setting for automatic metadata.
- **What stays possible, you decide.** Tap the title for its normal details. At the top stands the question whether it is the same title, with the reason why that is not certain.

| Your answer | What happens |
| --- | --- |
| **Ja, dezelfde titel** | It counts at once, also without internet. The information is fetched with the identity that is already known, without a search |
| **Nee, een andere titel** | It no longer counts as this title. Information that was stored because it seemed the same is removed |
| Later another answer | The same place offers the opposite answer |

Does your source have more items with that name, then you can go to the next one from there. If the regular matching proves the title while you look, the question is replaced by **Herkend als** and the name.

## Careful with requests and storage

| What | When it is fetched | How long it stays |
| --- | --- | --- |
| Names, roles and where the photo is | Together with the details of the title, no extra request | As long as the details |
| Films and series of a person | One request, only for somebody who is on screen, one person at a time | Fresh for 30 days, removed after 150 days; at most 300 people, those seen longest ago go first |
| Photos | Only what is on screen: 185 pixels wide in the row, 632 high on the page | In the picture cache that lists already use, 64 MB for everything together |

- Apart from the check of possible titles nothing is read ahead, and there is no database of people. The titles of a person are not added to your lists or catalog. Only a title that you open, or that may be in your catalog, is remembered, like one from a list, and cleaned up later when nothing needs it.
- The work of a person is text of about 10 KB and is stored encrypted, like all metadata. **Alle opgeslagen metadata wissen** removes it too.
- With automatic metadata switched off, the row asks nothing. Opening a person does.
- A failure pauses the row for a minute, so an add-on that is away is not asked once per person.

Titles that were stored before the add-on knew people are completed once, when you open their details after the update of the add-on.

## How it works

StreamCore knows no service. A credit can carry an opaque reference and an opaque artwork key. With the reference it asks for the work of that person (`people.v1`, operation 24, `PeopleWire.kt`) and gets at most 300 titles with kind, year, date and roles, plus how many more there are. The add-on names the capability `people` in its status. Without it StreamCore shows names and roles only, and says on the page of a person that the add-on needs an update.

`CollectionEngine.shelf` compares the titles with the catalog through the matching of the lists. There is no second matcher. The table `metadata_person` is new in the metadata cache (schema 8); nothing existing changes.

Paired devices receive the references with a synchronized film. The photos and the work of a person are not sent: the other device needs its own add-on for them.

## Tested

Unit tests cover the counting, the merging of roles, bounds and unreadable answers. Device tests cover the comparison with a catalog, storage, the age limit and the new table. The screenshot test runs StreamCore and the Companion together on demo data: from the film to a person, to a missing title and back, and completing an older title. On 28 December 2026 the owner tried it on a physical phone with real titles and their own catalog: photos, counts and the page of a person worked.
