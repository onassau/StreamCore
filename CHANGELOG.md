# StreamCore changelog

Newest version first. Every heading says whether it is a signed release or a version in development. New here? The [README](README.md) shows what the app does.

## v0.9.5 — Metadata, collections and interface maintenance (in development · build 194)

**Consolidation: physical catalog paging** (build 194)

CardEngine owns the existing physical page and look-ahead route. Remove the direct ViewModel route; cache and look-ahead state retain their ViewModel lifetime. Page size, offset, sorting, visibility, committed-snapshot reader and invalidation are unchanged. No new feature, database schema, IPC or toolchain change. One positive and three negative local boundary fixtures and four static equivalence checks passed. The existing WAL regression now uses the production route and checks page parity. Build 191 merged after green b190 integration; b192 and b193 have five green candidate checks. Android CI and physical acceptance remain separate.

**Consolidation: Featured and Swipe** (build 193)

Retained featured titles and Swipe card opening use CardEngine. Remove the old direct catalog reads; retain exact browse/profile eligibility, subject identity and confirmed external fallback, reusing one confirmed link lookup. Enabled source scope remains enforced. Live peer intersection, voting and trailer behavior are unchanged. No new matcher, storage, IPC or toolchain change. Positive and two negative local boundary fixtures passed; migrate existing Featured regression and add Room tests for Swipe subject and source scope. Build 190 merged after five exact candidate checks and green b189 integration; b191 has five green candidate checks. Android integration and physical acceptance remain separate.

**Consolidation: guide channels and title candidates** (build 192)

TV guide channel cards and search intervals use CardEngine; remove the old ViewModel methods. Paging, order, date, region, profile, favorites and navigation retain identical DAO arguments. Recommendations and external recognition share one bounded visible-title candidate query; existing recognition and ranking are unchanged. No new feature, database schema, IPC or toolchain change. Three DAO argument equivalence checks and five local architecture fixtures passed; extend existing Room test with guide parity and candidate scope. Android CI and physical acceptance separate.

**Consolidation: shared opening of linked titles** (build 191)

Film series, people and external collections share the existing physical catalog validation through CardEngine. Remove the three direct DAO reads; retain the playable-row policy, preferred order and confirmed/possible evidence. Disabled sources cannot open previously stored links; hidden or absent rows cannot open. External matching stays in CollectionEngine; no new matcher, storage, IPC or toolchain. Positive and three negative local architecture fixtures passed; add Room regression for source scope, visibility, kind and preference. Build 189 merged after all five exact candidate checks and green b188 integration. Build 190 has five green candidate checks; integration and physical UAT separate.

**Consolidation: one publication-evidence owner** (build 190)

No new user feature. Shared SQL fragments replace repeated current identity membership/publication rules in catalog, library and Time Machine. Remove the obsolete rail query and DAO method; the existing grouping fixture uses CardEngine and compares keys/counts to independent grouped paging. The build boundary rejects the removed route and duplicated rules. 16 changed SQL expressions expand identically before removal of the obsolete route; local positive and two negative boundary fixtures passed. Document the shared personal-state contract for profiles and backup without changing storage or IPC. Build 188 merged after five green candidate checks and green b187 integration; b189 has five green candidate checks. Integration and physical testing remain separate.

**Time Machine: confirmed films and series grouped per day** (build 189)

New and returning versions with current confirmed identity evidence group before paging; counts use the same day and source filters. The count is day-event versions, not every catalog variant. Removed titles, expired evidence, episodes, TV and technical diagnostics retain physical events. Playback revalidates the visible physical locator; no raw history, Room schema or IPC change. 14 assertions on the exact expanded SQL passed; Room and Android CI pending. Build 187 merged via PR #161 (`c644f26`); all five build 188 candidate checks passed, integration assessed separately.

**Movie cards: explicit watched and unwatched decisions** (build 188)

The newest validated local status decision wins across confirmed eligible film versions. Periodic playback checkpoints retain the decision clock; a new actual completion can mark the film seen again. A new explicit unwatched decision removes the film from the watched filter and library without erasing other physical history or transferring resume offsets. Existing physical rows and encrypted payloads remain readable; the new optional decision clock does not change the Room schema. Ten isolated JVM projection/checkpoint tests passed with production logic and dependency stubs; full Android and device CI pending.

**Movie cards: watched status and relative progress** (build 187)

Confirmed current movie versions share the watched badge, watched-filter membership and relative progress of the newest validated non-deleted physical history entry. Hidden, disabled, stale or unconfirmed peers and episodes do not gain inherited marks. Raw playback resume positions and history writes remain physical; bundle-wide explicit watched/unwatched edits are a separate increment. Twelve exact expanded SQL assertions passed locally; full Android and Room integration CI pending.

**Library: confirmed bundle favorite and watchlist state** (build 186)

Confirmed visible movie and series peers inherit favorite/watchlist marks in the active profile. Toggling a marked bundle removes only its currently eligible saved versions; adding records the chosen physical version. Hidden, disabled, unconfirmed, stale and other-profile entries remain untouched. Grouping off preserves physical behavior. The exact expanded SQL passed 15 local SQLite assertions; all five exact candidate checks passed, and PR #160 merged at `7cd3a982`. [Debug APK build 186](https://github.com/onassau/StreamCore/actions/runs/53274949155/artifacts/18455644715). Integrated and physical acceptance remain separate.

**CardEngine: saved-library canonical cards** (build 185)

Continuity repair: identity publication changes refresh the existing pager in place rather than replacing it. The two watchlist continuity device regressions from the first candidate are retained; the corrected candidate passed all five exact checks and merged as `c3881f1`. [Debug APK build 185](https://github.com/onassau/StreamCore/actions/runs/53271495372/artifacts/18454703096). Integrated and physical acceptance remain separate.

Favorites and watchlist now page confirmed canonical movie and series cards before rendering. Only saved, visible versions in the active profile and collection contribute; a different saved version can become the representative without changing its logical card key. Search still matches physical titles and approved aliases. Recovery, unconfirmed items and episodes remain separate. Existing physical save/removal and playback actions are retained; aggregate state and bundle-level writes are a following increment.

**CardEngine: library and history read routes** (build 184)

Saved-library paging now uses the shared read engine, retaining the existing profile, alias and recovery predicates. Continue Watching, Recently Watched and Watched resolve current eligible movie identities through CardEngine instead of querying the identity index from the screen. A logical card keeps its key when another physical version becomes the newest; episodes, missing evidence and removed entries remain separate or excluded. No playback position or personal state is rewritten. Saved favorites/watchlist canonical aggregation is the next increment, not yet implemented.

**CardEngine foundation** (build 183)

The same Core reader now owns the published card locators for search, rails, discovery, featured titles and card opening. It revalidates the exact physical locator; no new matcher, personal state, data migration or add-on contract. A new read-only card projection counts eligible versions of a published identity, including canonical search peers without showing them as extra cards. A build check prevents direct reads of the migrated low-level card queries; tests compare the same catalog across the migrated projections. The rest of the library, history, Time Machine, recommendations and details still need migration.

**Search responds in stages** (build 182)

The active category searches the already available catalog first, without waiting for any other category, stored metadata or credits. Other groups have their own zero-result placeholders and are filled independently; the current category stays on top. Approved translated titles are added with the same selection used on the full result pages; published bundles count once and the existing metadata card rules still apply. The people index no longer gates title results. Typing again cancels the previous question. Physical time to first result still needs measuring.

**Process bar and diagnostics** (builds 180–181)

The process bar has a fixed space below the page, including search results and help. Only the diagnostic terminal can overlay the content. The bar defaults to half-size text (adjustable in Settings) and stays in place even when there is no work. Its menu can hide it without pausing work; Settings restores the previous display level. The terminal has three planned slots, one fixed active slot and three recent-result slots; tap the active slot to cycle through simultaneous tasks.

Build 180 used the next version number prematurely and was not published. Its Android integration runs exposed the old screen-height assumption in the watch-on-another-device UI test. Build 181 brings this maintenance into v0.9.5, keeps build codes increasing, and tests scrolling inside the actual catalog viewport and tapping the visible media menu above the strip. Exact candidate Android, catalog and Core/Mesh PR checks passed; merged into develop. Integrated CI and physical acceptance are separate. v0.9.6 remains reserved for roaming profiles.

**Metadata and collections** (build 179)

First bounded maintenance increment: metadata turns are owned by the central engine, cancelled callers release their turn, and a rate-limit cooldown keeps the original request waiting at its priority without occupying the turn or recording a title failure; active IPC work stays bounded. Visible collection banners request eligible local films at P1, ahead collections at P2; persisted checks and committed catalog changes prevent per-visit scans. Periodic full-series refresh targets announced or newly released films; changed revisions and manual refresh still work. Future releases more than three calendar months away (or with unknown dates) are Announced. The exact integrated build 179 passed Android CI and catalog integration; physical acceptance and broader card consolidation stay open.

## v0.9.4 — One search for everything (signed release · build 178)

Published on 1 January 2027. [Release notes](docs/releases/v0.9.4.md)

**A match you choose is stored the first time** (build 178)

- **No more "Search results expired"** after you confirm a match. When StreamCore looked up another film in the background while you were choosing, your results were gone. Now StreamCore asks for them again by itself and takes the film you chose.
- **Try again keeps your choice.** If storing it fails for another reason, such as no connection, your film stands next to the button and one tap is enough. Until you leave the page.

Tested with the real Metadata Companion on demo films; not tried on a phone yet.

**A series opens as a series** (build 177)

- **Seasons come first.** The page of a series says how many seasons and episodes there are, and shows each season with what is complete, what is missing and what you saw. A tap on a season opens its episodes. Cast and crew follow right after the summary.
- **Play plays.** The button starts the next episode, such as **Play · S1 E1**. You no longer choose a stream first.
- **Sources stay in the background.** "Available streams" is called **Available sources** for a series, and stands closed at the bottom. StreamCore takes the version you opened and, when that one has no episodes, the next certain one.
- **No more "all provider connections are in use" when you open a series.** The list of episodes is not a stream, but StreamCore treated it as one. Only playing an episode still needs a free connection.
- **What is missing shows by itself** when you let the add-on describe titles automatically. It asks at most once a day for a series that you open.

**Collections** (build 176)

- **Back leads to where you were.** The overview of collections started at the top again after you opened one.
- **The overview works through its collections by itself**, as if you opened them one by one. What is on screen goes first, then what is below it, then the rest. The line above the collections tells how many are left. [How it works](docs/technical/film-series.md#the-queue-of-the-overview).

**One search for movies, series, cast and crew** (build 175)

![Type two letters, get one answer in groups, open the film or the person](docs/diagrams/tour/search-one.svg)

- **Suggestions while you type**, from the second letter: the best three movies, series and people. In **TV**, channels and programmes come first.
- **All results per kind** after the search key, one row for each. **All** opens the whole list with its views and filters, and back returns to your results.
- **The tab you are in comes first**, unless what you type is exactly the name of a series or a person.
- **People open with everything they worked on.** They come from the descriptions on your device, so the Metadata Companion is needed for them.
- Spaces, hyphens and accents no longer matter: `spiderman` finds Spider-Man. Nothing you type leaves the device. [How to search](docs/features/search.md)

**A wrong film out of a bundle** (build 174)

- **Every version in a bundle can be taken out**, also one with another name than the card, and the one you are looking at. Open the menu at the version, choose **Review / change match** and then **Refuse**. Until now that choice was missing for exactly the versions that most often do not belong.
- **Refused stays refused.** The film is looked up again, but never gets the refused match by itself, in any language. Your answer goes before every automatic match.
- **Other versions shows films with the same name** that are not in this bundle, each with its year, or "Year unknown". What you took out stands there too, with a way back.
- **"60" and "Sixty" count as the same name.** When two films share a name and the stream has no year, StreamCore no longer takes the one that happens to be spelled the same, but leaves the choice to you.

A wrong match that is already there stays until you refuse it. A refusal is not sent to your other devices. Not tried on a phone yet.

**Sections on the page of a person** (build 171)

- **Open and close each part yourself.** On the page of somebody from the cast or crew, "In your catalog", "Possibly in your catalog", "Not in your catalog" and "Coming soon or without a date" are sections now. Everything is open when you come in. What you close stays closed while you visit a title and come back. Titles in a closed section are still looked up.
- **The number of a section keeps up with the totals at the top.** While titles were being recognised it was one or more behind for a moment.

## v0.9.3 — A faster app (signed release · build 169)

Published on 31 December 2026. This release also contains every version from v0.8.2 on, which had no release of their own. [Release notes](docs/releases/v0.9.3.md)

![Before and after, per action](docs/diagrams/speed-v093.svg)

- **Importing is faster.** Titles are sealed on several cores while earlier ones are already being stored.
- **Films, series and channels open sooner and scroll without waiting**, in every order. A list is sorted once, not again for every next page.
- **Searching answers sooner.**
- **Bundling versions of a title takes far less work.** Each title used to read its whole source again; now it is looked up directly. This runs in the background for thousands of titles, so the rest of the app notices it too.
- **Featured no longer waits for the pictures of everything that is stored.** Ratings, genres and cast are kept in a small sealed digest of their own.
- **Nothing is read again when nothing changed.** Rows, counts and languages used to be read at fixed intervals.

What you see stays the same: every list is compared with the previous version for each filter and order, with hidden titles and after a new import. The first start after the update prepares the catalog and the metadata once; nothing has to be imported again. The add-ons need no update.

Measured on a computer with a made-up catalog of 58,710 films, 21,467 series and 10,374 channels, not on a phone. [What was measured and how it works](docs/technical/speed.md).

**Less data and battery** (build 161)

- **Posters stay on the device.** Scrolling back, or starting the app again, downloads nothing. After a week StreamCore asks your provider whether a poster changed, and only then gets it again.
- **50,000 descriptions stay instead of 1,000.** The text is compressed. Pictures have a limit of their own, 512 MB unless you choose otherwise.
- **"No certain match" is not looked up again every five minutes**, but after a week, or as soon as the title gets another stream.
- **Versions of a title are compared again only when something changed**, such as after an import, and no longer every day.
- **A new description no longer wakes every card on the screen.**

[What was measured and how it works](docs/features/speed-and-data.md). The effect on the battery of a phone still has to be tried.

**Collections and categories that keep up** (build 158)

- **Versions join while you look.** An opened category or collection kept the rows it started with, so two cards with the same match stayed apart. They now come together a moment after they are matched, and the page has its titles compared like the catalog does. [How it works](docs/technical/catalog-continuity.md#v093--bundles-that-join-right-away).
- **Fewer titles wait for you.** The first suggestion is taken when it clearly fits: also after a title rule of your own, with a subtitle that your provider leaves out, or when the poster of the stream is on it. Two films with the same name and year, another year, and everything you chose or refused yourself stay as they were. [The rules](docs/technical/automatic-poster-matching.md#v093--more-clear-suggestions-are-taken).
- **"Ahead" works here too.** The next 50 titles below the screen are looked up as soon as the ones on screen are done.
- **Slow scrolling no longer starts a lookup over.** It is finished as long as its title is still on screen, and comparing one title no longer stops the lookup of the next.

**Two accounts at one provider** (build 159)

- **The same stream through another account is recognised.** The domain and the file name say so; the user name and password do not count. Such films are one title in the matching, also without a year.
- **Starting picks an account with room.** Is the chosen one in use, then the title plays through the other one, and the player says so. A TV gets an account with room in the same way.
- **Switch while you watch**, with the account button in the player. You go on at the same place, and both accounts remember it.
- **The full stream address no longer shows your user name and password**, but `*U*` and `*P*`.

With one account per provider nothing changes. [How it works](docs/features/two-accounts.md).

**One provider, one stream** (build 160)

- **Two accounts at one provider no longer show everything twice.** Films, series, channels, the guide, bundles, search, the Time Machine, Favorites, the watchlist, Continue watching and all counts have each stream once. The details name the accounts that give access to it.
- **Sources shows one provider with its accounts in it**, and the filter on a source has one choice per provider.
- **Which stream it is, is worked out once**, when it is read, and kept in the catalog. Bundling, posters and metadata have half the work for such a provider.
- **"All connections are in use" no longer comes from StreamCore itself.** A provider goes on counting a closed connection for a while, also the short one that reads the languages of a stream. StreamCore now knows its own, and calls a stream busy only when that holds for every account.
- **Favorites, the watchlist and places stay**, also when one of the accounts is switched off. The first start brings an existing catalog in line in the background; nothing has to be imported again.

Tested with made-up accounts, not yet with real ones.

**Matched films slide together right away** (build 162)

- **The same match, one card, everywhere.** After a match a title waited its turn behind the posters of other titles; in a test that took 23.6 seconds, and longer while the titles on screen were still being looked up. Now a title that was just matched is compared at once. This happens in the shared index, so every list has it.
- **The flat lists of Films and Series change in place too.** Only the cards that belong together move; the rest of the screen stays as it is.
- **A title you can read.** A film without a title in your language could turn into its original one, in another script. You now see the title of your source. With Companion v0.8.6 (build 27) the title and poster come in English instead.

[How it works](docs/technical/catalog-continuity.md#v093--a-match-is-compared-at-once).

**Further ahead, and less battery** (build 167)

- **The next posters are ready sooner.** StreamCore looks up to 300 titles ahead instead of 50 at most: 300 on the charger and Wi-Fi, 150 on Wi-Fi, 50 on mobile data and 25 when the battery is low. The rows on the start pages look ahead now too.
- **What you look at always goes first**, then what comes below it. Titles that you scrolled past used to stay in front of the queue; now they make way at once, and a title that only flies by never enters it.
- **A stored film on the TV no longer holds up your phone.** It uses no account of your provider, so looking up and comparing go on. On the charger your phone also starts every synchronization that is due and works through the rest of the catalog. What you switched off stays off, and "only on Wi-Fi" stays only on Wi-Fi.
- **A film that is over lets your phone sleep.** Your phone stayed awake for up to eight hours after a TV had finished, was paused or was switched off, with Wi-Fi at full speed. Now it rests after a few minutes and the session ends by itself.
- **Less work while nothing happens.** Signs that something is loading move in calm steps instead of at the full speed of the screen, and StreamCore looks less often whether there is something to do.

This is what the code does; the effect on the battery of a phone still has to be tried. [When your phone works, and when it rests](docs/features/speed-and-data.md#when-your-phone-works-and-when-it-rests).

**Changes to your sources always stay** (build 169)

- Switching an account on or off, or adding or removing a source, could now and then be undone without a sign when another part of the app read the list at the same moment. The two accounts of a provider then showed every title twice, or the switch was back after a restart. Reading and writing now wait for each other. This was in every earlier version.
- **Refresh status** could do nothing, without a word, while the app was recognizing titles. It now waits a moment for that.

**One card, whoever found the title** (build 168)

- A film could stand twice next to itself when one version got its description from the release of an add-on, and the other from its test version or from a paired device. The same title with the same identifier is now one card.
- Versions of which one has no description yet now join the same film under a translated title as well. A version that is not certain stays marked as possible, and is never switched to by itself.

After the update every title is compared once more, without downloads: at the latest when it comes on your screen. A film that you open takes the versions under another title along, so your place in it stays in sight (build 169).

[How it works](docs/technical/catalog-continuity.md#v093--one-identifier-one-card).

**One card per title, also with two accounts** (build 164)

- With two accounts at one provider, lists and rows showed every version of a title as a card of its own, while the details did show them together. Since code 160 the screen Films or Series counted the two accounts as one source, and bundling counted both. Which sources a bundle is made over is now decided in one place, for bundling and for every screen.

**A tab stays the way you left it, and a view for your hits** (build 166)

- **Switching between Movies, Series, TV and Library keeps everything as it was**: the view, your search, filters and place. A second tap on the same tab starts it over. After opening the app, the first tap starts over as before.
- **Choose how you see your hits.** While you type, the search field is wide. Tap the filters, or the search key of the keyboard, and the field gets smaller: the button for one list, rows per channel or genres is back. On TV the same goes for channels and guide.
- **Back brings you to the view you had before the search.**
- **Starting over always begins at the top.** After switching from rows to one list, the rows could come back halfway down.

[How it works](docs/technical/cinematic-interface.md#starting-over).

**Everything that is stored counts** (build 163)

- **Filters on genre, score, age and running time use every stored title.** They only looked at the 1,000 that were stored last. The same goes for recommendations and for the row "Genres".
- **Search on another title finds every stored film.** For example the translated name of a film that your provider lists in English. Search on the provider's own title already used the whole catalog.
- **It stays fast**: with 50,000 stored titles, choosing a filter and opening the list takes less than a quarter of a second on a computer. A phone is slower and was not measured.

The first start after the update reads the stored descriptions once more. [What was measured and how it works](docs/technical/data-and-battery.md#v093--everything-that-is-stored-counts-build-163).

## v0.9.2 — Watch on another device, and every list stays put (development · build 156)

**Watching on another device** (build 140)

- **Send a film or episode to another device.** In the three dots, or from the player. The other device asks **Watch here?** and starts where you were; the choices are yes, from the beginning and not now. You see the reply. Nothing ever plays by itself.
- **Also when StreamCore is closed there, or something else is playing**: then the question comes as a notification.
- **Hear back where it stopped**, so you can go on yourself.
- **Continue watching everywhere, per profile.** Switch it on in Settings → Profile and privacy → Profiles. The profile with the same name on your other device is yours, and nobody else's films end up in your list. Off until you choose it.
- **Messages between your devices no longer get stuck** after StreamCore was closed in the middle of choosing together. Wishes, questions and synchronization could then wait for minutes.
- **No address or password travels.** The other device plays from its own source and needs the same one.

Both devices need this version and Synced Devices Mesh, which needs no update. Not for live TV. [How it works](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/watch-on.md).

**A question goes first** (build 142)

- **"Watch here?" no longer stands in line.** While your devices exchanged a large part of the catalog, a film that you sent waited behind it. Now the question and the reply go first, and the rest goes on after them.
- What you synchronize yourself with a button goes before the automatic batches.
- **The texts about synchronizing devices follow the language you chose.** With a Dutch StreamCore on an English phone they stayed English, and the other way round.

This part needs Synced Devices Mesh v0.8.2 (build 23) on the device that sends; with an older one everything works as before, in the old order. [How it works](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/technical/bundle-sync.md#what-goes-first).

**Searching in the TV guide** (build 144)

- **A search keeps the timeline.** The channels with a hit stay lined up on one time axis, instead of loose cards per channel. The guide goes to the hit that is on now or comes first; hits have a bright edge and the rest is dimmed.
- **A hit out of sight is one tap away.** A time with an arrow at the edge of a row takes you to it.
- Clear the search and the guide is back where you were. [How it works](docs/features/tv-guide.md).

**Hours without a hit are a few dots** (build 152)

- **Searching in the TV guide skips empty time.** When no channel has a hit for a long while, those hours take the width of a few dots, with the number of hours above them. Hits of this afternoon and tonight then stand next to each other.
- **Tap the dots** and those hours are filled in again, for all channels at once. [How it works](docs/features/tv-guide.md).

**Lists that stay put** (build 141)

- **The library and Time Machine no longer blink either.** Continue watching, recently watched and watched were emptied for a moment by each step of a synchronization, and the cards of Time Machine lost their picture. Now they stay and change in place, like Films, Series and Discover since v0.9.1.
- **A long list keeps its place.** Far down in the watchlist, the favorites, Time Machine, the TV guide or the catalog management, a synchronization could throw you to another part of the list.
- **Bundles stay together in your history** while a title is compared again.
- What you hide still disappears at once.

Needs no newer add-on. [How it works](docs/technical/catalog-continuity.md#v092--one-solution-for-every-list).

**Back in a search, one step at a time** (build 143)

- **With the keyboard open, back only closes the keyboard.** Your words and the results stay. Back again clears the search and brings the list to the top. Before, the first press did both. This applies to every list that you can search. [How it works](docs/technical/cinematic-interface.md#starting-over).

**Waiting for Wi-Fi is not working** (build 145)

- **A daily synchronization that waits for Wi-Fi no longer stops the rest.** Away from home it counted as running for hours. Meanwhile no information was fetched and copies of a film were not joined, so one film stood in the search results several times, and you could not switch profiles.
- **The process bar only shows a synchronization that really runs.**
- **The source says what it waits for**: Wi-Fi, the charger or the internet.
- **Synchronize by hand works at once**, also on mobile data. The button did nothing while the daily synchronization was waiting.

Needs no newer add-on.

**Every collection of a film** (build 146)

- **A film in several collections shows them all**, the best known on top. The others are closed, under **More collections**.
- **Your own films in a collection.** The three dots next to the order open one screen where you add a film, leave one out and drag them into your order. Kept per profile, also when the series is updated, and the original films can be put back.
- **Share your changes** with other profiles and your linked devices. A switch in the same three dots and in the settings; off until you choose it. Everyone who shares sees and edits the same films and order, and who never chose is asked once. Between devices this needs Synced Devices Mesh, without an update, and this version on both.
- **The title of a featured film opens its details**, like More info.

The smaller collection of a film needs Metadata Companion v0.8.5 (build 26); your own changes do not. The catalog gets one extra table; existing data does not change. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#a-film-in-several-collections).

**See what StreamCore does, in plain words** (build 147)

- **Three groups instead of P0 to P4**: needed now, up next and in the background. Each group has one switch, says whether it is busy, waiting or off, and unfolds to its tasks. Pause and Stop did exactly the same, so they are one switch now. Your earlier choices stay.
- **Your other devices are in the process bar.** A film that you send stands right after the details; what the devices share stands after the next posters. The block only moves while something really travels: waiting for a tablet that is off is not work.
- **Films that you get ready** are in the bar as well, with how far they are.
- **The bar is there on every page that looks something up**: also in Discover, a collection, a person, a program of the TV guide, an episode and a search on top of a page. It is a size smaller, and the button to add a source no longer lies over it.
- **What a device sends you no longer interrupts the next posters.** Receiving used to rank with what is on screen; now only the background steps back for it.

Needs no newer add-on. [How it works](docs/technical/priority-execution.md#v092--three-groups-in-plain-words).

**The featured title is there at once** (build 148)

- **No more waiting for the first featured title.** Films and series open with a title that was kept from your previous visit, while the rows are still loading. The new ones come before it and the kept one goes last in the line; it finishes its turn first and never jumps away.
- **Every visit starts with another title.** Only which stream it was is kept, per profile. What you hid or filtered out since then does not come back.
- **Featured titles keep rotating**, every seven seconds. This stopped after one round, or after your first swipe.
- **The bar of the title in view fills** while its turn runs. Rest your finger on the title to pause it; letting go presses nothing. With Android's animations off, or with a screen reader, nothing moves by itself.

Needs no newer add-on. [How it works](docs/technical/cinematic-interface.md#the-featured-title).

**Posters that move calmly** (build 150)

- **A title that is recognised no longer makes the page jump.** On the page of a person, the poster first turns green where it is. A moment later it goes to "In your catalog", together with others that were found, and the rest glides together. The page used to jump along with the poster.
- **Nothing moves under your finger.** While you scroll, the groups wait.
- **Rows keep their height** while title, year and score come in, so the rows below stay where they are.
- **One animation for all posters**, also in film series, and a little slower, so you can follow where a poster goes. Posters fade in instead of popping up.

Needs no newer add-on. [How it works](docs/technical/catalog-continuity.md#v092--cards-that-change-group).

**New and popular first** (build 151)

- **Series are no longer in alphabetical order.** Providers name the date of a series differently from that of a film, and StreamCore did not read it. Without a date everything fell back to the alphabet. Refresh your series once to get the dates; until then the year decides.
- **New and popular is the standard order**, for films and series: in the featured titles, within every row, and for the rows themselves. It weighs when the provider added or renewed a title, its year, and how many people voted for it, as far as this device knows that already. Nothing is looked up for it.
- **An old series that was uploaded yesterday does not push this year's away.**
- **Nothing moves while you watch.** The order is fixed when a list opens; information that arrives later changes no places.
- **What you chose stays.** Another sort order, rows that you moved, linked channels and your own list of genres keep their order. The strict order by date is still in the menu, as "Added by provider".
- **Filtering series by when they were added** works now as well.

Needs no newer add-on. [How it works](docs/technical/catalog-discovery.md#v092--new-and-popular-first).

**The bottom of a page is on the screen** (build 154)

- **The process bar is no longer cut off** on phones with Android 15 or later. On a page over the whole screen, such as the films of a person, a collection or the details, only the top of the bar stood above the edge. The terminal was cut off with it, and so was the end of a long list.
- These pages now also use the strip behind the status bar, which used to be dimmed.
- An upright trailer no longer stands too low either.

Needs no newer add-on. [How it works](docs/technical/cinematic-interface.md#a-page-over-the-whole-screen).

**A film goes on when Android needs the decoder** (build 155)

- **"Playback interrupted" with code 4006 solves itself.** Android can take the video decoder away for a moment, for example when another app needs it. The player then waited for you to tap **Try again**. Now it asks for a new one and goes on from the same place.
- The stream is not to blame, so this no longer counts against it when Smart Play chooses.

Needs no newer add-on. [How it works](docs/technical/seamless-failover.md#recovery-behavior).

**A synchronization that starts in the background** (build 156)

- **"Import: ForegroundServiceStartNotAllowedException" is gone.** Android may refuse the notification of a long task when StreamCore is not open, for example when the daily synchronization starts as soon as you are on Wi-Fi. The whole synchronization then stopped before it had read anything. Now it goes on without the notification.
- **When Android ends it several times in a row**, it stops and says so in plain words. Your catalog stays as it was; with StreamCore open it works.
- **An old message goes away.** It stayed at the source for ever, also after later synchronizations that went well.

Needs no newer add-on.

Not yet tested on physical devices.

## v0.9.1 — A list that stays put (development · build 139)

- **No more flickering while you scroll or search.** When information or bundles arrived, the whole screen went back to its placeholder and was built again. Now the list stays, in the same place, and only the posters concerned change.
- **Versions join quietly.** The poster that others join swells for a moment, the others slide together, and a row that appears or goes moves the rest along gently. The system setting that switches animations off counts here too.
- **Bundles stay together** while a title is compared again after new information arrived, instead of falling apart for a moment.
- **The same during a catalog synchronization, a new favorite or another order.** What you hide still disappears at once.
- It holds for the rows and the lists of Films and Series, and for the rows in Discover.

Needs no newer add-on. Not yet tested on a physical phone. [How it works](docs/technical/catalog-continuity.md#v091--rows-that-stay).

## v0.9.0 — TV and the TV guide in one place (development · build 138)

- **One TV tab.** The button next to the search field and the filters has two halves, **Zenders** (channels) and **Tv-gids** (the timeline), so one tap switches. The bottom bar has five tabs instead of six. The view that you chose stays, also after a tap on the tab.
- **One choice for both views.** Source, search text, favorites, groups and countries, order, advanced filters and **Menu** now apply to the list and to the guide. The guide follows the order of the channel list instead of always A–Z. **Groepen beheren** (manage groups) stands behind the three dots at its end, for both views.
- **More room for your search.** The search field grows as soon as you type, in Films, Series and TV: the buttons for the view make way and come back when you clear the text. The filters stay within reach.
- **Watch from the beginning.** An arrow in a programme means that the same film or series is in your own catalog. Its page offers the film from the start, or the episodes. Title and year have to agree; otherwise it says *Possibly in your catalog*. Works without an add-on and without a lookup outside the app.
- **The guide follows by itself** after a sync of the TV channels, once. You can switch this off per source, in the settings for syncing at the start of the app. When the guide fails, the channels and the previous guide stay.

Needs no newer add-on. Not yet tested on a physical phone. [How it works](docs/features/tv-guide.md).

## v0.8.21 — Back clears your search, and a tab starts over (development · build 137)

- **Back in a search clears it** and brings the list to the top, while you are typing and also after scrolling. Without a search, back does what it did before. It works in Films, Series, TV, the TV guide, your library, a collection, the list of film series and the lists of the add-on.
- **A tap on Films, Series, TV, Tv-gids or Bibliotheek starts that screen over**: at the top, all sources, no search or filters, the standard order and, for films and series, the rows of channels. Also when you were already there. Countries that you switched off, your own rows and their order, and the size of the covers stay as they are.
- **Something to expect at the top while films or series load.** The empty space now shows where the picture, title, text and both buttons of the featured title will be, and says what is loading. While searching, the results start at the top at once.

Needs no newer add-on. Not yet tested on a physical phone. [How it works](docs/technical/cinematic-interface.md#starting-over).

## v0.8.20 — A score that stays the same (development · build 136)

- **No more jumping scores.** In a list you saw the score of one source first, and a few seconds later the one of the source that you prefer. A title now shows **★ …** until the preferred source has answered, and then one score.
- **Sooner.** The scores of new titles are asked almost at once instead of after four seconds.
- **Never stuck.** When the add-on is away or does not answer within 12 seconds, you see the score that is known.

Which score counts did not change: the first source in your order that has one, never an average. Needs no newer add-on. Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/ratings.md#one-number-not-two-after-each-other).

## v0.8.19 — Every list with posters goes first (development · build 135)

- **What you look at gets its information first, everywhere.** The order is always: the title you opened, then the posters on your screen, then everything else. That was so in the catalog and the search results. It now also holds for the pages of **Ontdekken**, your **Bibliotheek**, the **Catalog Time Machine**, the result of a swipe and the related titles in the details.
- **Those lists now look up their posters themselves.** Before, a poster there stayed without information until you came across the title in the catalog or opened it.
- **From top to bottom, also after scrolling.** The posters you see are looked up in reading order. On the page of a film series or an actor, the part you scrolled to goes first.
- **The film series in the details** goes before background work too, no longer behind it.
- **A page under another page waits.** Only the page on top asks for information.
- A list or release calendar that steps aside for what you are looking at is tried again soon, instead of after half an hour or longer.

The lookup follows your setting for automatic metadata. Needs no newer add-on. Not yet tested on a physical phone. [How it works](docs/technical/priority-execution.md#v0819--every-list-with-posters).

## v0.8.18 — Possible titles of an actor open their normal details (development · build 134)

- **The normal details instead of the short page.** A title that says **Mogelijk beschikbaar** on the page of an actor or maker now opens like every other title of your catalog, with its streams, play button and metadata.
- **Is this the same one?** The question stands at the top, with the poster and year of the title you came from and the reason why it is not certain. After **Ja, dezelfde titel** it counts at once and gets its information. **Nee, een andere titel** keeps it out. You can change your answer there.
- **Most of them need no answer.** The page looks up its possible titles itself, one after the other, like the page of a film series does since v0.8.15. The card says **Controleren…** meanwhile, and the counts follow.
- **Easier to find.** Possible titles have their own heading, between what you have and what you do not have.
- On the short page of a title from a list, the choice now stands above the summary.

The lookup follows your setting for automatic metadata. Needs no newer add-on. Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/cast-and-crew.md#a-title-that-may-be-in-your-catalog).

## v0.8.17 — Subtitles in your language, also when the stream has none (development · build 133)

- **Extra subtitles by themselves.** Does a film or episode have no subtitles in your language, then the Metadata add-on looks for them and StreamCore shows them, on this device and on the TV. When the film is spoken in your language already, nothing happens.
- **Choose with flags.** In the player under **Ondertitels**, on the remote of the TV, and in the three dots of a film or episode: pick languages by their flag, filter on descriptions of sounds, machine translations, parts in another language or one source, and see which release fits your stream best.
- **Without a restart in the player.** Subtitles appear over the picture at once, with their own timing in steps of half a second.
- **Remembered per title**, encrypted on this device. So they work without internet and are not fetched twice.
- **Your preferences** stand under Instellingen → Voorkeuren → **Extra ondertitels**: fetch automatically, descriptions of sounds, machine translations, size and the order of the sources. The languages are those of **Talen en ondertiteling**, now with flags too.

Needs Metadata Companion v0.8.4 with at least one subtitle source switched on there; all of them are off at first. Tested with the invented subtitles of the demo; not yet with a real source, on a physical phone or on a TV. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/extra-subtitles.md).

## v0.8.16 — http or https, always in view (development · build 132)

- **http or https is a choice in front of the address.** Some apps turn http into https when you copy an address. That used to disappear in the hidden field; now you always see which one it is, also for the EPG address. A pasted address sets the choice itself.
- **A message with one tap to correct it** when an https address comes in. It stands out when you allow http, because the two then contradict each other.
- **An http address turns on "Allow unencrypted HTTP" by itself**, so the address and the checkbox always agree.
- **A new source that does not work with https** offers to try http. Nothing changes until you confirm, because your login details then travel unencrypted.

Not yet tested on a physical phone. [How it works](docs/history/catalog-management.md#http-or-https-of-a-source).

## v0.8.15 — Possible films are recognised by themselves (development · build 131)

- **No more opening them one by one.** A film in a series that stood on **Mogelijk beschikbaar** became available only after you had opened or searched for it. The page of a series now does that lookup itself, for all possible films, one after the other. The card says **Controleren…** meanwhile.
- **Its other versions join it**, so you get one film with all versions.
- **The same rules as before.** A film becomes available only when the regular matching is certain. If not, it stays possible and you can choose yourself. A title that turns out to be another film with the same name is let go.

Follows your setting for automatic metadata, and goes after the film that you have open. Needs no newer add-on. Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#a-film-that-may-be-in-your-catalog).

## v0.8.14 — MKV on a TV that does not know MKV (development · build 130)

- **Your phone repacks the film while it plays.** The picture and the sound stay exactly the same; only the file around them changes, from MKV to MPEG-TS. There is nothing to wait for and nothing extra is stored. It works for a film that is ready offline and for a stream of your provider, and jumping keeps working.
- **Recognised and remembered for each TV.** StreamCore asks the TV what it takes, and otherwise tries. What worked is used at once next time. The three dots next to a TV let you choose yourself: recognise automatically, always convert, or do not convert.
- **Subtitles from the film itself.** For a stored MKV, StreamCore reads the subtitles in the language of your player settings (without one: the language of the app) and sends them along, unless subtitles are off or the sound is already in that language. The remote lists all of them; choosing another restarts the film briefly at the same place. Your choice holds for the next episode.
- **Choose the sound on the remote**, for a stored MKV with more than one.
- **The page in the TV browser gets the converted film too**, for an LG TV that is reached that way.
- **The sound in your language first**, as chosen in the player, because a TV often starts with the first one.

Not possible for sound such as DTS or TrueHD, which would have to be made anew; the app says so. Subtitles that are stored as pictures (Blu-ray, DVD) cannot be sent, and those inside a stream of your provider only come along after you store the film. A subtitle file always works. Not yet tested on a physical TV. [How it works](docs/technical/stream-to-device.md#mkv-for-a-tv-that-does-not-know-it).

## v0.8.13 — The TV hears what the film really is (development · build 129)

- **The file itself decides.** A provider can call an MKV file mp4. The player on your phone looks inside, but a TV can believe the name and refuse the film. For a stored film StreamCore now reads the first bytes, and uses the name that the TV has for that kind of file.
- **A clear answer when it does not work.** You see within seconds that the TV gave up, what kind of file it is (picture, size and sound), and how much the TV fetched. Fetched nothing means a network problem; a format that many TVs lack, such as DTS or TrueHD, is named, with the advice to make another version ready.

Made after a first test on an LG TV, which refused a stored film. That this was the cause is not established. [How it works](docs/technical/stream-to-device.md#what-the-tv-is-told).

## v0.8.12 — Every collection once (development · build 128)

- **No more double collections.** After you changed the Metadata add-on, for example from the normal app to its test version, every film series stood in **Collecties** twice. A series now moves along to the add-on in use. Your own order and ignored suggestions move along too.
- **Existing doubles disappear by themselves**, shortly after the update, as soon as the Metadata add-on answers. Nothing has to be cleared.
- **Counts in line.** Under each person in cast and crew the films and series counts now stand under each other, so the row lines up.

Needs no newer add-on. Not yet tested on a physical phone. How it works: [collections](docs/technical/film-series.md#storage) and [cast and crew](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/cast-and-crew.md).

## v0.8.11 — Back home, where you were (development · build 127)

- **Hier verder kijken.** You made a series ready on the tablet and it was watched there. Back home the Offline library on your phone tells where the tablet stopped, and one tap takes it over. Nothing is taken over by itself, because a child may have been watching.
- **What you watched here later stays**, and what was seen stays seen.
- **The language of a trip goes along** to the other device.

Both devices need this version and [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh). An older StreamCore ignores the positions. Not yet tested on two physical devices. [How it works](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/another-device.md).

## v0.8.10 — Your trip fills itself (development · build 126)

- **Vul de reis voor mij.** StreamCore proposes titles until the travel time is covered: what is on the device already, the next episodes and unfinished films, your watchlist and your favourites, in turns. You see the length, the size and why each title is there. Tap a title to leave it out.
- **Altijd drie afleveringen vooruit**, in the three dots of a season. After every episode you watch, the next one is added by itself, also in a hotel. Watched episodes leave the device only when you ask for that.
- **The right sound.** Choose a language for the trip, or set one in the player. A film without that sound is noticed before it is fetched, and another version that has it is offered. When the languages are not known, nothing is asked. The departure check mentions it as well.
- **The trip page follows along** when titles are added while it is open.

Needs Offline Travel Cinema, from build 1; the add-on did not change. Not yet tested on a physical phone with a real provider. [How it works](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/trips.md#a-trip-that-fills-itself).

## v0.8.9 — Film night on the TV (development · build 125)

- **A stored film on the big screen.** Make a film ready during the day and tap **Afspelen op de TV** in the evening. Your phone or tablet gives the film to the TV over your own Wi-Fi. A fault at your internet or provider does not interrupt it, and your account stays free for somebody else.
- **The same remote as always**, with pause, seek, subtitles and the next stored episode. The film goes on where you stopped on this device, and the other way around.
- **Offline takes a step back.** The large button under **Afspelen** is gone. **Offline klaarzetten** and **Klaarzetten op een ander toestel** are in the three dots of a film, a version, an episode or a season. Only a title that is here or on its way shows one quiet line.
- **No cast button for a child** in the kids screen.

The device that keeps the film stays on during the film; its screen may be off. The TV must know the picture and sound format, because nothing is converted. Needs Offline Travel Cinema, from build 1; the add-on did not change. Not yet tested on a physical TV. [How it works](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/film-night.md).

## v0.8.8 — Ready on the tablet, chosen on your phone (development · build 124)

- **Choose on your phone, watch on the tablet.** A film, the next episodes or a whole season: tap **Klaarzetten op een ander toestel** and choose the device. The tablet fetches it itself and reports back what is ready.
- **Your whole trip at once.** From the trip page all titles go to another device in one tap, together with the departure time.
- **Follow it from the couch.** The Offline library shows for each device how far it is. Take a title off the list and fetching stops there; what is ready stays.
- **Only the wish travels.** Which title, which episodes and the trip. No address, password or video. The tablet uses its own source and account.

Needs Synced Devices Mesh on both devices, from build 18, and Offline Travel Cinema on the device that keeps the titles. Neither changed. StreamCore must be this version on both. Not yet tested on physical devices. [How it works](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/another-device.md).

## v0.8.7 — Ready for the trip (development · build 123)

- **Plan a trip, not separate files.** Say when you leave and how long you are on the road. You see at once whether there is enough to watch and whether it fits. What you make available offline from then on comes along by itself.
- **Departure check.** StreamCore plays a piece of the start, the middle and the end of every title from your device, and tells the languages and the length. It also looks at the battery. So you know before you leave, not on the plane.
- **Kids screen.** Only the titles you choose, large, with one button that goes on where your child was. It tells how many episodes still fit before you arrive. Leaving it asks for the screen lock of the device.
- **Back home** you keep everything, or clean up the titles of the trip in one go.

Needs Offline Travel Cinema, from build 1; the add-on did not change. The trip stays on this device, encrypted. Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/trips.md).

## v0.8.6 — Watch without internet (development · build 122)

- **Films and episodes on your device.** With the new, optional add-on [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema) every film and episode gets one button: **Offline klaarzetten**, with the real size beforehand. The same button shows how far it is and when it is ready. A whole season goes in one tap.
- **It plays like always.** StreamCore picks the title on your device by itself and remembers where you were. Without internet it opens on the new **Offline** library.
- **It arranges itself.** It waits for Wi-Fi, continues with the screen off and goes on after an interruption. Watching always comes first on the same account.
- **Your account stays in StreamCore.** The add-on gets the content only, never an address or password, and has no internet access itself.
- **Lokaal bewaren**, off by default: save a title that is ready as an ordinary file, after your screen lock.

Without the add-on nothing changes and nothing is visible. No live TV, protected or segmented streams. Nothing in the existing databases changes. Tested on an Android 14 emulator, not yet on a physical phone. [How it works](https://github.com/onassau/StreamCore-OfflineTravelCinema/blob/develop/docs/features/make-available-offline.md).

## v0.8.5 — Cast and crew with photos (development · build 121)

- **People have a face.** The details of a film or series show cast and crew with a round photo and their role. Somebody without a photo gets initials.
- **See what you have of them.** Under the photo: 🎞️ 3/16 🎬 6/7, so 3 of the 16 films and 6 of the 7 series are in your catalog. Every title counts once, also when somebody both played in it and directed it.
- **Tap a person for all their films and series**, what you have first. A title that you miss opens its own page, for the watchlist.
- **Titles outside your catalog now show their cast** and related titles too.
- **Placeholders keep the row in its place** while names, photos and counts are on their way.
- **Careful with requests and storage.** One request per person, only for people on screen, kept for 30 days as text. Photos share the existing picture cache.

Talk shows, news and titles that are still to come do not count. The metadata cache gets one extra table; nothing existing changes. Needs Metadata Companion v0.8.3 (build 24); with an older one you see names and roles. Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/cast-and-crew.md).

## v0.8.4 — Ratings in your order (development · build 120)

- **Choose which rating counts.** When your add-on offers more than one source, you put them in order under **Metadata ophalen → Beoordelingen**. The first source with a score counts, with its own number of votes and its name. It also counts in filters and suggestions. Lists of the add-on keep their own scores.
- **Paired devices receive the scores too** when you synchronize a film, also without an add-on of their own.
- **Metadata is kept for at most 150 days without a refresh.** After that texts, pictures and scores go, also without the add-on. Your matches, watchlist, favorites and history stay, so a title fills itself again when you see it.
- **One metadata engine** behind the cards, details, background work, upcoming films and film series. They now treat a failure, an unclear answer and your own choice in the same way.

The metadata cache gets one extra table; nothing existing changes. IMDb ratings need Metadata Companion v0.8.2 (build 23). Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/ratings.md).

## v0.8.3 — The TV guide as a timeline (development · build 115)

- **All channels on one timeline.** Channels stay at the left, hours at the top, and a swipe in any row moves all of them. A line marks the time and what is on now is blue. **Nu** brings you back.
- **Tap a programme for its own page**: times, how long it still takes, the description, and what comes next on that channel. Tap a channel to watch it. Something that is over or still to come never looks playable.
- **More from your guide.** Picture, episode title and number, genre and year are kept and shown when your source sends them. Refresh the guide once to see them; what is missing says so.
- **Searching still lists the hits per channel**, starting at what is on now or still comes.
- Holes and overlaps in a guide no longer shift the programmes after them.

No change to the database. Not yet tested on a physical phone. [How the guide works](docs/features/tv-guide.md) · [Release notes](docs/releases/v0.8.3.md).

## v0.8.2 — Clearer search and suggestions, metadata for what you see (development · build 114)

- **A film with several genres appears once in search**, under its main genre. The order of its metadata decides; without metadata, the genre with most versions. Channels and other categories can still repeat it, and browsing without a search stays as it was.
- **Related titles line up**, with the placeholder of the catalog when there is no poster. A film or series that you have gets play and details; one that is missing or only possible gets a magnifying glass. Details open as a full page, and back returns to the title you came from.
- **Metadata for the open page goes first.** The details that you look at take the next turn, then the list on screen, then everything else. An extension that is still busy is waited for instead of counted as a failure, and an uncertain lookup in the background no longer closes the details for five minutes. **Opnieuw proberen** now really tries again.
- **No fixed pause of 1.5 seconds between titles any more.** The request interval still applies.
- **A film that is still to come has its own page.** Tap a film marked *Binnenkort* in a film series or list: the trailer is in front, with the release date, summary, director, cast and more. Nothing about streams, because there are none yet. Put it on your watchlist from there, or search your catalog anyway with the magnifying glass.
- **Placeholders keep every part of that page in its place** and say what is going on: loading, not known yet or not available. The details of a title outside your catalog now also show its poster.

Works with Metadata Companion v0.8.1. Not yet tested on a physical phone. [How priority works](docs/technical/priority-execution.md) · [Upcoming films](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#a-film-that-is-still-to-come).

## v0.8.1 — A smaller app (signed release · build 113)

- **The download is about 20 MB smaller.** The video of the demo provider is no longer in the app. **Demovideo ophalen** under Bronnen fetches it once, or start a demo title and choose *Ophalen en afspelen*. After that the demo plays without internet. Looking around in the demo never needs internet.
- The video goes away together with the demo.
- **A personal note** closes the settings, with a button to the [support page](SUPPORT.md). Voluntary, and it unlocks nothing.

After updating from v0.8.0 with the demo switched on, fetch the video once. Not yet tested on a physical phone. [How it works](docs/guide/demo.md#the-video-is-fetched-on-request) · [Release notes](docs/releases/v0.8.1.md).

Use it together with [Metadata Companion v0.8.1](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.1) and [Synced Devices Mesh v0.8.1](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.1), which are much smaller too.

## v0.8.0 — First start, help and app language (signed release · build 112)

- **App language.** Dutch or English for the whole app, separate from metadata, audio and subtitles. [How it works](docs/guide/language.md).
- **First start.** Choose your language and name, then take a tour with the demo or set it up yourself: everything automatic, bare, or from a file. Add-ons are paired in the same place.
- **Help.** Tap anything and see what it does, as a short story while the rest dims. Start it from the settings or from a details page. [Help and first start](docs/guide/first-start.md).
- **Better defaults.** Swipe 15 titles, MKV information and import diagnostics on, automatic poster matching, processing outside the app, background levels P3 and P4 paused, metadata from 300 ms. Values you chose yourself stay.
- **Judged titles can return** in a swipe after a month, three months or six months.
- **Watchlist notification** is on, and a tap opens the title with the reason.
- **Your own source replaces the demo** after its first successful sync.

The two-device test now gives every app its own certificate, like the released apps, and checks that a counterfeit StreamCore or Mesh is refused. [How the apps trust each other](docs/technical/bundle-knowledge-sync.md#trust).

Use it together with [Metadata Companion v0.8.0](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.0) and [Synced Devices Mesh v0.8.0](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.0). Not yet tested on a physical phone. [Release notes](docs/releases/v0.8.0.md).

## v0.7.11 — One development line (development · build 111)

All separate builds are now one: your own order in film series (v0.7.10), the demo provider (v0.7.9), film series and collections, trailers that open where you choose, and streaming to a TV. Use this build together with Metadata Companion v0.6.2-alpha and Synced Devices Mesh v0.7.0-alpha.

## v0.7.11 — YouTube trailers open where you choose (development · build 111)

YouTube trailers no longer play inside StreamCore. In Metadata Companion v0.5.0-alpha you choose, also during its first setup, whether they may open in the YouTube app or your browser. It is off by default. Leave it off and StreamCore does not show them at all. If you used YouTube trailers before, turn the new choice on once. Trailers from the other sources and your own files still play inside StreamCore, also while swiping.

StreamCore contains no YouTube address and never sees the link. The strict separation between StreamCore and its add-ons is now a written [design principle](AGENTS.md#non-negotiable-architecture). Requires both updates. [How it works and what is not proven](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/trailers.md#youtube).

## v0.7.10 — Your own order in film series (development · build 110)

Next to **Op jaartal** and **Tijdlijn** there is now **Mijn volgorde**. Drag the films, or use the arrows, and the order is saved at once for your profile. Nothing that is fetched can overwrite it. The next film to watch follows it too.

When a film has no place in the timeline yet, the collection suggests one: after the film that came out before it. You accept, place it yourself or ignore it. **Instellingen › Voorkeuren › Filmreeksen** holds the default order, the suggestions, and how often StreamCore looks for new films: off, weekly or monthly.

With Metadata Companion v0.6.1-alpha, timelines are updated without an app update, and a changed timeline arrives within a day instead of a week. Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md).

## v0.7.9 — The demo provider (development · build 109)

A complete, fictional provider is now inside the app. One tap on **Demo provider inschakelen** under Connecties gives you 49 films in 116 streams, 15 series, 14 channels and a guide, in seconds, without an account and without internet. Every feature runs its normal code: bundles of up to six streams, film series by year or by timeline, Smart Play, failover, the Time Machine and swiping together with three demo devices. Every stream plays Big Buck Bunny.

The demo stays a source like any other: switch it off or remove it whenever you like. It sends only what a provider sends. For ratings, actors, film series and trailers, use it with Metadata Companion v0.6.0-alpha, which has its own demo data.

The APK grows by about 22 MB. Not yet tested on a physical phone. [How it works](docs/guide/demo.md) · [The data](Demo-data/README.md).

## v0.7.8 — Film series and collections (development · build 108)

Open a film that belongs to a series and see all its films in order: "Deel 3 van 8". Switch between **Op jaartal** and **Tijdlijn**, the order in which the story takes place. A film that you have opens like any other; one that you miss is dimmed and opens the search with its title filled in. Back returns to where you were.

The film catalog has a new category, **Collecties**: one card per series, with how many films you have and have seen. A collection opens on its own page with your progress, average score, running time and the next film to watch. **Bekijk alles** shows every collection, with filters for number of films, score, popularity, genre, progress, complete series and series with a timeline. The metadata of films in a collection is completed first, with one request per film. The category can be moved or hidden like any other.

Requires Metadata Companion v0.5.0-alpha, which knows the series and the order of their stories. Catalog schema 19 adds three tables. Not yet tested on a physical phone. [How it works](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md).

## v0.7.7 — Streaming over open standards (development · build 107)

Streaming now uses DLNA, the player that most TVs already have, instead of a page in the TV browser. The list therefore shows more than LG TVs. FCast receivers work too, and one button opens Android's own screen sharing (Miracast/WiDi). When a TV cannot fetch a stream itself, your phone passes it on; the app tries this by itself and remembers what worked. Pause, seek, volume, subtitle files and progress work as before. A webOS TV also gets arrow keys in the remote, for the audio tracks and subtitles inside a file.

Google Cast is not included: its receivers load their player from Google, which does not fit Core. Tested with a real DLNA player in software, not yet on a real TV.

## v0.7.6 — Finding the TV (development · build 106)

The first test on a real network found no TV. The app now searches in two ways at once: the question to the whole network, which many routers hold back, and a short greeting to each address next to your phone. When nothing answers, the list shows your phone's address and what to check on the TV.

## v0.7.5 — Stream to your TV (development · build 105)

Tap the cast icon in the player, or **Streamen naar TV** in the menu of a title, and choose your LG TV. The TV asks for permission once and continues where you were. Your phone becomes the remote: pause, seek, volume, subtitles, audio track, next episode and stop. You can add an SRT or WebVTT file and shift its timing. Used TVs are remembered. Your progress returns to the app, and if your phone leaves, the TV plays on.

This is a first test version: it has not run on a real TV yet, and the stream address crosses your own network unencrypted. [How it works and what the limits are](docs/features/stream-to-tv.md).

## v0.7.4 — Swipe together, each on your own device (development · build 104)

Choose the paired devices under *Wie doen er mee?* and press **Uitnodigen**. The others join with one tap and everyone swipes at the same time. The pile holds only titles that everybody can play from the same provider. You see how far the others are, and a title that everybody likes appears at once as a match; who refused what stays hidden until all are done. Your own swipe is always shown and saved first, so the pile never waits for the connection. After a lost connection or a restart the devices continue where they were. Choices travel directly and encrypted between your devices, without titles, provider details or profile names. Requires Synced Devices Mesh v0.7.0-alpha on all devices and one new confirmation there; swiping on one device works without it. No schema change. [Design, rules and evidence](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/swipe-together.md). Physical test open.

Trailers: Metadata Companion v0.4.0-alpha adds YouTube as an optional source, off by default, without its player, account, cookies, ads or scripts. Core is unchanged and still receives only a name and a local stream. [What YouTube sees and what is not proven](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/trailers.md#youtube).

## v0.7.3 — Series on stage, swiping with everything on the card (development · build 103)

A series is now one page: the picture, title and facts, one button that plays the episode you are at, and the seasons as tabs that stay in view. Only the chosen season is listed, starting with the one you are in. Episodes show their number, title, length, summary and progress, and open with the same picture. The swipe page asks only what, who and start; all other choices moved to **Instellingen → Voorkeuren → Swipen**, which the gear in the swipe opens directly. The card shows year, length, seasons, classification, genres, rating, summary and people. A slider sets trailers to play or pause at any moment; it is off by default and trailers have no sound unless you choose it. The pile follows the finger while drawing only, keeps the next cards ready and accepts a quick flick; ratings are saved in the background. Whole series can be swiped the same way as films. No schema change. Physical test open.

## v0.7.2 — For you, with the reason (development · build 102)

A new page, **Voor jou**, suggests titles from your own catalog and says why: suggested by the source of a title you like, the same maker, the same actor or a genre you clearly prefer. It uses the watchlist, favorites and saved metadata. Watched titles count only after you turn that on; swipe ratings never count. Everything is calculated on the device, without network requests. The page can be added as a category and used as a swipe pile or as part of a collection. Physical test open.

## v0.7.1 — Complete seasons and a release calendar (development · build 101)

A series shows how many released episodes your sources have, what is missing per season, when the next one is due and whether another source has the gap. Only a request by you fetches a schedule or reads another source. The release calendar shows films and episodes of what you follow, by day or month. Following series automatically is off by default. Lists can also be filtered by score, length and spoken language. Catalog schema 18 adds two tables. Requires Companion v0.3.0-alpha for schedules. Physical test open.

## v0.7.0 — Discover, collect and swipe (development · build 100)

Lists from outside become a way to look at your own library. Browse public lists, film series and changing selections, add them as a category, and see at once how many titles you can watch: "84 van 120 beschikbaar". Collections stand between your channels and genres; one page orders, hides and edits all of them. The editor combines lists with channels, genres, provider categories, watchlist and favorites, without duplicates. Each rail opens in full and can be swiped, alone or with others who take turns on the same device; StreamCore shows what everybody wants to watch. A title that you cannot play yet can go on the watchlist, with an optional local notification. Available titles are the existing bundles with the same card, details and playback. An import updates availability without fetching lists again, and links you confirm or reject are kept. Lists need Metadata Companion v0.2.0-alpha; own collections and swipe work without it. The extension receives no provider details, streams, catalog, watch history or profile data. Catalog schema 17 and metadata cache schema 6 only add tables. [Design, decisions and acceptance](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/lists.md). Physical test open.

## v0.6.19 — Press synchronize, no questions asked (development · build 99)

Synchronizing a movie from the detail view now works for the metadata a device has, automatic or confirmed. Before, only a manual confirmation counted, and a film that the provider lists without a year could never be confirmed for sharing, whatever the user did. Paired devices receive the recognition, description and artwork. A push replaces automatic matches; a match confirmed by hand on the receiving device stays. Equal listings of one film are updated together. The receiver finds the film in one fast pass over its catalog, so a large catalog no longer runs into the time limit. New option, off by default: **Automatisch synchroniseren** shares all found matches in groups of 64 while StreamCore is open. Playback error HTTP 456 now points to an active VPN, the confirmed cause of the reported error 2004. Requires Synced Devices Mesh v0.6.0-alpha on both devices. [Sync](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/synchronize.md). Physical test open.

## v0.6.18 — Playback, rails and full-screen trailers (development · build 98)

Corrections from the owner's phone test. Channel and genre rails failed on large catalogs: Android repeated the complete query for every 2 MB of results, about twenty times for 100,000 titles, and the 12-second limit was never met. The index is now read in one pass, refreshes adapt to the read time and genre words are evaluated once per category. Playback now follows a provider that hands a stream over between HTTPS and HTTP; without the source's HTTP permission no request is sent over HTTP. Playback identifies itself to the provider like catalog import. A playback error names the HTTP status and a next step, never an address. The reported error 2004 was caused by an active VPN (confirmed after the test). Trailers open full screen, rotate to landscape and have a full-screen button. Physical acceptance pending.

## v0.6.17 — Settings in groups (development · build 97)

Settings are one full screen with seven groups that fold open: profile and privacy, preferences, appearance, metadata/trailers/processes, catalog and recognition, synchronization, and add-ons. Pages slide in horizontally and always have a back button; import/export moved to an icon at the top. The introduction is reduced to the logo and version. Add-on setup is in one place, by function, with a small configured mark and a link to find add-ons on GitHub. All options, defaults and stored values are unchanged. [Rules and checks](docs/technical/settings-navigation.md). Physical acceptance pending.

## v0.6.16 — Cinematic interface (development · build 96)

Artwork now runs full-bleed behind the root bars, search and title information. Movies and series open with a swipeable billboard above edge-to-edge poster rails; details, series and flat lists share the same stage. One near-black theme in every system mode, with the logo's cyan and violet. Page, scroll and parallax are read while drawing, not while composing; decoded posters, backdrops and resolved rail cards stay in bounded RAM, so returning cards appear without a new decode. Nothing new is fetched for a backdrop: only accepted local metadata is used, with the provider poster or brand light as fallback. Profiles that never chose a catalog view now start with channel rails; stored choices are kept. [Scope and checks](docs/technical/cinematic-interface.md). Physical performance acceptance pending.

## v0.6.15 — Private trailers through an extension (development · build 95)

Films and series can show and play trailers supplied by a paired extension, in the embedded player. Core opens no connection to trailer sources: it receives a temporary content stream. Off by default, with separate consent. Source order is respected and failures are shown per source. No YouTube or Google endpoints. Requires Companion v0.1.8-alpha. [Privacy, IPC and coverage](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/trailers.md). Physical UAT pending.

## v0.6.14 — Synchronize movie bundles with paired devices (development · build 94)

One action, "Synchroniseren met apparaten", in the bundle menu and the detail view shares confirmed movie recognition through any installed compatible knowledge capability. Core exports only evidence for a locally confirmed identity, resolves received tokens against its own visible catalog, applies non-conflicting knowledge automatically and protects local confirmations and refusals. Received knowledge keeps its own origin and is never exported as a local confirmation. Requests survive restarts; success is shown only after the receiving Core committed. Fixes confirmations that were not recognized as manual: the external chooser route now verifies the choice through the pinned metadata service and can no longer erase an existing confirmation, and evidence is found on every stream of the bundle in every metadata language. Metadata cache migration 3→4. A two-device end-to-end workflow tests real Core and Mesh APKs. [Scope, policy and tests](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/synchronize.md). Physical Wi-Fi acceptance pending.

## v0.6.13 — Actual scoped knowledge pilot UAT correction (development · build 93)

Physical paired-device UAT reported successful synthetic exchange, persistent epochs, equal Merkle roots, scoped isolation and task reservation/release; real-item overlap also reported success, but the Core did not expose a manual metadata ID. Align the local validation and IPC eligibility predicate; permit explicit pinned-service metadata confirmation directly on the selected physical item (not its bundle representative); verify durable confirmation after guarded cache writes. Legacy chooser payloads, automatic/derived matches, changed or untrusted evidence remain ineligible. No wire or synthetic protocol changes; physical metadata transfer and CI pending.

## v0.6.13 — Actual scoped knowledge pilot (development · build 92)

Owner confirmed real-source import integrity checked and approved proceeding. One explicitly selected unique eligible movie/series; live pinned Binder scope challenge, exact provider and item token, signed metadata-ID observation, encrypted bounded local review candidate and explicitly approved local metadata retrieval using existing guarded cache. No automatic overwrite, catalog replication or credentials. [Pilot](docs/history/real-knowledge-pilot.md). CI and physical acceptance pending.

## v0.6.12 — Foreground catalog discovery and channel editor (development · build 91)

Fix category views indefinitely waiting on the optional background-read gate. Read eligible local locators on a separate cancellable WAL reader; reduce published bundle counts in memory and read poster payloads individually. Add profile-local channel mapping editor with category picker and explicit alias precedence; existing language normalization and genre editor retained. Timeout and retry for category and unavailable card states. CI, signing and physical UAT pending.

## v0.6.11 — Generic knowledge capability IPC pilot (development · build 90)

Owner-only capability discovery, explicit current signer review and host authorization, bounded Messenger STATUS and isolated synthetic receipt delivery; production catalog application stays blocked pending real-source integrity evidence. No add-on is required. [Pilot](docs/history/knowledge-capability-ipc.md). CI and physical acceptance pending.

## v0.6.10 — Catalog discovery rails (development · build 89)

Movies and series: independently remembered flat, channel and genre views; horizontally scrollable bundled poster cards, normalized language/category labels, configurable local genre aliases and unknown-genre fallback. Retains search, physical eligibility and local metadata; works without add-ons. [Scope and validation](docs/technical/catalog-discovery.md). CI, signed publication and physical performance acceptance pending.

## v0.6.9 — Generic extension foundations (development · build 88)

Exact configured DNS hostname matching, keyed opaque provider/item token helpers and intersection validation, plus durable local bundle revision storage with atomic expected-revision checks, no-op detection and permanent retirement. Room migration 15→16 and regression fixtures. These primitives are not yet wired to actual catalog publication or IPC. No real peer data, connection, or catalog synchronization. CI and physical acceptance pending.

## v0.6.8 — Title rule register and detail experience (development · build 87)

Bounded user-defined title patterns with provider language claims, alternate title and year extraction, visual preview; preserve raw physical identity and review decisions. Default-collapsed stream cards, compact preferred languages, other-year catalog candidates, local related-title artwork, measured process queue layout and manual metadata dialog dismissal. Encrypted explicit poster choices for confirmed local versions. [Scope and acceptance](docs/technical/title-rules-detail.md). Physical catalog reindex for custom rules and multi-reference poster matching remain follow-up work. Exact feature push 932c455 passed Android CI #335 and Catalog integration #285; physical acceptance not performed.

## v0.6.7 — Detail MKV inspection and durable matching (signed release · build 86)

Per-stream bounded range/prefix probe, P95 Auto/manual header budget, corrected negative-cache admission and shared search publication. Owner accepted code 85 / Companion code 10 and waived repeated physical UAT after exact green CI; real-provider probe outcome remains unverified. [Scope](docs/technical/metadata-reliability.md). [Signed APK and evidence](docs/releases/v0.6.7.md).

## v0.6.7 — Metadata reliability (development · build 85)

Persistent recent checks across priorities, unchanged poster/bundle evidence reuse, adaptive metadata pacing and retry, opt-in MKV detail inspection, portable settings JSON, terminal placeholders. [Scope and UAT](docs/technical/metadata-reliability.md). CI and physical acceptance pending.

## v0.6.7 — Strict priority arbitration (development · build 82)

Preempt lower-priority enrichment; guaranteed metadata lock release; minimized-only P3/P4 after ten minutes without higher demand; persistent per-priority execution controls. [Scope and UAT](docs/technical/priority-execution.md). Exact CI and owner UAT pending.

## v0.6.7 — Native trailer foundation (development · build 81)

Local content-only trailer playback, optional independent v2 provider readiness, per-profile provider ordering and source opt-ins. Companion 0.1.5-alpha; no external discovery/playback until verified. [Scope and UAT](docs/history/uat-v067-foundation.md). Code 80 Android CI #283 and Catalog integration #233 passed; owner authorized proceeding with trailers, physical UAT not recorded.

## v0.6.6 — Bounded metadata and cumulative terminal (development · build 80)

Independent phase timing, ten-second mutex acquisition limits, shared retry suppression, optional Companion API attempt/remaining/status/cooldown diagnostics and conservative local pacing; cumulative persistent terminal filters and four-stop opacity slider, muted green language badges. Companion 0.1.4-alpha uses the existing optional v2 IPC fields. [Scope and UAT](docs/history/uat-v066-build80.md). Exact CI and owner UAT pending.

## v0.6.6 — Language badge integration correction (development · build 79)

Code 78 Android CI passed; device integration failed two existing stream-card UI checks because the intentional badge presentation replaced the old concatenated text. Keep language labels inline with wrapping badges; identify actual audio/subtitle groups and assert their displayed values while retaining playback, review and disclosure checks. Add observed-original versus provider-claim regression coverage. Exact code 79 CI and physical acceptance pending.

## v0.6.6 — Poster comparison state lint correction (development · build 78)

Code 77 Android CI failed Compose state-producer lint. Use lifecycle-scoped LaunchedEffect with explicit mutable state for source lookup, handling optional-source failure. Keep the two-poster comparison and all process diagnostics. Code 78 exact CI and physical acceptance pending.

## v0.6.6 — Live process diagnostics and acceptance refinements (development · build 77)

Bounded real-process terminal, progressive transparency and independent view/execution controls; shared automatic back-off, detail mutex release during review and stable decoded posters. Restore filter button, language badges, original audio label and current/candidate poster comparison; ambiguous same-title results are no longer recommended by recency. [Scope and acceptance](docs/history/uat-v066-build77.md). Exact CI and physical acceptance pending.

## v0.6.6 — Native query nullability CI correction (development · build 76)

Code 75 Kotlin compilation rejected the nullable framework path and null edit-table argument. Normalize the path and supply an empty edit-table name for the read-only query; no change to SQL, timeout or UI scope. Code 76 exact CI and physical acceptance pending.

## v0.6.6 — Independent read-only catalog connection (development · build 75)

Code 74 passed debug build, lint and unit tests but still timed out in the concurrent-writer device test. File-backed physical paging now opens an independent native read-only SQLite handle (WAL committed snapshot), retaining parameter binding and exactly the Room-validated predicates. In-memory test databases retain the existing fallback. The unchanged timeout gate now reports whether writer entry or physical append timed out. Physical-first rendering and child chrome from code 74 retained. CI and owner acceptance pending.

## v0.6.6 — Physical-first catalog and child navigation (development · build 74)

Code 73 failed lint (restricted Room observer) and the concurrent-writer device regression. Use public observer lifecycle and a bound framework WAL read of the same Room-validated physical window SQL. Render physical rows before starting Seamless projection. Hide both root bars on back-navigation screens, and expose separate P0–P4 process visibility steps plus a pinned settings shortcut. [Scope and validation](docs/history/uat-v066-build74.md). Exact CI and owner UAT pending.

## v0.6.6 — Catalog availability CI correction (development · build 73)

Correct the Room observer constructor exposed by code 72 CI; skeleton now uses the same adaptive grid and expanded row layout as the catalog. An empty Seamless projection falls back to the physical page. Code 72 CI failed at compilation; code 73 acceptance pending.

## v0.6.6 — Count-free catalog and retained pages (development · build 72)

Code 71 physical UAT still reported empty Movies and disappearing Series. Replace browse paging with independent bounded physical SQL windows, narrow-key sorting, committed-generation invalidation, WAL, per-category retained paging flows and density-aware loading placeholders. Defer optional alias/count workloads and retain valid filter tokens. New 100k, concurrent-writer and refresh UI regressions. [Scope and acceptance](docs/history/uat-v066-build72.md). Exact CI and physical acceptance pending.

## v0.6.6 — Catalog availability build fix (development · build 71)

Code 70 Android CI stopped at Kotlin compilation due to an import after a top-level declaration in the optional-read gate. Move the declaration below imports; no functional change. Exact code 70 [Android CI](https://github.com/onassau/StreamCore/actions/runs/50871022743) failed; code 71 CI and physical acceptance pending.

## v0.6.6 — Catalog availability and process queue (development · build 70)

Owner code 69 UAT blocker: defer optional reads and yield matching during the first physical page for Movies/Series/TV; remove unnecessary manual-order joins for standard sort, avoid restarting category sweep cursors on navigation, and preserve established priority rules. Shared exact-title/year matching and missing original-poster retrieval in details. Animated, locally configurable process queue overlay uses actual bounded queue counts and import progress, no fabricated total. [Technical scope and UAT](docs/history/uat-v066-build70.md). Android CI and physical acceptance pending.

## v0.6.6 — Search suggestion state lint fix (development · build 69)

Code 66 Android lint rejected the nested produceState for search suggestions. Use explicitly scoped remembered state and a cancellable LaunchedEffect instead. Includes code 65–68 changes and locator-bound regression test. CI and physical acceptance pending.

## v0.6.6 — Refresh cache regression contract (development · build 68)

Code 65 device integration failed one existing assertion expecting unchanged original image evidence to expire on generation change. The new explicitly requested contract tests encrypted opt-in evidence surviving an identical refresh, changed artwork invalidating the match, and removed rows being pruned. Existing negative review and year conflict assertions remain. Includes all code 65–67 feedback changes. CI and physical acceptance pending.

## v0.6.6 — Keep unchanged matching publications on refresh (development · build 67)

During transactional catalog activation, compare existing keyed payload fingerprints and raw identity fields. Invalidate only title buckets with new, removed, changed or unverifiable source rows, then rebind unchanged publications to the new catalog stamp atomically. Previously accepted compatible possible poster matches remain published after an unchanged refresh; source scope, review decisions and generation guards still apply. CI and physical acceptance pending.

## v0.6.6 — Search review attachments and strongest reference first (development · build 66)

Follow-up to code 65: prefer compatible poster clusters over isolated outliers in background metadata lookup; attach unique unresolved possible peers already present in the filtered search page under a confirmed group without counting them as confirmed. Click opens the group detail for the existing review workflow. Explicitly rejected, conflicting or ambiguous-host candidates remain separate. CI and physical acceptance pending. See [UAT scope](docs/history/uat-v066-build65.md).

## v0.6.6 — UAT feedback, catalog priority and minimized metadata (development · build 65)

Durable publication lease and reusable original poster evidence; detail priority, viewport lookahead and active category sweep. Match suggestion artwork and actions, collapsed library filters and confirmed movie history grouping, shared card transitions, opt-in minimized metadata through existing WorkManager. See [implementation and physical UAT checklist](docs/history/uat-v066-build65.md) for boundaries and outstanding items. CI and physical acceptance pending.

## v0.6.6 — Single match warning and build-specific debug artifacts (development · build 64)

Fix duplicate possible/review/rejected match warnings when stream details are expanded; warnings remain visible in compact mode and UI assertions remain intact. CI names the debug artifact and contained APK from the validated APK manifest versionName and versionCode (e.g. StreamCore-v0.6.6-b64-debug-apk.zip and StreamCore-v0.6.6-b64-debug.apk). No change to signed release or companion naming. New naming and device regressions; CI and physical acceptance pending.

## v0.6.6 — Physical UAT refinements (development · build 63)

Prioritize physical paging over optional identity work; sample grouping and language summaries rather than rerunning SQL for each publication. Compact original-provider artwork stream cards, poster progress, toggleable details, measured video codec and bounded language-choice bonus with preference-compliant streams ranked ahead of noncompliant streams. Explicit provider audio/subtitle suffixes are lower-confidence hints. Preserve library-shortcut return navigation, guarded root exit, settings header and nested navigation, singleton profile suppression. Help and walkthrough added to roadmap. No schema or add-on change. [Android CI](https://github.com/onassau/StreamCore/actions/runs/50799875887) passed; [Catalog integration](https://github.com/onassau/StreamCore/actions/runs/50799875853) failed on 7ca3361aa58a7ec6e0207c3fcd40de11574b30f6 because the expanded stream card rendered its match warning twice (one failed device test). Superseded by code 64.

## v0.6.6 — Automatic metadata lookup parity and search clear (development · build 62)

Code 61 Android CI passed; device gate failed one existing card accessibility action test (missing explicit favorite label). Restored the action description rather than changing the test. Automated visible, detail and background metadata paths now share year-relaxed retrieval with unchanged original constraints, explicit poster completion, and guarded full-poster corroboration for known title cleanup. Visible-card work retains source/language/consent and cache compare-and-set safety. Consistent clear action in all Core search fields. New matching and search UI regressions; no schema or add-on change. Exact source [083ea8d](https://github.com/onassau/StreamCore/commit/083ea8d32dd1fa672490571d90e6f864abe672eb): [Android CI #252](https://github.com/onassau/StreamCore/actions/runs/50762763525) and [Catalog integration #202](https://github.com/onassau/StreamCore/actions/runs/50762763583) fully green (85/85 device tests, debug and optimized release gates). [Installable debug UAT APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50762763525/artifacts/17421943622) · [integration reports](https://github.com/onassau/StreamCore/actions/runs/50762763583/artifacts/17421571706). Physical acceptance pending; no merge to develop or next version start. See [automatic lookup](docs/technical/intelligent-search.md#code-62--automatic-lookup-parity-and-clear-search).

## v0.6.6 — Canonical cross-title identities and shared media cards (development · build 61)

Owner UAT on code 59 revealed title-language fragmentation after manually approving the same metadata ID, and divergent compact card actions. Code 61 publishes stable opaque canonical IDs across independently verified title buckets with matching year and namespace; only currently validated members participate. Search matches select a logical card while other filters and source visibility continue to constrain its variants. Known explicitly delimited language prefixes may be cleaned for automatic lookup without rewriting raw identity; visible singleton work and partially linked buckets receive bounded automatic evidence processing. Shared compact list/grid card actions and Time Machine navigation, vote counts only in details. No database migration or add-on change. [Android CI](https://github.com/onassau/StreamCore/actions/runs/50759864010) passed; [integration](https://github.com/onassau/StreamCore/actions/runs/50759864007) failed 1 of 84 device tests on 815a668 (favorite action label); superseded by code 62, not released for physical acceptance. See [matching](docs/technical/automatic-poster-matching.md#code-61--cross-title-canonical-identities) and [search](docs/technical/intelligent-search.md).

## v0.6.6 — Stable search and group metadata cross-check (development · build 60)

Owner UAT: three language variants grouped; metadata still ambiguous, Conan search repeatedly blanked, clearing search slow. Atomic incremental alias snapshots, short typing debounce, scoped cached browse pager, no redundant physical count in Seamless, grouped count deferred. Explicit artwork replies and confirmed original-poster cross-check, exact competitor diagnostics, duplicate detail-row defense and visible build code in settings. No schema or add-on change. Exact source [2bfa832](https://github.com/onassau/StreamCore/commit/2bfa83250a87eab5f9db515933abfb426a69cf07): [Android CI #249](https://github.com/onassau/StreamCore/actions/runs/50755312871) and [Catalog integration #199](https://github.com/onassau/StreamCore/actions/runs/50755312842) passed, including applicable debug, optimized non-debug and device gates. [Installable debug UAT APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50755312871/artifacts/17417883924) · [integration reports](https://github.com/onassau/StreamCore/actions/runs/50755312842/artifacts/17418680978). Physical acceptance pending; no merge to develop or v0.6.7 start. [Design and checks](docs/technical/intelligent-search.md#code-60--search-stability-and-latency).

## v0.6.6 — Canonical matching across metadata languages (development · build 59)

Extends code 58 with independent evidence across all metadata languages; conflicting automatic IDs are corrected without copying a description into the wrong locale. Preserve manual/legacy decisions, shared local queue, foreground-only authorized evidence requests and retraction on manual rejection. Background work must not consume unexamined catalog sweep tasks. Exact tested source [f252f28](https://github.com/onassau/StreamCore/commit/f252f28aefc72d8564c4f2b4a06fa110331a11e3): [Android CI #247](https://github.com/onassau/StreamCore/actions/runs/50693515037) and [Catalog integration #197](https://github.com/onassau/StreamCore/actions/runs/50693515064) both passed. All applicable gates, optimized unsigned non-debug variant and 83 API 29 instrumentation tests passed. [Installable debug UAT APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50693515037/artifacts/17394180755) · [integration reports](https://github.com/onassau/StreamCore/actions/runs/50693515064/artifacts/17393745652) · [unsigned non-installable release candidate](https://github.com/onassau/StreamCore/actions/runs/50693515037/artifacts/17393234466). Physical acceptance on owner device remains pending; no merge to develop or v0.6.7 start.

## v0.6.6 — Universal local matching (development · build 58)

Moves reconciliation out of details into the existing foreground/index worker and optional local background queue. Incremental cross-provider normalized-title buckets, original poster evidence, stable logical identities on expansion, independently ranked provenance, guarded correction of automatic matches, and retraction of derived copies when their supporting group breaks. Hand-confirmed and unclassified legacy matches remain protected; ambiguous identities and explicit rejection remain blocked. No Room schema change. New synthetic unit/device regressions. [Architecture and limits](docs/technical/automatic-poster-matching.md#v066-code-58--universal-local-reconciliation). Code 57 exact push [Android #245](https://github.com/onassau/StreamCore/actions/runs/50690307464) and [integration #195](https://github.com/onassau/StreamCore/actions/runs/50690307408) passed; Code 58 exact source 4930526 passed [Android #246](https://github.com/onassau/StreamCore/actions/runs/50693087952) and [integration #196](https://github.com/onassau/StreamCore/actions/runs/50693087950); superseded by code 59 for physical acceptance.

## v0.6.6 — Automatic poster decisions & compact Time Machine (development · build 57)

Owner feedback: possible poster evidence can confirm compatible groups; direct shared strong-reference star allowed, arbitrary chains/conflicts still blocked. Distinct best exact-title visual metadata candidate may be selected automatically; strong wins over possible, and missing different-year competitors only after prefetch. Reuse trusted fresh metadata for confirmed poster peers within active filters, with current group/identity revalidation and absent-target CAS; no watch-state transfer. Matching explanation in the details overflow. Compact Time Machine cards, two/three grid columns, distinct list heights, action overflow, theme badges. PMII algorithm 4; Room 15 unchanged. Build 56 exact feature push [Android #244](https://github.com/onassau/StreamCore/actions/runs/50681024079) and [integration #194](https://github.com/onassau/StreamCore/actions/runs/50681024044) passed. Code 57 CI and physical acceptance pending.

## v0.6.6 — Catalog Time Machine day view (development increment · build 56)

Content-first day selector, distinct retained visible physical records per action (not inferred logical works), independently scoped activation filter, owner diagnostics for generic source changes and known date-only churn; new/returned provider language hints with local profile preference annotations. Room 15 unchanged; no destructive history reclassification. [Scope and remaining title-level work](docs/technical/catalog-time-machine.md). Feature implementation and CI pending physical acceptance. Code 55 integrated push [Android #242](https://github.com/onassau/StreamCore/actions/runs/50678799131) and [integration #192](https://github.com/onassau/StreamCore/actions/runs/50678799113) passed on `ddcac2d`.

## v0.6.6 — Title and language recognition (development increment · build 55)

Conservative local title interpretation, explicit provider language claims, reversible owner-approved title rules and complete eligible-group language summaries for large cards. Room 15 unchanged. [Specification and diagrams](docs/technical/title-language-recognition.md). [Initial Android CI #238](https://github.com/onassau/StreamCore/actions/runs/50674522794) failed on Compose lint (state assignment); [integration #188](https://github.com/onassau/StreamCore/actions/runs/50674522687) passed. [Android CI #239](https://github.com/onassau/StreamCore/actions/runs/50675868125) still rejected the producer state assignment. Replace produceState with scope-keyed remembered state and LaunchedEffect, clearing stale suggestions and propagating cancellation without lint suppression. Repeat CI and physical acceptance pending.

## v0.6.6 — Intelligent catalog search (development increment · build 54)

Order-independent, accent-insensitive token matching; exact active-row search aliases from retained and reconciled local metadata evidence. Shared catalog count, paging, grouping and detail eligibility. [Search behavior and limits](docs/technical/intelligent-search.md). [Android CI #235](https://github.com/onassau/StreamCore/actions/runs/50671425853) and [integration #185](https://github.com/onassau/StreamCore/actions/runs/50671425884) green on 8d2027b; [PR #19](https://github.com/onassau/StreamCore/pull/19). Physical acceptance pending.

## v0.6.6 — Compact Core presentation (development fix · build 53)

Poster progress overlay, vertical list controls, history artwork, compact playback actions and match dialog, fullscreen artwork and owner-controlled screen capture. [Feedback register and remaining scope](docs/history/feedback-2026-12-20.md). [Android CI #232](https://github.com/onassau/StreamCore/actions/runs/50667480237) and [integration #182](https://github.com/onassau/StreamCore/actions/runs/50667480259) green at 5c83f7e; [PR #18](https://github.com/onassau/StreamCore/pull/18). Physical acceptance remains open.

## v0.6.6 — Local movie catalog audit (development fix · build 52)

Owner-only, read-only per-source active catalog check with exact endpoint alias counts, same-title/different-endpoint candidates, title filter and bounded examples. No provider traffic, URL export or state changes. [Scope and remaining acceptance](docs/technical/stream-import-integrity.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50664827003) and [integration](https://github.com/onassau/StreamCore/actions/runs/50664826972) green on c098cba; merged via [PR #17](https://github.com/onassau/StreamCore/pull/17). Real-source verification remains open.

## v0.6.6 — Stream import integrity (development fix · build 51)

Exact scoped movie endpoint admission before portion quota, legacy alias diagnostics and distinct endpoint candidate counts. [Root cause, limitations and mandatory pre-add-on gate](docs/technical/stream-import-integrity.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50635477986) and [integration](https://github.com/onassau/StreamCore/actions/runs/50635477944) green on 85acabd; real source investigation and legacy reconciliation open. No signed release or family increment included.

## v0.6.6 — Personal / User Profiles (development · build 50)

Local profiles with persistent selection, isolated library, progress, history, series state and preferences; shared catalog and independently granted source management. No account or add-on. [Specification](docs/technical/local-profiles.md). CI pending; no PIN, destructive profile removal, physical UAT or signed release.

## v0.6.5 — Catalog Time Machine (development · build 49)

Atomic local catalog deltas by successful source/type activation, cumulative portions, day/session navigation, existing four display modes and library actions, unavailable tombstones, adjustable retention and opt-in per-source/type startup sync. Room 14→15. [Specification](docs/technical/catalog-time-machine.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50621823060) and [integration](https://github.com/onassau/StreamCore/actions/runs/50621823035) green on d8cbcac; owner authorized proceeding without physical UAT. [PR #14](https://github.com/onassau/StreamCore/pull/14) merged into develop at 5dbdf46, [Android CI](https://github.com/onassau/StreamCore/actions/runs/50627035497) and [integration](https://github.com/onassau/StreamCore/actions/runs/50627035513) green. No release.

## v0.6.4 — My Library (development · build 48)

Profile-scoped local library: Continue Watching, Watchlist, Favorites, Recently Watched, Watched; explicit recovery of old favorite references, current catalog eligibility and paging. Player stream information shows original provider title, group, verified numeric provider ID where available, local reference and redacted URL origin. [Specification](docs/technical/my-library.md). Foundation CI green at 2558f26; owner authorized proceeding without physical UAT. [Code 45 Android CI](https://github.com/onassau/StreamCore/actions/runs/50563870657) and [integration](https://github.com/onassau/StreamCore/actions/runs/50563870621) green at cd3a56b. Owner feedback correction code 48: protected scrollable original URL and exact local comparison; four display modes for Library and episode lists; compact actions, episode detail and preserved navigation; independently labeled provider and metadata posters. Correction [Android CI](https://github.com/onassau/StreamCore/actions/runs/50592927165) and [integration](https://github.com/onassau/StreamCore/actions/runs/50592927174) green at 9cd7a60; owner authorized proceeding without physical UAT.

## v0.6.3 — Series Intelligence (development · build 44)

Physical series and episode identity, season/series progress, next unambiguous unwatched episode, bounded encrypted observation history and newly observed available episodes. [Specification](docs/technical/series-intelligence.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50559954398) and [integration](https://github.com/onassau/StreamCore/actions/runs/50559954414) green at `9d2baff` (code 44); [debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50559954398/artifacts/17338782651). Physical UAT not performed; owner authorized the Core foundation.

## v0.6.2 — Watch State & History (development · build 43)

Local versioned encrypted watch state, actual playback completion, recent playback, manual watched/unwatched, per-stream reset/delete tombstones, persistent history setting and movie catalog watch filter. No series aggregation or external transport. [Specification](docs/technical/watch-state-history.md). Owner explicitly authorized proceeding without physical UAT of v0.6.1; that UAT remains unperformed, not passed. [Android CI](https://github.com/onassau/StreamCore/actions/runs/50558363261) and [integration](https://github.com/onassau/StreamCore/actions/runs/50558363265) green at 0e7a58a; [test APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50558363261/artifacts/17338546613). Owner authorized proceeding without physical UAT.

## v0.6.1 — Seamless Failover (development · build 42)

Persistent opt-in, bounded same-stream retry, confirmed in-scope movie alternative after release, fresh account and actual paused timeline verification; uncertain timelines require explicit choice. No recursive failover or cross-episode transfer. [Specification](docs/technical/seamless-failover.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50556483228) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/50556483311) passed on [exact application source d0a9094](https://github.com/onassau/StreamCore/commit/d0a90947b4e902bb4d75c33b27452ad730fd15fc); [StreamCore Test APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50556483228/artifacts/17337761762). Full physical acceptance is pending. No new signed release.

## v0.6.0 — Playback Continuity (development · build 41)

Local encrypted profile-scoped checkpoint, duration and last playback per physical stream; Continue Watching, restart/resume, progress bars and centralized persistent toggle. Non-destructive catalog schema 12→13; legacy positions retained and lazily promoted. No cross-version transfer or mandatory add-on. [Specification](docs/technical/playback-continuity.md) · [Roadmap](docs/development/personal-library-roadmap.md). Initial code 40 passed [Android CI](https://github.com/onassau/StreamCore/actions/runs/50550737305) and [integration](https://github.com/onassau/StreamCore/actions/runs/50550737328). Owner feedback: code 41 removes progress stop markers, shows per-stream details, adds cumulative portion imports (500 new IDs per selected kind), short default source names and cancellation cleanup. Code 41 initial [Android CI](https://github.com/onassau/StreamCore/actions/runs/50554756453) failed on one indentation lint error; [device integration](https://github.com/onassau/StreamCore/actions/runs/50554756451) passed. Corrected indentation without changing behavior or suppressing lint; corrected code 41 [Android CI](https://github.com/onassau/StreamCore/actions/runs/50555284965) and [integration](https://github.com/onassau/StreamCore/actions/runs/50555285006) green on 8f0b7c7; owner authorized next increment, detailed physical UAT not recorded. Latest official APK remains v0.5.15.

## v0.5.15 — Automatic Poster Matching · 2026-12-19

**Signed alpha · versionCode 39** · [Release and checksums](https://github.com/onassau/StreamCore/releases/tag/v0.5.15) · [APK](https://github.com/onassau/StreamCore/releases/download/v0.5.15/StreamCore-v0.5.15.apk) · [Detailed notes](docs/releases/v0.5.15.md)

### Changes since the previous signed release
- Local PMII and Seamless grouping with individual stream review, optional poster matching (Off / Observe / Automatic), tolerant inset alignment and whole-bucket cross-checks of existing confirmed groups. Explicit rejections, conflicts and missing evidence block automatic merging.
- Four catalog layouts, independent bundling and smart playback switches, optional scoring profiles and ordered audio/subtitle preferences; manual per-stream playback remains available.
- Persistent catalog filters and in-memory back navigation to the previous detail/episode/catalog anchor.
- Optional generic metadata IPC, pairing/status before import and visible-card enrichment restored across all four modes. PMII settings/stats collapsed, adjustable derived-storage budget and optional background processing.
- Catalog database migration 11→12 adds encrypted derived poster evidence; code 39 regenerates old fingerprints lazily without changing original streams or review decisions.

### Verification
[Exact source 3f6028f](https://github.com/onassau/StreamCore/commit/3f6028f3b53d7174486d2f2d27ec28e17c8ae973) · [Android CI #175](https://github.com/onassau/StreamCore/actions/runs/50533229382) · [Integration #125](https://github.com/onassau/StreamCore/actions/runs/50533229362) · [Signed release #2](https://github.com/onassau/StreamCore/actions/runs/50534562633). Build, sign, emulator upgrade from v0.4.3 and publication passed. Full physical acceptance of code 39 is not recorded. No new companion APK released.

### Earlier development checkpoints

**Core v0.5.15 · versionCode 38 · acceptance fix**. Bounded detail poster discovery, visible metadata enrichment restored across all four modes, metadata pairing/status before import. [Android CI #171](https://github.com/onassau/StreamCore/actions/runs/50519369882), [integration #121](https://github.com/onassau/StreamCore/actions/runs/50519369860), [test ZIP](https://github.com/onassau/StreamCore/actions/runs/50519369882/artifacts/17322123557) passed on 2fe258b. Owner found poster expansion issue; superseded by code 39.

**Core v0.5.15 · versionCode 37 · Automatic Poster Matching**. Native local poster fingerprints, opt-in shadow and automatic modes, evidence-aware PMII, metadata suggestions and safe selection, Room migration 11→12. [Scope and validation](docs/technical/automatic-poster-matching.md). [Android CI #170](https://github.com/onassau/StreamCore/actions/runs/50510011279) and [integration #120](https://github.com/onassau/StreamCore/actions/runs/50510011310) passed; [historical test ZIP](https://github.com/onassau/StreamCore/actions/runs/50510011279/artifacts/17319185942). Owner found regressions; superseded by code 38.

**Core v0.5.14 · versionCode 36 · settings consolidation fix**. One local stream matching (PMII) switch, independent bundling, smart playback and language settings. Same semantic version; new Android build code. [Android CI #169](https://github.com/onassau/StreamCore/actions/runs/50505267983) and [Integration #119](https://github.com/onassau/StreamCore/actions/runs/50505267914) passed; physical acceptance pending.

**Core v0.5.14 · versionCode 35 · Catalogus tweaks · historical test build**. Four compact catalog modes, independent feature switches, audio/subtitle fallback preferences and in-memory return navigation. [Scope and acceptance](docs/history/catalogus-tweaks.md). Both applicable CI workflows passed; physical acceptance pending; no new signed release.

[StreamCore Test APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/50503196545/artifacts/17316141072) · [Android CI #167](https://github.com/onassau/StreamCore/actions/runs/50503196545) · [Integration #117](https://github.com/onassau/StreamCore/actions/runs/50503196551) · [Tested commit 4ef3ae8](https://github.com/onassau/StreamCore/commit/4ef3ae86e466784e871cc5e97c39d7c8e1fcc309)

**Core v0.5.13 · versionCode 34 · ready for device testing**. Keep the existing app installed. Use **StreamCore Test** for side-by-side testing. [Smart Playback](docs/technical/smart-playback.md) uses your preferred languages and past playback to recommend a version. You can still pick one yourself. All 60 Android integration tests passed. [Physical acceptance](docs/technical/smart-playback.md#acceptance-on-a-device) is still open.

[Test APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/50463479232/artifacts/17300301820) · [Android CI #164](https://github.com/onassau/StreamCore/actions/runs/50463479232) · [Integration #114](https://github.com/onassau/StreamCore/actions/runs/50463479204) · [Tested commit 4f535c3](https://github.com/onassau/StreamCore/commit/4f535c36fec0f2f984654f2b10456b17e86b6247)

[Official signed release](https://github.com/onassau/StreamCore/releases/latest) · [v0.5.12 release notes](docs/releases/v0.5.12.md) · [Physical acceptance 9/9](docs/history/uat-v0512-2026-12-18.md)

**Core v0.5.12 · versionCode 33.** [Android CI #150](https://github.com/onassau/StreamCore/actions/runs/50326340195) and [integration #100](https://github.com/onassau/StreamCore/actions/runs/50326340127) verified [9b4e7e3](https://github.com/onassau/StreamCore/commit/9b4e7e3ba0010b6e4685f50b79101232cd2ad99d). Ordinary CI ZIPs are temporary development artifacts. A signed APK appears only after release verification. Historical statuses refer to the specific increment.

| Version | APK | Focus | Highlights |
| --- | --- | --- | --- |
| v0.1.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49418192456/artifacts/16822107264) | First working app | Initial player and provider setup |
| v0.1.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49421032183/artifacts/16825371661) | Sync fix | Streaming and catalog stability hotfix |
| v0.2.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49423092653/artifacts/16826460199) | Fast library | Background sync, live counters, database and paging |
| v0.2.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49426531185/artifacts/16827297535) | Stability ✅ | EPG works; 13/13 focused device tests passed |
| v0.3.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49433809630/artifacts/16831235139) | Better player | Audio/subtitle tracks, gestures, fullscreen, next episode; UAT accepted with diagnostics follow-up |
| v0.3.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49440297855/artifacts/16833248892) | Player fix ✅ | Separate Stream panel, improved diagnostics; CI and device acceptance passed |
| v0.3.2 | [Download](https://github.com/onassau/StreamCore/actions/runs/49444117322/artifacts/16834193511) | Fullscreen fix ✅ | Automatic immersive landscape; manual fullscreen in portrait; CI passed |
| v0.4.0 | [Download](https://github.com/onassau/StreamCore/actions/runs/49448722324/artifacts/16838055023) | Catalog management ✅ | Sorting, searchable groups, country visibility, selective sync, new icon; CI passed |
| v0.4.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49453355743/artifacts/16839047312) | Region hierarchy & ordering ✅ | Region recognition, expandable headers, direct visibility toggles and custom country/group/channel order; CI passed |
| v0.4.2 | [Download](https://github.com/onassau/StreamCore/actions/runs/49455025170/artifacts/16839258741) | Grid view ✅ | Adaptive list/grid, three densities, provider artwork, favorites; CI passed |
| v0.4.2.1 | [Download](https://github.com/onassau/StreamCore/actions/runs/49458888423/artifacts/16842018450) | Cleaner catalog ✅ | Default newest added, expandable country picker, bulk selection, collapsible search filters, settings menu; CI and integration passed |
| v0.4.3-alpha | [Download](https://github.com/onassau/StreamCore/actions/runs/49466568105/artifacts/16845427223) | Smart search & navigation ✅ | Normalized search, year/recent filters, EPG programme search and region filters, multilingual collapsible seasons; CI passed |
| v0.4.3 | [Signed APK](https://github.com/onassau/StreamCore/releases/download/v0.4.3/StreamCore-v0.4.3.apk) | First non-debug release ✅ | 5,039,231 bytes; versionCode 13; R8 optimization; pinned certificate and emulator installation passed; [release evidence](https://github.com/onassau/StreamCore/actions/runs/49534504811) |
| v0.4.4 | [Accepted debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49540487960/artifacts/16881430563) | Owner accepted (not signed/published) | CI/integration passed; owner accepted v0.4.4 on 2026-12-15; detailed device tests not recorded |
| v0.5.0-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49564953177/artifacts/16893074668) | Verified development preview | Core metadata protocol and local cache; accepted artwork compatibility; isolated review-only metadata adapter; CI and integration passed at e5adfa1; no signed release or active live external lookup |
| v0.5.0-alpha.2 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49571659445/artifacts/16897776037) | Core neutrality & metadata settings | Neutral UI labels, language preferences, confirmed global cache reset and automated source/dependency/APK checks; both workflows passed |
| v0.5.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49574220036/artifacts/16897818025) | Rich Visual Library | Cached enriched title, year, rating, votes, bounded local poster and provider fallback; both workflows passed |
| v0.5.2-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49574247006/artifacts/16897422394) | Media Detail Pages | Android CI and integration passed on [c0c3350](https://github.com/onassau/StreamCore/commit/c0c335008411d9ae2e47d85a9d8ecb22eb369d9c); no signed release or physical UAT acceptance |
| v0.5.3-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49583969453/artifacts/16902429745) | Advanced Metadata Filters | Android CI and integration passed on [2c3988a](https://github.com/onassau/StreamCore/commit/2c3988ad6767cacf012a03d840905439ce2100a5); no signed release or physical UAT acceptance |
| v0.5.4-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49585926319/artifacts/16902806963) | Extended Metadata | Android CI and integration passed on [78f2aa0](https://github.com/onassau/StreamCore/commit/78f2aa05f3a588d23662e1401d731b669b9d4619); no signed release or physical UAT acceptance |
| v0.5.5.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49607974473/artifacts/16913911732) | Media Identity Normalization | Both CI workflows passed; physical UAT pending |
| v0.5.5.2-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49612311762/artifacts/16915871131) | Headless IPC v2 | Both workflows passed; paired UAT pending |
| v0.5.5.3-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49640538607/artifacts/16929190711) | Intelligent Matching & Poster Prefetch | Both workflows passed; physical UAT pending |
| v0.5.5.3-titleexp.1 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528) | Experimental clean titles | Both workflows passed; 7/8 device checks passed, TV/EPG open |
| v0.5.5.4-alpha | CI failed | Playback-first Media Details | Duplicate Kotlin trackLanguage overload |
| v0.5.5.4.1-alpha | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49656714205/artifacts/16935118991) | Compile repair and accepted clean titles | Both workflows passed at a706561; physical UAT pending |
| v0.5.6 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49670747200/artifacts/16941402335) | Progressive Media Identity Index | Both workflows passed at 24d5ad1; UAT pending |
| v0.5.7 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49677454396/artifacts/16944328909) | Grouped Catalog & Stream Selection | Both workflows passed at 27aa496; UAT pending |
| v0.5.8 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49684888562/artifacts/16948825398) | TV Navigation, Immersive Details & Import Diagnostics | Both workflows passed at f047f07 |
| v0.5.9 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16950822095) | Configuration & Resource Management | Both workflows passed at 4902ca8 after Room return-type repair; temporary grouping modes, soft budget, statistics, background work and stale metadata; physical UAT pending |
| v0.5.10 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16966728636) | Integration & Acceptance | Full CI and 52 instrumentation tests passed at 2baea17; comparative synthetic results recorded; owner choice and physical UAT pending |
| v0.5.11 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49946600308/artifacts/17069460275) | Seamless Catalog Experience | Fourth selectable presentation, nonblocking refresh, provisional count, targeted full variant counts, stable keys; partial UAT, metadata and return-position fixes in v0.5.12 |
| v0.5.12 | [Debug ZIP](https://github.com/onassau/StreamCore/actions/runs/50326340195/artifacts/17240987924) | Catalog Continuity & Detail UX | Scoped invalidation, return anchor, compact stream cards and comparison, expanded view, viewport priority, opt-in enrichment; both CI workflows passed at 9b4e7e3; owner UAT 9/9 PASS; signed publication pending |
| v0.5.13 | [StreamCore Test ZIP](https://github.com/onassau/StreamCore/actions/runs/50463479232/artifacts/17300301820) | [Smart Playback](docs/technical/smart-playback.md) | Seamless only, optional details, local version ranking and manual selection. |

Earlier v0.5.13 [commit 26b42b7](https://github.com/onassau/StreamCore/commit/26b42b72fdd35c2a0742ab1825fd2d43088de7f4) passed [Android CI #159](https://github.com/onassau/StreamCore/actions/runs/50462531603) and [59 device tests](https://github.com/onassau/StreamCore/actions/runs/50462531612). That debug APK shares the original package name and cannot update the accepted #150 test installation. [Installation notes](docs/technical/smart-playback.md#separate-test-install).

## Independent companion

| Version | Scope |
| --- | --- |
| 0.1.1-alpha | Interactive lookup, optional artwork, local credentials |
| 0.1.2-alpha | Headless bound service and explicit host authorization |
| 0.1.3-alpha · code 4 | Poster prefetch and identity refresh. Independently built and tested with Core v0.5.12. Public binary distribution remains separate. |

Owner acceptance 2026-12-15: Clean Media Titles v0.5.5.3-titleexp.1, commit 5e72454, with companion 0.1.3-alpha. Seven of eight device checks passed: Movies grid/list, Series/episodes, land/group filters, normalized metadata lookup, existing matches, favorites/playback. TV/EPG remains open: group-brand prefixes may survive; no broad deletion of channel names. Accepted for integration. [Tested APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49644176360/artifacts/16929137528). Both experimental CI workflows passed.

CI repair (workflow only): original v0.5.5.4.1 commit 7b817c2 passed debug compilation, lint, unit tests, Core neutrality, companion and Android integration. Android CI failed at APK naming because the previous version regex allowed at most four numeric components; v0.5.5.4.1-alpha has five. Shared fail-closed version parser now accepts 3–6 numeric components with a safe optional prerelease suffix, checks fixtures and literal Gradle versions before Android jobs, and validates actual APK manifest version for both Core and companion. App versionCode 26 and application code unchanged. New workflow validation pending; no previous failed artifact presented as a verified APK.

## Previous version branch provenance

Canonical v0.5.8 development branch: `feature/v058-tv-navigation`. Exact verified application source: [f047f07](https://github.com/onassau/StreamCore/commit/f047f071fa3f3dc2998543d74709d424179283a1). [Android CI](https://github.com/onassau/StreamCore/actions/runs/49684888562) and [Android integration](https://github.com/onassau/StreamCore/actions/runs/49684888556) passed on that revision. [Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49684888562/artifacts/16948825398). Physical acceptance pending. This branch's documentation-only commit does not change application source. New branch CI is tracked separately.

## v0.5.9 verification — 2026-12-16

Initial source da659d1 failed Android CI and integration. [Repair 4902ca8](https://github.com/onassau/StreamCore/commit/4902ca8b7b76f993686e7956e79a6934e6d68fc4) adds the missing `Int` return type to Room DAO `matchCount()`; no tests or gates removed. [Android CI](https://github.com/onassau/StreamCore/actions/runs/49690570829) and [Catalog Android integration](https://github.com/onassau/StreamCore/actions/runs/49690570324) passed on the exact repaired application source. Debug build, lint, unit tests, compiled device tests, emulator integration, Core neutrality, companion validation and APK naming passed. Non-debug release validation was skipped by the risk-based workflow. [Core v0.5.9 debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16950822095) · [Companion 0.1.3-alpha debug ZIP](https://github.com/onassau/StreamCore/actions/runs/49690570829/artifacts/16949174950). Physical UAT and release signing/upgrade remain open. No v0.5.10 work authorized. This documentation-only update does not modify the tested application source.

## v0.5.10 — Integration & Acceptance (history)

Owner authorized parallel development on 2026-12-16 while v0.5.9 physical UAT remains pending. Core 0.5.10, versionCode 31; companion unchanged. Baseline: verified application 4902ca8, documentation parent d11bdf1. All three presentation strategies remain selectable until measured results and owner decision. Added comparable synthetic catalog first-page/count timings on the existing 100,002-row fixture, plus loaded-window boundary regressions. No schema or runtime grouping behavior changes in this increment. Full CI passed; real-device measurements and owner decision pending. [Acceptance protocol](docs/history/integration-acceptance.md).

## Verified v0.5.10 evidence — 2026-12-16

Exact tested application source [2baea17](https://github.com/onassau/StreamCore/commit/2baea17cc13d4f6aeaa24eebee64c7aa9d0cd0dc): [Android CI #132](https://github.com/onassau/StreamCore/actions/runs/49726599719) and [Catalog Android integration #85](https://github.com/onassau/StreamCore/actions/runs/49726599585) passed. All applicable gates, including the optimized unsigned non-debug variant, passed. All 52 Android instrumentation tests passed. No source repair, removed tests, or disabled gates. [Core debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16966728636) · [unchanged companion debug APK ZIP](https://github.com/onassau/StreamCore/actions/runs/49726599719/artifacts/16967015191) · [integration reports and logcat](https://github.com/onassau/StreamCore/actions/runs/49726599585/artifacts/16967032059). Physical UAT and signing remain separate. This documentation commit does not alter tested application or test source.

## v0.5.11 — Seamless Catalog Experience

Owner device feedback: 59,053 physical movie streams; Live SQL and Deferred repeatedly replace visible cards with loading UI, Live UI stays visible but counts physical rows and partial cards. This is a release-blocking UX defect. Owner requests a fourth selectable strategy, no removal of the earlier three. Seamless uses physical paging independent of PMII, targeted validated relation projection with filter-respecting full eligible variant counts for loaded title buckets, physical representative keys and idle anchor repair, nonblocking refresh content, separate lifecycle-scoped provisional title-count snapshot, and moves raw/grouped control to resource settings when selected. The other modes, default and companion remain unchanged. No database migration or new dependencies. Full global deduplication beyond the bounded paging window and physical scroll/refresh acceptance remain open. PMII benchmark timer isolated. [CI passed](https://github.com/onassau/StreamCore/actions/runs/49946600308). [Specification](docs/technical/seamless-catalog.md).

## v0.5.12 — Catalog Continuity & Detail UX

Owner UAT v0.5.11: Seamless continuous browsing, live deduplication, scroll and lazy artwork accepted for continuation; metadata fetch revoked unrelated relations, return anchor, detail bottom spacing, large stream cards, review context and density count inconsistency need repair. CI for application e2d1de2 passed ([Android](https://github.com/onassau/StreamCore/actions/runs/49946600308), [integration](https://github.com/onassau/StreamCore/actions/runs/49946600226)). All four modes retained. New increment scopes metadata evidence invalidation to exact active title bucket, retains fail-closed global fallback for unknown locators/legacy eviction/clear, scopes local review, adds return anchor restoration, normalizes display-only preferences out of query keys, compacts stream cards, adds original provider poster/title comparison with optional approved metadata reference, adds bottom breathing space and expanded single-column large grid with synopsis. When merging loaded cards prefer greatest visible fraction, then closest to viewport center, then first physical position. Retain winner for unchanged membership; no reorder on scroll alone. Optional visible-large-card enrichment is off by default, foreground, stationary viewport, one request at a time, known year and unambiguous or trusted remembered match only. Full CI passed on exact tested source [`9b4e7e3`](https://github.com/onassau/StreamCore/commit/9b4e7e3ba0010b6e4685f50b79101232cd2ad99d): [Android CI](https://github.com/onassau/StreamCore/actions/runs/50326340195) and [catalog integration](https://github.com/onassau/StreamCore/actions/runs/50326340127) (55 instrumentation tests; successful retry after transient KSP resolution failure). Debug/release-variant and companion builds, unit tests, lint, Core neutrality, source and artifact security gates passed. [Owner UAT 9/9 PASS](docs/history/uat-v0512-2026-12-18.md); separate release gates and v0.6.0 remain pending. [Specification](docs/technical/catalog-continuity.md).

### Engineering security hardening (2026-12-18; no version increment)

- Add checksum-pinned Gitleaks and StreamCore-specific source/history scans, pre-upload APK/report gates and incremental CI-log auditing. Preserve existing tests, signing isolation and all four grouping strategies.
- Record completed Termux audit evidence (156 commits; 673 log/artifact archives, zero detected or incomplete). Periodic audit runtime remains separate from the verified active-branch CI gates. Debug APK verified. Signed publication requires the [controlled release process](docs/release-process.md).
