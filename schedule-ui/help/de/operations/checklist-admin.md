---
title: Checklisten verwalten
summary: Prüfpunkte festlegen, QR-Codes drucken, freigeben und das Archiv durchsuchen.
section: operations
order: 2
audience: checklists
modules: CHECKLISTS
---
## Checkliste anlegen {#template}

Wartungs- und Betriebsadmins legen unter {{t:nav.operations.checklists}} je Gerät eine Checkliste für Beginn und Ende an, ein Prüfpunkt pro Zeile.

{{t:operations.template.approvalRequired}}: Ist das eingeschaltet, werden die Betriebsadmins und die [Fluglehrer](help:operations/operations-settings#roles) nach dem Ausfüllen benachrichtigt und geben die Checkliste frei. Ist die Checkliste [einem Fluglehrer zugewiesen](help:operations/checklists#instructor), wird nur dieser benachrichtigt. Sonst ist sie mit dem Bestätigen abgeschlossen.

Änderungen an den Prüfpunkten gelten ab der nächsten Checkliste. Eine heute schon begonnene behält ihre Punkte.

## Duplizieren {#duplicate}

{{t:operations.template.duplicate}} kopiert die Prüfpunkte zu einem anderen Gerät oder vom Beginn zum Ende. Zur Wahl stehen nur Ziele, die noch keine eigene Checkliste haben. Die Kopie öffnet sich gleich zum Anpassen.

## QR-Code aushängen {#qr}

{{t:operations.print.open}} öffnet eine Druckansicht. Der Code bleibt gültig, auch wenn du die Prüfpunkte änderst.

## Freigeben {#approve}

Betriebsadmins und Fluglehrer prüfen die Antworten und tippen auf {{t:operations.checklist.approve}}. Mit {{t:operations.checklist.reopen}} geht die Checkliste von heute zurück an die Mitglieder.

## Archiv {#archive}

Im {{t:nav.operations.archive}} finden Betriebsadmins und Fluglehrer alle Checklisten, auch die vergangener Tage. Es lässt sich nach Gerät, Art, Status und Zeitraum filtern und durchsuchen.
