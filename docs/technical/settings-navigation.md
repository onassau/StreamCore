# Settings navigation · v0.6.17

[Settings reference for users](../guide/settings.md) · [Documentation home](../README.md)

![Settings groups, pages and add-ons](../diagrams/settings-navigation.svg)

The settings list had grown one entry at a time and mixed toggles, dialogs and explanations. It is now one surface with groups and pages. Every existing option is kept, with the same storage keys and defaults; only its place changed. No migration.

## Rules
- The first page shows, in order: **← Terug**, import/export, close; logo and version; help and tour; the app language; the groups. No introduction text.
- `SettingsGroup` and `SettingsPageId` are the single list of groups and pages. A unit test fails if a page is not reachable.
- A page slides in from the right; back slides it out. The system back button does the same. Open groups and scroll position survive.
- A late tap on a page that is sliding away does nothing. A cross-link to a page that is already open returns to it.
- While a page is deleting or resetting data, back and close wait until it is done.
- `owner` pages change shared device state and are hidden for other profiles.
- Everything set for or by an add-on is in **Add-ons**, by function and never by product name. The behaviour itself stays in its own group, with a link between the two.
- "ingesteld ✅" means: an add-on is chosen and its signer still matches (for trailers also: switched on). It is not a connection test and sends nothing.
- **Add-ons zoeken op GitHub** opens a search for StreamCore repositories in the browser. Installing add-ons from this place is planned; Core downloads nothing.

## Acceptance
Unit tests cover the page list, owner visibility and back behaviour; a device test opens pages, returns and closes. Physical acceptance is open: check the animation, system back, text size and TalkBack on a phone.
