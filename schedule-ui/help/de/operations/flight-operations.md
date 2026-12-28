---
title: Flugbetrieb
summary: Betriebsleitung, Fluglehrer, Betriebsrichtung und Sektorenfreigaben des Tages protokollieren, Protokoll als PDF.
section: operations
order: 7
audience: flight
modules: CHECKLISTS, WINCH
---
Im Flugbetrieb protokolliert der Betriebsleiter, wer den Betrieb leitet, welcher Fluglehrer zuständig ist, in welche Richtung geflogen wird und welche Sektoren freigegeben sind. Du findest ihn im Menü {{t:nav.operations.menu}} unter {{t:nav.operations.flight}}. Bedienen dürfen ihn Betriebsleiter und Betriebsadmins (siehe [Betrieb einrichten](help:operations/operations-settings#roles)), lesen darf ihn jedes Mitglied.

> Jeder Eintrag bleibt für immer so, wie er gemacht wurde. Nichts wird geändert oder gelöscht, Fehler werden mit einer Korrektur berichtigt. Als „Eingetragen von“ steht immer, wer angemeldet ist.

## Betrieb beginnen {#start}

Wähle die Betriebsrichtung (oder {{t:flightOps.direction.later}}), wenn schon bekannt den Fluglehrer, und tippe auf {{t:flightOps.start.button}}. Damit hast du die Betriebsleitung. Der Flugbetrieb gilt nur für heute.

## Betriebsleitung übergeben {#director}

Nur der Betriebsleiter, der gerade die Betriebsleitung hat, trägt Richtung und Freigaben ein. Zur Übergabe meldet sich der neue Betriebsleiter mit seinem eigenen Konto an und tippt auf {{t:flightOps.director.takeOver}}.

## Fluglehrer {#instructors}

Mit {{t:flightOps.instructor.set}} bzw. {{t:flightOps.instructor.change}} hält der Betriebsleiter fest, wer heute als Fluglehrer zuständig ist. Das lässt sich jederzeit ändern, jeder Wechsel wird mit Uhrzeit protokolliert. Unter {{t:flightOps.instructor.second}} kannst du einen weiteren eintragen, der ebenfalls Flugaufträge erteilen kann. Mit {{t:flightOps.instructor.nobody}} nimmst du einen Fluglehrer wieder heraus.

Dem Fluglehrer des Tages (nicht dem zweiten) werden die [Checklisten](help:operations/checklists#instructor) zur Abnahme zugewiesen, die ab dann bestätigt werden. Schon bestätigte bleiben, wo sie sind. Zur Wahl stehen die Mitglieder mit einem [Dienst der Fluglehrer](help:operations/operations-settings#roles).

## Betriebsrichtung {#direction}

Die aktuelle Richtung steht oben. Mit den Knöpfen daneben wechselst du sie; jeder Wechsel wird mit Uhrzeit protokolliert. Haben die Seile Positionen, zeigt die Seite darunter, wie das Seil auf jeder Position in dieser Richtung heißt, z. B. „Seil links (Stoffseil)“. Hat der Windenfahrer im [Windenbuch](help:operations/winch#direction) selbst eine Richtung festgelegt, steht sie ebenfalls dort, und die Seilnamen richten sich nach ihr.

## Sektorenfreigaben {#releases}

Mit {{t:flightOps.release.add}} trägst du eine Freigabe ein:

- den Sektor (nur die in den Betriebseinstellungen angelegten),
- die Untergrenze: GND oder eine Höhe, und die Obergrenze, jeweils als Flugfläche (FL) oder in ft MSL,
- wer die Freigabe erteilt hat, z. B. den Namen des Fluglotsen,
- die Uhrzeit, wenn sie nicht jetzt war.

Wird eine Freigabe zurückgezogen, tippe bei ihr auf {{t:flightOps.withdraw.button}} und trage ein, wer sie zurückgezogen hat.

## Kontakte und Dokumente {#contacts}

Betriebsleiter und Betriebsadmins sehen unten die Kontakte und Notrufnummern (zum Anrufen antippen) und die Dokumente aus den Betriebseinstellungen.

## Betrieb beenden {#end}

{{t:flightOps.end.button}} trägt alle offenen Freigaben als zurückgezogen ein und beendet den Flugbetrieb. Vergisst das jemand, beendet die Anwendung den Betrieb kurz nach Mitternacht selbst und zieht die Freigaben zum Tagesende zurück. Wird am selben Tag doch weitergeflogen, beginnt ihr den Betrieb einfach erneut.

## Korrekturen {#corrections}

Ist etwas falsch eingetragen, tippe im Verlauf bei dem Eintrag auf {{t:flightOps.correction.button}}. Gib an, wie es richtig gewesen wäre (Uhrzeit, Fluglehrer, Richtung, Höhen oder Kontaktperson), oder schalte {{t:flightOps.correction.void}} ein, und begründe die Korrektur. Der ursprüngliche Eintrag bleibt durchgestrichen stehen.

Am selben Tag korrigieren Betriebsleiter und Betriebsadmins, danach nur noch Betriebsadmins.

## Protokoll und Logbuch {#protocol}

{{t:flightOps.protocol}} lädt das Protokoll des Tages mit allen Einträgen und Korrekturen. Jeder Tag mit Flugbetrieb steht außerdem im [Logbuch](help:maintenance/logbook); dort öffnest du ihn auch für frühere Tage.

Auf einem Kiosk-Tablett im Betrieb „Flugbetrieb“ ist der Flugbetrieb für Betriebsleiter ebenfalls erreichbar.
