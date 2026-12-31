# Help and first start inside

[Handbook](../README.md) · How to use it: [The first start and help](../guide/first-start.md)

The files behind the explanation, the tour and the presets.

## The files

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
