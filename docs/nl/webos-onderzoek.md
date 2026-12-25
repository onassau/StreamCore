# StreamCore op LG webOS: onderzoek en plan

Onderzocht op 25 december 2026, tegen Core v0.7.3 (code 103) en Metadata Companion 0.3.0-alpha (branch `claude/focused-gauss-otab9n`) en Synced Devices Mesh v0.6.0-alpha (`develop`). Er is niets op een echte TV getest. Wat daarvan afhangt, staat onder [Eerst meten](#eerst-meten-op-een-echte-tv).

## Conclusie

- **Het kan, als één app.** Core, metadata en synchronisatie worden drie interne modules in één pakket, met dezelfde contracten als nu.
- **Het is een nieuwe app met gedeelde regels, geen port.** Scherm, speler, opslag en netwerk worden opnieuw gebouwd. De herkennings-, bundel-, collectie- en swipe-regels kunnen uit dezelfde Kotlin-code komen.
- **Vrijwel alle functies kunnen mee**, ook discovery, collecties, "Voor jou" en swipe. Niet mogelijk zijn meldingen buiten de app en permanent werken op de achtergrond.
- **Ondergrens: webOS 22** (TV's vanaf 2022).
- **De speler is het grootste risico.** Begin daarom met een kleine meet-app op een echte TV.

## Waarom één app

| | Android | webOS |
| --- | --- | --- |
| Koppeling tussen apps | Binder, met controle van de ondertekenaar | Geen gelijkwaardige controle gevonden |
| Installeren | Drie APK's | Drie keer Developer Mode of drie winkelkeuringen |
| Reden voor losse add-ons | F-Droid AntiFeatures | Speelt hier niet |

De scheiding blijft in de code bestaan:

- Core kent alleen de bestaande contracten (`MetadataWire`, `lists.v1`, `episodes.v1`, trailers, bundelsync). De aanroep gaat direct in plaats van via Binder.
- Core importeert nooit een module. De controle op Core-neutraliteit blijft gelden.
- Metadata, trailers en synchronisatie staan standaard uit en hebben elk een eigen toestemming. Zonder die modules werkt Core volledig.

`platform-architecture.md` laat zo'n directe koppeling per platform al toe.

## Opbouw

| Deel | Draait in | Taak |
| --- | --- | --- |
| Interface en speler | Webapp (Chromium) | Schermen, bediening, `<video>` |
| Gedeelde regels | Webapp, in een worker | Kotlin, vertaald naar JavaScript |
| Catalogus | IndexedDB in de webapp | Titels, bundels, collecties, kijkstatus |
| Netwerk | JS-service (Node.js) in hetzelfde pakket | Providers, EPG, MKV-inspectie, trailers, Mesh |

**De service is noodzakelijk.** Een lokaal geïnstalleerde webapp valt onder CORS, en veel IPTV-providers sturen de benodigde header waarschijnlijk niet. LG verwijst daarvoor naar een gehoste webapp ([forum](https://forum.webostv.developer.lge.com/t/how-are-we-supposted-to-handle-cors-with-a-non-hosted-app/28241)), maar dan heb je een server nodig en blokkeert de browser waarschijnlijk providers die alleen HTTP bieden. Een Node-service heeft geen CORS-beperking.

**LG's eigen database valt af.** DB8 heeft 10 MB, gedeeld door alle apps ([DB8 FAQ](https://webostv.developer.lge.com/develop/guides/db8-faq)).

### Techniekkeuze

| Optie | Oordeel |
| --- | --- |
| **Kotlin/JS voor de regels, TypeScript voor de interface** | Aanbevolen |
| Alles in TypeScript | Kan, maar dan onderhoud je de matchingregels twee keer en lopen ze uiteen |
| Compose Multiplatform (Wasm) | Kotlin/Wasm vraagt Chrome 119, dus pas vanaf webOS 25 |
| Flutter voor webOS | Pas [vanaf webOS 26](https://webostv.developer.lge.com/develop/guides/flutter-for-webos) en zou alle code vervangen |

### Proef: werkt de Kotlin-code op een JavaScript-engine?

Ja. Veertien Core-bestanden plus de regels voor aanbevelingen en swipe-uitslagen zijn vertaald naar JavaScript en gedraaid met de bestaande unittests, in Node 22 op een pc.

| Meting | Uitkomst |
| --- | --- |
| Tests direct geslaagd | 39 van 48 |
| Na aanpassing | 48 van 48 |
| Oorzaak van de fouten | `(?i)` in een regex (4 plekken) en één fout in de proefcode zelf |
| Andere wijziging in de Core-code | 1: een cache die een Java-klasse uitbreidt |
| Vervangende code voor Java-onderdelen | Ongeveer 50 regels |

Elf testfuncties die Android-gebonden hulpfuncties aanroepen en `SeamlessFailover.kt` (coroutines) vielen buiten de proef. Snelheid op een TV is niet gemeten.

Core telt 20.492 regels: 2.191 zonder Android-afhankelijkheid, 6.713 met platformcode en 11.588 in bestanden met interface. In die platformbestanden zitten ook herbruikbare regels, zoals in `SwipeLogic.kt` en `Recommendations.kt`. Die moeten eerst worden losgemaakt.

## Wat lukt wel, wat niet

✅ kan · 🟡 kan, met een beperking of andere aanpak · 🔴 kan niet

### Kijken

| Functie | | Toelichting |
| --- | --- | --- |
| Xtream, M3U, EPG importeren | ✅ | Via de service |
| Films en series (MP4, MKV) | ✅ | H.264, HEVC en Dolby Digital (Plus) staan in LG's formaatlijsten; AV1 en VP9 ook, op Ultra HD-modellen |
| Live TV | 🟡 | HLS is ondersteund. Een doorlopende TS-stream is niet bewezen; Core kan al om HLS vragen als de provider geen TS aanbiedt |
| DTS-geluid | 🟡 | Vanaf webOS 23 alleen op bepaalde modellen |
| Ander audiospoor kiezen | 🟡 | Volgens andere projecten mogelijk op webOS 24, wisselend per versie |
| Ondertitels in een MKV | 🟡 | LG noemt alleen WebVTT. We moeten ze zelf uitlezen en tonen; beeldondertitels (PGS) later |
| Afspeelsnelheid | 🔴 | LG: anders dan 1.0 niet ondersteund |
| Hervatten, volgende aflevering | ✅ | |
| Smart Play | 🟡 | De rangschikking kan mee; er zijn minder meetgegevens van de speler |
| Seamless Failover | 🟡 | Kan, maar de speler geeft alleen algemene fouten en geen HTTP-status |
| HTTP-toestemming bij doorverwijzing | 🟡 | `<video>` volgt doorverwijzingen zelf. Vooraf controleren via de service kan een providerverbinding kosten |
| Eigen User-Agent bij afspelen | 🟡 | Niet instelbaar op `<video>`; alleen via een lokale doorgifte in de service |

### Bibliotheek en discovery

| Functie | | Toelichting |
| --- | --- | --- |
| Seamless bundels, zoeken, filters, profielen | ✅ | Gedeelde regels |
| Automatic Poster Matching | 🟡 | Kan; afbeeldingen moeten via de service en het rekenwerk is zwaar voor een TV |
| Billboard, rails, seriepagina | ✅ | Opnieuw ontworpen voor kijken op afstand; bewegingseffecten beperkt houden |
| Externe lijsten, collecties, beschikbaarheid | ✅ | De metadatadienst staat CORS toe; getest met een aanroep |
| Collectie-editor | 🟡 | Kan, maar is omslachtig met een afstandsbediening. Kiezen en ordenen op TV, uitgebreid bewerken later via de telefoon |
| Voor jou, met reden | ✅ | De regels zijn getest in de proef |
| Compleetheid en releasekalender | ✅ | |
| Time Machine, My Library | ✅ | |
| Melding "nu beschikbaar" | 🔴 | LG staat [geen meldingen van andere apps](https://webostv.developer.lge.com/develop/guides/notifications) toe. Alternatief: een markering in StreamCore zelf |
| Automatisch verversen op de achtergrond | 🟡 | Alleen terwijl StreamCore open is |

### Swipe

| Functie | | Toelichting |
| --- | --- | --- |
| Swipen met de afstandsbediening | ✅ | ← nee, → ja, ↓ overslaan, OK voor details |
| Slepen met de Magic Remote | 🟡 | De cursor werkt als muis; de pijltjes blijven de hoofdbediening |
| Om de beurt op één scherm | ✅ | Past goed bij een TV: iedereen ziet dezelfde kaart |
| Stapel uit elke rail, leeftijdsgrens, matches | ✅ | Gedeelde regels; de telling van matches is getest in de proef |
| Trailer op de kaart | 🟡 | Eén speler tegelijk, zoals nu al. De starttijd na 0,7 seconde rust moet worden gemeten |
| Ieder swipet op de eigen telefoon, TV toont de stapel | 🟡 | Sterkste TV-idee. Hangt af van fase 8 (swipe via Mesh), die nog niet is gebouwd |

### Metadata, trailers en synchronisatie

| Functie | | Toelichting |
| --- | --- | --- |
| Metadata, posters, personen | ✅ | Met je eigen sleutel, zoals nu |
| Trailers zonder YouTube | ✅ | MP4 of HLS via de service |
| Trailers via Tor/SOCKS | 🟡 | Er is geen Orbot op de TV; alleen met een proxy elders in huis. Niet in de eerste versie |
| Bundelsync met telefoons | 🟡 | Mesh eist TLS 1.3. Dat zit in Node 12 en hoger, dus vanaf webOS 22 |
| Koppelen met QR | ✅ | De TV toont de code en de telefoon scant. Eén scan koppelt beide kanten al sinds Mesh v0.6.0 |
| Koppelen met NFC, camera of Bluetooth | 🔴 | Niet inplannen; niet nodig naast QR |
| "Altijd bereikbaar" | 🔴 | Een service stopt zonder actieve vraag na 5 seconden en LG raadt minutenlang draaien af. Wachtrij en aflevering werken zodra de app open is |

## Welke TV's

| webOS | Jaar | Chromium | Node.js | Advies |
| --- | --- | --- | --- | --- |
| 26 / 25 / 24 | 2026–2024 | 132 / 120 / 108 | 20 / 16 / 16 | Volledig; wachtwoorden te versleutelen met een sleutel in beveiligde hardware |
| 23 / 22 | 2023–2022 | 94 / 87 | 12 / 12 | Volledig; die versleuteling is alleen softwarematig |
| 6 / 5 | 2021–2020 | 79 / 68 | 8 / 8 | Later eventueel, zonder synchronisatie |
| 4 en ouder | tot 2019 | 53 of lager | 0.12 of lager | Niet doen: mist functies die de titelherkenning nodig heeft |

Bronnen: [web engine](https://webostv.developer.lge.com/develop/specifications/web-api-and-web-engine), [Node.js](https://webostv.developer.lge.com/develop/guides/js-service-basics), [sleutelopslag](https://webostv.developer.lge.com/develop/references/keymanager3), [formaten](https://webostv.developer.lge.com/develop/specifications/video-audio-240).

## Uitbrengen

| Route | Voor | Tegen |
| --- | --- | --- |
| **Developer Mode** | Direct mogelijk, `.ipk` via GitHub | Na 1000 uur zonder verlenging verdwijnt de app; één TV tegelijk per account ([webOS Brew](https://www.webosbrew.org/devmode/)) |
| **Homebrew Channel** | Geen tijdslimiet op een geroote TV | Alleen voor een kleine groep |
| **LG Apps (winkel)** | Enige route voor gewone gebruikers | Keuring bij elke versie, met verplichte checklist en UX-scenario |

Voor de winkel:

- LG publiceert geen duidelijke regel over IPTV-spelers met eigen bronnen. **Vraag dit vooraf na bij LG Seller Lounge.**
- De keurder heeft een testbron met rechtenvrije streams nodig.
- Alles moet werken met pijltjes, OK en Terug, en met de cursor.
- Zet `requiredACG` meteen in `appinfo.json`; dit wordt verplicht vanaf [webOS 27](https://webostv.developer.lge.com/develop/guides/acg-guide).

## Eerst meten op een echte TV

Een kleine meet-app beantwoordt deze vragen voordat we de echte app bouwen:

| # | Vraag | Als het niet lukt |
| --- | --- | --- |
| 1 | Speelt een doorlopende TS-zender? | Alleen HLS, of omzetten in de app |
| 2 | Zijn audiosporen in een MKV te wisselen? | Smart Play kiest een versie met de juiste standaardtaal |
| 3 | Lopen zelf uitgelezen ondertitels gelijk? | Eerste versie zonder ingebedde ondertitels |
| 4 | Speelt een stream na HTTPS → HTTP? | Lokale doorgifte |
| 5 | Hoe snel zijn import, zoeken en rails met 100.000 titels in IndexedDB? | Kleinere index of selectie van categorieën |
| 6 | Blijft de service actief tijdens een lange import? | Import in delen |
| 7 | Accepteert de service een TLS 1.3-verbinding van een telefoon? | De TV maakt zelf de verbinding |
| 8 | Hoe snel start een trailer op de swipe-kaart? | Trailer pas na een toets |

Vragen 1, 2 en 5 bepalen of we doorgaan.

## Fasen

| Fase | Inhoud | Klaar als |
| --- | --- | --- |
| 0 | Meet-app | Alle acht vragen zijn op minstens één TV beantwoord |
| 1 | Gedeelde regels losmaken in Core | Android ongewijzigd en dezelfde tests groen op JVM én JavaScript |
| 2 | Eerste alpha: bronnen, import, live TV, films, series, EPG, hervatten | Een avond kijken met een eigen bron |
| 3 | Metadata, collecties, Voor jou, kalender, swipe op één scherm | Bediening volledig met pijltjes |
| 4 | Smart Play, failover, ondertitels, trailers | Gedrag per webOS-versie vastgelegd |
| 5 | Synchronisatie en instellen via de telefoon | Echte telefoon en TV wisselen een bundel uit |
| 6 | Winkelversie | LG's checklist ingevuld en antwoord over IPTV-beleid |

Fase 1 helpt ook Android en een latere Samsung-versie (Tizen). Provider- en metadatagegevens typen op een TV is onprettig; instellen via een versleutelde overdracht vanaf de telefoon verdient daarom in fase 5 voorrang.

Bouw de TV-app in een eigen repository, die vaste commits van de drie bestaande repositories gebruikt. Zo blijft Core vrij van dienstnamen en blijft de Android-release ongemoeid.

## Besluiten voor de eigenaar

1. Akkoord met één app met interne modules?
2. Akkoord met webOS 22 als ondergrens?
3. Akkoord met Kotlin/JS voor de regels en TypeScript voor de interface?
4. Welke LG-TV (model en webOS-versie) is beschikbaar voor fase 0?
5. Gaat webOS vóór of na de geplande Android TV-versie (v0.9.x)? De bediening op afstand kan één ontwerp delen.
