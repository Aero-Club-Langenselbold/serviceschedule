---
title: Logbuch
summary: Festhalten, was repariert und gewartet wurde, von wem und mit welchem Material.
section: maintenance
order: 4
audience: member
modules: LOGBOOK
---
![Das Logbuch](logbook.png)

## Eintrag schreiben {#create}

1. Tippe auf {{t:maintenance.logbook.add}} und wähle Flugzeug oder Gerät.
2. Wähle Datum und Art: {{t:maintenance.logbook.kinds.REPAIR}} oder {{t:maintenance.logbook.kinds.MAINTENANCE}}. Das Datum darf nicht in der Zukunft liegen.
3. Fasse unter {{t:maintenance.logbook.summary}} die Arbeit zusammen. In die Details gehört, was andere wissen sollten.
4. Ergänze unter {{t:maintenance.logbook.performers}} alle, die mitgearbeitet haben. Du stehst schon drin.
5. Trage das verbrauchte Material ein. Stückzahlen werden aus dem [Inventar](help:maintenance/inventory) abgebucht.
6. Verknüpfe Mängel, die damit behoben sind. {{t:maintenance.logbook.markDefectsDone}} meldet sie gleich als erledigt.
7. Füge Fotos hinzu und speichere.

## Ändern und löschen {#change}

Bearbeiten und löschen können den Eintrag alle, die daran beteiligt waren, wer ihn geschrieben hat und Wartungs-Admins. Beim Löschen wird das Material zurückgebucht.

## Einträge des Windenbuchs {#winch}

Jeder Tag aus dem [Windenbuch](help:operations/winch) steht als eigener Eintrag im Logbuch der Winde. Er entsteht von selbst und lässt sich nur im Windenbuch ändern. {{t:maintenance.logbook.openWinchDay}} führt dorthin.

Der Hinweis {{t:maintenance.logbook.incompatibleMaterial}} bedeutet, dass bei einem Vorfall Teile verwendet wurden, die nicht zusammengehören. Bitte prüft das.
