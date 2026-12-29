---
title: Erste Schritte für neue Vereine
summary: Was du als Administrator eines neuen Vereins der Reihe nach einrichtest, bevor die Mitglieder loslegen.
section: settings
order: 1
audience: admin
---
Dein Verein ist angelegt, aber noch leer. Geh die Abschnitte von oben nach unten durch, die Reihenfolge erspart dir doppelte Arbeit. Überspringe, was dein Verein nicht nutzt.

## Zugang sichern {#access}

1. Öffne den Einladungslink, den du bekommen hast. Er gilt 72 Stunden und nur einmal.
2. Lege dein Passwort fest und verbinde eine Authenticator-App. So entsteht dein [Admin-Zugang](help:login/admin#setup), mit dem du immer hineinkommst.
3. Mache mit {{t:users.add.adminTitle}} unter [{{t:nav.settings}}](/settings) eine zweite Person zum Administrator und gib ihr einen [Link](help:login/admin#invitation). Verliert einer von euch sein Handy, bleibt der Verein so trotzdem erreichbar.

## Verein einrichten {#club}

Unter [{{t:nav.settings}}](/settings), Reiter {{t:settings.tabs.club}}:

- Prüfe Name und Kurzname, wähle Farbe und Logo ([mehr dazu](help:settings/administration#club)).
- Sieh unter {{t:settings.club.modules}} nach, welche Bereiche dein Verein nutzt. Fehlt einer oder ist einer zu viel, wende dich an die Betreiber der Anwendung.

## Anmeldung festlegen {#login}

Entscheide, bevor die ersten Mitglieder kommen:

- **Mit Vereinsflieger:** Die Mitglieder nutzen ihr vorhandenes Konto. Du brauchst einen API-Key eures Vereins. Lege zuerst die Sicherheitsfrage fest, dann [hinterlege den Key](help:settings/administration#vereinsflieger).
- **Ohne Vereinsflieger:** Jedes Mitglied [registriert sich](help:login/register) einmal mit seinem persönlichen {{t:participants.registrationKey}}. Der steht in der Mitgliederliste, du gibst ihn weiter.

> Die Sicherheitsfrage ist bei der Anmeldung über Vereinsflieger Pflicht, weil Vereinsflieger nur eine begrenzte Zahl von Anfragen zulässt. Ist die Antwort falsch, wird die Anmeldung abgewiesen, bevor eine Anfrage hinausgeht. So können Fremde euer Kontingent nicht aufbrauchen. Nimm eine Frage, deren Antwort im Verein jeder kennt und außerhalb niemand.

## Dienste und Status vor den Mitgliedern {#before-import}

Beim Import bekommen die Mitglieder gleich ihre Dienste. Lege deshalb vorher an, was dafür nötig ist:

1. Lege die [Dienste](help:schedules/services#create) an, auch den der Windenfahrer. Heißt ein Dienst genauso wie eine Funktion in Vereinsflieger, wird er beim Import aus Vereinsflieger von selbst zugeordnet.
2. Prüfe die [Mitgliedsstatus](help:settings/schedule#statuses). Die üblichen sind schon da. Nur Mitglieder, deren Status in den Dienstplan gehört, bekommen Dienste.

## Mitglieder und Rechte {#members}

1. [Importiere die Mitglieder](help:members/import) aus einer CSV-Datei oder aus Vereinsflieger. Außer Administratoren kann sich nur anmelden, wer in der Mitgliederliste steht. Eine Nachricht verschickt die Anwendung dabei nicht.
2. [Vergib Rechte](help:members/users#permissions) an alle, die einen Bereich betreuen. Sie brauchen dafür keine Administratoren zu sein. Ohne Vereinsflieger geht das erst, wenn sich die Person registriert hat.
3. Sag den Mitgliedern Bescheid: die Adresse der Anwendung und die Antwort auf die Sicherheitsfrage oder ihren {{t:participants.registrationKey}}.

## Was jeder Bereich braucht {#modules}

### {{t:settings.club.moduleNames.SCHEDULE}} {#schedules}

- [Land und Bundesland](help:settings/schedule#holidays), sonst fehlen die Feiertage
- je Dienst mindestens eine [Einstellung](help:schedules/services#settings) mit Zeitraum, Tagen, Uhrzeit und Anzahl der Personen, sonst schlägt ein neuer Plan keine Besetzung vor
- je Mitglied die passenden Dienste und [wie oft es drankommt](help:members/list#ranges)

Danach kannst du den [ersten Dienstplan anlegen](help:schedules/create#steps).

### Flugzeuge und Geräte {#equipment}

Wartung, Mängelbuch, Logbuch, Checklisten und Windenbuch brauchen sie gemeinsam. [Lege sie einmal an](help:maintenance/overview#create), auch die Winde.

### {{t:settings.club.moduleNames.MAINTENANCE}} {#maintenance}

Beschreibe wiederkehrende Arbeiten als [Vorlagen](help:maintenance/templates#create), ordne sie bei Bedarf [Aufgabenbereichen](help:maintenance/templates#categories) wie Rumpf oder Tragflächen zu und plane im [Werkstattplan](help:maintenance/schedule#plan) den ersten Aufenthalt.

### {{t:settings.club.moduleNames.INVENTORY}} {#inventory}

[Lege Artikel an](help:maintenance/inventory#item), mit Lagerort, Bestand und Mindestbestand. Erst dann lässt sich bei Aufgaben, Mängeln und im Logbuch Material eintragen.

### {{t:settings.club.moduleNames.CHECKLISTS}} {#checklists}

Hinterlege je Gerät die [Prüfpunkte](help:operations/checklist-admin#template) für Beginn und Ende des Betriebs und hänge den [QR-Code](help:operations/checklist-admin#qr) aus. Jemand braucht das Recht {{t:users.permissionNames.PERMISSION_OPERATIONS_MANAGE}}, um Checklisten freizugeben.

Für den [Flugbetrieb](help:operations/flight-operations) wählst du unter [{{t:nav.settings}}](/settings), Reiter {{t:settings.tabs.operations}}, die Dienste der [Betriebsleiter und Fluglehrer](help:operations/operations-settings#roles) (Fluglehrer geben auch Checklisten frei) und legst Betriebsrichtungen und Sektoren an. Lege die Dienste vor dem Import an.

### {{t:settings.club.moduleNames.WINCH}} {#winch}

Unter [{{t:nav.settings}}](/settings), Reiter {{t:settings.tabs.winch}}:

- {{t:winch.settings.winchDriverServiceLabel}}: Ohne diese Auswahl kann kein Windenfahrer das Windenbuch öffnen.
- {{t:winch.settings.defectAircraft}}: Wähle eure Winde aus. Erst dann erscheinen ihre Mängel und Checklisten im Windenbuch, und jeder Tag steht im Logbuch.
- Passe die [Seile](help:operations/winch-settings#ropes) an, auch ihren Zählerstand.

Nutzt ihr ein gemeinsames Tablet, legt jeder Windenfahrer seine [Kiosk-PIN](help:start/profile#pin) fest.

### {{t:settings.club.moduleNames.ALARM}} {#alarm}

Lege das [Passwort der Alarmanlage](help:settings/administration#common) fest und trage dasselbe in der Anlage ein. Vorher kommen keine Meldungen an.

### {{t:settings.club.moduleNames.EVENTS}} {#events}

1. Geh die [Checkliste für Vereine](help:events/club-checklist) durch: Satzung, Einladung, Datenschutz.
2. Lege in den [Einstellungen der Veranstaltungen](help:events/settings#voting) fest, welche Mitgliedsstatus laut Satzung abstimmen dürfen, sonst ist niemand stimmberechtigt. Trage dort auch die Adresse eurer Datenschutzhinweise ein.
3. Gib das Recht {{t:users.permissionNames.PERMISSION_EVENT_MANAGE}} an alle, die Versammlungen leiten oder vorbereiten.
4. Macht einen [Probelauf](help:events/club-checklist#trial) ohne bindende Beschlüsse.
5. Für Fliegerlager und Feste: Passe die [Typen von Aktivitäten](help:events/settings#types) an. Das geht auch ohne die Punkte davor.

### {{t:settings.club.moduleNames.FLIGHT_PREPARATION}} {#flight-preparation}

1. Hinterlege in den [Einstellungen der Flugvorbereitung](help:operations/flight-preparation-settings#openaip) einen API-Key von openAIP, sonst zeigt die Karte keine Lufträume.
2. Trage dort die [Flugzeuge mit ihren Deviationstabellen](help:operations/flight-preparation-settings#aircraft) ein. Ohne sie geben die Mitglieder die Werte selbst ein.
3. Lies die [Datenschutzseite](/flight-preparation/privacy) des Moduls, bevor die Mitglieder loslegen.

### Läuft von selbst {#nothing-to-do}

Mängelbuch, Logbuch, Statistik und Trophäen brauchen keine weiteren Einstellungen. Das Mängelbuch bringt die [Klassifizierungen](help:maintenance/defects#classification) Lackschäden, Unklar und Piloteninfos mit; passt sie bei Bedarf an. Damit Mängel auf einer Zeichnung markiert werden können, legt bei jedem Flugzeug ein [Schema](help:maintenance/overview#schema) an.

## Das Wichtigste im Alltag {#essentials}

- Mitglieder [tragen ihre Verfügbarkeiten ein](help:schedules/availabilities), danach [generierst du den Plan](help:schedules/generate).
- Schäden kommen ins [Mängelbuch](help:maintenance/defects#report), erledigte Arbeiten ins [Logbuch](help:maintenance/logbook#create).
- Beginn und Ende des Betriebs hakt ihr in den [Checklisten](help:operations/checklists) ab.
- Treten Mitglieder ein oder aus, [importiere](help:members/import#compare) erneut. Der Vergleich zeigt, was sich geändert hat und wer fehlt. Ausgetretene entfernst du einzeln.

Zu jeder Seite öffnet das Fragezeichen oben die passende Hilfe. Fehler und Wünsche meldest du unter [{{t:nav.requests}}](/request/list).
