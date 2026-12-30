---
title: Flugzeuge und Geräte
summary: Alles, was gewartet wird, mit Werkstattaufenthalten, Aufgaben und offenen Mängeln.
section: maintenance
order: 1
audience: member
modules: MAINTENANCE, DEFECTS, CHECKLISTS, WINCH
---
![Die Übersicht der Wartung](maintenance.png)

## Übersicht {#list}

{{t:nav.maintenance.overview}} zeigt jedes Flugzeug, Fahrzeug und Gerät als Karte, oben mit seinem Bild, falls eines hinterlegt ist:

- laufende und geplante Werkstattaufenthalte mit ihrem Fortschritt. Ein Tippen öffnet das [Board](help:maintenance/board) des Aufenthalts.
- Aufgaben außerhalb eines Aufenthalts
- die Zahl der offenen Mängel. Ein Tippen zeigt alle Mängel des Geräts im [Mängelbuch](help:maintenance/defects).
- {{t:maintenance.schema.map.open}} bei Flugzeugen mit Schema: die offenen Mängel [in der Zeichnung](help:maintenance/defects#map)
- das Flughandbuch (bei Fahrzeugen und Geräten die Betriebsanleitung), falls hinterlegt

Abgeschlossene Aufenthalte lassen sich einblenden. Wartungs- und Betriebsadmins ändern ein Flugzeug oder Gerät mit dem Stift direkt auf der Karte. Wartungs-Admins öffnen oben die [{{t:nav.maintenance.defectOverview}}](help:maintenance/defects#overview) aller Flugzeuge.

> Nutzt dein Verein das Modul Wartung nicht, heißt die Seite {{t:nav.maintenance.equipment}}. Sie zeigt dann nur die Geräte, ohne Aufgaben und Aufenthalte, und ist für Wartungs- und Betriebsadmins da.

## Was jeder darf {#rights}

Alle Mitglieder können Aufgaben bearbeiten, Mängel melden, Logbuch schreiben und Wareneingänge buchen. Anlegen, Löschen und Abzeichnen ist Sache der Wartungs-Admins. Flugzeuge und Geräte pflegen auch die Betriebsadmins. Das sind Mitglieder mit dem Recht {{t:users.permissionNames.PERMISSION_MAINTENANCE_MANAGE}} und Administratoren.

## Flugzeug oder Gerät anlegen {#create}

Wartungs- und Betriebsadmins tippen auf {{t:maintenance.aircraft.add}}. Die {{t:maintenance.aircraft.category}} bestimmt, welche [Vorlagen](help:maintenance/templates) und Ersatzteile dazu passen. Muster oder Typ schreibst du bei gleichen Geräten immer gleich, sonst werden sie getrennt behandelt.

Nutzt der Verein die Flugvorbereitung, trägst du beim Bearbeiten eines Flugzeugs auch seine [Werte für die Kursberechnung](help:operations/flight-preparation-settings#aircraft) ein.

## Bild und Handbuch {#media}

Ist das Gerät gespeichert, findest du beim Bearbeiten darunter {{t:maintenance.media.photo}} und das Handbuch. Beides wird sofort gespeichert, nicht erst mit {{t:common.save}}.

- {{t:maintenance.media.uploadPhoto}}: Das Bild steht in den [Checklisten](help:operations/checklists#open) und auf den Karten über dem Kennzeichen. Ein neues ersetzt das alte.
- {{t:maintenance.media.uploadManual}}: das Handbuch als PDF, bis 50 MB.
- {{t:maintenance.media.manualLink}}: statt der Datei ein Link, z. B. zur Seite des Herstellers.

PDF und Link schließen sich aus: Was du zuletzt hinterlegst, ersetzt das andere. Alle Mitglieder können Bild und Handbuch ansehen.

## Schema für Mängel {#schema}

Bei Flugzeugen steht beim Bearbeiten außerdem das {{t:maintenance.schema.title}}. Aus wenigen Angaben entsteht eine einheitliche Zeichnung von oben, unten und beiden Seiten, auf der Mitglieder die Stelle eines Mangels markieren (siehe [Mängelbuch](help:maintenance/defects#location)).

1. Wähle unter {{t:maintenance.schema.preset}} die Bauart, die am besten passt, oder übernimm mit {{t:maintenance.schema.copyFrom}} das Schema eines gleichen Flugzeugs.
2. Passe die Angaben an dein Flugzeug an: Antrieb, Leitwerk, Flügellage, Spannweite, Sitze, Fahrwerk, Winglets, Klappen und Streben. Die Vorschau zeigt sofort, wie es aussieht.
3. Tippe auf {{t:maintenance.schema.save}}.

Das Schema gehört zu genau diesem Flugzeug, nicht zum Muster: Zwei gleiche Flugzeuge können sich unterscheiden, etwa durch Winglets. Markierte Stellen bleiben erhalten, wenn du es änderst oder mit {{t:maintenance.schema.delete}} entfernst. Für Fahrzeuge und sonstige Geräte gibt es kein Schema.

![Das Schema eines Flugzeugs](aircraft-schema.png)

> Beim Löschen verschwinden auch alle Aufgaben, Mängel, Werkstattzeiträume, Logbucheinträge und Checklisten des Geräts.
