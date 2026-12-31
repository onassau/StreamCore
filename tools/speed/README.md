# Speed test

Measures importing, browsing, searching, rails, bundling, the TV guide and stored metadata with a made-up provider at the scale of a large catalog: 58,710 films, 21,467 series, 10,374 channels and 88,905 programmes. It runs the code of the app itself on a real SQLite file, without a device.

```sh
tools/speed/run.sh        # the full catalog, about three minutes
tools/speed/run.sh 0.02   # a quick try
tools/speed/run.sh known  # filters, other titles and recommendations over 50,000 stored descriptions, about two minutes
```

It needs Gradle, JDK 17 and an Android SDK, as a normal build does. Each line is the middle one of several runs in milliseconds, then the first run.

**Compare, do not quote.** A computer is not a phone, and a busy computer is slower than a quiet one. Run the version before and the version after on the same computer, right after each other. [What was measured](../../docs/technical/speed.md).

`java/` is not part of the app or of its tests; `speed.init.gradle.kts` adds it, with Robolectric, for this one run.
