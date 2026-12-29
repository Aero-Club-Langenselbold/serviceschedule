---
title: Strecken planen
summary: Wegpunkte setzen, Lufträume prüfen, Strecken speichern, teilen, importieren und exportieren.
section: operations
order: 9
audience: member
modules: FLIGHT_PREPARATION
---
Auf der Karte der [Flugvorbereitung](help:operations/flight-preparation) legst du eine Strecke aus Wegpunkten an. Unter der Karte stehen Kurs, Entfernung und Missweisung jedes Schenkels.

> Die Planung ist nur eine Hilfe. Sie ersetzt weder das offizielle Briefing noch AIP und NOTAM.

![Karte mit einer Strecke, darunter Wegpunkte und Lufträume](flight-route.png)

## Wegpunkte setzen {#points}

1. Tippe auf {{t:flightPrep.route.plan}} und dann der Reihe nach auf die Karte. In der Nähe eines Flugplatzes oder Meldepunkts rastet der Wegpunkt dort ein.
2. Ziehe einen Punkt, um ihn zu verschieben.
3. Unter der Karte gibst du den Punkten Namen, änderst die Reihenfolge oder entfernst sie.
4. Tippe noch einmal auf {{t:flightPrep.route.plan}}, um wieder Lufträume anzusehen.

{{t:flightPrep.route.close}} hängt den Startpunkt ans Ende. {{t:flightPrep.route.reverse}} dreht die Strecke um.

Der Kurs gilt für die Mitte des Schenkels, so wie du ihn auf der Karte misst. Die Missweisung berechnet die Anwendung für denselben Punkt. Mit {{t:flightPrep.sheet.title}} geht es zu [Wind und Kompasskurs](help:operations/course-calculation).

## Lufträume auf der Strecke {#airspaces}

Die Liste zeigt je Schenkel, welche Lufträume du berührst und auf welchen Kilometern. Dafür braucht jeder Schenkel eine {{t:flightPrep.sheet.altitude}} in der Kursberechnung.

- **{{t:flightPrep.check.relations.INSIDE}}:** Die Strecke führt durch den Luftraum.
- **{{t:flightPrep.check.relations.NEAR}}:** Du kommst näher als 2 km oder 300 m Höhe heran.
- **{{t:flightPrep.check.relations.UNKNOWN}}:** Die Flughöhe fehlt oder die Grenze lässt sich nicht sicher umrechnen.

Lufträume über und unter dir sowie Klasse E und Informationsgebiete blendest du über den Schalter ein.

> Die Prüfung rechnet mit gleichbleibender Höhe. Steigen, Gleiten und Umwege beim Kurbeln kennt sie nicht. Achte selbst auf Abstand.

## Speichern und teilen {#save}

Die Strecke auf dem Bildschirm bleibt auf deinem Gerät, bis du sie leerst. {{t:flightPrep.route.save}} legt sie bei deinem Konto ab, dann hast du sie auf jedem Gerät. Unter {{t:flightPrep.route.library}} öffnest und löschst du sie.

Private Strecken siehst nur du. Mit {{t:flightPrep.route.shared}} sehen sie alle Mitglieder. Ändern kannst nur du sie, andere öffnen eine Kopie. Endet deine Mitgliedschaft, bleiben geteilte Strecken im Verein.

## CUP und GPX {#files}

Unter {{t:flightPrep.route.files}} liest du Wendepunkte und Aufgaben aus einer CUP-Datei, z. B. aus SeeYou. Eine Aufgabe ersetzt die Strecke, einzelne Wendepunkte hängst du an. Umgekehrt speicherst du deine Strecke als CUP für Segelflugrechner oder als GPX für andere Geräte. Die Dateien verlassen dein Gerät nicht.
