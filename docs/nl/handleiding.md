# Handleiding StreamCore

[StreamCore in beeld](README.md) · [Wijzigingen](CHANGELOG.md) · [Volledig handboek (Engels)](../README.md)

Deze handleiding brengt je van installeren tot instellingen. Elk onderdeel verwijst naar een uitgebreide pagina in het Engels.

## Installeren

<img src="../images/showcase/nl/start.webp" alt="Geïnstalleerd, gevuld, kijken. De app met de eerste catalogus, en films in de schijnwerpers." width="100%">

Installeer de app, volg de rondleiding, en voeg toe wat je al hebt. Je hebt een telefoon of tablet met Android 10 of nieuwer nodig.

![Installeer de app, voeg een bron of de demo toe, en kijk.](../diagrams/tour/start-nl.svg)

1. Open [StreamCore v0.9.4](https://github.com/onassau/StreamCore/releases/tag/v0.9.4) op je telefoon of tablet.
2. Tik onder **Assets** op **StreamCore-v0.9.4.apk**.
3. Open het bestand. Vraagt Android erom, sta je browser of bestandsbeheer dan toe om apps te installeren.
4. Open StreamCore en volg de eerste start.

**Bijwerken:** installeer de nieuwere versie over de oude. Verwijder de app nooit om een foutmelding te omzeilen, want dan ben je je bronnen en geschiedenis kwijt. [Meer over installeren](../guide/installation.md)

### Testversies

De ontwikkelversie heeft nieuwe functies als eerste, en soms ook fouten. Hij komt naast de gewone app te staan, als **StreamCore Test**, en begint leeg. Log in bij GitHub, open de nieuwste geslaagde run in deze tabel, en download de app onder **Artifacts**.

<!-- versions -->
| App | Ondertekende release | Ontwikkelversie | Testbuild |
| --- | --- | --- | --- |
| [StreamCore](https://github.com/onassau/StreamCore/tree/develop) | [v0.9.4 (build 178)](https://github.com/onassau/StreamCore/releases/tag/v0.9.4) | **v0.9.5 (build 186)** | [nieuwste van develop](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop) | [v0.8.7 (build 29)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.7) | **v0.8.7 (build 29)** | [nieuwste van develop](https://github.com/onassau/StreamCore-MetadataCompanion/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop) | [v0.8.2 (build 25)](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.2) | **v0.8.2 (build 25)** | [nieuwste van develop](https://github.com/onassau/StreamCore-SyncedDevicesMesh/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop) | [v0.1.0 (build 2)](https://github.com/onassau/StreamCore-OfflineTravelCinema/releases/tag/v0.1.0) | **v0.1.0 (build 2)** | [nieuwste van develop](https://github.com/onassau/StreamCore-OfflineTravelCinema/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
<!-- /versions -->

![Getest, daarna ondertekend na akkoord van de eigenaar, daarna een update voor je app.](../diagrams/tour/versions-nl.svg)

## Je abonnement toevoegen

<img src="../images/showcase/nl/sources.webp" alt="Abonnement erin, bibliotheek eruit. De bronnen van de app, en de films die eruit kwamen." width="100%">

![Vul je bron in, kies wat je ophaalt, en krijg een gesorteerde bibliotheek.](../diagrams/tour/sources-nl.svg)

1. Open **Bronnen** en kies **Bron toevoegen**.
2. Kies een Xtream-account, een M3U-afspeellijst of een losse stream, en vul de gegevens van je provider in.
3. Kies wat je ophaalt: films, series, tv en de gids.
4. Tik op **Synchroniseren**.

StreamCore levert zelf geen zenders of abonnement. Gebruik alleen bronnen die je mag gebruiken. [Meer over bronnen](../guide/sources.md)

## Films, series en zenders

<img src="../images/showcase/nl/cinema.webp" alt="Je lijst, nu een bioscoop. Rijen met posters, een uitgelichte film en de series." width="100%">

![Vier weergaven: grote lijst, kleine lijst, groot raster en klein raster.](../diagrams/tour/grid-nl.svg)

<table><tr>
<td align="center"><img src="../images/nl/movies.webp" alt="Uitgelicht blok boven een posterrij" width="230"><br><sub>Uitgelicht</sub></td>
<td align="center"><img src="../images/nl/rails.webp" alt="Posterrijen per kanaal" width="230"><br><sub>Rijen</sub></td>
</tr></table>

- Met de ronde knop naast het zoekveld kies je **Alles onder elkaar**, **Gegroepeerd per kanaal** of **Genres**. Films en series onthouden elk hun eigen keuze.
- In een lijst kies je uit vier weergaven: twee lijsten en twee rasters.
- Tik op een film om hem te kijken. Met de Metadata Companion openen eerst de details. De drie puntjes openen de details altijd.
- Terug brengt je naar dezelfde plek in de lijst.

[Meer over bladeren](../guide/catalog.md) · [Tv en tv-gids](../features/tv-guide.md) · [Zoeken](../features/search.md)

## Kijken

<img src="../images/showcase/nl/bundle.webp" alt="Vier streams, één film. Een filmpagina, en de lijst met streams met de aanbevolen bovenaan." width="100%">

![Drie versies worden één kaart. Poster B blijft staan omdat die het best in beeld is.](../diagrams/tour/seamless-nl.svg)

- **Slim afspelen** start de versie die bij je past: **Gebalanceerd**, **Beeldkwaliteit** of **Databesparing**.
- Zelf kiezen doe je onder **Beschikbare streams**.
- Je talen stel je in bij **Instellingen > Voorkeuren > Talen en ondertiteling**: een eerste en tweede keuze voor geluid en voor ondertitels.
- In de speler veeg je links voor helderheid en rechts voor volume.
- Zijn twee kaarten dezelfde film, of juist niet? Beslis met het potlood in de details. Jouw keuze gaat altijd voor.

[Meer over bundels](../features/bundles.md) · [Meer over kijken](../guide/playback.md) · [Failover](../features/failover.md)

## Add-ons koppelen

<img src="../images/showcase/nl/addons.webp" alt="Compleet op zichzelf, groter als jij wilt. De add-ons in de instellingen, en de groepen met instellingen." width="100%">

![StreamCore bovenaan, met daaronder de optionele Companion, Mesh en Offline Travel Cinema, elk met één taak.](../diagrams/tour/apps-nl.svg)

1. Installeer de add-on vanaf zijn eigen pagina: [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop#readme), [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop#readme) of [Offline Travel Cinema](https://github.com/onassau/StreamCore-OfflineTravelCinema/tree/develop#readme).
2. Open StreamCore. In **Bronnen** verschijnt **Add-on gevonden**.
3. Kies **Vertrouwen en koppelen**, en sta het toe in de add-on.

Trailers koppel je apart, onder **Instellingen > Add-ons > Trailers**. Toestellen koppel je in Mesh, door ze tegen elkaar te houden of een code te scannen. [Meer over add-ons](../guide/add-ons.md)

## Instellingen

<img src="../images/showcase/nl/settings.webp" alt="Zeven groepen, geen doolhof. De instellingen, en één groep opengeklapt." width="100%">

![Open een groep, tik op een onderwerp, zet het aan of uit.](../diagrams/tour/settings-nl.svg)

<table><tr>
<td align="center"><img src="../images/nl/settings.webp" alt="Instellingen met zeven ingeklapte groepen" width="200"><br><sub>Groepen</sub></td>
<td align="center"><img src="../images/nl/settings-groups.webp" alt="Een uitgeklapte groep" width="200"><br><sub>Uitgeklapt</sub></td>
<td align="center"><img src="../images/nl/settings-addons.webp" alt="De groep Add-ons" width="200"><br><sub>Add-ons</sub></td>
</tr></table>

| Groep | Wat je er vindt |
| --- | --- |
| Profiel en privacy | Profielen, verder kijken en geschiedenis, failover, schermopnames |
| Voorkeuren | Talen en ondertiteling, Extra ondertitels, Slim afspelen en scores, Filmreeksen, Swipen |
| Uiterlijk | Films en series bundelen, procesbalk, zoekfilters herstellen |
| Metadata, trailers en processen | Metadata ophalen, streaminformatie, trailers, processen en tempo |
| Catalogus en herkenning | Titels en posters herkennen, titelregels, importdiagnostiek |
| Synchronisatie | Bronnen bij opstarten, Catalog Time Machine, tussen apparaten |
| Add-ons | Een add-on kiezen en koppelen, of zoeken op GitHub |

Bij **Titels en posters herkennen** kies je onder **Bewaarde afbeeldingen** hoeveel ruimte posters mogen innemen: 256 MB, 512 MB (standaard), 1 GB of 2 GB. Vergelijken gebeurt op je toestel; buiten de app alleen tijdens het opladen.

[Alle instellingen, met wat standaard aan staat](../guide/settings.md)

## Uitleg en hulp

<img src="../images/showcase/nl/help.webp" alt="Geen idee? Tik het aan. De instellingen met Uitleg bovenaan, en het scherm dat op een tik wacht." width="100%">

Kies **Instellingen > Uitleg** en tik aan wat je niet snapt.

![Tik iets aan, het licht op, en een korte tekst vertelt wat het doet.](../diagrams/tour/help-nl.svg)

| Wat je ziet | Wat je doet |
| --- | --- |
| Een verkeerde film zit in een bundel | Open het menu bij die versie, kies **Match beoordelen / wijzigen** en dan **Afwijzen**. Je vindt hem terug onder **Andere versies** |
| Een film staat er dubbel in | Kijk of bundelen aan staat, wacht tot de procesbalk stil is, en bevestig anders met het potlood |
| Beschrijvingen blijven weg | Kijk of de Companion gekoppeld is, en laat de lijst even stilstaan |
| De taal klopt niet | Kies een andere in de speler, of een andere versie. Een label in een titel is geen garantie |
| Een update lukt niet | Download hem van de officiële pagina. Verwijder de app niet |
| Een film speelt niet | Probeer een andere versie, en kijk in **Bronnen** of alle verbindingen bezet zijn |

Meld een probleem via [GitHub](https://github.com/onassau/StreamCore/issues), met je toestel, de versie en build, en de stappen. Laat wachtwoorden, adressen en de naam van je provider weg.

[Meer problemen en oplossingen](../guide/troubleshooting.md)
