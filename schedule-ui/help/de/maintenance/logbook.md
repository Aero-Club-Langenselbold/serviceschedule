---
title: Logbuch
summary: Festhalten, was repariert und gewartet wurde, von wem und mit welchem Material.
section: maintenance
order: 4
audience: member
modules: MAINTENANCE, DEFECTS, CHECKLISTS, WINCH
---
![Das Logbuch](logbook.png)

## Eintrag schreiben {#create}

1. Tippe auf {{t:maintenance.logbook.add}} und wähle Flugzeug oder Gerät.
2. Wähle Datum und Art: {{t:maintenance.logbook.kinds.REPAIR}}, {{t:maintenance.logbook.kinds.MAINTENANCE}} oder {{t:maintenance.logbook.kinds.INCIDENT}}. Das Datum darf nicht in der Zukunft liegen.
3. Fasse unter {{t:maintenance.logbook.summary}} die Arbeit zusammen. In die Details gehört, was andere wissen sollten.
4. Trage unter {{t:maintenance.logbook.performers}} alle ein, die mitgearbeitet haben, auch dich selbst.
5. Trage das verbrauchte Material ein. Stückzahlen werden aus dem [Inventar](help:maintenance/inventory) abgebucht.
6. Verknüpfe Mängel, die damit behoben sind. {{t:maintenance.logbook.markDefectsDone}} meldet sie gleich als erledigt.
7. Füge Fotos hinzu und speichere.

## Vorfälle ohne Gerät {#incident}

Nicht alles, was passiert, betrifft ein Flugzeug oder Gerät, z. B. ein beschädigter Zaun. Wähle als Art {{t:maintenance.logbook.kinds.INCIDENT}} und als Gerät {{t:maintenance.logbook.noAircraft}}. Solche Einträge haben keine Mängel und nur Material, das zu allem passt. Über der Liste zeigt {{t:maintenance.logbook.noAircraft}} nur sie.

## Ändern und löschen {#change}

Bearbeiten und löschen können den Eintrag alle, die daran beteiligt waren, wer ihn geschrieben hat und Wartungs-Admins. Beim Löschen wird das Material zurückgebucht.

## Einträge des Windenbuchs {#winch}

Jeder Tag aus dem [Windenbuch](help:operations/winch) steht als eigener Eintrag im Logbuch der Winde. Er entsteht von selbst und lässt sich nur im Windenbuch ändern. {{t:maintenance.logbook.openWinchDay}} führt dorthin.

Der Hinweis {{t:maintenance.logbook.incompatibleMaterial}} bedeutet, dass bei einem Vorfall Teile verwendet wurden, die nicht zusammengehören. Bitte prüft das.

## Einträge des Flugbetriebs {#flight}

Jeder Tag mit [Flugbetrieb](help:operations/flight-operations) steht als Eintrag {{t:maintenance.logbook.kinds.FLIGHT_OPS}} ohne Gerät im Logbuch, mit den Betriebsrichtungen als Titel und den Betriebsleitern als Beteiligten. Er zeigt den Verlauf des Tages und wächst mit jedem Ereignis; ändern lässt er sich nicht. {{t:flightOps.protocol}} lädt das Protokoll, {{t:maintenance.logbook.openFlightOps}} öffnet den Tag.

## Änderungen und Löschungen {#changes}

Die Anwendung schreibt von selbst einen Eintrag der Art {{t:maintenance.logbook.kinds.CHANGE}} ins Logbuch des Geräts, wenn

- eine Checkliste für Betriebsbeginn oder Betriebsende geändert oder gelöscht wird (geänderte Punkte, Freigabe nötig),
- eine begonnene Checkliste des Tages verworfen wird, weil ihre Checkliste gelöscht und neu angelegt wurde (mit dem, was schon abgehakt war),
- ein Mangel gelöscht wird (Beschreibung, Status, Priorität),
- eine Wartungsaufgabe gelöscht wird (Beschreibung, Status und ihre Checkliste).

So bleibt nachvollziehbar, wer wann was geändert hat, auch wenn es selbst nicht mehr da ist. Diese Einträge kann niemand ändern oder löschen. Mit {{t:maintenance.logbook.kinds.CHANGE}} über der Liste siehst du nur sie.
