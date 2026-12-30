---
title: Kursberechnung
summary: Winddreieck, Kompasskurs und Flugzeit für jeden Schenkel berechnen.
section: operations
order: 12
audience: member
modules: FLIGHT_PREPARATION
---
Die Kursberechnung rechnet für jeden Schenkel aus, welchen Kurs du am Kompass steuerst und wie lange du fliegst. Du findest sie in der [Flugvorbereitung](help:operations/flight-preparation). Die Karte brauchst du dafür nicht.

![Ein Schenkel mit Eingaben, Ergebnis und Winddreieck](course-calculation.png)

## Schenkel ausfüllen {#leg}

1. Wähle ein Flugzeug aus der Liste oder {{t:flightPrep.aircraft.other}} und trage die Werte selbst ein. Sind Werte mit Wasserballast hinterlegt, schaltest du sie darunter ein.
2. Trage {{t:flightPrep.sheet.windFrom}}, {{t:flightPrep.sheet.windSpeed}} in Knoten und {{t:flightPrep.sheet.tas}} in km/h ein.
3. Kurs, Entfernung und Missweisung kommen von der Karte, wenn du dort [Wegpunkte gesetzt](help:operations/flight-planning) hast. Sonst gibst du sie ein. Ein eingegebener Wert geht immer vor, ein geleertes Feld nimmt wieder den berechneten.

{{t:flightPrep.sheet.applyToAll}} kopiert Höhe, Wind, Geschwindigkeiten und QNH auf die anderen Schenkel.

Wählst du unter {{t:flightPrep.routeWeather.title}} einen Abflug, füllt die [Vorhersage](help:operations/flight-weather#route) den Wind aus. Unter den Feldern steht, aus welchem Modell und Modelllauf er kommt. Sonst trägst du ihn von Hand ein.

> Vergleiche den Wind mit der Wetterberatung für deine Flughöhe.

## So wird gerechnet {#formula}

- **{{t:flightPrep.sheet.correction}}:** so weit hältst du gegen den Wind vor. Plus heißt nach rechts, minus nach links.
- **{{t:flightPrep.sheet.heading}}:** Kurs plus Luvwinkel.
- **{{t:flightPrep.sheet.magneticHeading}}:** davon die Missweisung abgezogen, Ost ist plus.
- **{{t:flightPrep.sheet.compassHeading}}:** davon die Deviation abgezogen. Das ist der Kurs, den du am Kompass ablesen musst.
- **{{t:flightPrep.sheet.reverseHeading}}:** der Kurs zurück beim gleichen Wind.

Ohne Deviation gibt es keinen Kompasskurs. Hat das Flugzeug keine Tabelle, trage den Wert vom Schild am Kompass ein. {{t:flightPrep.sheet.impossible}} heißt: Der Wind ist zu stark für die Eigengeschwindigkeit.

Alle Werte werden genau gerechnet und erst in der Anzeige gerundet.

## Winddreieck {#triangle}

Oben ist geografisch Nord. Der Steuerkurs trägt einen Pfeil, der Kurs über Grund zwei, der Wind drei. Der Maßstab steht darunter.

## Zeitplan und Drucken {#print}

Mit einem Abflug zeigt der [Zeitplan](help:operations/flight-briefing#schedule) darunter die Ankunft an jedem Wegpunkt. {{t:flightPrep.print.title}} druckt das Formblatt mit Karte, Wetter und Winddreiecken oder [speichert es als PDF](help:operations/flight-briefing#print).

## Einheiten umrechnen {#units}

Unten rechnest du Knoten, Meilen, Fuß und Steigraten um. Daneben steht die Faustregel fürs Kopfrechnen, gerechnet wird genau.
