---
title: Verein
summary: Name, Farbe und Logo, Anmeldung über Vereinsflieger, WhatsApp, Administratoren und Alarmanlage.
section: settings
order: 2
audience: admin
---
Richtest du deinen Verein gerade erst ein? [Erste Schritte für neue Vereine](help:settings/getting-started) führt dich der Reihe nach durch alles.

Der Reiter {{t:settings.tabs.club}} ist in Bereiche geteilt, am Computer links, am Handy über dem Inhalt. Wechselst du den Bereich, bleiben nicht gespeicherte Eingaben stehen. Beim Wechsel des Reiters gehen sie verloren.

![Die Einstellungen des Vereins](settings-club.png)

## Name, Farbe und Logo {#club}

So sehen Mitglieder deinen Verein, auch schon auf der Anmeldeseite:

- {{t:settings.club.name}} und {{t:settings.club.shortName}}: Der Name steht auch im PDF der Dienstpläne und im Kalender der eigenen Dienste. Der Kurzname steht dort, wo wenig Platz ist.
- {{t:settings.club.color}}: färbt Knöpfe, Links und Hervorhebungen. Du wählst aus Farben, auf denen Text gut lesbar bleibt.
- {{t:settings.club.logo}}: steht oben links. Am besten passt ein querformatiges Bild mit durchsichtigem Hintergrund. Als PNG oder JPEG steht es auch im PDF der Dienstpläne, sonst steht dort nur der Name.
- {{t:settings.club.favicon}}: steht im Tab des Browsers. Nimm ein einfaches, quadratisches Bild.

Name und Farbe gelten nach {{t:settings.save}}, Bilder sofort nach dem Auswählen. {{t:settings.club.removePicture}} stellt das mitgelieferte Bild wieder her.

Unter {{t:settings.club.modules}} siehst du, welche Bereiche dein Verein nutzt. Alles andere ist ausgeblendet. Ändern können das nur die Super-Admins, also die Betreiber der Anwendung.

## Anmeldung über Vereinsflieger {#vereinsflieger}

Sobald ein API-Key hinterlegt ist, melden sich alle Mitglieder mit ihrem Vereinsflieger-Konto an. Ohne Key gelten lokale Passwörter.

1. Richte zuerst deinen [Admin-Zugang](help:login/admin#own) ein. Damit kommst du immer hinein, auch wenn mit Vereinsflieger etwas nicht klappt.
2. Lege die Sicherheitsfrage mit Antwort fest und gib beides im Verein bekannt. Sie ist Pflicht, weil Vereinsflieger nur begrenzt viele Anfragen zulässt: Bei einer falschen Antwort geht keine Anfrage hinaus, und Fremde können keine Passwörter durchprobieren.
3. Gib den API-Key ein und dazu deine eigenen Vereinsflieger-Zugangsdaten für eine Testanmeldung. Die E-Mail-Adresse dort muss dein Benutzername hier sein.
4. Tippe auf {{t:settings.vf.save}}. Gespeichert wird nur, wenn der Test klappt.

Der Key wird verschlüsselt gespeichert und nie wieder angezeigt.

> Wichtig: Nur Mitglieder aus der [Mitgliederliste](help:members/list) kommen hinein. Importiere sie vorher aus einer CSV-Datei oder gleich danach aus Vereinsflieger.

## Key entfernen {#remove}

Nach {{t:settings.vf.remove}} gelten wieder lokale Passwörter. Mitglieder, die sich nur über Vereinsflieger angemeldet haben, haben keines und kommen bis auf Weiteres nicht hinein. Administratoren nutzen ihren Admin-Zugang.

## Nachrichten per WhatsApp {#whatsapp}

Ist hier ein Gateway hinterlegt, bekommen Mitglieder die [Benachrichtigungen](help:start/notifications) der Glocke auch per WhatsApp, mit einem Link zum Eintrag. Meldungen zu Versammlungen und Erinnerungen an Veranstaltungs-Admins stehen nur in der Glocke. Die Nachricht geht an die {{t:participants.mobileNumber}} aus der [Mitgliederliste](help:members/list#phone). Wer keine hat oder WhatsApp in [seinen Einstellungen](help:start/profile#whatsapp) abgeschaltet hat, bekommt keine.

1. Du brauchst ein WhatsApp-Gateway mit der Schnittstelle von wwebjs-api, das mit einem WhatsApp-Konto des Vereins verbunden ist.
2. Trage unter {{t:settings.whatsapp.url}} die vollständige Adresse zum Senden ein und dazu den {{t:settings.whatsapp.apiKey}} des Gateways. Der Server der Anwendung muss die Adresse erreichen, nicht dein Browser.
3. Prüfe {{t:settings.whatsapp.appUrl}}. Damit beginnen die Links, sie muss also auch vom Handy aus funktionieren. Antippbar sind sie nur bei einer Adresse mit Domain, nicht bei `localhost` oder einer IP-Adresse. Kennt das Handy den Absender noch nicht, werden Links oft erst antippbar, wenn das Mitglied ihn als Kontakt speichert oder ihm antwortet.
4. Tippe auf {{t:settings.save}}. Eine Testnachricht wird nicht verschickt. Kommt nichts an, steht der Grund im Protokoll des Servers.

Der Key wird verschlüsselt gespeichert und nie wieder angezeigt. Bei jeder Änderung gibst du ihn neu ein. {{t:settings.whatsapp.remove}} beendet den Versand.

> Name, Inhalt der Meldung und Mobilnummer gehen dabei an WhatsApp. Kläre vorher im Verein, ob die Mitglieder damit einverstanden sind.

## Administratoren {#admins}

Hier stehen alle Administratoren des Vereins. Für jeden anderen erzeugst du einen [Link](help:login/admin#invitation), mit dem er seinen Admin-Zugang einrichtet. Deinen eigenen findest du in den [persönlichen Einstellungen](help:start/profile).

Mit {{t:users.add.adminTitle}} machst du jemanden neu zum Administrator. Die Person muss nicht in der Mitgliederliste stehen. Schicke ihr danach den Link.

> Sorge dafür, dass mindestens zwei Administratoren einen eingerichteten Zugang haben.

## Alarmanlage {#common}

Mit diesem Passwort schickt die Alarmanlage ihre Meldungen. Ändere es nur zusammen mit der Anlage.

## Datenexport {#export}

Mit {{t:settings.clubExport.button}} bekommst du alle Daten deines Vereins als ZIP-Datei: je Bereich eine JSON-Datei, dazu Fotos, Logo und Favicon. Auch Daten aus abgeschalteten Modulen sind dabei. Was die Dateien bedeuten, steht in der beiliegenden `README.txt`.

Nicht enthalten sind Passwörter und andere Zugangsdaten, Benachrichtigungen und die Einträge der Bugliste.

Soll dein Verein gesperrt oder gelöscht werden, exportiere die Daten vorher. Danach kommt niemand mehr hinein.

> Die Datei enthält persönliche Daten aller Mitglieder. Bewahre sie sicher auf und lösche sie, wenn du sie nicht mehr brauchst.

## Protokoll {#log}

Super-Admins sehen normalerweise keine Daten deines Vereins. Zum Helfen können sie aber für höchstens eine Stunde als dein Verein arbeiten. Unter {{t:settings.clubLog.title}} steht, wann das war, wer es war und welche Module geändert wurden. Schaltest du {{t:settings.clubLog.requests}} ein, siehst du jeden Zugriff aus dieser Zeit.

Verliert jemand ein Recht, weil ein Modul abgeschaltet wurde, steht das ebenfalls hier.
