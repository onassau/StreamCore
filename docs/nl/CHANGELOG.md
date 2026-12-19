# Wijzigingen StreamCore

## v0.6.1 — Seamless Failover · ontwikkeling (42)

Optioneel verbindingsherstel, maximaal drie pogingen, daarna één bevestigde filmversie. Vorige speler wordt vrijgegeven vóór overschakeling; onzekere tijdlijn vraagt expliciete keuze. [Techniek](../seamless-failover.md). CI en fysieke acceptatie nog niet bevestigd.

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
