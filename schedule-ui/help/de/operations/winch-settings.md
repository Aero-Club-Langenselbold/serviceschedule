---
title: Windenbuch einrichten
summary: Seile, Vorfallarten, Fragen, Material und die Texte im Logbuch.
section: operations
order: 5
audience: winchBook
modules: WINCH
---
Wartungs- und Betriebsadmins finden alles unter {{t:nav.settings}} im Reiter {{t:settings.tabs.winch}}. Er ist in die Bereiche {{t:settings.sections.links}}, {{t:settings.sections.ropes}}, {{t:settings.sections.incidentTypes}} und {{t:settings.sections.texts}} geteilt.

## Verknüpfungen {#links}

- {{t:winch.settings.defectAircraft}}: Wähle das Gerät, das eure Winde ist. Erst dann gibt es im Windenbuch Mängel und Checklisten, und jeder Tag erscheint im Logbuch der Winde.
- {{t:winch.settings.winchDriverServiceLabel}}: Mitglieder mit diesem Dienst dürfen das Windenbuch nutzen. Ohne Auswahl können das nur Windenbuch-Admins.

## Seile {#ropes}

Lege Seile an, benenne sie um und ordne sie. {{t:winch.settings.launchTotal}} ist der Zählerstand, den du auch selbst setzen kannst, zum Beispiel beim Umstieg auf das Windenbuch. Wechseln die Seilnamen mit der Betriebsrichtung, steht die [Position](help:operations/operations-settings#ropes) dabei, zu der er gehört.

## Seil ausbuchen {#retire}

Wird ein Seil ersetzt, nimm {{t:winch.retire.action}}. Das alte Seil wird mit Starts, Vorfällen und Einsatzzeit archiviert, und ein neues mit demselben Namen beginnt bei 0. Die Starts und Vorfälle des alten Seils lassen sich danach nicht mehr ändern.

## Vorfallarten und Fragen {#questions}

Zu jeder Vorfallart kannst du Fragen hinterlegen, die der Windenfahrer beim Erfassen beantwortet: ja oder nein, Text, Zahl oder Auswahl. Pflichtfragen müssen beantwortet werden. Änderst du die Fragen, bleiben frühere Antworten erhalten.

Arten, die schon verwendet wurden, werden beim Löschen nur ausgeblendet.

## Material je Vorfallart {#materials}

Wähle, womit sich ein Vorfall beheben lässt. Dann steht beim Erfassen nur dieses Material zur Wahl. Ohne Auswahl ist es das ganze Inventar.

## Texte im Logbuch {#texts}

Die Vorlagen sind nach Themen gruppiert. Ein rot markiertes Thema enthält einen Fehler, erst ohne Fehler lässt sich speichern.

Aus diesen Vorlagen schreibt das Windenbuch die Einträge im Logbuch. Wörter in geschweiften Klammern sind Platzhalter, zum Beispiel für den Namen des Seils. Was in eckigen Klammern steht, entfällt, wenn die Angabe fehlt. Unter jedem Feld stehen die erlaubten Platzhalter und eine Vorschau.

> Nach dem Speichern werden alle bisherigen Einträge des Windenbuchs im Logbuch mit den neuen Texten geschrieben. Einträge zu ausgebuchten Seilen bleiben, wie sie sind.
