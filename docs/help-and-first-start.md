# Help and first start

[Documentation home](README.md) · [App language](app-language.md)

<img src="images/showcase/en/help.webp" alt="Not sure? Just tap it. The settings with Explanation on top, and the screen that waits for a tap." width="100%">

No manual needed. Tap something, and it tells you what it does.

![Tap anything, it lights up, and a short text tells what it does.](diagrams/tour/help.svg)

## Help

**Instellingen › Uitleg** closes the settings and waits for a tap. Whatever you tap stays sharp; everything else dims and blurs a little (blur needs Android 12, older versions only dim). A details page has the same option in its menu.

One tap can give several steps, from large to small and, at the same level, from top to bottom: first the row, then its name, the swipe button and a title. They play by themselves, with thin bars at the top. Tap right for the next step, left for the previous one, hold to pause. The cross closes help. With TalkBack the steps wait for you.

### The files

`app/src/main/assets/help/<code>.json`, one per language:

```json
{
  "language": "en",
  "version": 1,
  "topics": {
    "rail": {"steps": [{"title": "A row", "text": "Titles that belong together.", "seconds": 5}], "parts": ["rail.title", "card"]}
  },
  "tour": [{"screen": "movies", "topic": "rail", "title": "Rows", "text": "Tap the name for everything."}]
}
```

- `seconds` is optional; without it the time follows the length of the text.
- `parts` is optional. Without it the parts are found on the screen; with it you choose them, and `[]` means none.
- `tour` is the story of the first start. `screen` is `connections`, `movies`, `series`, `tv`, `guide`, `library` or `discover`.
- A story has at most eight steps, a tour as many as you write.

In the code a part of the screen gets its name with `Modifier.helpTopic("rail")`. `FirstRunTest` fails when a name has no explanation, an explanation has no place in the app, or the languages differ.

## First start

1. App language and profile name.
2. **Laat me de app zien** switches on the [demo provider](demo-provider.md), shows the import for two seconds and starts the tour. Afterwards you make the choice of step 3.
3. **Ik stel het zelf in**: a preset or your own file.
4. Add-ons: what is installed can be paired here. Skip it and it returns on the sources page.

Whoever updates from an earlier version skips all this. The tour can be repeated from the settings.

### Presets

| | Alles automatisch | Kaal |
| --- | --- | --- |
| Metadata, trailers, sharing between devices | on, after pairing | off |
| New sources sync at startup | all types | none |
| Poster matching, background processing | automatic, on | off |
| Notifications, following titles | on | off |
| MKV information, import diagnostics | on | off |
| Screenshots | allowed | blocked |

Presets are files in `assets/presets`, in the format of a settings export. They never hold accounts, addresses or keys. An add-on asks for its own permission; a preset cannot give it.

### Defaults since v0.8.0

They apply when you never chose a value yourself.

| Setting | Default |
| --- | --- |
| Titles in a swipe | 15 (or 30, 50, 100) |
| Titles judged before | left out; optional return after a month, three months or six months |
| MKV information | on |
| Metadata interval on Auto | starts at 300 ms; an add-on or a waiting time can make it slower |
| Background levels P3 and P4 | paused |
| Poster matching | automatic |
| Processing outside the app | on, only while charging |
| Import diagnostics | on |
| Changing to one list | compact grid; the first view stays rows by channel |
| Watchlist notification | on; asked at your first watchlist title. A tap opens the title and says why you were notified |

A successful sync of your own source replaces the demo provider.

## Add-ons join in

StreamCore opens the setup screen of an add-on with neutral extras, and knows no add-on by name:

| Extra | Meaning |
| --- | --- |
| `nl.streamcore.extra.APP_LANGUAGE` | Language code to use |
| `nl.streamcore.extra.ONBOARDING` | `true`: show one short page and return with `RESULT_OK` |
| `nl.streamcore.extra.SETUP_STYLE` | `automatic`, `bare` or `custom`; a suggestion, never consent |
| `nl.streamcore.extra.DEMO_CATALOG` | `true`: only the demo is present |

The add-on shows who is asking, asks for consent itself and may ignore every extra.

## Not proven

Tested with unit tests, rendered screens and an emulator. The smoothness of the blur, TalkBack and the notification still need a physical phone.
