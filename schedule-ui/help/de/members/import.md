---
title: Mitglieder importieren
summary: Die Mitgliederliste aus einer CSV-Datei oder aus Vereinsflieger übernehmen.
section: members
order: 2
audience: members
---
## Quelle wählen {#source}

- **{{t:participants.vf.csvTitle}}:** Wähle die Datei und tippe auf {{t:participants.import}}.
- **{{t:participants.vf.title}}:** Gibt es nur, wenn ein API-Key hinterlegt ist. {{t:participants.vf.submitSession}} nutzt deine laufende Anmeldung. Das Vereinsflieger-Konto braucht dort das Recht, Mitgliederdaten zu bearbeiten. Hat deines es nicht, nimm {{t:participants.vf.useCredentials}}.

Noch ist nichts gespeichert: Du siehst zuerst einen Vergleich.

## Vergleich prüfen {#compare}

Die Mitglieder werden über die E-Mail-Adresse zugeordnet. Die Liste zeigt neue, geänderte und im Import fehlende Mitglieder. Bei Änderungen steht der alte Wert durchgestrichen neben dem neuen.

Aus Vereinsflieger werden Funktionen dem Dienst mit gleichem Namen zugeordnet. Die Zuordnung steht über der Liste. Dienste bekommen nur Mitglieder, deren [Status](help:settings/schedule#statuses) in den Dienstplan gehört.

Aus Vereinsflieger kommen auch {{t:participants.mobileNumber}} und {{t:participants.phoneNumber}}, die private Nummer vor der geschäftlichen. Fehlt eine Nummer dort, bleibt die gespeicherte stehen. Die CSV-Datei enthält keine Nummern.

## Übernehmen {#accept}

Übernimm einzelne Zeilen oder mit {{t:participants.acceptAll.title}} alle neuen und geänderten auf einmal.

Jedes übernommene Mitglied wird auch [Benutzer](help:members/users), falls es noch keiner ist. Mitglieder ohne Änderungen, denen nur der Benutzer fehlt, sind bei {{t:participants.acceptAll.title}} dabei. Niemand bekommt dadurch eine Nachricht oder besondere Rechte.

> Beim Übernehmen werden die Dienste eines Mitglieds durch die des Imports ersetzt, auch wenn du sie von Hand geändert hattest. Die Anzahl je Dienst bleibt bei Diensten erhalten, die das Mitglied schon hatte.

Mitglieder, die im Import fehlen, werden nie gemeinsam gelöscht. Entferne sie bei Bedarf einzeln.

## Nicht importierte Mitglieder {#skipped}

Ohne E-Mail-Adresse oder Geburtsdatum lässt sich niemand importieren. Ausgetretene Mitglieder werden übersprungen. Du kannst sie aber in der Liste der nicht importierten auswählen und trotzdem übernehmen.
