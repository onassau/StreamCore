<img src="../images/showcase/nl/hero.webp" alt="StreamCore. IPTV, the way it should be. Krachtig, geen reclame, geen onzin." width="100%">

# StreamCore

**IPTV, the way it should be. Krachtig. Geen reclame. Geen onzin.**

[![Ondertekende release](../badges/release.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.9.3)
[![Ontwikkelversie](../badges/development.svg)](https://github.com/onassau/StreamCore/tree/develop)
[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalogusintegratie (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)

[Read in English](../../README.md)

Je hebt al een IPTV-abonnement. StreamCore maakt van die eindeloze lijst iets dat je elke avond wilt openen: grote posters, één kaart per film, een duidelijke tv-gids, en alles gaat verder waar je was. Voor Android-telefoons en -tablets, versie 10 of nieuwer. Gratis en open source, in het Nederlands en Engels.

<!-- version -->
| | Stabiel | In ontwikkeling |
| --- | --- | --- |
| Branch | [`main`](https://github.com/onassau/StreamCore/tree/main) | [`develop`](https://github.com/onassau/StreamCore/tree/develop) |
| Versie | **v0.9.3** (build 169) | **v0.9.4** (build 177) |
| Ophalen | [**Download de app**](https://github.com/onassau/StreamCore/releases/tag/v0.9.3) | [Testversie](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| Wat is er nieuw | [Wijzigingen in v0.9.3](CHANGELOG.md#v093--een-snellere-app-ondertekende-release--build-169) | [Wijzigingen in v0.9.4](CHANGELOG.md#v094--eén-zoekveld-voor-alles-in-ontwikkeling--build-177) |
<!-- /version -->

Nieuw hier? Ga naar [Zo begin je](#zo-begin-je). Testversies komen naast de stabiele app te staan: [zo werkt dat](handleiding.md#testversies).

| | |
| --- | --- |
| **Eén kaart per film** | De kopieën in je lijst worden één kaart, en elke versie is er nog |
| **De film gaat door** | Valt een stream weg? StreamCore kan verder met een andere versie |
| **Live-tv met een gids** | Wat er nu is, wat er straks komt, en één zoekveld voor alle zenders |
| **Alleen van jou** | Geen reclame, geen tracking, geen account. Alles blijft op je toestel |

## Wat StreamCore voor je doet

<img src="../images/showcase/nl/bundle.webp" alt="Vier streams, één film. Een filmpagina, en de lijst met streams met de aanbevolen bovenaan." width="100%">

### Eén film, één kaart

Je provider zet dezelfde film er steeds weer in: in 4K, in HD, en nog eens bij je andere provider. StreamCore voegt die kopieën samen. **Slim afspelen** kiest daarna de versie die bij je past: het beste beeld, het minste verbruik, of iets ertussenin. Je ziet altijd waarom, en je kunt zelf een andere kiezen.

![Drie kopieën worden één kaart. De best zichtbare poster, B, blijft staan.](../diagrams/tour/seamless-nl.svg)

[Meer over bundels en Slim afspelen](../features/bundles.md) · In de app: **Instellingen > Uiterlijk > Films en series bundelen**

<img src="../images/showcase/nl/failover.webp" alt="De stream valt weg, je avond niet. De versies van een film, en de schakelaar in de instellingen." width="100%">

### De stream valt weg. Je avond niet

Zet **Seamless Failover** aan, en StreamCore zoekt een andere versie van dezelfde film als een stream stopt. Hij gaat verder waar je was.

![Een stream stopt, de volgende versie wordt gecontroleerd, en de film gaat verder.](../diagrams/tour/failover-nl.svg)

[Meer over failover](../features/failover.md) · In de app: **Instellingen > Profiel en privacy > Verder kijken en geschiedenis**

<img src="../images/showcase/nl/cinema.webp" alt="Je lijst, nu een bioscoop. Rijen met posters, een uitgelichte film en de series." width="100%">

### Je lijst, nu een bioscoop

Eén titel in de schijnwerpers, met rijen posters eronder. Sorteer ze per kanaal of per genre, zet je favoriete rij bovenaan, of kies één gewone lijst. Nieuw en populair staat vooraan.

![Vier weergaven: grote lijst, kleine lijst, groot raster en klein raster.](../diagrams/tour/grid-nl.svg)

[Meer over bladeren](handleiding.md#films-series-en-zenders) · In de app: de ronde knop naast het zoekveld

<img src="../images/showcase/nl/search.webp" alt="Typ het, vind het. Suggesties tijdens het typen, en alle resultaten per soort." width="100%">

### Typ het, vind het

Een halve titel, of alleen de naam van een acteur? Vanaf de tweede letter zie je films, series en mensen bij elkaar. Tik op wat je bedoelt, of open alles wat past. Voor mensen voeg je de gratis Metadata Companion toe.

![Typ twee letters, krijg één antwoord in groepen, open de film of de persoon.](../diagrams/tour/search-one-nl.svg)

[Meer over zoeken](../features/search.md) · In de app: het zoekveld in **Films**, **Series** en **TV**

<img src="../images/showcase/nl/tv.webp" alt="Wat is er nu op tv? Zenders met het programma van nu, en een tv-gids." width="100%">

### Live-tv zonder zappen

Zie meteen wat er is en wat er straks komt. Eén knop wisselt tussen je zenders en de gids. Zoek op een club of een programma en open het direct. Val je halverwege een film binnen? Staat hij in je eigen catalogus, dan kijk je hem vanaf het begin.

![Een lijst met zenders, en dezelfde zenders met wat er nu en straks is.](../diagrams/tour/tv-nl.svg)

[Meer over de tv-gids](../features/tv-guide.md) · In de app: het tabblad **TV**

<img src="../images/showcase/nl/tvscreen.webp" alt="Het grote scherm, je telefoon stuurt. Streamen naar TV in het menu van een film, en de afstandsbediening." width="100%">

### Het grote scherm, met je telefoon als afstandsbediening

Stuur een film, aflevering of zender naar de tv op je eigen wifi. Pauze, volume en ondertitels houd je in je hand. Werkt met de meeste smart-tv's, zonder extra kastje.

![Kies de tv, de film speelt daar, je telefoon is de afstandsbediening.](../diagrams/tour/tv-screen-nl.svg)

[Meer over streamen naar een tv](../features/stream-to-tv.md) · In de app: het cast-icoon in de speler, of de drie puntjes bij een titel

<img src="../images/showcase/nl/series.webp" alt="Verder waar je gebleven was. Een seriepagina met seizoenen en afleveringen." width="100%">

### Je series weten waar je bent

Open een serie en de volgende aflevering staat klaar. Je ziet wat je hebt gezien, waar je stopte, en welke afleveringen nieuw zijn bij je provider.

![Een seizoen met geziene, half geziene en ontbrekende afleveringen, en één knop om verder te kijken.](../diagrams/tour/series-nl.svg)

[Meer over series](../features/series.md) · In de app: **Instellingen > Profiel en privacy > Verder kijken en geschiedenis**

<img src="../images/showcase/nl/library.webp" alt="Nooit meer zoeken. De bibliotheek van één persoon, en een seriepagina." width="100%">

### Nooit meer zoeken

Wat je begon, een ster gaf of bewaarde voor later, staat in één tabblad. Tik erop en ga verder op dezelfde minuut.

![Stop halverwege, vind de titel in je bibliotheek, ga verder op dezelfde plek.](../diagrams/tour/library-nl.svg)

[Meer over je bibliotheek](../features/library.md) · In de app: het tabblad **Bibliotheek**

<img src="../images/showcase/nl/profiles.webp" alt="Eén app, ieder zijn eigen. De profielen, en de bibliotheek van één van hen." width="100%">

### Eén app, ieder zijn eigen

Maak een profiel voor iedereen die meekijkt. Ieder heeft een eigen geschiedenis, eigen favorieten en eigen talen. Het abonnement vul je één keer in.

![Gedeelde bronnen, en voor ieder een eigen geschiedenis, bibliotheek en voorkeuren.](../diagrams/tour/profiles-nl.svg)

[Meer over profielen](../features/profiles.md) · In de app: **Instellingen > Profiel en privacy > Profielen**

<img src="../images/showcase/nl/swipe.webp" alt="Niet scrollen, swipen. Een filmkaart, en de films die leuk gevonden zijn." width="100%">

### Wat zullen we kijken?

Swipe door een stapel films uit je eigen catalogus. Alleen, of geef de telefoon door. Wat iedereen leuk vindt, is de film van vanavond. Nog steeds twijfel? **Kies er een voor mij**.

![Iedereen swipet om de beurt op één telefoon; wat jullie allemaal leuk vinden is de film.](../diagrams/tour/swipe-nl.svg)

[Meer over swipen en suggesties](../features/discover.md) · In de app: het kompas, dan **Swipe en kies**

<img src="../images/showcase/nl/accounts.webp" alt="Twee accounts, één nette catalogus. Eén provider met twee accounts, en een film waarvan de stream één keer staat." width="100%">

### Twee accounts, en toch alles één keer

Twee accounts bij dezelfde provider verdubbelen je lijst niet. Elke stream staat er één keer, en speelt via het account dat vrij is.

![Eén film die twee accounts kunnen spelen; het eerste is bezet, dus het tweede speelt hem.](../diagrams/tour/accounts-nl.svg)

[Meer over twee accounts](../features/two-accounts.md) · In de app: het tabblad **Bronnen**

<img src="../images/showcase/nl/timemachine.webp" alt="Zie wat je provider heeft veranderd. De Time Machine met de wijzigingen van een dag, en de films." width="100%">

### Zie wat je provider verandert

Providers voegen titels toe en halen ze weg zonder iets te zeggen. De **Time Machine** laat het per dag zien: nieuw, gewijzigd, weg of weer terug.

![Gisteren drie films; vandaag is er één gelijk, één gewijzigd, één nieuw en één weg.](../diagrams/tour/time-machine-nl.svg)

[Meer over de Time Machine](../features/time-machine.md) · In de app: het klokje

<img src="../images/showcase/nl/help.webp" alt="Geen idee? Tik het aan. De instellingen met Uitleg bovenaan, en het scherm dat op een tik wacht." width="100%">

### Geen idee? Tik het aan

Kies **Uitleg** en tik iets aan op het scherm. De app vertelt in gewone taal wat het doet. De eerste start leidt je stap voor stap rond.

![Tik iets aan, het licht op, en een korte tekst vertelt wat het doet.](../diagrams/tour/help-nl.svg)

[Meer over uitleg en de eerste start](../guide/first-start.md) · In de app: **Instellingen > Uitleg**

## Maak het groter met add-ons

<img src="../images/showcase/nl/addons.webp" alt="Compleet op zichzelf, groter als jij wilt. De add-ons in de instellingen, en de groepen met instellingen." width="100%">

StreamCore is compleet op zichzelf. Drie optionele apps voegen elk iets eigens toe. Jij kiest welke, en elke app heeft een eigen pagina met alles wat hij brengt.

![StreamCore bovenaan, met daaronder de optionele Companion, Mesh en Offline Travel Cinema, elk met één taak.](../diagrams/tour/apps-nl.svg)

| Add-on | Wat hij brengt |
| --- | --- |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop#readme) | Verhalen, cijfers, acteurs, filmreeksen op volgorde, lijsten, trailers en ondertitels |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop#readme) | Je eigen telefoons en tablets als één team: hier beginnen, daar verder, en samen swipen op elk toestel |
| [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop#readme) | Films en afleveringen voor in het vliegtuig, de auto en op de camping, zonder internet |

[Zo koppel je een add-on](handleiding.md#add-ons-koppelen) · In de app: **Instellingen > Add-ons**

## Alles wat het kan

| Functie | Waar je het vindt |
| --- | --- |
| [Eén kaart per film](../features/bundles.md) | **Instellingen > Uiterlijk > Films en series bundelen** |
| [Slim afspelen](../features/bundles.md#smart-play): beste beeld, gebalanceerd of databesparing | **Instellingen > Voorkeuren > Slim afspelen en scores** |
| [Failover](../features/failover.md) naar een andere versie | **Instellingen > Profiel en privacy > Verder kijken en geschiedenis** |
| [Talen](handleiding.md#kijken) voor geluid en ondertitels | **Instellingen > Voorkeuren > Talen en ondertiteling** |
| [Rijen per kanaal of genre](handleiding.md#films-series-en-zenders), of één lijst | De ronde knop naast het zoekveld |
| [Zoeken](../features/search.md) naar films, series en mensen, met suggesties | Het zoekveld in elk tabblad |
| [Tv en gids](../features/tv-guide.md) | Het tabblad **TV** |
| [Streamen naar een tv](../features/stream-to-tv.md) | Het cast-icoon in de speler |
| [Voortgang van series](../features/series.md) en nieuwe afleveringen | Het tabblad **Series** |
| [Bibliotheek](../features/library.md): verder kijken, watchlist, favorieten | Het tabblad **Bibliotheek** |
| [Profielen](../features/profiles.md) | **Instellingen > Profiel en privacy > Profielen** |
| [Suggesties, eigen collecties en swipen](../features/discover.md) | Het kompas |
| [Twee accounts bij één provider](../features/two-accounts.md) | Het tabblad **Bronnen** |
| [Time Machine](../features/time-machine.md) | Het klokje |
| [Minder data en batterij](../features/speed-and-data.md) | **Instellingen > Metadata, trailers en processen** |
| [Nederlands of Engels](../guide/language.md) | Bovenaan de instellingen |
| [Demo provider](../guide/demo.md) | Het tabblad **Bronnen** |

[Alle instellingen](handleiding.md#instellingen)

## Zo begin je

<img src="../images/showcase/nl/demo.webp" alt="Geen abonnement? Probeer het toch. Eén knop vult de app met de demo provider." width="100%">

Geen abonnement bij de hand? De demo vult de app met 49 verzonnen films, 15 series en 14 zenders. De beelden op deze pagina gebruiken hem ook.

![Installeer de app, voeg een bron of de demo toe, en kijk.](../diagrams/tour/start-nl.svg)

1. **Installeer.** [Download StreamCore v0.9.3](https://github.com/onassau/StreamCore/releases/tag/v0.9.3) en open het bestand op je telefoon of tablet.
2. **Voeg je abonnement toe.** Vul het account of de afspeellijst van je provider in, of kies de demo.
3. **Kijk.** StreamCore haalt je films, series en zenders op en ruimt ze op.

[Stap voor stap](handleiding.md) · [Werkt er iets niet?](handleiding.md#uitleg-en-hulp)

StreamCore speelt de bronnen die je zelf invult. Er zitten geen zenders, films of abonnement bij.

## Laatste releasenotes

**v0.8.1 (build 113), stabiel**v0.9.3 (build 169), stabiel, 31 december 2026**

Alles sinds v0.8.1 in één release:

- Een grote catalogus importeren, openen, scrollen en doorzoeken gaat sneller.
- Posters en beschrijvingen blijven op je toestel, dus scrollen kost minder data.
- Versies van een film komen samen terwijl je kijkt, en twee accounts bij één provider tonen elke stream één keer.
- Tv en de gids delen één tabblad, met de gids als tijdlijn.
- Nieuwe en populaire titels staan vooraan, en een tabblad blijft zoals je het achterliet.
- MKV-films spelen ook op een tv die geen MKV kent.
- Met de add-ons: foto's van de cast, extra ondertitels, een film naar een ander toestel sturen, en films zonder internet.

[De volledige releasenotes (Engels)](../releases/v0.9.3.md). De release hiervoor is [v0.8.1](../releases/v0.8.1.md).

tisch getest met verzonnen titels. Wat op een echte telefoon of tv is geprobeerd, staat [eerlijk op een rij](../what-works.md#tried-on-a-real-device). [Alle wijzigingen, per versie](CHANGELOG.md)

## Privacy

<img src="../images/showcase/nl/privacy.webp" alt="Van jou, en dat blijft zo. De add-ons, allemaal optioneel, en de instellingen." width="100%">

Geen reclame, geen tracking, geen StreamCore-account. Je catalogus, geschiedenis en wachtwoorden blijven op je toestel. Alles wat iets buiten je toestel vraagt, is een schakelaar en begint uit.

![Catalogus, geschiedenis, wachtwoorden en keuzes blijven op je toestel; alleen wat je aanzet, vraagt iets daarbuiten.](../diagrams/tour/privacy-nl.svg)

[Wat StreamCore bewaart en verstuurt](../guide/privacy.md)

## Het handboek

De [Nederlandse handleiding](handleiding.md) brengt je van installeren tot instellingen. Het volledige [handboek](../README.md) is in het Engels, met een pagina per functie en een technisch deel voor wie nieuwsgierig is.

[Welke versies werken samen](../compatibility.md) · [Wat er komt](../development/roadmap.md) · [Meld een probleem](https://github.com/onassau/StreamCore/issues) · [Steun het project](../../SUPPORT.md) · [MIT-licentie](../../LICENSE)

> De beelden tonen de echte app met verzonnen titels en providers; de getekende plaatjes zijn illustraties.

Gemaakt door **oNassau**.
