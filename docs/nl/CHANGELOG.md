# Wijzigingen StreamCore

De nieuwste versie staat bovenaan. Achter elke versie staat of het een ondertekende release is of een versie in ontwikkeling. De [Engelse lijst](../../CHANGELOG.md) is uitgebreider.

## v0.9.5 — Onderhoud metadata, collecties en interface (in ontwikkeling · build 194)

**Consolidatie: fysieke cataloguspaginering** (build 194)

CardEngine beheert de bestaande fysieke pagina- en vooruitkijkroute. De directe ViewModel-route is verwijderd; cache en vooruitkijkstatus blijven per ViewModel. Dezelfde paginagrootte, offset, sortering, zichtbaarheid, committed-snapshot-lezer en invalidatie blijven gelden. Geen nieuwe functie, database-schema, IPC of toolchain. Eén positieve en drie negatieve lokale grensfixtures en vier statische equivalentiecontroles geslaagd. De bestaande WAL-regressie gebruikt nu de productieroute en controleert paginapariteit. Build 191 samengevoegd na groene integratie van 190; 192 en 193 hebben vijf groene kandidaatchecks. Android-CI en fysieke acceptatie blijven afzonderlijk.

**Consolidatie: Featured en Swipe** (build 193)

De uitgelichte titel van een eerder bezoek en het openen van een Swipe-kaart gaan via CardEngine. De oude directe cataloguslezingen verdwijnen. Behoud de exacte filter- en profielcontrole, subjectidentiteit en bevestigde externe fallback; hergebruik een eenmaal gelezen bevestigde linklijst. Bronfilter blijft actief. De live-peer-intersectie en stem-/trailergedrag blijven ongewijzigd. Geen nieuwe matcher, opslag, IPC of toolchain. Positieve en twee negatieve lokale grensfixtures geslaagd; bestaande Featured-regressie gemigreerd en Room-regressie voor Swipe-subject en broncontrole toegevoegd. Build 190 samengevoegd na vijf groene kandidaatchecks en volledig groene integratie van 189; build 191 heeft vijf groene kandidaatchecks. Android-integratie en fysieke acceptatie afzonderlijk.

**Consolidatie: TV-gids en titelkandidaten** (build 192)

De TV-gids haalt kanaalkaarten en zoekintervallen via CardEngine op; de oude ViewModel-methoden zijn verwijderd. Paginering, sortering, datum, regio, profiel, favorieten en navigatiefilters behouden dezelfde DAO-argumenten. Aanbevelingen en externe herkenning gebruiken één begrensde query voor zichtbare titelkandidaten; bestaande herkenning en rangschikking veranderen niet. Geen nieuwe functie, database-schema, IPC of toolchain. Drie gelijkheidscontroles van DAO-argumenten en vijf lokale architectuurfixtures geslaagd; bestaande Room-test uitgebreid met gidspariteit en kandidaatscope. Android-CI en fysieke acceptatie afzonderlijk.

**Consolidatie: gekoppelde titels centraal openen** (build 191)

Filmreeksen, personen en externe collecties delen de bestaande fysieke catalogusvalidatie via CardEngine. De drie directe DAO-lezingen zijn verwijderd; de bestaande afspeelbare rij, voorkeursvolgorde en zeker/ mogelijk-evidence blijven behouden. Uitgeschakelde bronnen tellen niet mee bij het openen van eerder opgeslagen links; verborgen of ontbrekende rijen openen niet. De externe matching blijft bij CollectionEngine; geen nieuwe matcher, opslag, IPC of toolchain. Positieve en drie negatieve lokale architectuurfixtures geslaagd; Room-regressie toegevoegd voor bronfilter, zichtbaarheid, type en voorkeursvolgorde. Build 189 samengevoegd na vijf groene kandidaatchecks en groene integratie van 188. Build 190 heeft vijf groene kandidaatchecks; integratie en fysieke test afzonderlijk.

**Consolidatie: één bron voor publicatiebewijs** (build 190)

Geen nieuwe gebruikersfunctie. Gedeelde SQL-fragmenten voor actueel identiteitsbewijs vervangen herhaling in catalogus, bibliotheek en Time Machine. De oude rail-query en DAO-methode zijn verwijderd; de bestaande groepstest gebruikt CardEngine en vergelijkt sleutels en aantallen met de onafhankelijke paginering. De bouwcontrole blokkeert terugkeer van de oude route en dubbele regels. 16 gewijzigde SQL-expressies zijn na expansie identiek, afgezien van de verwijderde route; lokale positieve en twee negatieve grenscontroles geslaagd. Het gezamenlijke gegevenscontract voor profielen en back-ups is beschreven, zonder opslag- of IPC-migratie. Build 188 is samengevoegd na vijf groene kandidaatchecks en groene integratie van 187; build 189 heeft vijf groene kandidaatchecks. Integratie en praktijktests afzonderlijk.

**Time Machine: bevestigde films en series per dag gebundeld** (build 189)

Nieuwe en teruggekeerde versies met actueel bevestigd identiteitsbewijs verschijnen vóór paginering als één kaart, met hetzelfde dag- en bronfilter voor de teller. Het aantal betreft gebeurtenissen op de geselecteerde dag, niet alle catalogusversies. Verdwenen titels, verlopen bewijs, afleveringen, TV en technische diagnostiek behouden fysieke gebeurtenissen. Afspelen vereist een opnieuw gevalideerde zichtbare locator; geen wijziging aan ruwe geschiedenis, Room-schema of IPC. 14 assertions op de exacte uitgebreide SQL geslaagd; Room- en Android-CI volgen. Build 187 is geïntegreerd via PR #161 (`c644f26`); kandidaatchecks van build 188 zijn alle vijf groen, integratie afzonderlijk.

**Filmkaarten: expliciet bekeken of niet bekeken** (build 188)

De nieuwste gevalideerde lokale kijkstatusbeslissing geldt voor alle huidige bevestigde, toegestane filmversies. Normale afspeelupdates behouden die beslissing; een nieuwe voltooide vertoning kan de film opnieuw op bekeken zetten. Niet bekeken verwijdert de film uit het bekekenfilter en de bekekenbibliotheek, zonder andere fysieke historie te wissen of afspeelposities over te nemen. De extra beslissingsdatum is optioneel in bestaande versleutelde gegevens, zonder Room-migratie. Tien geïsoleerde JVM-tests met productielogica en afhankelijkheidsstubs zijn geslaagd; volledige Android-CI staat nog open.

**Filmkaarten: bekekenstatus en relatieve voortgang** (build 187)

Actuele bevestigde filmversies delen de bekekenstatus, het bekekenfilter en relatieve voortgang van de nieuwste gevalideerde, niet-verwijderde kijkregistratie. Verborgen, uitgeschakelde, onbevestigde en verouderde versies krijgen geen afgeleide status; afleveringen blijven fysiek. De afspeelpositie en schrijfacties voor kijkhistorie blijven per stream; bundelbrede expliciete kijkstatusacties volgen apart. Twaalf lokale SQL-controles zijn geslaagd; Android-CI staat nog open.

**Bibliotheek: gedeelde favoriet- en watchliststatus** (build 186)

Bevestigde, zichtbare film- en serieversies erven elkaars favoriet- en watchliststatus binnen het actieve profiel. Verwijderen raakt alleen de momenteel toegestane opgeslagen versies; toevoegen bewaart de gekozen fysieke versie. Verborgen, uitgeschakelde en onbevestigde items en andere profielen blijven ongemoeid. Bundeling uit behoudt fysiek gedrag. Vijftien lokale SQL-controles zijn geslaagd; alle vijf kandidaatflows zijn groen en PR #160 is gemerged. [Debug-APK build 186](https://github.com/onassau/StreamCore/actions/runs/53274949155/artifacts/18455644715). Praktijkacceptatie staat open.

**CardEngine: canonieke bibliotheekkaarten** (build 185)

Continuïteitsreparatie: nieuwe bundelpublicaties verversen de bestaande pager op dezelfde scrollpositie in plaats van de lijst opnieuw op te bouwen. Beide watchlist-regressietests blijven behouden; de correctie is door alle vijf kandidaatflows en is gemerged. [Debug-APK build 185](https://github.com/onassau/StreamCore/actions/runs/53271495372/artifacts/18454703096). Praktijkacceptatie staat open.

Favorieten en watchlist pagineren bevestigde canonieke film- en seriekaarten vóór de weergave. Alleen opgeslagen, zichtbare versies in het actieve profiel en de gekozen collectie tellen mee. De kaart behoudt haar logische sleutel als de getoonde versie wisselt. Zoeken op titels en goedgekeurde aliassen blijft werken. Herstel, onbevestigde items en afleveringen blijven fysiek gescheiden. Bestaande opslag-, verwijder- en afspeelacties blijven per fysieke versie; bundelbrede status en schrijfacties volgen.

**CardEngine: bibliotheek- en kijkhistorieleesroutes** (build 184)

Bibliotheekpagina’s gebruiken de centrale leeslaag, met dezelfde profiel-, alias- en herstelvoorwaarden. Verder kijken, Recent bekeken en Bekeken herkennen de huidige toegestane filmidentiteiten via CardEngine. De bundelkaart behoudt haar sleutel wanneer een andere fysieke versie de nieuwste wordt. Afleveringen en ontbrekend bewijs blijven gescheiden; verwijderde items worden niet getoond. Afspeelposities en persoonlijke status blijven intact. Het samenvoegen van opgeslagen favorieten en watchlist-items volgt nog.

**CardEngine: fundament** (build 183)

Dezelfde Core-lezer beheert de gepubliceerde kaartlocators van zoeken, rails, Discover, uitgelichte titels en het openen van kaarten. De exacte fysieke locator wordt opnieuw gecontroleerd. De nieuwe alleen-lezen kaartprojectie telt toegestane versies binnen een gepubliceerde bundel, ook wanneer een versie zelf niet bij de zoekwoorden past. Een buildcheck bewaakt de gemigreerde leesroutes. Geen nieuwe matcher, opslagmigratie, persoonlijk bibliotheekgedrag of add-oncontract; de verdere migratie blijft open.

**Zoeken antwoordt in stappen** (build 182)

De huidige hoofdcategorie doorzoekt eerst de lokale catalogus, zonder op andere categorieën, opgeslagen metadata of acteurs te wachten. De overige groepen staan klaar met nul resultaten en vullen zich onafhankelijk; de huidige categorie blijft bovenaan. Goedgekeurde vertaalde titels gebruiken dezelfde selectie als de volledige resultaatpagina’s; gepubliceerde bundels tellen één keer en de bestaande metadataweergave blijft gelden. Verder typen annuleert de oude zoekvraag. De snelheid op een echt toestel moet nog worden gemeten.

**Procesbalk en diagnostiek** (builds 180–181)

De procesbalk reserveert vaste ruimte, ook bij zoekresultaten en hulp. Alleen de terminal mag over de inhoud vallen. De balk gebruikt standaard halve lettergrootte (instelbaar), blijft staan als er geen taken zijn en is direct te verbergen via het menu. Via Instellingen herstel je de vorige weergave. De terminal heeft drie geplande posities, één vaste actieve positie en drie recente resultaten; tik op de actieve taak om gelijktijdige taken te bekijken.

Build 180 was een ongepubliceerde kandidaat met een te vroeg gebruikt versienummer. In build 181 hoort deze correctie weer bij v0.9.5; de integratietest scrolt binnen de werkelijke catalogusruimte en tikt op het zichtbare mediamenu boven de procesbalk. De exacte Android-, catalogus- en Core/Mesh-kandidaatchecks zijn groen; samengevoegd naar develop. Integratie-CI en praktijktest staan daar los van. v0.9.6 blijft gereserveerd voor meereizende profielen.

**Metadata en collecties** (build 179)

Eerste afgebakende onderhoudsstap: de metadata-engine beheert de beurt en geeft die vrij bij annulering; bij een rate-limit blijft dezelfde aanvraag wachtend op haar prioriteit, zonder titelcooldown of bezette beurt. Actief IPC-werk blijft begrensd. Zichtbare collecties vragen hun lokale films op met P1, vooruit met P2. Persistente controles en vastgelegde cataloguswijzigingen voorkomen herhaling per bezoek. Periodieke reekscontrole is beperkt tot aangekondigde of sinds de vorige controle verschenen films; revisiewijzigingen en handmatig vernieuwen blijven werken. Films meer dan drie kalendermaanden weg (of zonder datum) heten Aangekondigd. Build 179 op develop is technisch groen; de praktijktest en bredere kaartsamenvoeging blijven open.

## v0.9.4 — Eén zoekveld voor alles (ondertekende release · build 178)

Uitgebracht op 1 januari 2027. [Releasenotes (Engels)](../releases/v0.9.4.md)

**Je gekozen match wordt meteen opgeslagen** (build 178)

- **Geen "Zoekresultaten verlopen" meer** nadat je een match bevestigt. Dat gebeurde als StreamCore op de achtergrond iets anders opzocht terwijl jij koos. Nu haalt de app je resultaten zelf opnieuw op en neemt de film die je koos.
- **Opnieuw proberen onthoudt je keuze.** Lukt opslaan om een andere reden niet, dan is één tik genoeg zolang je op de pagina blijft.

**Een serie opent als serie** (build 177)

- **Seizoenen staan voorop.** De pagina van een serie zegt hoeveel seizoenen en afleveringen er zijn, en toont per seizoen wat compleet is, wat ontbreekt en wat je zag. Tik op een seizoen voor de afleveringen. Cast en crew volgen direct na de samenvatting.
- **Afspelen speelt af.** De knop start de volgende aflevering, zoals **Afspelen · S1 A1**. Je kiest niet meer eerst een stream.
- **Bronnen blijven op de achtergrond.** "Beschikbare streams" heet bij een serie **Beschikbare bronnen** en staat ingeklapt onderaan. StreamCore neemt de versie die je opende en, als die geen afleveringen heeft, de volgende zekere.
- **Geen "Alle providerconnecties zijn momenteel bezet" meer bij het openen van een serie.** De lijst met afleveringen is geen stream, maar StreamCore behandelde hem wel zo. Alleen een aflevering afspelen vraagt nog een vrije verbinding.
- **Wat ontbreekt zie je vanzelf** als je de add-on titels automatisch laat beschrijven. Voor een serie die je opent vraagt hij dat hooguit één keer per dag.

**Collecties** (build 176)

- **Terug in de collecties brengt je naar waar je was.** Het overzicht begon weer bovenaan nadat je een collectie had geopend.
- **Het overzicht werkt zijn collecties vanzelf af**, alsof je ze één voor één opent: eerst wat in beeld is, dan wat eronder staat, dan de rest. Boven de lijst staat hoeveel er nog zijn.

**Eén zoekopdracht voor alles** (build 175)

- **Films, series, acteurs en crew in één zoekopdracht**, met suggesties vanaf de tweede letter. Op **TV** staan zenders en programma's vooraan.
- **Alle resultaten per soort** na de zoektoets, elk op een eigen rij. **Alle** opent de hele lijst met weergaven en filters; terug brengt je naar je resultaten.
- **Het tabblad waar je bent staat bovenaan**, tenzij je precies de naam van een serie of persoon typt.
- **Een persoon opent met alles waaraan die meewerkte.** Daarvoor is de Metadata Companion nodig.
- Spaties, streepjes en accenten maken niet meer uit: `spiderman` vindt Spider-Man. Wat je typt blijft op je toestel. [Zo zoek je (Engels)](../features/search.md)

**Een verkeerde film uit een bundel** (build 174)

- **Elke versie kan uit een bundel**, ook als die anders heet dan de kaart. Open het menu bij de versie, kies **Match beoordelen / wijzigen** en dan **Afwijzen**.
- **Afgewezen blijft afgewezen.** StreamCore zoekt de film opnieuw op, maar geeft hem nooit meer vanzelf die match.
- **Andere versies toont films met dezelfde naam** die niet in de bundel zitten, met hun jaar. Wat je eruit haalde staat daar ook, met een weg terug.
- **"60" en "Sixty" tellen als dezelfde naam.** Zijn er twee films met die naam en heeft de stream geen jaar, dan is de keuze aan jou.

**Secties op de pagina van een acteur of maker** (build 171)

- **Je klapt elk deel zelf in en uit.** "In je catalogus", "Mogelijk in je catalogus", "Niet in je catalogus" en "Binnenkort" zijn nu secties. Alles staat eerst open. Titels in een ingeklapte sectie worden gewoon verder opgezocht.
- **Het aantal bij een sectie loopt gelijk met de totalen bovenaan.** Tijdens het herkennen liep het even achter.

## v0.9.3 — Een snellere app (ondertekende release · build 169)

Uitgebracht op 31 december 2026. Deze release bevat ook alle versies vanaf v0.8.2, die geen eigen release hadden. [Releasenotes (Engels)](../releases/v0.9.3.md)

- **Importeren gaat sneller**, en films, series en zenders openen eerder en scrollen zonder wachten. Zoeken antwoordt sneller.
- **Versies van een titel samenvoegen kost veel minder werk.** Dat draait op de achtergrond, dus de hele app merkt het.
- **Posters blijven op je toestel** (build 161). Terugscrollen of opnieuw starten haalt niets opnieuw op. Na een week vraagt StreamCore of een poster is veranderd.
- **50.000 beschrijvingen blijven bewaard** in plaats van 1.000, en "geen zekere match" wordt na een week opnieuw opgezocht in plaats van elke vijf minuten.
- **Versies komen samen terwijl je kijkt** (build 158), ook in een geopende categorie of collectie. Er wachten minder titels op jouw keuze.
- **Twee accounts bij één provider** (build 159 en 160): elke stream staat er één keer, een film speelt via het account met plek, en in de speler wissel je van account. Bronnen toont één provider met de accounts erin.
- **Het volledige streamadres toont je naam en wachtwoord niet meer**, maar `*U*` en `*P*`.
- **Herkende films schuiven meteen samen** (build 162), in elke lijst.
- **Filters op genre, score, leeftijd en duur gebruiken alles wat bewaard is** (build 163).
- **Wijzigingen in je bronnen blijven altijd bewaard** (build 169). Een account aan- of uitzetten, of een bron toevoegen of verwijderen, werd heel soms ongemerkt teruggedraaid als een ander deel van de app de lijst net las. Alle titels konden dan dubbel staan. Dit zat in elke eerdere versie.
- **Je plek in een film blijft in beeld na deze update** (build 169). Open je een film, dan komen de versies onder een andere titel, zoals "NL SUBS", meteen mee.
- **Status vernieuwen** deed soms niets terwijl de app titels herkende, en wacht daar nu even op (build 169).
- **Eén kaart, wie de titel ook vond** (build 168). Een film stond soms nog twee keer naast elkaar, als de ene versie zijn beschrijving had van de release van een add-on en de andere van de testversie of een gekoppeld toestel. Dezelfde titel is nu één kaart.
- **Eén kaart per titel, ook met twee accounts** (build 164).
- **Een tabblad blijft zoals je het achterliet** (build 166): weergave, zoekwoorden, filters en plaats. Een tweede tik op hetzelfde tabblad begint opnieuw.
- **Kies ook tijdens het zoeken je weergave** (build 166). Tik op de filterknop: het zoekveld wordt kleiner en de knop voor alles, categorieën of genres is terug. Terug brengt je naar de weergave van vóór het zoeken.
- **De volgende posters staan eerder klaar** (build 167): tot 300 titels vooruit in de lader op wifi, 150 op wifi, 50 op mobiele data en 25 als de accu bijna leeg is. Wat je ziet gaat altijd voor, en waar je voorbij bent gescrold schuift naar achteren.
- **Een bewaarde film op de tv houdt je telefoon niet meer op** (build 167). In de lader werkt hij dan juist alles bij.
- **Je telefoon rust eerder** (build 167): als de tv klaar is, gepauzeerd is of uit staat, en als er niets te doen is. Op een echte accu is dit nog niet gemeten.

Gemeten op een computer met een verzonnen catalogus, niet op een telefoon. De add-ons hoeven niet mee. [Hoe het werkt](../features/speed-and-data.md)

## v0.9.2 — Kijken op een ander toestel, en lijsten die blijven staan (in ontwikkeling · build 156)

- **Stuur een film of aflevering naar een ander toestel** (build 140). Dat vraagt **Hier kijken?** en begint waar jij was. Niets speelt vanzelf. Met Synced Devices Mesh op beide toestellen.
- **Overal verder kijken, per profiel.** Uit tot je het aanzet.
- **Een vraag gaat voor** (build 142): zij wacht niet meer achter een lange synchronisatie.
- **Zoeken in de tv-gids houdt de tijdlijn** (build 144), en uren zonder treffer worden een paar puntjes (build 152).
- **Bibliotheek en Time Machine knipperen niet meer** (build 141), en een lange lijst houdt zijn plek.
- **Terug sluit eerst het toetsenbord** (build 143), daarna wist het je zoekwoorden.
- **Wachten op wifi houdt de rest niet meer op** (build 145), en zelf synchroniseren werkt meteen.
- **Elke collectie van een film** (build 146), met je eigen films en volgorde, en delen als je dat wilt.
- **De procesbalk in gewone taal** (build 147): nu nodig, straks en op de achtergrond.
- **De uitgelichte titel staat er meteen** (build 148) en wisselt elke zeven seconden.
- **Posters bewegen rustig** (build 150), en niets verschuift onder je vinger.
- **Nieuw en populair eerst** (build 151), voor films en series.
- **De onderkant van een pagina staat op het scherm** (build 154), ook met Android 15 en nieuwer.
- **Een film gaat door als Android de decoder nodig heeft** (build 155), en een synchronisatie start weer op de achtergrond (build 156).

Nog niet getest op echte toestellen.

## v0.9.1 — Een lijst die blijft staan (in ontwikkeling · build 139)

- **Geen geknipper meer tijdens scrollen of zoeken.** Alleen de posters die veranderen, bewegen.
- **Versies komen rustig samen** en blijven bij elkaar terwijl een titel opnieuw wordt vergeleken.

## v0.9.0 — Tv en tv-gids op één plek (in ontwikkeling · build 138)

- **Eén tabblad TV**, met een knop die wisselt tussen **Zenders** en **Tv-gids**. Zoeken, filters en volgorde gelden voor allebei.
- **Meer ruimte om te zoeken**: het zoekveld groeit terwijl je typt.
- **Kijk vanaf het begin.** Een pijl bij een programma betekent dat dezelfde film of serie in je eigen catalogus staat.
- **De gids volgt vanzelf** na het synchroniseren van je zenders.

## v0.8.21 — Terug wist je zoekopdracht, en een tabblad begint opnieuw (in ontwikkeling · build 137)

- **Terug in een zoekopdracht wist die** en brengt de lijst naar boven.
- **Een tik op een tabblad begint dat scherm opnieuw**, zonder zoekwoorden en filters.

## v0.8.20 — Een cijfer dat hetzelfde blijft (in ontwikkeling · build 136)

- **Geen verspringende cijfers.** Een titel toont **★ …** tot de bron van je voorkeur heeft geantwoord, en daarna één cijfer.

## v0.8.19 — Elke lijst met posters gaat voor (in ontwikkeling · build 135)

- **Wat je bekijkt krijgt overal eerst zijn informatie**: ook in Ontdekken, Bibliotheek, de Time Machine en verwante titels, van boven naar beneden.

## v0.8.18 — Mogelijke titels van een acteur openen hun gewone details (in ontwikkeling · build 134)

- **De gewone details**, met streams en afspeelknop, en bovenaan de vraag of dit dezelfde titel is. De meeste hebben geen antwoord nodig.

## v0.8.17 — Ondertitels in jouw taal, ook als de stream die niet heeft (in ontwikkeling · build 133)

- **Extra ondertitels vanzelf**, op dit toestel en op de tv. Je kiest talen met een vlag en verschuift de timing in stappen van een halve seconde.
- Werkt met Metadata Companion v0.8.4, met minstens één ondertitelbron aan.

## v0.8.16 — http of https, altijd in beeld (in ontwikkeling · build 132)

- **http of https is een keuze vóór het adres**, met een melding en één tik om het te herstellen.

## v0.8.15 — Mogelijke films worden vanzelf herkend (in ontwikkeling · build 131)

- **Niet meer één voor één openen.** De pagina van een filmreeks zoekt mogelijke films zelf op.

## v0.8.14 — MKV op een tv die geen MKV kent (in ontwikkeling · build 130)

- **Je telefoon pakt de film opnieuw in terwijl hij speelt.** Beeld en geluid blijven gelijk. Per tv onthouden.
- **Kies het geluid en de ondertitels op de afstandsbediening.**

## v0.8.13 — De tv hoort wat de film echt is (in ontwikkeling · build 129)

- **Het bestand zelf beslist**, niet de naam van de provider. Lukt het niet, dan zie je binnen seconden waarom.

## v0.8.12 — Elke collectie één keer (in ontwikkeling · build 128)

- **Geen dubbele collecties meer** na het wisselen van de Metadata-add-on.

## v0.8.11 — Weer thuis, waar je was (in ontwikkeling · build 127)

- **Hier verder kijken** met een serie die op de tablet is gekeken. Eén tik neemt de plek over.

## v0.8.10 — Je reis vult zichzelf (in ontwikkeling · build 126)

- **Vul de reis voor mij** en **Altijd drie afleveringen vooruit**, met Offline Travel Cinema.
- **Het juiste geluid**: een film zonder de taal van de reis wordt vooraf opgemerkt.

## v0.8.9 — Filmavond op de tv (in ontwikkeling · build 125)

- **Een bewaarde film op het grote scherm**, over je eigen wifi, met je telefoon als afstandsbediening.

## v0.8.8 — Klaar op de tablet, gekozen op je telefoon (in ontwikkeling · build 124)

- **Klaarzetten op een ander toestel.** De tablet haalt de film zelf op en meldt wanneer die klaar is.

## v0.8.7 — Klaar voor de reis (in ontwikkeling · build 123)

- **Reis plannen, vertrekcheck en kinderscherm.**

## v0.8.6 — Kijken zonder internet (in ontwikkeling · build 122)

- **Offline klaarzetten** voor films, afleveringen en seizoenen, met Offline Travel Cinema.

## v0.8.5 — Cast en crew met foto's (in ontwikkeling · build 121)

- **Mensen krijgen een gezicht.** De details van een film of serie tonen cast en crew met een ronde foto en hun rol. Wie geen foto heeft, krijgt initialen.
- **Zie wat je van iemand hebt.** Onder de foto staat 🎞️ 3/16 🎬 6/7: 3 van de 16 films en 6 van de 7 series staan in je catalogus. Elke titel telt één keer, ook als iemand erin speelde én hem regisseerde.
- **Tik op iemand voor alle films en series**, met wat je hebt voorop. Een titel die je mist, opent een eigen pagina, voor je watchlist.
- **Titels buiten je catalogus tonen nu ook hun cast** en gerelateerde titels.
- **Placeholders houden de rij op zijn plek** terwijl namen, foto's en tellingen onderweg zijn.
- **Zuinig met aanvragen en opslag.** Eén aanvraag per persoon, alleen voor wie in beeld is, 30 dagen bewaard als tekst. Foto's delen de bestaande afbeeldingencache.

Talkshows, nieuws en titels die nog moeten uitkomen tellen niet mee. De metadatacache krijgt één extra tabel; bestaande gegevens veranderen niet. Vraagt Metadata Companion v0.8.3 (build 24); met een oudere zie je namen en rollen. Nog niet getest op een echte telefoon. [Hoe het werkt](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/cast-and-crew.md).

## v0.8.4 — Beoordelingen in jouw volgorde (in ontwikkeling · build 120)

- **Kies welke beoordeling telt.** Biedt je add-on meer dan één bron, dan zet je ze in volgorde onder **Metadata ophalen → Beoordelingen**. De eerste bron met een cijfer telt, met het eigen aantal stemmen en de naam erbij. Dat geldt ook voor filters en suggesties. Lijsten uit de add-on houden hun eigen cijfers.
- **Gekoppelde apparaten krijgen de cijfers ook** als je een film synchroniseert, zelfs zonder eigen add-on.
- **Metadata blijft hooguit 150 dagen bewaard zonder vernieuwing.** Daarna verdwijnen teksten, afbeeldingen en cijfers, ook als de add-on weg is. Je matches, watchlist, favorieten en geschiedenis blijven, dus een titel vult zich vanzelf weer als je hem ziet.
- **Eén metadata-engine** achter de kaarten, details, het achtergrondwerk, films die nog komen en filmreeksen. Ze gaan nu overal hetzelfde om met een mislukking, een onduidelijk antwoord en je eigen keuze.

De metadatacache krijgt één extra tabel; bestaande gegevens veranderen niet. IMDb-beoordelingen vragen Metadata Companion v0.8.2 (build 23). Nog niet getest op een echte telefoon. [Hoe het werkt](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/ratings.md).

## v0.8.3 — De tv-gids als tijdlijn (in ontwikkeling · build 115)

- **Alle zenders op één tijdlijn.** Zenders blijven links staan, de uren bovenaan, en vegen in één rij verschuift ze allemaal. Een lijn geeft de tijd aan en wat nu op tv is, is blauw. Met **Nu** ga je terug.
- **Tik op een programma voor een eigen pagina**: tijden, hoelang het nog duurt, de beschrijving en wat er hierna op die zender komt. Tik op een zender om te kijken. Wat al geweest is of nog komt, lijkt nooit afspeelbaar.
- **Meer uit je gids.** Afbeelding, afleveringstitel en -nummer, genre en jaar worden bewaard en getoond als je bron ze meestuurt. Ververs de gids één keer om ze te zien; wat ontbreekt, wordt gemeld.
- **Zoeken toont de resultaten nog steeds per zender**, te beginnen bij wat nu bezig is of nog komt.
- Gaten en overlap in een gids verschuiven de programma's erna niet meer.

De database verandert niet. Nog niet getest op een echte telefoon. [Hoe de gids werkt](../features/tv-guide.md) · [Releasenotes](../releases/v0.8.3.md).

## v0.8.2 — Duidelijker zoeken en suggesties, metadata voor wat je ziet (in ontwikkeling · build 114)

- **Een film met meerdere genres staat bij zoeken één keer in beeld**, onder het hoofdgenre. De volgorde in de metadata bepaalt dat; zonder metadata het genre met de meeste versies. In kanalen en andere categorieën kan de film wel vaker staan, en bladeren zonder zoektekst blijft zoals het was.
- **Gerelateerde titels staan netjes onder elkaar**, met de placeholder van de catalogus als er geen poster is. Een film of serie die je hebt, krijgt afspelen en details; een titel die ontbreekt of alleen mogelijk is, krijgt een vergrootglas. Details openen als volledige pagina en terug brengt je naar de titel waar je vandaan kwam.
- **Metadata voor de geopende pagina gaat voor.** Eerst de details die je bekijkt, dan de lijst in beeld, dan de rest. Is de add-on nog bezig, dan wacht de app in plaats van te mislukken. Een onzekere zoekopdracht op de achtergrond blokkeert de details niet meer vijf minuten. **Opnieuw proberen** probeert het nu echt opnieuw.
- **Geen vaste pauze van 1,5 seconde meer tussen titels.** Het aanvraaginterval blijft gelden.
- **Een film die nog moet uitkomen heeft een eigen pagina.** Tik in een filmreeks of lijst op een film met *Binnenkort*: de trailer staat voorop, met releasedatum, samenvatting, regie, cast en meer. Niets over streams, want die zijn er nog niet. Je zet de film daar op je watchlist, of zoekt met het vergrootglas toch in je catalogus.
- **Placeholders houden elk onderdeel van die pagina op zijn plek** en zeggen wat er aan de hand is: laden, nog niet bekend of niet beschikbaar. De details van een titel buiten je catalogus tonen nu ook de poster.

Werkt met Metadata Companion v0.8.1. Nog niet getest op een echte telefoon. [Hoe de voorrang werkt](../technical/priority-execution.md) · [Films die nog komen](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md#a-film-that-is-still-to-come).

## v0.8.1 — Een kleinere app (ondertekende release · build 113)

- **De download is ongeveer 20 MB kleiner.** De video van de demo provider zit niet meer in de app. **Demovideo ophalen** onder Bronnen haalt hem één keer op, of start een demotitel en kies *Ophalen en afspelen*. Daarna speelt de demo zonder internet. Rondkijken in de demo kan altijd zonder internet.
- De video verdwijnt samen met de demo.
- **Een persoonlijk woord** onderaan de instellingen, met een knop naar de [steunpagina](../../SUPPORT.md). Vrijwillig, en het ontgrendelt niets.

Werk je bij vanaf v0.8.0 met de demo aan, haal de video dan één keer op. Nog niet getest op een echte telefoon. [Hoe het werkt](../guide/demo.md#the-video-is-fetched-on-request).

Gebruik hem samen met [Metadata Companion v0.8.1](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.1) en [Synced Devices Mesh v0.8.1](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.1); die zijn ook veel kleiner.

## v0.8.0 — Eerste start, uitleg en app-taal (ondertekende release · build 112)

- **App-taal.** Nederlands of Engels voor de hele app, los van metadata, audio en ondertiteling.
- **Eerste start.** Kies je taal en naam en volg de rondleiding met de demo, of stel het zelf in: alles automatisch, kaal of uit een bestand. Add-ons koppel je op dezelfde plek.
- **Uitleg.** Tik iets aan en zie wat het doet, als kort verhaal terwijl de rest dimt. Te starten bij de instellingen en op een detailpagina. [Hoe het werkt](../guide/first-start.md).
- **Betere standaardinstellingen.** Swipen met 15 titels, MKV-informatie en importdiagnostiek aan, posters automatisch herkennen, verwerken buiten de app, achtergrondniveaus P3 en P4 gepauzeerd, metadata vanaf 300 ms. Wat je zelf koos, blijft staan.
- **Beoordeelde titels kunnen terugkomen** bij het swipen: na een maand, kwartaal of halfjaar.
- **De watchlistmelding** staat aan. Een tik opent de titel, met de reden van de melding.
- **Je eigen bron vervangt de demo** na de eerste geslaagde synchronisatie.

De test met twee apparaten geeft elke app nu een eigen certificaat, net als de uitgebrachte apps, en controleert dat een nagemaakte StreamCore of Mesh wordt geweigerd.

Gebruik hem samen met [Metadata Companion v0.8.0](https://github.com/onassau/StreamCore-MetadataCompanion/releases/tag/v0.8.0) en [Synced Devices Mesh v0.8.0](https://github.com/onassau/StreamCore-SyncedDevicesMesh/releases/tag/v0.8.0). Nog niet getest op een echte telefoon.

## v0.7.11 — Eén ontwikkellijn (in ontwikkeling · build 111)

Alle losse builds zijn nu één geheel: je eigen volgorde in filmreeksen (v0.7.10), de demo provider (v0.7.9), filmreeksen en collecties, trailers die openen waar jij wilt, en streamen naar een tv. Gebruik deze build samen met Metadata Companion v0.6.2-alpha en Synced Devices Mesh v0.7.0-alpha.

## v0.7.11 — YouTube-trailers openen waar jij wilt (in ontwikkeling · build 111)

YouTube-trailers spelen niet meer binnen StreamCore. In Metadata Companion v0.5.0-alpha kies je, ook bij de eerste installatie, of ze mogen openen in de YouTube-app of je browser. Standaard staat dit uit. Laat je het uit, dan toont StreamCore ze helemaal niet. Gebruikte je al YouTube-trailers, zet de nieuwe keuze dan één keer aan. Trailers van de andere bronnen en je eigen bestanden spelen nog steeds binnen StreamCore, ook tijdens het swipen.

StreamCore bevat geen YouTube-adres en ziet de link nooit. De strikte scheiding tussen StreamCore en de add-ons is nu een vastgelegd [ontwerpprincipe](../../AGENTS.md#non-negotiable-architecture). Beide updates zijn nodig. [Hoe het werkt en wat nog niet bewezen is](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/trailers.md#youtube).

## v0.7.10 — Je eigen volgorde in filmreeksen (in ontwikkeling · build 110)

Naast **Op jaartal** en **Tijdlijn** is er nu **Mijn volgorde**. Versleep de films of gebruik de pijlen; de volgorde wordt meteen bewaard voor jouw profiel. Niets wat wordt opgehaald kan die overschrijven. Ook de volgende film om te kijken houdt zich eraan.

Heeft een film nog geen plek in de tijdlijn, dan doet de collectie een voorstel: na de film die ervoor uitkwam. Je neemt het over, plaatst de film zelf of negeert het. Bij **Instellingen › Voorkeuren › Filmreeksen** kies je de standaardvolgorde, de voorstellen en hoe vaak StreamCore naar nieuwe films zoekt: uit, wekelijks of maandelijks.

Met Metadata Companion v0.6.1-alpha worden tijdlijnen bijgewerkt zonder app-update, en een gewijzigde tijdlijn komt binnen een dag binnen in plaats van een week. Nog niet op een echte telefoon getest. [Hoe het werkt](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md).

## v0.7.9 — De demo provider (in ontwikkeling · build 109)

Een complete, verzonnen provider zit nu in de app. Eén tik op **Demo provider inschakelen** onder Connecties geeft je 49 films in 116 streams, 15 series, 14 zenders en een tv-gids, binnen enkele seconden, zonder account en zonder internet. Alle functies draaien hun gewone code: bundels tot zes streams, filmreeksen op jaartal of tijdlijn, Slim afspelen, failover, de Time Machine en samen swipen met drie demo-apparaten. Elke stream speelt Big Buck Bunny.

De demo blijft een bron zoals elke andere: zet hem uit of verwijder hem wanneer je wilt. Hij stuurt alleen wat een provider stuurt. Voor cijfers, acteurs, filmreeksen en trailers gebruik je hem samen met Metadata Companion v0.6.0-alpha, die eigen demodata heeft.

De APK wordt ongeveer 22 MB groter. Nog niet op een echte telefoon getest. [Hoe het werkt](../guide/demo.md) · [De data](../../Demo-data/README.md).

## v0.7.8 — Filmreeksen en collecties (in ontwikkeling · build 108)

Open een film uit een reeks en je ziet alle films op volgorde: "Deel 3 van 8". Wissel tussen **Op jaartal** en **Tijdlijn**, de volgorde waarin het verhaal zich afspeelt. Een film die je hebt, opent zoals altijd; een film die je mist is gedimd en opent de zoekfunctie met de titel al ingevuld. Met terug kom je weer uit waar je was.

De filmcatalogus heeft een nieuwe categorie, **Collecties**: één kaart per reeks, met hoeveel films je hebt en hebt gezien. Een collectie opent op een eigen pagina met je voortgang, het gemiddelde cijfer, de speelduur en de volgende film. **Bekijk alles** toont alle collecties, met filters voor aantal films, cijfer, populariteit, genre, voortgang, complete reeksen en reeksen met een tijdlijn. De metadata van films in een collectie wordt als eerste aangevuld, met één verzoek per film. Je kunt de categorie verplaatsen of verbergen, net als elke andere.

Hiervoor is Metadata Companion v0.5.0-alpha nodig: die kent de reeksen en hun verhaalvolgorde. Catalogusschema 19 voegt drie tabellen toe. Nog niet op een echte telefoon getest. [Hoe het werkt](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/film-series.md).

## v0.7.7 — Streamen via open standaarden (in ontwikkeling · build 107)

Streamen gaat nu via DLNA, de speler die de meeste TV's al hebben, in plaats van via een pagina in de TV-browser. De lijst toont daarom meer dan alleen LG-TV's. FCast-ontvangers werken ook, en één knop opent het schermdelen van Android zelf (Miracast/WiDi). Kan een TV een stream niet zelf ophalen, dan geeft je telefoon hem door; de app probeert dat vanzelf en onthoudt wat werkte. Pauze, spoelen, volume, ondertitelbestanden en je kijkpositie werken zoals eerst. Een webOS-TV krijgt ook pijltjestoetsen in de afstandsbediening, voor de audiosporen en ondertitels in het bestand zelf.

Google Cast zit er niet in: die ontvangers laden hun speler bij Google, en dat past niet bij Core. Getest met een echte DLNA-speler in software, nog niet op een echte TV.

## v0.7.6 — De TV vinden (in ontwikkeling · build 106)

De eerste test op een echt netwerk vond geen TV. De app zoekt nu op twee manieren tegelijk: met de oproep aan het hele netwerk, die veel routers tegenhouden, en met een korte groet aan elk adres naast je telefoon. Antwoordt er niets, dan toont de lijst het adres van je telefoon en wat je op de TV kunt nakijken.

## v0.7.5 — Streamen naar je TV (in ontwikkeling · build 105)

Tik in de speler op het cast-icoon, of kies **Streamen naar TV** in het menu van een titel, en kies je LG-TV. De TV vraagt één keer om toestemming en gaat verder waar je was. Je telefoon wordt de afstandsbediening: pauze, spoelen, volume, ondertitels, audiospoor, volgende aflevering en stoppen. Je kunt een SRT- of WebVTT-bestand toevoegen en de timing verschuiven. Gebruikte TV's worden onthouden. Je kijkpositie komt terug in de app, en als je telefoon weggaat speelt de TV door.

Dit is een eerste testversie: hij heeft nog niet op een echte TV gedraaid, en het streamadres gaat onversleuteld over je eigen netwerk. [Hoe het werkt en wat de grenzen zijn](../features/stream-to-tv.md).

## v0.7.4 — Samen swipen, ieder op een eigen toestel (in ontwikkeling · build 104)

Kies bij *Wie doen er mee?* de gekoppelde apparaten en druk op **Uitnodigen**. De anderen doen met één tik mee en iedereen swipet tegelijk. In de stapel zitten alleen titels die jullie allemaal bij dezelfde provider kunnen afspelen. Je ziet hoe ver de anderen zijn, en een titel die iedereen leuk vindt verschijnt meteen als match; wie wat afwees zie je pas als iedereen klaar is. Je eigen swipe wordt altijd eerst getoond en opgeslagen, dus de stapel wacht nooit op de verbinding. Na een verbroken verbinding of herstart gaan de apparaten verder waar ze waren. Keuzes gaan rechtstreeks en versleuteld tussen je apparaten, zonder titels, providergegevens of profielnamen. Vereist Synced Devices Mesh v0.7.0-alpha op alle apparaten en daar één nieuwe bevestiging; swipen op één toestel werkt zonder. Geen databasewijziging. [Ontwerp, regels en bewijs](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/swipe-together.md). Fysieke test open.

Trailers: Metadata Companion v0.4.0-alpha krijgt YouTube als optionele bron, standaard uit, zonder speler, account, cookies, advertenties of scripts. Core is niet gewijzigd en krijgt nog steeds alleen een naam en een lokale stream. [Wat YouTube ziet en wat nog niet bewezen is](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/trailers.md#youtube).

## v0.7.3 — Series op het podium, swipen met alles op de kaart (in ontwikkeling · build 103)

Een serie is nu één pagina: beeld, titel en feiten, één knop die de aflevering afspeelt waar je bent, en de seizoenen als tabs die in beeld blijven. Je ziet alleen het gekozen seizoen, te beginnen met dat waar je bent. Afleveringen tonen nummer, titel, lengte, samenvatting en voortgang, en openen met hetzelfde beeld. De swipepagina vraagt alleen wat, wie en start; alle andere keuzes staan bij **Instellingen → Voorkeuren → Swipen**, waar het tandwiel in de swipe direct naartoe gaat. De kaart toont jaar, lengte, seizoenen, leeftijd, genres, score, samenvatting en mensen. Met een schuif zet je trailers op elk moment op afspelen of pauze; hij staat standaard uit, en trailers hebben alleen geluid als je dat kiest. De stapel volgt je vinger zonder schermopbouw, houdt de volgende kaarten klaar en herkent een snelle veeg; beoordelingen worden op de achtergrond opgeslagen. Hele series swipe je net als films. Geen databasewijziging. Fysieke test open.

## v0.7.2 — Voor jou, met de reden erbij (in ontwikkeling · build 102)

De nieuwe pagina **Voor jou** stelt titels uit je eigen catalogus voor en zegt waarom: aanbevolen bij een titel die je goed vindt, dezelfde maker, dezelfde acteur of een genre dat je duidelijk graag kijkt. Dit gebeurt op basis van je watchlist, favorieten en bewaarde filmgegevens. Wat je hebt bekeken telt pas mee als je dat aanzet; swipes tellen nooit mee. Alles wordt op het apparaat berekend, zonder netwerkverzoeken. Je kunt de pagina als categorie toevoegen, erdoor swipen of haar in een collectie gebruiken. Test op een telefoon staat nog open.

## v0.7.1 — Complete seizoenen en een releasekalender (in ontwikkeling · build 101)

Bij een serie zie je hoeveel uitgebrachte afleveringen je bronnen hebben, wat er per seizoen ontbreekt, wanneer de volgende komt en of een andere bron het gat vult. Een schema ophalen of een andere bron lezen gebeurt alleen als je erom vraagt. De releasekalender toont films en afleveringen van wat je volgt, per dag of maand. Series automatisch bijhouden staat standaard uit. Lijsten zijn ook te filteren op score, lengte en gesproken taal. Catalogusschema 18 voegt twee tabellen toe. Voor schema's is Companion v0.3.0-alpha nodig. Test op een telefoon staat nog open.

## v0.7.0 — Ontdekken, verzamelen en swipen (in ontwikkeling · build 100)

Lijsten van buiten worden een manier om naar je eigen bibliotheek te kijken. Blader door openbare lijsten, filmreeksen en wisselende selecties, voeg ze toe als categorie en zie meteen wat je kunt kijken: "84 van 120 beschikbaar". Collecties staan tussen je kanalen en genres; op één pagina bepaal je volgorde en zichtbaarheid van allemaal. De editor combineert lijsten met kanalen, genres, providercategorieën, watchlist en favorieten, zonder dubbele titels. Elke rij opent volledig en is te swipen, alleen of om de beurt met anderen op hetzelfde toestel; StreamCore toont wat iedereen wil kijken. Een titel die je nog niet kunt afspelen kan op de watchlist, met een lokale melding als je die aanzet. Beschikbare titels zijn de bestaande bundels, met dezelfde kaart, details en weergave. Een import werkt de beschikbaarheid bij zonder lijsten opnieuw op te halen, en koppelingen die je bevestigt of afwijst blijven staan. Voor lijsten is Metadata Companion v0.2.0-alpha nodig; eigen collecties en swipen werken zonder. De add-on krijgt geen providergegevens, streams, catalogus, kijkgeschiedenis of profielgegevens. [Ontwerp, besluiten en acceptatie](https://github.com/onassau/StreamCore-MetadataCompanion/blob/develop/docs/features/lists.md). Fysieke test staat nog open.

## v0.6.19 — Druk op synchroniseren, klaar (in ontwikkeling · build 99)

Synchroniseren vanuit een film deelt nu de metadata die het apparaat heeft, automatisch gevonden of bevestigd. Eerst telde alleen een handmatige bevestiging. Een film die de provider zonder jaartal aanlevert, kon daardoor nooit worden gedeeld, wat je ook deed. Gekoppelde apparaten krijgen de herkenning, beschrijving en afbeeldingen. Automatische matches worden vervangen; een match die je daar zelf hebt bevestigd, blijft staan. Dubbele vermeldingen van dezelfde film gaan samen mee. Een grote catalogus loopt niet meer tegen de tijdslimiet aan. Nieuwe keuze, standaard uit: **Automatisch synchroniseren** deelt alle gevonden matches in groepen van 64 zolang StreamCore open is. Afspeelfout HTTP 456 wijst nu op een actieve VPN, de bevestigde oorzaak van de gemelde foutcode 2004. Vereist Synced Devices Mesh v0.6.0-alpha op beide apparaten. Fysieke test staat nog open.

## v0.6.18 — Afspelen, rijen en trailers op volledig scherm (in ontwikkeling · build 98)

Correcties na de telefoontest. Kanaal- en genrerijen laadden niet bij grote catalogi: Android herhaalde de hele zoekopdracht voor elke 2 MB aan resultaten. Dat gebeurt nu in één keer. Afspelen volgt nu ook een provider die de stream doorverwijst tussen HTTPS en HTTP; zonder HTTP-toestemming bij de bron wordt niets via HTTP opgevraagd. Een afspeelfout toont de HTTP-status en wat je kunt doen, nooit een adres. De gemelde foutcode 2004 kwam door een actieve VPN (bevestigd na de test). Trailers openen op volledig scherm en draaien mee. Fysieke test staat nog open.

## v0.6.17 — Instellingen in groepen (in ontwikkeling · build 97)

De instellingen zijn één scherm met zeven uitklapbare groepen. Een onderdeel schuift horizontaal in beeld en heeft altijd een terugknop. Import/export staat als pictogram bovenaan; de introductie is alleen nog logo en versie. Alles voor add-ons staat bij elkaar, met een kleine vermelding "ingesteld ✅" en een link om add-ons op GitHub te zoeken. Opties, standaardwaarden en bewaarde keuzes zijn niet veranderd. [Regels en controles](../technical/settings-navigation.md). Fysieke test staat nog open.

## v0.6.16 — Filmische interface (in ontwikkeling · build 96)

Grote achtergronden lopen door achter balken, zoekveld en titelinformatie. Films en series openen met een uitgelicht blok boven horizontale posterrijen; details, series en gewone lijsten delen dezelfde stijl. Eén donker thema in cyaan en violet. Afbeeldingen blijven begrensd in het geheugen, zodat ze bij terugscrollen direct staan. Geen extra opzoekingen voor achtergronden. Wie nog geen weergave koos, begint met kanaalrijen. Fysieke prestatietest volgt.

## v0.6.15 — Trailers via een uitbreiding, met privacy (in ontwikkeling · build 95)

Films en series tonen trailers van een gekoppelde uitbreiding en spelen ze af in de ingebouwde speler. Core maakt zelf geen verbinding met trailerbronnen, maar krijgt een tijdelijke stream van de uitbreiding. Standaard uit, met aparte toestemming. Geen YouTube of Google. Vereist Companion v0.1.8-alpha. Fysieke UAT staat nog open.

## v0.6.14 — Filmbundels synchroniseren met gekoppelde apparaten (in ontwikkeling · build 94)

Eén actie, "Synchroniseren met apparaten", deelt bevestigde filmherkenning via een compatibele kennisuitbreiding. Core controleert ontvangen kennis tegen de eigen catalogus en beschermt lokale bevestigingen en afwijzingen. Aanvragen overleven een herstart; succes verschijnt pas nadat de ontvangende Core heeft opgeslagen. Handmatige bevestigingen worden nu ook via het externe keuzescherm herkend. Metadatacache-migratie 3→4. [Scope, beleid en tests](https://github.com/onassau/StreamCore-SyncedDevicesMesh/blob/develop/docs/features/synchronize.md). Fysieke test over wifi staat nog open.

## v0.6.13 — Proef met echte kennisuitwisseling (in ontwikkeling · build 92 en 93)

Eén zelf gekozen film of serie, met controle op provider en item en alleen na uitdrukkelijke goedkeuring. Build 93 herstelt dat een handmatige metadatabevestiging niet als zodanig werd herkend. [Proef](../history/real-knowledge-pilot.md).

## v0.6.12 — Kanaaleditor en betrouwbare posterrijen (in ontwikkeling · build 91)

Categorieweergaven wachten niet meer op de optionele achtergrondtaak. Eigen kanaalkoppelingen per profiel, met categoriekeuze en vaste voorrang. [Catalogusontdekking](../technical/catalog-discovery.md).

## v0.6.11 — Proef met een algemene kenniskoppeling (in ontwikkeling · build 90)

Ontdekken en toestaan van een kennisuitbreiding, met uitsluitend fictieve gegevens. Geen uitbreiding vereist. [Proef](../history/knowledge-capability-ipc.md).

## v0.6.10 — Films en series ontdekken (in ontwikkeling · build 89)

Posterrijen per kanaal of genre naast de bestaande lijsten en grids, met aanpasbare genres. [Catalogusontdekking](../technical/catalog-discovery.md).

## v0.6.9 — Generieke uitbreidingsbasis (in ontwikkeling · build 88)

Exact provider-domein, sessiegebonden HMAC-tokenhulpmiddelen en doorsnedecontrole. Duurzame lokale bundelrevisieopslag met transacties, versieconflicten, ongewijzigde data en tombstones. Room-migratie 15→16 en regressietests. Nog geen koppeling aan cataloguspublicatie, echte peers of IPC. CI en fysieke acceptatie open.

## v0.6.8 — Titelregels en details (in ontwikkeling · build 87)

Lokale patroonregels met taalclaim, mogelijke alternatieve titel en zoekjaar; visuele preview. Inklapbare streams, andere jaartallen, compacte taalbadges, lokale posters bij gerelateerde titels, processenbalk en afsluiten na handmatige metadatamatch. Lokale hoofdposterkeuze voor bevestigde versies. Herindexering van fysieke matching en meerdere posterreferenties volgen apart. [Scope](../technical/title-rules-detail.md). CI en fysieke acceptatie open.

## v0.6.7 — Ondertekende release (build 86)

Duurzame matching en gedeelde zoekbundels, begrensde MKV-inspectie, adaptieve API-aanvragen, instellingen-JSON, procesprioriteiten en trailerbasis. Signing, upgrade-test en beveiligingsscans geslaagd; herhaalde fysieke acceptatie met akkoord overgeslagen. [Release en bewijs](../releases/v0.6.7.md).

## v0.6.7 — Metadatabetrouwbaarheid (in ontwikkeling · code 83)

Adaptieve aanvraagintervallen en retry, opt-in MKV-headerinspectie, instellingen-JSON en lege terminalrijen. [Scope en UAT](../technical/metadata-reliability.md). CI en fysieke acceptatie open.

## v0.6.7 — Strikte prioriteitsuitvoering (in ontwikkeling · code 82)

Annuleer lager werk bij hogere vraag; gegarandeerde mutexvrijgave; P3/P4 alleen geminimaliseerd na tien minuten zonder hogere vraag; persistente pauze/play/stop per prioriteit. [Scope en UAT](../technical/priority-execution.md). CI en fysieke acceptatie open.

## v0.6.7 — Trailerfoundation (in ontwikkeling · code 81)

Lokale trailerplayer met expliciete bestandskoppeling, onafhankelijke trailerbrontoestemming, persistente generieke bronvolgorde en optionele status-opvraag. Externe zoekopdrachten en afspelen nog niet beschikbaar. Companion 0.1.5-alpha; geen publieke APK-release. [Scope en UAT](../history/uat-v067-foundation.md).

## v0.6.6 — Begrensde metadata en cumulatieve terminal (in ontwikkeling · code 80)

Fasetijd, maximaal tien seconden wachten op metadata-mutex, gedeelde cooldown, optionele Companion API-telling en restbudget, cumulatieve terminalfilters en verticale dekking, rustige groene taalbadges. Companion 0.1.4-alpha. Exacte CI en fysieke acceptatie open.

## v0.6.6 — Taalbadges integratietest (in ontwikkeling · code 79)

Compacte taalrubrieken met badges op dezelfde regel. Apparaattests controleren de afzonderlijke taalbadges, onbekende taal, originele audiotaal en providerclaims. Exacte CI nog niet bevestigd.

## v0.6.6 — Live procesdiagnostiek (in ontwikkeling · code 77)

Compacte terminal met transparantie, twee onafhankelijke pauzeknoppen, generieke Companion-fouten, taalbadges, postervergelijking en ronde Time Machine-filterknop. Geen aanbeveling uitsluitend op basis van recenter jaar. CI en fysieke acceptatie nog niet bevestigd.

## v0.6.6 — Catalog Time Machine dagweergave · ontwikkeling (56)

Compacte dagweergave met unieke zichtbare bronrecords per wijzigingsgroep, optionele eigenaar-diagnostiek en taalclaims bij nieuwe/teruggekeerde versies. Uitsluitend gewijzigde providerdatums voortaan afzonderlijk; Room 15 blijft ongewijzigd. Geen onzekere samenvoeging van titels of herclassificatie van oude geschiedenis. Fysieke acceptatie en titelniveau blijven open.

## v0.6.6 — Titel- en taalherkenning · ontwikkeling (55)

Bronlabels en technische markeringen gescheiden van werkelijke afspeeltracks; omkeerbare titelregels na akkoord eigenaar; taalsamenvatting op grote gegroepeerde kaarten. Room 15 ongewijzigd. [Techniek en schema’s](../technical/title-language-recognition.md). CI en fysieke acceptatie open.

## v0.6.4 — My Library · ontwikkeling (45)

Eigen bibliotheektab met Verder kijken, Watchlist, Favorieten, Recent bekeken en Bekeken. Expliciet herstel van oude favorieten en privacyveilige streamherkomst in de player. [Techniek](../technical/my-library.md). Fundering groen; vervolg zonder fysieke UAT geautoriseerd. CI loopt.

## v0.6.3 — Series Intelligence · ontwikkeling (44)

Voortgang per aflevering, seizoen en serie, volgende onbekeken aflevering, nieuw waargenomen afleveringen en versleutelde lokale opslag. [Techniek](../technical/series-intelligence.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50559954398) en [integratie](https://github.com/onassau/StreamCore/actions/runs/50559954414) groen op `9d2baff` (44); [debug-APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50559954398/artifacts/17338782651). Geen fysieke UAT; eigenaar autoriseerde de Core-fundering.

## v0.6.2 — Watch State & History · ontwikkeling (43)

Recente kijkgeschiedenis, bekeken/onbekeken per fysieke stream, daadwerkelijk afspeeleinde, wissen met lokale verwijdermarkering en filmfilter. [Techniek](../technical/watch-state-history.md). Eigenaar autoriseerde vervolg zonder fysieke UAT van v0.6.1; [Android CI](https://github.com/onassau/StreamCore/actions/runs/50558363261) en [integratie](https://github.com/onassau/StreamCore/actions/runs/50558363265) groen op 0e7a58a; [test-APK ZIP](https://github.com/onassau/StreamCore/actions/runs/50558363261/artifacts/17338546613). Vervolg zonder fysieke UAT geautoriseerd.

## v0.6.1 — Seamless Failover · ontwikkeling (42)

Optioneel verbindingsherstel, maximaal drie pogingen, daarna één bevestigde filmversie. Vorige speler wordt vrijgegeven vóór overschakeling; onzekere tijdlijn vraagt expliciete keuze. [Techniek](../technical/seamless-failover.md). [Android CI](https://github.com/onassau/StreamCore/actions/runs/50556483228) en [integratie](https://github.com/onassau/StreamCore/actions/runs/50556483311) groen op d0a9094. [Test-APK (ZIP)](https://github.com/onassau/StreamCore/actions/runs/50556483228/artifacts/17337761762). Fysieke acceptatie staat open; geen nieuwe ondertekende release.

## v0.6.0 — Playback Continuity · ontwikkeling (41)

Verder kijken, hervatten/opnieuw beginnen, voortgangsbalk, speelduur en lokaal versleutelde afspeelpositie. Instelling blijft na herstart behouden. Oude posities blijven bewaard. Code 41: doorlopende voortgangsbalk, voortgang in filmdetails per fysieke versie, portioneel importeren (500 nieuwe items per geselecteerd type), korte standaardnamen en annuleringsfix. Nog geen ondertekende release of volledige acceptatie. [Techniek](../technical/playback-continuity.md).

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
