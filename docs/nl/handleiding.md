# Handleiding StreamCore

Uitgebrachte versie: v0.8.1 (build 113).

[Terug naar de rondleiding](README.md) · [Documentatie (Engels)](../README.md) · [Wijzigingen](CHANGELOG.md)

## Installeren en starten

<img src="../images/showcase/nl/start.webp" alt="Geïnstalleerd, gevuld, kijken. De app met de eerste catalogus, en films in de schijnwerpers." width="100%">

Installeer de app, volg de rondleiding, en voeg toe wat je al hebt.

![Installeer de app, voeg een bron of de demo toe, en kijk.](../diagrams/tour/start-nl.svg)

1. Download [de officiële release](https://github.com/onassau/StreamCore/releases/tag/v0.8.1) en open het APK-bestand onder Assets (Android 10+).
2. Wil je aanvullende filmposters en beschrijvingen? Installeer afzonderlijk een compatibele metadata-add-on, kies deze in de bestaande metadataconfiguratie en controleer de koppeling/status. Dit kan vóór de providerimport.
3. Voeg bij Connectie je eigen geautoriseerde Xtream-account, M3U/M3U8-afspeellijst of directe stream toe. StreamCore levert zelf geen zenders of abonnementen.
4. Synchroniseer gewenste mediatypen. Haal voor EPG eerst de tv-zenders op en daarna de gids.

Werk een bestaande officiële installatie bij zonder te verwijderen. Dezelfde ondertekenaar en pakketnaam zijn vereist. Bij een fout: controleer [ondertekening](../signing.md) en wis geen appgegevens.

## Ontdekken

<img src="../images/showcase/nl/cinema.webp" alt="Je lijst, nu een bioscoop. Rijen met posters, een uitgelichte film en de series." width="100%">

Eén titel in de schijnwerpers en rijen met posters eronder, of gewoon alles in één lijst.

![Vul je bron in, kies wat je ophaalt, en krijg een gesorteerde bibliotheek.](../diagrams/tour/sources-nl.svg)

Films en series openen met een uitgelicht blok en posterrijen. Met de ronde weergaveknop naast de filters kies je **Alles onder elkaar**, **Gegroepeerd per kanaal** of **Genres**. Films en series onthouden elk hun eigen keuze.

<table><tr>
<td align="center"><img src="../images/nl/movies.webp" alt="Uitgelicht blok boven een posterrij" width="230"><br><sub>Uitgelicht</sub></td>
<td align="center"><img src="../images/nl/rails.webp" alt="Posterrijen per kanaal" width="230"><br><sub>Rijen</sub></td>
</tr></table>

## Trailers en synchroniseren

<img src="../images/showcase/nl/sync.webp" alt="Eén keer bevestigen, overal bekend. Een filmpagina, en twee toestellen die de film kregen." width="100%">

Eén druk bij een film, en je andere toestellen kennen hem ook.

![Druk één keer bij een film, beide toestellen vergelijken, en allebei kennen ze hem.](../diagrams/tour/sync-nl.svg)

- **Trailers:** ga naar Instellingen → **Add-ons** → **Trailers**, zet externe trailerbronnen aan en koppel de Companion. Dat staat los van de metadatakoppeling. Kies daarna een bron in de Companion.
- **Synchroniseren met apparaten:** koppel je apparaten in Synced Devices Mesh, kies die onder Instellingen → **Add-ons** → **Synchronisatie tussen apparaten** en sta StreamCore toe. Daarna staat de actie bij een film. Eén druk stuurt de metadata naar je andere apparaten; je hoeft niets te bevestigen. Koppelen doe je door beide apparaten met Synced Devices Mesh open tegen elkaar te houden, of door één code te scannen. Bij **Synchronisatie tussen apparaten** kun je **Automatisch synchroniseren** aanzetten.

## Bladeren en kijken

<img src="../images/showcase/nl/bundle.webp" alt="Zes streams, één film. Een filmkaart met zes versies en de lijst met streams, waarvan één aanbevolen." width="100%">

Dezelfde film in zes versies is één kaart. De beste start, en zelf kiezen kan altijd.

![Drie versies worden één kaart. Poster B blijft staan omdat die het best in beeld is.](../diagrams/tour/seamless-nl.svg)

De vier weergaveknoppen zijn grote lijst (2 regels), kleine lijst (4 regels), grote grid (4 vakjes) en kleine grid (9 vakjes). Zoek, filter en sorteer. Geef favorieten een ster. Tik op een film voor details bij een gekoppelde beschikbare add-on; anders start doorgaans de film. Bij een gebundelde film zonder Slim afspelen kies je zelf de stream. Lang indrukken biedt rechtstreeks afspelen/afleveringselectie; de infoknop opent altijd details. Tv/EPG opent de zender.

Terug vanuit de speler gaat naar het vorige scherm inclusief scrollanker zolang het app-proces beschikbaar blijft. Handmatig wisselen van audio en ondertiteling blijft mogelijk; hervatten gebruikt de opgeslagen afspeelpositie voor zover beschikbaar.

## Instellingen

<img src="../images/showcase/nl/settings.webp" alt="Zeven groepen, geen doolhof. De instellingen, en één groep opengeklapt." width="100%">

Alles staat in zeven groepen, elk onderwerp op een eigen pagina.

![Open een groep, tik op een onderwerp, zet het aan of uit.](../diagrams/tour/settings-nl.svg)

De instellingen staan in groepen. Klap een groep uit, tik op een onderdeel en ga met **←** altijd weer terug.

<table><tr>
<td align="center"><img src="../images/nl/settings.webp" alt="Instellingen met zeven ingeklapte groepen" width="200"><br><sub>Groepen</sub></td>
<td align="center"><img src="../images/nl/settings-groups.webp" alt="Een uitgeklapte groep" width="200"><br><sub>Uitgeklapt</sub></td>
<td align="center"><img src="../images/nl/settings-addons.webp" alt="De groep Add-ons" width="200"><br><sub>Add-ons</sub></td>
</tr></table>

| Groep | Wat je er vindt |
| --- | --- |
| Profiel en privacy | Profielen, verder kijken en geschiedenis, schermopnames |
| Voorkeuren | Talen en ondertiteling, [Extra ondertitels](../extra-subtitles.md), Slim afspelen en scores |
| Uiterlijk | Films en series bundelen, procesbalk, zoekfilters herstellen |
| Metadata, trailers en processen | Metadata ophalen, streaminformatie, trailers, processen en tempo |
| Catalogus en herkenning | Titels en posters herkennen, titelregels, importdiagnostiek |
| Synchronisatie | Bronnen bij opstarten, Catalog Time Machine, tussen apparaten |
| Add-ons | Een add-on kiezen en koppelen, of zoeken op GitHub |

| Instelling | Functie |
| --- | --- |
| Slim films bundelen | Toont bevestigde film-/serieversies samen; uit toont losse streams, zonder relaties te wissen. |
| Lokale streammatching (PMII) | Onderhoudt lokale identiteitsrelaties; uit pauzeert automatische verwerking. Geavanceerde instellingen en statistieken zijn standaard ingeklapt. |
| Automatic Poster Matching | Uit, Observeren (uitsluitend suggesties) of Automatisch (standaard sinds v0.8.0; sterke, compatibele overeenkomsten). Vereist PMII. |
| Slim afspelen | Gebalanceerd, Beeldkwaliteit of Databesparing; uit verbergt scores, aanbevelingen en groepsafspeelknop. |
| Voorkeur taal & ondertiteling | Eerste/tweede voorkeur per type; selecteert beschikbare tracks en telt mee in Slim afspelen indien actief. |
| Metadata | Optionele koppeling/status; automatisch ophalen bij details en tijdens bladeren zijn afzonderlijke keuzes. |

Bij **Bewaarde afbeeldingen** kies je hoeveel ruimte posters en achtergronden mogen innemen: 256 MB, 512 MB (standaard), 1 GB of 2 GB. Ze blijven versleuteld op je apparaat, zodat ze niet steeds opnieuw worden gedownload.

Bij PMII stel je 25/50/100 MiB als zachte grens in (50 standaard). Verwerken buiten de app staat sinds v0.8.0 aan en loopt alleen tijdens het opladen. Posters worden lokaal vergeleken, inclusief beperkte banners/verkleining. Geen cloud-AI of geopende teststreams. Verschillende posters bewijzen geen verschillende film; één gelijkenis bewijst ook geen identiteit. Bevestig of verwerp met het potlood. Automatisch uitbreiden controleert nieuw voorgestelde leden onderling; afwijzingen en conflicten blokkeren uitbreiding.

## Problemen oplossen

<img src="../images/showcase/nl/help.webp" alt="Geen idee? Tik het aan. De instellingen met Uitleg bovenaan, en het scherm dat op een tik wacht." width="100%">

Begin met Uitleg in de instellingen: tik aan wat je niet snapt.

![Tik iets aan, het licht op, en een korte tekst vertelt wat het doet.](../diagrams/tour/help-nl.svg)

- **Dubbele films:** controleer bundelen, PMII, postermodus en filters. Bevestig alleen werkelijke versies van dezelfde titel.
- **Metadata ontbreekt:** controleer add-onstatus, zet zichtbare automatische verrijking aan en wacht even zonder scrollen. Bij ambiguïteit blijft je keuze nodig.
- **Geen geluid/ondertiteling in voorkeurstaal:** controleer de werkelijke beschikbare tracks en probeer een andere geautoriseerde versie.
- **Update mislukt:** controleer de officiële APK; verwijder de app niet om een fout te omzeilen.
- **Retourpositie niet hersteld:** noteer de gevolgde schermen en of Android de app ondertussen heeft beëindigd.

Meld problemen via [GitHub Issues](https://github.com/onassau/StreamCore/issues), inclusief toestel, versie en reproduceerstappen. Deel geen inloggegevens, provider-URL's of privégegevens.

[Uitgebreide probleemoplossing (Engels)](../guide/troubleshooting.md) · [Technische architectuur](../architecture.md).
