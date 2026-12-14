---
title: Werkstattplan
summary: Wann welches Flugzeug oder Gerät in der Werkstatt ist und wie weit die Arbeit ist.
section: maintenance
order: 5
audience: member
modules: MAINTENANCE
---
![Der Werkstattplan](workshop.png)

## Plan lesen {#read}

Jede Zeile ist ein Flugzeug oder Gerät, jeder Balken ein Werkstattaufenthalt. Die Füllung zeigt den Anteil der erledigten Schritte, die senkrechte Linie steht für heute. Ein Klick auf einen Balken zeigt Einzelheiten und führt zum [Board](help:maintenance/board).

## Zeitraum einplanen {#plan}

Wartungs-Admins tippen auf {{t:maintenance.schedule.add}} oder klicken in der Zeile auf den ersten Tag. Beide Tage zählen mit. Zeiträume verschiedener Flugzeuge dürfen sich überschneiden, die desselben Flugzeugs nicht. Ein Aufenthalt mit Aufgaben kann nicht mehr zu einem anderen Flugzeug wechseln.

Danach füllst du das Board, am schnellsten [aus Vorlagen](help:maintenance/board#templates).

## Ändern und löschen {#change}

Datum und Notiz änderst du direkt nach einem Klick auf den Balken. Löschst du einen Zeitraum, bleiben seine Aufgaben auf dem Board {{t:maintenance.board.unscheduled}} erhalten.
