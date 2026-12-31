# The demo provider inside

[Handbook](../README.md) · How to use it: [Trying the demo](../guide/demo.md)

How a complete provider runs inside the app, and how the pictures of this handbook are made.

![The app asks the demo server inside the APK exactly what it asks a real provider](../diagrams/demo-provider.svg)

## The app does not know the difference

The demo is an ordinary Xtream source with the address `demo.streamcore.invalid`. `.invalid` is reserved and can never exist on the internet. An interceptor in the app's own HTTP clients answers requests to that host from `Demo-data`; they never reach the network.

So the import, catalog, search, bundling, poster matching, Smart Play, failover, history, Time Machine and player all run their normal code. There is no demo mode in those screens, and a mistake in them shows in the demo too.

| Real provider | Demo provider |
| --- | --- |
| `player_api.php` | written from `catalog.json` at each request |
| `xmltv.php` | calculated from yesterday up to and including seven days ahead |
| posters and logos | files in the APK |
| film and episode streams | Big Buck Bunny, with byte ranges, so seeking works; read from the fetched files |
| live streams | an endless HLS playlist over a loop of one minute |

Two streams fail on purpose: one breaks off, one answers 404. Use them to see Seamless Failover at work.

The demo provider can be switched off, renamed or removed like any source. Removing it brings the button back and starts the scenario of the Time Machine again.

## What it does not prove

The demo has no slow server, no account limits, no strange encodings and no hundred thousand titles. It does not replace the check with a real provider, and it says nothing about the connection between two physical devices.

## Data, tests and screenshots

The contents, the format and the scenarios are in [Demo-data](../../Demo-data/README.md). `DemoProviderTest` runs the ordinary import code over the whole catalog.

The [render harness in the Companion](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/tools/render) starts the real app with both halves of the demo, checks that every listing finds its film or series, swipes until there is a match, and photographs the screens. `tools/showcase.mjs` turns those into the panels of the README:

```sh
node tools/showcase.mjs <node_modules with @fontsource/inter> <folder with the screens in en/ and nl/>
```
