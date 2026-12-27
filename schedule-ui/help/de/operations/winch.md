---
title: Windenbuch
summary: Betriebsrichtung festlegen, Starts zählen, Vorfälle erfassen und den Zustand der Seile festhalten.
section: operations
order: 3
audience: winch
modules: WINCH
---
![Das Windenbuch von heute](winch.png)

## Wer darf es nutzen? {#access}

Das Windenbuch steht Windenfahrern offen, also Mitgliedern mit dem Dienst der Windenfahrer. Dazu kommen die Windenbuch-Admins, das sind Wartungs- und Betriebsadmins. Wer heute etwas einträgt, gilt als Windenfahrer des Tages.

## Betriebsrichtung {#direction}

Unter {{t:winch.direction.label}} legst du für heute fest, in welche Richtung die Winde arbeitet. Das geht auch, wenn kein Flugbetrieb läuft. Zur Auswahl stehen die Richtungen aus den [Betriebseinstellungen](help:operations/operations-settings#directions).

Wechseln die Seilnamen mit der Betriebsrichtung, gilt dafür immer deine Festlegung, auch wenn der Betriebsleiter eine andere Richtung einträgt. Hat kein Windenfahrer eine Richtung festgelegt, gilt die des Betriebsleiters. Mit {{t:winch.direction.clear}} gilt sie wieder. Der [Flugbetrieb](help:operations/flight-operations) und sein Protokoll ändern sich dadurch nicht.

Mit der Richtung ändert sich nur der Name eines Seils. Starts, Vorfälle, Fotos und Bemerkungen bleiben bei der Position: Ein Start auf dem linken Seil zählt weiter für das linke Seil, egal wie es gerade heißt.

## Starts zählen {#launches}

Tippe nach jedem Start beim benutzten Seil auf {{t:winch.launches.count}}. Das geht auch auf mehreren Geräten zugleich. Verzählt? Trage die richtige Zahl ins Feld ein und speichere. Die Gesamtzahl zeigt, wie viele Starts das Seil schon hinter sich hat.

## Vorfall erfassen {#incident}

1. Tippe beim Seil auf {{t:winch.addIncident}} und wähle die Art, zum Beispiel einen Seilriss.
2. Beantworte die Fragen dazu.
3. Trage das verbrauchte Material ein. Es wird aus dem [Inventar](help:maintenance/inventory) abgebucht.
4. Tippe auf {{t:winch.record}}.

Die Warnung {{t:winch.materials.incompatible}} erscheint, wenn du Teile mischst, die nicht zusammengehören. Prüfe dann, ob du die richtigen genommen hast.

Haben die Seile Positionen (siehe [Seilpositionen](help:operations/operations-settings#ropes)), heißt ein Seil z. B. „Seil links (Stoffseil)“; wechseln die Namen mit der Betriebsrichtung, gilt der Name der [Betriebsrichtung](help:operations/winch#direction) des Tages. Jeder Vorfall merkt sich die Position des Seils.

Deine eigenen Vorfälle und Fotos von heute kannst du wieder löschen.

## Bemerkungen und Fotos {#remarks}

Schreibe Auffälligkeiten zur Winde oder zu einem Seil auf und füge Fotos zum Seil hinzu. Hat jemand anderes die Bemerkung inzwischen geändert, wird erst dessen Fassung geladen.

## Windenschüler {#training}

Windenausbilder tragen unter {{t:winch.training.title}} ein, welcher Schüler mit ihnen wie viele Schlepps gemacht hat. Mehr dazu unter [Windenausbildung](help:operations/winch-training).

## Mängel, Checklisten, Logbuch {#links}

Ist die Winde mit dem Mängelbuch verknüpft, meldest du hier direkt einen Mangel, siehst die offenen Mängel und erreichst ihre Checklisten.

Frühere Tage stehen im {{t:winch.logbook}}. Ändern können sie nur Windenbuch-Admins, und nur Bemerkungen, Starts und Ausbildung. Vorfälle und Fotos früherer Tage können sie löschen, aber nicht hinzufügen.
