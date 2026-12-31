# StreamCore op LG webOS: onderzoek en plan

[Handbook](../README.md)

Onderzocht op 25 december 2026. De functietabellen gaan uit van Core v0.7.3 en Metadata Companion 0.3.0-alpha; het Mesh-deel van Core v0.7.4 en Synced Devices Mesh v0.7.0-alpha (branch `claude/focused-gauss-otab9n`). Er is niets op een echte TV getest. Wat daarvan afhangt, staat onder [Eerst meten](#eerst-meten-op-een-echte-tv).

## Conclusie

- **Het kan, als één app.** Core, metadata en synchronisatie worden drie interne modules in één pakket, met dezelfde contracten als nu.
- **Het is een nieuwe app met gedeelde regels, geen port.** Scherm, speler, opslag en netwerk worden opnieuw gebouwd. De herkennings-, bundel-, collectie- en swipe-regels kunnen uit dezelfde Kotlin-code komen.
- **De TV wordt een eindapparaat in Mesh, met een eigen metadatasleutel.** Hij speelt af, zoekt zelf metadata op, voert opzoektaken uit en deelt de uitkomst. De Android-apparaten verdelen de taken, doen het zware werk en regelen het instellen.
- **Doelplatform: webOS 4.0.** De TV van de eigenaar is een LG OLED55E8PLA uit 2018, met Chromium 53 en Node 0.12.2. Dat is krap, maar de proeven slagen ook op die versies.
- **De TV verbindt met Mesh via TLS 1.2.** Mesh eist nu TLS 1.3 en dat kan deze TV niet. De eigenaar heeft TLS 1.2 toegestaan, alleen voor eindapparaten.
- **Verder kijken werkt straks op alle apparaten en voor alle profielen**, en apparaten houden rekening met één stream per account.
- **Begin met Streamen naar.** De telefoon stuurt een stream naar de TV en wordt de afstandsbediening. Dat is het snelst bruikbaar en test meteen de speler, het grootste risico.

## Eerste stap: Streamen naar

**Gebouwd als testversie; sinds v0.7.7 via DLNA**, nog niet op een echte TV getest: [werking en grenzen](../technical/stream-to-device.md) (Engels).

Voorstel van de eigenaar, 25 december 2026: begin klein. De telefoon stuurt een stream met ondertitels naar de TV en is daarna de afstandsbediening. De volledige TV-app volgt later en gebruikt dezelfde bediening.

### Wat de gebruiker ziet

1. Tik in de speler of bij een titel op het icoon **Streamen naar**.
2. Kies een apparaat. Eerder gebruikte apparaten staan bovenaan, met een StreamCore-teken bij apparaten waarop StreamCore draait.
3. De stream op de telefoon sluit, de positie wordt bewaard en de TV gaat op dat punt verder.
4. De telefoon toont de afstandsbediening: pauze, spoelen, geluid, ondertitels, audiospoor, volgende aflevering en stoppen. Een kleine balk blijft zichtbaar in de app en in de meldingen.

De positie komt terug naar de telefoon, dus verder kijken werkt meteen.

### Twee manieren om op de TV te komen

| | A. Zonder installatie | B. StreamCore op de TV |
| --- | --- | --- |
| Hoe | De telefoon laat de TV-browser een pagina openen die op de telefoon staat | Dezelfde pagina, als geïnstalleerde app |
| Installeren | Niets; één keer toestemming op de TV | Developer Mode, met verlenging |
| Verbinding | Onversleuteld op het thuisnetwerk | Versleuteld via Mesh |
| Beeld | Mogelijk een browserbalk in beeld | Altijd volledig scherm |
| Zonder telefoon te gebruiken | Nee | Later wel |

LG-TV's laten apps op het netwerk na toestemming een webadres openen, een app starten, pauzeren en het volume regelen (`system.launcher/open` en `media.controls`, zoals beschreven bij [lgtv2](https://www.npmjs.com/package/lgtv2)). **Probeer A eerst.** De pagina is voor B grotendeels opnieuw te gebruiken.

DLNA is een mogelijke terugval voor andere merken. Van ondertitels en audiosporen kiezen via DLNA vond ik op LG geen betrouwbare beschrijving.

### Proef

Een kleine server speelde de telefoon en Chromium 53 (Electron 1.4) speelde de TV-browser. De video kwam van een ander adres zonder CORS-header, zoals bij een provider.

| Test | Uitkomst |
| --- | --- |
| Starten op 20 seconden | Gelukt |
| Pauze, spoelen en hervatten vanaf de telefoon | Gelukt |
| Ondertitels wisselen tussen Nederlands en Engels tijdens het afspelen | Gelukt |
| Positie terugmelden | Gelukt |
| Verbinden met een verkeerde sleutel | Geweigerd |

Niet getest: de browser van de TV zelf, MKV, live TV en audiosporen.

### Grenzen

| Onderdeel | Verwachting |
| --- | --- |
| Losse ondertitels (SRT, WebVTT) | Goed: de telefoon zet ze om en biedt ze aan |
| Ondertitels in een MKV | Lastig. De browser geeft ze waarschijnlijk niet door, en zelf uitlezen op de telefoon kost een tweede verbinding |
| Audiospoor wisselen | Ondersteund vanaf webOS 3 volgens het [LG-forum](https://forum.webostv.developer.lge.com/t/video-multi-audio/24156), maar andere apps melden problemen met MKV. Meten |
| Telefoon uit of buiten bereik | De TV speelt door, want hij haalt de stream zelf op. De bediening komt terug zodra de telefoon er weer is |

**Doorgeven via de telefoon** kan de oplossing zijn voor MKV-ondertitels en audiosporen: de telefoon haalt de stream op, kiest de sporen en geeft het beeld door. Dat is één verbinding met de provider en de TV ziet geen accountgegevens. Het kost wel batterij, en de telefoon moet in huis blijven. Dit wordt een latere, losse keuze.

**Accountgegevens:** een streamadres bevat vaak je inlognaam en wachtwoord. Bij A gaat dat onversleuteld over je eigen wifi. Het adres komt niet in de browsergeschiedenis, omdat het pas na het openen van de pagina wordt verstuurd. De lijst met TV's vermeldt dit.

### Onthouden apparaten

| Gegeven | Gebruik |
| --- | --- |
| Naam, soort en laatst gebruikt | Volgorde in de lijst |
| StreamCore aanwezig of niet | Teken in de lijst en keuze tussen A en B |
| Wat er werkte (formaten, audiosporen) | Een versie kiezen die deze TV aankan |
| Toestemmingssleutel van de TV | Versleuteld bewaard, zodat de TV niet steeds vraagt |

Vergeten kan per apparaat. Een ander adres op het netwerk maakt niet uit: de TV wordt herkend aan zijn eigen kenmerk.

De ontvanger is een los onderdeel in Core. Voor A is Mesh niet nodig.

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

### Providergegevens

Besluit van de eigenaar, 25 december 2026: de telefoon mag ze op de TV zetten, en je kunt ze ook gewoon op de TV invoeren.

- **Op de TV:** server, gebruikersnaam en wachtwoord, of een M3U-link. Dit werkt zonder telefoon.
- **Via de telefoon:** kies bij de gekoppelde TV welke accounts mee moeten. Bevestig één keer. Dit gebeurt nooit via gewone synchronisatie.

### Eén stream per account

Vrijwel elke provider staat per account één stream tegelijk toe. Het gezin van de eigenaar heeft daarom twee accounts bij dezelfde provider. De apparaten kunnen daar samen rekening mee houden.

**Bij het starten van een stream**

1. Is het vaste account van dit apparaat vrij, dan wordt dat gebruikt.
2. Zo niet, dan een ander vrij account bij dezelfde provider.
3. Is alles bezet, dan toont het scherm wie er kijkt, bijvoorbeeld "TV woonkamer" en "Tablet". Je kiest **Overnemen** of **Annuleren**. Bij overnemen stopt het andere apparaat eerst en bewaart het zijn positie.

**Regels**

| Regel | Waarom |
| --- | --- |
| Elk apparaat heeft een vast voorkeursaccount | Voorkomt botsingen, ook als apparaten elkaar even niet zien |
| Kijken gaat voor. MKV-inspectie gebruikt alleen een vrij account en stopt zodra iemand wil kijken | Inspectie bezet ook een verbinding |
| Eerst de oude stream sluiten, dan de nieuwe openen | Geldt bij zappen en bij doorgeven aan een ander apparaat |
| Weigert de provider, dan kort wachten en één keer opnieuw | Sommige providers geven een verbinding vertraagd vrij |
| Een apparaat dat 12 seconden niets laat horen, telt niet meer als kijker | Zelfde grens als bij de live kamers |
| Apparaten noemen een account alleen met een code | Inlognamen gaan niet over de lijn |

**Wat er al is:** Core leest bij Xtream-accounts hoeveel verbindingen actief en toegestaan zijn. Dat vangt ook kijkers buiten StreamCore, maar kan achterlopen. **Wat ontbreekt:** Core gebruikt dit nog niet bij het afspelen, en apparaten vertellen elkaar niet wie er kijkt.

**Twee accounts, één catalogus.** Core behandelt elk account nu als losse bron. Voor dit plan worden accounts bij dezelfde provider één bron met meer logins. Dat scheelt de TV ook een dubbele import. Bij Xtream bestaat het streamadres uit server, account en titelnummer, dus wisselen is eenvoudig. Controleer wel eerst of de titelnummers en pakketten van beide accounts gelijk zijn. Bij M3U staat het account in elke link en moet de link uit de lijst van het andere account komen.

`distributed-stream-intelligence-roadmap.md` zegt nu dat je geen ander account mag proberen als het eerste is geblokkeerd. Voor eigen accounts en alleen om te kijken wordt dat: wisselen mag naar een account dat vrij is.

### Verder kijken op elk apparaat

Besluit van de eigenaar, 25 december 2026: dit geldt voor alle profielen op alle gekoppelde apparaten, dus ook tussen telefoons en tablets. Er komt geen uitzondering voor kinderprofielen. Dit vervangt de regel dat Mesh geen kijkgeschiedenis deelt.

| Onderwerp | Nu in Core | Nodig |
| --- | --- | --- |
| Profielen | Elk apparaat maakt eigen, willekeurige profielcodes | Bij koppelen profielen met dezelfde naam voorstellen als één persoon; je bevestigt dat één keer |
| Welke titel | De positie hangt aan het volledige streamadres, inclusief account | Een code uit provider, soort en titel; bij series ook seizoen en aflevering. Zo werkt het ook met het andere account |
| Nieuwste stand | Elke wijziging heeft al een oplopend revisienummer | De hoogste revisie wint. Verwijderd en gezien gaan ook mee |
| Doorgeven | Ontvangen kennis gaat niet verder | Androids geven kijkposities wel door, want de TV is vaak uit |
| Andere versie van dezelfde film | Eigen positie per versie | De positie aanbieden, maar alleen als de speelduur vrijwel gelijk is |

De TV stuurt de positie elke 10 seconden, en direct bij pauze en stoppen. Zonder verbinding bewaart hij de wijzigingen en stuurt hij ze later.

**Speel verder op TV** combineert beide onderdelen: de telefoon bewaart de positie, sluit de stream, geeft het account vrij en vraagt de TV om te starten. StreamCore moet op de TV open staan.

**Samen swipen** met telefoons terwijl de TV de stand toont, bouwt op de live kamers van Core v0.7.4.

### Wat er in Mesh en Core moet komen

`platform-architecture.md` houdt hier al rekening mee: elk apparaat meldt wat het kan, en "never assume a TV can act as a hub".

| Onderdeel | Nu | Nodig |
| --- | --- | --- |
| Rol | Elk apparaat is gelijk | Rol `eindapparaat`, vastgelegd bij het koppelen. Zo'n apparaat voert alleen opzoektaken uit, verdeelt niets en heeft minder rechten |
| Verbinding | TLS 1.3 in twee richtingen | Daarnaast een aparte TLS 1.2-ingang, alleen voor eindapparaten |
| Blijvend kanaal | Live kamers (SCL1): wie de kamer opent, maakt de verbinding | Past goed: de TV opent de kamer. Wel een stille soort, want een kamer geeft nu een melding op de telefoon |
| Opzoektaken | Alleen lokaal geregeld | Toewijzen, tijdslimiet, teruggeven en een gezamenlijk tempo |
| Metadatasleutel en provideraccounts | Worden nooit verstuurd | Apart bericht van telefoon naar één TV, na bevestiging; nooit via gewone synchronisatie |
| Omschrijving en poster | Alleen als je zelf op synchroniseren drukt | Blijft zo: de TV zoekt ze zelf op bij een ontvangen herkenning |
| Series | Bundelsync deelt alleen films | Uitbreiden naar series; zonder dat is de TV half gevuld |
| Rails | Niet gedeeld | Nieuw bericht met een titel, volgorde en codes |
| Kijkpositie | Niet gedeeld | Nieuw bericht per profiel, tussen alle apparaten |
| Wie kijkt met welk account | Niet gedeeld | Nieuw bericht, alleen in het geheugen |

Mesh verzorgt de rol en de verbinding. Core bepaalt de inhoud. Dit is ook bruikbaar voor een latere Samsung-versie.

### Proef: kan deze TV veilig verbinden?

Getest op een pc met Node 0.12.2, volgens LG de versie op webOS 4, tegen een Java-server als vervanger voor de telefoon. Beide kanten hadden een P-256-sleutel en controleerden elkaars vastgelegde sleutel. Node 8.12.0 (webOS 5 en 6) gaf dezelfde uitkomsten.

| Test | Uitkomst |
| --- | --- |
| TLS 1.3, zoals Mesh nu eist | Mislukt: niet ondersteund |
| TLS 1.2 met ECDHE-ECDSA en AES-256-GCM, 400 KB | Gelukt |
| Onbekend apparaat meldt zich als TV | Geweigerd |
| Andere sleutel dan die van de gekoppelde telefoon | Geweigerd door de TV |
| Zelf een sleutel en certificaat maken, zonder extra pakket | Gelukt |

**Besluit van de eigenaar, 25 december 2026: TLS 1.2 mag, uitsluitend voor eindapparaten.** Tussen Android-apparaten verandert niets. De nadelen:

- Bij TLS 1.2 gaan de certificaten leesbaar over het netwerk. Iemand op je wifi kan de TV dus herkennen, maar de inhoud niet lezen.
- Deze TV bewaart zijn sleutel zonder beveiligde hardware, en Node 0.12 krijgt al jaren geen beveiligingsupdates meer. Daarom praat de service alleen met de provider, de metadatadienst en gekoppelde apparaten. Ook krijgt de TV weinig rechten en is hij met één druk te ontkoppelen.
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

Daarna zijn dezelfde 48 tests gedraaid op oudere versies:

| Omgeving | Vergelijkbaar met | Uitkomst |
| --- | --- | --- |
| Node 10 (V8 6.8) | De webapp op webOS 5 | 48 van 48 |
| **Chromium 53** (Electron 1.4) | **De webapp op webOS 4** | **48 van 48**, na twee aanpassingen |

De aanpassingen voor Chromium 53:

- Regexen met `\p{…}` worden bij het bouwen omgezet naar gewone tekenreeksen (in de proef 4 patronen, 23 KB).
- Drie patronen die achteruit kijken (`(?<!…)`) zijn herschreven. `StreamResolver.kt` heeft er nog één die niet in de proef zat.

In dezelfde Chromium 53 kostte het opslaan van 100.000 korte testtitels in IndexedDB 2,5 seconde, en een pagina van 60 titels lezen 6 milliseconden. Dat is op een pc; de TV is trager.

De titelregels draaien in de webapp en niet in de service, want Node 0.12 is daar te oud voor.

Elf testfuncties die Android-gebonden hulpfuncties aanroepen en `SeamlessFailover.kt` (coroutines) vielen buiten de proef. Snelheid op een TV is niet gemeten.

Core telt 20.492 regels: 2.191 zonder Android-afhankelijkheid, 6.713 met platformcode en 11.588 in bestanden met interface. In die platformbestanden zitten ook herbruikbare regels, zoals in `SwipeLogic.kt` en `Recommendations.kt`. Die moeten eerst worden losgemaakt.

## Wat lukt wel, wat niet

Deze tabellen tonen wat technisch kan. Wat de TV zelf doet en wat de begeleider doet, staat onder [Wie doet wat](#wie-doet-wat).

✅ kan · 🟡 kan, met een beperking of andere aanpak · 🔴 kan niet

### Kijken

| Functie | | Toelichting |
| --- | --- | --- |
| Xtream, M3U, EPG importeren | ✅ | Via de service |
| Films en series (MP4, MKV) | ✅ | H.264, HEVC en Dolby Digital (Plus) staan in LG's formaatlijsten; VP9 ook. AV1 staat niet in de lijst voor webOS 4 |
| Live TV | 🟡 | HLS is ondersteund. Een doorlopende TS-stream is niet bewezen; Core kan al om HLS vragen als de provider geen TS aanbiedt |
| DTS-geluid | 🟡 | Voor webOS 4 en 5 noemt LG DTS in MKV; vanaf webOS 23 alleen op bepaalde modellen |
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
| Bundelsync met telefoons | 🟡 | Vanaf webOS 22 met TLS 1.3; op webOS 4, 5 en 6 met de aparte TV-verbinding |
| Koppelen met QR | ✅ | De TV toont de code en de telefoon scant. Eén scan koppelt beide kanten al sinds Mesh v0.6.0. De TV moet daarvoor kort een verbinding kunnen aannemen (meetvraag 7) |
| Koppelen met NFC, camera of Bluetooth | 🔴 | Niet inplannen; niet nodig naast QR |
| "Altijd bereikbaar" | 🔴 | Een service stopt zonder actieve vraag na 5 seconden en LG raadt minutenlang draaien af. Wachtrij en aflevering werken zodra de app open is |

## Welke TV's

| webOS | Jaar | Chromium | Node.js | Advies |
| --- | --- | --- | --- | --- |
| 26 / 25 / 24 | 2026–2024 | 132 / 120 / 108 | 20 / 16 / 16 | Volledig; wachtwoorden te versleutelen met een sleutel in beveiligde hardware |
| 23 / 22 | 2023–2022 | 94 / 87 | 12 / 12 | Volledig; die versleuteling is alleen softwarematig |
| 6 / 5 | 2021–2020 | 79 / 68 | 8 / 8 | Volledig, met de aparte TV-verbinding |
| **4.x** | 2018–2019 | 53 | 0.12 | **Doelplatform.** Zelfde functies, met een lichtere interface |
| 3 en ouder | tot 2017 | 38 of lager | 0.12 of lager | Niet doen |

**De TV van de eigenaar: LG OLED55E8PLA.** De meeste bronnen noemen webOS 4.0 en modeljaar 2018 ([voorbeeld](https://tvsfaq.com/en/specifications/lg-oled55e8pla)); LG's Nederlandse productpagina noemt 3.5. Controleer de versie bij de TV-informatie in de instellingen. "Up to date" betekent hier: de laatste versie binnen webOS 4. Een upgrade naar een nieuwere hoofdversie heb ik voor dit model niet gevonden.

Wat webOS 4 vraagt van de app:

- Code en schermopmaak worden omgezet voor Chromium 53. CSS Grid ontbreekt, dus de rails gebruiken Flexbox.
- Weinig beweging, kleine posters en alleen zichtbare kaarten tekenen.
- De service krijgt een eigen, actuele lijst van vertrouwde certificaten, omdat Node 0.12 een lijst uit 2015 heeft. In de webapp werken Let's Encrypt-certificaten [als de TV is bijgewerkt](https://webostv.developer.lge.com/develop/specifications/tls).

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
| 10 | Hoe snel geeft de provider een account vrij na stoppen, en zijn de titelnummers van beide accounts gelijk? | Langer wachten; per account een eigen lijst |

Vragen 1, 2 en 5 bepalen of we doorgaan.

## Fasen

| Fase | Inhoud | Klaar als |
| --- | --- | --- |
| 0a | **Streamen naar**, zonder installatie: apparaten zoeken en onthouden, ontvangerpagina, afstandsbediening | Een film start vanaf de telefoon op de OLED55E8PLA, met losse ondertitels, en de positie komt terug |
| 0b | Meet-app | Alle tien vragen zijn op de OLED55E8PLA beantwoord |
| 1 | Gedeelde regels losmaken in Core | Android ongewijzigd en dezelfde tests groen op JVM én JavaScript |
| 2 | TV-app zelfstandig: bronnen, live TV, films, series, EPG, hervatten | Een avond kijken met een eigen bron |
| 3 | TV als eindapparaat: rol, TV-verbinding, koppelen, eigen sleutel, metadata en verdeelde opzoektaken | Telefoon koppelt met één scan, en telefoon en TV verdelen een lijst zonder dubbel werk |
| 4 | Verder kijken op alle apparaten, accounts verdelen, Speel verder op TV, rails van de begeleider | Twee apparaten kijken tegelijk via twee accounts; een derde krijgt een duidelijke keuze |
| 5 | Smart Play, failover, ondertitels, trailers, swipe | Gedrag per webOS-versie vastgelegd |
| 6 | Winkelversie | LG's checklist ingevuld en antwoord over IPTV-beleid |

Fase 1 helpt ook Android en een latere Samsung-versie (Tizen). Het Android-deel van fase 3 kan al beginnen zonder TV: een klein testprogramma op Node 0.12 speelt dan de TV, ook in de automatische controles. Verder kijken en accounts verdelen kunnen zelfs eerst tussen Android-apparaten komen; die hebben er meteen iets aan.

Bouw de TV-app in een eigen repository, die vaste commits van de drie bestaande repositories gebruikt. Zo blijft Core vrij van dienstnamen en blijft de Android-release ongemoeid.

## Besluiten

Genomen op 25 december 2026:

| Besluit | Uitkomst |
| --- | --- |
| TLS 1.2 voor de TV | Ja, alleen voor eindapparaten |
| Eigen metadatasleutel op de TV | Ja, gezet via een Android-apparaat |
| Providergegevens | Op de TV zelf in te voeren, of via de telefoon |
| Kijkpositie delen | Ja, alle profielen en alle apparaten |
| Doel-TV | LG OLED55E8PLA, webOS 4.0 |
| Eerste stap | Streamen naar, met de telefoon als afstandsbediening |
| Onversleuteld op het eigen netwerk | Ja, voor Streamen naar manier A |

Deze besluiten wijken af van teksten in `distributed-stream-intelligence-roadmap.md` (Core), `bundle-knowledge-sync.md` (Core) en `AGENTS.md` (Mesh). Die moeten worden aangepast voordat het bouwen begint.

Nog open:

1. Akkoord met één app met interne modules, en Kotlin/JS voor de regels met TypeScript voor de interface?
2. Gaat webOS vóór of na de geplande Android TV-versie (v0.11.x, eerder v0.9.x)? De bediening op afstand kan één ontwerp delen.
