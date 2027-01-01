# Cast and crew: the StreamCore half

[Handbook](../README.md) · How to use it: [Cast and crew](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/cast-and-crew.md)

The Companion brings names, photos and work; StreamCore compares it with the catalog and decides what is kept.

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

## The sections of the page (v0.9.4, build 171)

`WorkGrid` shows the titles in the groups of `workGroup`, and each group opens and closes by itself. They start open for every person; what is closed is kept with the page, so also after visiting a title or turning the phone, and not for the next person. Closing changes only what is drawn: possible titles in a closed group are still looked up, and closing what you have brings the possible ones on screen, which then go first.

A recognised title changes its own card at once and moves to its group about a second later, together with others. The number in the heading used to wait for that move and could be behind the totals at the top. It now comes from the same count; only the cards follow later.

## Tested

Unit tests cover the counting, the merging of roles, bounds and unreadable answers. Device tests cover the comparison with a catalog, storage, the age limit and the new table. The screenshot test runs StreamCore and the Companion together on demo data: from the film to a person, to a missing title and back, and completing an older title. On 28 December 2026 the owner tried it on a physical phone with real titles and their own catalog: photos, counts and the page of a person worked.
