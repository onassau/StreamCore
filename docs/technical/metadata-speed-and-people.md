# Faster metadata, IMDb ratings, cast and crew

[Handbook](../README.md)

![TMDB gives text and image paths in one answer; images come separately; IMDb gives only ratings, as one file](../diagrams/metadata-speed-and-people.svg)

Status: advice, 27 December 2026. Built since then: IMDb ratings with the order of sources, and the limit of 150 days, both in v0.8.4 ([how they work](ratings-and-retention.md)), and cast and crew with photos, a page per person and counts, in v0.8.5 ([how it works](cast-and-crew.md)). In v0.9.3 (build 161) text and images are stored apart and the limit of 1,000 titles is gone ([how it works](data-and-battery.md)); text does not arrive before the images yet. Everything else here is not built. It is based on the source of v0.8.1 and on public documentation. Times are calculated, not measured on a phone.

## Outcome

- **TMDB stays the only source per title.** One details request already returns text, score, cast, crew, trailers and the *paths* of the poster and backdrop. The image files are separate downloads.
- **IMDb does not make lookups faster.** It has no images, and TMDB's answer includes a score anyway. IMDb adds better scores, in one file for all titles, next to the TMDB work.
- **The time is lost in our own queue**: a fixed pause, one title at a time, and text that waits for images.
- **Cast photos need no extra request to find.** Their paths are in the answer we already receive; the Companion drops them today.

## What a title costs now

| Step | Requests | Remark |
| --- | --- | --- |
| Search by title and year | 1, or 2 when the year gives nothing | Skipped when the title is already matched |
| Details | 1 | `append_to_response` adds credits, videos, recommendations, IDs and certification to the same request |
| Poster and backdrop | 2 downloads | Side by side, but only after the details; from the image server, not the API |

What slows this down in the code:

1. `VisibleCardEnrichment.kt` waited 1.5 seconds after every lookup, also when the service had room. Removed in v0.8.2.
2. One lookup at a time: a lock in Core, one active operation in the Companion, and one API request at a time in `TmdbClient`.
3. The Companion starts at most one request per 0.3 seconds and 240 per minute. TMDB describes its upper limit as [about 40 per second](https://developer.themoviedb.org/docs/rate-limiting), which may change.
4. The text of a title is only delivered after its poster and backdrop are ready.
5. `MetadataCache.kt` keeps 1,000 titles or 100 MiB, with the images inside the record. In a larger catalog, new titles push out old ones, which must then be fetched again.
6. Everything expires after 7 days, also a film from 1974.

## Calculated time for 1,000 new titles

Assumes 0.15 s per API answer, 0.3 s for the two images, one search per title, and no time for the database or matching. Real times will be higher; the proportions matter.

| Situation | Per title | 1,000 titles |
| --- | --- | --- |
| Now, in the queue of visible titles | 2.25 s | about 38 min |
| Without the fixed pause | 0.75 s | about 13 min |
| And text no longer waits for images | 0.6 s | about 10 min |
| And several at once, 10 requests per second | 0.2 s | about 3.5 min |

Refreshing a title that is already matched needs one request, so half of the last row. Ten per second is a quarter of TMDB's stated upper range and leaves room for other use.

## Best division of the work

| Track | Source | When |
| --- | --- | --- |
| 1. Text, IDs and image paths | TMDB, several titles at once | First visible titles, then the next ones, then the rest of the catalog |
| 2. Images | TMDB image server | Only for what is on screen or about to be |
| 3. Scores and votes | IMDb file, once a day at most | At the same time; linked by the IMDb ID from track 1 |
| 4. A person's filmography | TMDB, one request per person | Only when somebody opens the person, or the cast row is on screen |

Track 1 keeps the existing brake: slow down after a refusal, respect `Retry-After`, and pause during playback.

**What not to hand to IMDb:** cast, crew and titles. Its [files](https://data.imdb.com/non-commercial-datasets) hold no images. Those files were hundreds of megabytes compressed in [2023](https://zindilis.com/posts/imdb-non-commercial-datasets-schema/): 172 MB for titles, 245 MB for names and 436 MB for roles. The ratings file was 7 MB.

## Memory and storage

Everything is linked as text; images are temporary.

| Data | Keep | Expected size for 10,000 titles |
| --- | --- | --- |
| Title text, IDs, image paths | Always, separate from images | Tens of MB |
| People: ID, name, photo path | Once per person, however many titles they are in | Included above |
| Links: title, person, role | Always | Included above |
| IMDb score and votes | Only for titles in the own catalog. Read the file line by line, keep the matches and discard the rest | Less than 1 MB |
| Posters, backdrops, photos on disk | Up to a fixed limit that the user can change, 150 MB to start | The limit |
| Images in memory | Only what is on screen and just around it | A small, fixed share, as now |

- **Which images stay:** those seen most recently, plus titles in the library and on the watchlist. "Popular worldwide" is a poor measure; what this household opens is a better one. The rest is fetched again when needed.
- **Small photos:** TMDB offers 45, 185 and 632 pixel versions. Use 185 for the cast row and 632 only on the page of a person.
- **Refresh by age:** 7 days for new and running titles, 30 to 90 days for older ones. That leaves more requests for titles without metadata.

## Cast and crew

- **Row on the detail page:** round photo, name and role. Initials when there is no photo. A tap opens the filmography. This also works for a director or writer.
- **Summary under the photo:** 🎞 3/16 🎬 6/7. The first number is what the own catalog has, the second is everything TMDB lists; 🎞 is films, 🎬 is series.
- **One title counts once.** Someone who acted in a film and also directed it has one film. Count unique titles over cast and crew together, films and series separately.
- **Cost:** the row itself costs no API request. The totals cost one per person. Ask only for people on screen, keep the result for 30 days, and show the photo and name first. Until the answer arrives there is no count, not a zero.
- **"In the own catalog" follows the existing rule:** a confirmed identity first, then exact title and year. A title that is only possibly the same does not count. The number can grow while the catalog is still being matched.
- **Talk shows and news** would make the series count meaningless. Leave them out, as the person lists in the Companion already do. Titles that are not released yet do not count either.
- **Generic in Core:** Core receives an opaque person reference and an image reference, never an address or the name of the service.

## Order of building

1. Remove the fixed pause and let the existing pace control decide. Done in v0.8.2; the gain is not measured yet.
2. Store text apart from images, deliver text first, and drop the limit of 1,000 titles. Needs a careful migration.
3. Several titles at once, in Core and the Companion, with a new optional capability.
4. Pass on person references and photo paths; cast and crew row. Done in v0.8.5 and Companion v0.8.3.
5. IMDb scores with the order of sources. Done in v0.8.4 and Companion v0.8.2.
6. Person page and counts. Done in v0.8.5 and Companion v0.8.3.

Measure step 1 on a real phone before starting step 3: the time per title, refusals, battery and scrolling.

## To settle first

- Whether [IMDb's terms](https://help.imdb.com/article/imdb/general-information/can-i-use-imdb-data-in-my-software/G5JTRESSHJBBHTGX) allow this in a publicly distributed app. Keeping only scores of the own catalog helps to stay away from a film database, but does not settle it.
- How long TMDB allows its data to be kept. Its [terms](https://www.themoviedb.org/api-terms-of-use) could not be read automatically and must be checked before titles are kept longer.
- The current size of the IMDb ratings file; the figure above is from 2023.

## Terms of IMDb and TMDB, checked 27 December 2026

A reading of the full IMDb Conditions of Use, the IMDb help and developer pages, and the TMDB API Terms of Use (last updated 20 October 2023). It is not legal advice.

### IMDb: possible under conditions, permission still wise

The general [conditions](https://www.imdb.com/conditions) allow personal and non-commercial use and forbid downloading without written consent, unless more specific terms apply. For the data files IMDb has specific pages: [limited non-commercial use in software](https://help.imdb.com/article/imdb/general-information/can-i-use-imdb-data-in-my-software/G5JTRESSHJBBHTGX) and [local copies](https://data.imdb.com/non-commercial-datasets) are allowed.

| Way | Verdict | Why |
| --- | --- | --- |
| Each user downloads the file on the own device, for own use | Fits, with some uncertainty | Personal and non-commercial; a personal database is the exception that IMDb names |
| We ship scores in the app, or host them on GitHub or a server | No | That republishes the data |
| Scores travel to another device through Mesh | Strictly read: no. **Built anyway, by owner decision** | The licence cannot be passed on. See the [owner decision](#owner-decision-27-december-2026) below |
| Reading the IMDb website | No | Forbidden |

Conditions for building it:

- Off by default; the user switches it on and first sees that the data is for personal, non-commercial use.
- Show "Information courtesy of IMDb (https://www.imdb.com). Used with permission." next to the switch and in the credits.
- **No IMDb logo, colors or star badge.** Use the name only as plain text that says where a score comes from, never in the name of an app or in promotion.
- Keep the source with every IMDb score, so its name and notice always go along, and Core removes what it fetched when the user switches IMDb off. (Leaving the scores out of what Mesh sends was the first advice; the owner decided otherwise.)
- Fall back to TMDB without an app update when the file is gone. IMDb may withdraw permission at any time.
- Never tie it to a donation, and unlock nothing with it.

Uncertain: whether a public app that lets each user download the file is still personal use, how IMDb sees voluntary donations, and use of the name in an app. For non-personal use, IMDb asks for written permission. Ask through its [contact page](https://help.imdb.com/contact/developer/) before a public release with IMDb. No answer is not permission.

Without IMDb: keep TMDB's own score and votes. OMDb is no way around it: its [terms](https://omdbapi.com/legal.htm) are also personal and non-commercial, and it is not affiliated with IMDb. IMDb's paid data goes through AWS; no price is published.

### TMDB: what the terms require

Source: [API Terms of Use](https://www.themoviedb.org/api-terms-of-use). Each user has an own token, and so an own licence.

| Term | What StreamCore must do |
| --- | --- |
| 1.C: keep no information longer than 6 months | Refresh or delete after at most 150 days, also when the Companion is no longer installed. Covers text, scores, images, lists and people |
| 1.D: delete everything when the use ends | Removing the token or the pairing also deletes the stored TMDB data |
| 3: show the logo, less prominent than our own | Already part of the Companion setup; keep it |
| 3: fixed notice | Use the current text: "This application uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB." The apps still show an older one |
| 1.C: no use in connection with AI or machine learning | Give no TMDB data to an AI service, and do not combine the two in one feature |
| 1.A and 10.E: the licence is personal and cannot be passed on | See Mesh below |
| 1.C and 2: no revenue from TMDB, directly or indirectly | Unlock nothing with a donation; see below |
| 1.C: no excessive use | At most 10 requests per second, and slow down after a refusal |

- **v0.8.3 has no age limit** (v0.8.4 does): old records stay visible until 1,000 newer ones or 100 MiB push them out. "Always" in the storage table above therefore becomes "at most 150 days without a refresh".
- **Matches**: read strictly, a stored TMDB ID is also information from TMDB. Refresh matched titles in time and delete automatic matches that could not be refreshed. Keep a choice the user made by hand, so it is not lost; this is a small remaining risk.
- **Mesh** already sends descriptions, scores and images. Between devices of one person with one account this is defensible. Sending them to another person is doubtful, because the licence cannot be passed on. The safe form is to send only the match and let every device fetch the content with its own token. A record received through Mesh keeps the date on which TMDB delivered it.
- **Donations**: the terms do not mention voluntary donations, and TMDB decides what is commercial. The support button in the Companion stands closest to TMDB data. Ask TMDB, or keep the button only in Core.
- **AI**: this also limits later plans, such as programme information written by an AI. That would need another source than TMDB, and TMDB may still object to one app that has both.

### Owner decision, 27 December 2026

The paired devices are the owner's own devices and household, and that is how the apps are meant to be used by others too. Therefore **metadata that was fetched may be synchronized between paired devices, from TMDB as well as IMDb**. Ease of use goes before the strictest reading of the terms. The support buttons stay in the apps.

What was built follows from that:

- Mesh carries texts, pictures and scores, only between devices that the user paired. Nothing is published or offered to others.
- Everything keeps the date on which the source delivered it, so the 150 days count across devices.
- A matched TMDB ID stays after 150 days, for automatic matches too. Otherwise a title could not come back by itself. The advice above to delete unrefreshed automatic matches was not followed.
- The Companion keeps the whole IMDb file, not only scores of the own catalog as advised above: it does not know the catalog, and it can answer without asking anyone. StreamCore stores only scores of its own titles.

The table and notes above stay as the reading of the terms on that day.
