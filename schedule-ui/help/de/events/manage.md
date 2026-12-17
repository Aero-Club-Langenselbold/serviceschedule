---
title: Veranstaltungen verwalten
summary: Anlegen, starten, Beitritt und Anwesenheit, beenden und die Angaben fürs Protokoll.
section: events
order: 2
audience: events
modules: EVENTS
---
## Anlegen {#create}

Lege sie unter [{{t:nav.events}}](/events) mit {{t:events.add}} an. Nötig sind nur Name und Beginn. Sie ist erst einmal ein Entwurf, den nur Veranstaltungs-Admins sehen.

- {{t:events.form.description}}: Platz für die Tagesordnung. Andere Mitglieder sehen nur Name, Termin und Ort.
- {{t:events.form.joinMode}}: Bei {{t:events.joinMode.CODE}} muss man den Code vor Ort kennen. Wähle {{t:events.joinMode.LIST}} für Online-Versammlungen.
- {{t:events.form.quorum}}: Eine Zahl oder ein Anteil der Stimmen. Die Anwendung rechnet aus der Mitgliederliste aus, wie viele das sind, und rundet auf. Sie zeigt es nur an und sperrt nichts.

> Wer nicht vor Ort ist, darf nur teilnehmen, wenn die Einladung oder eure Satzung das vorsieht (§ 32 Abs. 2 BGB).

## Ablauf {#steps}

1. {{t:events.steps.publish.button}}: Alle Mitglieder sehen Name, Termin und Ort. Ändern kannst du die Veranstaltung weiterhin.
2. {{t:events.steps.start.button}}: Tippe erst darauf, wenn es losgeht. Die Zeit wird festgehalten, und ab jetzt können Mitglieder beitreten.
3. {{t:events.steps.end.button}}: Danach lässt sich nichts mehr ändern.

Kein Schritt lässt sich zurücknehmen.

## Beitrittscode {#code}

Mit {{t:events.code.show}} füllt der QR-Code den Bildschirm, zum Beispiel am Beamer. Für eine Einladung kannst du den Link kopieren oder den QR-Code herunterladen. Er gilt erst, wenn die Veranstaltung läuft.

Ist der Code in falsche Hände geraten, tippe auf {{t:events.code.renew}}. Der alte gilt dann sofort nicht mehr. Wer schon beigetreten ist, bleibt dabei.

## Anwesenheit {#attendance}

Während die Veranstaltung läuft, siehst du, wer da ist, wie viele Stimmen anwesend sind und ob das für die Beschlussfähigkeit reicht. Die Liste aktualisiert sich von selbst. Nur Veranstaltungs-Admins sehen sie.

- **Ohne Smartphone oder Konto:** Suche das Mitglied unter {{t:events.attendance.enterTitle}} und tippe auf {{t:events.attendance.enter}}. Es stimmt dann außerhalb der Anwendung ab.
- **Früher gegangen:** Tippe auf {{t:events.attendance.left}}. Das Mitglied bleibt auf der Liste, zählt aber nicht mehr als anwesend. {{t:events.attendance.back}} macht es rückgängig.
- **Stimmrecht:** Es wird beim Beitritt festgehalten. Hast du danach die Mitgliederliste oder die [Einstellungen](help:events/settings#voting) berichtigt, tippe auf {{t:events.attendance.recheck}}.

### Stimme der Jugend {#youth}

Stimmt die Jugend bei euch gemeinsam ab, lege hier fest, wer ihre Stimme abgibt. Das kann jedes Mitglied sein, auch ein Erwachsener mit eigener Stimme. Die Stimme zählt nur als anwesend, solange diese Person da ist.

> Beitreten kann jedes Mitglied nur selbst. Arbeitest du als anderer Benutzer, ist der Beitritt gesperrt.

## Angaben fürs Protokoll {#minutes}

Trage Versammlungsleitung, Schriftführung, Einladung und den sonstigen Verlauf ein, bevor du die Veranstaltung beendest. Was du noch nicht gespeichert hast, wird beim Beenden gespeichert.

> Beschlüsse sind nur gültig, wenn ihr Gegenstand in der Einladung stand. Die Veröffentlichung hier ersetzt die Einladung nur, wenn eure Satzung das zulässt.

## Löschen {#delete}

Löschen kannst du Entwürfe, geplante und beendete Veranstaltungen. Eine laufende musst du zuerst beenden. Gelöschtes lässt sich nicht wiederherstellen.
