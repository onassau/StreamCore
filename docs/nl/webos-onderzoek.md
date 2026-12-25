# StreamCore op LG webOS: onderzoek en plan

Onderzocht op 25 december 2026. De functietabellen gaan uit van Core v0.7.3 en Metadata Companion 0.3.0-alpha; het Mesh-deel van Core v0.7.4 en Synced Devices Mesh v0.7.0-alpha (branch `claude/focused-gauss-otab9n`). Er is niets op een echte TV getest. Wat daarvan afhangt, staat onder [Eerst meten](#eerst-meten-op-een-echte-tv).

## Conclusie

- **Het kan, als één app.** Core, metadata en synchronisatie worden drie interne modules in één pakket, met dezelfde contracten als nu.
- **Het is een nieuwe app met gedeelde regels, geen port.** Scherm, speler, opslag en netwerk worden opnieuw gebouwd. De herkennings-, bundel-, collectie- en swipe-regels kunnen uit dezelfde Kotlin-code komen.
- **De TV wordt een eindapparaat in Mesh, met een eigen metadatasleutel.** Hij speelt af, zoekt zelf metadata op, voert opzoektaken uit en deelt de uitkomst. De Android-apparaten verdelen de taken, doen het zware werk en regelen het instellen.
- **Ondergrens: webOS 5** (TV's vanaf 2020), omdat de TV van de eigenaar waarschijnlijk uit 2020 is.
- **Synchroniseren met een TV uit 2020 kan alleen via TLS 1.2.** Mesh eist nu TLS 1.3 en dat kan deze TV niet. Een aparte, beperkte TV-verbinding werkte in een proef, maar vraagt een besluit van de eigenaar.
- **De speler is het grootste risico.** Begin daarom met een kleine meet-app op de echte TV.

## De TV als eindapparaat

De vergelijking met Zigbee klopt goed: een eindapparaat praat alleen met zijn vaste contact, slaapt vaak en geeft niets door voor anderen. In dit document heet een Android-apparaat dat de TV helpt een **begeleider**, om verwarring met de Metadata Companion te voorkomen.

### Wie doet wat

| Taak | TV | Begeleider (Android) |
| --- | --- | --- |
| Zenderlijst ophalen, zoeken, afspelen, EPG | Zelf, met eigen toegang tot de provider | – |
| Titels bundelen | Zelf, met de gedeelde regels | – |
| Metadata en posters opzoeken | Zelf, met een eigen sleutel; voert ook toegewezen taken uit | Zelf, en verdeelt de taken |
| Poster Matching en MKV-inspectie vooraf | Nee | Ja, en deelt de uitkomst |
| Collecties, externe lijsten, Voor jou | Toont kant-en-klare rails | Maakt en bewerkt ze |
| Foute match herstellen | Nee | Ja; de TV neemt het over |
| Sporen en afspeelfouten | Meldt wat hij tijdens het kijken ziet | Verwerkt dit als waarneming |
| Taken verdelen, wachtrij, doorgeven aan anderen | Nee, alleen uitvoeren | Ja |
| Apparaten beheren | Alleen koppelen en ontkoppelen | Volledig |

**Zonder begeleider blijft de TV gewoon werken.** Metadata zoekt hij dan zelf op.

### Instellingen op de TV

Alleen: bron, profiel, taal van geluid en ondertitels, ondertitelgrootte, leeftijdsgrens, en "Telefoon koppelen". Geen wachtrijen, prioriteiten, add-onbeheer, diagnose of editors. Van de metadatasleutel toont de TV alleen of hij werkt; invoeren gebeurt op de telefoon.

### Eigen sleutel en verdeelde opzoektaken

Besluit van de eigenaar, 25 december 2026: ieder apparaat krijgt een eigen metadatasleutel, en een Android-apparaat zet die op de TV.

**Sleutel op de TV zetten**

1. Kies op de telefoon bij de gekoppelde TV **Metadata instellen**.
2. De app legt uit hoe je een extra account maakt in een incognitovenster, zodat je eigen account ingelogd blijft. De app kan dat venster waarschijnlijk niet zelf openen. Het extra account heeft een ander e-mailadres nodig.
3. Plak de sleutel. De telefoon test hem en stuurt hem versleuteld naar die ene TV.
4. De telefoon bewaart deze sleutel niet. Ontkoppelen op de TV zelf, of terwijl die verbonden is, wist hem. Is de TV weg, trek de sleutel dan in bij de metadatadienst.

**Taken verdelen**

1. De TV meldt: ik kan opzoeken, en ik heb nu tijd. Dat doet hij alleen als StreamCore open is en er niets speelt.
2. De begeleider wijst een klein groepje titels toe, met een tijdslimiet.
3. De TV zoekt op, bewaart de uitkomst en stuurt die terug.
4. Start er een film of valt de TV weg, dan gaan de taken na de tijdslimiet naar een ander apparaat.

De TV krijgt alleen taken voor titels die hij zelf ook heeft. De verdeling tussen apparaten bestaat nog niet: `TaskCoordinator` in Mesh werkt nu alleen binnen één apparaat.

**Wat een extra sleutel wel en niet oplevert**

| | |
| --- | --- |
| Los intrekken | Ja. Een gelekte TV-sleutel raakt de telefoons niet. Dat is belangrijk, want deze TV bewaart sleutels zonder beveiligde hardware |
| Meer snelheid | Niet door de sleutel, wel door het extra apparaat |

De dienst noemt een grens in de eigen documentatie rond 40 aanvragen per seconde. De Companion houdt zichzelf op hoogstens 45 per minuut. Vijf apparaten samen doen dus nog geen 4 per seconde, ook met één gedeelde sleutel. Volgens oudere antwoorden op het forum van de dienst geldt de grens per IP-adres; de documentatie zegt dat niet.

Daarom:

- Het hele huishouden houdt één gezamenlijk tempo aan, ongeacht het aantal sleutels. Krijgt één apparaat het antwoord "te veel aanvragen", dan wachten ze allemaal.
- Een apparaat wisselt nooit van sleutel om een grens te omzeilen.
- Een eigen sleutel is de standaard. Wie geen extra account wil, kan dezelfde sleutel gebruiken.

Twee punten staan nog open:

- In de API-voorwaarden staat geen verbod op meer accounts per persoon. De algemene voorwaarden konden niet worden geopend. **Lees die na voordat de app dit aanraadt.**
- `distributed-stream-intelligence-roadmap.md` verbiedt nu het verspreiden van sleutels over apparaten om limieten te vergroten. Pas die regel aan: overdragen aan een eigen TV mag, limieten omzeilen niet.

### Zo verloopt het contact

1. De TV toont een QR-code. De telefoon scant die; zo werkt koppelen in Mesh nu al.
2. De TV zoekt zijn begeleiders zodra StreamCore op de TV opent en **maakt zelf de verbinding**. Is de app dicht, dan is de TV weg en wacht alles op de telefoon.
3. De TV vraagt gericht naar wat op het scherm staat. De begeleider antwoordt en stuurt daarnaast wat hij had klaarstaan.
4. De TV bewaart de antwoorden zelf en vraagt alleen naar wat ontbreekt.

De telefoon moet dan wel bereikbaar zijn: StreamCore staat open, of de bestaande achtergrondstand van Mesh staat aan. Met meer begeleiders kiest de TV de eerste die antwoordt.

De bestaande regel blijft gelden: alleen kennis over titels die beide apparaten bij dezelfde provider hebben. Titels, adressen en accounts gaan niet over de lijn, alleen codes.

### Extra's die hierdoor mogelijk worden

| Functie | Hoe | Nodig |
| --- | --- | --- |
| **Speel af op TV** | De telefoon stuurt de code van een titel; de TV zoekt die op in de eigen catalogus | StreamCore open op de TV |
| **Verder kijken op een ander apparaat** | De kijkpositie per profiel delen | Besluit: Mesh deelt nu bewust geen kijkgeschiedenis |
| **TV instellen vanaf de telefoon** | De provider eenmalig overdragen | Besluit: Mesh deelt nu nooit inloggegevens |
| **Samen swipen** | De TV toont de stand en de match; telefoons swipen | Bouwt op de live kamers van Core v0.7.4 |

### Wat er in Mesh en Core moet komen

`platform-architecture.md` houdt hier al rekening mee: elk apparaat meldt wat het kan, en "never assume a TV can act as a hub".

| Onderdeel | Nu | Nodig |
| --- | --- | --- |
| Rol | Elk apparaat is gelijk | Rol `eindapparaat`, vastgelegd bij het koppelen. Zo'n apparaat voert alleen opzoektaken uit, verdeelt niets en heeft minder rechten |
| Verbinding | TLS 1.3 in twee richtingen | Daarnaast een aparte TLS 1.2-ingang, alleen voor eindapparaten |
| Blijvend kanaal | Live kamers (SCL1): wie de kamer opent, maakt de verbinding | Past goed: de TV opent de kamer. Wel een stille soort, want een kamer geeft nu een melding op de telefoon |
| Opzoektaken | Alleen lokaal geregeld | Toewijzen, tijdslimiet, teruggeven en een gezamenlijk tempo |
| Metadatasleutel | Wordt nooit verstuurd | Apart bericht van telefoon naar één TV, na bevestiging; nooit via gewone synchronisatie |
| Omschrijving en poster | Alleen als je zelf op synchroniseren drukt | Blijft zo: de TV zoekt ze zelf op bij een ontvangen herkenning |
| Series | Bundelsync deelt alleen films | Uitbreiden naar series; zonder dat is de TV half gevuld |
| Rails | Niet gedeeld | Nieuw bericht met een titel, volgorde en codes |

Mesh verzorgt de rol en de verbinding. Core bepaalt de inhoud. Dit is ook bruikbaar voor een latere Samsung-versie.

### Proef: kan een TV uit 2020 veilig verbinden?

Getest op een pc met Node 8.12.0, dezelfde versie als in webOS 5, tegen een Java-server als vervanger voor de telefoon. Beide kanten hadden een P-256-sleutel en controleerden elkaars vastgelegde sleutel.

| Test | Uitkomst |
| --- | --- |
| TLS 1.3, zoals Mesh nu eist | Mislukt: niet ondersteund |
| TLS 1.2 met ECDHE-ECDSA en AES-256-GCM, 400 KB | Gelukt |
| Onbekend apparaat meldt zich als TV | Geweigerd |
| Andere sleutel dan die van de gekoppelde telefoon | Geweigerd door de TV |
| Zelf een sleutel en certificaat maken, zonder extra pakket | Gelukt |

**Advies: TLS 1.2 toestaan, uitsluitend voor eindapparaten.** Tussen Android-apparaten verandert niets. De nadelen:

- Bij TLS 1.2 gaan de certificaten leesbaar over het netwerk. Iemand op je wifi kan de TV dus herkennen, maar de inhoud niet lezen.
- Deze TV bewaart zijn sleutel zonder beveiligde hardware, en Node 8 krijgt geen beveiligingsupdates meer. Daarom krijgt de TV weinig rechten en is hij met één druk te ontkoppelen.
- Sta alleen de geteste versleuteling toe, zonder hervatten of heronderhandelen van sessies.

Zelf TLS 1.3 in JavaScript bouwen raad ik af: eigen cryptografie is riskanter dan een beperkte TLS 1.2. TV's vanaf webOS 22 hebben Node 12 en kunnen gewoon TLS 1.3 gebruiken.

## Waarom één app

| | Android | webOS |
| --- | --- | --- |
| Koppeling tussen apps | Binder, met controle van de ondertekenaar | Geen gelijkwaardige controle gevonden |
| Installeren | Drie APK's | Drie keer Developer Mode of drie winkelkeuringen |
| Reden voor losse add-ons | F-Droid AntiFeatures | Speelt hier niet |

De scheiding blijft in de code bestaan:

- Core kent alleen de bestaande contracten (`MetadataWire`, `lists.v1`, `episodes.v1`, trailers, bundelsync). De aanroep gaat direct in plaats van via Binder.
- Core importeert nooit een module. De controle op Core-neutraliteit blijft gelden.
- Synchronisatie en trailers staan standaard uit en hebben elk een eigen toestemming. Zonder die modules werkt de TV volledig als speler. De metadatamodule op de TV start zodra er een sleutel is.

`platform-architecture.md` laat zo'n directe koppeling per platform al toe.

## Opbouw

| Deel | Draait in | Taak |
| --- | --- | --- |
| Interface en speler | Webapp (Chromium) | Schermen, bediening, `<video>` |
| Gedeelde regels | Webapp, in een worker | Kotlin, vertaald naar JavaScript |
| Catalogus | IndexedDB in de webapp | Titels, bundels, collecties, kijkstatus |
| Netwerk | JS-service (Node.js) in hetzelfde pakket | Providers, EPG, ondertitels uitlezen, trailers, Mesh |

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

Daarna zijn dezelfde 48 tests gedraaid op de oudere versies van webOS 5:

| Omgeving | Vergelijkbaar met | Uitkomst |
| --- | --- | --- |
| Node 10 (V8 6.8) | De webapp op webOS 5 (Chromium 68) | 48 van 48 |
| Node 8 (V8 6.2) | De service op webOS 5 | 38 van 48: deze versie kent `\p{…}` in een regex niet |

De titelregels moeten dus in de webapp draaien en niet in de service. Dat is ook de gekozen opbouw.

Elf testfuncties die Android-gebonden hulpfuncties aanroepen en `SeamlessFailover.kt` (coroutines) vielen buiten de proef. Snelheid op een TV is niet gemeten.

Core telt 20.492 regels: 2.191 zonder Android-afhankelijkheid, 6.713 met platformcode en 11.588 in bestanden met interface. In die platformbestanden zitten ook herbruikbare regels, zoals in `SwipeLogic.kt` en `Recommendations.kt`. Die moeten eerst worden losgemaakt.

## Wat lukt wel, wat niet

Deze tabellen tonen wat technisch kan. Wat de TV zelf doet en wat de begeleider doet, staat onder [Wie doet wat](#wie-doet-wat).

✅ kan · 🟡 kan, met een beperking of andere aanpak · 🔴 kan niet

### Kijken

| Functie | | Toelichting |
| --- | --- | --- |
| Xtream, M3U, EPG importeren | ✅ | Via de service |
| Films en series (MP4, MKV) | ✅ | H.264, HEVC en Dolby Digital (Plus) staan in LG's formaatlijsten; AV1 en VP9 ook, op Ultra HD-modellen |
| Live TV | 🟡 | HLS is ondersteund. Een doorlopende TS-stream is niet bewezen; Core kan al om HLS vragen als de provider geen TS aanbiedt |
| DTS-geluid | 🟡 | Voor webOS 5 noemt LG DTS in MKV; vanaf webOS 23 alleen op bepaalde modellen |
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
| Automatic Poster Matching | 🟡 | De begeleider rekent, de TV ontvangt de uitkomst |
| Billboard, rails, seriepagina | ✅ | Opnieuw ontworpen voor kijken op afstand; bewegingseffecten beperkt houden |
| Externe lijsten, collecties, beschikbaarheid | ✅ | De begeleider levert de rails; de TV bepaalt zelf wat beschikbaar is |
| Collectie-editor | 🟡 | Op de begeleider; de TV toont het resultaat |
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
| Ieder swipet op de eigen telefoon, TV toont de stapel | 🟡 | Sterkste TV-idee. Samen swipen via Mesh bestaat sinds Core v0.7.4, maar een deelnemer die alleen toont nog niet |

### Metadata, trailers en synchronisatie

| Functie | | Toelichting |
| --- | --- | --- |
| Metadata, posters, personen | ✅ | Zelf, met een eigen sleutel die de telefoon op de TV zet |
| Trailers zonder YouTube | ✅ | MP4 of HLS via de service |
| Trailers via Tor/SOCKS | 🟡 | Er is geen Orbot op de TV; alleen met een proxy elders in huis. Niet in de eerste versie |
| Bundelsync met telefoons | 🟡 | Vanaf webOS 22 met TLS 1.3; op webOS 5 en 6 alleen met de aparte TV-verbinding |
| Koppelen met QR | ✅ | De TV toont de code en de telefoon scant. Eén scan koppelt beide kanten al sinds Mesh v0.6.0. De TV moet daarvoor kort een verbinding kunnen aannemen (meetvraag 7) |
| Koppelen met NFC, camera of Bluetooth | 🔴 | Niet inplannen; niet nodig naast QR |
| "Altijd bereikbaar" | 🔴 | Een service stopt zonder actieve vraag na 5 seconden en LG raadt minutenlang draaien af. Wachtrij en aflevering werken zodra de app open is |

## Welke TV's

| webOS | Jaar | Chromium | Node.js | Advies |
| --- | --- | --- | --- | --- |
| 26 / 25 / 24 | 2026–2024 | 132 / 120 / 108 | 20 / 16 / 16 | Volledig; wachtwoorden te versleutelen met een sleutel in beveiligde hardware |
| 23 / 22 | 2023–2022 | 94 / 87 | 12 / 12 | Volledig; die versleuteling is alleen softwarematig |
| 6 / 5 | 2021–2020 | 79 / 68 | 8 / 8 | Volledig, met de aparte TV-verbinding. **Doelplatform: webOS 5** |
| 4 en ouder | tot 2019 | 53 of lager | 0.12 of lager | Niet doen: mist functies die de titelherkenning nodig heeft |

Een TV uit 2020 heeft normaal webOS 5. Controleer dit op de TV bij de TV-informatie in de instellingen. Een upgrade naar een nieuwere webOS voor modellen uit 2020 heb ik niet gevonden. Test op de oudste versie: wat daar werkt, is de basis voor nieuwere TV's.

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
| 7 | Kan de service op het thuisnetwerk zoeken, verbinden en kort een verbinding aannemen? | Koppelen met een code die de TV zelf bij de telefoon ophaalt |
| 8 | Hoe snel start een trailer op de swipe-kaart? | Trailer pas na een toets |
| 9 | Blijft de verbinding met de telefoon staan tijdens een film? | Opnieuw verbinden bij pauze en na afloop |

Vragen 1, 2 en 5 bepalen of we doorgaan.

## Fasen

| Fase | Inhoud | Klaar als |
| --- | --- | --- |
| 0 | Meet-app | Alle negen vragen zijn op de TV uit 2020 beantwoord |
| 1 | Gedeelde regels losmaken in Core | Android ongewijzigd en dezelfde tests groen op JVM én JavaScript |
| 2 | TV-app zelfstandig: bronnen, live TV, films, series, EPG, hervatten | Een avond kijken met een eigen bron |
| 3 | TV als eindapparaat: rol, TV-verbinding, koppelen, eigen sleutel, metadata en verdeelde opzoektaken | Telefoon koppelt met één scan, en telefoon en TV verdelen een lijst zonder dubbel werk |
| 4 | Rails van de begeleider, Speel af op TV, en na besluit instellen en verder kijken | Werkt met een echte telefoon en TV |
| 5 | Smart Play, failover, ondertitels, trailers, swipe | Gedrag per webOS-versie vastgelegd |
| 6 | Winkelversie | LG's checklist ingevuld en antwoord over IPTV-beleid |

Fase 1 helpt ook Android en een latere Samsung-versie (Tizen). Het Android-deel van fase 3 kan al beginnen zonder TV: een klein testprogramma op Node 8 speelt dan de TV, ook in de automatische controles.

Bouw de TV-app in een eigen repository, die vaste commits van de drie bestaande repositories gebruikt. Zo blijft Core vrij van dienstnamen en blijft de Android-release ongemoeid.

## Besluiten voor de eigenaar

1. Akkoord met één app met interne modules, en Kotlin/JS voor de regels met TypeScript voor de interface?
2. **Akkoord met TLS 1.2, alleen voor eindapparaten?** Zonder dit kan de TV uit 2020 niet synchroniseren. Advies: ja.
3. **Mag de telefoon ook de providergegevens eenmalig aan de TV geven?** Voor de metadatasleutel is dit besloten; de providergegevens wijken nog af van "never share credentials". Advies: ja, als losse handeling met eigen bevestiging, nooit via automatische synchronisatie.
4. **Mag de TV de kijkpositie delen?** Mesh deelt nu geen kijkgeschiedenis. Advies: ja, standaard uit, per profiel aan te zetten en nooit voor kinderprofielen. Voor jou op de TV valt onder dezelfde keuze, omdat het uit kijkgedrag volgt.
5. Welk model en welke webOS-versie heeft de TV precies?
6. Gaat webOS vóór of na de geplande Android TV-versie (v0.9.x)? De bediening op afstand kan één ontwerp delen.
