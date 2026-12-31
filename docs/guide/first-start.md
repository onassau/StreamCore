# The first start and help

[Documentation home](../README.md) · [App language](language.md)

<img src="../images/showcase/en/help.webp" alt="Not sure? Just tap it. The settings with Explanation on top, and the screen that waits for a tap." width="100%">

No manual needed. Tap something, and it tells you what it does.

![Tap anything, it lights up, and a short text tells what it does.](../diagrams/tour/help.svg)

## Help

**Settings > Explanation** closes the settings and waits for a tap. Whatever you tap stays sharp; everything else dims and blurs a little (blur needs Android 12, older versions only dim). A details page has the same option in its menu.

One tap can give several steps, from large to small and, at the same level, from top to bottom: first the row, then its name, the swipe button and a title. They play by themselves, with thin bars at the top. Tap right for the next step, left for the previous one, hold to pause. The cross closes help. With TalkBack the steps wait for you.

## First start

1. App language and profile name.
2. **Show me the app** switches on the [demo provider](demo.md), shows the import for two seconds and starts the tour. Afterwards you make the choice of step 3.
3. **I will set it up myself**: a preset or your own file.
4. Add-ons: what is installed can be paired here. Skip it and it returns on the sources page.

Whoever updates from an earlier version skips all this. The tour can be repeated from the settings.

### Presets

| | Everything automatic | Bare |
| --- | --- | --- |
| Metadata, trailers, sharing between devices | on, after pairing | off |
| New sources sync at startup | all types | none |
| Poster matching, background processing | automatic, on | off |
| Notifications, following titles | on | off |
| MKV information, import diagnostics | on | off |
| Screenshots | allowed | blocked |

A preset is a set of choices. It never holds accounts, addresses or keys. An add-on asks for its own permission; a preset cannot give it.

### Defaults since v0.8.0

They apply when you never chose a value yourself.

| Setting | Default |
| --- | --- |
| Titles in a swipe | 15 (or 30, 50, 100) |
| Titles judged before | left out; optional return after a month, three months or six months |
| MKV information | on |
| Metadata interval on Auto | starts at 300 ms; an add-on or a waiting time can make it slower |
| Work in the background | paused |
| Poster matching | automatic |
| Processing outside the app | on, only while charging |
| Import diagnostics | on |
| Changing to one list | compact grid; the first view stays rows by channel |
| Watchlist notification | on; asked at your first watchlist title. A tap opens the title and says why you were notified |

A successful sync of your own source replaces the demo provider.

## Related

[Connecting your subscription](sources.md) · [All settings](settings.md) · [How the explanation is made](../technical/help-and-first-start.md)
