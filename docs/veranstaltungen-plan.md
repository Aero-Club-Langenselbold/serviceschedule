# Umsetzungsplan: Modul „Veranstaltungen“ (Übernahme von CAAVT)

Stand: 2026-12-17. **Status: Phase 0 bis 7 umgesetzt. Offen ist nur noch der Probelauf im Verein, erst danach wird das Modul eingeschaltet.** Alle Phasen entstehen auf dem Branch `events`.

CAAVT (Club Attendance And Voting Tool, eigenes Repository) erfasst die Anwesenheit bei Veranstaltungen, führt öffentliche und anonyme Abstimmungen durch und erstellt ein PDF-Protokoll. Diese Funktionen werden ein Modul von ACL CMT mit eigenem Recht und eigenem Menü.

Übernommen werden die fachlichen Regeln und die Oberfläche, nicht das Programm als Ganzes: CAAVT arbeitet ohne Konten, ACL CMT mit angemeldeten Mitgliedern je Verein. Der Code wird deshalb auf die Konventionen dieses Repositorys umgeschrieben.

> Vor jeder Phase den Plan gegen den aktuellen Code prüfen und Abweichungen unter [Änderungen am Plan](#änderungen-am-plan) eintragen.

## Entscheidungen (2026-12-16)

| Thema | Entscheidung |
|---|---|
| Name | Modul `EVENTS` „Veranstaltungen“, Recht `PERMISSION_EVENT_MANAGE` „Veranstaltungs-Admin“, eigener Menüpunkt „Veranstaltungen“ |
| Teilnehmer | nur Mitglieder, keine Gäste und keine öffentlichen Seiten; selbst beitreten kann, wer angemeldet ist |
| Ohne Smartphone oder Konto | Der Veranstaltungs-Admin trägt Anwesende aus der Mitgliederliste ein und erfasst ihre Stimmen als Summe je Antwort |
| Irrtümlich eingetragen | Wer von Hand eingetragen wurde, lässt sich wieder entfernen, solange er nie selbst beigetreten ist und noch keine Abstimmung geöffnet wurde (entschieden am 2026-12-17) |
| Vorzeitig gegangen | Teilnehmer lassen sich als gegangen markieren und zählen dann nicht mehr zur Beschlussfähigkeit |
| Beitritt | je Veranstaltung wählbar: nur mit Code/QR-Code (Voreinstellung) oder auch aus der Liste, z. B. für Online-Versammlungen |
| Stimmrecht | nach Mitgliedsstatus, Dauer der Mitgliedschaft **und** Alter, alles je Verein einstellbar |
| Jugend | Je Verein einstellbar, ab welchem Alter ein Mitglied nicht mehr als jugendlich gilt. Jugendliche haben dann keine eigene Stimme, sondern wahlweise gemeinsam eine. Wer sie abgibt, wird je Veranstaltung festgelegt; das kann jedes Mitglied sein, auch ein Erwachsener. Status, Wartezeit und Alter der Vertretung spielen dafür keine Rolle |
| Verwaltung | wer das Recht hat, verwaltet alle Veranstaltungen des Vereins; Vereins-Admins haben es automatisch |
| Sichtbarkeit | Abstimmungen und Ergebnisse sehen nur Teilnehmer, auch nach dem Ende. Anwesenheitsliste und Protokoll bekommt nur der Veranstaltungs-Admin. Andere Mitglieder sehen Name, Termin und Ort |
| Antworten | Ja/Nein/Enthaltung oder 2–20 eigene Antworten mit einer Höchstzahl an Kreuzen (Voreinstellung 1), Enthaltung optional |
| Beschlussfähigkeit | je Veranstaltung eine Zahl oder ein Prozentsatz der stimmberechtigten Mitglieder; nur Anzeige und Warnung, keine Sperre |
| Aufbewahrung | Frist je Verein einstellbar, Voreinstellung 90 Tage, auch „nie automatisch löschen“ |
| Neu gegenüber CAAVT | Termin und Ort, Beschlussfähigkeit, eigene Antworten, Benachrichtigungen |
| Bestandsdaten | keine; das Modul startet leer, das CAAVT-Repository bleibt als Referenz |

### Bestätigte Annahmen

1. **Start per Knopf:** Eine Veranstaltung durchläuft Geplant → Läuft → Beendet; gespeichert ist sie geplant (den Entwurf gibt es seit dem 2026-12-18 nicht mehr). Beitreten und abstimmen kann man nur, während sie läuft. Sonst stünde jemand als anwesend im Protokoll, der schon am Vortag geklickt hat. CAAVT kennt nur „aktiv“ und „beendet“.
2. **Kein vorbelegtes Stimmrecht:** Zu Beginn ist kein Status stimmberechtigt, denn das regelt die Satzung. Solange keiner gewählt ist, warnt die Verwaltung.
3. **Grundmenge der Beschlussfähigkeit:** alle Mitglieder der Mitgliederliste mit Stimmrecht (Status, Wartezeit und Alter, gerechnet am Tag der Veranstaltung), auch ohne Konto. Die Jugend zählt mit einer gemeinsamen Stimme als eins. Prozentwerte werden aufgerundet.
4. **Beschreibung** (z. B. die Tagesordnung) sehen nur Teilnehmer und Admins, weil für andere nur Name, Termin und Ort vereinbart sind.
5. **Benachrichtigungen:** Beim Anlegen werden alle Mitglieder benachrichtigt, die sich schon einmal angemeldet haben, beim Öffnen einer Abstimmung nur die stimmberechtigten Teilnehmer.
6. **Modul zunächst aus:** Auch für Langenselbold schaltet ein Super-Admin das Modul ein. So können Zwischenstände ausgeliefert werden, ohne dass Mitglieder sie sehen.
7. **Keine E-Mail-Adressen im Protokoll**, nur Namen. Es sind jetzt bekannte Mitglieder.

## Rechtliche Anforderungen

Geprüft am 2026-12-16 anhand der Gesetzestexte und der unten genannten Leitfäden. **Das ersetzt keine Rechtsberatung, und die Satzung des Vereins wurde nicht geprüft.** Sie geht in vielen Punkten vor (§ 40 BGB).

Ein Verbot digitaler Abstimmungen im Verein oder eine Zulassungspflicht für die Software hat die Prüfung nicht ergeben. Der Verein muss aber einiges regeln, und das Modul muss einiges können.

### Was der Verein vor der Nutzung klären muss

| Punkt | Grundlage | Was zu tun ist |
|---|---|---|
| Stimmrecht nach Status, Wartezeit und Alter, gemeinsame Stimme der Jugend | § 32, § 38, § 40 BGB | Mitglieder haben grundsätzlich Stimmrecht. Einschränkungen gehören in die **Satzung**; die Einstellung in der App bildet sie nur ab und schafft sie nicht. Das gilt auch dafür, dass die Jugend nur eine Stimme hat und wie ihre Vertretung bestimmt wird |
| Teilnahme von außerhalb des Raums | § 32 Abs. 2 BGB | Hybrid kann schon die Einladung vorsehen. Rein virtuell braucht einen Beschluss der Mitglieder oder eine Satzungsregel. In beiden Fällen muss die Einladung sagen, wie man die Rechte elektronisch ausübt |
| Gegenstand der Beschlüsse | § 32 Abs. 1 BGB | Er muss in der Einladung stehen, sonst ist der Beschluss ungültig. Eine spontan angelegte Abstimmung heilt das nicht. Die Benachrichtigung der App ersetzt die Einladung nur, wenn die Satzung das zulässt |
| Form der Abstimmung | Satzung, ggf. Wahlordnung | prüfen, ob elektronisch abgestimmt werden darf und wann geheim gewählt werden muss |
| Beurkundung | § 58 Nr. 4 BGB, Satzung | Das Protokoll wird von den in der Satzung genannten Personen unterschrieben. Das PDF ist eine Vorlage dafür |
| Information der Mitglieder | Art. 13 DSGVO | Datenschutzhinweise ergänzen: Zweck, Rechtsgrundlage, Empfänger, Speicherdauer, Rechte |
| Verzeichnis der Verarbeitungstätigkeiten | Art. 30 DSGVO | Eintrag „Veranstaltungen und Abstimmungen“; laut Aufsichtsbehörde auch für kleine Vereine Pflicht |
| Auftragsverarbeitung | Art. 28 DSGVO | Vertrag mit dem Hoster. Nutzen weitere Vereine die Installation, braucht auch jeder von ihnen einen Vertrag mit dem Betreiber |
| Datenschutzbeauftragter | § 38 BDSG | nur ab in der Regel 20 ständig mit der Verarbeitung Beschäftigten; das Modul ändert daran voraussichtlich nichts |
| Aufbewahrung | Satzung, § 147 AO, § 71 BGB | Das unterschriebene Protokoll **außerhalb der App** dauerhaft ablegen. Eine Frist speziell für Versammlungsprotokolle fand sich nicht; steuerlich bedeutsame Unterlagen sind 6 bis 10 Jahre aufzubewahren. Für Eintragungen im Vereinsregister wird eine Abschrift gebraucht |

**Zur Datenschutzseite:** In der Oberfläche von ACL CMT gibt es bisher keine Datenschutzhinweise und kein Impressum. Das betrifft die ganze Anwendung, nicht nur dieses Modul. Die Datenschutzhinweise braucht der Verein spätestens zum Start des Moduls, ob eine Impressumspflicht besteht, wurde nicht geprüft. Eine Einwilligung der Teilnehmer ist nicht vorgesehen: Die Verarbeitung dient der Mitgliedschaft (Art. 6 Abs. 1 Buchst. b DSGVO). Im Browser wird nur gespeichert, was der Dienst braucht (§ 25 Abs. 2 TDDDG).

### Was das Modul können muss

| Anforderung | Grundlage | Umsetzung | Phase |
|---|---|---|---|
| **Enthaltungen zählen nicht** | Mehrheit der *abgegebenen* Stimmen, § 32 Abs. 1 BGB; BGH, 25.01.1982, II ZR 164/81 | Prozentwerte nur aus den übrigen Stimmen, Enthaltungen als eigene Zahl. CAAVT rechnet sie ein, das wird **nicht** übernommen. Hinweis in der Hilfe, dass eine Satzung abweichen kann | 4 |
| **Befangene stimmen nicht mit** | § 34 BGB: kein Stimmrecht bei Rechtsgeschäft oder Rechtsstreit mit dem Verein | Der Admin schließt vor dem Öffnen einzelne Teilnehmer von einer Abstimmung aus, mit Vermerk im Protokoll | 4 |
| **Persönliche Stimmabgabe** | § 38 BGB | Beitritt und Stimme sind beim Arbeiten als anderer Benutzer gesperrt; Vollmachten bleiben außen vor. Die Jugendvertretung ist keine Vollmacht, sondern gibt die eine Stimme der Jugend ab. Dass das auch ein Erwachsener mit eigener Stimme darf, muss die Satzung oder Jugendordnung hergeben | 3, 4 |
| **Niemand wird ausgeschlossen** | Stimmrecht der Anwesenden ohne Gerät; das Protokoll nennt die Erschienenen | Eintragen durch den Admin, Stimmen außerhalb der App | 3, 4 |
| **Vollständiges Protokoll** | Leitfaden des Hessischen Justizministeriums | zusätzliche Angaben: Versammlungsleitung, Schriftführung, satzungsgemäße Einberufung, Tagesordnung und ob sie angekündigt war, sonstiger Verlauf. Dazu genaue Stimmenzahlen, Art der Abstimmung, ob eine Wahl angenommen wurde, Unterschriftenzeilen | 2, 5 |
| **Keine überraschende Löschung** | Nachweis der Beschlüsse | Gelöscht wird erst, wenn das endgültige Protokoll heruntergeladen oder darauf verzichtet wurde. Hinweis an Admins 14 Tage vorher. Ist die Frist ohne beides abgelaufen, bleibt die Veranstaltung und der Hinweis wird wiederholt | 5, 6 |
| **Hinweis bei Teilnahme ohne Code** | § 32 Abs. 2 BGB | Wählt der Admin „Beitritt auch aus der Liste“, weist das Formular auf Einladung und Satzung hin | 2 |
| **Datenschutzhinweise** | Art. 13 DSGVO | Adresse der Datenschutzhinweise je Verein, verlinkt vor dem Beitritt; ohne Adresse warnt die Verwaltung | 2, 3 |
| **Anonymität ehrlich beschreiben** | Satzungen mit geheimer Wahl | Die Hilfe nennt die Grenze (Vollzugriff auf den Server). Ob das für eine geheime Wahl genügt, entscheidet der Verein; im Zweifel Stimmzettel | 7 |

Für Satzungsänderungen und die Auflösung gelten Dreiviertelmehrheiten, eine Änderung des Zwecks braucht die Zustimmung aller Mitglieder (§§ 33, 41 BGB). Die App stellt deshalb kein „angenommen“ fest, sondern nur Zahlen.

### Quellen

- [§ 32](https://www.gesetze-im-internet.de/bgb/__32.html), [§ 33](https://www.gesetze-im-internet.de/bgb/__33.html), [§ 34](https://www.gesetze-im-internet.de/bgb/__34.html), [§ 38](https://www.gesetze-im-internet.de/bgb/__38.html), [§ 40](https://www.gesetze-im-internet.de/bgb/__40.html), [§ 58](https://www.gesetze-im-internet.de/bgb/__58.html), [§ 71 BGB](https://www.gesetze-im-internet.de/bgb/__71.html), [§ 147 AO](https://www.gesetze-im-internet.de/ao_1977/__147.html), [§ 38 BDSG](https://www.gesetze-im-internet.de/bdsg_2018/__38.html), [§ 25 TDDDG](https://www.gesetze-im-internet.de/ttdsg/__25.html)
- [Hessisches Ministerium der Justiz: Das Vereinsrecht](https://justizministerium.hessen.de/sites/justizministerium.hessen.de/files/2023-04/230425_vereinsrecht_online.pdf) (Enthaltungen, Beschlussfähigkeit, Inhalt des Protokolls)
- [LfDI Baden-Württemberg: Datenschutz im Verein, Praxisratgeber](https://www.baden-wuerttemberg.datenschutz.de/wp-content/uploads/2020/06/Praxisratgeber-für-Vereine.pdf) (Stand 2020: Informationspflichten, Verzeichnis, Auftragsverarbeitung, Muster)
- [BGH, II ZR 164/81](https://www.anwalt24.de/urteile/bgh/1982-01-25/ii-zr-164_81) (Enthaltungen; nur über die Zusammenfassung der Suche geprüft)
- Art. 6, 13, 28 und 30 DSGVO sowie § 41 BGB wurden nicht im Wortlaut nachgeschlagen

## Was übernommen wird und was entfällt

| CAAVT | Im Modul |
|---|---|
| Events ohne Konto, geheimer Admin-Link | entfällt, ersetzt durch das Recht |
| Beitritt mit Name und E-Mail, Geräte-Token, Einwilligung | entfällt, die Identität kommt aus der Anmeldung |
| Teilnahme-Link und QR-Code (PNG/SVG, Vollbild) | bleibt; die Bibliothek `qrcode` ist schon vorhanden |
| Live-Anwesenheitsliste | bleibt |
| Öffentliche Abstimmung (namentlich, änderbar solange offen) | bleibt |
| Anonyme Abstimmung (endgültig, nicht zuordenbar) | bleibt, für mehrere Kreuze erweitert |
| Zeitlimit nach Serverzeit, verlängerbar | bleibt (30 Sekunden bis 24 Stunden) |
| Niemand sieht Zwischenstände, auch der Admin nicht | bleibt |
| Entwürfe anlegen, bearbeiten, sortieren | bleibt |
| PDF-Protokoll de/en, vorläufig und endgültig | bleibt, neu umgesetzt mit iText |
| Löschfrist und Lösch-Job | bleibt, Frist je Verein |
| Rate Limiting, CSP, Caddy, Nitro-Proxy, SSR, eigenes Compose | entfällt, hier gilt der Betrieb von ACL CMT |
| Startseite, Impressum, Datenschutzseite, „Meine Events“ im Browser | entfällt |

## Rechte

| Aktion | Mitglied | Teilnehmer | Veranstaltungs-Admin |
|---|---|---|---|
| Liste mit Name, Termin, Ort (ohne Entwürfe) | ja | ja | ja, auch Entwürfe |
| Beitreten (nur während sie läuft) | ja | – | ja, als Mitglied |
| Beschreibung, Anzahl der Anwesenden, Abstimmungen, Ergebnisse | – | ja | ja |
| Sich abmelden | – | ja | ja |
| Abstimmen | – | wenn stimmberechtigt oder Vertretung der Jugend | nur als stimmberechtigter Teilnehmer |
| Namen zu öffentlichen Stimmen (nach dem Schließen) | – | ja | ja |
| Anwesenheitsliste, Beitrittscode, Protokoll | – | – | ja |
| Anlegen, ändern, starten, beenden, löschen, Abstimmungen verwalten | – | – | ja |
| Anwesende eintragen, als gegangen markieren, Jugendvertretung festlegen, Stimmen außerhalb der App erfassen | – | – | ja |
| Einstellungen des Moduls | – | – | ja |

- Wer ein Konto, aber keinen Eintrag in der Mitgliederliste hat (z. B. ein reiner Verwaltungszugang), kann verwalten, aber nicht beitreten (`403`).
- **Beitreten und Abstimmen sind gesperrt, während ein Admin als Mitglied oder ein Super-Admin als Verein arbeitet (`403`).** Sonst könnte ein Admin im Namen anderer abstimmen. Das ist eine neue Anforderung, die es in CAAVT nicht gab.
- Kiosk-Sitzungen erreichen das Modul nicht; die bestehende Regel in `WebSecurityConfig` schließt neue Pfade schon aus.

## Datenmodell

Migrationen ab `V4.15` (nächste freie Nummer beim Start prüfen), Row Level Security jeweils in `db/vendor/postgresql`. Alle Tabellen bekommen `tenant_id` nach den Regeln in `CLAUDE.md`. Das Präfix `club_event` verhindert Verwechslungen mit `participant` und `maintenance_defect_event`.

| Tabelle | Inhalt |
|---|---|
| `club_event` | Name, Beschreibung, Beginn, Ende (optional), Ort, Status, Beitrittsart (`CODE`/`LIST`), Beitrittscode, Beschlussfähigkeit (Art und Wert), Angaben fürs Protokoll (Leitung, Schriftführung, Einberufung, Verlauf), Jugendvertretung, Start- und Endzeitpunkt, letzte Aktivität, wann das endgültige Protokoll heruntergeladen oder darauf verzichtet wurde |
| `club_event_attendee` | Veranstaltung, Mitglied (`SET NULL` beim Löschen), Name, Status, Stimmrecht und Grund beim Beitritt, Zeitpunkt, selbst beigetreten oder eingetragen (von wem), gegangen um; eindeutig je Veranstaltung und Mitglied |
| `club_event_poll` | Position, Frage, Erläuterung, öffentlich/anonym, Status, Antwortart, Höchstzahl Kreuze, Zeitlimit, Zeitpunkte, Grund des Schließens, Beschlussfähigkeit beim Öffnen, Stimmberechtigte beim Schließen, Anzahl der Stimmzettel außerhalb der App, wann das Ergebnis festgestellt wurde |
| `club_event_poll_option` | Antworten: Art (`YES`/`NO`/`ABSTAIN`/`CUSTOM`), Text, Position, Stimmen außerhalb der App, Ergebnis |
| `club_event_public_vote` | Abstimmung, Teilnehmer, eigene Stimme oder die der Jugend, Antwort; eine Zeile je Kreuz |
| `club_event_poll_participation` | wer an einer anonymen Abstimmung teilgenommen hat, für sich oder für die Jugend, ohne Antwort und Zeitpunkt |
| `club_event_ballot` | anonyme Kreuze: zufällige id, Abstimmung, Antwort, sonst nichts |
| `club_event_poll_exclusion` | nach § 34 BGB von einer Abstimmung ausgeschlossene Teilnehmer |
| `club_event_voting_status` | stimmberechtigte Mitgliedsstatus des Vereins |
| `club_event_setting` | Löschfrist (leer = nie), Wartezeit bis zum Stimmrecht in Monaten, Alter ab dem man nicht mehr jugendlich ist (leer = keine Jugendregel), Stimme der Jugend (`JOINT` gemeinsam eine / `NONE` keine), Adresse der Datenschutzhinweise; ohne Zeile gelten 90 Tage, keine Wartezeit und keine Jugendregel |

Erweitert werden außerdem die Check-Constraints von `tenant_module`, `tenant_membership_permission` und `user_notification` (Typen, dazu `event_id` und `poll_id` mit `CASCADE`).

- **Wartezeit:** 0 bis 120 Monate ab `participant.member_since` („Mitglied seit“). Stimmberechtigt ist, wer am Tag des Beitritts `member_since` plus Wartezeit erreicht hat („heute“ aus `ClubClock`). Bei Eintritt am 31. August und sechs Monaten gilt der letzte Tag im Februar.
- **Fehlendes Eintrittsdatum:** Das Feld ist optional; der CSV-Import füllt es nicht, der Import aus Vereinsflieger schon. Mit Wartezeit gilt ein Mitglied ohne Datum als **nicht** stimmberechtigt. Damit das nicht erst in der Versammlung auffällt, nennen Einstellungen und Verwaltung die betroffenen Mitglieder mit sonst passendem Status und verweisen auf die Mitgliederliste.
- **Alter:** gerechnet am Tag des Beitritts aus dem Geburtsdatum, das in der Mitgliederliste Pflicht ist. Wer an diesem Tag Geburtstag hat und das Alter erreicht, ist nicht mehr jugendlich.
- **Begründung anzeigen:** Wer nicht abstimmen darf, sieht den Grund (Status, Wartezeit mit Datum „stimmberechtigt ab …“, fehlendes Eintrittsdatum oder „Die Jugend stimmt gemeinsam ab“ mit dem Namen der Vertretung), der Admin sieht ihn in der Anwesenheitsliste.
- **Stimmrecht:** Es wird beim Beitritt festgehalten, damit sich die Zahl der Stimmberechtigten nicht nachträglich ändert. Korrigiert der Verein danach einen Status oder ein Eintrittsdatum, prüft der Admin es mit „Stimmrecht neu prüfen“ für alle Teilnehmer neu (`409`, solange eine Abstimmung offen ist). Status werden mit `MemberStatus#key` verglichen. Die eigene Tabelle lässt die Einstellungen der Dienstpläne unberührt, die ein anderes Recht verwaltet.
- **Gelöschte Mitglieder:** Name und Stimmen bleiben bis zum Ablauf der Frist, wie bei den Planeinträgen.
- **Zeiten:** Beginn und Ende sind örtliche Zeiten des Vereins, alles andere `Instant`. „Jetzt“ kommt aus `ClubClock`.

### Stimme der Jugend

- Der Admin wählt die Vertretung je Veranstaltung aus allen Mitgliedern, vorab oder während sie läuft. Abstimmen kann sie, sobald sie auf der Anwesenheitsliste steht.
- Die Stimme der Jugend ist unabhängig vom eigenen Stimmrecht der Vertretung. Ein Jugendlicher gibt nur sie ab. **Ein stimmberechtigter Erwachsener, z. B. der Jugendleiter, gibt zwei getrennte Stimmen ab:** die eigene und die der Jugend. Sie dürfen verschieden ausfallen, und die Oberfläche fragt sie einzeln und deutlich beschriftet ab.
- Ist die Vertretung nach § 34 BGB von einer Abstimmung ausgeschlossen, gilt das für beide Stimmen. Der Admin kann vor dem Öffnen eine andere Vertretung festlegen.
- Stimmt die Vertretung ohne Smartphone ab, gehört die Stimme der Jugend zu den Stimmen außerhalb der App. Alle anderen Jugendlichen stehen auf der Anwesenheitsliste und sehen Abstimmungen und Ergebnisse, stimmen aber nicht ab.
- **Wechsel:** jederzeit möglich, außer solange eine Abstimmung offen ist (`409`). So gibt es je Abstimmung nie zwei Stimmen der Jugend. Frühere Stimmen bleiben bestehen.
- Beschlussfähigkeit: Die Jugend zählt in der Grundmenge als eine Stimme, sofern der Verein jugendliche Mitglieder hat, und als anwesend, solange die Vertretung anwesend ist. Ein stimmberechtigter Erwachsener zählt zusätzlich für sich selbst. Fehlt die Vertretung, warnt die Verwaltung.
- Im Protokoll und bei öffentlichen Stimmen steht der Name mit dem Zusatz „für die Jugend“. Anonyme Stimmen bleiben auch hier ohne Bezug.

### Anwesende ohne Smartphone

- Der Admin sucht sie in der Mitgliederliste und trägt sie ein, solange die Veranstaltung läuft. Es gelten dieselben Regeln für das Stimmrecht. Die Liste zeigt, wer selbst beigetreten ist und wer eingetragen wurde.
- **Irrtum:** Der Admin entfernt eine falsch eingetragene Person wieder, dann erscheint sie auch nicht im Protokoll. Das geht nicht (`409`), wenn sie je selbst beigetreten ist oder schon eine Abstimmung geöffnet wurde, denn dann kann sie mitgestimmt haben oder mitgezählt worden sein. Danach bleibt nur „Gegangen“.
- **Stimmen erfassen:** Sie stimmen per Handzeichen oder Stimmzettel ab. Nach dem Schließen gibt der Admin die Summe je Antwort ein, **bevor** er das digitale Ergebnis sieht. Erst dann stellt er das Ergebnis fest, und alle sehen es. Gibt es keine anwesenden Eingetragenen mit eigener Stimme oder der Stimme der Jugend, entfällt der Schritt.
- **Grenzen:** höchstens so viele Stimmzettel wie eingetragene Stimmberechtigte, die anwesend und nicht ausgeschlossen sind, plus einer, wenn die Vertretung der Jugend eingetragen wurde, und höchstens die erlaubte Zahl an Kreuzen je Stimmzettel (`400`). Ein Fehler lässt sich bis zum Ende der Veranstaltung mit Vermerk im Protokoll korrigieren.
- **Keine doppelte Stimme:** Meldet sich ein Eingetragener später doch selbst an, wird er zum normalen Teilnehmer. Während einer offenen Abstimmung gilt das erst ab der nächsten.
- **Anonymität:** Bei anonymen Abstimmungen zeigen Ergebnis und Protokoll nur die Gesamtzahlen, denn die Teilsumme weniger Stimmzettel könnte jemanden verraten. Bei öffentlichen steht die Teilsumme „außerhalb der App“ dabei, ohne Namen.
- Beenden ist erst möglich, wenn jedes Ergebnis festgestellt ist (`409`). Beim Beenden noch offene Abstimmungen mit Eingetragenen müssen deshalb vorher geschlossen werden.

### Gegangene Teilnehmer

- Teilnehmer melden sich selbst ab oder werden vom Admin als gegangen markiert, mit Uhrzeit. Sie bleiben im Protokoll, frühere Stimmen gelten weiter.
- Danach zählen sie nicht mehr zu den Anwesenden und können nicht abstimmen. Erneutes Beitreten oder Eintragen macht das rückgängig.
- Die Beschlussfähigkeit wird bei jedem Öffnen einer Abstimmung festgehalten. Als stimmberechtigt zählt, wer während der Abstimmung anwesend war.

### Anonyme Abstimmungen

Die Regeln aus ADR-006 von CAAVT gelten weiter: Teilnahme und Stimme sind getrennt gespeichert, und bei jeder Stimme werden alle Stimmzettel gemischt und mit neuen ids neu geschrieben. Hinzu kommt:

- **Mehrere Kreuze** werden einzeln und ohne Verbindung zueinander gespeichert, denn eine auffällige Kombination könnte jemanden verraten. Wie viele abgestimmt haben, ergibt sich aus der Teilnahme.
- **Datenexport des Vereins:** Er enthält sonst automatisch jede Tabelle mit `tenant_id`. Während einer offenen Abstimmung ließen sich damit Zwischenstände abrufen und mehrere Exporte vergleichen. Deshalb kommen Stimmzettel und Teilnahme in `WITHHELD_TABLES`, öffentliche Stimmen werden nur für geschlossene Abstimmungen exportiert, und das Ergebnis steht beim Schließen an der Antwort. Auch der Beitrittscode bleibt draußen.
- **Keine Spuren im Log:** Beim Abstimmen werden weder Antwort noch Person protokolliert; keine Envers-Historie für diese Tabellen.
- Unter drei Stimmen zeigt die Oberfläche wie bisher einen Hinweis auf die eingeschränkte Anonymität.

Grenze wie in CAAVT: Wer Vollzugriff auf den Datenbankserver hat und ihn laufend beobachtet, kann Stimmen trotzdem zuordnen.

## Backend

Paket `event`, API unter `/api/v1/events`, jeder Controller mit `@RequiresModule(ClubModule.EVENTS)`.

| Endpunkt | Zweck |
|---|---|
| `GET /events`, `GET /events/{id}` | Liste und Einzelansicht, Umfang je nach Rolle |
| `POST /events`, `PUT`/`DELETE /events/{id}` | anlegen, ändern, löschen |
| `POST /events/{id}/start`, `/end` | Status weiterschalten |
| `POST /events/{id}/join`, `POST /events/join` `{ code }` | beitreten aus der Liste oder mit Code |
| `POST /events/{id}/code` | Beitrittscode erneuern |
| `GET /events/{id}/attendees`, `POST …/attendees/recheck` | Anwesenheitsliste, Stimmrecht neu prüfen |
| `GET`/`POST /events/{id}/polls`, `PUT`/`DELETE …/polls/{pollId}`, `PUT …/polls/order` | Abstimmungen und Entwürfe |
| `POST …/polls/{pollId}/open`, `/extend`, `/close` | Ablauf einer Abstimmung |
| `PUT …/polls/{pollId}/vote` `{ optionIds, youth }` | abstimmen, für sich oder für die Jugend |
| `PUT …/polls/{pollId}/external-votes` `{ ballots, counts }` | Stimmen außerhalb der App erfassen und Ergebnis feststellen |
| `GET /events/{id}/candidates?search=`, `POST …/attendees` `{ participantId }` | Mitglieder suchen und als anwesend eintragen |
| `POST …/leave`, `PUT …/attendees/{attendeeId}/left` `{ left }` | sich abmelden, als gegangen markieren |
| `DELETE …/attendees/{attendeeId}` | irrtümlich Eingetragene entfernen |
| `GET …/polls/{pollId}/votes` | Namen einer öffentlichen Abstimmung, sobald das Ergebnis feststeht |
| `PUT /events/{id}/youth-representative` `{ participantId }` | Vertretung der Jugend festlegen (`400`, wenn der Verein keine gemeinsame Stimme der Jugend eingestellt hat) |
| `GET /events/{id}/stream` | Live-Signale |
| `GET /events/{id}/protocol?lang=` | PDF |
| `POST /events/{id}/protocol/saved`, `/waive` | vermerken, dass das endgültige Protokoll angekommen ist oder darauf verzichtet wird (`409` vor dem Ende) |
| `PUT …/polls/{pollId}/exclusions` `{ attendeeIds }` | Befangene ausschließen (nur im Entwurf) |
| `GET`/`PUT /events/settings` | stimmberechtigte Status, Wartezeit, Jugendregel, Löschfrist, Datenschutzhinweise |

- **Beitrittscode:** 8 gut lesbare Zeichen, jederzeit erneuerbar. Nach 20 falschen Codes wird ein Konto 15 Minuten gesperrt (`429`). Der Code steht lesbar in der Datenbank, weil der Admin ihn wiederholt anzeigt.
- **Sperren statt PostgreSQL-Sonderwege:** CAAVT nutzt `ON CONFLICT`, `DELETE … RETURNING` und verzögerte Constraints. Unsere Tests laufen auf H2, deshalb wird stattdessen die Zeile der Abstimmung gesperrt und danach normal geprüft und geschrieben. Reihenfolge der Sperren: erst Veranstaltung, dann Abstimmung. Anonymität und gleichzeitige Stimmen werden zusätzlich gegen PostgreSQL getestet (`-Ppostgres`).
- **Zeitlimit:** Ein Job schließt alle 5 Sekunden fällige Abstimmungen, je Verein mit `Tenants#forEachActive`. Verbindlich ist die Prüfung bei jeder Stimme, späte Stimmen werden also auch vorher abgelehnt.
- **Löschen:** Ein nächtlicher Job je Verein. Die Frist zählt ab dem Ende, bei nie beendeten Veranstaltungen ab dem späteren Zeitpunkt aus Termin und letzter Aktivität, damit eine geplante Veranstaltung nicht vorab verschwindet. Eine laufende wird nie gelöscht, erst muss sie jemand beenden. Beide Jobs laufen auch, wenn das Modul abgeschaltet ist.
- **Protokoll:** Kopf mit Logo und Verein wie beim Dienstplan (`PlanPdfHeader` wird dafür verallgemeinert), Termin, Ort, Beschlussfähigkeit, Anwesende, Abstimmungen mit Ergebnis und bei öffentlichen die Namen, dazu die Angaben aus [Was das Modul können muss](#was-das-modul-können-muss). Umsetzung mit dem vorhandenen iText statt einer zweiten PDF-Bibliothek. Die Schrift Noto Sans wird mitgeliefert, sonst fehlen Zeichen wie in „Łukasiewicz“. Entwürfe erscheinen nie, Zwischenstände offener Abstimmungen auch nicht.

### Live-Aktualisierung

CAAVT schickt Daten per Server-Sent Events in getrennten Kanälen für Admin und Teilnehmer. Hier sendet der Server nur Signale wie „Abstimmungen geändert“ und die Zahl der Anwesenden; den Inhalt lädt die Seite über die normale API nach. So prüft jede Abfrage Verein, Modul und Rechte neu, und über den Kanal gehen keine Namen oder Stimmen.

Risiken in diesem Projekt, in Phase 0 geprüft (Ergebnisse siehe [Phase 0](#phase-0-technische-klärung)):

1. **Datenbankverbindungen:** Die Hibernate-Sitzung bleibt bis zum Ende der Anfrage offen und behält ihre Verbindung. Ein Live-Kanal über Minuten könnte so je Teilnehmer eine Verbindung belegen und die ganze Anwendung blockieren. Der Kanal darf deshalb kein Hibernate nutzen; ein Test öffnet mehr Kanäle, als der Pool Verbindungen hat.
2. **Spring Security** prüft beim Beenden eines Kanals erneut, dann ohne Anmeldung. Das braucht eine Ausnahme für den Dispatcher-Typ `ASYNC`.
3. **nginx vor der API:** Der vorhandene nginx genügt, ein weiterer Proxy ist nicht nötig. Standardmäßig sammelt nginx Antworten, bevor er sie weitergibt, und bricht nach 60 Sekunden ohne Daten ab. Beides löst die API selbst: Sie sendet im Live-Kanal `X-Accel-Buffering: no` und alle 15 Sekunden ein Lebenszeichen. Geändert werden muss nginx nur, wenn seine Konfiguration das übersteuert (`proxy_ignore_headers X-Accel-Buffering`, `proxy_read_timeout` unter 20 Sekunden). Die `nginx.conf` im Repository liefert nur die Oberfläche aus; die Konfiguration vor der API liegt außerhalb und wird in Phase 0 geprüft. Falls nötig:

   ```nginx
   # vor dem allgemeinen Block für /api/, proxy_pass wie dort
   location ~ ^/api/v1/events/[^/]+/stream$ {
       proxy_pass http://<api>;
       proxy_buffering off;
       proxy_read_timeout 60s;
   }
   ```
4. **Entzogene Rechte:** Kanäle enden nach 5 Minuten und spätestens mit dem Token; der Browser verbindet sich neu.

**Rückfallebene:** Kommt kein Kanal zustande, lädt die Seite alle 10 Sekunden neu. Das Modul funktioniert also auch, wenn nginx nicht mitspielt.

## Oberfläche

| Seite | Inhalt |
|---|---|
| `/events` | laufende, geplante und vergangene Veranstaltungen, Feld für den Code, für Admins „Neue Veranstaltung“ |
| `/events/<id>` | Teilnehmersicht: beitreten, abstimmen, Ergebnisse |
| `/events/<id>/manage` | Verwaltung: Ablauf, QR-Code, Anwesenheit, Beschlussfähigkeit, Abstimmungen, Protokoll |
| `/events/join?club=<id>&code=<code>` | Ziel des QR-Codes |
| `/settings?tab=events` | stimmberechtigte Status, Wartezeit, Jugendregel, Löschfrist, Datenschutzhinweise |

- **Menü:** „Veranstaltungen“ als eigener Bereich neben Dienstplänen, Wartung und Betrieb. Dazu eine Kachel auf der Startseite und in `stores/user.ts` `canManageEvents`.
- **Rückkehr nach der Anmeldung:** Die Anmeldung führt heute immer zur Startseite. Wer den QR-Code ohne Sitzung scannt, muss danach beim Beitritt landen. Erlaubt sind nur Pfade der Anwendung selbst. Das nützt auch allen anderen Links.
- **Mehrere Vereine:** Der Link nennt den Verein. Die Anmeldung wählt ihn vor, und wer gerade in einem anderen Verein angemeldet ist, bekommt den Wechsel angeboten.
- **Wiederverwendung:** Die Komponenten für Abstimmungskarte, Countdown, Ergebnisse, QR-Code, Formular und Verbindungshinweis werden übernommen und auf `AppPage`, `useAPI`, `ConfirmationDialog`, i18n-Schlüssel dieses Projekts und englische Kommentare umgestellt. Die Barrierefreiheit (Live-Regionen, Tastatur, Fokus) bleibt erhalten.

## Phasen

Alle Phasen entstehen nacheinander auf dem Branch `events`, jede mit Tests, Hilfe in beiden Sprachen, README und `CLAUDE.md`. Solange das Modul aus ist, sieht kein Mitglied einen Zwischenstand.

### Phase 0: Technische Klärung
- Live-Kanal als Prototyp im vollständigen Container-Stack; die vier Risiken oben prüfen
- nginx vor der Produktions-API prüfen: Konfiguration auf die oben genannten Einstellungen durchsehen, danach den Kanal mit `curl -N` testen
- Rückkehr nach der Anmeldung umsetzen, für alle Anmeldewege

**Fertig, wenn** mehr Kanäle als Datenbankverbindungen offen sein können und feststeht, ob die Produktion live oder im 10-Sekunden-Takt aktualisiert.

**Ergebnis (2026-12-16):**

| Punkt | Ergebnis |
|---|---|
| Datenbankverbindungen | Risiko bestätigt: Bei 3 Verbindungen scheiterte der 4. Kanal. Gelöst, `LiveChannels` schließt die Hibernate-Sitzung der Anfrage. Im Container-Stack liefen 200 Kanäle bei 5 Verbindungen, normale Anfragen brauchten dabei unter 0,1 s |
| Spring Security | bestätigt und gelöst (Ausnahme für `ASYNC`) |
| Modulprüfung (neu gefunden) | Auch `ModuleInterceptor` läuft am Ende eines Kanals noch einmal, dann ohne Verein, und antwortete mit `404`. Gelöst |
| nginx | Mit Standardkonfiguration (nginx 1.31) kommen Signale sofort und Lebenszeichen alle 15 s an, das Ende nach 5 Minuten ist sauber. Ein `proxy_read_timeout` von 10 s trennt wie erwartet |
| Token, Herunterfahren | Der Kanal endet mit dem Token; die API fährt trotz offener Kanäle sofort herunter |
| Anmeldung | Rückkehr zur aufgerufenen Seite für lokale, Vereinsflieger-, Admin- und Kiosk-Anmeldung, auch über die Registrierung |
| Produktion | Der Live-Kanal funktioniert (nach der Auslieferung mit `GET /platform/live-test` geprüft): Die Seiten aktualisieren live, der 10-Sekunden-Takt bleibt Rückfallebene |

Für Phase 3: `EventSource` kann das Token nicht mitschicken, deshalb liest die Seite den Kanal mit `fetch`. Signale dürfen erst nach dem Commit gesendet werden.

### Phase 1: Modul, Recht, Menü
- `ClubModule.EVENTS`, `UserPermission.PERMISSION_EVENT_MANAGE`, Rollenhierarchie, Check-Constraints
- Modulschalter der Plattform, Rechtevergabe auf der Benutzerseite, Menü, Middleware, Hilfe-Bereich `events`

**Fertig, wenn** ein Super-Admin das Modul schalten und ein Vereins-Admin das Recht vergeben kann und beides beim Abschalten verschwindet.

**Umgesetzt (2026-12-16)**, Migration `V4.15`.

*(erledigt in Phase 7)* Vor dem Einschalten entfernen: „im Aufbau“ im Modulschalter, auf der Seite und in der Hilfe, dazu den Filter in `help/screenshots/sample-data.ts`, der das Modul aus den Hilfebildern hält.

### Phase 2: Veranstaltungen und Einstellungen
- Anlegen, ändern, veröffentlichen, starten, beenden, löschen; Termin, Ort, Beitrittsart, Beschlussfähigkeit
- Liste für Mitglieder, Verwaltungsseite
- Einstellungen: stimmberechtigte Status, Wartezeit, Jugendregel, Löschfrist, Datenschutzhinweise
- Angaben fürs Protokoll, Hinweis bei Beitritt ohne Code

**Fertig, wenn** Mitglieder veröffentlichte Veranstaltungen mit Name, Termin und Ort sehen, aber keine Entwürfe.

**Umgesetzt (2026-12-16)**, Migrationen `V4.16` und `V4.17` (Row Level Security). Für die nächsten Phasen offen:
- Tests nach Phase 3 nachgeholt: `pnpm test` und `pnpm test:e2e` vollständig. Der Lauf fand noch, dass die Anmeldeseite samt Code im Verlauf des Browsers blieb; sie wird jetzt durch die Zielseite ersetzt
- Phase 3: Beitrittscode, Jugendvertretung und die Seite `/events/<id>` für Mitglieder; die Karten der Liste führen bisher nur Veranstaltungs-Admins weiter. `VotingRights` liefert die Begründung schon mit
- Phase 4: Beenden muss offene Abstimmungen schließen
- Phase 5: Die Löschfrist wird gespeichert, aber noch nichts gelöscht (steht so in der Hilfe); Spalten für Download und Verzicht auf das Protokoll

### Phase 3: Beitritt und Anwesenheit
- Beitritt mit Code, QR-Code oder aus der Liste; Sperre beim Arbeiten als anderer Benutzer
- Live-Anwesenheitsliste, Stimmrecht nach Status, Wartezeit und Alter mit Begründung, Anzeige der Beschlussfähigkeit
- Anwesende eintragen, als gegangen markieren, Jugendvertretung festlegen

**Fertig, wenn** ein abgemeldetes Mitglied den QR-Code scannt, sich anmeldet und danach auf der Liste steht, und ein Mitglied einen Tag vor Ablauf der Wartezeit noch nicht, am Tag selbst aber stimmberechtigt ist.

**Umgesetzt (2026-12-17)**, Migrationen `V4.18` und `V4.19` (Row Level Security). Für die nächsten Phasen offen:
- *(erledigt in Phase 4)* Stimmrecht neu prüfen, Vertretung der Jugend wechseln und Beenden müssen bei offener Abstimmung `409` antworten (bisher gibt es keine). Meldet sich ein Eingetragener während einer offenen Abstimmung selbst an, darf das erst ab der nächsten gelten; bisher gilt es sofort
- *(erledigt in Phase 4)* neue Signale für Abstimmungen in `EventChannels`, auch dort ohne Inhalt
- *(entschieden und umgesetzt in Phase 4)* Irrtümlich Eingetragene lassen sich entfernen, siehe [Entscheidungen](#entscheidungen-2026-12-16)

### Phase 4: Abstimmungen
- 4a: Ja/Nein/Enthaltung, öffentlich und anonym, Entwürfe, Zeitlimit, Ergebnisse
- 4b: eigene Antworten und mehrere Kreuze
- 4c: Stimmen außerhalb der App und Feststellen des Ergebnisses
- gemeinsame Stimme der Jugend, Ausschluss Befangener, Prozentwerte ohne Enthaltungen

Das Datenmodell ist ab 4a für beides ausgelegt. Bei mehreren Kreuzen bezieht sich der Prozentwert auf die abgegebenen Stimmzettel ohne Enthaltungen, die Summe kann über 100 % liegen. Die Anwendung zählt nur aus und stellt nicht fest, ob ein Antrag angenommen ist; nötige Mehrheiten regelt die Satzung.

**Fertig, wenn** die Tests gegen PostgreSQL zeigen, dass keine anonyme Stimme zuzuordnen ist und gleichzeitige Stimmen nie doppelt zählen, und die Jugend je Abstimmung höchstens eine Stimme hat, auch nach einem Wechsel der Vertretung oder wenn ein Erwachsener für sich und die Jugend stimmt.

**Umgesetzt (2026-12-17)**, Migrationen `V4.20` und `V4.21` (Row Level Security). Beim Bauen festgelegt:
- Wer bei offener Abstimmung von Hand eingetragen ist, stimmt in dieser außerhalb der App ab, auch wenn er sich währenddessen selbst anmeldet. Wer schon digital gestimmt hat und danach eingetragen wird, bekommt keine zweite Stimme
- Das Ergebnis wird erst gespeichert, wenn es feststeht. Bei anonymen Abstimmungen wird die Teilsumme „außerhalb der App“ auch nicht gespeichert; eine Berichtigung gibt deshalb alle Zahlen neu ein
- Namen öffentlicher Abstimmungen lädt die Seite erst auf Wunsch
- Für das Beenden müssen alle Stimmen aus dem Raum eingetragen sein; die Oberfläche sperrt den Knopf und sagt, was fehlt

Für die nächsten Phasen offen:
- *(erledigt in Phase 6)* `EVENT_POLL_OPENED` beim Öffnen auslösen, beim Schließen aufräumen (`PollClosing#close`, auch durch den Job)
- Phase 7: Last beim Abstimmen messen. Jede anonyme Stimme schreibt alle Stimmzettel der Abstimmung neu

### Phase 5: Protokoll und Löschung
- Beenden schließt offene Abstimmungen und sperrt alle Änderungen
- PDF-Protokoll mit Unterschriftenzeilen, Lösch-Job erst nach Download oder Verzicht, Anzeige des Löschdatums, Regeln für den Datenexport

**Fertig, wenn** nach Ablauf der Frist und gesichertem Protokoll in keiner Tabelle eine Zeile übrig bleibt und nicht fällige Veranstaltungen unberührt sind.

**Umgesetzt (2026-12-17)**, Migration `V4.22`. Beim Bauen festgelegt:
- Als gesichert gilt das Protokoll erst, wenn die Seite die Datei erhalten hat und das meldet. Ein abgebrochener Download führt so nicht zur Löschung
- Ob ein Antrag angenommen oder eine Wahl angenommen wurde, trägt die Versammlungsleitung von Hand ein: Unter jeder Abstimmung ist dafür eine Zeile frei
- Stimmenzahl des Vereins und nötige Stimmen werden beim Beenden festgehalten, sonst änderte sich das Protokoll mit der Mitgliederliste
- Das Protokoll nennt nur Stimmrecht ja oder nein, nicht den Grund oder den Mitgliedsstatus
- Der letzte Tag der Frist bleibt noch, gelöscht wird in der Nacht danach
- Datenexport: keine weiteren Regeln nötig, die neuen Spalten enthalten nur Zeitpunkte und Zahlen

Für die nächsten Phasen offen:
- *(erledigt in Phase 6)* `EVENT_DELETION_DUE` muss auch an beendete Veranstaltungen erinnern, deren Frist ohne Protokoll abgelaufen ist, und an laufende, die niemand beendet hat

### Phase 6: Benachrichtigungen
- Typen `EVENT_PUBLISHED` und `EVENT_POLL_OPENED`; ungelesene Hinweise auf eine Abstimmung verschwinden beim Schließen
- `EVENT_DELETION_DUE` an die Veranstaltungs-Admins, 14 Tage vor der Löschung

**Umgesetzt (2026-12-18)**, Migration `V4.23`. Beim Bauen festgelegt:
- Drei Erinnerungen statt einer, weil jeweils etwas anderes zu tun ist: `EVENT_DELETION_DUE` (wird bald gelöscht), `EVENT_PROTOCOL_MISSING` (Protokoll weder gesichert noch verzichtet) und `EVENT_NOT_ENDED` (Termin vorbei, aber nicht beendet; auch bei „nie automatisch löschen“)
- Solange nichts geschieht, wird alle 14 Tage erneut erinnert, immer mit höchstens einem Eintrag je Veranstaltung. Wer sich kümmert, räumt die Erinnerung für alle ab
- Geplante Veranstaltungen und Entwürfe werden erst nach ihrem Termin angekündigt, auch bei sehr kurzer Frist
- Über eine Abstimmung wird nur benachrichtigt, wer in der Anwendung mitstimmen darf, auch die Vertretung der Jugend; nicht, wer im Raum abstimmt, ausgeschlossen oder gegangen ist. Wer erst während der Abstimmung beitritt, sieht sie auf der Seite
- Abstimmen ändert die Benachrichtigung nicht, sonst ließe sich daraus der Zeitpunkt der Stimmabgabe ablesen
- Ungelesene Hinweise auf eine Veröffentlichung verschwinden mit dem Ende der Veranstaltung
- Die Glocke fragt weiterhin einmal je Minute nach. Teilnehmer auf der Seite der Veranstaltung sehen eine Abstimmung sofort

### Phase 7: Abnahme
- Durchgängiger E2E-Test: anlegen, beitreten, eintragen, abstimmen (auch außerhalb der App und für die Jugend), beenden, Protokoll
- Last: 200 Teilnehmer gleichzeitig im Live-Kanal und beim Abstimmen
- „Erste Schritte für neue Vereine“ ergänzen, Hilfebilder aufnehmen
- Hilfe-Thema mit der Checkliste für Vereine aus [Rechtliche Anforderungen](#rechtliche-anforderungen)
- Probelauf ohne bindende Beschlüsse mit wenigen Mitgliedern, erst danach das Modul für den Verein einschalten

**Umgesetzt (2026-12-18)** bis auf den Probelauf, keine Migration:
- Durchgängiger Test im Browser (`e2e/events.spec.ts`, „Abnahme: …“, alle vier Browserprofile): Ein Veranstaltungs-Admin legt an, startet und bereitet eine Abstimmung vor, ein Mitglied tritt auf einem zweiten Gerät mit dem Code bei, der Admin trägt jemanden ohne Smartphone ein und legt die Vertretung der Jugend fest, das Mitglied stimmt für sich und die Jugend, die Stimme aus dem Raum wird eingetragen, dann wird beendet und das Protokoll heruntergeladen. Die Oberfläche läuft dabei gegen die nachgebildete API; den Ablauf über die echte API mit dem Inhalt des PDFs prüft `EventProtocolIntegrationTest#testEverythingThatBelongsIntoTheMinutes`
- Last (`EventLoadPostgresTest`, `-Ppostgres`, Datenbank-Pool wie in Produktion mit 10 Verbindungen, alles über HTTP auf einem Entwicklungsrechner): 200 Teilnehmer treten gleichzeitig bei (3,5 s für alle), öffnen ihren Live-Kanal (1,0 s) und stimmen im selben Augenblick anonym ab. Alle 200 Stimmen zählen, keine wird abgewiesen; zusammen 3,8 s, je Stimme im Mittel 1,8 s, die langsamste 3,8 s. Das Öffnen und Schließen der Abstimmung erreicht alle Kanäle in 0,2 s bzw. 0,06 s. Dass jede anonyme Stimme alle Stimmzettel neu schreibt, ist bei dieser Größe also kein Problem; die Stimmen warten aufeinander, weil jede die Abstimmung sperrt
- Hilfe: Thema „Checkliste für Vereine“ (`events/club-checklist`) mit den Punkten aus [Rechtliche Anforderungen](#rechtliche-anforderungen), darin die Grenze der anonymen Abstimmung (Vollzugriff auf den Server); „Erste Schritte für neue Vereine“ ergänzt; vier Hilfebilder
- „im Aufbau“ entfernt. Das Modul bleibt trotzdem aus, bis ein Super-Admin es für einen Verein einschaltet

Offen, nicht mehr Teil der Umsetzung:
- Probelauf im Verein ohne bindende Beschlüsse, danach das Modul einschalten
- Die Last durch nginx in Produktion ist nicht gemessen; der Live-Kanal selbst wurde dort in Phase 0 geprüft

## Tests

Neben den Tests je Phase schlagen diese bestehenden Prüfungen bei neuen Tabellen, Endpunkten oder Seiten an und müssen ergänzt werden:

- Backend: `ModulesIntegrationTest`, `ForeignIdsIntegrationTest`, `ClubReadsIntegrationTest`, `TenantEntitiesUnitTest`, `TenantColumnsUnitTest`, `RowLevelSecurityPostgresTest`, `MigrationDataPostgresTest` mit `data-current.sql`, `AbstractTwoClubsIntegrationTest`
- Frontend: `page-modules.spec.ts`, `locales.spec.ts`, `help.spec.ts`, `tests/setup.ts`, `e2e/support/mock-api.ts`

Die Testfälle aus CAAVT (Zustände, Zeitlimits, Anonymität, Protokoll) dienen als Vorlage und werden fachlich übernommen.

## Nicht enthalten (mögliche Folgearbeiten)

- Gäste und Beitritt am Kiosk-Tablet
- Vollmachten und gewichtete Stimmen
- Auswertungen in der Statistik, Trophäen, ICS-Export der Termine

## Änderungen am Plan

| Datum | Änderung |
|---|---|
| 2026-12-16 | erster Entwurf, Rückfragen eingearbeitet |
| 2026-12-16 | Annahmen bestätigt; Wartezeit bis zum Stimmrecht; rechtliche Anforderungen geprüft und eingearbeitet (Enthaltungen, Befangenheit, Protokollinhalt, Löschung, Datenschutz) |
| 2026-12-16 | Entscheidung „ohne Smartphone kein Eintrag“ geändert: Admins tragen Anwesende ein und erfassen ihre Stimmen; Teilnehmer können als gegangen markiert werden; Altersgrenze und gemeinsame Stimme der Jugend; Anforderungen an nginx geklärt |
| 2026-12-16 | Vertretung der Jugend kann jedes Mitglied sein, auch ein Erwachsener mit eigener Stimme; Status und Wartezeit der Vertretung werden nicht geprüft |
| 2026-12-16 | Phase 0: Ergebnisse eingetragen; fünftes Risiko (Modulprüfung am Kanalende) gefunden und behoben; ein Branch `events` für alle Phasen |
| 2026-12-16 | Produktion gemessen: Live-Kanal funktioniert. Phase 1 umgesetzt |
| 2026-12-16 | Phase 2 umgesetzt. Abweichungen: Spalten für Code, Jugendvertretung und Protokoll-Download kommen mit den Phasen, die sie brauchen. Eine laufende Veranstaltung lässt sich nicht löschen, sie muss erst beendet werden. Veröffentlichen, Starten und Beenden lassen sich nicht zurücknehmen |
| 2026-12-17 | Phase 3 umgesetzt. Abweichungen: Der QR-Code öffnet den Beitritt mit ausgefülltem Code, beigetreten wird mit einem Tippen, weil davor die Datenschutzhinweise verlinkt sein müssen (`GET /events/join`). Drei Live-Kanäle statt zwei (Mitglied, Teilnehmer, Admin); die Zahl der Anwesenden steht im Signal, damit nicht jedes Gerät bei jedem Beitritt nachlädt. QR-Code nur als PNG zum Herunterladen. Der Beitrittscode wird beim Anlegen vergeben und beim Beenden gelöscht |
| 2026-12-17 | Phase 4 umgesetzt, dazu das Entfernen irrtümlich Eingetragener. Abweichungen: Das Feststellen des Ergebnisses ist kein eigener Schritt, sondern geschieht mit dem Eintragen der Stimmen aus dem Raum, ohne solche Stimmen sofort beim Schließen. Signale `polls` für Teilnehmer und Admins, `voted` nur für Admins |
| 2026-12-17 | Phase 5 umgesetzt. Abweichungen: Laufende Veranstaltungen löscht der Job nie, weil sonst Beschlüsse ohne endgültiges Protokoll verloren gingen; der Plan wollte sie nach Termin und letzter Aktivität löschen. Der Download gilt erst mit einer eigenen Meldung der Seite als erfolgt |
| 2026-12-18 | Phase 6 umgesetzt. Abweichung: drei Arten von Erinnerungen an die Veranstaltungs-Admins statt einer, alle 14 Tage wiederholt, bis sich jemand kümmert |
| 2026-12-18 | Phase 7 umgesetzt bis auf den Probelauf im Verein. Last mit 200 Teilnehmern gemessen; der durchgängige Browsertest läuft gegen die nachgebildete API, der Ablauf gegen die echte API ist im Test des Protokolls |
| 2026-12-18 | Entwurf von Veranstaltungen entfernt: Eine gespeicherte Veranstaltung ist geplant, Mitglieder sehen sie und werden benachrichtigt (`EVENT_PUBLISHED` behält seinen Namen). `V4.24` macht vorhandene Entwürfe ohne Benachrichtigung zu geplanten Veranstaltungen |
| 2026-12-18 | Anträge: als Link und/oder Datei mit Antragstellern (Mitglieder oder freie Namen), Abstimmungen verweisen auf einen Antrag, der danach gesperrt ist; im Protokoll und im Datenexport (`V4.26`, `V4.27`). Trophäe „Wake up Sheeple“ für den eigenen Beitritt (`V4.25`) |
