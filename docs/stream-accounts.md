# One stream, several accounts

*Development version v0.9.3 (build 159).* [Documentation home](README.md) · [Smart playback](smart-playback.md) · [Seamless Failover](seamless-failover.md)

Some providers allow one viewer per account. Somebody who has two accounts there adds both as a source. Every title then stands in the catalog twice, and StreamCore knows that it is one stream.

![Choosing the other account in the player, and going on at the same place](images/stream-accounts.webp)

*Invented title and sources. There is no video in this test.*

## What you notice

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

1. The provider is asked for the status of the chosen account, at most once in 20 seconds, with four seconds to answer. No video is opened for it.
2. Is it full, expired or blocked, then the other accounts are asked in turn. The first one that is known to have room, and that has the stream visible in its catalog, is used.
3. Without an answer, or with every account taken, the choice stays as it was.

A provider can count a viewer for a while after the player closed. For one minute StreamCore therefore does not count its own last viewer.

## Limits

- StreamCore does not switch by itself in the middle of a film: a provider can count late, and a switch interrupts the picture. The button is there when it stops.
- A switch opens the stream again, which takes a moment. The chosen audio and subtitle track go back to your preference.
- Some providers do not refuse a second viewer but cut off the first one, or do not say how many are watching. Then only choosing by hand helps.
- Both sources need a user name and password that StreamCore can read: an Xtream source or a playlist link with both in it.
- Channels and series keep one card per source. In "Continue watching" an episode can stand there once per account, both with the newest place.
- On a TV the account is chosen at the start, in the same way. While it plays there is no button to switch; start the title again for that.
- Not tried yet with real accounts.

## Tests

[Rules](../app/src/test/java/nl/streamcore/StreamAccountsTest.kt) · [in the app, with two made-up accounts](../app/src/androidTest/java/nl/streamcore/StreamAccountsUiTest.kt)
