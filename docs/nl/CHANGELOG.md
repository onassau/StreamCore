# Wijzigingen StreamCore

## v0.8.5 — Cast en crew met foto's (ontwikkelversie · build 121)

- **Mensen krijgen een gezicht.** De details van een film of serie tonen cast en crew met een ronde foto en hun rol. Wie geen foto heeft, krijgt initialen.
- **Zie wat je van iemand hebt.** Onder de foto staat 🎞️ 3/16 🎬 6/7: 3 van de 16 films en 6 van de 7 series staan in je catalogus. Elke titel telt één keer, ook als iemand erin speelde én hem regisseerde.
- **Tik op iemand voor alle films en series**, met wat je hebt voorop. Een titel die je mist, opent een eigen pagina, voor je watchlist.
- **Titels buiten je catalogus tonen nu ook hun cast** en gerelateerde titels.
- **Placeholders houden de rij op zijn plek** terwijl namen, foto's en tellingen onderweg zijn.
- **Zuinig met aanvragen en opslag.** Eén aanvraag per persoon, alleen voor wie in beeld is, 30 dagen bewaard als tekst. Foto's delen de bestaande afbeeldingencache.

Talkshows, nieuws en titels die nog moeten uitkomen tellen niet mee. De metadatacache krijgt één extra tabel; bestaande gegevens veranderen niet. Vraagt Metadata Companion v0.8.3 (build 24); met een oudere zie je namen en rollen. Nog niet getest op een echte telefoon. [Hoe het werkt](../cast-and-crew.md).

## v0.8.4 — Beoordelingen in jouw volgorde (ontwikkelversie · build 120)

- **Kies welke beoordeling telt.** Biedt je add-on meer dan één bron, dan zet je ze in volgorde onder **Metadata ophalen → Beoordelingen**. De eerste bron met een cijfer telt, met het eigen aantal stemmen en de naam erbij. Dat geldt ook voor filters en suggesties. Lijsten uit de add-on houden hun eigen cijfers.
- **Gekoppelde apparaten krijgen de cijfers ook** als je een film synchroniseert, zelfs zonder eigen add-on.
- **Metadata blijft hooguit 150 dagen bewaard zonder vernieuwing.** Daarna verdwijnen teksten, afbeeldingen en cijfers, ook als de add-on weg is. Je matches, watchlist, favorieten en geschiedenis blijven, dus een titel vult zich vanzelf weer als je hem ziet.
- **Eén metadata-engine** achter de kaarten, details, het achtergrondwerk, films die nog komen en filmreeksen. Ze gaan nu overal hetzelfde om met een mislukking, een onduidelijk antwoord en je eigen keuze.

De metadatacache krijgt één extra tabel; bestaande gegevens veranderen niet. IMDb-beoordelingen vragen Metadata Companion v0.8.2 (build 23). Nog niet getest op een echte telefoon. [Hoe het werkt](../ratings-and-retention.md).

## v0.8.3 — De tv-gids als tijdlijn (ontwikkelversie · build 115)

- **Alle zenders op één tijdlijn.** Zenders blijven links staan, de uren bovenaan, en vegen in één rij verschuift ze allemaal. Een lijn geeft de tijd aan en wat nu op tv is, is blauw. Met **Nu** ga je terug.
- **Tik op een programma voor een eigen pagina**: tijden, hoelang het nog duurt, de beschrijving en wat er hierna op die zender komt. Tik op een zender om te kijken. Wat al geweest is of nog komt, lijkt nooit afspeelbaar.
- **Meer uit je gids.** Afbeelding, afleveringstitel en -nummer, genre en jaar worden bewaard en getoond als je bron ze meestuurt. Ververs de gids één keer om ze te zien; wat ontbreekt, wordt gemeld.
- **Zoeken toont de resultaten nog steeds per zender**, te beginnen bij wat nu bezig is of nog komt.
- Gaten en overlap in een gids verschuiven de programma's erna niet meer.

De database verandert niet. Nog niet getest op een echte telefoon. [Hoe de gids werkt](../tv-guide.md) · [Releasenotes](../releases/v0.8.3.md).

## v0.8.2 — Duidelijker zoeken en suggesties, metadata voor wat je ziet (ontwikkelversie · build 114)

- **Een film met meerdere genres staat bij zoeken één keer in beeld**, onder het hoofdgenre. De volgorde in de metadata bepaalt dat; zonder metadata het genre met de meeste versies. In kanalen en andere categorieën kan de film wel vaker staan, en bladeren zonder zoektekst blijft zoals het was.
- **Gerelateerde titels staan netjes onder elkaar**, met de placeholder van de catalogus als er geen poster is. Een film of serie die je hebt, krijgt afspelen en details; een titel die ontbreekt of alleen mogelijk is, krijgt een vergrootglas. Details openen als volledige pagina en terug brengt je naar de titel waar je vandaan kwam.
- **Metadata voor de geopende pagina gaat voor.** Eerst de details die je bekijkt, dan de lijst in beeld, dan de rest. Is de add-on nog bezig, dan wacht de app in plaats van te mislukken. Een onzekere zoekopdracht op de achtergrond blokkeert de details niet meer vijf minuten. **Opnieuw proberen** probeert het nu echt opnieuw.
- **Geen vaste pauze van 1,5 seconde meer tussen titels.** Het aanvraaginterval blijft gelden.
- **Een film die nog moet uitkomen heeft een eigen pagina.** Tik in een filmreeks of lijst op een film met *Binnenkort*: de trailer staat voorop, met releasedatum, samenvatting, regie, cast en meer. Niets over streams, want die zijn er nog niet. Je zet de film daar op je watchlist, of zoekt met het vergrootglas toch in je catalogus.
- **Placeholders houden elk onderdeel van die pagina op zijn plek** en zeggen wat er aan de hand is: laden, nog niet bekend of niet beschikbaar. De details van een titel buiten je catalogus tonen nu ook de poster.

Werkt met Metadata Companion v0.8.1. Nog niet getest op een echte telefoon. [Hoe de voorrang werkt](../priority-execution.md) · [Films die nog komen](../film-series.md#a-film-that-is-still-to-come).

## v0.8.1 — Een kleinere app (ondertekende release · build 113)

- **De download is ongeveer 20 MB kleiner.** De video van de demo provider zit niet meer in de app. **Demovideo ophalen** onder Bronnen haalt hem één keer op, of start een demotitel en kies *Ophalen en afspelen*. Daarna speelt de demo zonder internet. Rondkijken in de demo kan altijd zonder internet.
- De video verdwijnt samen met de demo.
- **Een persoonlijk woord** onderaan de instellingen, met een knop naar de [steunpagina](../../SUPPORT.md). Vrijwillig, en het ontgrendelt niets.

Werk je bij vanaf v0.8.0 met de demo aan, haal de video dan één keer op. Nog niet getest op een echte telefoon. [Hoe het werkt](../demo-provider.md#the-video-is-fetched-on-request).

Gebruik hem samen met [Metadata Companion v0.8.1](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.1) en [Synced Devices Mesh v0.8.1](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.1); die zijn ook veel kleiner.

## v0.8.0 — Eerste start, uitleg en app-taal (ondertekende release · build 112)

- **App-taal.** Nederlands of Engels voor de hele app, los van metadata, audio en ondertiteling.
- **Eerste start.** Kies je taal en naam en volg de rondleiding met de demo, of stel het zelf in: alles automatisch, kaal of uit een bestand. Add-ons koppel je op dezelfde plek.
- **Uitleg.** Tik iets aan en zie wat het doet, als kort verhaal terwijl de rest dimt. Te starten bij de instellingen en op een detailpagina. [Hoe het werkt](../help-and-first-start.md).
- **Betere standaardinstellingen.** Swipen met 15 titels, MKV-informatie en importdiagnostiek aan, posters automatisch herkennen, verwerken buiten de app, achtergrondniveaus P3 en P4 gepauzeerd, metadata vanaf 300 ms. Wat je zelf koos, blijft staan.
- **Beoordeelde titels kunnen terugkomen** bij het swipen: na een maand, kwartaal of halfjaar.
- **De watchlistmelding** staat aan. Een tik opent de titel, met de reden van de melding.
- **Je eigen bron vervangt de demo** na de eerste geslaagde synchronisatie.

De test met twee apparaten geeft elke app nu een eigen certificaat, net als de uitgebrachte apps, en controleert dat een nagemaakte StreamCore of Mesh wordt geweigerd.

Gebruik hem samen met [Metadata Companion v0.8.0](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.0) en [Synced Devices Mesh v0.8.0](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.0). Nog niet getest op een echte telefoon.

## v0.7.11 — Eén ontwikkellijn (ontwikkeling · build 111)

Alle losse builds zijn nu één geheel: je eigen volgorde in filmreeksen (v0.7.10), de demo provider (v0.7.9), filmreeksen en collecties, trailers die openen waar jij wilt, en streamen naar een tv. Gebruik deze build samen met Metadata Companion v0.6.2-alpha en Synced Devices Mesh v0.7.0-alpha.

## v0.7.11 — YouTube-trailers openen waar jij wilt (ontwikkeling · build 111)

YouTube-trailers spelen niet meer binnen StreamCore. In Metadata Companion v0.5.0-alpha kies je, ook bij de eerste installatie, of ze mogen openen in de YouTube-app of je browser. Standaard staat dit uit. Laat je het uit, dan toont StreamCore ze helemaal niet. Gebruikte je al YouTube-trailers, zet de nieuwe keuze dan één keer aan. Trailers van de andere bronnen en je eigen bestanden spelen nog steeds binnen StreamCore, ook tijdens het swipen.

StreamCore bevat geen YouTube-adres en ziet de link nooit. De strikte scheiding tussen StreamCore en de add-ons is nu een vastgelegd [ontwerpprincipe](../../AGENTS.md#non-negotiable-architecture). Beide updates zijn nodig. [Hoe het werkt en wat nog niet bewezen is](../companion-trailers.md#youtube).

## v0.7.10 — Je eigen volgorde in filmreeksen (ontwikkeling · build 110)

Naast **Op jaartal** en **Tijdlijn** is er nu **Mijn volgorde**. Versleep de films of gebruik de pijlen; de volgorde wordt meteen bewaard voor jouw profiel. Niets wat wordt opgehaald kan die overschrijven. Ook de volgende film om te kijken houdt zich eraan.

Heeft een film nog geen plek in de tijdlijn, dan doet de collectie een voorstel: na de film die ervoor uitkwam. Je neemt het over, plaatst de film zelf of negeert het. Bij **Instellingen › Voorkeuren › Filmreeksen** kies je de standaardvolgorde, de voorstellen en hoe vaak StreamCore naar nieuwe films zoekt: uit, wekelijks of maandelijks.

Met Metadata Companion v0.6.1-alpha worden tijdlijnen bijgewerkt zonder app-update, en een gewijzigde tijdlijn komt binnen een dag binnen in plaats van een week. Nog niet op een echte telefoon getest. [Hoe het werkt](../film-series.md).

## v0.7.9 — De demo provider (ontwikkeling · build 109)

Een complete, verzonnen provider zit nu in de app. Eén tik op **Demo provider inschakelen** onder Connecties geeft je 49 films in 116 streams, 15 series, 14 zenders en een tv-gids, binnen enkele seconden, zonder account en zonder internet. Alle functies draaien hun gewone code: bundels tot zes streams, filmreeksen op jaartal of tijdlijn, Slim afspelen, failover, de Time Machine en samen swipen met drie demo-apparaten. Elke stream speelt Big Buck Bunny.

De demo blijft een bron zoals elke andere: zet hem uit of verwijder hem wanneer je wilt. Hij stuurt alleen wat een provider stuurt. Voor cijfers, acteurs, filmreeksen en trailers gebruik je hem samen met Metadata Companion v0.6.0-alpha, die eigen demodata heeft.

De APK wordt ongeveer 22 MB groter. Nog niet op een echte telefoon getest. [Hoe het werkt](../demo-provider.md) · [De data](../../Demo-data/README.md).

## v0.7.8 — Filmreeksen en collecties (ontwikkeling · build 108)

Open een film uit een reeks en je ziet alle films op volgorde: "Deel 3 van 8". Wissel tussen **Op jaartal** en **Tijdlijn**, de volgorde waarin het verhaal zich afspeelt. Een film die je hebt, opent zoals altijd; een film die je mist is gedimd en opent de zoekfunctie met de titel al ingevuld. Met terug kom je weer uit waar je was.

De filmcatalogus heeft een nieuwe categorie, **Collecties**: één kaart per reeks, met hoeveel films je hebt en hebt gezien. Een collectie opent op een eigen pagina met je voortgang, het gemiddelde cijfer, de speelduur en de volgende film. **Bekijk alles** toont alle collecties, met filters voor aantal films, cijfer, populariteit, genre, voortgang, complete reeksen en reeksen met een tijdlijn. De metadata van films in een collectie wordt als eerste aangevuld, met één verzoek per film. Je kunt de categorie verplaatsen of verbergen, net als elke andere.

Hiervoor is Metadata Companion v0.5.0-alpha nodig: die kent de reeksen en hun verhaalvolgorde. Catalogusschema 19 voegt drie tabellen toe. Nog niet op een echte telefoon getest. [Hoe het werkt](../film-series.md).

## v0.7.7 — Streamen via open standaarden (ontwikkeling · build 107)

Streamen gaat nu via DLNA, de speler die de meeste TV's al hebben, in plaats van via een pagina in de TV-browser. De lijst toont daarom meer dan alleen LG-TV's. FCast-ontvangers werken ook, en één knop opent het schermdelen van Android zelf (Miracast/WiDi). Kan een TV een stream niet zelf ophalen, dan geeft je telefoon hem door; de app probeert dat vanzelf en onthoudt wat werkte. Pauze, spoelen, volume, ondertitelbestanden en je kijkpositie werken zoals eerst. Een webOS-TV krijgt ook pijltjestoetsen in de afstandsbediening, voor de audiosporen en ondertitels in het bestand zelf.

Google Cast zit er niet in: die ontvangers laden hun speler bij Google, en dat past niet bij Core. Getest met een echte DLNA-speler in software, nog niet op een echte TV.

## v0.7.6 — De TV vinden (ontwikkeling · build 106)

De eerste test op een echt netwerk vond geen TV. De app zoekt nu op twee manieren tegelijk: met de oproep aan het hele netwerk, die veel routers tegenhouden, en met een korte groet aan elk adres naast je telefoon. Antwoordt er niets, dan toont de lijst het adres van je telefoon en wat je op de TV kunt nakijken.

## v0.7.5 — Streamen naar je TV (ontwikkeling · build 105)

Tik in de speler op het cast-icoon, of kies **Streamen naar TV** in het menu van een titel, en kies je LG-TV. De TV vraagt één keer om toestemming en gaat verder waar je was. Je telefoon wordt de afstandsbediening: pauze, spoelen, volume, ondertitels, audiospoor, volgende aflevering en stoppen. Je kunt een SRT- of WebVTT-bestand toevoegen en de timing verschuiven. Gebruikte TV's worden onthouden. Je kijkpositie komt terug in de app, en als je telefoon weggaat speelt de TV door.

Dit is een eerste testversie: hij heeft nog niet op een echte TV gedraaid, en het streamadres gaat onversleuteld over je eigen netwerk. [Hoe het werkt en wat de grenzen zijn](../stream-to-device.md).

## v0.7.4 — Samen swipen, ieder op een eigen toestel (ontwikkeling · build 104)

Kies bij *Wie doen er mee?* de gekoppelde apparaten en druk op **Uitnodigen**. De anderen doen met één tik mee en iedereen swipet tegelijk. In de stapel zitten alleen titels die jullie allemaal bij dezelfde provider kunnen afspelen. Je ziet hoe ver de anderen zijn, en een titel die iedereen leuk vindt verschijnt meteen als match; wie wat afwees zie je pas als iedereen klaar is. Je eigen swipe wordt altijd eerst getoond en opgeslagen, dus de stapel wacht nooit op de verbinding. Na een verbroken verbinding of herstart gaan de apparaten verder waar ze waren. Keuzes gaan rechtstreeks en versleuteld tussen je apparaten, zonder titels, providergegevens of profielnamen. Vereist Synced Devices Mesh v0.7.0-alpha op alle apparaten en daar één nieuwe bevestiging; swipen op één toestel werkt zonder. Geen databasewijziging. [Ontwerp, regels en bewijs](../live-swipe.md). Fysieke test open.

Trailers: Metadata Companion v0.4.0-alpha krijgt YouTube als optionele bron, standaard uit, zonder speler, account, cookies, advertenties of scripts. Core is niet gewijzigd en krijgt nog steeds alleen een naam en een lokale stream. [Wat YouTube ziet en wat nog niet bewezen is](../companion-trailers.md#youtube).

## v0.7.3 — Series op het podium, swipen met alles op de kaart (ontwikkeling · build 103)

Een serie is nu één pagina: beeld, titel en feiten, één knop die de aflevering afspeelt waar je bent, en de seizoenen als tabs die in beeld blijven. Je ziet alleen het gekozen seizoen, te beginnen met dat waar je bent. Afleveringen tonen nummer, titel, lengte, samenvatting en voortgang, en openen met hetzelfde beeld. De swipepagina vraagt alleen wat, wie en start; alle andere keuzes staan bij **Instellingen → Voorkeuren → Swipen**, waar het tandwiel in de swipe direct naartoe gaat. De kaart toont jaar, lengte, seizoenen, leeftijd, genres, score, samenvatting en mensen. Met een schuif zet je trailers op elk moment op afspelen of pauze; hij staat standaard uit, en trailers hebben alleen geluid als je dat kiest. De stapel volgt je vinger zonder schermopbouw, houdt de volgende kaarten klaar en herkent een snelle veeg; beoordelingen worden op de achtergrond opgeslagen. Hele series swipe je net als films. Geen databasewijziging. Fysieke test open.

## v0.7.2 — Voor jou, met de reden erbij (ontwikkeling · build 102)

De nieuwe pagina **Voor jou** stelt titels uit je eigen catalogus voor en zegt waarom: aanbevolen bij een titel die je goed vindt, dezelfde maker, dezelfde acteur of een genre dat je duidelijk graag kijkt. Dit gebeurt op basis van je watchlist, favorieten en bewaarde filmgegevens. Wat je hebt bekeken telt pas mee als je dat aanzet; swipes tellen nooit mee. Alles wordt op het apparaat berekend, zonder netwerkverzoeken. Je kunt de pagina als categorie toevoegen, erdoor swipen of haar in een collectie gebruiken. Test op een telefoon staat nog open.

## v0.7.1 — Complete seizoenen en een releasekalender (ontwikkeling · build 101)

Bij een serie zie je hoeveel uitgebrachte afleveringen je bronnen hebben, wat er per seizoen ontbreekt, wanneer de volgende komt en of een andere bron het gat vult. Een schema ophalen of een andere bron lezen gebeurt alleen als je erom vraagt. De releasekalender toont films en afleveringen van wat je volgt, per dag of maand. Series automatisch bijhouden staat standaard uit. Lijsten zijn ook te filteren op score, lengte en gesproken taal. Catalogusschema 18 voegt twee tabellen toe. Voor schema's is Companion v0.3.0-alpha nodig. Test op een telefoon staat nog open.

## v0.7.0 — Ontdekken, verzamelen en swipen (ontwikkeling · build 100)

Lijsten van buiten worden een manier om naar je eigen bibliotheek te kijken. Blader door openbare lijsten, filmreeksen en wisselende selecties, voeg ze toe als categorie en zie meteen wat je kunt kijken: "84 van 120 beschikbaar". Collecties staan tussen je kanalen en genres; op één pagina bepaal je volgorde en zichtbaarheid van allemaal. De editor combineert lijsten met kanalen, genres, providercategorieën, watchlist en favorieten, zonder dubbele titels. Elke rij opent volledig en is te swipen, alleen of om de beurt met anderen op hetzelfde toestel; StreamCore toont wat iedereen wil kijken. Een titel die je nog niet kunt afspelen kan op de watchlist, met een lokale melding als je die aanzet. Beschikbare titels zijn de bestaande bundels, met dezelfde kaart, details en weergave. Een import werkt de beschikbaarheid bij zonder lijsten opnieuw op te halen, en koppelingen die je bevestigt of afwijst blijven staan. Voor lijsten is Metadata Companion v0.2.0-alpha nodig; eigen collecties en swipen werken zonder. De add-on krijgt geen providergegevens, streams, catalogus, kijkgeschiedenis of profielgegevens. [Ontwerp, besluiten en acceptatie](../external-discovery-collections.md). Fysieke test staat nog open.

## v0.6.19 — Druk op synchroniseren, klaar (ontwikkeling · build 99)

Synchroniseren vanuit een film deelt nu de metadata die het apparaat heeft, automatisch gevonden of bevestigd. Eerst telde alleen een handmatige bevestiging. Een film die de provider zonder jaartal aanlevert, kon daardoor nooit worden gedeeld, wat je ook deed. Gekoppelde apparaten krijgen de herkenning, beschrijving en afbeeldingen. Automatische matches worden vervangen; een match die je daar zelf hebt bevestigd, blijft staan. Dubbele vermeldingen van dezelfde film gaan samen mee. Een grote catalogus loopt niet meer tegen de tijdslimiet aan. Nieuwe keuze, standaard uit: **Automatisch synchroniseren** deelt alle gevonden matches in groepen van 64 zolang StreamCore open is. Afspeelfout HTTP 456 wijst nu op een actieve VPN, de bevestigde oorzaak van de gemelde foutcode 2004. Vereist Synced Devices Mesh v0.6.0-alpha op beide apparaten. Fysieke test staat nog open.

## v0.6.18 — Afspelen, rijen en trailers op volledig scherm (ontwikkeling · build 98)

Correcties na de telefoontest. Kanaal- en genrerijen laadden niet bij grote catalogi: Android herhaalde de hele zoekopdracht voor elke 2 MB aan resultaten. Dat gebeurt nu in één keer. Afspelen volgt nu ook een provider die de stream doorverwijst tussen HTTPS en HTTP; zonder HTTP-toestemming bij de bron wordt niets via HTTP opgevraagd. Een afspeelfout toont de HTTP-status en wat je kunt doen, nooit een adres. De gemelde foutcode 2004 kwam door een actieve VPN (bevestigd na de test). Trailers openen op volledig scherm en draaien mee. Fysieke test staat nog open.

## v0.6.17 — Instellingen in groepen (ontwikkeling · build 97)

De instellingen zijn één scherm met zeven uitklapbare groepen. Een onderdeel schuift horizontaal in beeld en heeft altijd een terugknop. Import/export staat als pictogram bovenaan; de introductie is alleen nog logo en versie. Alles voor add-ons staat bij elkaar, met een kleine vermelding "ingesteld ✅" en een link om add-ons op GitHub te zoeken. Opties, standaardwaarden en bewaarde keuzes zijn niet veranderd. [Regels en controles](../settings-navigation.md). Fysieke test staat nog open.

## v0.6.16 — Filmische interface (ontwikkeling · build 96)

Grote achtergronden lopen door achter balken, zoekveld en titelinformatie. Films en series openen met een uitgelicht blok boven horizontale posterrijen; details, series en gewone lijsten delen dezelfde stijl. Eén donker thema in cyaan en violet. Afbeeldingen blijven begrensd in het geheugen, zodat ze bij terugscrollen direct staan. Geen extra opzoekingen voor achtergronden. Wie nog geen weergave koos, begint met kanaalrijen. Fysieke prestatietest volgt.

## v0.6.15 — Trailers via een uitbreiding, met privacy (ontwikkeling · build 95)

Films en series tonen trailers van een gekoppelde uitbreiding en spelen ze af in de ingebouwde speler. Core maakt zelf geen verbinding met trailerbronnen, maar krijgt een tijdelijke stream van de uitbreiding. Standaard uit, met aparte toestemming. Geen YouTube of Google. Vereist Companion v0.1.8-alpha. Fysieke UAT staat nog open.

## v0.6.14 — Filmbundels synchroniseren met gekoppelde apparaten (ontwikkeling · build 94)

Eén actie, "Synchroniseren met apparaten", deelt bevestigde filmherkenning via een compatibele kennisuitbreiding. Core controleert ontvangen kennis tegen de eigen catalogus en beschermt lokale bevestigingen en afwijzingen. Aanvragen overleven een herstart; succes verschijnt pas nadat de ontvangende Core heeft opgeslagen. Handmatige bevestigingen worden nu ook via het externe keuzescherm herkend. Metadatacache-migratie 3→4. [Scope, beleid en tests](../bundle-knowledge-sync.md). Fysieke test over wifi staat nog open.

## v0.6.13 — Proef met echte kennisuitwisseling (ontwikkeling · build 92 en 93)

Eén zelf gekozen film of serie, met controle op provider en item en alleen na uitdrukkelijke goedkeuring. Build 93 herstelt dat een handmatige metadatabevestiging niet als zodanig werd herkend. [Proef](../real-knowledge-pilot.md).

## v0.6.12 — Kanaaleditor en betrouwbare posterrijen (ontwikkeling · build 91)

Categorieweergaven wachten niet meer op de optionele achtergrondtaak. Eigen kanaalkoppelingen per profiel, met categoriekeuze en vaste voorrang. [Catalogusontdekking](../catalog-discovery.md).

## v0.6.11 — Proef met een algemene kenniskoppeling (ontwikkeling · build 90)

Ontdekken en toestaan van een kennisuitbreiding, met uitsluitend fictieve gegevens. Geen uitbreiding vereist. [Proef](../knowledge-capability-ipc.md).

## v0.6.10 — Films en series ontdekken (ontwikkeling · build 89)

Posterrijen per kanaal of genre naast de bestaande lijsten en grids, met aanpasbare genres. [Catalogusontdekking](../catalog-discovery.md).

## v0.6.9 — Generieke uitbreidingsbasis (ontwikkeling · build 88)

Exact provider-domein, sessiegebonden HMAC-tokenhulpmiddelen en doorsnedecontrole. Duurzame lokale bundelrevisieopslag met transacties, versieconflicten, ongewijzigde data en tombstones. Room-migratie 15→16 en regressietests. Nog geen koppeling aan cataloguspublicatie, echte peers of IPC. CI en fysieke acceptatie open.

## v0.6.8 — Titelregels en details (ontwikkeling · build 87)

Lokale patroonregels met taalclaim, mogelijke alternatieve titel en zoekjaar; visuele preview. Inklapbare streams, andere jaartallen, compacte taalbadges, lokale posters bij gerelateerde titels, processenbalk en afsluiten na handmatige metadatamatch. Lokale hoofdposterkeuze voor bevestigde versies. Herindexering van fysieke matching en meerdere posterreferenties volgen apart. [Scope](../title-rules-detail.md). CI en fysieke acceptatie open.

## v0.6.7 — Ondertekende release (build 86)

Duurzame matching en gedeelde zoekbundels, begrensde MKV-inspectie, adaptieve API-aanvragen, instellingen-JSON, procesprioriteiten en trailerbasis. Signing, upgrade-test en beveiligingsscans geslaagd; herhaalde fysieke acceptatie met akkoord overgeslagen. [Release en bewijs](../releases/v0.6.7.md).

## v0.6.7 — Metadatabetrouwbaarheid (ontwikkeling · code 83)

Adaptieve aanvraagintervallen en retry, opt-in MKV-headerinspectie, instellingen-JSON en lege terminalrijen. [Scope en UAT](../metadata-reliability.md). CI en fysieke acceptatie open.

## v0.6.7 — Strikte prioriteitsuitvoering (ontwikkeling · code 82)

Annuleer lager werk bij hogere vraag; gegarandeerde mutexvrijgave; P3/P4 alleen geminimaliseerd na tien minuten zonder hogere vraag; persistente pauze/play/stop per prioriteit. [Scope en UAT](../priority-execution.md). CI en fysieke acceptatie open.

## v0.6.7 — Trailerfoundation (ontwikkeling · code 81)

Lokale trailerplayer met expliciete bestandskoppeling, onafhankelijke trailerbrontoestemming, persistente generieke bronvolgorde en optionele status-opvraag. Externe zoekopdrachten en afspelen nog niet beschikbaar. Companion 0.1.5-alpha; geen publieke APK-release. [Scope en UAT](../uat-v067-foundation.md).

## v0.6.6 — Begrensde metadata en cumulatieve terminal (ontwikkeling · code 80)

Fasetijd, maximaal tien seconden wachten op metadata-mutex, gedeelde cooldown, optionele Companion API-telling en restbudget, cumulatieve terminalfilters en verticale dekking, rustige groene taalbadges. Companion 0.1.4-alpha. Exacte CI en fysieke acceptatie open.

## v0.6.6 — Taalbadges integratietest (ontwikkeling · code 79)

Compacte taalrubrieken met badges op dezelfde regel. Apparaattests controleren de afzonderlijke taalbadges, onbekende taal, originele audiotaal en providerclaims. Exacte CI nog niet bevestigd.

## v0.6.6 — Live procesdiagnostiek (ontwikkeling · code 77)

Compacte terminal met transparantie, twee onafhankelijke pauzeknoppen, generieke Companion-fouten, taalbadges, postervergelijking en ronde Time Machine-filterknop. Geen aanbeveling uitsluitend op basis van recenter jaar. CI en fysieke acceptatie nog niet bevestigd.

## v0.6.6 — Catalog Time Machine dagweergave · ontwikkeling (56)

Compacte dagweergave met unieke zichtbare bronrecords per wijzigingsgroep, optionele eigenaar-diagnostiek en taalclaims bij nieuwe/teruggekeerde versies. Uitsluitend gewijzigde providerdatums voortaan afzonderlijk; Room 15 blijft ongewijzigd. Geen onzekere samenvoeging van titels of herclassificatie van oude geschiedenis. Fysieke acceptatie en titelniveau blijven open.

## v0.6.6 — Titel- en taalherkenning · ontwikkeling (55)

Bronlabels en technische markeringen gescheiden van werkelijke afspeeltracks; omkeerbare titelregels na akkoord eigenaar; taalsamenvatting op grote gegroepeerde kaarten. Room 15 ongewijzigd. [Techniek en schema’s](../title-language-recognition.md). CI en fysieke acceptatie open.

## v0.6.4 — My Library · ontwikkeling (45)

Eigen bibliotheektab met Verder kijken, Watchlist, Favorieten, Recent bekeken en Bekeken. Expliciet herstel van oude favorieten en privacyveilige streamherkomst in de player. [Techniek](../my-library.md). Fundering groen; vervolg zonder fysieke UAT geautoriseerd. CI loopt.

## v0.6.3 — Series Intelligence · ontwikkeling (44)

Voortgang per aflevering, seizoen en serie, volgende onbekeken aflevering, nieuw waargenomen afleveringen en versleutelde lokale opslag. [Techniek](../series-intelligence.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50559954398) en [integratie](https://github.com/onassau/StreamCore/actions/runs/50559954414) groen op `9d2baff` (44); [debug-APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50559954398/artifacts/17338782651). Geen fysieke UAT; eigenaar autoriseerde de Core-fundering.

## v0.6.2 — Watch State & History · ontwikkeling (43)

Recente kijkgeschiedenis, bekeken/onbekeken per fysieke stream, daadwerkelijk afspeeleinde, wissen met lokale verwijdermarkering en filmfilter. [Techniek](../watch-state-history.md). Eigenaar autoriseerde vervolg zonder fysieke UAT van v0.6.1; [Android CI](https://github.com/onassau/StreamCore/actions/runs/50558363261) en [integratie](https://github.com/onassau/StreamCore/actions/runs/50558363265) groen op 0e7a58a; [test-APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50558363261/artifacts/17338546613). Vervolg zonder fysieke UAT geautoriseerd.

## v0.6.1 — Seamless Failover · ontwikkeling (42)

Optioneel verbindingsherstel, maximaal drie pogingen, daarna één bevestigde filmversie. Vorige speler wordt vrijgegeven vóór overschakeling; onzekere tijdlijn vraagt expliciete keuze. [Techniek](../seamless-failover.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50556483228) en [integratie](https://github.com/onassau/StreamCore/actions/runs/50556483311) groen op d0a9094. [Test-APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/50556483228/artifacts/17337761762). Fysieke acceptatie staat open; geen nieuwe ondertekende release.

## v0.6.0 — Playback Continuity · ontwikkeling (41)

Verder kijken, hervatten/opnieuw beginnen, voortgangsbalk, speelduur en lokaal versleutelde afspeelpositie. Instelling blijft na herstart behouden. Oude posities blijven bewaard. Code 41: doorlopende voortgangsbalk, voortgang in filmdetails per fysieke versie, portioneel importeren (500 nieuwe items per geselecteerd type), korte standaardnamen en annuleringsfix. Nog geen ondertekende release of volledige acceptatie. [Techniek](../playback-continuity.md).

[Handleiding](handleiding.md) · [Volledige ontwikkelgeschiedenis (Engels)](../../CHANGELOG.md)

## v0.5.15 — Automatic Poster Matching (19 december 2026)

Officiële ondertekende alpha, Android-versiecode 39. [APK en verificatiebestanden](https://github.com/onassau/StreamCore/releases/tag/v0.5.15).

- Lokale postervergelijking: uit, observeren of automatisch; tolerantie voor taalbanners en beperkte kleur-/schalingsverschillen.
- Kruiscontrole van bevestigde groepen; expliciete afwijzingen, conflicten en ontbrekend bewijs blokkeren automatische uitbreiding.
- Vier compacte catalogusweergaven, onafhankelijke bundel- en afspeelschakelaars, keuze uit twee taal-/ondertitelvoorkeuren.
- Verbeterde terugnavigatie naar details/afleveringen en scrollpositie in geheugen.
- Metadata-koppeling/status vóór import; hersteld automatisch ophalen bij stilstaande zichtbare kaarten in alle vier modi.
- Lokale PMII-instellingen en statistieken standaard ingeklapt. Core werkt zonder add-on.

Build, integratie, ondertekening en geautomatiseerde upgradecontrole geslaagd. Volledige fysieke acceptatie van build 39 is niet vastgelegd. Zie [releasebewijs](../releases/v0.5.15.md).
