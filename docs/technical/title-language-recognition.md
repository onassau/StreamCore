# Title and language recognition — v0.6.6 · code 55

[Handbook](../README.md)

![Title recognition and evidence boundaries](../diagrams/title-language-recognition.svg)

## A conservative local interpretation

- Original provider title, source, physical ID and group remain intact. Movie/series presentation and explicit metadata lookup clean recognized technical and language edge tags (e.g. HEVC/HVEC, x265, 4K, HDR, NL SUBS, NL-SUB, NL GESPROKEN, NL AUDIO, NL-AUDIO). TV and episode identity/title behavior stays on its existing path.
- NL/EN/Multi are provider labels, not observed audio. Generic subtitles never imply hardcoded subtitles; only explicit INGEBRAND/HARDSUB claims are labeled as such. Actual observed audio/subtitle tracks remain separate and continue to govern playback preferences.
- An amended lookup that changes the existing identity key, year or year conflict cannot be automatically accepted in the detail or visible-card enrichment routes. Detail offers candidates for explicit confirmation; visible-card enrichment skips a new automatic match. Remembered matches are not rewritten.
- In the large list and grid, a validated Seamless group displays its full filtered count and provider label breakdown (e.g. **3 versies: Multi, EN, NL**). The bounded 2,000-row projection is independent of page load; incomplete groups display count only. Unknown labels are explicit. Compact modes show count only.

## Reversible title rules

![Title rule lifecycle](../diagrams/title-rule-lifecycle.svg)

Owner settings → Titelregels. Local suggestions require at least three distinct titles with the same uppercase literal bracketed edge marker, sampled from up to 512 visible movie/series titles across up to 128 enabled sources. No regex, URL, numeric-only, known language or technical markers accepted. No automatic approval. Up to 32 approved rules; undo individually. Rules affect display and explicit candidate lookup only, not PMII grouping, import, existing matches or progress. A provider with few samples may not produce suggestions.

## Storage/schema impact

Catalog Room schema remains **15**. No new entities/columns, migrations, data resets or changes to metadata or identity database schemas. The two new DAO read queries return bounded samples and ephemeral group label rows. Media.variantLanguages is an in-memory projection only. SharedPreferences title_rules_v1 stores the approved literal set, guarded by current local owner profile. No server, new permissions or companion dependency. Existing search alias keys, physical locators, raw titles and watch/library history remain untouched.

## Verification

Unit fixtures cover explicit language claims, technical cleanup, numeric names, proposal threshold, rollback, physical/metadata-key stability and full vs incomplete language summary. Instrumented fixture covers owner approval, persistence, guest rejection and undo. CI and physical acceptance remain pending at creation. Follow-up: measure real source recognition and query cost, validate varied provider labels and all four card modes. Catalog Time Machine feedback and broader cross-variant reconciliation remain separate.
