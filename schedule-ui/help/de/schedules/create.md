---
title: Dienstplan anlegen
summary: Vom leeren Plan zu festen Terminen, für die sich die Mitglieder eintragen.
section: schedules
order: 5
audience: schedule
modules: SCHEDULE
---
> Die Knöpfe zum Verwalten sehen Administratoren und Mitglieder mit dem Recht {{t:users.permissionNames.PERMISSION_SCHEDULE_MANAGE}}.

## Ablauf {#steps}

1. Plan anlegen
2. Termine festlegen, danach ist der Plan offen
3. Die Mitglieder tragen ihre Verfügbarkeiten ein
4. [Verfügbarkeiten prüfen](help:schedules/matrix)
5. [Plan generieren](help:schedules/generate), damit wird er veröffentlicht

## Plan anlegen {#create}

Tippe auf {{t:nav.plan.add}} und gib Name, Beschreibung und Zeitraum an. Der erste und der letzte Tag gehören dazu. Der Zeitraum lässt sich später nicht mehr ändern.

## Termine festlegen {#details}

![Termine eines Plans](plan-details.png)

{{t:plan.actionLabels.details}} öffnet die Termine. Für einen neuen Plan sind alle Samstage, Sonntage und Feiertage des Zeitraums vorgeschlagen, Anzahl und Uhrzeiten kommen aus den [Einstellungen der Dienste](help:schedules/services#settings).

- Passe je Tag und Dienst Anzahl und Uhrzeiten an. Die Anzahl 0 heißt: Dieser Dienst findet an dem Tag nicht statt.
- Mit {{t:plan.addDate}} nimmst du einen weiteren Tag auf, der Papierkorb entfernt einen.
- Ein {{t:plan.dayComment.label}} (z. B. ein Vereinsfest) erscheint im fertigen Plan und im PDF, der Tag wird hervorgehoben.

Tippe auf {{t:plan.save}}. Ab jetzt können sich die Mitglieder eintragen. Nach der Veröffentlichung lassen sich die Termine nicht mehr ändern, Kommentare schon.
