---
title: Mängelbuch
summary: Schäden melden, zuweisen, beheben und abnehmen.
section: maintenance
order: 3
audience: member
modules: DEFECTS
---
![Das Mängelbuch](defects.png)

## Mangel melden {#report}

1. Tippe auf {{t:maintenance.defect.add}}.
2. Wähle das Flugzeug oder Gerät. Auch die Winde und Fahrzeuge gehören dazu.
3. Beschreibe kurz, was ist und wo genau. Wenn es passt, wähle eine {{t:maintenance.classification.name}}, zum Beispiel Lackschäden, Unklar oder Piloteninfos. Sie setzt die {{t:maintenance.priority.name}} vor; passe sie an, wenn es nötig ist.
4. Mach ein Foto: Auf Handy und Tablet öffnet {{t:photos.take}} direkt die Kamera, {{t:photos.choose}} nimmt ein Bild, das schon auf dem Gerät ist.
5. Hat das Flugzeug ein Schema, markiere unter {{t:maintenance.schema.location.title}} die Stelle: Tippe in der Zeichnung darauf, für Unterseite und Seiten wechselst du die Ansicht, mit {{t:maintenance.schema.zoomIn}} triffst du kleine Teile genauer. Graue Punkte sind andere offene Mängel, so siehst du, ob die Stelle schon gemeldet ist. Die Markierung ist freiwillig.
6. Speichere. Die Fotos werden danach hochgeladen.

> Der Eintrag ersetzt nicht das Gespräch: Ist ein Flugzeug nicht mehr flugklar, sag sofort der zuständigen Person Bescheid.

Melden kannst du auch aus einer [Checkliste](help:operations/checklists#defect) heraus und im Windenbuch.

## Stelle am Flugzeug {#location}

Bei Flugzeugen mit Schema zeigt der Mangel seine Stelle in der Zeichnung und in Worten, zum Beispiel „Linker Flügel · Unten · nahe der Spitze“. Jedes Mitglied kann sie bis zur Abnahme nachtragen oder korrigieren: {{t:maintenance.schema.location.mark}} bzw. {{t:maintenance.schema.location.change}} öffnet die Zeichnung, {{t:maintenance.schema.location.remove}} nimmt die Markierung weg. Jede Änderung steht im Verlauf.

Das Schema legen Wartungs- und Betriebsadmins beim [Flugzeug](help:maintenance/overview#schema) an. Ändert es sich später, bleiben markierte Stellen erhalten; gibt es ein Bauteil nicht mehr, wird die Stelle ungefähr gezeigt und so vermerkt.

## Schadenskarte {#map}

Filterst du nach einem Flugzeug mit Schema, schaltet {{t:maintenance.schema.map.show}} von der Liste auf die {{t:maintenance.schema.map.title}} um: alle offenen Mängel mit Stelle auf einen Blick, gefärbt nach Priorität. Die Zahl an jeder Ansicht sagt, wie viele Punkte dort stehen; die Karte öffnet die Ansicht mit den meisten. Filtere bei Bedarf nach {{t:maintenance.classification.name}}, etwa nur Lackschäden. Ein Tipp auf einen Punkt öffnet den Mangel. Darunter steht, wie viele offene Mängel noch keine Stelle haben.

![Die Schadenskarte](defect-map.png)

## Übersicht aller Flugzeuge {#overview}

Wartungs-Admins sehen in der {{t:nav.maintenance.defectOverview}} (Menü {{t:nav.maintenance.menu}}) jedes Flugzeug mit allen vier Ansichten nebeneinander und allen offenen Mängeln darauf. Ein Tipp auf einen Punkt öffnet den Mangel, dort bearbeitest du ihn wie im Mängelbuch.

Mängel ohne markierte Stelle stehen unter der Zeichnung: Öffne sie und trage die Stelle mit {{t:maintenance.schema.location.mark}} nach. Hat ein Flugzeug noch kein Schema, legst du es mit {{t:maintenance.schema.overview.createSchema}} gleich an. Fahrzeuge und sonstige Geräte findest du nur im Mängelbuch.

![Die Mängelübersicht](defect-overview.png)

## Klassifizierungen {#classification}

Eine {{t:maintenance.classification.name}} sagt, um was für eine Art Mangel es geht. Sie ist freiwillig, ein Mangel hat höchstens eine. Jede setzt beim Melden eine {{t:maintenance.priority.name}} vor: Lackschäden zum Beispiel {{t:maintenance.priority.LOW}}, Unklares {{t:maintenance.priority.HIGH}}. Die Priorität bleibt die des Mangels und lässt sich jederzeit ändern.

Wartungs-Admins pflegen die Liste mit {{t:maintenance.classification.title}} oben im Mängelbuch: Namen ändern, Priorität wählen, Reihenfolge festlegen, neue hinzufügen oder entfernen. Eine entfernte Klassifizierung verschwindet von ihren Mängeln, deren Priorität bleibt.

## Mängel finden {#filter}

Filtere nach Flugzeug oder Gerät und nach Stand. {{t:maintenance.defects.filter.CLOSED}} zeigt erledigte und abgewiesene Mängel, die noch niemand abgenommen hat. {{t:maintenance.defects.onlyMine}} zeigt, was dir zugewiesen ist.

## Mangel bearbeiten {#work}

Jeder darf jeden Mangel bearbeiten:

- {{t:maintenance.defect.start}}: Du kümmerst dich darum.
- {{t:maintenance.defect.markDone}}: Der Mangel ist behoben.
- {{t:maintenance.defect.reopen}}: Er besteht doch noch.

Schreibe Fragen und Erkenntnisse als Kommentar dazu, füge unter {{t:maintenance.defect.photos}} weitere Fotos hinzu und trage verbrauchtes Material ein. Fotos löschen kann, wer sie hochgeladen hat, und die Wartungs-Admins; nach der Abnahme bleiben sie, wie sie sind. {{t:maintenance.logbook.document}} legt gleich einen Eintrag im [Logbuch](help:maintenance/logbook) an, der mit dem Mangel verknüpft ist.

Wird ein Mangel erledigt oder abgewiesen und steht er noch in keinem Logbucheintrag, entsteht einer von selbst: heute, als Reparatur, mit dem Titel des Mangels, deinem Kommentar dazu und dir als Durchführendem. Du kannst ihn danach im Logbuch ergänzen.

## Zuweisen, abweisen, abnehmen {#admin}

Neue Mängel ohne Zuweisung melden sich bei allen Wartungs-Admins und Administratoren. Wartungs-Admins weisen Mängel zu, die Zugewiesenen werden [benachrichtigt](help:start/notifications). Mit {{t:maintenance.defect.reject}} schließen sie einen Mangel ohne Reparatur, dafür ist eine Begründung nötig. {{t:maintenance.defect.sign}} schließt einen erledigten oder abgewiesenen Mangel endgültig ab. Er ist dann gesperrt, bis die Abnahme zurückgenommen wird.

{{t:maintenance.defect.createTask}} macht aus dem Mangel eine Aufgabe auf dem [Board](help:maintenance/board).

## Ändern und löschen {#delete}

Wer den Mangel gemeldet hat, wem er zugewiesen ist und Wartungs-Admins können den Text ändern. Löschen können ihn der Melder bis zur Abnahme und Wartungs-Admins.
