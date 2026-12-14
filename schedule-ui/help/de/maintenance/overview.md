---
title: Flugzeuge und Geräte
summary: Alles, was gewartet wird, mit Werkstattaufenthalten, Aufgaben und offenen Mängeln.
section: maintenance
order: 1
audience: member
modules: MAINTENANCE, DEFECTS, LOGBOOK, CHECKLISTS, WINCH
---
![Die Übersicht der Wartung](maintenance.png)

## Übersicht {#list}

{{t:nav.maintenance.overview}} zeigt jedes Flugzeug, Fahrzeug und Gerät als Karte:

- laufende und geplante Werkstattaufenthalte mit ihrem Fortschritt. Ein Tippen öffnet das [Board](help:maintenance/board) des Aufenthalts.
- Aufgaben außerhalb eines Aufenthalts
- offene Mängel. Ein Tippen führt ins [Mängelbuch](help:maintenance/defects).

Abgeschlossene Aufenthalte lassen sich einblenden.

> Nutzt dein Verein das Modul Wartung nicht, heißt die Seite {{t:nav.maintenance.equipment}}. Sie zeigt dann nur die Geräte, ohne Aufgaben und Aufenthalte, und ist für Wartungs- und Betriebsadmins da.

## Was jeder darf {#rights}

Alle Mitglieder können Aufgaben bearbeiten, Mängel melden, Logbuch schreiben und Wareneingänge buchen. Anlegen, Löschen und Abzeichnen ist Sache der Wartungs-Admins. Flugzeuge und Geräte pflegen auch die Betriebsadmins. Das sind Mitglieder mit dem Recht {{t:users.permissionNames.PERMISSION_MAINTENANCE_MANAGE}} und Administratoren.

## Flugzeug oder Gerät anlegen {#create}

Wartungs- und Betriebsadmins tippen auf {{t:maintenance.aircraft.add}}. Die {{t:maintenance.aircraft.category}} bestimmt, welche [Vorlagen](help:maintenance/templates) und Ersatzteile dazu passen. Muster oder Typ schreibst du bei gleichen Geräten immer gleich, sonst werden sie getrennt behandelt.

> Beim Löschen verschwinden auch alle Aufgaben, Mängel, Werkstattzeiträume, Logbucheinträge und Checklisten des Geräts.
