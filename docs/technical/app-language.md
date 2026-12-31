# App language inside

[Handbook](../README.md) · How to use it: [Choosing the language](../guide/language.md)

Where the texts stand and how to add a language.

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
