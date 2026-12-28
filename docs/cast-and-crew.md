# Cast and crew

*Development version (v0.8.5).* [Documentation home](README.md)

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

First what is in your catalog, then what is not, then what is still to come. The most popular titles come first, and you can choose films or series. A title that you have opens its normal details. Another title opens a page with its summary, trailers and its own cast, from where you can put it on the watchlist. Back returns to the person, and then to the title you came from.

What is still loading keeps its place. A dash means that the numbers are not available. Somebody without a photo gets initials.

## Careful with requests and storage

| What | When it is fetched | How long it stays |
| --- | --- | --- |
| Names, roles and where the photo is | Together with the details of the title, no extra request | As long as the details |
| Films and series of a person | One request, only for somebody who is on screen, one person at a time | Fresh for 30 days, removed after 150 days; at most 300 people, those seen longest ago go first |
| Photos | Only what is on screen: 185 pixels wide in the row, 632 high on the page | In the picture cache that lists already use, 64 MB for everything together |

- Nothing is read ahead, and there is no database of people. The titles of a person are not added to your lists or catalog. Only a title that you open is remembered, like one from a list.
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
