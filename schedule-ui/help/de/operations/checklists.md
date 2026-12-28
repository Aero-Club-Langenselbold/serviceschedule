---
title: Checklisten
summary: Betriebsbeginn und Betriebsende je Flugzeug und Gerät gemeinsam abhaken.
section: operations
order: 1
audience: member
modules: CHECKLISTS
---
![Eine Checkliste von heute](checklist.png)

## Checkliste öffnen {#open}

Öffne {{t:nav.operations.checklists}} und tippe beim Flugzeug oder Gerät auf {{t:operations.overview.open}}. Schneller geht es mit dem QR-Code am Gerät: Er führt immer zur Checkliste des heutigen Tages.

Über dem Kennzeichen steht das Bild des Geräts, daneben öffnet ein Knopf das Flughandbuch bzw. die Betriebsanleitung, sofern sie hinterlegt sind.

## Farben der Karten {#colors}

Die Farbe einer Karte zeigt, wie weit die Checkliste für {{t:operations.kind.START}} heute ist:

- rot: noch nicht begonnen
- orange: in Bearbeitung
- blau: bestätigt, die Freigabe steht noch aus
- grün: freigegeben, oder bestätigt bei einer Checkliste ohne Freigabe

Die Checkliste für {{t:operations.kind.END}} färbt die Karte nicht. Geräte ohne Checkliste für {{t:operations.kind.START}} bleiben weiß.

## Ausfüllen {#fill}

1. Beantworte jeden Punkt mit {{t:operations.result.OK}} oder {{t:operations.result.NOT_OK}}. Wenn nötig, schreibe eine Bemerkung dazu.
2. Sind alle Punkte geprüft, tippe auf {{t:operations.checklist.submit}}.

Du musst die Checkliste nicht erst beginnen. Bis jemand den ersten Punkt bearbeitet, heißt sie {{t:operations.today.notStarted}}; wer das tut, steht als Erfasser darin, und sie ist in Bearbeitung.

Mehrere können gleichzeitig mithelfen. Bei jedem Punkt steht, wer ihn geprüft hat. Je nach Checkliste gibt danach noch ein Betriebsadmin oder ein Fluglehrer frei.

Nur die Checkliste von heute lässt sich ausfüllen. Für jeden Tag gibt es je Gerät eine für {{t:operations.kind.START}} und eine für {{t:operations.kind.END}}, sofern sie angelegt wurde.

## Wer nimmt ab? {#instructor}

Braucht die Checkliste eine Freigabe, steht unter den Punkten {{t:operations.checklist.instructor}}. Ist im [Flugbetrieb](help:operations/flight-operations#instructors) ein Fluglehrer festgelegt, ist er vorausgewählt; du kannst auch einen anderen wählen. Ist keiner festgelegt, wähle deinen Fluglehrer selbst.

Mit dem Bestätigen wird die Checkliste diesem Fluglehrer zugewiesen, und nur er wird benachrichtigt. Bleibt es bei {{t:operations.checklist.noInstructor}}, werden alle Fluglehrer, Betriebsadmins und Administratoren benachrichtigt. Freigeben können sie die Checkliste in jedem Fall alle.

## Mangel beim Prüfen {#defect}

Über der Checkliste stehen die {{t:operations.openDefects.title}} des Geräts, die wichtigsten zuerst. So weißt du schon beim Prüfen, was bereits gemeldet ist, und meldest es nicht doppelt. Ein Tipp öffnet den Mangel im Mängelbuch. Haben Mängel eine markierte Stelle, steht sie dabei, und {{t:maintenance.schema.map.open}} zeigt sie auf der [Schadenskarte](help:maintenance/defects#map).

Stimmt etwas nicht, tippe auf {{t:operations.defect.report}}. Der Button steht nur einmal unten am Bildschirmrand und läuft beim Scrollen mit. Wähle im Dialog den {{t:operations.defect.point}}, bei dem es dir aufgefallen ist; vorgeschlagen wird der Punkt, den du gerade als {{t:operations.result.NOT_OK}} markiert hast. Mit {{t:photos.take}} hältst du gleich fest, was du siehst; hat das Flugzeug ein Schema, markierst du auch gleich die Stelle. Der Mangel landet im [Mängelbuch](help:maintenance/defects), und der gewählte Punkt gilt als nicht in Ordnung. Mit {{t:operations.defect.noPoint}} meldest du etwas, das zu keinem Punkt gehört; die Checkliste bleibt dann, wie sie ist.

## Verklickt? {#reopen}

Eine bestätigte Checkliste von heute können Betriebsadmins und Fluglehrer wieder öffnen.
