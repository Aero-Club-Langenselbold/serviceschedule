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

Jede Vorlage gilt für eine Art von Gerät ({{t:maintenance.templates.category}}). Soll sie nur für bestimmte Muster gelten, wähle sie aus. Ohne Auswahl gilt sie für alle Muster dieser Art.

Unter {{t:maintenance.taskCategories.field}} ordnest du die Vorlage einer [Aufgabenkategorie](help:maintenance/templates#categories) zu. Aufgaben aus der Vorlage bekommen sie mit.

## Vorlagen verwenden {#use}

Auf dem Board eines Aufenthalts legst du mit {{t:maintenance.board.importTemplates}} Aufgaben daraus an. Die Vorlagen sind dort nach Aufgabenkategorien gruppiert: Ein Haken bei der Kategorie wählt [alle Vorlagen der Kategorie](help:maintenance/board#templates) auf einmal.

Änderst oder löschst du eine Vorlage, bleiben schon angelegte Aufgaben, wie sie sind. Nur die verlinkten Dokumente gelten immer aktuell: Änderst du sie in der Vorlage, siehst du das sofort in allen Aufgaben daraus.

## Aufgabenkategorien {#categories}

Kategorien ordnen Aufgaben und Vorlagen nach Bereichen, zum Beispiel Rumpf, Tragflächen oder Anhänger. Sie sind freiwillig: Eine Aufgabe oder Vorlage kann eine Kategorie haben, muss aber nicht.

![Vorlagen nach Aufgabenkategorien gruppiert](templates.png)

Oben auf dieser Seite stehen unter {{t:maintenance.taskCategories.title}} alle Kategorien mit der Zahl ihrer Vorlagen, darunter die Vorlagen nach Kategorien gruppiert, die ohne Kategorie zuletzt. Mit dem Plus neben einer Kategorie legst du eine Vorlage gleich in dieser Kategorie an.

Jede Kategorie hat eine Farbe, in der ihre Aufgaben auf dem Board erscheinen. Eine neue Kategorie bekommt die Farbe, die noch am wenigsten vergeben ist.

Mit {{t:maintenance.taskCategories.edit}} legst du Kategorien an, wählst über das Farbfeld vor dem Namen eine andere Farbe, benennst sie um und bringst sie mit den Pfeilen in die Reihenfolge, in der sie überall erscheinen. Daneben steht, wie viele Aufgaben und Vorlagen sie verwenden. Solange es keine Kategorie gibt, kannst du gleich die erste anlegen. Löschst du eine Kategorie, bleiben diese Aufgaben und Vorlagen erhalten, nur ohne Kategorie.
