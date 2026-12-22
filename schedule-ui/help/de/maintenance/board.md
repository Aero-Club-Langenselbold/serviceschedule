---
title: Board und Aufgaben
summary: Arbeiten eines Werkstattaufenthalts übernehmen, abhaken und abzeichnen.
section: maintenance
order: 2
audience: member
modules: MAINTENANCE
---
![Das Board eines Werkstattaufenthalts](board.png)

## Board wählen {#visit}

Jeder Werkstattaufenthalt hat sein eigenes Board. Oben wählst du den Aufenthalt. {{t:maintenance.board.unscheduled}} sammelt Arbeiten, die nebenbei anfallen. Die Spalten zeigen, ob eine Aufgabe offen, in Arbeit oder erledigt ist.

Haben Aufgaben einen [Aufgabenbereich](help:maintenance/templates#categories), erscheint die ganze Karte in der Farbe des Bereichs: heller Hintergrund, kräftiger Streifen links und der Bereich als Abzeichen. So erkennst du auf einen Blick, was zusammengehört. Mit {{t:maintenance.taskCategories.field}} oben zeigst du nur die Aufgaben eines Bereichs oder die {{t:maintenance.taskCategories.without}}.

## Aufgabe bearbeiten {#work}

Tippe auf eine Karte, um sie zu öffnen.

1. {{t:maintenance.task.start}} zeigt den anderen, dass du daran arbeitest. Der erste Haken in der Checkliste tut dasselbe.
2. Hake die Schritte ab. Mit dem letzten gilt die Aufgabe als erledigt.
3. Hat eine Aufgabe keine Checkliste, tippe auf {{t:maintenance.task.finish}}. Bei einer Checkliste hakt dieser Knopf alle übrigen Schritte mit ab.
4. Schreibe Auffälligkeiten unter {{t:maintenance.task.notes}} auf.

Unter {{t:maintenance.documents.title}} findest du verlinkte Anleitungen. Sie öffnen sich in einem neuen Tab.

Am Computer kannst du Karten auch in eine andere Spalte ziehen. Unter {{t:maintenance.task.history}} steht, wer wann was gemacht hat.

## Verbrauchtes Material {#material}

Trage unter {{t:maintenance.material.title}} ein, was du aus dem Inventar genommen hast. Stückzahlen werden abgebucht, Füllstände nur vermerkt. Hast du dich vertan, ändere die Menge oder entferne die Zeile, dann wird zurückgebucht.

## Abzeichnen {#sign}

Wartungs-Admins prüfen erledigte Aufgaben und bestätigen sie mit {{t:maintenance.task.sign}}. Danach ist die Aufgabe gesperrt, bis die Abzeichnung zurückgenommen wird.

## Aufgabe anlegen {#create}

Wartungs-Admins legen Aufgaben auf dem gewählten Board an. In der Checkliste steht ein Schritt pro Zeile. Unter {{t:maintenance.documents.title}} verlinkst du Anleitungen, zusätzlich zu denen der Vorlage. {{t:maintenance.task.defect}} verknüpft die Aufgabe mit einem Mangel desselben Flugzeugs oder Geräts. Unter {{t:maintenance.taskCategories.field}} ordnest du sie einem Aufgabenbereich zu, wenn du möchtest. {{t:maintenance.task.duplicate}} legt eine Kopie ohne Haken, Notizen und Material an, mit demselben Aufgabenbereich.

## Aus Vorlagen anlegen {#templates}

{{t:maintenance.board.importTemplates}} zeigt alle [Vorlagen](help:maintenance/templates), die zum Flugzeug oder Gerät passen. Wähle die Arbeiten, die bei diesem Aufenthalt anfallen. Vorlagen, die schon auf dem Board sind, werden nicht doppelt angelegt.

Die Vorlagen sind nach Aufgabenbereich gruppiert. Der Haken bei einem Bereich wählt alle ihre Vorlagen auf einmal, so bekommt das Flugzeug oder Gerät zum Beispiel alle Arbeiten am Rumpf. Einzelne Vorlagen kannst du danach wieder abwählen. Die neuen Aufgaben übernehmen den Aufgabenbereich ihrer Vorlage.
