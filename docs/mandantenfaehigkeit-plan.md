# Aktionsplan: Mandantenfähigkeit (Vereine)

Stand: 2026-12-03 – Planung, noch nichts umgesetzt (Vorarbeiten VF-API-Key, Sicherheitsfrage und Entfernen von FF4j eingearbeitet).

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
| Vereinsflieger | API-Key je Verein, verschlüsselt in den Vereinseinstellungen. VF-Login ist aktiv, sobald der Verein einen Key hat – **kein eigener Schalter**. Die Sicherheitsfrage gehört zum VF-Login: Pflicht mit Key, ohne Key nie gefragt; sie hält Rateversuche von VF fern. `vf.api.url` bleibt global (der Key bestimmt den VF-Verein, eine Club-ID wird nicht gebraucht) |
| Vereinsübergreifend geteilt | Trophäen-Katalog (Code), Bug-/Feature-Wünsche, Feiertags-Stammdaten (Land/Bundesland wählt jeder Verein) |
| Branding je Verein | Logo, Name und Kurzname, Primärfarbe (feste Palette), Favicon |
| Module | Plattform-Admin schaltet Module je Verein frei; Alarm nur bei Aero-Club Langenselbold |
| Plattform-Admin | neue globale Rolle; verwaltet Vereine, darf als Verein arbeiten (Impersonation), jeder Zugriff wird protokolliert |
| Bestand | alle vorhandenen Daten gehören dem Aero-Club Langenselbold, alle Benutzer werden dessen Mitglieder mit ihren bisherigen Rollen/Rechten |
| Lebenszyklus | Vereine können (mit Karenzzeit) gelöscht werden; Datenexport je Verein |

### Aufgelöste Widersprüche

- Feature-Flags gibt es nicht mehr: FF4j samt Tabellen ist entfernt (`V3.21`). Der VF-Login ergibt sich aus dem gesetzten Key, die Sicherheitsfrage aus dem VF-Login, und Trophäen sind immer aktiv. Was je Verein schaltbar sein soll, wird ein Modul (`tenant_module`); ein globales Flag-Framework wird dafür nicht gebraucht.
- **Fallback `vf.api.key` aus den Properties:** Er gilt heute für die ganze Installation. Mit mehreren Vereinen würde er jeden Verein ohne eigenen Key auf den VF-Login des Aero-Club Langenselbold schalten. Deshalb trägt der Admin den Key in Produktion **vor Phase 1** in den Einstellungen ein. Er wandert dann mit `common_settings` zu Langenselbold. Der Property-Fallback ist seit dem 2026-12-07 entfernt.

### Offene Punkte

- **Globale Bug-/Feature-Wünsche:** Heute schließt/lehnt `ROLE_ADMIN` ab – künftig wäre das ein Vereins-Admin, der über Wünsche anderer Vereine entscheidet. Vorschlag: Schließen/Ablehnen nur durch den Plattform-Admin, als Autor wird zusätzlich der Verein angezeigt.
- **Zeitzone:** bleibt `schedule.calendar.timezone` global, oder je Verein einstellbar?
- **Konten ohne nutzbares Passwort:** Konten, die der VF-Login anlegt, bekommen kein nutzbares lokales Passwort (heute steht die E-Mail unverschlüsselt im Feld, das BCrypt nie akzeptiert). Ohne Feature-Flag reicht schon das Entfernen des Keys, und alle Mitglieder landen beim lokalen Login, ohne sich anmelden zu können. Mit Mitgliedschaften in mehreren Vereinen (ein VF-Verein, ein lokaler) tritt das regelmäßig auf. Vorschlag: In Phase 2/3 einen Ablauf „Passwort setzen/zurücksetzen“ per E-Mail-Link vorsehen und das Feld beim VF-Login mit einem zufälligen BCrypt-Hash belegen.

## Ausgangslage (Stand 2026-12-03)

- Keine Tabelle hat einen Vereinsbezug. `auth_user.username` ist global eindeutig, Rollen (`auth_user_roles`), Rechte (`auth_user_permissions`) und Kiosk-PIN (`auth_user.kiosk_pin`) hängen am Benutzer.
- Envers-Auditing mit `_aud`-Tabellen und `revinfo`.
- Einzelzeilen-Einstellungen: `common_settings` (Keys `min_participation_count`, `security_feature_question`, `security_feature_answer`, `alarm_password`, `vf_api_key`), `selected_state`, `winch_book_setting` (id `winch-book`).
  - Frage und Antwort stehen ebenfalls in `INTERNAL_KEYS` und werden in der VF-Karte gepflegt (`PUT /settings/vf-api-key/security-question`). Kein Common Setting ist mehr öffentlich, den öffentlichen Endpunkt `GET /settings/common-setting/{key}` gibt es nicht mehr.
  - `vf_api_key` steht in `SettingConstants.INTERNAL_KEYS`: Der Wert ist AES-256-GCM-verschlüsselt (`util/SecretCipher`, Schlüssel `app.settingsEncryptionKey` aus der Umgebung, AAD = Setting-Key). Er ist nur über `/settings/vf-api-key` schreibbar und wird nie ausgeliefert.
- VF: `vf.api.url` global in `application.properties`. Der API-Key kommt nur aus `common_settings` (`VFApiKeyStore`), einen Fallback aus den Properties gibt es nicht mehr. Der VF-Login ist aktiv, sobald ein Key da ist. Öffentlich ist nur `GET /auth/login-options` → `{ vfLogin, securityQuestion }`. Mit Key gilt: Ohne Sicherheitsfrage wird kein Key gespeichert (`428`), und der Login ist geschlossen (`503`). Die Antwort wird vor jedem VF-Aufruf geprüft.
- Keine Feature-Flags und kein FF4j mehr (`V3.19`, `V3.20`, Tabellen `feature_flags_*` gelöscht mit `V3.21`). Trophäen sind immer aktiv.
- Admins können schon heute als anderer Benutzer arbeiten (`POST /user/{id}/impersonate`, JWT-Claim `impersonator`, Banner in `nav-menu.vue`).
- Alarmanlage meldet sich per Header `X-Alarm-Passphrase` (`AlarmPassphraseFilter`, Wert aus `common_settings`).
- Logo statisch in `schedule-ui/assets/logo.png`, Farben statisch in `app.config.ts`.
- Geplante Jobs: `UserCleanupJob`.
- 2 native Queries (`nativeQuery = true`).

## Phase 1 – Datenmodell (Flyway `V4.x`)

1. **Neue Tabellen**
   - `tenant`: id, `slug` (eindeutig), name, short_name, Status `ACTIVE`/`DISABLED`/`DELETION_PENDING` (Check-Constraint), `deletion_due_at`.
   - `tenant_branding`: Logo und Favicon als `bytea` mit Content-Type, `primary_color` (Check-Constraint auf eine feste Palette, damit Kontraste stimmen).
   - `tenant_module`: (tenant_id, module) eindeutig, Check-Constraint auf `SCHEDULE`, `MAINTENANCE`, `OPERATIONS`, `WINCH`, `LOGBOOK`, `ALARM`, `ACHIEVEMENTS`, `STATISTICS`.
   - ~~`tenant_vf_config`~~ entfällt. Der verschlüsselte Key bleibt als `vf_api_key` in `common_settings`, das ohnehin `tenant_id` bekommt. Die URL bleibt global, eine Club-ID und `login_enabled` braucht es nicht mehr. Sicherheitsfrage und Antwort bleiben in `common_settings` und gelten damit je Verein; einen Schalter braucht es nicht.
   - `tenant_membership`: (tenant_id, user_id) eindeutig, `kiosk_pin`, `display_name`, `deleted_at`; darunter `tenant_membership_role` und `tenant_membership_permission` (Check-Constraints wie heute).
   - `platform_audit_log`: Plattform-Admin, Verein, Methode, Pfad, Zeitpunkt.
2. **`auth_user` wird globale Identität:** E-Mail, Passwort, `deleted_at` und die neue globale Rolle `ROLE_PLATFORM_ADMIN`. Rollen, Rechte und PIN ziehen in die Mitgliedschaft um.
3. **`tenant_id` (NOT NULL, FK auf `tenant` mit `ON DELETE CASCADE`, Index) an jede Vereinstabelle** – auch an Kindtabellen und `_aud`-Tabellen, damit RLS-Policies einheitlich sind und native Queries abgedeckt werden.
   - Betroffen: `participant*`, `service*`, `plan*`, `date_participant_availability`, `common_settings`, `selected_state`, alle `maintenance_*`, `operations_*`, `winch_*`, `alarm`, `alarm_device_status`, `user_notification`, `user_achievement`.
   - **Nicht** betroffen: `country`, `state`, `holiday`, `state_holiday`, `request`, `request_comment`, `revinfo`, `auth_user`, `auth_role`.
4. **Eindeutigkeiten je Verein:** z. B. `winch_day.date`, Seil- und Störungstypnamen, `operations_checklist (aircraft_id, kind, checklist_date)`, `common_settings.key`, `user_achievement (tenant_id, user_id, achievement_key)`. `winch_book_setting` und `selected_state` werden zu einer Zeile je Verein.
5. **Bestandsmigration:**
   - Verein „Aero-Club Langenselbold“ mit fester ID anlegen und alle Zeilen damit befüllen.
   - Jedem Benutzer eine Mitgliedschaft mit seinen bisherigen Rollen, Rechten und PIN geben.
   - Alle Module aktivieren, `ALARM` nur hier.
   - Die Zeile `vf_api_key` wandert mit `common_settings` zu Langenselbold (Voraussetzung: Key vorher in Produktion eingetragen, siehe Aufgelöste Widersprüche). Sicherheitsfrage und Antwort wandern mit (vorher prüfen, dass sie in Produktion gesetzt sind, sonst ist der VF-Login nach dem Deploy geschlossen).
   - Die verschlüsselten Werte sind heute nur an den Setting-Key gebunden (AAD). Sobald sie auch an den Verein gebunden werden (AAD `tenantId:key`, Format `v2:`), müssen sie neu verschlüsselt werden. SQL kann das nicht, dafür braucht es eine Java-Migration oder ein Umschlüsseln beim ersten Lesen (`v1` lesen, `v2` schreiben).
   - Ablauf je Tabelle: Spalte nullable anlegen → befüllen → NOT NULL. Muss auf Postgres und H2 laufen; Entity-Mappings passend halten (Tests erzeugen das Schema per Hibernate).
6. **RLS nur für Postgres:** herstellerspezifischer Ordner (`spring.flyway.locations=classpath:db/migration,classpath:db/vendor/{vendor}`).
   - `ENABLE` und `FORCE ROW LEVEL SECURITY`, Policy `tenant_id = current_setting('app.tenant_id')`.
   - Die Anwendung nutzt eine DB-Rolle, der die Tabellen nicht gehören; Flyway läuft als Eigentümer.

## Phase 2 – Backend-Grundlagen

1. **Vereinsbasis für Entities:** `AbstractTenantEntity extends AbstractPersistentEntity` mit Hibernate `@TenantId` (automatischer Filter, Spalte wird beim Speichern gesetzt). `CurrentTenantIdentifierResolver` liest aus einem `TenantContext`. Ein ArchUnit-Test stellt sicher, dass jede Entity der Vereinspakete davon erbt.
2. **`TenantContext`** wird im `AuthTokenFilter` aus dem JWT gesetzt. Rollen und Rechte werden bei jeder Anfrage aus der Mitgliedschaft gelesen (Änderungen wirken sofort). Gelöschte Mitgliedschaft oder deaktivierter Verein → `403`.
3. **RLS-Variable:** eigener `JpaTransactionManager`, der in `doBegin` `set_config('app.tenant_id', ?, true)` ausführt. Kontexte ohne Verein (Jobs, Plattformseiten) brauchen eine ausdrückliche Lösung, kein stilles „alles sehen“.
   - Dazu gehören auch die Pfade **vor** dem Login: `VFApiKeyStore` (VF-Login, `login-options`) bekommt den Verein als Parameter und setzt Kontext und RLS-Variable selbst, statt einen `TenantContext` aus dem JWT zu erwarten.
4. **Verein über Thread-Grenzen tragen:** Trophäen-Vergabe nach dem Commit (neue Transaktion), `@Async` und Benachrichtigungen bekommen den Verein mit (Wrapper für Runnable/TransactionSynchronization). `@Scheduled`-Jobs (`UserCleanupJob`) laufen je Verein in einer Schleife.
5. **Fremde Vereins-IDs → `404`** (nicht `403`), damit sich keine IDs erraten lassen. Native Queries und `LogbookEntryRepository#deleteDefectLinks`/`#deleteByAircraftId` gezielt prüfen. Querverweise im Request-Body (`aircraftId`, `itemId`, `assigneeIds`, `templateIds` …) müssen zum Verein gehören.
6. **Module:** Annotation `@RequiresModule(Module.X)` auf Controllern → `404` bei nicht freigeschaltetem Modul; Heute sind Trophäen immer aktiv; `ACHIEVEMENTS` wird damit das erste abschaltbare Modul. `GET /tenant/current` liefert Verein, Branding und aktive Module.

## Phase 3 – Anmeldung, Vereinswechsel, Kiosk

1. **JWT-Claims:** `sub` (Benutzer), `tenant`, Kiosk-Claim wie heute.
   - Der bestehende Claim `impersonator` (Admin arbeitet als Benutzer) bleibt.
   - Die Plattform-Impersonation braucht einen eigenen Claim (z. B. `platformImpersonator`), damit Protokoll und Banner beide Fälle unterscheiden.
   - Benutzer-Impersonation nur innerhalb des aktiven Vereins.
2. **Lokaler Login:** E-Mail + Passwort. Ein Verein: direkt hinein. Mehrere: Auswahlseite (`GET /auth/tenants`), `POST /auth/switch-tenant/{id}` stellt ein neues Token aus. Letzter Verein im `localStorage`.
3. **VF-Login:** „Mit Vereinsflieger anmelden“ zeigt eine Vereinsauswahl (`GET /public/tenants?vf=true`, nur Vereine mit gesetztem Key, `VFApiKeyStore#isEnabled(tenant)`).
   - Die Login-Seite schaltet heute ganz auf VF um, wenn ein Key gesetzt ist. Künftig zeigt sie das lokale Formular und zusätzlich den VF-Button, sobald mindestens ein Verein VF nutzt.
   - `GET /auth/login-options` liefert dann `{ vfLogin }` für alle Vereine (oder je `?tenant=`) und nie Namen oder Keys.
   - Der Property-Fallback `vf.api.key` ist entfernt (bereits erledigt, 2026-12-07).
   - `VFConnector#signIn(tenant, …)` nutzt die VF-Konfiguration dieses Vereins, verlangt einen Teilnehmer in diesem Verein und legt Konto bzw. Mitgliedschaft an. Sicherheitsfrage und 2FA hängen am gewählten Verein: `login-options` liefert die Frage des gewählten Vereins, die Antwort wird vor dem VF-Aufruf gegen dessen Einstellung geprüft.
4. **Kiosk:** Verein + E-Mail + PIN (`POST /auth/kiosk/signin` um `tenantId` erweitert). PIN je Mitgliedschaft, Sperre nach Fehlversuchen je (Verein, Benutzer).
5. **Öffentliche Endpunkte:** `GET /public/tenants/{slug}/branding` (Logo/Favicon auf der Login-Seite nach der Wahl). Die Sicherheitsfrage je Verein liefert `login-options` (nur bei VF-Login). Antwort und Alarmpasswort bleiben privat.

## Phase 4 – Vereinsbezogene Einstellungen und Benutzer

1. **Einstellungen je Verein:** `common_settings`, Bundesland, Windenbuch-Einstellungen, VF-Key. Neuer Einstellungs-Tab „Verein“ für Vereins-Admins: Branding, VF (die vorhandene Karte `components/settings/vf-api-key.vue` zieht dorthin), aktive Module (nur lesend).
   - Die Testanmeldung beim Speichern (VF-Konto = eigener Benutzername) bleibt. Sie verhindert auch, dass ein Plattform-Admin beim Arbeiten als Verein dessen Key austauscht.
2. **Benutzerseite** zeigt die Mitglieder des aktiven Vereins. „Hinzufügen“ per E-Mail legt eine Mitgliedschaft (und bei Bedarf ein Konto) an. „Löschen“ entfernt die Mitgliedschaft; ein Konto ohne weitere Mitgliedschaft wird anonymisiert (`UserService#anonymize` aufteilen). `UserCleanupJob` entfernt je Verein Mitgliedschaften ohne Teilnehmer.
3. **Teilnehmer und Namen:** Benutzer ↔ Teilnehmer per E-Mail **innerhalb des Vereins** (`linkedParticipant`, „Meine Dienste“, Namensauflösung `Person`).
4. **Benachrichtigungen:** Glocke zeigt nur den aktiven Verein, optional ein Hinweis auf Ungelesenes in anderen Vereinen.
5. **Alarm:** `alarm_password` ist eine Vereinseinstellung. `AlarmPassphraseFilter` sucht den Verein mit aktivem Modul `ALARM` und passender Passphrase und setzt dessen Kontext – das Gerät muss nicht umgestellt werden.
6. **Trophäen:** Vergabe, Seltenheit, Punkte und Rangliste je Verein.

## Phase 5 – Plattform-Admin

1. **Seiten `/platform`** (eigene Middleware, nicht im Kiosk): Vereine anlegen/bearbeiten/deaktivieren, Module freischalten, ersten Vereins-Admin einladen, Löschung einplanen und zurücknehmen. Der Plattform-Admin sieht dort keine Fachdaten.
2. **Als Verein arbeiten:** `POST /platform/tenants/{id}/impersonate` stellt ein kurzlebiges Token mit `impersonatedBy` und `ROLE_ADMIN` im Verein aus. Ein Filter schreibt jede Anfrage in `platform_audit_log`. Die UI zeigt ein dauerhaftes Banner „Du arbeitest als …“ mit Beenden. Vereins-Admins sehen das Protokoll ihres Vereins.
3. **Löschen:** Job löscht Vereine nach Ablauf der Karenzzeit (Cascade über `tenant`), Konten ohne Mitgliedschaft werden anonymisiert.
4. **Export:** `GET /tenant/export` (Vereins-Admin) liefert ein ZIP mit JSON je Tabelle sowie Fotos und Logo; bei großen Datenmengen als Hintergrundauftrag mit Download-Link. Geheimnisse bleiben draußen: `SettingConstants.INTERNAL_KEYS` (VF-Key), Sicherheitsantwort, Alarmpasswort, Passwort-Hashes und PINs.

## Phase 6 – Frontend

- `stores/user.ts`: `memberships`, `activeTenant`, `switchTenant`, `isPlatformAdmin`. Neuer `tenant`-Store mit Branding und Modulen (blendet z. B. Trophäen aus, heute `useAchievements().achievementsEnabled`).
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
9. Doku: `CLAUDE.md`, `Anleitung-Dienstplan.pdf` (Vereinswahl beim Login), Deploy-Hinweise (zweite DB-Rolle). Der Verschlüsselungsschlüssel `app.settingsEncryptionKey` existiert schon. Er ist ab Phase 3 Pflicht, weil es den Property-Fallback dann nicht mehr gibt.

Vor der Migration in Produktion: Backup ziehen und die Migration vorher an einer Kopie der Produktionsdaten testen.

## Vorarbeiten und Änderungen am Plan

Hier festhalten, welche vorbereitenden Anpassungen umgesetzt wurden und welche Annahmen oben sich dadurch geändert haben (Datum, Änderung, betroffene Phase).

| Datum | Änderung | Betroffene Phase(n) |
|---|---|---|
| 2026-12-03 | Feature-Flag `vfLoginFeature` entfernt (`V3.19`). VF-Login ist aktiv, sobald ein API-Key gesetzt ist: Admins speichern ihn in den Einstellungen (Common Setting `vf_api_key`, AES-256-GCM-verschlüsselt mit `app.settingsEncryptionKey`, nur schreibbar, Testanmeldung vor dem Speichern), Fallback `vf.api.key`. Öffentlich nur `GET /auth/login-options` → `{ vfLogin }`. Bausteine für später: `util/SecretCipher` (auch für den Appkey je Verein in `tenant_vf_config`), `VFApiKeyStore` (wird je Verein), `SettingConstants.INTERNAL_KEYS`. | 1 (`tenant_vf_config` entfällt, Key bleibt in `common_settings`; Neuverschlüsselung bei AAD mit Verein), 2 (Pfade vor dem Login brauchen den Verein ausdrücklich), 3 (VF-Login je Verein, Login-Seite mit lokalem Formular **und** VF-Button, Property-Fallback entfernen), 4 (VF-Karte in Tab „Verein“), 5 (Export ohne Geheimnisse). Neuer offener Punkt: Konten ohne nutzbares Passwort. Voraussetzung vor Phase 1: Key in Produktion über die Einstellungen eintragen. |
| 2026-12-03 | Feature-Flag `securityQuestionFeature` entfernt (`V3.20`). Die Sicherheitsfrage gehört zum VF-Login: Pflicht, sobald ein Key gesetzt ist (Key nur mit Frage speicherbar, `428`; ohne Frage ist der VF-Login geschlossen, `503`). Sie wird vor jedem VF-Aufruf geprüft, ohne Key nie gefragt. Gepflegt wird sie in der VF-Karte, sie steht in `INTERNAL_KEYS`. Die Frage kommt über `login-options`, der öffentliche Endpunkt `GET /settings/common-setting/{key}` und `PUBLIC_KEYS` sind entfernt. | 1 (kein Schalter für die Sicherheitsfrage; Frage/Antwort wandern mit `common_settings`), 3 (`login-options` je Verein liefert dessen Frage; keine öffentlichen Settings-Endpunkte mehr), 4 (Frage in der VF-Karte im Tab „Verein“) |
| 2026-12-03 | FF4j vollständig entfernt (Abhängigkeiten, `featureflag`-Paket, `/featureflag`, Frontend-Feature-Store), Tabellen `feature_flags_*` gelöscht (`V3.21`). Trophäen sind immer aktiv. | 1 (FF4j-Tabellen entfallen aus der Liste der globalen Tabellen), 2 (`@RequiresModule` ersetzt kein Flag mehr, Trophäen werden erst mit `tenant_module` abschaltbar), 6 (`useFeatureStore` gibt es nicht mehr, Module kommen aus dem neuen `tenant`-Store) |
| 2026-12-07 | Property-Fallback `vf.api.key` entfernt: Der VF-API-Key kommt nur noch aus den Einstellungen (`common_settings.vf_api_key`), `source` ist `DATABASE` oder `NONE`. Der Key ist in Produktion über die Einstellungen eingetragen. | 1 (Voraussetzung erfüllt), 3 (Fallback-Entfernung erledigt) |
