---
title: Thermikkarten
summary: Steigwert, Arbeitshöhe, Wolkenbasis, Bewölkung und Überentwicklung auf der Karte.
section: operations
order: 11
audience: member
modules: FLIGHT_PREPARATION
---
Die [Flugvorbereitung](help:operations/flight-preparation) schätzt die Thermik für heute und die nächsten drei Tage. Grundlage sind die Wettermodelle des Deutschen Wetterdienstes.

> Alle Werte sind Schätzungen und noch nicht mit echten Flügen verglichen. Sie ersetzen weder die Flugwetterberatung noch deinen Blick zum Himmel.

## Karte wählen {#map}

Wähle über der Karte unter {{t:flightPrep.thermals.map}}, was du sehen willst, und dann Tag und Stunde. Karten gibt es für jeden Tag von 5 bis 19 Uhr UTC.

![Karte mit Steigwerten, darüber Tag, Stunde und Farberklärung](flight-thermals-map.png)

- **{{t:flightPrep.thermals.layers.CLIMB}}:** geschätztes mittleres Steigen im Kreisflug. 1,0 m/s Eigensinken sind schon abgezogen.
- **{{t:flightPrep.thermals.layers.CEILING}}:** so hoch trägt die Thermik, höchstens bis zur Wolkenbasis.
- **{{t:flightPrep.thermals.layers.CLOUD_BASE}}:** Basis der Quellwolken, auch wo die Thermik darunter nicht zum Steigen reicht. **{{t:flightPrep.thermals.codes.BLUE}}** heißt: Es gibt Aufwinde, aber keine Wolken, die sie anzeigen.
- **{{t:flightPrep.thermals.layers.COVER}}:** alle Wolken, auch die ohne Thermik. Die Farbe zeigt den Steigwert, von Grau (kein Steigen) über helles Orange bis Dunkelbraun. Je kräftiger sie ist, desto dichter ist die Bewölkung.
- **{{t:flightPrep.thermals.layers.HINTS}}:** siehe [Hinweise](help:operations/flight-thermals#hints).

Wo keine Farbe liegt, gibt es nichts zu zeigen. Beim Steigwert heißt das: Die Thermik ist zu schwach. Bei der Bewölkung heißt es: Der Himmel ist fast frei, Blauthermik ist trotzdem möglich.

![Karte mit Wolken in den Farben des Steigwerts, grau ohne Thermik](flight-thermals-clouds.png)

## Thermik an einer Stelle {#place}

Tippe auf die Karte und dann auf {{t:flightPrep.weather.show}}. Unter dem Wetter stehen die Werte der gewählten Stunde und der Verlauf des Tages.

![Thermik an einer Stelle mit Steigwert, Arbeitshöhe, Wolkenbasis und Tagesverlauf](flight-thermals-place.png)

**{{t:flightPrep.thermals.condensation}}** ist die Gegenprobe zur Wolkenbasis: Temperatur minus Taupunkt, mal 125 m. Liegen beide weit auseinander, ist die Vorhersage unsicherer.

## Hinweise {#hints}

- **{{t:flightPrep.thermals.codes.SPREADING}}:** Quellwolken breiten sich aus und bedecken mehr als fünf Achtel des Himmels. Der Boden liegt im Schatten, die Thermik lässt nach.
- **{{t:flightPrep.thermals.codes.SHOWERS}}:** Niederschlag ist vorhergesagt, oder die Luft ist labil genug für Schauer.
- **{{t:flightPrep.thermals.codes.THUNDERSTORMS}}:** Die Luft ist sehr labil. Fehlt der Hinweis, sind Gewitter trotzdem nicht ausgeschlossen.

## Wie sicher ist das? {#limits}

Der Steigwert folgt aus der Wärme, die der Boden an die Luft abgibt, und aus der Höhe der durchmischten Schicht. Das Modell rechnet mit Mittelwerten über mehrere Quadratkilometer. Vieles sieht es nur grob oder gar nicht:

- **Boden:** Nach Regen erwärmt sich nasser Boden schlechter. Trockene Felder, Wald und Ortschaften heizen verschieden.
- **Wasser:** Kleine Seen und Flusstäler fehlen im Modell.
- **Gelände:** Aufwind am Hang und Talwind sind nicht enthalten.

{{t:flightPrep.thermals.uncertain}}: Die ersten zwei Tage kommen aus dem feinen ICON-D2, danach rechnet das gröbere ICON-EU. Seine Wolkenbasis entsteht anders und ist mit der vom ersten Tag nur bedingt vergleichbar. {{t:flightPrep.thermals.interpolated}}: Am letzten Tag rechnet das Modell nur alle drei Stunden, die Stunden dazwischen sind gemittelt.

## Quelle und Stand {#source}

Datenbasis ist der Deutsche Wetterdienst. Unser Server lädt die Modelldaten und rechnet sie in die Karten um. Unter jeder Anzeige stehen Modell und Modelllauf. Steht {{t:flightPrep.weather.outdated}} dabei, kam kein neuer Lauf an. Vergangene Stunden löscht der Server.
