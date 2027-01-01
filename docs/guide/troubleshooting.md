# Troubleshooting

<img src="../images/showcase/en/help.webp" alt="Not sure? Just tap it. The settings with Explanation on top, and the screen that waits for a tap." width="100%">

Not sure what something does? Select **Settings > Explanation** and tap it. Does something not work? Look for the symptom below.

![Tap anything, it lights up, and a short text tells what it does.](../diagrams/tour/help.svg)

> Do not remove the app to solve a problem. That deletes your sources and history.

## Installing and updating

### The update does not install

**Cause.** The file has another signature than the app you have, such as a test build over a release, or it is older.

**Solution.** Download it from the [official page](https://github.com/onassau/StreamCore/releases). A test build stands next to the release, not over it. [Test builds](installation.md#test-builds)

## Catalog

### My catalog is empty after synchronizing

**Cause.** A filter is on, a type was not chosen, or your account does not have it.

**Solution.**

1. Tap the tab again. That clears search and filters.
2. Open the source and check that films, series or TV are chosen.
3. Check the account status in **Sources**.
4. Synchronize that one type again.

### The guide has no times

**Cause.** Your provider sends no guide, or names the channels differently there.

**Solution.** Synchronize TV first and then the guide. What your provider does not send cannot be shown.

### A film stands in the list twice

**Cause.** The names differ too much to be certain, or the versions are still being compared.

**Solution.** Check **Settings > Appearance > Bundle films and series**. Wait until the process bar is quiet. Then open the details, select the pencil and confirm that they are the same. The [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-information.md) recognises versions with other names and languages.

### The posters are the same, but the films stay apart

**Cause.** A poster alone is not proof: providers use the same picture for different films.

**Solution.** Confirm it yourself with the pencil. [When posters count](../technical/automatic-poster-matching.md)

### Two different films stand on one card

**Solution.** Open the details, select the pencil and choose that they are not the same. StreamCore remembers it. Please [report it](https://github.com/onassau/StreamCore/issues), without the name of your provider.

## Information

### Descriptions do not appear while I scroll

**Cause.** They are looked up for the titles that stay in view, by the Companion.

**Solution.** Stop scrolling for a moment. Check that the add-on is connected and that **Settings > Metadata, trailers and processes > Get metadata** is on for visible cards. A title without a certain match is tried again after a week, or when you open it.

### My chosen match is not stored

**Cause.** The metadata app did not answer, or there was no connection. Up to StreamCore v0.9.3 it also happened when another film was looked up while you were choosing: "Search results expired".

**Solution.** Select **Try again**. From v0.9.4 StreamCore remembers what you chose, until you leave the page.

## Watching

### A film does not play

**Solution.** Try another version under **Available streams**. Check in **Sources** whether all connections are in use. A provider keeps counting a closed connection for a while, so wait a minute.

### The film stops halfway

**Solution.** Select **Try again**. Switch on [failover](../features/failover.md) to let StreamCore look for another version by itself.

### Smart play or the scores are missing

**Cause.** The title has one version, or it is off.

**Solution.** Check **Settings > Preferences > Smart play and scores**.

### I hear the wrong language

**Solution.** Choose another one in the player. Set your preference in **Settings > Preferences > Languages and subtitles**. A label in a title does not prove that the language is there.

### My TV is not found, or refuses the film

[Problems with a TV](../features/stream-to-tv.md#when-it-does-not-work)

## Reporting a problem

Open an [issue on GitHub](https://github.com/onassau/StreamCore/issues) with:

- the version and build, from the top of the settings
- your device and Android version
- the steps, what you expected and what happened
- the versions of your add-ons.

Leave out passwords, playlist addresses, the name of your provider and what you watched.
