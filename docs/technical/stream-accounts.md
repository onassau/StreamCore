# Accounts and streams

[Handbook](../README.md) · How to use it: [Two accounts at one provider](../features/two-accounts.md)

How StreamCore sees that two addresses are one stream, and how it picks an account.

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

## Tests

[The catalog with three accounts](../../app/src/androidTest/java/nl/streamcore/AccountCatalogDeviceTest.kt) · [Rules](../../app/src/test/java/nl/streamcore/StreamAccountsTest.kt) · [in the app, with two made-up accounts](../../app/src/androidTest/java/nl/streamcore/StreamAccountsUiTest.kt)
