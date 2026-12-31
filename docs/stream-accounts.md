# One stream, several accounts

*Development version v0.9.3 (build 160).* [Documentation home](README.md) · [Smart playback](smart-playback.md) · [Seamless Failover](seamless-failover.md)

<img src="images/showcase/en/accounts.webp" alt="Two accounts, one clean catalog. One provider with two accounts, and a film whose stream shows once." width="100%">

You have two accounts at the same provider. You see every film once, and StreamCore uses the account that is free.

![One film that two accounts can play; the first is in use, so the second plays it.](diagrams/tour/accounts.svg)

Some providers allow one viewer per account. Somebody who has two accounts there adds both as a source. For StreamCore that is one provider with one set of streams, which can be watched through two accounts.

![Sources with one provider and its two accounts, and a film with one stream that both accounts can play](images/one-provider.webp)

*Invented provider and titles.*

![Choosing the other account in the player, and going on at the same place](images/stream-accounts.webp)

*Invented title and sources. There is no video in this test.*

## What you notice

- **Every stream stands in the app once**: in films, series, channels, the guide, bundles, search, the Time Machine, Favorites, the watchlist, Continue watching and every count. Two accounts with the same three streams of a film give a bundle of three.
- **A line in the details names the accounts** that give access to that stream.
- **Sources shows one provider with its accounts in it.** The totals are counted once; each account keeps its own status, menu and synchronization. The filter on a source has one choice per provider.
- **What only one account offers is there as well.**
- **Starting picks an account with room.** StreamCore asks the provider how many are watching. Is the chosen account full or expired and does another one have room, then the title plays through that one, and the player says so.
- **Switching while you watch.** The account button at the top of the player shows each account with its state. Pick one: the player closes, lets go of its connection, and goes on at the same place. The same button is in the message when playing stops.
- **One place to resume.** Films and episodes remember the newest place, whichever account you watched through.
- **An episode takes its series along**, so the next episode follows through the same account.
- **No password on screen.** The full address in the stream information shows `*U*` and `*P*` instead of the user name and password.

Nothing has to be switched on. With one account per provider nothing is asked and nothing changes.

## What counts as the same stream

The same **domain**, the same **kind** and the same **file name**, in the shape `[movie|series|live]/user/password/number.ending`.

| Difference | Same stream? |
| --- | --- |
| User name or password | Yes |
| http or https, or another port | Yes |
| `.ts` or `.m3u8` for a channel | Yes |
| Another file name or ending for a film or episode | No |
| A film and an episode with the same number | No |
| Another domain, also of the same provider | No: StreamCore cannot know that |
| A name without a number, such as `index.m3u8`, or an address with a query | No: every stream can have that name |

In the matching (`accountGroups` in `IdentityGrouping.kt`) two such films are a confirmed pair, also without a year. A bundle keeps its other versions. A refusal by the user, and metadata that contradicts, go first.

## How an account is chosen

`StreamAccounts.kt` holds the rules, `MainModel` in `MainActivity.kt` uses them.

1. The provider is asked for the status of the first account, at most once in 20 seconds, with four seconds to answer. No video is opened for it.
2. Is it full, expired or blocked, then the other accounts are asked. The first one that is known to have room and that has the stream is used.
3. Without an answer, or with every account taken, the choice stays as it was and the stream is tried. The details only call a stream busy when that holds for every account.

**StreamCore's own connections.** A provider can count a viewer for a while after the connection closed. Reading the languages and the resolution of a stream in the details is such a connection too. For two minutes (`OwnConnections`) StreamCore therefore knows that a taken place can be its own. An account that certainly has room goes first; after that one that may only still count StreamCore itself. The details read through an account with room, or wait.

## One stream, worked out once

`AccountCatalog.kt` does this in one place for the whole app.

- When a row is read from a provider, it gets a key (`streamKey`): the domain, the kind and the number. The catalog keeps only a keyed token of it, without user name or password. No screen and no background task compares file names again.
- Of the accounts at one provider, the first one in the list of sources shows a stream. The same stream of a later account is stored next to it as a copy (`active_catalog.copies`).
- No view of the catalog reads copies, so lists, counts, bundling, posters and metadata lookups see each stream once. The player finds the other accounts through the key.
- Switching the first account off, or deleting it, shows the streams through the other one. Favorites and the watchlist move along, and the place where you stopped stays.
- Catalogs from before build 160 get their keys once, in the background after the first start. Nothing has to be imported again.

## Limits

- StreamCore does not switch by itself in the middle of a film: a provider can count late, and a switch interrupts the picture. The button is there when it stops.
- A switch opens the stream again, which takes a moment. The chosen audio and subtitle track go back to your preference.
- Some providers do not refuse a second viewer but cut off the first one, or do not say how many are watching. Then only choosing by hand helps.
- Both sources need a user name and password that StreamCore can read: an Xtream source or a playlist link with both in it.
- Hidden groups, an order of your own and other choices per source count for the account that shows the stream, so for the first one.
- An import still reads both accounts, because each can offer something the other one lacks.
- On a TV the account is chosen at the start, in the same way. While it plays there is no button to switch; start the title again for that.
- Tried with real accounts in build 159, which still showed everything twice. Build 160 has only been tested with made-up accounts.

## Tests

[The catalog with three accounts](../app/src/androidTest/java/nl/streamcore/AccountCatalogDeviceTest.kt) · [Rules](../app/src/test/java/nl/streamcore/StreamAccountsTest.kt) · [in the app, with two made-up accounts](../app/src/androidTest/java/nl/streamcore/StreamAccountsUiTest.kt)
