---
title: Veranstaltungen verwalten
summary: Anlegen, starten, Beitritt, Anwesenheit und Abstimmungen, beenden und die Angaben fürs Protokoll.
section: events
order: 3
audience: events
modules: EVENTS
---
![Eine laufende Veranstaltung in der Verwaltung](event-manage.png)

## Anlegen {#create}

Lege sie unter [{{t:nav.events}}](/events) mit {{t:events.add}} an und wähle {{t:events.kind.MEETING}}. Für Fliegerlager oder Feste gibt es [Aktivitäten](help:events/activities#create). Nötig sind nur Name und Beginn. Sobald du speicherst, ist sie geplant: Alle Mitglieder sehen Name, Termin und Ort, und wer sich schon einmal angemeldet hat, bekommt eine [Benachrichtigung](help:start/notifications). Ändern kannst du sie weiterhin.

- {{t:events.form.description}}: Platz für die Tagesordnung. Andere Mitglieder sehen nur Name, Termin und Ort.
- {{t:events.form.joinMode}}: Bei {{t:events.joinMode.CODE}} muss man den Code vor Ort kennen. Wähle {{t:events.joinMode.LIST}} für Online-Versammlungen.
- {{t:events.form.quorum}}: Eine Zahl oder ein Anteil der Stimmen. Die Anwendung rechnet aus der Mitgliederliste aus, wie viele das sind, und rundet auf. Sie zeigt es nur an und sperrt nichts.

> Wer nicht vor Ort ist, darf nur teilnehmen, wenn die Einladung oder eure Satzung das vorsieht (§ 32 Abs. 2 BGB).

## Ablauf {#steps}

1. {{t:events.steps.start.button}}: Tippe erst darauf, wenn es losgeht. Die Zeit wird festgehalten, und ab jetzt können Mitglieder beitreten.
2. {{t:events.steps.end.button}}: Offene Abstimmungen werden geschlossen, danach lässt sich nichts mehr ändern. Fehlen noch Stimmen aus dem Raum, trage sie vorher ein.

Kein Schritt lässt sich zurücknehmen.

## Beitrittscode {#code}

Mit {{t:events.code.show}} füllt der QR-Code den Bildschirm, zum Beispiel am Beamer. Für eine Einladung kannst du den Link kopieren oder den QR-Code herunterladen. Er gilt erst, wenn die Veranstaltung läuft.

Ist der Code in falsche Hände geraten, tippe auf {{t:events.code.renew}}. Der alte gilt dann sofort nicht mehr. Wer schon beigetreten ist, bleibt dabei.

## Anwesenheit {#attendance}

Während die Veranstaltung läuft, siehst du, wer da ist, wie viele Stimmen anwesend sind und ob das für die Beschlussfähigkeit reicht. Die Liste aktualisiert sich von selbst. Nur Veranstaltungs-Admins sehen sie.

- **Ohne Smartphone oder Konto:** Suche das Mitglied unter {{t:events.attendance.enterTitle}} und tippe auf {{t:events.attendance.enter}}. Es stimmt dann außerhalb der Anwendung ab.
- **Früher gegangen:** Tippe auf {{t:events.attendance.left}}. Das Mitglied bleibt auf der Liste, zählt aber nicht mehr als anwesend. {{t:events.attendance.back}} macht es rückgängig.
- **Irrtümlich eingetragen:** Mit dem Papierkorb entfernst du die Person ganz. Das geht nur, solange sie nie selbst beigetreten ist und noch keine Abstimmung geöffnet wurde. Danach hilft nur {{t:events.attendance.left}}.
- **Stimmrecht:** Es wird beim Beitritt festgehalten. Hast du danach die Mitgliederliste oder die [Einstellungen](help:events/settings#voting) berichtigt, tippe auf {{t:events.attendance.recheck}}. Solange eine Abstimmung offen ist, geht das nicht.

### Stimme der Jugend {#youth}

Stimmt die Jugend bei euch gemeinsam ab, lege hier fest, wer ihre Stimme abgibt. Das kann jedes Mitglied sein, auch ein Erwachsener mit eigener Stimme. Die Stimme zählt nur als anwesend, solange diese Person da ist. Wechseln kannst du sie nur, wenn keine Abstimmung offen ist.

> Beitreten kann jedes Mitglied nur selbst. Arbeitest du als anderer Benutzer, ist der Beitritt gesperrt.

## Anträge {#motions}

Mit {{t:events.motions.add}} legst du die Anträge an, über die die Versammlung entscheidet, gern schon vor der Veranstaltung. Die Teilnehmer sehen sie auf der Seite der Veranstaltung, nummeriert in der Reihenfolge, in der du sie anlegst.

- {{t:events.motions.form.movers}}: Wähle Mitglieder aus der Mitgliederliste oder gib einen Namen wie „Vorstand“ ein. Es dürfen mehrere sein.
- {{t:events.motions.form.url}}: Wo der Antrag zu lesen ist, zum Beispiel in eurem Cloud-Ordner. Er öffnet sich in einem neuen Tab.
- {{t:events.motions.form.file}}: Ein PDF, ein Text- oder Word-Dokument oder ein Bild bis 10 MB. Die Teilnehmer laden die Datei herunter.

Bei einer Abstimmung wählst du unter {{t:events.motions.poll.label}} den Antrag aus, über den sie entscheidet. Sobald du eine solche Abstimmung öffnest, bleibt der Antrag, wie er ist: Ändern und Löschen geht dann nicht mehr. Im Protokoll stehen die Anträge mit allen Angaben und bei jeder Abstimmung der Antrag, über den sie entschieden hat.

## Abstimmungen {#polls}

### Vorbereiten {#poll-create}

Mit {{t:events.polls.add}} legst du einen Entwurf an, auch schon vor der Veranstaltung. Nur Veranstaltungs-Admins sehen ihn. Mit den Pfeilen bringst du Entwürfe in die Reihenfolge der Tagesordnung.

- {{t:events.polls.form.type}}: Bei {{t:events.polls.type.PUBLIC}} sehen die Teilnehmer nach dem Schließen, wer wie gestimmt hat. Bei {{t:events.polls.type.ANONYMOUS}} sieht es niemand, auch du nicht.
- {{t:events.polls.form.answers}}: Ja, Nein und Enthaltung oder bis zu 20 eigene, zum Beispiel für Wahlen. Dann legst du auch fest, wie viele jeder ankreuzen darf.
- {{t:events.polls.form.limit}}: Nach Ablauf schließt die Abstimmung von selbst.

### Öffnen und schließen {#poll-run}

Tippe auf {{t:events.polls.open.button}}, sobald die Veranstaltung läuft. Wer in der Anwendung mitstimmen darf, bekommt eine Benachrichtigung. Ab dann lassen sich Frage und Antworten nicht mehr ändern. Du siehst, wie viele abgestimmt haben, aber keinen Zwischenstand. Mit {{t:events.polls.extend.button}} gibst du mehr Zeit. {{t:events.polls.close.button}} ist endgültig.

Die Anwendung zählt nur aus. Ob ein Antrag angenommen ist, stellt die Versammlungsleitung fest: Nötige Mehrheiten regelt eure Satzung.

### Stimmen aus dem Raum {#poll-external}

Wen du von Hand eingetragen hast, der stimmt per Handzeichen oder Stimmzettel ab. Nach dem Schließen gibst du mit {{t:events.polls.external.enter}} an, wie viele Stimmen auf jede Antwort entfallen. Erst danach sehen alle das Ergebnis, auch du. Hat niemand davon abgestimmt, trage 0 ein.

Verzählt? Mit {{t:events.polls.external.correct}} berichtigst du die Zahlen, bis die Veranstaltung endet. Beim Ergebnis steht dann, dass es berichtigt wurde.

> Tritt jemand während einer offenen Abstimmung doch noch selbst bei, stimmt er in dieser weiter im Raum ab und erst ab der nächsten in der Anwendung.

### Wer nicht mitstimmen darf {#poll-exclusions}

Wen ein Beschluss selbst betrifft, der darf nicht mitstimmen, zum Beispiel bei einem Vertrag mit dem Verein (§ 34 BGB). Wähle die Person beim Entwurf mit {{t:events.polls.exclusions.button}} aus, bevor du öffnest. Bei Wahlen darf auch mitstimmen, wer selbst kandidiert.

## Angaben fürs Protokoll {#minutes}

Trage Versammlungsleitung, Schriftführung, Einladung und den sonstigen Verlauf ein, bevor du die Veranstaltung beendest. Was du noch nicht gespeichert hast, wird beim Beenden gespeichert.

> Beschlüsse sind nur gültig, wenn ihr Gegenstand in der Einladung stand. Die Veranstaltung hier anzulegen ersetzt die Einladung nur, wenn eure Satzung das zulässt.

## Protokoll {#protocol}

1. Beende die Veranstaltung. Solange sie läuft, gibt es nur ein vorläufiges Protokoll ohne Unterschriften.
2. Wähle die Sprache und tippe auf {{t:events.protocol.download}}. Das PDF enthält Termin, Anwesende, Anträge, Abstimmungen und deine [Angaben](help:events/manage#minutes), bei öffentlichen Abstimmungen auch die Namen.
3. Drucke es aus. Unter jeder Abstimmung ist eine Zeile frei: Dort hält die Versammlungsleitung fest, ob der Antrag angenommen ist oder wer gewählt wurde. Die Anwendung entscheidet das nicht.
4. Lasst es unterschreiben, wie es eure Satzung verlangt, und bewahrt es außerhalb der Anwendung auf.

> Das Protokoll enthält Namen und, bei öffentlichen Abstimmungen, wer wie gestimmt hat. Gib es nur an Personen weiter, die es brauchen.

## Löschen {#delete}

Unter {{t:events.protocol.title}} steht, wann die Veranstaltung automatisch gelöscht wird. Die Frist legst du in den [Einstellungen](help:events/settings#data) fest.

- **Beendet:** Gelöscht wird erst, wenn das endgültige Protokoll heruntergeladen ist. Braucht ihr keines, tippe auf {{t:events.protocol.waive}}.
- **Geplant:** Die Frist zählt ab dem Termin oder der letzten Änderung, je nachdem, was später ist.
- **Läuft noch:** Sie wird nie automatisch gelöscht. Beende sie, wenn sie vorbei ist.

Die [Glocke](help:start/notifications) erinnert alle Veranstaltungs-Admins und Administratoren 14 Tage vor der Löschung. Fehlt dann noch das Protokoll oder hat niemand die Veranstaltung beendet, erinnert sie alle 14 Tage wieder.

Von Hand löschen kannst du geplante und beendete Veranstaltungen jederzeit, eine laufende musst du zuerst beenden. Gelöschtes lässt sich nicht wiederherstellen.
