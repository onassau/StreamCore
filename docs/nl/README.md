<img src="../branding/streamcore-logo.webp" alt="StreamCore" width="144">

# StreamCore

**Jouw media. Jouw bibliotheek. Jouw toestel.**

[![Android CI (develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/android.yml)
[![Catalogusintegratie (develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml/badge.svg?branch=develop)](https://github.com/onassau/StreamCore/actions/workflows/catalog-integration.yml)
![Ontwikkelversie](../badges/preview.svg)
![Releasestatus](../badges/stage.svg)

[Read in English](../../README.md)

**Live-tv, films en series in één Android-app.** Kijk wat er vanavond op tv is, zoek samen een film uit of ga verder met de aflevering die je gisteren halverwege hebt uitgezet.

[**Download StreamCore voor Android**](https://github.com/onassau/StreamCore/releases/tag/v0.5.15) · [Wat is er nieuw?](../../CHANGELOG.md)

Voor Android 10 en hoger. Gratis en open source. Geen reclame. Je hebt geen StreamCore-account nodig.

## Zo begin je

1. Download op de releasepagina het **APK-bestand** onder **Assets** en installeer het.
2. Voeg je eigen provideraccount (Xtream), afspeellijst (M3U of M3U8) of losse stream toe. StreamCore levert zelf geen zenders of abonnementen.
3. Kies wat je wilt ophalen. Voor de programmatijden synchroniseer je eerst je tv-zenders en daarna de tv-gids (EPG).

**Releasestatus:** de laatste officiële ondertekende Core-download is **v0.5.15 (build 39)**. De geïntegreerde ontwikkelkandidaat is **v0.6.7 (build 86)**. Android- en integratiecontroles op feature en develop zijn groen; de releasebranch, signing en publicatie volgen nog. Niet alle hieronder beschreven ontwikkelfuncties zitten in v0.5.15. [Release-informatie](../releases/v0.6.7.md) · [Alle releases](https://github.com/onassau/StreamCore/releases). Illustraties tonen verzonnen media.

[Handleiding en instellingen](handleiding.md) · [Nederlandse changelog](CHANGELOG.md) · [Alle documentatie](../README.md)

## Wat is er vanavond op tv?

Zoek op club, programma of zender. In de gids zie je wat er nu en straks te zien is. Open de zender meteen vanuit de gids. Geef je favoriete zenders een ster en verberg de groepen waar je nooit naar kijkt.

![De bekerfinale is nu op Arena. Straks volgt de samenvatting.](../diagrams/tour/guide-nl.svg)

## Snel bladeren of eerst even lezen?

Blader door een grote of kleine lijst of kies voor een groot of klein postergrid. In de grote lijst zie je een korte samenvatting als die beschikbaar is.

![Grote lijst, kleine lijst, groot grid en klein grid](../diagrams/tour/grid-nl.svg)

Zoek op jaartal of zet de nieuwste aanwinsten bovenaan. StreamCore onthoudt je filters.

## Eén film, drie versies

Staat dezelfde film drie keer in je lijst? **Seamless** kan de versies bundelen. Kijk je op dat moment naar de middelste poster, dan blijft die in beeld. Je kunt nog steeds alle drie de versies kiezen.

![Drie versies worden één kaart. Poster B blijft staan omdat die het best in beeld is.](../diagrams/tour/seamless-nl.svg)

Bundeling kan aan of uit. Kies direct een grote/kleine lijst of grid. Optionele **Automatic Poster Matching** vergelijkt originele posters op je toestel, ook met taalbanners; bij twijfel blijft beoordeling handmatig.

## Liever Nederlands gesproken?

Open de film en vergelijk de versies. Zo zie je bijvoorbeeld welke versie Nederlands gesproken is en welke Nederlandse ondertitels heeft. StreamCore onthoudt welke talen tijdens het afspelen beschikbaar waren. Weet de app het nog niet, dan staat er ‘Onbekend’.

![Noordwaarts met Engels geluid en Nederlandse ondertitels of met Nederlands geluid](../diagrams/tour/details-nl.svg)

Een losse add-on kan posters, beoordelingen en extra informatie over het verhaal toevoegen. Ook zonder die add-on kun je bladeren, een versie kiezen en kijken.

## Laat StreamCore kiezen

Liever Nederlands gesproken dan het scherpste beeld? **Slim afspelen** leert tijdens het kijken welke talen beschikbaar zijn. De app vergelijkt bevestigde versies op je toestel en laat zien waarom er eentje bovenaan staat. Kies **Gebalanceerd**, **Beeldkwaliteit** of **Databesparing**. Zelf een andere versie starten kan altijd.

![De Nederlands gesproken versie staat boven de 4K-versie. Elke versie heeft een eigen afspeelknop.](../diagrams/tour/smart-play-nl.svg)

**Tik** op een film om te kijken. Met een gekoppelde, beschikbare add-on opent een tik de details. Bij een gebundelde film zonder Slim afspelen kies je zelf de stream. **Houd ingedrukt** om direct te kijken of gebruik **ⓘ** om versies te vergelijken. Slim afspelen gebruikt bekende waarnemingen; optionele MKV-inspectie in v0.6.7 is een afzonderlijke functie die je bewust inschakelt.

## Ga verder waar je gebleven was

Hervat een film op het laatst bewaarde moment. Wissel tijdens het kijken van taal of ondertiteling. Veeg links omhoog of omlaag voor de helderheid en rechts voor het volume.

![Noordwaarts staat op 42 minuten, met Engels geluid en Nederlandse ondertitels](../diagrams/tour/player-nl.svg)

Kijk je een serie? Kies zelf een seizoen en aflevering of laat de volgende aflevering automatisch starten.

Open **My Library** voor Verder kijken, Watchlist, Favorieten, Recent bekeken en Bekeken. Bewaar films en series terwijl je bladert en ga later verder. Je lijsten en kijkvoortgang blijven op je toestel. [My Library](../my-library.md).

Optioneel [Seamless Failover](../seamless-failover.md) probeert verbindingsherstel en controleert een alternatieve filmversie vóór hervatten.

Open Kijkgeschiedenis voor recent afgespeelde versies, markeer films als bekeken/onbekeken en wis lokale kijkgegevens. Filter Movies op kijkstatus. [Techniek](../watch-state-history.md).

Series Intelligence toont voortgang per aflevering, seizoen en serie, adviseert de volgende onbekeken aflevering en markeert nieuw waargenomen afleveringen. [Techniek](../series-intelligence.md).

## Persoonlijke profielen

Deel één catalogus met het huishouden, met eigen watchlist, favorieten, kijkvoortgang en afspeelvoorkeuren. Kies je lokale profiel via Connecties, Library of Instellingen. [Persoonlijke profielen](../local-profiles.md).

## Catalog Time Machine

Bekijk welke streams zijn toegevoegd, gewijzigd, verdwenen of teruggekeerd per geslaagde catalogusactivatie. Blader per dag, bron en mediatype in de vertrouwde weergavemodi. Synchroniseren bij opstarten is per bron instelbaar. [Catalog Time Machine](../catalog-time-machine.md).

## Betrouwbaar importeren

Portioneel importeren controleert exacte film-URL’s binnen een bron en groep. Verschillende URL’s blijven beschikbaar; importdiagnostiek signaleert mogelijke duplicaten. [Scope en validatie](../stream-import-integrity.md).

Instellingen → Importdiagnostiek biedt ook een lokale alleen-lezen filmcataloguscontrole met voorbeelden, zonder providerverkeer of wijzigingen.

Zoek films en series met titelwoorden in willekeurige volgorde, ook via lokaal bewaarde goedgekeurde titelvertalingen. [Intelligent zoeken](../intelligent-search.md).

De Time Machine opent met een compacte dagweergave. Eigenaardiagnostiek scheidt wijzigingen in brongegevens en uitsluitend gewijzigde providerdatums van nieuwe, teruggekeerde en verdwenen bronrecords. [Time Machine](../catalog-time-machine.md).

## Optionele add-ons en nieuw in v0.6.7

- **Metadata Companion:** installeer de losse [ondertekende Metadata Companion v0.1.7-alpha (build 11)](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.1.7-alpha) en koppel hem met een compatibele Core-versie. De add-on levert optioneel posters, beoordelingen en verhaalinformatie met je eigen accountgegevens. Core werkt ook zonder. De integratie is getest tegen build 86, niet gegarandeerd met iedere oudere versie.
- **Zoeken en bundelen:** zoeken op titelwoorden gebruikt dezelfde bevestigde bundels als de catalogus. Recente beoordelingen en ongewijzigd beeldmateriaal worden hergebruikt; bij tegenstrijdig bewijs blijft handmatige beoordeling mogelijk.
- **Streamdetails:** optionele, begrensde MKV-inspectie kan per versie audio- en ondertitelsporen vinden zonder de film af te spelen. Onvolledige of niet-ondersteunde gegevens blijven onbekend. Gedrag bij echte providers moet nog fysiek worden geverifieerd.
- **Instellingen en achtergrondwerk:** exporteer/importeer geselecteerde voorkeuren als JSON, zonder inloggegevens, kijkhistorie of volledige back-up. Prioriteiten, gezamenlijke afkoeltijd bij API-limieten en aparte pauzeknoppen voor weergave en uitvoering beperken dubbel werk.
- **Trailers:** lokale trailers afspelen en de basis voor optionele bronnen zijn aanwezig. Online trailers zoeken is nog niet beschikbaar.

[Metadata-betrouwbaarheid](../metadata-reliability.md) · [Procesprioriteiten](../priority-execution.md) · [Changelog](../../CHANGELOG.md)

## Hulp en privacy

StreamCore is een lokale mediaspeler, geen aanbieder van zenders of films. Voeg alleen media toe waarvoor je toegang hebt. Geen verplicht account, reclame of telemetrie. Optionele integraties hebben eigen machtigingen en voorwaarden.

[Handleiding](handleiding.md) · [Hulp bij updates](../signing.md) · [Probleem melden](https://github.com/onassau/StreamCore/issues) · [Voor ontwikkelaars](../../AGENTS.md) · [MIT-licentie](../../LICENSE)

Gemaakt door **oNassau**.
