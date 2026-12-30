---
title: Flugvorbereitung einrichten
summary: API-Key für Lufträume hinterlegen, Adressen der Schnittstellen ändern und prüfen.
section: operations
order: 13
audience: flightPreparation
modules: FLIGHT_PREPARATION
---
Flugvorbereitungs-Admins legen unter {{t:nav.settings}} im Reiter {{t:settings.tabs.flightPreparation}} fest, woher Karten und Daten kommen. Das Recht {{t:users.permissionNames.PERMISSION_FLIGHT_PREPARATION_MANAGE}} [vergeben Administratoren](help:members/users#permissions).

![Einstellungen der Luftfahrtdaten mit Adresse, Key und Stand](settings-flight-preparation.png)

## Lufträume von openAIP {#openaip}

Ohne API-Key bleibt die Karte leer. So richtest du ihn ein:

1. Lege auf openaip.net ein kostenloses Konto an und erzeuge dort einen API-Key.
2. Trage ihn unter {{t:settings.sections.aviationData}} ein und speichere. Das erste Laden beginnt sofort und dauert einige Minuten.
3. Prüfe {{t:flightPrep.settings.dataLoaded}}. Danach lädt der Server jede Nacht neu.

Mit {{t:flightPrep.settings.loadNow}} holst du die Daten außer der Reihe. Schlägt das Laden fehl, bleiben die bisherigen Daten erhalten, und hier steht der Grund.

> Die Daten von openAIP dürfen nur nicht kommerziell genutzt werden (CC BY-NC 4.0). Beachte die Bedingungen des Anbieters.

Unter {{t:flightPrep.settings.kinds.AIP_LINK.name}} steht die Adresse, zu der der Link über der Karte führt.

## Flugzeuge {#aircraft}

Unter {{t:settings.sections.aircraft}} pflegst du die Flugzeuge, die Mitglieder in der [Kursberechnung](help:operations/course-calculation) auswählen. Trage Leistungsdaten aus dem Flughandbuch und die Deviationstabelle ein. Mit {{t:flightPrep.aircraft.takeOver}} übernimmst du Muster und Kennzeichen vorhandener Flugzeuge.

![Formular mit Leistungsdaten und Deviationstabelle](settings-flight-aircraft.png)

Die Deviation ist der missweisende Steuerkurs minus Kompasskurs. Steht auf dem Schild am Kompass „für 090° steuere 088°“, trage bei 090° also +2 ein. {{t:flightPrep.aircraft.everyThirty}} legt die üblichen zwölf Zeilen an. Zeilen ohne Wert werden nicht gespeichert, dazwischen wird gemittelt.

> Prüfe die Tabelle nach jeder Kompensierung. Gespeicherte Strecken behalten die Werte, mit denen sie geplant wurden.

## Wetter {#weather}

Das [Wetter](help:operations/flight-weather) läuft ohne Key und ohne weitere Einrichtung.

- **{{t:flightPrep.settings.kinds.OPEN_METEO.name}}:** Wind und Vorhersage. Ausgeschaltet verschwinden Windfahnen und Vorhersage, und den Wind tragen die Mitglieder selbst ein.
- **{{t:flightPrep.settings.kinds.AVIATION_WEATHER.name}}:** METAR und TAF.
- **{{t:flightPrep.settings.kinds.DWD.name}}:** die Modelle für die [Thermikkarten](help:operations/flight-thermals). Der Server sieht alle zehn Minuten nach neuen Daten. Die ersten Karten erscheinen einige Minuten, nachdem das Modul eingeschaltet ist. Ausgeschaltet verschwinden sie.

> Open-Meteo ist nur ohne Gewinnabsicht kostenlos und auf 10.000 Abfragen am Tag begrenzt. Der Server hält sich daran. Mit einem bezahlten Zugang trägst du dessen Adresse und Key ein.

## Karten {#maps}

{{t:flightPrep.settings.kinds.BASE_MAP.name}} und {{t:flightPrep.settings.kinds.TERRAIN.name}} laden die Browser der Mitglieder direkt beim Anbieter. Trägst du einen anderen ein, nennt ihn die Datenschutzseite von selbst, und jedes Mitglied muss neu zustimmen. Schaltest du beide aus, geht nichts an fremde Server, und die Lufträume liegen auf einer leeren Fläche.

## Adressen und Keys {#addresses}

Die Vorgaben passen in der Regel. Eine andere Adresse brauchst du nur für einen Spiegel oder einen eigenen Server, der genauso antwortet.

- Erlaubt sind nur öffentliche Adressen mit https.
- {{t:flightPrep.settings.check}} testet die gespeicherte Adresse. Speichere also zuerst.
- {{t:flightPrep.settings.reset}} stellt die ursprüngliche Adresse wieder her. Ein Key, der zur anderen Adresse gehörte, wird dabei entfernt.
- Ein Key wird verschlüsselt gespeichert und nie wieder angezeigt. Änderst du die Adresse, musst du ihn neu eingeben.
