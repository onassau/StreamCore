# Two accounts at one provider

<img src="../images/showcase/en/accounts.webp" alt="Two accounts, one clean catalog. One provider with two accounts, and a film whose stream shows once." width="100%">

You have two accounts at the same provider. You see every film once, and StreamCore uses the account that is free.

![One film that two accounts can play; the first is in use, so the second plays it.](../diagrams/tour/accounts.svg)

Some providers allow one viewer per account. Somebody who has two accounts there adds both as a source. For StreamCore that is one provider with one set of streams, which can be watched through two accounts.

![Sources with one provider and its two accounts, and a film with one stream that both accounts can play](../images/one-provider.webp)

*Invented provider and titles.*

![Choosing the other account in the player, and going on at the same place](../images/stream-accounts.webp)

*Invented title and sources. There is no video in this test.*

## Before you begin

Add both accounts as a source, with their own user name and password. [Connecting your subscription](../guide/sources.md)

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

## Limits

- StreamCore does not switch by itself in the middle of a film: a provider can count late, and a switch interrupts the picture. The button is there when it stops.
- A switch opens the stream again, which takes a moment. The chosen audio and subtitle track go back to your preference.
- Some providers do not refuse a second viewer but cut off the first one, or do not say how many are watching. Then only choosing by hand helps.
- Both sources need a user name and password that StreamCore can read: an Xtream source or a playlist link with both in it.
- Hidden groups, an order of your own and other choices per source count for the account that shows the stream, so for the first one.
- An import still reads both accounts, because each can offer something the other one lacks.
- On a TV the account is chosen at the start, in the same way. While it plays there is no button to switch; start the title again for that.
- New in the development version, from build 160. Tested with made-up accounts; build 159 was tried with real ones and still showed everything twice.

## Related

[Failover](failover.md) · [Bundles and Smart play](bundles.md) · [How one stream is recognised](../technical/stream-accounts.md)
