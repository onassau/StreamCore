# Metadata extension architecture — v0.5.0

Decision: keep StreamCore Core (nl.streamcore) fully functional without extensions. Official F-Droid build must not contain TMDB endpoints, credentials, logos, SDKs, advertisements or links promoting the optional proprietary service. MIT source remains private until owner explicitly approves public source access. F-Droid maintainers decide actual AntiFeatures; audit dependencies, assets, provider URLs, known vulnerabilities and promotion. No guarantee of acceptance or zero flags.

## Initial working contract (version 1)
The host exposes no exported metadata service. It invokes a user-selected installed activity with action nl.streamcore.action.METADATA_LOOKUP only after an explicit user gesture. Android's activity result mechanism returns a response; no shared UID, dynamic code, broad package enumeration or storage permissions. Compatible apps may be independently signed, avoiding a shared signature permission that would break when F-Droid signs the base app differently. This is a deliberately interactive protocol, not yet background enrichment.

Request extras: version (int=1), nonce (random UUID), title (max 200 chars, editable), kind (MOVIE/SERIES), year (int, 0 unknown), language (BCP47 subset). No provider ID, URL, source name, account credentials, device identifier, catalog dump or watch state. Response: same version/nonce, kind, provider label (max 100), externalId (max 128), title, year (0 unknown), overview (max 2000), optional rating (double 0–10), optional votes (int >=0). Host checks result, kind, bounds and nonce; result is untrusted metadata, displayed for explicit confirmation. No URLs or executable data accepted. Provider names are unverified display text. Query/match mismatch warns instead of silently linking. User can remove cache item. Separate encrypted Room cache, 7-day TTL, 1,000-row cap; no existing catalog migration. No automatic external request, no TMDB endpoint in core. Cache expiry is a design limit, not a claim of TMDB license compliance.

## Isolated companion adapter (implemented; review-only)
Separate Gradle project under addons/tmdb with package nl.streamcore.metadata.tmdb. The review activity validates requests; the API client and response parser are implemented with synthetic tests. The UI intentionally does not collect tokens, invoke the network or return real matches yet. The companion is not included in the root build. CI compiles it independently. Next: Keep TMDB API token encrypted inside companion; user-supplied token/consent, HTTPS, no redirects, bounded responses, timeouts, 429/Retry-After handling, no bulk sync. Show approved official logo and required attribution in companion and appropriate attribution for metadata presented in host; resolve this with F-Droid before final design. Review actual API terms accepted during registration, image/cache rights and store/privacy disclosures; no network activation until reviewed. A generic integration contract does not automatically clear AntiFeatures; submit core alone and do not promote companion inside F-Droid build. A separate companion or separate enhanced flavor can be offered through GitHub if F-Droid reviewers require stronger separation.

Official references:
- https://f-droid.org/en/docs/Anti-Features/
- https://f-droid.org/en/docs/Inclusion_Policy/
- https://developer.themoviedb.org/docs/faq
- https://developer.themoviedb.org/docs/authentication-application
- https://developer.themoviedb.org/docs/rate-limiting
- https://developer.android.com/training/package-visibility/declaring
- https://developer.android.com/privacy-and-security/security-tips

No store submission, publication or change of repository visibility in this increment. Same-commit Core CI and integration, standalone companion compilation/tests, and release optimization checks passed on 7273a791ab9f1309b60b4d24a16610980d8c049b. Live lookup and distribution remain pending. Existing signed v0.4.3 remains latest; versionCode 15 is reserved for v0.5.0-alpha. Owner accepted v0.4.4 on 2026-12-15; its artwork code and tests are integrated here, pending combined verification.
