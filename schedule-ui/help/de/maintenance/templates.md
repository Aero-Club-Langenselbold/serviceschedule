---
title: Aufgaben-Vorlagen
summary: Wiederkehrende Arbeiten einmal beschreiben und bei jedem Aufenthalt übernehmen.
section: maintenance
order: 8
audience: maintenance
modules: MAINTENANCE
---
## Vorlage anlegen {#create}

Tippe auf {{t:maintenance.templates.add}} und beschreibe die Arbeit wie eine [Aufgabe](help:maintenance/board#create): Titel, Beschreibung, für wen sie geeignet ist, geschätzte Dauer und Checkliste.

Unter {{t:maintenance.documents.title}} verlinkst du Anleitungen, zum Beispiel das Wartungshandbuch. Mit {{t:maintenance.documents.add}} kommen weitere dazu. Die Dokumente selbst werden nicht hochgeladen: Achte darauf, dass alle, die daran arbeiten, sie öffnen dürfen.

Jede Vorlage gilt für eine Geräteart ({{t:maintenance.templates.category}}): Flugzeug, Fahrzeug oder sonstiges Gerät. Soll sie nur für bestimmte Muster gelten, wähle sie aus. Ohne Auswahl gilt sie für alle Muster dieser Art.

Unter {{t:maintenance.taskCategories.field}} ordnest du die Vorlage einem [Aufgabenbereich](help:maintenance/templates#categories) wie Rumpf oder Tragflächen zu. Aufgaben aus der Vorlage bekommen sie mit.

## Vorlagen verwenden {#use}

Auf dem Board eines Aufenthalts legst du mit {{t:maintenance.board.importTemplates}} Aufgaben daraus an. Die Vorlagen sind dort nach Aufgabenbereichen gruppiert: Ein Haken beim Bereich wählt [alle Vorlagen des Bereichs](help:maintenance/board#templates) auf einmal.

Änderst oder löschst du eine Vorlage, bleiben schon angelegte Aufgaben, wie sie sind. Nur die verlinkten Dokumente gelten immer aktuell: Änderst du sie in der Vorlage, siehst du das sofort in allen Aufgaben daraus.

## Reihenfolge {#order}

Bauen Arbeiten aufeinander auf, wähle in der späteren Vorlage unter {{t:maintenance.task.prerequisites}} die Vorlagen, die vorher dran sind. Zur Wahl stehen die Vorlagen derselben Geräteart, ohne die, die selbst auf diese warten. Vor dem Titel steht der Aufgabenbereich. Legst du daraus Aufgaben an, [warten sie aufeinander](help:maintenance/board#order).

- Fehlt eine Arbeit dazwischen auf dem Board, gilt die Reihenfolge der übrigen trotzdem.
- Kommt eine frühere Arbeit erst später auf das Board, warten nur Aufgaben auf sie, die noch offen sind.
- Änderst du die Reihenfolge in der Vorlage, behalten schon angelegte Aufgaben ihre.

## Aufgabenbereiche {#categories}

Aufgabenbereiche ordnen Aufgaben und Vorlagen nach dem Teil, an dem gearbeitet wird, zum Beispiel Rumpf, Tragflächen oder Anhänger. Sie sind etwas anderes als die Geräteart, für die eine Vorlage gilt. Sie sind freiwillig: Eine Aufgabe oder Vorlage kann einen Aufgabenbereich haben, muss aber nicht.

![Vorlagen nach Aufgabenbereichen gruppiert](templates.png)

Oben auf dieser Seite stehen unter {{t:maintenance.taskCategories.title}} alle Aufgabenbereiche mit der Zahl ihrer Vorlagen, darunter die Vorlagen nach Bereichen gruppiert, die ohne Bereich zuletzt. Mit dem Plus neben einem Bereich legst du eine Vorlage gleich in diesem Bereich an.

Jeder Aufgabenbereich hat eine Farbe, in der seine Aufgaben auf dem Board erscheinen. Ein neuer Bereich bekommt die Farbe, die noch am wenigsten vergeben ist.

Mit {{t:maintenance.taskCategories.edit}} legst du Aufgabenbereiche an, wählst über das Farbfeld vor dem Namen eine andere Farbe, benennst sie um und bringst sie mit den Pfeilen in die Reihenfolge, in der sie überall erscheinen. Daneben steht, wie viele Aufgaben und Vorlagen sie verwenden. Solange es keinen Aufgabenbereich gibt, kannst du gleich den ersten anlegen. Löschst du einen Bereich, bleiben diese Aufgaben und Vorlagen erhalten, nur ohne Aufgabenbereich.
