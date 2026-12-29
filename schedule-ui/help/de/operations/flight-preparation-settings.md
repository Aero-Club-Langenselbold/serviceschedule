---
title: Flugvorbereitung einrichten
summary: API-Key für Lufträume hinterlegen, Adressen der Schnittstellen ändern und prüfen.
section: operations
order: 9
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

## Wetter {#weather}

Diese Schnittstellen sind für spätere Ausbaustufen vorbereitet. Du kannst sie prüfen, mehr wird noch nicht abgerufen.

## Karten {#maps}

{{t:flightPrep.settings.kinds.BASE_MAP.name}} und {{t:flightPrep.settings.kinds.TERRAIN.name}} laden die Browser der Mitglieder direkt beim Anbieter. Trägst du einen anderen ein, nennt ihn die Datenschutzseite von selbst, und jedes Mitglied muss neu zustimmen. Schaltest du beide aus, geht nichts an fremde Server, und die Lufträume liegen auf einer leeren Fläche.

## Adressen und Keys {#addresses}

Die Vorgaben passen in der Regel. Eine andere Adresse brauchst du nur für einen Spiegel oder einen eigenen Server, der genauso antwortet.

- Erlaubt sind nur öffentliche Adressen mit https.
- {{t:flightPrep.settings.check}} testet die gespeicherte Adresse. Speichere also zuerst.
- {{t:flightPrep.settings.reset}} stellt die ursprüngliche Adresse wieder her. Ein Key, der zur anderen Adresse gehörte, wird dabei entfernt.
- Ein Key wird verschlüsselt gespeichert und nie wieder angezeigt. Änderst du die Adresse, musst du ihn neu eingeben.
