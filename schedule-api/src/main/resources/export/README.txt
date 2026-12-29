Deutsch
=======

Diese Datei enthält die Daten deines Vereins zum Zeitpunkt des Exports.

info.json   Verein, Zeitpunkt, Anzahl der Einträge je Tabelle
data/       eine JSON-Datei je Tabelle, eine Liste mit einem Objekt je Eintrag
files/      Fotos, Handbücher der Geräte, Anträge von Veranstaltungen, Logo und Favicon; "file" in den Einträgen nennt die Datei

- Einträge verweisen über IDs aufeinander: "participant_id" meint die "id" in data/participant.json.
- Wer eine "user_id" (oder z. B. "created_by_id") ist, steht in data/tenant_membership.json.
- Zeitpunkte sind UTC ("2026-05-03T07:00:00Z"), Angaben ohne "Z" Ortszeit des Vereins,
  außer "alarm_timestamp" der Alarmanlage (UTC).
- Dateien mit "_aud" enthalten frühere Stände, "changed_at" nennt den Zeitpunkt der Änderung.

Nicht enthalten sind Zugangsdaten (Passwörter, PINs, Registrierungsschlüssel, API-Key,
Sicherheitsfrage), die vollständigen Nummern der Alarmschlüssel, Benachrichtigungen, die Bugliste,
die Strecken der Flugvorbereitung (sie gehören den Mitgliedern) und die von openAIP geladenen
Lufträume, Flugplätze und Meldepunkte.

Die Datei enthält personenbezogene Daten. Bewahre sie sicher auf und lösche sie, wenn du sie
nicht mehr brauchst.


English
=======

This file contains the data of your club at the time of the export.

info.json   club, time, number of entries per table
data/       one JSON file per table, a list with one object per entry
files/      photos, manuals of the equipment, motions of events, logo and favicon; "file" in the entries names the file

- Entries refer to each other by id: "participant_id" is the "id" in data/participant.json.
- Who a "user_id" (or e.g. "created_by_id") is, can be found in data/tenant_membership.json.
- Points in time are UTC ("2026-05-03T07:00:00Z"), times without "Z" local times of the club,
  except "alarm_timestamp" of the alarm system (UTC).
- Files with "_aud" contain former states, "changed_at" is the time of the change.

Not included are credentials (passwords, PINs, registration keys, API key, security question),
the complete numbers of the alarm keys, notifications, the bug list,
the routes of the flight preparation (they belong to the members) and the airspaces, airfields and
reporting points loaded from openAIP.

The file contains personal data. Keep it safe and delete it when you no longer need it.
