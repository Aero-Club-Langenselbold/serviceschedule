# Umsetzungsplan: Fliegerlager, Fly-Ins und Feste im Modul „Veranstaltungen“

Stand: 2026-12-28. **Status: alle fünf Phasen umgesetzt auf dem Branch `activities`, der Probelauf im Verein steht aus.**

Neben den Versammlungen (Anwesenheit, Abstimmungen, Protokoll) soll es Aktivitäten geben: Veranstaltungen mit Organisatoren, Einladungen, Anmeldungen und einem Kanban-Board, das den Code der Wartungsaufgaben mitbenutzt.

> Vor jeder Phase den Plan gegen den aktuellen Code prüfen und Abweichungen unter [Änderungen am Plan](#änderungen-am-plan) eintragen.

## Entscheidungen (2026-12-18, ergänzt 2026-12-28)

| Thema | Entscheidung |
|---|---|
| Arten | Eine Veranstaltung ist eine Versammlung (`MEETING`, alles wie bisher) oder eine Aktivität (`ACTIVITY`). Die Art steht nach dem Anlegen fest. Alle bestehenden sind Versammlungen |
| Typen | „Fliegerlager“, „Fly-In“, „Fest“ usw. pflegt der Verein in den Einstellungen, sie stehen nicht im Code |
| Organisatoren | Der Veranstaltungs-Admin benennt sie je Aktivität. Sie verwalten nur diese, ohne vereinsweites Recht |
| Sichtbarkeit | Alle Mitglieder sehen Name, Termin, Ort und Beschreibung einer Aktivität |
| Teilnahme | Einladen mit Zusage, „vielleicht“ oder Absage. Hinzufügen gilt als Zusage. Selbst anmelden ist je Aktivität einstellbar |
| Board | Offen/In Arbeit/Erledigt, Checkliste, Notizen, Frist, Dokumentlinks, Verlauf und Duplizieren wie in der Wartung; zusätzlich Zuständige und eigene Vorlagen; keine Abnahme |
| Aufgabenbereiche | Wie in der Wartung mit Farbe und Reihenfolge, aber eine eigene Liste, die Veranstaltungs-Admins pflegen (2026-12-28) |
| Reihenfolge der Aufgaben | Voraussetzungen zwischen Aufgaben und zwischen Vorlagen wie in der Wartung (2026-12-28) |
| WhatsApp | Die vier Benachrichtigungen der Aktivitäten gehen auch per WhatsApp, alle anderen zu Veranstaltungen weiterhin nur in die App (2026-12-28) |

### Bestätigte Annahmen

Die ersten drei wirken auf Datenmodell und Rechte und sind am 2026-12-28 bestätigt worden. Die übrigen gelten, bis der Verein etwas anderes entscheidet.

1. **Zuständige:** nur Organisatoren, weil andere das Board nicht sehen.
2. **Kein Starten und Beenden:** Der Status folgt dem Datum. Das Board bleibt danach für Abbau und Abrechnung offen. Aktivitäten lassen sich absagen.
3. **Begleitpersonen:** nur als Anzahl je Anmeldung. Externe Gäste werden nicht erfasst, sie bräuchten öffentliche Seiten und ein eigenes Datenschutzkonzept.
4. **Namen der Teilnehmer:** sehen Organisatoren und wer zugesagt oder „vielleicht“ geantwortet hat. Andere sehen nur die Anzahl.
5. **Anmeldeschluss und Höchstzahl:** beide optional, ohne Warteliste.
6. **Löschfrist:** eigene Frist für Aktivitäten, Voreinstellung „nie“, damit das Board vom Vorjahr erhalten bleibt.
7. **Kopieren einer ganzen Aktivität samt Board:** vorerst nicht.

## Rechte

| Aktion | Mitglied | Organisator dieser Aktivität | Veranstaltungs-Admin |
|---|---|---|---|
| Name, Termin, Ort, Beschreibung, Anzahl der Teilnehmer | ja | ja | ja |
| Auf eine Einladung antworten, sich selbst anmelden (falls erlaubt) | ja | ja | ja |
| Namen der Organisatoren | ja | ja | ja |
| Namen der Teilnehmer | nur Zugesagte und „vielleicht“ | ja | ja |
| Details ändern, absagen, einladen, hinzufügen, entfernen | – | ja | ja |
| Board sehen, Aufgaben anlegen, bearbeiten, zuweisen, löschen, Vorlagen übernehmen | – | ja | ja |
| Anlegen, löschen, Organisatoren benennen | – | – | ja |
| Typen, Aufgabenbereiche, Vorlagen und Löschfrist pflegen | – | – | ja |

- Vereins-Admins haben das Recht `PERMISSION_EVENT_MANAGE` automatisch.
- `EventController` verlangt das Recht heute für die ganze Klasse. Endpunkte der Aktivitäten prüfen stattdessen je Veranstaltung (`EventAccess#canOrganize(eventId, user)`). Die Endpunkte der Versammlungen bleiben unverändert.
- Organisator kann nur werden, wer ein Konto mit aktiver Mitgliedschaft hat. Endet die Mitgliedschaft, entfallen Organisation und Zuständigkeiten, auch falls die Person später zurückkommt.
- Antworten und Anmelden sind gesperrt, während jemand als anderes Mitglied oder als Verein arbeitet (`403`, wie beim Beitritt).
- Kiosk-Sitzungen erreichen `/events` weiterhin nicht.

## Verhalten

### Versammlungen und Aktivitäten trennen

- Beitrittscode, Beitritt, Anwesenheit, Anträge, Abstimmungen, Protokoll, Starten und Beenden antworten für eine Aktivität mit `409`. Umgekehrt gilt dasselbe für Einladungen, Organisatoren, Absage und Board einer Versammlung. Eine Aktivität bekommt keinen Beitrittscode.
- Der Status einer Aktivität wird aus Beginn und Ende mit `ClubClock` berechnet und nicht gespeichert. Ohne Ende gilt sie bis zum Ablauf des ersten Tages als laufend.
- Absagen ist endgültig: Anmeldungen schließen, alle mit Zusage, „vielleicht“ oder offener Einladung werden benachrichtigt. Das Board bleibt nutzbar.

### Teilnahme

- Zustände: `INVITED`, `ACCEPTED`, `MAYBE`, `DECLINED`.
- Einladen einzeln, nach Mitgliedsstatus oder alle. Wer schon eingetragen ist, behält seine Antwort und bekommt keine zweite Nachricht.
- Antworten lassen sich bis zum Anmeldeschluss ändern, ohne Anmeldeschluss bis zum Beginn. Organisatoren können danach noch eintragen und korrigieren.
- Die Höchstzahl zählt Zusagen samt Begleitpersonen. Ist sie erreicht, antworten weitere Zusagen mit `409`; auch Organisatoren müssen sie erst erhöhen. Für die Prüfung wird die Veranstaltung gesperrt (`findForUpdate`), damit zwei gleichzeitige Zusagen den letzten Platz nicht doppelt belegen.
- Mitglieder ohne Konto können eingetragen werden, erhalten aber keine Nachricht. Die App verschickt keine E-Mails; die Oberfläche weist darauf hin, wie viele Eingeladene noch nie angemeldet waren.
- Organisatoren ohne weiteres Recht sehen in der Mitgliedersuche nur Namen, keinen Mitgliedsstatus und keine E-Mail-Adresse.

### Benachrichtigungen

| Typ | An wen |
|---|---|
| `EVENT_INVITED` | Eingeladene und Hinzugefügte |
| `EVENT_ORGANIZER_ADDED` | neue Organisatoren |
| `EVENT_CANCELLED` | Zugesagte, „vielleicht“ und Eingeladene |
| `EVENT_TASK_ASSIGNED` | neue Zuständige, Klick öffnet die Aufgabe |

- Wer die Aktion auslöst, bekommt selbst keine Nachricht. Wird sie zurückgenommen, verschwindet die ungelesene Nachricht.
- `EVENT_PUBLISHED` an alle Mitglieder bleibt den Versammlungen vorbehalten.

### Board

- Ein Board je Aktivität. Aufgabenbereiche (z. B. Verpflegung, Flugbetrieb) sind dieselbe Entität wie in der Wartung, getrennt durch `scope`. Filter nach Bereich und „Meine Aufgaben“ stehen in der URL.
- Voraussetzungen gibt es nur zwischen Aufgaben derselben Aktivität; eine Aufgabe ist gesperrt, solange eine davon nicht erledigt ist.
- Löschen einer Aufgabe schreibt keinen Logbucheintrag, das Logbuch gehört zu den Geräten.
- Eine Kopie übernimmt die Zuständigen nicht.
- Es entfallen Schwierigkeitsgrad, Werkstattzeitraum, Mangel, Material und Abnahme. Trophäen der Wartung gibt es für Event-Aufgaben nicht.
- Alle Organisatoren sehen Änderungen live. Das neue Signal `tasks` geht nur an einen eigenen Kanal für Organisatoren, nicht an Mitglieder.

### Löschen

- `EventRetention` bekommt einen Zweig für Aktivitäten: Frist ab Ende oder letzter Änderung (auch am Board), kein Protokoll nötig. `EVENT_DELETION_DUE` geht 14 Tage vorher wie bisher an die Veranstaltungs-Admins.
- `EVENT_NOT_ENDED` und `EVENT_PROTOCOL_MISSING` gelten nur für Versammlungen.

## Datenmodell

Migrationen ab `V4.61`. Neue Tabellen bekommen `tenant_id` mit Fremdschlüssel und Index sowie Row Level Security in `db/vendor/postgresql` nach den Regeln in `CLAUDE.md`.

| Tabelle | Änderung |
|---|---|
| `club_event` | `kind` (`MEETING`/`ACTIVITY`, Bestand `MEETING`), `type_id` (`SET NULL`), `cancelled_at`, `self_registration`, `registration_until` (Tag), `max_participants` |
| `club_event_type` (neu) | Name (eindeutig je Verein ohne Groß-/Kleinschreibung), Position. Startwerte Fliegerlager, Fly-In, Fest per Migration für bestehende Vereine und in `new-club.sql` für neue |
| `club_event_organizer` (neu) | Veranstaltung und Konto, eindeutig, beides `CASCADE` |
| `club_event_registration` (neu) | Veranstaltung und Mitglied (eindeutig, beides `CASCADE`), Status, Begleitpersonen (0–20), eingeladen am (leer = selbst angemeldet), Zeitpunkt der Antwort |
| `club_event_setting` | `activity_retention_days` (leer = nie) |
| `maintenance_task` | `event_id` (`CASCADE`); `aircraft_id` und `skill_level` werden optional |
| `maintenance_task_assignee` (neu) | Aufgabe und Konto, wie `maintenance_defect_assignee` |
| `maintenance_task_category` | `scope` (`EQUIPMENT`/`EVENT`, Bestand `EQUIPMENT`), Name eindeutig je Verein und `scope` |
| `maintenance_template` | `scope` (`EQUIPMENT`/`EVENT`, Bestand `EQUIPMENT`); `category` und `skill_level` werden optional |
| `maintenance_template_event_type` (neu) | Typen, zu denen eine Event-Vorlage passt; ohne Eintrag zu allen |
| `user_notification` | neue Typen im Check-Constraint, `task_id` (`CASCADE`) |

Prüfregeln in der Datenbank:

- Aufgabe: genau eines von `aircraft_id` und `event_id`. Mit Flugzeug ist `skill_level` Pflicht; mit Event sind `skill_level`, `workshop_slot_id`, `defect_id` und `signed_at` leer.
- Vorlage: `category` und `skill_level` sind für `EQUIPMENT` Pflicht und für `EVENT` leer.
- Dass das Event einer Aufgabe eine Aktivität ist, prüft der Service, weil es eine andere Tabelle betrifft.

Anmeldungen stehen bewusst nicht in `club_event_attendee`: Dort hängen Stimmrecht und Nachweis der Versammlung daran. Die Tabellen behalten das Präfix `maintenance_`, so wie `maintenance_aircraft` auch Fahrzeuge enthält.

## Wiederverwendung des Wartungscodes

### Backend

- `TaskWorkflow` (neu, aus `MaintenanceTaskService` herausgelöst): Statuswechsel, Checkliste, Notizen, Verlauf, Dokumente und Duplizieren. Rechte prüft der Aufrufer; Trophäen gibt es nur für Aufgaben an Geräten.
- `MaintenanceTaskService` behält Flugzeug, Werkstatt, Mangel, Material und Abnahme.
- `EventTaskService` ergänzt Zuständige und die Rechte der Organisatoren. Er braucht das Modul `MAINTENANCE` nicht, nur `EVENTS`.
- Die Vorlagen nutzen dieselbe Entität; jede Seite liest nur ihren `scope`.

### Oberfläche

- `components/board/kanban.vue` (neu, aus `pages/maintenance/[id].vue`): Spalten, Karten, Drag & Drop. Filter und zusätzliche Angaben der Karte kommen von der Seite.
- `task-detail.vue` und `task-form.vue` bekommen den API-Pfad und die verfügbaren Funktionen (Grad, Mangel, Material, Abnahme, Zuständige) als Eigenschaften.
- `document-links.vue` wird unverändert genutzt.

### Trennung der Aufgaben

**Das ist das größte Risiko.** `/maintenance/tasks/{id}` ist für jedes Mitglied und für Kiosk-Sitzungen offen. Deshalb lädt jede Seite Aufgaben nur über eine eigene Abfrage:

- Die Wartung liefert für Event-Aufgaben `404`, bei allen Lese- und Schreibwegen.
- `/events/{eventId}/tasks/{id}` liefert `404` für Wartungsaufgaben und für Aufgaben einer anderen Veranstaltung.
- Dasselbe gilt für Vorlagen, Aufgabenbereiche und Voraussetzungen. Der Import in ein Flugzeug nimmt keine Event-Vorlage an.
- Die Wartungsstatistik schließt Event-Aufgaben aus.

## API

Alles unter `/events`, Modul `EVENTS`.

| Endpunkt | Zweck |
|---|---|
| `GET`/`POST /events`, `GET`/`PUT /events/{id}` | um Art, Typ und die Felder der Aktivität erweitert |
| `POST /events/{id}/cancel` | absagen |
| `PUT /events/{id}/organizers` | Organisatoren ersetzen |
| `GET /events/{id}/registrations` | Teilnehmer, gefiltert nach Recht |
| `PUT`/`DELETE /events/{id}/registrations/me` | eigene Antwort und Begleitpersonen; Selbstanmeldung zurückziehen |
| `POST /events/{id}/invitations` | Mitglieder, Status oder alle einladen |
| `POST`/`PUT`/`DELETE /events/{id}/registrations[/{registrationId}]` | hinzufügen, korrigieren, entfernen |
| `/events/{id}/tasks/**` | wie `/maintenance/tasks/**`, ohne Material und Abnahme |
| `POST /events/{id}/import-templates` | gewählte Vorlagen übernehmen |
| `GET /events/{id}/task-templates` | Vorlagen, die zum Typ passen |
| `/events/task-templates/**`, `/events/task-categories/**`, `GET`/`PUT /events/types` | Vorlagen, Aufgabenbereiche und Typen |

Ein neues Feld der Veranstaltung muss auch in `eventInput` (`useEvents.ts`), sonst geht es beim Speichern der Versammlungsangaben verloren.

## Seiten

- `pages/events/index.vue`: gemeinsame Liste mit Filter nach Art, Typ als Badge und eigener Antwort. „Neu“ fragt zuerst nach der Art.
- `pages/events/[id]/index.vue`: zeigt je nach Art die heutige Ansicht oder Beschreibung, Antwort und Teilnehmer.
- `pages/events/[id]/manage.vue`: für Versammlungen unverändert; für Aktivitäten Details, Organisatoren und Teilnehmer. Die Middleware `event-admin` lässt künftig auch Organisatoren dieser Aktivität zu.
- `pages/events/[id]/board.vue` (neu): das Board, geöffnete Aufgabe unter `?task=`.
- `pages/events/templates.vue` (neu): Vorlagen und Aufgabenbereiche für Veranstaltungs-Admins.
- Einstellungen, Tab „Veranstaltungen“: Typen und Löschfrist für Aktivitäten.

## Phasen

Jede Phase ist für sich lauffähig. Zu jeder gehören Übersetzungen, Hilfe in beiden Sprachen mit neuen Bildern und `CLAUDE.md`. Das README beschreibt nur Start und Einrichtung und bleibt unverändert.

### Phase 1: Board herauslösen

- `TaskWorkflow` und `board/kanban.vue` herauslösen, Detail und Formular parametrieren.
- Keine Migration, kein neues Verhalten.
- **Fertig, wenn** alle Wartungstests ohne Änderung an ihren Erwartungen grün sind.

### Phase 2: Arten, Typen und Organisatoren

- Migrationen für Art, Typen, Organisatoren und Frist; `EventAccess`, Sperren zwischen den Arten, berechneter Status, Absage, Löschregel.
- Formular, Liste, Verwaltung und Einstellungen.
- **Fertig, wenn** ein Organisator ohne Recht nur seine Aktivität ändern kann und alle Tests der Versammlungen weiter grün sind.

### Phase 3: Teilnahme

- Einladungen, Antworten, Selbstanmeldung, Begleitpersonen, Anmeldeschluss, Höchstzahl und Benachrichtigungen.
- **Fertig, wenn** zwei gleichzeitige Zusagen den letzten Platz nur einmal vergeben und kein Mitglied ohne Berechtigung Namen sieht.

### Phase 4: Event-Board

- Migration der Aufgaben, `EventTaskService`, Zuständige, Bereiche, Live-Signal, Seite des Boards.
- **Fertig, wenn** die Trennung der Aufgaben in beide Richtungen für jeden Endpunkt getestet ist.

### Phase 5: Vorlagen und Abnahme

- Vorlagen mit Typ, Bereich und Reihenfolge, Import, Gesamttest mit zwei Geräten: anlegen, Organisator benennen, einladen, zusagen, Aufgabe zuweisen und erledigen, absagen.
- **Fertig, wenn** der Gesamttest läuft. Danach folgt der Probelauf im Verein.

## Tests

- **Backend:** Integrationstests je Phase. `ForeignIdsIntegrationTest` um jeden neuen Pfad und jede Referenz erweitern, Daten der neuen Tabellen in `AbstractTwoClubsIntegrationTest`.
- **Postgres** (`-Ppostgres`): Migration der bestehenden Veranstaltungen, Aufgaben und Vorlagen in `MigrationDataPostgresTest`, neue Zeilen in `data-current.sql`, Row Level Security, Löschung ohne Reste, gleichzeitige Zusagen.
- **Oberfläche:** Vitest für das Board mit beiden Ausprägungen, Antworten und Formulare; `pnpm test:e2e:changed`.
- **Export:** Neue Tabellen landen automatisch im Datenexport. Prüfen, dass keine Spalte ein Geheimnis enthält.

## Nicht enthalten

Externe Gäste und öffentliche Seiten, Warteliste, E-Mails, Kosten und Zahlungen, Schichtpläne für Helfer, Material aus dem Inventar, Kopieren ganzer Aktivitäten, Kalenderexport.

## Änderungen am Plan

### 2026-12-28: Abgleich mit dem Code vor Phase 1

Seit dem Plan sind in der Wartung und bei den Benachrichtigungen Funktionen dazugekommen:

- **Aufgabenbereiche** (`V4.30`): ersetzen das geplante Freitextfeld `area`. Eigene Liste je `scope`.
- **Reihenfolge der Aufgaben und Vorlagen** (`V4.52`, `V4.54`): „wie in der Wartung“ schließt sie jetzt ein.
- **WhatsApp** (`V4.58`): nahm Veranstaltungen bisher aus. Die Nachrichten der Aktivitäten richten sich an einzelne Personen und gehen mit.
- **Logbuch bei gelöschten Aufgaben** (`V4.33`): nur für Geräte.
- **Rollen auf der Startseite:** Organisator ist keine Rolle im Verein und wird dort nicht genannt.
- **README** enthält keine Bedienung mehr, das übernimmt die Hilfe. „Erste Schritte“ wird mit angepasst.
- **Migrationen** beginnen bei `V4.61` statt `V4.30`.
- Ergänzt: Alle Mitglieder sehen, wer eine Aktivität organisiert, damit sie wissen, wen sie fragen können.

### 2026-12-28: Abweichungen und Festlegungen bei der Umsetzung

- **Organisatoren:** Zur Wahl steht nur, wer sich schon einmal angemeldet hat. Sonst könnte ein Konto benannt werden, das noch niemandem nachweislich gehört. Wer wegfällt, verliert auch seine Aufgaben auf dem Board.
- **Teilnehmerliste:** `GET /events/{id}/registrations` antwortet ohne Recht auf die Namen mit `403`, die Anzahl steht in der Aktivität.
- **Hinzufügen** geht nur als Zusage. Danach lässt sich die Antwort ändern.
- **Einladen nach Status:** Organisatoren sehen dafür die Namen der Mitgliedsstatus, aber nicht, wer welchen hat.
- **Höchstzahl:** Sie darf unter die Zahl der Zusagen gesenkt werden. Bestehende Zusagen bleiben, neue sind gesperrt.
- **Typ löschen:** Vorlagen, die nur für diesen Typ galten, passen danach zu jeder Aktivität.
- **Formular:** Beim Anlegen muss die Art gewählt werden, es ist keine vorausgewählt.
- **Einstellungen:** Die Typen haben einen eigenen Bereich mit eigenem Speichern-Knopf, die Löschfrist steht bei „Datenschutz“.
- **Oberfläche:** Auch die Liste der Vorlagen ist herausgelöst (`components/maintenance/template-list.vue`).
