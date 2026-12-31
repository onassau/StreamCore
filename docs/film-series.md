# Film series and collections · v0.7.10

<img src="images/showcase/en/order.webp" alt="The whole story in the right order. A film series by release and by the timeline of the story." width="100%">

Winter came out first, but the story starts in spring. Switch the order and see which film you still miss.

![Four films by release and the same four by the timeline of the story](diagrams/tour/order.svg)

A film series is a set of films with an order. A collection is how the app shows one series, with your progress. There is no second film: every card leads to the same bundle, with the same watch state.

Status: v0.7.10 (code 110) with Metadata Companion v0.6.1-alpha (code 18), released in v0.8.0. Automated checks use synthetic series. A physical phone, a real catalog and the live service are not tested yet.

## What the user gets

- **Film details**: the films of the series in a row, the place of this film ("Deel 3 van 8"), and a switch between **Op jaartal**, **Tijdlijn** and **Mijn volgorde**. The first two are one choice per profile; the own order belongs to one series.
- **A film that is missing**: dimmed, with a magnifying glass. A tap opens the regular catalog search with the title filled in, on top of the current page. Back returns to that page. The information icon shows what is known about the film, including the watchlist.
- **A film that is still to come**: dimmed, with an information icon. A tap opens [its own page](#a-film-that-is-still-to-come).
- **Collecties** in the film catalog, in the channel and genre display: series of which at least one film is available. Move or hide it in **Categorieën beheren**.
- **Collection page**: seen and available films, average score, years, running time, time left, and the next film that can be played in the chosen order.
- **Bekijk alles**: all collections, with search, order and filters.

## A film in several collections

Some films belong to more than one collection: a prequel is a part of the whole story, and also of a smaller collection of prequels. Since v0.9.2 the film details show all of them.

- The best known collection is on top. The others are below it, closed, under **Meer collecties (n)**.
- Best known means the most votes of all its films together. With equal votes the collection with more films goes first, then the order of the extension. A number that arrives while the page is open does not move the collections; the next time you open the page counts.
- A smaller collection that only repeats a known series is left out.
- The well-known series come from the list of the extension. The film's own collection is asked separately, only for the film that you open, and at most once per 30 days. This needs an extension that offers it, such as Metadata Companion v0.8.5 (build 26); with an older one the known series stay as they were.

## Your own films in a collection

The three dots next to the order open **Films en volgorde aanpassen**, one screen for both:

| Action | What it does |
| --- | --- |
| **Film toevoegen** | Offers the films of related collections first, and a search through the extension |
| ✕ next to a film | Leaves the film out. It moves to **Weggelaten uit deze reeks**, with **Terugzetten** |
| Drag, or the arrows | Makes **Mijn volgorde** |
| **Oorspronkelijke films terugzetten** | Undoes everything that you added or left out; your order stays |

- Added and left out films count in every order, for progress, and on the collection page. In the order of release an added film gets the place of its year. In the timeline it stands with the films without a known place.
- Everything is saved at once, per profile, on this device. An update of the series never changes it. You can also [share it](#share-your-changes).
- One film always stays, so a collection can not disappear by accident.

## Share your changes

**Aanpassingen delen** is a switch in the same three dots, and in **Voorkeuren › Filmreeksen**. It is off until a profile switches it on, and counts for all series at once.

| Situation | What happens |
| --- | --- |
| You switch it on | Everyone who shares sees and edits the same films and the same **Mijn volgorde**: other profiles on this device and, with Synced Devices Mesh, on your linked devices |
| Your profile never chose, and somebody shared a change | The collection asks once: **Aangepast op Tablet**, with **Overnemen** or **Niet nu**. Nothing changes without a tap |
| Two people change the same series | The newest change counts, for the whole series |
| You already had changes yourself | They go along. Where a series was shared before you joined, the shared version counts |
| **Oorspronkelijke films terugzetten** | Counts for everyone who shares |
| You switch it off | You keep what you see now, for yourself. The others go on |

- Which order is on the screen stays a choice of each profile.
- A device that is off or away hears the newest state later, when StreamCore is open on both.
- On another device the film series arrives through a film of that series that both devices know from the same source. Without such a film it waits.
- Films travel as an identifier with title and year. No address, account, profile name or watch state goes along; the name of the device does.

## Rules

| Rule | Reason |
| --- | --- |
| Core never invents an order. Without a known timeline the switch is off and says so | A wrong order spoils a story |
| Films without a known place stand after the timeline and are counted | New films appear before anyone knows their place |
| A disputed order has a note next to the switch | Guides differ for some series |
| Announced films do not count for progress | A series that you finished stays finished until the next release |
| Seen means that any version of the film was seen | The bundle counts, not the file |
| Availability uses the links that lists already use | One matcher, one decision |
| Averages and running time use only what is known, and the label says so | No false precision |

## A film that may be in your catalog

A source often names a film without a year. The title then fits, but does not prove which film it is, so the card says **Mogelijk beschikbaar**. Since v0.8.15 these films are looked up without opening them:

1. The page of a series asks about every possible film, one at a time: first one version of each film, then the other versions. The film that is being asked shows **Controleren…**.
2. The answer goes through the regular lookup of a card: the title when it is unique, otherwise the poster if you allow that. Only a certain match is stored.
3. The film becomes available at once and its other versions join it. A title that proves to be another film no longer counts for the series.

| Situation | Result |
| --- | --- |
| No certain match | The film stays possible. It is asked again after an hour or a restart of the app, or after a day when the extension knows no such title |
| Automatic metadata is off | Nothing is asked |
| A film that you rejected yourself | Never asked |
| The extension asks to wait | The page stops asking |

The page that is open goes first, then the row under an opened film, then all other series in the background when background processes are on. At most eight versions per film are asked. A version that already got its metadata from another version costs no request.

## A film that is still to come

Since v0.8.2 every title that is not found and has a release date in the future opens a page about its trailer and facts, from a film series, a list, a rail or the watchlist.

| Part | Loading | Known | Not known |
| --- | --- | --- | --- |
| Trailer, always the same size | Trailer zoeken… | The best trailer, large, with a play button; other videos below | Nog geen trailer beschikbaar, Trailers staan uit, or Trailer nu niet beschikbaar |
| Release | | Date and days to go | |
| Summary | Grey lines | Text | Nog geen samenvatting beschikbaar |
| Date, genres, running time, language, classification, director, cast | Grey bar | Value | Nog niet bekend; Niet beschikbaar when the extension did not answer |

- Streams and streaming services are left out. A possible match at a source is still listed.
- The series or list already identifies the title, so the details take one request without a search, at the priority of an open details page. The answer stays in memory for an hour and is never linked to the catalog.
- With automatic metadata off nothing is requested; what the list knows stays visible.
- Trailers follow the existing trailer settings and consent in the extension.

## Own order and suggestions

**Mijn volgorde** starts from the order on screen. Drag a film by its handle or use the arrows. Every change is saved at once, per profile, on this device. Fetched data never writes there. A film that appears later gets the place of its release until you move it.

A film without a place in the timeline leads to one suggestion at a time on the collection page: after the film that was released before it. **Overnemen** saves that as your own order, **Zelf plaatsen** opens the editor as well, **Negeren** hides it for good. A film that joins a series with an own order gets the same question.

| Setting (Voorkeuren › Filmreeksen) | Choices | Default |
| --- | --- | --- |
| Standaardvolgorde | Op jaartal, Tijdlijn | Op jaartal |
| Plek voorstellen voor nieuwe films | on, off | on |
| Controleren op nieuwe films (owner of the device) | Uit, Wekelijks, Maandelijks | Wekelijks |

Checking happens while the app is open. **Uit** leaves known complete series as they are; a series that you meet for the first time is still read. The list of series is read from the extension once a day, or once a month with **Maandelijks**. The settings file exports these three choices but not the own orders, because those hold references of this device.

## Metadata

Series are read while the app is open, best known first, over one connection. Known contents are read again after a week or a month, as chosen in the settings, and incomplete contents after a day. A series whose mark changed is read again at once. A film without metadata needs no search, because the series already identifies it: one request per film. An opened collection goes first, then the films next to the opened film, then the rest. This follows the setting for automatic metadata, the resource limits and the rate limit of the extension. An existing match is never replaced.

## Contract `series.v1`

| Operation | Request | Response |
| --- | --- | --- |
| 20 SERIES | a series id, **or** a namespace and title identifier; language | the series: films in order of release, `timeline`, `note`, `complete`, attribution. Absent when the film is in no series |
| 21 SERIES_INDEX | language | at most 200 series, best known first. Optional `revisions`: a mark per series that changes with its contents |

`timeline` holds identifiers in the order of the story, each with an optional short label such as a year. It may leave out films or be empty. Core sends no catalog, availability or watch state.

Since v0.9.2 (build 146) `own` is an optional boolean on both operations. In the answer to 21 it says that the extension can name the collection that a title has of its own. Only then Core sends it with 20 and a title identifier: the answer is that collection, or absent when the title has none or when it holds nothing that the known series of the title lacks. An older app on either side does not send it and sees no difference.

### Between devices

There is no new operation in Mesh IPC 1. Since v0.9.2 (build 146) a shared change travels like a message of [watching on another device](watch-on.md#the-contract): an ordinary bundle with namespace `streamcore.series` and external identity `edit`, in the background. The tokens have a key of their own, `HMAC-SHA256(session key, "SC-SERIES-1")`, so an older StreamCore finds nothing in common and stores nothing. The content is JSON with the whole state of one series.

| Field | Meaning |
| --- | --- |
| `v` | 1 |
| `series` | The id of the series, as the extension gives it |
| `at`, `device`, `from` | Time in milliseconds, a random id of the device, and its name. The highest `at` counts, then the highest `device`. More than a day ahead of the clock is refused |
| `added` | Films in the form of `lists.v1` |
| `removed`, `order` | `namespace/id` for each film |

Without films in all three the series is as the extension tells it.

 An extension without `series.v1` keeps working; the parts described here then stay hidden.

## Storage

Catalog schema 19 adds `external_series` (name, rank, refresh state), `external_series_item` (order of release, place in the story) and `external_series_check` (films that are in no series, so they are asked at most once a month). Titles and links stay in the tables of [external collections](external-discovery-collections.md). Own orders and ignored suggestions are preferences of the profile, outside the catalog.

Catalog schema 20 (v0.9.2) adds `external_series_edit`: per profile and series the films that you added or left out. The title of an added film is kept as long as a profile uses it. Shared changes stand there once, next to those of the profiles, and their newest state per series is kept in an encrypted file.

A series is stored per extension, but only one extension is in use. Since v0.8.12 a series that another extension stored under the same id continues under the one in use: its films stay visible, it is read again first, and the own order and ignored suggestions move along. If the extension in use already has the series, only that one stays, with its own order if there is one. This happens when the list of series is read, and once after the update.
