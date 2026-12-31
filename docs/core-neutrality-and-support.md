# Core neutrality and voluntary support — owner decision 2026-12-15

<img src="images/showcase/en/privacy.webp" alt="Yours, and it stays that way. The add-ons, all optional, and the settings." width="100%">

No account, no advertising, no tracking. What you do not switch on, does nothing.

![Catalog, history, passwords and choices stay on your device; only what you switch on asks something outside.](diagrams/tour/privacy.svg)

## Mandatory Core boundary
Core is a standalone, fully functional local-first application. All optional third-party service-specific implementation, branding, names, icons, strings, endpoints, authentication, API keys, SDKs, provider-specific IDs/matching rules, attribution, configuration, documentation and promotion belong exclusively to their separately installable add-on, not Core source, resources, manifest, dependencies, APK or public Core/store listing. No download/install suggestions, links to proprietary services/add-ons, hardcoded package names, hidden integration or automatic lookup. Generic Android activity chooser may show OS-supplied installed application labels only after an explicit user action; no provider directory or promotion. Keep generic IPC, generic records and local cache; no source credentials or history passed without explicit, scoped consent. Core must work with zero installed add-ons and offline except user-configured content sources. Provider labels received at runtime are not trusted endorsements and must not be presented as branded Core UI; use neutral result labels. Provider-specific licensing/attribution stays inside add-on; if a service requires attribution in Core itself, do not enable that integration in Core unless a compliant design is approved. Do not conceal functionality from reviewers.

Acceptance: audit Core source/resources/manifest, dependency graph, built APK (including native libraries/assets/strings), listing and network behavior; independently build/test each add-on and Core with no add-ons. Add an automated neutrality check and negative fixture before v0.5.0 exit; keep provider-specific denylist/config in engineering tooling, not shipped code. F-Droid reviewers decide actual AntiFeatures; no guarantee. Public source and separate submission remain owner-gated.

## v0.8 — Support StreamCore (voluntary donations)
- [ ] Native, localized "Buy me a coffee" / "Trakteer me op een koffie" invitation in About/Settings; optional unobtrusive support card, never interrupt playback or sync.
- [ ] Suggested copy: "Enjoy StreamCore? No ads. No subscriptions. Just your media, your rules. If it made your evening a little better, you can buy me a coffee. Every contribution helps keep StreamCore free. Thank you! — oNassau."
- [ ] Warm local vector coffee cup and steam animation, one short play when support screen opens, static fallback for reduced motion/system animation disabled; no network-loaded animation, sound, flashing, modal on startup or repeated solicitation.
- [ ] One optional dismissible invitation after meaningful successful use (initial design proposal: 10 successful sessions, no earlier than 7 days); local-only counter if implemented, no telemetry; respect "don't show again", no reminders after dismissal unless user explicitly opens Settings. No prompt during playback, errors or onboarding.
- [ ] External browser only after deliberate user click, to owner-approved verified support page; no payment SDK, embedded checkout/WebView, tracking, paid unlocks, premium entitlements, subscriptions, account requirement or transaction monitoring. Optional local thank-you, not a claim of payment. Keep named payment service branding and payment logic off Core.
- [ ] Prefer project website support page, verified upstream funding metadata and a F-Droid-friendly free/open-source donation option (see F-Droid developer FAQ). No account, URL, funding.yml or payment integration fabricated; owner must approve actual destination. Evaluate store-specific rules before enablement; if necessary omit external CTA from incompatible builds while keeping Core free.
- [ ] Test offline behavior, no available browser, dismissal persistence, reduced motion, accessibility, localization, no unsolicited network, no impact on playback/catalog, and absence of monetization dependencies. F-Droid review of actual build and links required.

### Delivered in v0.8.1 — owner request, 26 December 2026

A short personal note from oNassau closes the settings of Core and the overview of both add-ons, with one button. It opens [SUPPORT.md](../SUPPORT.md) in the browser. The owner chose Liberapay and Buy Me a Coffee. The page lists the open platform first; the owner confirmed both accounts on 26 December 2026, and `.github/FUNDING.yml` in the three repositories names the same two. Not included: the animation, the invitation after repeated use, any reminder and any payment code. Profiles that do not manage the device do not see it in Core.

| Rule | What it says | What we do |
| --- | --- | --- |
| [F-Droid FAQ](https://f-droid.org/docs/FAQ_-_App_Developers/) | Donation information should also be accessible inside the app; Liberapay, Open Collective, Bitcoin, Litecoin and Taler get their own presentation in the store | One button in the settings, Liberapay first on the page |
| [F-Droid Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/) | Donation links must be verifiable at the developer, for example in `FUNDING.yml` or the README | The page is in this repository |
| [F-Droid Anti-Features](https://f-droid.org/docs/Anti-Features/) | *Non-Free Network Services* covers apps that promote or depend entirely on a proprietary service | The apps name no payment service |
| [Google Play](https://support.google.com/googleplay/android-developer/answer/10281818) | A tip needs no Play billing if all of it reaches the creator and it unlocks nothing, not even a badge. An open-source app has been [blocked over a donation link](https://www.theregister.com/2022/03/02/google_blocks_android_foss_donations/) before | Nothing is unlocked. Review again before a Play release; a build without the button is the fallback |

Comparable apps in the [F-Droid metadata](https://gitlab.com/fdroid/fdroiddata), checked on 26 December 2026: NewPipe and Fossify Gallery combine their own donation page with Liberapay, AnkiDroid and Jellyfin use Open Collective, and Aegis uses Buy Me a Coffee without an Anti-Feature. That is practice, not a guarantee; F-Droid decides per app.

## Deferred advanced Live TV
Move former v0.8 scope intact to v1.1 after stable v1.0; preserve current basic live TV/EPG in Core. Evaluate DVR, scheduled recordings, timeshift and multiview as separately installable generic extensions if technically appropriate; no mandatory add-on or provider quota bypass. Do not add these to v1.0 scope by default.

References:
- https://f-droid.org/en/docs/Inclusion_Policy/
- https://f-droid.org/docs/Anti-Features/
- https://f-droid.org/docs/FAQ_-_App_Developers/
