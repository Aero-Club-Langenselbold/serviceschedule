---
title: Zeitplan und Flugbriefing
summary: Ankunft an jedem Wegpunkt berechnen und alles zum Flug drucken oder als PDF speichern.
section: operations
order: 13
audience: member
modules: FLIGHT_PREPARATION
---
Wenn deine [Strecke](help:operations/flight-planning) steht, sagt dir der Zeitplan, wann du wo ankommst. Das Flugbriefing fasst alles auf Papier oder als PDF zusammen. Beides findest du in der [Kursberechnung](help:operations/course-calculation).

> Beides ist nur eine Planungshilfe. Hole vor dem Flug das offizielle Briefing mit NOTAM und die Flugwetterberatung ein.

## Zeitplan {#schedule}

![Zeitplan mit Ankunftszeiten, erwarteter Thermik und einer Warnung](flight-schedule.png)

1. Wähle unter {{t:flightPrep.routeWeather.title}} Tag und Uhrzeit des Abflugs. Gemeint ist die Zeit über dem ersten Wegpunkt.
2. Trage je Schenkel {{t:flightPrep.sheet.tas}} und {{t:flightPrep.sheet.climb}} ein. {{t:flightPrep.schedule.adopt}} füllt leere Felder mit dem Wert der [Thermikkarten](help:operations/flight-thermals).
3. Lies unter {{t:flightPrep.schedule.title}} die Ankunft an jedem Wegpunkt ab.

Mit Steigen rechnet der Zeitplan die Zeit fürs Kreisen ein: Die Höhe, die du beim Gleiten verlierst, steigst du wieder. Wie viel das ist, folgt aus {{t:flightPrep.aircraft.glideRatio}} und {{t:flightPrep.aircraft.glideSpeed}} des Flugzeugs. Der Wind versetzt dich auch beim Kreisen. Ohne Steigen fliegst du geradeaus durch. Nicht enthalten sind Start, Endanflug und Umwege.

Deshalb ist der Zeitplan länger als die {{t:flightPrep.sheet.duration}} der Kursberechnung. Die bleibt ohne Kreisen, damit sie zur Rechnung von Hand passt.

Eine rote Zeile warnt, wenn die nutzbare Thermik vor der Ankunft endet, beim Abflug noch fehlt oder an diesem Tag ausbleibt.

> Die Thermik ist geschätzt, und zwar für die Mitte jedes Schenkels. Plane Reserven ein.

## Flugbriefing drucken {#print}

{{t:flightPrep.print.title}} am Ende der Kursberechnung öffnet die Druckansicht. Sie enthält Karte, Zeitplan, Formblatt, Lufträume, METAR und TAF an Start und Ziel sowie die Winddreiecke. Was du nicht brauchst, wählst du oben ab.

1. Warte, bis Karte und Wetter geladen sind.
2. Tippe auf {{t:flightPrep.print.print}}.
3. Wähle einen Drucker oder das Speichern als PDF. Auf dem Handy geht das über das Teilen-Menü oder die Druckvorschau.

Stelle 100 % ein, wenn du die Winddreiecke nachmessen willst. Die Linie am Ende ist dann genau 5 cm lang.

Bei jedem Teil stehen Quelle, Modelllauf und die Zeit, zu der er geladen wurde. Das Briefing altert: Drucke es kurz vor dem Flug neu. Die Karte erscheint nur, wenn du ihrem [Laden zugestimmt](help:operations/flight-preparation#load) hast.
