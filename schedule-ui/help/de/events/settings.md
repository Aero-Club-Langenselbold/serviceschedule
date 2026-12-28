---
title: Einstellungen der Veranstaltungen
summary: Wer abstimmen darf, wie lange Veranstaltungen bleiben und wo eure Datenschutzhinweise stehen.
section: events
order: 7
audience: events
modules: EVENTS
---
Du findest sie unter [{{t:nav.settings}}](/settings), Reiter {{t:settings.tabs.events}}. {{t:common.save}} speichert Stimmrecht und Datenschutz zusammen, die Typen der Aktivitäten haben einen eigenen Knopf.

## Stimmrecht {#voting}

![Die Einstellungen der Veranstaltungen](settings-events.png)

> Wer abstimmen darf, entscheidet eure Satzung. Die Einstellungen bilden sie nur ab.

- {{t:settings.events.statuses}}: Am Anfang ist kein Status gewählt, also darf niemand abstimmen.
- {{t:settings.events.waiting}}: Es zählt das Datum in der [Mitgliederliste](help:members/list). Fehlt es, darf das Mitglied nicht abstimmen. Die Namen stehen nach dem Speichern darunter.
- {{t:settings.events.youth}}: Wer am Tag der Veranstaltung jünger ist als angegeben, hat keine eigene Stimme. Wahlweise haben alle Jugendlichen zusammen eine, unabhängig von ihrem Status. Wer sie abgibt, legst du [bei jeder Veranstaltung](help:events/manage#youth) fest.

## Typen von Aktivitäten {#types}

Unter {{t:settings.sections.eventTypes}} legst du fest, welche Typen zur Wahl stehen, zum Beispiel Fliegerlager oder Fest. Der Typ steht an der [Aktivität](help:events/activities), und [Vorlagen](help:events/templates) lassen sich auf Typen beschränken.

Löschst du einen Typ, haben seine Aktivitäten keinen mehr. Vorlagen, die nur für ihn galten, passen dann zu jeder Aktivität.

## Aufbewahrung und Datenschutz {#data}

- {{t:settings.events.retention}}: Voreingestellt sind 90 Tage. Danach wird eine beendete Veranstaltung nachts mit allen Ergebnissen gelöscht, aber erst, wenn ihr [Protokoll](help:events/manage#protocol) heruntergeladen ist oder ihr darauf verzichtet habt. Bewahre das unterschriebene Protokoll außerhalb der Anwendung auf.
- {{t:settings.events.activityRetention}}: Aktivitäten bleiben, bis du hier eine Frist einschaltest. Sie beginnt mit dem Ende oder der letzten Änderung. Die [Glocke](help:start/notifications) erinnert 14 Tage vorher.
- {{t:settings.events.privacy}}: Trage die Adresse der Seite ein, auf der euer Verein erklärt, was mit den Daten der Teilnehmer geschieht.
