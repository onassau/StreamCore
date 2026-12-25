<img src="../branding/streamcore-logo.webp" alt="StreamCore" width="144">

# StreamCore

**IPTV, the way it should be. Powerful. No ads. No nonsense.**

[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalogusintegratie (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)
[![Ondertekende release v0.6.7](../badges/preview.svg)](https://github.com/onassau/StreamCore/releases/tag/v0.6.7)
[![Ontwikkelversie v0.7.8](../badges/development.svg)](https://github.com/onassau/StreamCore/tree/develop)

[Read in English](../../README.md)

**De IPTV Media Library voor Android.** Maak van je IPTV-abonnementen een rijke, intelligente streamingbeleving: ontdek live-tv, films en series, bundel dubbele titels over providers heen, vergelijk streamversies, automatiseer metadataverrijking en kijk naadloos verder. Veel functies, slimme automatisering en controle over hoe je kijkt.

StreamCore organiseert en speelt streams uit geautoriseerde IPTV-bronnen af. Het is geen contentaanbieder, mediadownloader of zelfgehost mediacenter; de bibliotheek catalogiseert toegang tot streams, geen eigendom van media.

[**Test de ontwikkelversie v0.7.8 (build 108)**](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) · [Uitgebrachte versie v0.6.7](https://github.com/onassau/StreamCore/releases/tag/v0.6.7) · [Wat is er nieuw?](../../CHANGELOG.md)

Voor Android 10 en hoger. Gratis en open source. Geen reclame. Je hebt geen StreamCore-account nodig.

## Versies

| App | Ondertekende release | Ontwikkelversie | Testbuild |
| --- | --- | --- | --- |
| [StreamCore](https://github.com/onassau/StreamCore/tree/develop) | [v0.6.7 (build 86)](https://github.com/onassau/StreamCore/releases/tag/v0.6.7) | **v0.7.8 (build 108)** | [nieuwste van develop](https://github.com/onassau/StreamCore/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Metadata Companion](https://github.com/onassau/StreamCore-MetadataCompanion/tree/develop) | [v0.1.7-alpha (build 11)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.1.7-alpha) | **v0.4.0-alpha (build 15)** | [nieuwste van develop](https://github.com/onassau/StreamCore-MetadataCompanion/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |
| [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh/tree/develop) | nog geen | **v0.5.0-alpha (build 17)** | [nieuwste van develop](https://github.com/onassau/StreamCore-SyncedDevicesMesh/actions/workflows/android.yml?query=branch%3Adevelop+is%3Asuccess) |

Een testbuild is een debugversie en geen release. Open de nieuwste geslaagde run en download de APK onder **Artifacts**; daarvoor moet je bij GitHub zijn ingelogd. Elke testbuild heeft een eigen tijdelijke handtekening, dus Android installeert hem niet over de release of over een andere testbuild. Verwijder je de geïnstalleerde app, dan verdwijnen ook de lokale gegevens.

## Zo begin je

1. Kies hierboven de ontwikkelversie of de uitgebrachte versie en installeer de APK.
2. Voeg je eigen provideraccount (Xtream), afspeellijst (M3U of M3U8) of losse stream toe. StreamCore levert zelf geen zenders of abonnementen.
3. Kies wat je wilt ophalen. Voor de programmatijden synchroniseer je eerst je tv-zenders en daarna de tv-gids (EPG).

**Laatste ondertekende release: v0.6.7 (build 86), 22 december 2026.** Signing, certificaatcontrole, emulator-upgrade en beveiligingsscans zijn geslaagd. Herhaalde fysieke acceptatie is overgeslagen met akkoord van de eigenaar; MKV-gedrag bij echte providers moet nog worden geverifieerd. [Release-informatie](../releases/v0.6.7.md) · [Alle releases](https://github.com/onassau/StreamCore/releases).

> **Dit is de documentatie van de ontwikkelversie (v0.7.8).** De schermen hieronder komen uit de ontwikkelversie en tonen verzonnen titels; de getekende plaatjes zijn illustraties. Het nieuwe uiterlijk, de trailers en het synchroniseren tussen apparaten zitten nog niet in de ondertekende download en moeten nog op een echte telefoon worden getest. Voor de uitgebrachte app: zie de [main-branch](https://github.com/onassau/StreamCore/blob/main/docs/nl/README.md).

[Handleiding en instellingen](handleiding.md) · [Nederlandse changelog](CHANGELOG.md) · [Alle documentatie](../README.md)

## Wat is er vanavond op tv?

Zoek op club, programma of zender. In de gids zie je wat er nu en straks te zien is. Open de zender meteen vanuit de gids. Geef je favoriete zenders een ster en verberg de groepen waar je nooit naar kijkt.

<table><tr>
<td align="center"><img src="../images/guide.webp" alt="Tv-gids met zenders en programmatijden" width="230"><br><sub>Tv-gids</sub></td>
<td align="center"><img src="../images/tv.webp" alt="Lijst met tv-zenders en het huidige programma" width="230"><br><sub>Live-tv</sub></td>
</tr></table>

## Blader zoals jij wilt

Films en series openen met een **uitgelicht blok**: maximaal vijf titels uit je eigen catalogus, groot in beeld. Veeg erdoorheen, speel af of open de details. Daaronder staan posters in rijen per kanaal of per genre.

<table><tr>
<td align="center"><img src="../images/movies.webp" alt="Uitgelicht blok met de film Northbound boven een posterrij" width="230"><br><sub>Uitgelicht</sub></td>
<td align="center"><img src="../images/rails.webp" alt="Posterrijen New Releases en Drama" width="230"><br><sub>Rijen per kanaal of genre</sub></td>
<td align="center"><img src="../images/series.webp" alt="Uitgelicht blok met de serie Harborline" width="230"><br><sub>Series</sub></td>
</tr></table>

Maak eigen rijen door kanalen en genres te koppelen. Liever een gewone catalogus? Kies een grote of kleine lijst, of een groot of klein grid. StreamCore onthoudt je keuze. Zoek op jaartal of zet de nieuwste aanwinsten bovenaan.

[Filmische interface](../cinematic-interface.md) · [Catalogusontdekking](../catalog-discovery.md) · [Weergaven](../catalogus-tweaks.md)

## Eén film, drie versies

Staat dezelfde film drie keer in je lijst? **Seamless** kan de versies bundelen. Kijk je op dat moment naar de middelste poster, dan blijft die in beeld. Je kunt nog steeds alle drie de versies kiezen.

![Drie versies worden één kaart. Poster B blijft staan omdat die het best in beeld is.](../diagrams/tour/seamless-nl.svg)

Bundeling kan aan of uit. Kies direct een grote/kleine lijst of grid. Optionele **Automatic Poster Matching** vergelijkt originele posters op je toestel, ook met taalbanners; bij twijfel blijft beoordeling handmatig.

## Liever Nederlands gesproken?

Open de film en vergelijk de versies. Zo zie je bijvoorbeeld welke versie Nederlands gesproken is en welke Nederlandse ondertitels heeft. StreamCore onthoudt welke talen tijdens het afspelen beschikbaar waren. Weet de app het nog niet, dan staat er ‘Onbekend’.

<table><tr>
<td align="center"><img src="../images/details.webp" alt="Details van de film Northbound met een grote afbeelding" width="230"><br><sub>Details</sub></td>
<td align="center"><img src="../images/streams.webp" alt="Drie versies van Northbound waarvan één aanbevolen" width="230"><br><sub>Kies een versie</sub></td>
</tr></table>

Een losse add-on kan posters, beoordelingen en extra informatie over het verhaal toevoegen. Ook zonder die add-on kun je bladeren, een versie kiezen en kijken.

## Laat StreamCore kiezen

Liever Nederlands gesproken dan het scherpste beeld? **Slim afspelen** leert tijdens het kijken welke talen beschikbaar zijn. De app vergelijkt bevestigde versies op je toestel en laat zien waarom er eentje bovenaan staat. Kies **Gebalanceerd**, **Beeldkwaliteit** of **Databesparing**. Zelf een andere versie starten kan altijd.

![De Nederlands gesproken versie staat boven de 4K-versie. Elke versie heeft een eigen afspeelknop.](../diagrams/tour/smart-play-nl.svg)

**Tik** op een film om te kijken. Met een gekoppelde, beschikbare add-on opent een tik de details. Bij een gebundelde film zonder Slim afspelen kies je zelf de stream. **Houd ingedrukt** om direct te kijken of gebruik **ⓘ** om versies te vergelijken. Slim afspelen gebruikt bekende waarnemingen; optionele MKV-inspectie in v0.6.7 is een afzonderlijke functie die je bewust inschakelt.

## Ga verder waar je gebleven was

Hervat een film op het laatst bewaarde moment. Wissel tijdens het kijken van taal of ondertiteling. Veeg links omhoog of omlaag voor de helderheid en rechts voor het volume.

![Noordwaarts staat op 42 minuten, met Engels geluid en Nederlandse ondertitels](../diagrams/tour/player-nl.svg)

Kijk je een serie? Kies zelf een seizoen en aflevering of laat de volgende aflevering automatisch starten.

<table><tr>
<td align="center"><img src="../images/library.webp" alt="Verder kijken met voortgangsbalken" width="230"><br><sub>Verder kijken</sub></td>
<td align="center"><img src="../images/episodes.webp" alt="Afleveringen van Harborline met voortgang per seizoen" width="230"><br><sub>Afleveringen en voortgang</sub></td>
</tr></table>

Open **My Library** voor Verder kijken, Watchlist, Favorieten, Recent bekeken en Bekeken. Bewaar films en series terwijl je bladert en ga later verder. Je lijsten en kijkvoortgang blijven op je toestel. [My Library](../my-library.md).

Optioneel [Seamless Failover](../seamless-failover.md) probeert verbindingsherstel en controleert een alternatieve filmversie vóór hervatten.

Open Kijkgeschiedenis voor recent afgespeelde versies, markeer films als bekeken/onbekeken en wis lokale kijkgegevens. Filter Movies op kijkstatus. [Techniek](../watch-state-history.md).

Series Intelligence toont voortgang per aflevering, seizoen en serie, adviseert de volgende onbekeken aflevering en markeert nieuw waargenomen afleveringen. [Techniek](../series-intelligence.md).

## Eerst de trailer bekijken

Open een film of serie en speel de trailer af binnen StreamCore. De optionele Metadata Companion zoekt hem op en geeft alleen beeld en geluid door aan StreamCore, dat zelf nooit verbinding maakt met een trailerbron. Je kiest elke bron zelf; ze staan standaard uit. Twee bronnen worden **op je toestel** doorzocht. Je kunt er ook voor kiezen YouTube-trailers buiten StreamCore te openen, in de YouTube-app of je browser. Laat je dat uit, dan toont StreamCore ze niet. [Wat elke bron ziet](../companion-trailers.md#youtube).

<table><tr>
<td align="center"><img src="../images/settings-trailers.webp" alt="Trailerinstellingen met externe bronnen uitgeschakeld" width="230"><br><sub>Uit tot je het zelf aanzet</sub></td>
</tr></table>

Trailers vragen StreamCore v0.6.15 en Companion v0.1.8-alpha, beide in ontwikkeling. Niet elke titel heeft een trailer. [Hoe het werkt en wie wat ziet](../companion-trailers.md).

## Eén keer bevestigen, op al je apparaten gebruiken

Heb je bevestigd welke film een bundel is? Kies **Synchroniseren met apparaten** in het menu. Met de optionele add-on Synced Devices Mesh passen je gekoppelde apparaten dat toe op dezelfde film van dezelfde provider. Je eigen keuzes op een apparaat gaan altijd voor. Titels, streamadressen, wachtwoorden en kijkgeschiedenis worden niet verstuurd. [Synchroniseren](../bundle-knowledge-sync.md) · [Synced Devices Mesh](https://github.com/onassau/StreamCore-SyncedDevicesMesh).

## Persoonlijke profielen

Deel één catalogus met het huishouden, met eigen watchlist, favorieten, kijkvoortgang en afspeelvoorkeuren. Kies je lokale profiel via Connecties, Library of Instellingen. [Persoonlijke profielen](../local-profiles.md).

## Catalog Time Machine

Bekijk welke streams zijn toegevoegd, gewijzigd, verdwenen of teruggekeerd per geslaagde catalogusactivatie. Blader per dag, bron en mediatype in de vertrouwde weergavemodi. Synchroniseren bij opstarten is per bron instelbaar. [Catalog Time Machine](../catalog-time-machine.md).

## Betrouwbaar importeren

Portioneel importeren controleert exacte film-URL’s binnen een bron en groep. Verschillende URL’s blijven beschikbaar; importdiagnostiek signaleert mogelijke duplicaten. [Scope en validatie](../stream-import-integrity.md).

Instellingen → Importdiagnostiek biedt ook een lokale alleen-lezen filmcataloguscontrole met voorbeelden, zonder providerverkeer of wijzigingen.

Zoek films en series met titelwoorden in willekeurige volgorde, ook via lokaal bewaarde goedgekeurde titelvertalingen. [Intelligent zoeken](../intelligent-search.md).

De Time Machine opent met een compacte dagweergave. Eigenaardiagnostiek scheidt wijzigingen in brongegevens en uitsluitend gewijzigde providerdatums van nieuwe, teruggekeerde en verdwenen bronrecords. [Time Machine](../catalog-time-machine.md).

## Nieuw sinds v0.6.7, in ontwikkeling

| Versie | Wat je ervan merkt |
| --- | --- |
| v0.7.0 | Lijsten en collecties tussen je eigen categorieën, met wat beschikbaar is, en samen kiezen door te swipen |
| v0.7.1 | Welke afleveringen per seizoen ontbreken, en een releasekalender |
| v0.7.2 | "Voor jou": suggesties uit je eigen catalogus, met de reden, berekend op het apparaat |
| v0.7.3 | Een cinematische seriepagina met seizoenen als tabs, en swipen met alle informatie en trailers die je aan- of uitschuift |
| v0.7.4 | Samen swipen, ieder op een eigen toestel: live voortgang en direct een match, rechtstreeks tussen je apparaten |
| v0.7.5 | Streamen naar een TV via DLNA of FCast, met je telefoon als afstandsbediening; testversie |
| v0.6.17 | Instellingen in duidelijke groepen, met alles voor add-ons bij elkaar |
| v0.6.19 | Druk op synchroniseren en gekoppelde apparaten krijgen de metadata; automatisch delen als keuze |
| v0.6.18 | Rijen voor zeer grote catalogi, streams die naar een andere server verwijzen en trailers op volledig scherm |
| v0.6.16 | Filmische interface: uitgelicht blok, grote afbeeldingen en één donker thema |
| v0.6.15 | Trailers binnen StreamCore via de optionele Companion |
| v0.6.14 | Bevestigde filmherkenning delen met je gekoppelde apparaten |
| v0.6.10–v0.6.12 | Posterrijen per kanaal en genre, met eigen koppelingen |
| v0.6.8 | Titelregels, overzichtelijkere details en eigen posterkeuze |

[Alle wijzigingen](CHANGELOG.md) · [Hoe de apps samenwerken](../architecture.md)

## Optionele add-ons en nieuw in v0.6.7

- **Metadata Companion:** installeer de losse [ondertekende Metadata Companion v0.1.7-alpha (build 11)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.1.7-alpha) en koppel hem met een compatibele Core-versie. De add-on levert optioneel posters, beoordelingen en verhaalinformatie met je eigen accountgegevens. Core werkt ook zonder. De integratie is getest tegen build 86, niet gegarandeerd met iedere oudere versie.
- **Zoeken en bundelen:** zoeken op titelwoorden gebruikt dezelfde bevestigde bundels als de catalogus. Recente beoordelingen en ongewijzigd beeldmateriaal worden hergebruikt; bij tegenstrijdig bewijs blijft handmatige beoordeling mogelijk.
- **Streamdetails:** optionele, begrensde MKV-inspectie kan per versie audio- en ondertitelsporen vinden zonder de film af te spelen. Onvolledige of niet-ondersteunde gegevens blijven onbekend. Gedrag bij echte providers moet nog fysiek worden geverifieerd.
- **Instellingen en achtergrondwerk:** exporteer/importeer geselecteerde voorkeuren als JSON, zonder inloggegevens, kijkhistorie of volledige back-up. Prioriteiten, gezamenlijke afkoeltijd bij API-limieten en aparte pauzeknoppen voor weergave en uitvoering beperken dubbel werk.
- **Trailers:** v0.6.7 speelt alleen lokale trailerbestanden af. Online trailers horen bij de ontwikkelversie.

[Metadata-betrouwbaarheid](../metadata-reliability.md) · [Procesprioriteiten](../priority-execution.md) · [Changelog](../../CHANGELOG.md)

## Privacy en modulariteit als ontwerpprincipes

Pure functionaliteit, zonder reclame, tracking, betaalmuren voor functies of verplicht account. Catalogi, matchingbeslissingen, kijkgegevens en voorkeuren worden local-first verwerkt. De generieke Core blijft zelfstandig bruikbaar; optionele dienstspecifieke add-ons leveren rijkere functies via afgebakende interfaces. Deze scheiding is bewust ontworpen met F-Droid AntiFeatures in gedachten: gebruikers kiezen externe integraties zelf. F-Droid-toelating/classificatie is nog niet bevestigd.

**StreamCore en de add-ons blijven strikt gescheiden.** StreamCore zelf kent geen enkele externe dienst. In de add-on kies je welke diensten je gebruikt; alles staat standaard uit. Wat je uit laat, wordt niet aan StreamCore doorgegeven, dus daar zie je het ook niet. Een andere app of website openen is je eigen keuze, en onze apps volgen je nooit en tonen geen reclame. [Het volledige principe](../../AGENTS.md#non-negotiable-architecture).

Externe diensten hebben eigen voorwaarden en privacybeleid; gebruik alleen geautoriseerde IPTV-toegang.

## Waar StreamCore naartoe gaat — roadmap

We willen een IPTV-beleving die veel verder gaat dan een traditionele zenderlijst. Op de planning: rijkere ontdekking en aanbevelingen, optimalisatie voor Android TV, geavanceerde live-tv en EPG, en gezinsprofielen met ouderlijk toezicht en kijkstatistieken.

**Synced Devices Mesh** deelt in de ontwikkelversie al bevestigde films. Daarna volgen automatisch delen zonder knop, en series. **Distributed Stream Intelligence (v1.2.x)** moet metadata-opzoekingen en streamanalyse verdelen over gekoppelde toestellen, met respect voor accountlimieten, lokale toestemming en privacy. Elk toestel blijft zelfstandig bruikbaar.

Dit zijn geplande functies, niet de mogelijkheden van de huidige APK. [Core- en add-onroadmap](../roadmap.md) · [Projectplan](../project-plan.md) · [Distributed intelligence](../distributed-stream-intelligence-roadmap.md) · [Family Controls en statistieken](../family-controls-statistics-roadmap.md).

## Hulp

[Handleiding](handleiding.md) · [Hulp bij updates](../signing.md) · [Probleem melden](https://github.com/onassau/StreamCore/issues) · [Voor ontwikkelaars](../../AGENTS.md) · [MIT-licentie](../../LICENSE)

Gemaakt door **oNassau**.
