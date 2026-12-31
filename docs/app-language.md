# App language

[Documentation home](README.md)

<img src="images/showcase/en/language.webp" alt="English, Nederlands or both. The same film page in English and in Dutch." width="100%">

The whole app speaks English or Dutch, including the explanation.

![Choose the language, every screen follows, the titles stay.](diagrams/tour/language.svg)

The language of the app is a choice of its own. It covers buttons, settings, notifications and help, and is independent of the metadata, audio and subtitle languages. Choose it at the first start, at the top of the settings or under **Voorkeuren › Talen en ondertiteling**. The app switches at once. Dutch and English are included.

## The files

| File | Content |
| --- | --- |
| `app/src/main/assets/i18n/languages.json` | Code, name and flag of every language |
| `app/src/main/assets/i18n/<code>.json` | `texts`: the Dutch text and its translation |
| `app/src/main/assets/help/<code>.json` | Help and tour, see [Help and first start](help-and-first-start.md) |
| `app/src/main/assets/presets/language-<code>.json` | Audio and subtitle choices that come with the language at the first start |

Dutch is the source: the text stands in the code as `tr("…")`, and values take the place of `{0}`, `{1}`. A text without a translation is shown in Dutch.

## A new language

Add the line in `languages.json` and the three files. `AppLanguageTest` and `FirstRunTest` fail when a text is missing, a `{0}` is lost, a translation is no longer used or the help covers different topics. No code changes.

What a provider or metadata service sends (titles, categories, descriptions) is never translated.
