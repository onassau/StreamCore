# Connecting your subscription

<img src="../images/showcase/en/sources.webp" alt="Subscription in, library out. The sources of the app, and the films that came from them." width="100%">

Add the account, playlist or stream you already have. StreamCore fetches what you choose and keeps it on your device.

![Enter your source, choose what to fetch, and get a sorted library.](../diagrams/tour/sources.svg)

## Before you begin

- You need the details from your provider: a server address with a user name and password, or a playlist address.
- StreamCore does not come with channels or films. Use only sources you are allowed to use.

## Adding a source

1. Open the **Sources** tab and select **Add source**.
2. Choose the kind of source.

   | Kind | You enter |
   | --- | --- |
   | Xtream | Server address, user name and password |
   | M3U or M3U8 | The address of your playlist |
   | Stream | The address of one stream |

3. Give it a name you recognise.
4. Choose what to fetch: films, series, TV channels and the guide.
5. Select **Synchronize** and wait until the numbers appear.

You are done when your films stand in the **Movies** tab.

### http or https

With `https` your login details travel encrypted. Some providers only offer `http`. StreamCore shows which one you use, and asks before it sends your details without encryption.

## Keeping it up to date

- Synchronize by hand with the round arrow, or let StreamCore do it when it starts: **Settings > Synchronization > Sources at startup**. There you choose the types, how often, and whether it waits for Wi-Fi or the charger.
- After your channels, the [TV guide](../features/tv-guide.md) follows by itself.
- When a synchronization fails or you stop it, your previous catalog stays as it was.

## Two accounts at one provider

Add each account as a source. **Sources** then shows one provider with its accounts in it, and every stream stands in your catalog once. New in the development version. [Two accounts at one provider](../features/two-accounts.md)

## More than one provider

Give them different names. You can switch a source off, change the order, and hide countries or groups. What you hide disappears everywhere at once. The same film at two providers [becomes one card](../features/bundles.md).

## Good to know

- Pictures, programme times and the number of connections come from your provider. What it does not send, StreamCore shows as unknown.
- Never put a playlist address or password in a message or screenshot. In the app the full address of a stream shows `*U*` and `*P*` instead.

## Removing a source

Select the three dots at the source and choose to remove it. Its titles leave your catalog.

## Related

[Browsing](catalog.md) · [Troubleshooting](troubleshooting.md) · [How a catalog is read](../technical/async-catalog.md)
