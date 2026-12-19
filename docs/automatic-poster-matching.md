# Automatic Poster Matching — v0.5.15 (37)

Owner-authorized feature, based on the verified v0.5.14 code 36 application. Native Kotlin only: no additional dependency, permission, companion revision, AI model or dedicated network fetch. Default Off; opt in to Observeren (shadow mode) or Automatisch. Existing local matching must also be enabled. Shadow gives a suggestion but never changes a group or metadata selection. Automatic uses conservative evidence; manual override remains available.

![Local poster pipeline](diagrams/automatic-poster-matching.svg)

## Evidence and bounds

Fresh ProviderArtwork success events (not memory-cache hits) compute fingerprints from original provider bitmaps, never the substituted metadata poster, on a bounded worker (two concurrent operations, drop when busy). Normalize to 32×32 luminance samples; full poster and central 80%/70% regions each generate DCT pHash and gradient dHash (six 64-bit hashes). Low variation, transparent, very small or incompatible-aspect images are not considered. Strong means at least two corresponding regions have at most four differing bits in each hash, with full image pHash distance at most eighteen and dHash distance at most fourteen; possible means at least two have both distances <=10. These are engineering starting points, not calibrated identity probabilities. Different artwork is not negative evidence; high-texture generic placeholders may still produce false positives. Do not claim real-world accuracy before representative UAT.

Encrypted Room evidence keyed to physical source, kind, id, catalog generation, keyed artwork locator and algorithm version; no URL or image persisted. Migration 11→12 adds derived logical_poster table, no destructive changes. Source deletion, pruning, index reset clear associated derived evidence. PMII estimated storage includes poster rows; a soft budget and 100k maximum apply. Source refresh conservatively requires newly observed evidence for the changed generation. No catalog-wide image sweep, no speculative streams. Missing, dropped, low-quality or not yet loaded artwork leaves the existing flow intact. Metadata artwork already displayed instead of the original can mean no reference fingerprint; this is intentionally fail-closed. Provider artwork is only captured when already loaded by the UI; unopened/unloaded versions cannot yet be poster-matched.

## Identity rules

Only existing bounded normalized-title/media-kind buckets; conflicts, explicit rejection, stale review and verified/manual groups retain priority. Poster-linked components must have direct strong evidence for every pair; no A-B-C chain inference. Poster confirmations are separately labeled POSTER_CONFIRMED, never simulated manual CONFIRM, and do not transfer metadata identity, stream history or credentials. Existing visibility and stream eligibility checks remain authoritative, including final playback revalidation. Changing mode invalidates publications and re-evaluates on browse. Off preserves encrypted fingerprints but excludes them from decisions. Shadow hints are visible on possible version rows. With existing authorized automatic metadata lookup, already prefetched candidate artwork may recommend a strong exact-title match; auto-selection only if known compatible year, one strong candidate and all competing plausible candidates have dissimilar valid images. No poster or missing competing image means no automatic visual selection. Existing text-based unique candidate path unchanged.

## Validation / device checklist

- Synthetic identical/color/banner variants, different art, low variation, aspect mismatch, pair conflicts, manual rejection and nontransitive groups.
- Android Room migration through 12, encrypted evidence, disabled/shadow/automatic behavior, generation invalidation, pruning.
- Physical: observer mode first; compare true positive and near-confusable same-title remakes, banners/top-bottom overlays, resized JPEGs, placeholders. Check manual rejection/recovery, safe playback, filter scope, metadata no-addon and offline cached cases, storage limits and import/scroll responsiveness. Record representative precision/recall and device timings before recommending automatic mode broadly.
- CI and physical acceptance pending; no signed release. No claim the screenshots were measured.
