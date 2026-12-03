# Aktionsplan: Mandantenfähigkeit (Vereine)

Stand: 2026-12-03 – Planung, noch nichts umgesetzt.

Ziel: Mehrere Vereine nutzen eine Installation. Jeder Verein pflegt eigene Benutzer, Einstellungen und Branding und kann nicht auf Daten anderer Vereine zugreifen.

> **Hinweis:** Vor der Umsetzung sind noch Anpassungen geplant, die Vorbedingungen ändern oder schon auf die Mandantenfähigkeit einzahlen. Vor dem Start jeder Phase gegen den aktuellen Code prüfen (Tabellenliste, Flags, Settings-Keys, Endpunkte) und Abschnitt [Vorarbeiten und Änderungen am Plan](#vorarbeiten-und-änderungen-am-plan) pflegen.

## Entscheidungen

| Thema | Entscheidung |
|---|---|
| Trennung der Daten | eine Datenbank, ein Schema, `tenant_id`-Spalte; zusätzlich Postgres Row Level Security (RLS) als zweite Sicherung |
| Erkennung des Vereins | aus dem Benutzerkonto: der aktive Verein steht im JWT (Claim `tenant`) |
| Konten | ein Konto (E-Mail) kann Mitglied in mehreren Vereinen sein; Rollen, Rechte und Kiosk-PIN gelten je Mitgliedschaft |
| Vereinswahl (lokaler Login) | nach dem Login wählen (bei nur einem Verein direkt hinein), Wechsel im Kontomenü stellt ein neues JWT aus; letzter Verein wird auf dem Gerät gemerkt |
| Vereinswahl (VF-Login) | Verein **vor** dem Login wählen, Anmeldung gegen den Vereinsflieger dieses Vereins |
| Kiosk | Verein wird beim Kiosk-Login gewählt und im `localStorage` gemerkt |
| Vereinsflieger | Zugangsdaten je Verein, VF-Login je Verein ein- und ausschaltbar |
| Vereinsübergreifend geteilt | Trophäen-Katalog (Code), Bug-/Feature-Wünsche, FF4j-Flags, Feiertags-Stammdaten (Land/Bundesland wählt jeder Verein) |
| Branding je Verein | Logo, Name und Kurzname, Primärfarbe (feste Palette), Favicon |
| Module | Plattform-Admin schaltet Module je Verein frei; Alarm nur bei Aero-Club Langenselbold |
| Plattform-Admin | neue globale Rolle; verwaltet Vereine, darf als Verein arbeiten (Impersonation), jeder Zugriff wird protokolliert |
| Bestand | alle vorhandenen Daten gehören dem Aero-Club Langenselbold, alle Benutzer werden dessen Mitglieder mit ihren bisherigen Rollen/Rechten |
| Lebenszyklus | Vereine können (mit Karenzzeit) gelöscht werden; Datenexport je Verein |

### Aufgelöste Widersprüche

- `vfLoginFeature`, `securityQuestionFeature` und `achievementsFeature` sind heute globale FF4j-Flags. Da VF und Module je Verein schaltbar sein sollen, werden sie zu Vereinseinstellungen (`tenant_vf_config`) bzw. Modulen (`tenant_module`). FF4j bleibt nur für Flags, die wirklich für alle gelten.

### Offene Punkte

- **Globale Bug-/Feature-Wünsche:** Heute schließt/lehnt `ROLE_ADMIN` ab – künftig wäre das ein Vereins-Admin, der über Wünsche anderer Vereine entscheidet. Vorschlag: Schließen/Ablehnen nur durch den Plattform-Admin, als Autor wird zusätzlich der Verein angezeigt.
- **Zeitzone:** bleibt `schedule.calendar.timezone` global, oder je Verein einstellbar?

## Ausgangslage (Stand 2026-12-03)

- Keine Tabelle hat einen Vereinsbezug. `auth_user.username` ist global eindeutig, Rollen (`auth_user_roles`), Rechte (`auth_user_permissions`) und Kiosk-PIN (`auth_user.kiosk_pin`) hängen am Benutzer.
- Envers-Auditing mit `_aud`-Tabellen und `revinfo`.
- Einzelzeilen-Einstellungen: `common_settings` (Keys `min_participation_count`, `security_feature_question`, `security_feature_answer`, `alarm_password`), `selected_state`, `winch_book_setting` (id `winch-book`).
- VF-Zugangsdaten global in `application.properties` (`vf.api.url`, `vf.api.key`).
- FF4j-Flags: `vfLoginFeature`, `securityQuestionFeature`, `achievementsFeature`.
- Alarmanlage meldet sich per Header `X-Alarm-Passphrase` (`AlarmPassphraseFilter`, Wert aus `common_settings`).
- Logo statisch in `schedule-ui/assets/logo.png`, Farben statisch in `app.config.ts`.
- Geplante Jobs: `UserCleanupJob`.
- 2 native Queries (`nativeQuery = true`).

## Phase 1 – Datenmodell (Flyway `V4.x`)

1. **Neue Tabellen**
   - `tenant`: id, `slug` (eindeutig), name, short_name, Status `ACTIVE`/`DISABLED`/`DELETION_PENDING` (Check-Constraint), `deletion_due_at`.
   - `tenant_branding`: Logo und Favicon als `bytea` mit Content-Type, `primary_color` (Check-Constraint auf eine feste Palette, damit Kontraste stimmen).
   - `tenant_module`: (tenant_id, module) eindeutig, Check-Constraint auf `SCHEDULE`, `MAINTENANCE`, `OPERATIONS`, `WINCH`, `LOGBOOK`, `ALARM`, `ACHIEVEMENTS`, `STATISTICS`.
   - `tenant_vf_config`: url, Appkey (verschlüsselt, Schlüssel aus der Umgebung), Club-ID, `login_enabled`, `security_question_enabled`.
   - `tenant_membership`: (tenant_id, user_id) eindeutig, `kiosk_pin`, `display_name`, `deleted_at`; darunter `tenant_membership_role` und `tenant_membership_permission` (Check-Constraints wie heute).
   - `platform_audit_log`: Plattform-Admin, Verein, Methode, Pfad, Zeitpunkt.
2. **`auth_user` wird globale Identität:** E-Mail, Passwort, `deleted_at` und die neue globale Rolle `ROLE_PLATFORM_ADMIN`. Rollen, Rechte und PIN ziehen in die Mitgliedschaft um.
3. **`tenant_id` (NOT NULL, FK auf `tenant` mit `ON DELETE CASCADE`, Index) an jede Vereinstabelle** – auch an Kindtabellen und `_aud`-Tabellen, damit RLS-Policies einheitlich sind und native Queries abgedeckt werden.
   - Betroffen: `participant*`, `service*`, `plan*`, `date_participant_availability`, `common_settings`, `selected_state`, alle `maintenance_*`, `operations_*`, `winch_*`, `alarm`, `alarm_device_status`, `user_notification`, `user_achievement`.
   - **Nicht** betroffen: `country`, `state`, `holiday`, `state_holiday`, `request`, `request_comment`, `revinfo`, FF4j-Tabellen, `auth_user`, `auth_role`.
4. **Eindeutigkeiten je Verein:** z. B. `winch_day.date`, Seil- und Störungstypnamen, `operations_checklist (aircraft_id, kind, checklist_date)`, `common_settings.key`, `user_achievement (tenant_id, user_id, achievement_key)`. `winch_book_setting` und `selected_state` werden zu einer Zeile je Verein.
5. **Bestandsmigration:**
   - Verein „Aero-Club Langenselbold“ mit fester ID anlegen und alle Zeilen damit befüllen.
   - Jedem Benutzer eine Mitgliedschaft mit seinen bisherigen Rollen, Rechten und PIN geben.
   - Alle Module aktivieren, `ALARM` nur hier.
   - Bisherige `vf.*`-Properties und Flag-Zustände in `tenant_vf_config` übernehmen.
   - Ablauf je Tabelle: Spalte nullable anlegen → befüllen → NOT NULL. Muss auf Postgres und H2 laufen; Entity-Mappings passend halten (Tests erzeugen das Schema per Hibernate).
6. **RLS nur für Postgres:** herstellerspezifischer Ordner (`spring.flyway.locations=classpath:db/migration,classpath:db/vendor/{vendor}`).
   - `ENABLE` und `FORCE ROW LEVEL SECURITY`, Policy `tenant_id = current_setting('app.tenant_id')`.
   - Die Anwendung nutzt eine DB-Rolle, der die Tabellen nicht gehören; Flyway läuft als Eigentümer.

## Phase 2 – Backend-Grundlagen

1. **Vereinsbasis für Entities:** `AbstractTenantEntity extends AbstractPersistentEntity` mit Hibernate `@TenantId` (automatischer Filter, Spalte wird beim Speichern gesetzt). `CurrentTenantIdentifierResolver` liest aus einem `TenantContext`. Ein ArchUnit-Test stellt sicher, dass jede Entity der Vereinspakete davon erbt.
2. **`TenantContext`** wird im `AuthTokenFilter` aus dem JWT gesetzt. Rollen und Rechte werden bei jeder Anfrage aus der Mitgliedschaft gelesen (Änderungen wirken sofort). Gelöschte Mitgliedschaft oder deaktivierter Verein → `403`.
3. **RLS-Variable:** eigener `JpaTransactionManager`, der in `doBegin` `set_config('app.tenant_id', ?, true)` ausführt. Kontexte ohne Verein (Jobs, Plattformseiten) brauchen eine ausdrückliche Lösung, kein stilles „alles sehen“.
4. **Verein über Thread-Grenzen tragen:** Trophäen-Vergabe nach dem Commit (neue Transaktion), `@Async` und Benachrichtigungen bekommen den Verein mit (Wrapper für Runnable/TransactionSynchronization). `@Scheduled`-Jobs (`UserCleanupJob`) laufen je Verein in einer Schleife.
5. **Fremde Vereins-IDs → `404`** (nicht `403`), damit sich keine IDs erraten lassen. Native Queries und `LogbookEntryRepository#deleteDefectLinks`/`#deleteByAircraftId` gezielt prüfen. Querverweise im Request-Body (`aircraftId`, `itemId`, `assigneeIds`, `templateIds` …) müssen zum Verein gehören.
6. **Module:** Annotation `@RequiresModule(Module.X)` auf Controllern → `404` bei nicht freigeschaltetem Modul; ersetzt die Prüfung über `achievementsFeature`. `GET /tenant/current` liefert Verein, Branding und aktive Module.

## Phase 3 – Anmeldung, Vereinswechsel, Kiosk

1. **JWT-Claims:** `sub` (Benutzer), `tenant`, optional `impersonatedBy`; Kiosk-Claim wie heute.
2. **Lokaler Login:** E-Mail + Passwort. Ein Verein: direkt hinein. Mehrere: Auswahlseite (`GET /auth/tenants`), `POST /auth/switch-tenant/{id}` stellt ein neues Token aus. Letzter Verein im `localStorage`.
3. **VF-Login:** „Mit Vereinsflieger anmelden“ zeigt eine Vereinsauswahl (`GET /public/tenants?vf=true`, nur Vereine mit aktivem VF-Login). `VFConnector#signIn(tenant, …)` nutzt die VF-Konfiguration dieses Vereins, verlangt einen Teilnehmer in diesem Verein und legt Konto bzw. Mitgliedschaft an. Sicherheitsfrage und 2FA hängen am gewählten Verein.
4. **Kiosk:** Verein + E-Mail + PIN (`POST /auth/kiosk/signin` um `tenantId` erweitert). PIN je Mitgliedschaft, Sperre nach Fehlversuchen je (Verein, Benutzer).
5. **Öffentliche Endpunkte:** `GET /public/tenants/{slug}/branding` (Logo/Favicon auf der Login-Seite nach der Wahl). Sicherheitsfrage je Verein über `PUBLIC_KEYS`. Antwort und Alarmpasswort bleiben privat.

## Phase 4 – Vereinsbezogene Einstellungen und Benutzer

1. **Einstellungen je Verein:** `common_settings`, Bundesland, Windenbuch-Einstellungen, VF-Konfiguration. Neuer Einstellungs-Tab „Verein“ für Vereins-Admins: Branding, VF, aktive Module (nur lesend).
2. **Benutzerseite** zeigt die Mitglieder des aktiven Vereins. „Hinzufügen“ per E-Mail legt eine Mitgliedschaft (und bei Bedarf ein Konto) an. „Löschen“ entfernt die Mitgliedschaft; ein Konto ohne weitere Mitgliedschaft wird anonymisiert (`UserService#anonymize` aufteilen). `UserCleanupJob` entfernt je Verein Mitgliedschaften ohne Teilnehmer.
3. **Teilnehmer und Namen:** Benutzer ↔ Teilnehmer per E-Mail **innerhalb des Vereins** (`linkedParticipant`, „Meine Dienste“, Namensauflösung `Person`).
4. **Benachrichtigungen:** Glocke zeigt nur den aktiven Verein, optional ein Hinweis auf Ungelesenes in anderen Vereinen.
5. **Alarm:** `alarm_password` ist eine Vereinseinstellung. `AlarmPassphraseFilter` sucht den Verein mit aktivem Modul `ALARM` und passender Passphrase und setzt dessen Kontext – das Gerät muss nicht umgestellt werden.
6. **Trophäen:** Vergabe, Seltenheit, Punkte und Rangliste je Verein.

## Phase 5 – Plattform-Admin

1. **Seiten `/platform`** (eigene Middleware, nicht im Kiosk): Vereine anlegen/bearbeiten/deaktivieren, Module freischalten, ersten Vereins-Admin einladen, Löschung einplanen und zurücknehmen. Der Plattform-Admin sieht dort keine Fachdaten.
2. **Als Verein arbeiten:** `POST /platform/tenants/{id}/impersonate` stellt ein kurzlebiges Token mit `impersonatedBy` und `ROLE_ADMIN` im Verein aus. Ein Filter schreibt jede Anfrage in `platform_audit_log`. Die UI zeigt ein dauerhaftes Banner „Du arbeitest als …“ mit Beenden. Vereins-Admins sehen das Protokoll ihres Vereins.
3. **Löschen:** Job löscht Vereine nach Ablauf der Karenzzeit (Cascade über `tenant`), Konten ohne Mitgliedschaft werden anonymisiert.
4. **Export:** `GET /tenant/export` (Vereins-Admin) liefert ein ZIP mit JSON je Tabelle sowie Fotos und Logo; bei großen Datenmengen als Hintergrundauftrag mit Download-Link.

## Phase 6 – Frontend

- `stores/user.ts`: `memberships`, `activeTenant`, `switchTenant`, `isPlatformAdmin`. Neuer `tenant`-Store mit Branding und Modulen, ersetzt `useFeatureStore().isActive` für Module.
- Login-Seite: VF-Vereinsauswahl, Vereinsauswahl nach dem Login, Vereinswahl im Kiosk-Tab.
- Branding zur Laufzeit: `nav-menu.vue`, `kiosk-header.vue` und Login-Seite laden das Logo vom API statt aus `assets/logo.png`; Primärfarbe über `useAppConfig().ui.colors.primary`; Favicon über `useHead`; Seitentitel mit Vereinsname.
- Backend-Ausgaben: PDF-/CSV-Export und ICS (`PRODID`, Kalendername) mit Vereinsname/Logo.
- Neue Seiten: Einstellungs-Tab „Verein“, `/platform`-Seiten, Banner beim Arbeiten als Verein; Menüs nach Modulen ein-/ausblenden.
- Alle Texte in `de-DE.ts` **und** `en-US.ts`.
- Mocks in `tests/setup.ts` und `e2e/support/mock-api.ts` um Verein, Mitgliedschaften und Module erweitern.

## Phase 7 – Tests und Absicherung

1. `AbstractIntegrationTest` mit zwei Vereinen (`scripts/test-users.sql` erweitern) und Tokens je Verein, inkl. eines Benutzers, der Mitglied in beiden ist.
2. **Trennungstest-Suite:** Für jede Endpunkt-Familie prüfen, dass Verein B Ressourcen von Verein A weder lesen, ändern, löschen noch verknüpfen kann (`404`) – auch über Querverweise im Request-Body.
3. **RLS-Test mit Testcontainers-Postgres** (neue Testabhängigkeit, eigenes Maven-Profil); H2 kann RLS nicht prüfen.
4. Tests für Vereinswechsel, VF je Verein, Kiosk mit Vereinswahl, Module (`404`), Impersonation mit Protokoll, Export, Vereinslöschung.
5. ArchUnit-Test: jede Vereins-Entity ist mandantenfähig.

## Phase 8 – Umsetzungsreihenfolge (einzelne PRs)

1. Datenmodell, Migration und `@TenantId`-Grundlagen, Bestand an Langenselbold. Danach muss alles unverändert funktionieren – mit genau einem Verein.
2. Mitgliedschaften, JWT mit Verein, Vereinswechsel, Benutzerseite.
3. Einstellungen je Verein, VF je Verein, Kiosk.
4. Module, Alarm-Zuordnung, Trophäen und Benachrichtigungen je Verein.
5. Branding (Backend und UI, PDF/ICS).
6. RLS und Testcontainers.
7. Plattform-Admin, Impersonation, Protokoll.
8. Export und Vereinslöschung.
9. Doku: `CLAUDE.md`, `Anleitung-Dienstplan.pdf` (Vereinswahl beim Login), Deploy-Hinweise (zweite DB-Rolle, Verschlüsselungsschlüssel für VF).

Vor der Migration in Produktion: Backup ziehen und die Migration vorher an einer Kopie der Produktionsdaten testen.

## Vorarbeiten und Änderungen am Plan

Hier festhalten, welche vorbereitenden Anpassungen umgesetzt wurden und welche Annahmen oben sich dadurch geändert haben (Datum, Änderung, betroffene Phase).

| Datum | Änderung | Betroffene Phase(n) |
|---|---|---|
| | | |
