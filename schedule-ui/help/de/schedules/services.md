---
title: Dienste einrichten
summary: Welche Dienste es gibt, wann sie gebraucht werden und wie viele Personen nötig sind.
section: schedules
order: 4
audience: schedule
modules: SCHEDULE, WINCH
---
![Dienste mit ihren Zeiträumen](services.png)

## Dienst anlegen {#create}

Öffne {{t:nav.service.list}} und tippe auf {{t:nav.service.add}}.

- {{t:service.minimumAge}}: Ab diesem Alter wird ein Mitglied auch allein eingeteilt. Jüngere kommen nur an Terminen mit mindestens zwei Personen dran, höchstens eine je Termin und zusammen mit jemandem ab diesem Alter.
- {{t:service.addAtImport}}: Mitglieder aus dem [Import](help:members/import) bekommen den Dienst von selbst, wenn ihr Status in den Dienstplan gehört.

## Einstellungen {#settings}

Ein Dienst hat eine oder mehrere Einstellungen. Jede sagt:

- in welchem Zeitraum des Jahres sie gilt (beide Tage zählen mit, sie wiederholt sich jedes Jahr)
- an welchen Tagen: Samstage, Sonntage, Feiertage
- von wann bis wann und mit wie vielen Personen

Aus den Einstellungen schlägt ein neuer Dienstplan seine Termine vor. So gibst du zum Beispiel für Sommer und Winter verschiedene Zeiten an. Liegt das Ende vor dem Anfang, läuft der Zeitraum über den Jahreswechsel.

> Überschneiden sich zwei Einstellungen eines Dienstes, warnt die Liste. Für einen Tag gilt nur eine davon.

Welche Feiertage zählen, hängt vom Bundesland in den [Einstellungen](help:settings/schedule) ab.
