---
title: Plan generieren, bearbeiten und exportieren
summary: Die Einteilung berechnen lassen, Lücken füllen und den Plan weitergeben.
section: schedules
order: 7
audience: schedule
modules: SCHEDULE
---
## Generieren {#generate}

{{t:plan.actionLabels.generate}} teilt die Mitglieder ein und veröffentlicht den Plan sofort. Dabei gilt:

- Eingeteilt wird nur, wer an dem Tag kann oder es sich wünscht, und höchstens für einen Dienst am Tag.
- Wünsche gehen vor.
- Niemand bekommt mehr Dienste einer Art als seine [Höchstzahl](help:members/list#ranges). Die Mindestzahlen werden so weit wie möglich erreicht.
- Die Dienste werden gleichmäßig verteilt. Bei Gleichstand ist dran, wer in früheren Plänen weniger hatte.
- Zwischen zwei Diensten eines Mitglieds liegt möglichst eine Woche.
- Das [Mindestalter](help:schedules/services#create) des Dienstes wird eingehalten.

> Wer noch einmal generiert, ersetzt alle Einträge, auch die von Hand geänderten. Bei einem veröffentlichten Plan sehen die Mitglieder danach eine neue Einteilung.

## Nicht besetzte Dienste {#unfilled}

Fehlt Personal, zeigt ein Fenster nach dem Generieren, welche Dienste nicht voll besetzt sind. Notiere sie oder öffne gleich den Plan mit {{t:plan.unfilled.edit}} und trage jemanden von Hand ein.

## Von Hand ändern {#edit}

{{t:plan.actionLabels.final}} öffnet die Einteilung. Dienstplan-Admins können dort je Dienst Mitglieder tauschen, hinzufügen und entfernen und jeden Tag kommentieren. Jede Änderung wird einzeln gespeichert und ist sofort für alle sichtbar.

## Plan schließen {#close}

Stimmt die Einteilung, kannst du einen veröffentlichten Plan mit {{t:plan.actionLabels.close}} abschließen. Danach lässt er sich nicht mehr neu generieren, von Hand ändern, kommentieren oder löschen, auch nicht von Dienstplan-Admins. Ebenso bleiben die Verfügbarkeiten, wie sie sind. Ansehen, herunterladen und auswerten geht weiterhin.

> Schließen lässt sich nicht rückgängig machen. Prüfe vorher, ob alle Dienste richtig besetzt sind.

## Weitergeben und auswerten {#export}

- {{t:plan.actionLabels.pdf}}: zum Aushängen, mit Name und Logo des Vereins und den Kommentaren der Tage
- {{t:plan.actionLabels.csv}}: je Dienst eine Datei für die Tabellenkalkulation
- {{t:plan.actionLabels.statistics}}: [wer wie oft eingeteilt ist](help:statistics/overview#schedule)

## Löschen {#delete}

Mit einem Plan verschwinden auch seine Verfügbarkeiten und Dienste, ebenso aus {{t:nav.plan.mine}} der Mitglieder. Ein geschlossener Plan lässt sich nicht löschen.
