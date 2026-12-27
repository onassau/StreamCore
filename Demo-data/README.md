# Demo-data · StreamCore

Everything that the built-in **demo provider** needs, versioned with the code. The app reads `catalog.json` and `posters/` from its own APK, so looking around needs no server, no account and no internet connection. The video is not in the APK: the user fetches it once with a button.

Switch it on in the app: **Connecties → Demo provider inschakelen**. Importing takes seconds instead of hours, and every feature runs its normal code: the demo answers the same requests as a real provider, inside the app. How that works is in [docs/demo-provider.md](../docs/demo-provider.md).

The provider knows only what a provider knows: a stream name, a category, a small poster and a short description. Ratings, actors, genres, backdrops, film series and trailers are in the [Demo-data of the Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop/Demo-data). Use the two together to see what the add-on contributes.

| Path | What it is |
| --- | --- |
| `catalog.json` | Films, series, channels, guide, demo devices. The only source of truth. |
| `posters/` | Provider artwork, 500×750, and channel logos, 320×320. |
| `video/` | Big Buck Bunny as MP4 (720p and 360p), MKV with two audio and two subtitle tracks, and a live loop with its index. Only the index is in the APK. |
| `artwork.json`, `tools/artwork.mjs` | The drawing instructions and the generator. Not in the APK. |

## What it demonstrates

| Scenario | Where to look |
| --- | --- |
| One film, one to six streams in different languages and qualities | Asfaltkoning, Northbound, The Lattice |
| A title in another language, or with an unusual label, that only joins its film with automatic poster matching switched on | Asphalt King and Le Roi de l'asphalte (Asfaltkoning), Violet Protocol [4K HDR] |
| A film series with separate titles | The Game of Crowns |
| A film series with numbers | The Lattice |
| Release order against story order | Time Examples, De Vuurtorenkronieken |
| A film that you miss in a series | The Lattice 5, Time Examples: Leap Day |
| A series that gets a new episode every Thursday, counted from today | The Cartographers |
| Titles that appear or disappear at the next synchronization, for the Time Machine | Nachtegaal and Station Zuid (second), Vals Plat (third) |
| A stream that breaks off, and one that no longer exists, for Seamless Failover | Violet Protocol, Field of Broken Banners |
| Audio and subtitle choice | every stream with an MKV file |
| Swiping together with people on other devices | the three demo devices under *Wie doen er mee?* |

## Format

`schema` is the format; the app refuses a format it does not know. Raise `version` when the content changes. Identifiers of streams never change meaning, because watch progress and lists refer to them.

- `movies[]` and `series[]` are works. `streams[]` or `listings[]` are the entries as the provider names them.
- `video` refers to a key in `videos`. `fault` is `drops` or `gone`.
- `fromSync` and `untilSync` tell in which synchronization a stream is listed.
- `addedDaysAgo` keeps the catalog recent, whenever you switch the demo on.
- `weekly` places the episodes of a season around the current week. The companion uses the same rule.
- `missing[]` lists episodes that this provider lacks.
- `companions[]` are the devices that can join a swipe. `likes` is how often they like a title.

For a new feature, add an optional field and a title that shows it. `DemoProviderTest` checks identifiers, categories, pictures, streams and the guide.

## Video

`DemoVideo.kt` fetches the four files from this folder at the published tag `v0.8.0` and accepts only the exact size and SHA-256. To change a video: publish it under a new tag first, then update the tag and the values there. `DemoVideoTest` compares them with this folder. Keep the files here, because released apps fetch them from the tag.

## Artwork

```sh
npm install --prefix /tmp/fonts @fontsource/abril-fatface  # and the other fonts named in the generator
node Demo-data/tools/artwork.mjs Demo-data ../StreamCore-MetadataCompanion/Demo-data /tmp/fonts/node_modules [title…]
```

Requires Node.js and Playwright with Chromium. The same `artwork.json` always gives the same pictures. The invented portraits of the companion come from `node Demo-data/tools/portraits.mjs ../StreamCore-MetadataCompanion/Demo-data`.

## Rights

- Titles, people, services, channels, descriptions and artwork are fictional and made for StreamCore. The artwork is part of this repository and has its licence. The lettering uses fonts under the SIL Open Font License.
- All video is taken from **Big Buck Bunny**, © 2008 Blender Foundation, [www.bigbuckbunny.org](https://www.bigbuckbunny.org), licensed under [Creative Commons Attribution 3.0](https://creativecommons.org/licenses/by/3.0/). It was shortened, scaled and re-encoded; subtitles and a second audio track were added for the demonstration.
