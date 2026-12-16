---
title: Dienstplan-Administration
summary: Feiertage, Mindestzahlen und was ein Mitgliedsstatus für den Dienstplan bedeutet.
section: settings
order: 3
audience: schedule
modules: SCHEDULE
---
![Einstellungen für die Dienstpläne](settings-schedule.png)

## Feiertage {#holidays}

Wähle unter {{t:settings.sections.plans}} Land und Bundesland. Danach richten sich die Feiertage, an denen neue Dienstpläne [Dienste](help:schedules/services#settings) vorschlagen.

## Werte für die Pläne {#values}

- {{t:settings.keys.min_participation_count}}: So viele Tage muss jedes Mitglied mindestens zusagen, sonst kann es seine Verfügbarkeiten nicht speichern. 0 schaltet die Regel ab.
- {{t:settings.keys.default_min_assignments}} und {{t:settings.keys.default_max_assignments}}: Mit diesen Werten startet ein Dienst, den ein Mitglied neu bekommt. Für bestehende Mitglieder ändert sich nichts, dafür gibt es die [Mitgliederliste](help:members/list#ranges).

## Mitgliedsstatus {#statuses}

Je Status, wie ihn auch Vereinsflieger kennt, legst du fest:

- {{t:settings.memberStatuses.addToSchedule}}: Mitglieder mit diesem Status bekommen beim [Import](help:members/import) ihre Dienste.
- {{t:settings.memberStatuses.defaultAvailable}}: So werden Termine gewertet, die ein Mitglied nicht beantwortet. Ist es aus, gilt das Mitglied als nicht verfügbar.

Status, die nur bei Mitgliedern vorkommen, aber hier noch nicht eingestellt sind, erscheinen mit einem Hinweis. Bis du sie einstellst, bekommen ihre Mitglieder beim Import keine Dienste.
