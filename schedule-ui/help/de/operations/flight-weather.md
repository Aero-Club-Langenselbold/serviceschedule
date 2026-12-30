---
title: Wetter für den Flug
summary: Windfahnen und Vorhersage auf der Karte, METAR und TAF, Wind für die Kursberechnung.
section: operations
order: 10
audience: member
modules: FLIGHT_PREPARATION
---
Die [Flugvorbereitung](help:operations/flight-preparation) zeigt Wind, Temperatur und Wolken für heute und die nächsten drei Tage, dazu METAR und TAF der Flughäfen in der Nähe.

> Die Vorhersage ist nur eine Planungshilfe und ersetzt nicht die Flugwetterberatung des Deutschen Wetterdienstes.

## Zeit und Windfahnen {#map}

Über der Karte wählst du Tag und Stunde. Schalte {{t:flightPrep.weather.barbs}} ein und wähle die Höhe: Boden, 1000, 1500, 2000 oder 3000 m MSL.

![Karte mit Windfahnen, darüber Tag, Stunde, Höhe und Modell](flight-weather-map.png)

Der Schaft zeigt dahin, wo der Wind herkommt. Ein kurzer Strich steht für 5 Knoten, ein langer für 10, ein Dreieck für 50. Ein Kreis heißt fast kein Wind. Wo das Gelände höher liegt als die gewählte Höhe, fehlt die Fahne.

## Wetter an einer Stelle {#place}

Tippe auf die Karte und dann auf {{t:flightPrep.weather.show}}. Unter der Karte erscheint die Vorhersage für diese Stelle zur gewählten Stunde.

![Vorhersage für eine Stelle mit Temperaturprofil, Tagesverlauf und METAR](flight-weather-place.png)

- **{{t:flightPrep.weather.cloudBase}}:** Temperatur minus Taupunkt, mal 125 m, über Grund. Bei 16 °C und 8 °C sind das 1000 m. Die Regel gilt nur, wenn Quellwolken entstehen.
- **{{t:flightPrep.weather.profile}}:** Temperatur und Taupunkt mit dem Wind in jeder Höhe. Wo sich die Linien nähern, ist die Luft feucht.
- **{{t:flightPrep.weather.airports}}:** Meldungen im Umkreis von 120 km im Wortlaut. METAR älter als 90 Minuten sind als veraltet markiert.
- **{{t:flightPrep.thermals.title}}:** siehe [Thermikkarten](help:operations/flight-thermals#place).

## Wind für deine Strecke {#route}

Bei deiner [Strecke](help:operations/flight-planning) und in der [Kursberechnung](help:operations/course-calculation) wählst du unter {{t:flightPrep.routeWeather.title}} Tag und Uhrzeit des Abflugs. Jeder Schenkel mit Flughöhe bekommt dann den mittleren Wind in dieser Höhe zu der Zeit, zu der du ihn etwa fliegst. Für Flüge in den nächsten zwei Stunden kommt das QNH aus dem nächsten METAR.

Die Werte stehen grau in den Feldern. **Was du selbst einträgst, geht vor.** Richtung und Stärke gehören zusammen: Trägst du eines ein, brauchst du auch das andere. Leerst du beide Felder, gilt wieder die Vorhersage. Mit der Strecke werden nur deine eigenen Eingaben gespeichert. Wann du ankommst, zeigt der [Zeitplan](help:operations/flight-briefing#schedule).

## Quelle und Stand {#source}

Unter jeder Anzeige steht, aus welchem Modell und welchem Modelllauf sie kommt und wann sie geladen wurde. Der Deutsche Wetterdienst rechnet beide alle drei Stunden neu.

- **ICON-D2:** feines Raster für Deutschland und die Nachbarn, reicht zwei Tage.
- **ICON-EU:** gröber, reicht bis zum letzten Tag, am Ende nur alle drei Stunden.

{{t:flightPrep.weather.auto}} nimmt ICON-D2, solange es reicht. Steht {{t:flightPrep.weather.outdated}} dabei, kam kein neuer Lauf an.

Fehlt etwas, sagt die Seite warum. Sind gerade zu viele Abfragen unterwegs, versuche es später noch einmal.
