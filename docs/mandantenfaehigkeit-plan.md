# Aktionsplan: Mandantenfähigkeit (Vereine)

Stand: 2026-12-15. **Die Mandantenfähigkeit ist abgeschlossen** (Entscheidung vom 2026-12-15): Alle Phasen 0 bis 8 sind umgesetzt, weitere Vereine können angelegt werden, einen Rückbau auf den Stand davor gibt es nicht mehr (siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan)). Eingearbeitet sind die Vorarbeiten zu VF-API-Key, Sicherheitsfrage und dem Entfernen von FF4j, der Abgleich mit dem Code bis `V3.43` sowie neue Anforderungen: Super-Admin und Vereins-Admin, die Bugliste nur für Super-Admins, Module je Verein mit Rechten daran, ein Admin-Login ohne Vereinsflieger und die strikte Abschottung der Mitgliederdaten. Die Rückfragen vom 2026-12-10 sind beantwortet und eingearbeitet.

Ziel: Mehrere Vereine nutzen eine Installation. Jeder Verein pflegt eigene Benutzer, Einstellungen und Branding und kann nicht auf Daten anderer Vereine zugreifen.

> **Hinweis:** Vor dem Start jeder Phase den Plan gegen den aktuellen Code prüfen (Tabellenliste, Eindeutigkeiten, Settings-Keys, Endpunkte, Rechteprüfungen). Was sich ändert, in [Vorarbeiten und Änderungen am Plan](#vorarbeiten-und-änderungen-am-plan) eintragen.

## Entscheidungen

| Thema | Entscheidung |
|---|---|
| Trennung der Daten | eine Datenbank, ein Schema, `tenant_id`-Spalte; zusätzlich Postgres Row Level Security (RLS) als zweite Sicherung |
| Mitgliederdaten | Wer kein Super-Admin ist, kommt **unter keinen Umständen** an Mitglieder- oder Kontodaten anderer Vereine, auch nicht als Vereins-Admin, nicht über die Mitgliederverwaltung und nicht über die Frage, ob eine E-Mail anderswo ein Konto hat. Siehe [Abschottung der Mitgliederdaten](#abschottung-der-mitgliederdaten) |
| Erkennung des Vereins | aus dem Benutzerkonto: der aktive Verein steht im JWT (Claim `tenant`) |
| Konten | ein Konto (E-Mail) kann Mitglied in mehreren Vereinen sein; Rollen, Rechte und Kiosk-PIN gelten je Mitgliedschaft |
| Rollen | **Super-Admin** (`ROLE_SUPER_ADMIN`, global am Konto, plattformweite Rechte) und **Vereins-Admin** (`ROLE_ADMIN`, je Mitgliedschaft, nur Vereinsdaten). Der Super-Admin steht **nicht** über dem Vereins-Admin: Fachdaten eines Vereins sieht er nur über „Als Verein arbeiten“, und jeder dieser Zugriffe wird protokolliert. Siehe [Rollenmodell](#rollenmodell) |
| Bug-/Feature-Wünsche | vereinsübergreifend; jeder sieht, bearbeitet und löscht nur seine eigenen Wünsche. Super-Admins dürfen das zusätzlich bei allen Wünschen, und nur sie ändern den Status (auch schließen und ablehnen) und werden benachrichtigt. Vereins-Admins haben dieselben Rechte wie alle Mitglieder. Siehe [Bugliste](#bugliste) |
| Module | Super-Admins schalten Module je Verein zu oder ab. Rechte eines Moduls lassen sich nur vergeben, solange es aktiv ist. Wird das letzte Modul eines Rechts abgeschaltet, wird das Recht allen Mitgliedern des Vereins entzogen. Siehe [Module](#module) |
| Vereinswahl (lokaler Login) | nach dem Login wählen (bei nur einem Verein direkt hinein); der Wechsel im Kontomenü stellt ein neues JWT aus; der letzte Verein wird auf dem Gerät gemerkt |
| Vereinswahl (VF-Login) | Verein **vor** dem Login wählen, Anmeldung gegen den Vereinsflieger dieses Vereins |
| Admin-Login | eigener lokaler Zugang (E-Mail + Passwort, dazu TOTP als Pflicht) nur für Vereins-Admins und Super-Admins; volle Vereins-Admin-Sitzung; das erste Passwort setzt man über einen Einladungs-Link, den die Oberfläche anzeigt (kein E-Mail-Versand). Er ist unabhängig davon verfügbar, ob ein VF-Key gesetzt ist. Damit richten neue Vereine ihren Key ein, und nach dem Löschen oder Unlesbarwerden des Keys kommt man weiter hinein. Siehe [Konzept Admin-Login](#konzept-admin-login-vereinsflieger-unabhängiger-zugang) |
| Kiosk | Verein wird beim Kiosk-Login gewählt und im `localStorage` gemerkt |
| Vereinsflieger | API-Key je Verein, verschlüsselt in den Vereinseinstellungen. VF-Login ist aktiv, sobald der Verein einen Key hat – **kein eigener Schalter**. Die Sicherheitsfrage gehört zum VF-Login: Pflicht mit Key, ohne Key nie gefragt; sie hält Rateversuche von VF fern. `vf.api.url` bleibt global (der Key bestimmt den VF-Verein, eine Club-ID wird nicht gebraucht) |
| Vereinsübergreifend geteilt | Trophäen-Katalog (Code) und Trophäentexte (`achievement_text`), Bug-/Feature-Wünsche, Feiertags-Stammdaten (Land/Bundesland wählt jeder Verein) |
| Name der Anwendung | Die Anwendung heißt künftig **ACL CMT** (Club Management Tool), weil Dienstpläne nur noch eine Aufgabe von vielen sind. Umbenannt wird, was Menschen sehen (Phase 6); `schedule-api.jar` und die übrigen technischen Namen bleiben. Siehe [Umbenennung in ACL CMT](#umbenennung-in-acl-cmt) |
| Branding je Verein | Logo, Name und Kurzname, Primärfarbe (feste Palette), Favicon |
| Bestand | alle vorhandenen Daten gehören dem Aero-Club Langenselbold, alle Benutzer werden dessen Mitglieder mit ihren bisherigen Rollen und Rechten; heutige `ROLE_ADMIN` werden Vereins-Admins von Langenselbold **und** Super-Admins |
| Lebenszyklus | Vereine können (mit Karenzzeit) gelöscht werden; Datenexport je Verein |
| Rollback | *(gilt seit dem Abschluss am 2026-12-15 nicht mehr)* Bis zum ausdrücklichen Abschluss lässt sich das ganze System (Datenbank mit Daten, API, UI) auf den Stand vor der Mandantenfähigkeit zurücksetzen: Rückbauskript zu jeder Migration, Dump vor jedem Deploy, nichts wird gelöscht. So bleibt der alte Stand auch für die Arbeit in anderen Branches nutzbar. Siehe [Rollback während der Umsetzung](#rollback-während-der-umsetzung) |
| Hilfe | Die PDF-Anleitung für den Dienstplan wird gelöscht und durch eine HTML-Hilfe für die **ganze Anwendung** ersetzt, auf Deutsch und Englisch, Teil der App, jederzeit über „?“ erreichbar, Sprache umschaltbar. Sie wird mit jeder Änderung im selben PR angepasst und durch Tests aktuell gehalten. Siehe [Hilfe](#hilfe-anleitung-in-der-app) |

### Aufgelöste Widersprüche

- Feature-Flags gibt es nicht mehr: FF4j samt Tabellen ist entfernt (`V3.21`). Der VF-Login ergibt sich aus dem gesetzten Key, die Sicherheitsfrage aus dem VF-Login, und Trophäen sind immer aktiv. Was je Verein schaltbar sein soll, wird ein Modul (`tenant_module`); ein globales Flag-Framework wird dafür nicht gebraucht.
- **Fallback `vf.api.key` aus den Properties:** Er galt für die ganze Installation und hätte jeden Verein ohne eigenen Key auf den VF-Login von Langenselbold geschaltet. Seit dem 2026-12-07 ist er entfernt, und der Key ist in Produktion in den Einstellungen eingetragen.
- **Globale Bug-/Feature-Wünsche** (bisher offen): Schließen, Ablehnen, Statusänderung und Löschen sind künftig dem Super-Admin vorbehalten (siehe [Bugliste](#bugliste)). Kein Vereins-Admin entscheidet mehr über Wünsche anderer Vereine.
- **Plattform-Admin = Super-Admin:** Der frühere Arbeitstitel „Plattform-Admin“ (`ROLE_PLATFORM_ADMIN`) heißt jetzt durchgängig Super-Admin (`ROLE_SUPER_ADMIN`). Die Plattformseiten bleiben unter `/platform`.

### Entschieden am 2026-12-10 (Antworten auf die Rückfragen)

1. **E-Mail-Versand:** Einladungen und Rücksetzungen erst einmal nur als Link, den die Oberfläche einmal anzeigt und der Einladende weitergibt. SMTP kommt in einem späteren Schritt und ist nicht Teil dieses Plans.
2. **Zweiter Faktor:** TOTP ist beim Admin-Login Pflicht.
3. **Sitzung des Admin-Logins:** eine volle Vereins-Admin-Sitzung.
4. **Lokales Passwort für normale Mitglieder:** nein. In Vereinen mit VF-Key bleibt der lokale Zugang Admins vorbehalten; Einladungs-Links gibt es nur für Admin-Zugänge. Die Registrierung mit Registrierungsschlüssel bleibt, wie sie ist (nur für Vereine ohne Key), und wird nicht durch Einladungen ersetzt.
5. **Module und Rechte:** Die Modulliste passt. Rechte, die mehrere Module verwalten, bleiben so und werden erst entzogen, wenn keines ihrer Module mehr aktiv ist.
6. **Super-Admins:** alle heutigen Admins von Langenselbold.

### Offene Punkte

- **„ACL“ im Produktnamen:** Das Kürzel steht für den Aero-Club Langenselbold, auch andere Vereine sähen es auf der Login-Seite und im Fenstertitel. Vor Phase 6 entscheiden, ob das so gewollt ist. Der Name steht deshalb nur an einer Stelle je Schicht und lässt sich leicht ändern.
- **Zeitzone:** bleibt `schedule.calendar.timezone` global, oder ist sie je Verein einstellbar? Betroffen wären „heute“ in Windenbuch, Checklisten und Logbuch, ICS, Statistik-Zeiträume und der Cron von `UserCleanupJob`. Voraussetzung für beides ist die [Bereinigung der Zeitbehandlung](#bereinigung-der-zeitbehandlung) in Phase 0: Danach hängt kein gespeicherter Wert mehr von der Zeitzone des Servers ab, und „heute“ kommt nur noch aus einer Stelle, die sich je Verein umstellen lässt.
- **Konten ohne nutzbares Passwort:** Konten, die der VF-Login anlegt, bekommen kein nutzbares lokales Passwort. Das Feld enthält einen zufälligen BCrypt-Hash, dessen Passwort niemand kennt (seit `V3.46`, vorher stand dort die E-Mail). Admins kommen über den [Admin-Login](#konzept-admin-login-vereinsflieger-unabhängiger-zugang) immer hinein. Normale Mitglieder eines VF-Vereins kommen nach dem Löschen des Keys bewusst nicht hinein, bis ein Admin den Key wieder einträgt (Entscheidung 4).
- **Lokale Registrierung:** `/auth/signup` mit Registrierungsschlüssel (`pages/register.vue`) bleibt. Bei mehreren Vereinen muss sie den Verein kennen (Schlüssel je Teilnehmer, also je Verein eindeutig) und nur für Vereine ohne VF-Key offen sein. Sie darf nicht verraten, ob es die E-Mail in einem anderen Verein gibt (siehe [Abschottung der Mitgliederdaten](#abschottung-der-mitgliederdaten)).

## Rollenmodell

| | Super-Admin | Vereins-Admin | Mitglied |
|---|---|---|---|
| Speicherort | `auth_user.super_admin` (global) | `tenant_membership_role` | `tenant_membership_role` (`ROLE_USER`) |
| Vergibt | Super-Admins auf `/platform` (der letzte Super-Admin kann sich das Recht nicht selbst entziehen, `400`) | Vereins-Admins auf der Benutzerseite des Vereins (wie heute `PUT /user/{id}/roles`) | – |
| Vereine, Module, Status, Löschung, Export anderer Vereine | ja | nein | nein |
| Bugliste verwalten (alle sehen, Status, schließen, ablehnen, löschen) | ja | nein (wie Mitglied) | nein |
| Vereinsdaten, Benutzer und Rechte im Verein, Vereinseinstellungen (Branding, VF-Key, Sicherheitsfrage, Alarmpasswort), Trophäen vergeben, Impersonation von Mitgliedern | nur über „Als Verein arbeiten“ (protokolliert) | ja, nur für aktive Module | nein |
| Fachrechte `PERMISSION_*` | – | alle über die Hierarchie, begrenzt auf aktive Module | wenn vergeben und das Modul aktiv ist |

- Hierarchie: `ROLE_ADMIN > PERMISSION_*` bleibt bestehen und gilt je Mitgliedschaft. `ROLE_SUPER_ADMIN` steht **nicht** in der Hierarchie über `ROLE_ADMIN`. Beim Arbeiten als Verein bekommt das Token `ROLE_ADMIN` im Verein (Phase 5).
- `UserRole.assignable()` darf `ROLE_SUPER_ADMIN` nie liefern (heute filtert es nur `ROLE_USER` heraus). Der Check-Constraint von `auth_role` wird um `ROLE_SUPER_ADMIN` erweitert.
- Erste Super-Admins: Die Migration aus Phase 0 gibt allen heutigen `ROLE_ADMIN` zusätzlich `ROLE_SUPER_ADMIN`; sie bleiben auch Vereins-Admins von Langenselbold. Für eine leere Installation (ohne Admin) vergibt die Property `app.bootstrapSuperAdmin=<E-Mail>` die Rolle beim Start, solange es keinen Super-Admin gibt, und protokolliert das. Danach ist sie wirkungslos.
- Kiosk-Sitzungen haben nie Admin- oder Super-Admin-Rechte (wie heute).
- Stellen, die heute `ROLE_ADMIN` prüfen und **plattformweit** werden: `RequestController` (Liste/Seite), `RequestCommentService#isAdmin`, `NotificationService#requestCreated` (`findAllWithRole(ROLE_ADMIN)`). Stellen, die **vereinsbezogen** bleiben (`ROLE_ADMIN` der Mitgliedschaft): `UserController`, `SettingsController` (Common Settings), `VFApiKeyController`, `AchievementController` (vergeben/entziehen), `NotificationService#withAdministrators` (Vereins-Admins bekommen alle Benachrichtigungen der Bereichs-Admins, heute `CHECKLIST_SUBMITTED`), `UserService` (eigene Admin-Rolle, Löschen, Impersonation, Cleanup) und `VFConnector#signIn` (Admins ohne Teilnehmer dürfen hinein: künftig Vereins-Admin des gewählten Vereins).
- Frontend: `stores/user.ts` bekommt `isSuperAdmin`. `isAdmin` bedeutet Vereins-Admin. Die Middleware `admin.ts` bleibt beim Vereins-Admin, neu kommt `super-admin.ts` für `/platform` hinzu.

## Bugliste

Heute: `ROLE_ADMIN` sieht alle Wünsche, schließt bzw. lehnt per Kommentar ab und bekommt `REQUEST_CREATED`. Gelöscht wird mit `PERMISSION_SCHEDULE_MANAGE`. Alle anderen sehen nur ihre eigenen Wünsche.

Künftig gilt: **Owner** ist der Autor eines Wunsches (das Konto, das ihn angelegt hat, `request.author_user_id`).

| Aktion | Owner | Super-Admin | alle anderen (auch Vereins-Admins) |
|---|---|---|---|
| Liste, Seite, Einzelabruf | nur eigene | alle Wünsche aller Vereine (mit Vereinsname am Autor) | nur eigene |
| Titel und Beschreibung bearbeiten | eigene | alle | – |
| Löschen | eigene | alle | – |
| Kommentieren | eigene, solange offen | alle | – |
| Status ändern, schließen, ablehnen | – | ja | – |
| Benachrichtigung bei neuem Wunsch | – | ja | – |
| Benachrichtigung bei Statusänderung | ja (eigene) | – | – |

- Fremde Wünsche (nicht Owner, kein Super-Admin) antworten überall mit `404`, nicht `403`, damit sich IDs nicht erraten lassen.
- Der Status ist beim Speichern durch den Owner kein Feld der Anfrage: Das Backend übernimmt ihn unverändert aus der Datenbank. Statusänderungen nur über einen eigenen Endpunkt bzw. Kommentar mit `status`, nur für Super-Admins.
- **Lücken im heutigen Code** (in Phase 0 schließen, vor der Mandantenfähigkeit):
  - `GET /request/fetch/{id}` prüft weder Owner noch Admin: Jeder angemeldete Benutzer liest jeden Wunsch per ID.
  - `POST /request/save` mit vorhandener ID ändert jeden Wunsch, auch fremde, einschließlich des Status. Damit umgeht man die Regel, dass nur Admins schließen oder ablehnen.
  - `DELETE /request/delete/{id}` verlangt `PERMISSION_SCHEDULE_MANAGE`: Jeder Dienstplan-Admin löscht beliebige Wünsche, der Owner dagegen nicht einmal seine eigenen.
  - Bis Phase 1 `author_user_id` bringt, wird der Owner wie heute über die Teilnehmer-E-Mail = Benutzername (ohne Groß-/Kleinschreibung) erkannt.
- **Autor vereinsübergreifend:** `request.participant_id` zeigt heute auf einen Teilnehmer, also auf eine Vereinstabelle. Eine globale Tabelle darf nicht auf Vereinsdaten verweisen: Mit RLS sieht der Super-Admin den Teilnehmer nicht, und Löschkaskaden würden über Vereinsgrenzen laufen. In Phase 1 kommen deshalb `request.author_user_id` (FK `auth_user`, `SET NULL`) und `request.tenant_id` (nullable, FK `tenant` `SET NULL`, nur zur Anzeige und Filterung, **ohne** RLS) hinzu. `author_name` bleibt erhalten. `participant_id` wird aus dem Bestand übernommen (E-Mail → Konto) und dann entfernt. `request_comment.author_id` zeigt schon auf `auth_user`.
- **Benachrichtigungen:** `REQUEST_CREATED`/`REQUEST_STATUS_CHANGED` sind Plattform-Benachrichtigungen: `user_notification.tenant_id` ist für sie `NULL`, und die Glocke zeigt sie in jedem Verein. Der Autor wird über `author_user_id` gefunden statt über die Teilnehmer-E-Mail.
- Die Bugliste ist kein Modul, sie steht allen Vereinen offen.

## Abschottung der Mitgliederdaten

Grundsatz: Wer kein Super-Admin ist, kann auf **keinem** Weg Mitglieder- oder Kontodaten eines anderen Vereins lesen, ändern oder auch nur erschließen. Das gilt ausdrücklich für Vereins-Admins, Mitglieder- und Dienstplan-Admins und für die Mitgliederverwaltung. „Erschließen“ heißt auch: Eine Antwort darf nicht verraten, ob eine E-Mail in einem anderen Verein ein Konto oder eine Mitgliedschaft hat. Super-Admins sehen Vereinsdaten nur über „Als Verein arbeiten“ (protokolliert); die Plattformseiten zeigen keine Mitgliederdaten.

**Datenmodell**

- `auth_user` ist nur noch die Anmeldeidentität: E-Mail, Passwort-Hash, TOTP-Secret, `deleted_at`, `ROLE_SUPER_ADMIN`. Alles Vereinsbezogene liegt an der Mitgliedschaft oder am Teilnehmer.
- `auth_user.display_name` (heute der zuletzt bekannte Teilnehmername) zieht nach `tenant_membership.display_name` um und wird aus `auth_user` entfernt. Sonst stünde der Name aus Verein A in jeder Namensauflösung von Verein B.
- Kein Endpunkt liefert Felder von `auth_user` außer über eine Mitgliedschaft im aktiven Verein, und dann nur die E-Mail. Andere Mitgliedschaften, Super-Admin-Status, TOTP-Status oder letzte Anmeldung eines Kontos sieht ein Vereins-Admin nie.
- `auth_user_aud` (Envers) wird nicht ausgeliefert; die `_aud`-Tabellen der Mitgliedschaft und der Teilnehmer sind vereinsgebunden.

**Mitgliederverwaltung (Teilnehmer)**

- Liste, Suche, Filter, Anlegen, Bearbeiten, Löschen und Inline-Bearbeitung (`ParticipantController`, `ParticipantRepository#findMembers`) arbeiten nur auf Teilnehmern des aktiven Vereins (`@TenantId` + RLS).
- Eindeutigkeit der E-Mail gilt je Verein (`(tenant_id, email)`). „E-Mail schon vergeben“ bezieht sich nur auf den eigenen Verein.
- Import (CSV und Vereinsflieger): `ParticipantService#compare` und `#acceptImport` vergleichen und verknüpfen nur mit Teilnehmern des eigenen Vereins. Der Diff (neu/geändert/fehlend) zeigt nie, dass eine E-Mail anderswo existiert. Die VF-Sitzung für den Import ist an (Verein, Benutzer) gebunden.
- Mitgliedsstatus, Windenrollen und Verfügbarkeiten hängen am Teilnehmer und sind damit vereinsgebunden.

**Benutzerseite und Konten**

- Die Benutzerseite listet nur Mitgliedschaften des aktiven Vereins.
- „Hinzufügen per E-Mail“: Gibt es das Konto schon (in einem anderen Verein), entsteht still nur die Mitgliedschaft. Die Antwort ist in beiden Fällen gleich und enthält keine Daten des Kontos.
- Ein Vereins-Admin ändert nie die E-Mail, das Passwort oder TOTP eines Kontos. Er sieht nicht, ob ein Konto eines dieser Dinge hat. Sonst könnte er über ein geteiltes Konto die Mitgliedschaft in einem anderen Verein übernehmen.
- Admin-Einladungen durch einen Vereins-Admin: Hat das Konto noch keinen nutzbaren Zugang (Passwort + TOTP), setzt der Link ihn. Hat es schon einen, setzt der Link nichts zurück, sondern verweist auf den vorhandenen Zugang. Für den Einladenden sieht beides gleich aus.
- Passwort und TOTP zurücksetzen dürfen nur der Kontoinhaber selbst (angemeldet, mit aktuellem Passwort und TOTP) und Super-Admins.
- „Löschen“ entfernt die Mitgliedschaft. Ob das Konto danach anonymisiert wird (keine weitere Mitgliedschaft), entscheidet das Backend ohne Rückmeldung an den Vereins-Admin.
- `UserCleanupJob` betrachtet je Verein nur dessen Mitgliedschaften.
- **Ein Konto öffnet einen Verein erst, wenn beides belegt ist** (seit Phase 4): dass der Verein diese Person meint (Schlüssel, Link) und dass ihr das Konto gehört (Passwort). Sonst könnte ein Vereins-Admin ein Konto unter einer fremden E-Mail anlegen und käme später in den Verein, der diese Person aufnimmt. Regel: `TenantMembership#isOpenToAccount`.

**Impersonation und Vereinswechsel**

- Ein Vereins-Admin arbeitet nur als Mitglied des aktiven Vereins; das Token trägt genau diesen Verein.
- `POST /auth/switch-tenant/{id}` und `GET /auth/tenants` werden in einer Impersonations-Sitzung abgelehnt (`403`), sonst käme ein Vereins-Admin über ein Mitglied, das auch anderswo Mitglied ist, in dessen andere Vereine. Ebenso in Kiosk-Sitzungen.

**Anmeldung und öffentliche Endpunkte**

- Lokaler Login, VF-Login, Admin-Login, Kiosk-Login und Registrierung antworten gleich, egal ob das Konto nicht existiert, nur in einem anderen Verein Mitglied ist oder das Passwort falsch ist (`401` bzw. dieselbe Fehlermeldung). Sperren nach Fehlversuchen zählen je (Verein, Konto).
- `GET /auth/tenants` listet nur die eigenen Mitgliedschaften des angemeldeten Kontos. Die öffentliche Vereinsauswahl (`/public/tenants`) zeigt nur Name, Slug und Branding der Vereine, keine Mitgliederzahlen.

**Namen, Auswahllisten und Auswertungen**

- `Person`-Namen, `GET /maintenance/logbook/people`, zuweisbare Benutzer, Windenfahrer und -ausbildung, Benachrichtigungen (Akteur), Rangliste der Trophäen, Statistiken und „Meine Dienste“ (Kollegen) lösen Namen nur über Teilnehmer bzw. Mitgliedschaften des aktiven Vereins auf. Ein Konto ohne Mitgliedschaft im Verein erscheint mit dem dort gespeicherten Namen (`display_name` der früheren Mitgliedschaft, `participant_name`) oder als „Unbekannter Benutzer“, nie mit Daten aus einem anderen Verein.
- Die Bugliste zeigt Autor und Verein nur dem Super-Admin; der Owner sieht nur seine eigenen Wünsche.
- Der Export enthält nur Daten des eigenen Vereins; Konten nur mit der E-Mail ihrer Mitgliedschaft.

**Absicherung**

- RLS auf allen Vereinstabellen, einschließlich Mitgliedschaft, Teilnehmer und `_aud`.
- Eigene Testsuite „Mitgliederdaten“ (Phase 7): Konto in beiden Vereinen; Vereins-Admin und Mitglieder-Admin von A versuchen Liste, Suche, Einzelabruf per ID, Hinzufügen per E-Mail (gleiche Antwort), Einladung (setzt nichts zurück), Löschen, Import-Diff, Impersonation mit anschließendem Vereinswechsel, Namensauflösung; dazu gleiche Fehlerantworten bei allen Logins.

## Module

Super-Admins schalten Module je Verein zu oder ab (`tenant_module`). Die Basis ist immer aktiv: Mitglieder, Benutzer, Einstellungen, Benachrichtigungen, Bugliste und Profil.

| Modul | Umfang | Rechte, die das Modul verwalten |
|---|---|---|
| `SCHEDULE` | Dienste, Dienstpläne und Generierung, Verfügbarkeiten, Meine Dienste, PDF/CSV/ICS, Feiertage | `PERMISSION_SCHEDULE_MANAGE` |
| `MAINTENANCE` | Wartungsboards, Vorlagen, Werkstattplan | `PERMISSION_MAINTENANCE_MANAGE` |
| `DEFECTS` | Mängelbuch | `PERMISSION_MAINTENANCE_MANAGE` |
| `INVENTORY` | Inventar, Wareneingang, Inventur, Verbundmaterial | `PERMISSION_MAINTENANCE_MANAGE` |
| `LOGBOOK` | Logbuch | `PERMISSION_MAINTENANCE_MANAGE` |
| `CHECKLISTS` | Betriebs-Checklisten, Archiv | `PERMISSION_OPERATIONS_MANAGE`, `PERMISSION_MAINTENANCE_MANAGE` (Vorlagen) |
| `WINCH` | Windenbuch, Windenausbildung, Windenbuch-Einstellungen | `PERMISSION_OPERATIONS_MANAGE`, `PERMISSION_MAINTENANCE_MANAGE` |
| `ALARM` | Alarmanlage | `PERMISSION_ALARM_MANAGE` |
| `ACHIEVEMENTS` | Trophäen | – (Vergabe durch Vereins-Admin) |
| `STATISTICS` | Statistik (Tabs nur für aktive Module) | – (je Tab das Recht des Bereichs) |

`PERMISSION_MEMBER_MANAGE` gehört zur Basis und ist immer vergebbar.

Abhängigkeiten:

- Geräte (`maintenance_aircraft`) sind Stammdaten der Basis, sobald eines der Module `MAINTENANCE`, `DEFECTS`, `LOGBOOK`, `CHECKLISTS` oder `WINCH` aktiv ist. Pflegen dürfen sie dann Wartungs- **oder** Betriebsadmins; heute dürfen es nur Wartungsadmins.
- Querverweise erscheinen nur, wenn das Zielmodul aktiv ist:
  - Windenbuch → Mängelbuch, Logbuch, Inventar und Checklisten
  - Checkliste → „Mangel melden“
  - Mängelbuch → Logbuch und Aufgabe
  - Material auf Aufgaben, Mängeln, Logbuch und Störungen → Inventar
- Das Windenbuch schreibt `WINCH_BOOK`-Einträge ins Logbuch. Ohne `LOGBOOK` schreibt es nichts; beim Zuschalten schreibt `WinchLogbook#writeMissing` die fehlenden Einträge.
- Die Windenausbildung und der Windenfahrerdienst brauchen `SCHEDULE` nicht: Der Dienst ist ein Teilnehmerdienst und lässt sich auch ohne Dienstplangenerierung pflegen.

Regeln:

1. **Durchsetzung:** `@RequiresModule(Module.X)` an Controllern liefert `404`, wenn das Modul nicht aktiv ist. Dazu kommt `ModuleAccess#isActive(module)` in Diensten mit Querverweisen (z. B. Material, Logbuch des Windenbuchs) und in `MaintenanceAccess#canManage*`. Der `AlarmPassphraseFilter` betrachtet nur Vereine mit `ALARM`.
2. **Rechte vergeben:** `PUT /user/{id}/permissions` antwortet mit `400`, wenn ein Recht kein aktives Modul hat. `GET /user/permissions` liefert nur vergebbare Rechte.
3. **Abschalten:** In derselben Transaktion werden die Rechte, die danach kein aktives Modul mehr haben, aus allen Mitgliedschaften des Vereins gelöscht. Ein Recht mit mehreren Modulen bleibt, solange eines davon aktiv ist; die Modulprüfung (`404`) begrenzt seine Wirkung trotzdem auf die aktiven Module. Entzogene Rechte stehen mit Mitglied und Recht im `platform_audit_log`. Ungelesene Benachrichtigungen des Moduls (`DEFECT_ASSIGNED`, `CHECKLIST_SUBMITTED`) werden gelöscht.
4. **Zuschalten:** Die Daten sind wieder da (Abschalten löscht nichts). Entzogene Rechte kommen **nicht** automatisch zurück, der Vereins-Admin vergibt sie neu.
5. **UI:** Menüs, Startkacheln, Einstellungs-Tabs (z. B. „Windenbuch“ nur mit `WINCH`), Statistik-Tabs, Kiosk-Betriebe (Windenbetrieb nur mit `WINCH`, Werkstattbetrieb nur mit `MAINTENANCE`), Rechte auf der Benutzerseite und Trophäen-Kategorien (`AchievementCategory` ↔ Modul) richten sich nach den aktiven Modulen. Verdiente Trophäen abgeschalteter Module bleiben gespeichert, sind aber ausgeblendet und zählen nicht zu den Punkten.
6. **Seiten:** `GET /tenant/current` liefert die aktiven Module. `stores/user.ts` verknüpft jedes `can*` mit dem Modul, damit nichts sichtbar ist, was das Backend mit `404` ablehnt.

## Konzept Admin-Login (Vereinsflieger-unabhängiger Zugang)

Problem heute: Ist ein Key gesetzt, kennt die Login-Seite nur den VF-Login. Den Key speichern kann aber nur, wer schon angemeldet ist. Ein neuer Verein mit VF kommt deshalb nur über den lokalen Login hinein, braucht dafür aber ein lokales Passwort, das es nirgends gibt. Wird der Key gelöscht, landen alle beim lokalen Login, ohne nutzbares Passwort (siehe Offene Punkte). Ist der Key unlesbar (Verschlüsselungsschlüssel geändert), ist der Login `503`, und nur ein Eingriff in die Datenbank hilft. Das trifft auch den Ein-Verein-Betrieb schon heute.

Konzept (Rückfragen 1–4 entschieden am 2026-12-10):

1. **Eigener Zugang `/login/admin`**, verlinkt unten auf der Login-Seite („Zugang für Vereins-Admins“). Endpunkt `POST /auth/admin/signin` `{ tenant, username, password, totp }`. Er ruft nie Vereinsflieger auf und fragt keine Sicherheitsfrage (die schützt nur VF). Zugelassen sind Konten mit `ROLE_ADMIN` in der Mitgliedschaft des gewählten Vereins und Super-Admins (ohne Verein → `/platform`). Alle anderen bekommen dieselbe Antwort wie bei falschem Passwort (`401`), damit sich Admin-Konten nicht erraten lassen. Das Token ist ein normales, volles Vereins-Admin-Token mit dem Claim `loginMethod: admin`.
2. **Zugangsdaten:** Das lokale Passwort liegt als BCrypt-Hash am Konto (`auth_user.password`). Ein zweiter Faktor (TOTP) ist Pflicht (`auth_user.totp_secret`, verschlüsselt mit `SecretCipher`), weil dieser Zugang an Vereinsflieger vorbeiführt und ein einfaches Passwort sonst das schwächste Glied wäre. Bei Fehlversuchen wird gesperrt wie im Kiosk (5 Fehlversuche → 15 Minuten, je Konto und Verein, dazu eine Begrenzung je IP).
3. **Erstes Passwort per Einladungs-Link:** Der Super-Admin legt den Verein an und erzeugt eine Einladung für den ersten Vereins-Admin (`POST /platform/tenants/{id}/invitations` `{ email }`). Es entsteht ein Einmal-Link `/login/setup?token=…` (nur der Hash in der DB, 72 h gültig, einmalig). Die Oberfläche zeigt ihn genau einmal an, der Einladende gibt ihn selbst weiter; E-Mails verschickt die Anwendung nicht (SMTP folgt in einem späteren Schritt, außerhalb dieses Plans). Über den Link setzt der Admin Passwort und TOTP. Vereins-Admins laden auf dieselbe Weise weitere Admins ihres Vereins ein, aber nur mit den Grenzen aus [Abschottung der Mitgliederdaten](#abschottung-der-mitgliederdaten): Ein Konto mit vorhandenem Zugang wird nicht zurückgesetzt. Zurücksetzen (Passwort/TOTP verloren) dürfen nur Super-Admins und der Kontoinhaber selbst. Einladungen gibt es nur für Admin-Zugänge, nie für normale Mitglieder.
4. **Ablauf für einen neuen Verein mit Vereinsflieger:** Einladung → Passwort und TOTP setzen → Admin-Login → Tab „Verein“: Sicherheitsfrage, dann den Key mit Testanmeldung speichern (wie heute: Das VF-Konto muss die E-Mail des Admins haben) → Mitglieder importieren (CSV oder VF-Import mit Zugangsdaten). Ab jetzt melden sich die Mitglieder über VF an. Die VF-Anmeldung verlangt einen Teilnehmer, deshalb muss der Import vorher passieren.
5. **Key gelöscht oder unlesbar:** Der Admin-Login bleibt immer verfügbar. Der Admin trägt den Key neu ein. Normale Mitglieder eines VF-Vereins kommen bis dahin bewusst nicht hinein; ein lokales Passwort für sie gibt es nicht.
6. **Admin-Rechte entzogen:** Das Passwort bleibt, aber der Admin-Login lehnt ab. In einem Verein ohne Key gilt es weiter für den normalen lokalen Login.
7. **Bestand:** Die heutigen Admins von Langenselbold (alle zugleich Super-Admins) haben über VF angelegte Konten ohne Passwort. Sie melden sich weiter über VF an und erzeugen sich angemeldet selbst ihren Admin-Zugang (Passwort + TOTP einrichten im Profil; das Profil bietet das nur Konten mit Admin-Rolle an); gegenseitig können sie sich als Super-Admins Einladungs-Links erzeugen.
8. **Vorarbeit:** Der Admin-Login lässt sich schon im Ein-Verein-Betrieb bauen (Phase 0); der Verein wird erst ab Phase 3 abgefragt.

## Hilfe (Anleitung in der App)

Heute gibt es nur `Anleitung-Dienstplan.pdf` (Root) für Mitglieder: Quellen in `docs/anleitung-dienstplan/` (`anleitung.html`, `generate.cjs` mit erfundenen Beispieldaten gegen den statischen Build, Screenshots), nur Deutsch, nur Dienstplan, nur mit VF-Login, und sie veraltet, sobald jemand vergisst, sie neu zu erzeugen.

Künftig:

1. **Löschen:** `Anleitung-Dienstplan.pdf`, `docs/anleitung-dienstplan/` (Text, Generator, Screenshots) und der Abschnitt „Member guide“ in `CLAUDE.md` entfallen.
2. **Teil der App:** Die Hilfe liegt in `schedule-ui` und wird mit `nuxt generate` gebaut und ausgeliefert, also immer passend zur Version, die läuft (auch im Kiosk, ohne eigenen Server).
   - Seiten `/help` (Übersicht mit Suche) und `/help/<thema>`; eigenes Layout mit Inhaltsverzeichnis. Gedruckt wird aus dem Browser (Print-CSS ohne Kopf, Menü und „?“); eine PDF-Datei gibt es nicht mehr.
   - Inhalte als Markdown je Thema und Sprache: `schedule-ui/help/de/<thema>.md` und `help/en/<thema>.md`, mit Frontmatter (`title`, `order`, `audience`: Mitglied/Admin-Recht, später `module`). Eingelesen zur Build-Zeit (`import.meta.glob` als Text) und mit einem schlanken Markdown-Renderer dargestellt; kein CMS, keine Datenbank.
   - Bezeichnungen der Oberfläche werden nicht abgeschrieben, sondern verwiesen: `{{t:maintenance.defect.report}}` wird beim Anzeigen aus den i18n-Dateien ersetzt. Ein umbenannter Button stimmt damit in der Hilfe sofort, ein entfernter Schlüssel lässt den Test scheitern.
3. **Über „?“ erreichbar:** ein „?“-Symbol im Kopf (`nav-menu.vue`), im Kiosk-Kopf (`kiosk-header.vue`) und auf der Login-Seite. Es öffnet das Thema der aktuellen Seite: Jede Seite nennt es in `definePageMeta({ help: 'maintenance/defects' })`, ohne Angabe die Übersicht.
   - **Größere Dialoge haben ein eigenes „?“** in ihrem Kopf, das direkt zum passenden Abschnitt springt (`<HelpButton topic="maintenance/defects#melden" />`, eine gemeinsame Komponente). Es öffnet die Hilfe in einem neuen Tab bzw. einer Seitenleiste, damit die Eingaben im Dialog erhalten bleiben. Mindestens: Formulare zum Anlegen und Bearbeiten (Aufgabe, Mangel, Logbucheintrag, Inventarartikel, Vorlage, Dienst, Mitglied, Werkstattzeitraum), Störung melden, Wareneingang, Inventur, Plan erzeugen, unbesetzte Dienste, Aus Vorlagen anlegen, Duplizieren, Fragen und Material der Störungstypen, Logbuchtexte, Rechte und Rollen, VF-Key, Import. Kleine Bestätigungen (`ConfirmationDialog`) bekommen keines.
4. **Sprache:** Die Hilfe folgt der Sprache der Oberfläche; auf den Hilfeseiten lässt sie sich mit dem vorhandenen Sprachumschalter wechseln (wirkt wie in der App überall). Es gibt keinen stillen Rückfall auf die andere Sprache: fehlt ein Thema in einer Sprache, scheitert der Test.
5. **Umfang:** die ganze Anwendung, gegliedert nach Bereichen; Admin-Themen getrennt von Mitglieder-Themen:
   - Anmeldung (VF mit Sicherheitsfrage und 2FA, lokal, Registrierung, Kiosk mit PIN und Betrieb), Startseite, Profil und Kiosk-PIN, Benachrichtigungen, Trophäen, Bugliste
   - Dienstpläne: Verfügbarkeiten, veröffentlichte Pläne, Meine Dienste und ICS; Admin: Dienste und Einstellungen, Pläne erzeugen und bearbeiten, Verfügbarkeitsmatrix, unbesetzte Dienste, Export
   - Mitglieder: Liste, Status, Import (CSV/Vereinsflieger); Benutzer und Rechte; Einstellungen je Tab
   - Wartung: Übersicht, Boards und Aufgaben, Vorlagen, Werkstattplan, Mängelbuch, Inventar (Wareneingang, Inventur, Verbundmaterial), Logbuch, Material
   - Betrieb: Checklisten (Ausfüllen, QR-Code, Freigabe, Archiv), Windenbuch (Störungen, Starts, Fotos, Seile), Windenausbildung
   - Alarmanlage, Statistik
   - mit der Mandantenfähigkeit dazu: Vereinswahl, Vereinswechsel, Admin-Login und Einladung, Tab „Verein“, Module, Super-Admin
6. **Sichtbarkeit:**
   - **Vor der Anmeldung** sind nur die Anmelde-Themen lesbar (Frontmatter `public: true`: VF-Login mit Sicherheitsfrage und 2FA, lokaler Login, Registrierung, Kiosk-Login, Admin-Login und Einladung, später Vereinswahl). Das „?“ der Login-Seite führt dorthin; alle anderen Themen verlangen eine Anmeldung (Weiterleitung zum Login).
   - **Angemeldet** sind alle Themen sichtbar, auch die Admin-Themen. Die Übersicht stellt die Themen voran, die der Leser nutzen kann (Rechte aus `stores/user.ts`, später aktive Module), und kennzeichnet Admin-Themen („für Dienstplan-Admins“ usw.).
   - Die Hilfe enthält keine Geheimnisse (keine Sicherheitsantwort, keine echten Daten). Vereinsneutral formuliert, ohne Namen von Langenselbold.
7. **Screenshots:** automatisch erzeugt, je Sprache: ein Playwright-Skript (`pnpm help:screenshots`) startet den statischen Build mit den erfundenen Daten aus `e2e/support/mock-api.ts` (ersetzt `generate.cjs`), stellt die Sprache um und legt die Bilder unter `public/help/<sprache>/` ab; Markierungen per Konfiguration je Bild. Sie werden nach UI-Änderungen an den betroffenen Seiten neu erzeugt.
8. **Automatisch aktuell halten** (was sich prüfen lässt, prüft ein Test; den Text schreibt der PR):
   - Regel in `CLAUDE.md`: Jede sichtbare Änderung passt im selben PR die Hilfe in **beiden** Sprachen an (Claude schreibt die englische Fassung mit, keine gesonderte Durchsicht vor dem Merge) und erzeugt betroffene Screenshots neu; neue Seiten bekommen ein Thema, neue größere Dialoge ein „?“ mit Abschnitt.
   - `tests/help/help.spec.ts`: jede Seite unter `pages/` hat `help` (oder steht auf einer Ausnahmeliste, z. B. Druckansichten); jedes genannte Thema und jeder Abschnitt eines Dialog-„?“ (`HelpButton`) existiert in `de` und `en`; beide Sprachen haben dieselben Themen und dieselbe Überschriftenstruktur (Anker); alle `{{t:…}}`-Schlüssel, Links auf Themen und App-Routen und Bilder existieren; kein deutscher Text in den englischen Themen (wie `tests/i18n/locales.spec.ts`).
   - e2e: „?“ öffnet auf ausgewählten Seiten und in ausgewählten Dialogen das richtige Thema bzw. den Abschnitt (die Eingaben im Dialog bleiben), der Sprachwechsel schaltet den Inhalt um, ohne Anmeldung sind nur die Anmelde-Themen erreichbar, im Kiosk alle.
9. **Technik:** `/help` ist ein Kiosk-Pfad (`isKioskPath`, `kiosk.global.ts`). Eine eigene Middleware `help` lässt ohne Anmeldung nur Themen mit `public: true` (und die Übersicht mit genau diesen) durch. Das ist eine reine UI-Grenze: Die Texte liegen im ausgelieferten Bundle und enthalten deshalb nichts Vertrauliches. Keine Backend-Änderung.

### Entschieden zur Hilfe (2026-12-10)

1. Ohne Anmeldung sind nur die Anmelde-Themen erreichbar.
2. Admin-Themen sind für alle Angemeldeten sichtbar.
3. Gedruckt wird aus dem Browser, eine PDF-Datei gibt es nicht mehr.
4. Claude schreibt die englischen Texte mit jeder Änderung mit.
5. Größere Dialoge bekommen ein eigenes „?“, das zum passenden Abschnitt springt.

## Ausgangslage (Stand 2026-12-11, Migrationen bis `V3.43`)

- Keine Tabelle hat einen Vereinsbezug. `auth_user.username` ist global eindeutig, Rollen (`auth_user_roles`), Rechte (`auth_user_permissions`) und Kiosk-PIN (`auth_user.kiosk_pin`) hängen am Benutzer.
- Rollen: nur `ROLE_USER` und `ROLE_ADMIN` (`V3.7`). Rechte: `PERMISSION_SCHEDULE_MANAGE`, `_ALARM_MANAGE`, `_MAINTENANCE_MANAGE`, `_OPERATIONS_MANAGE` und `_MEMBER_MANAGE` (`V3.26`). Die Hierarchie `ROLE_ADMIN > PERMISSION_*` steht in `WebSecurityConfig#roleHierarchy`. „Windenbuch-Admin“ bedeutet Wartungs- **oder** Betriebsadmin (`MaintenanceAccess#canManageWinch`); Windenausbildung vergeben Betriebs- und Mitgliederadmins.
- Bugliste: siehe [Bugliste](#bugliste) (Admin-Sicht, Benachrichtigungen `V3.34`, Lücken).
- Envers-Auditing mit `_aud`-Tabellen (`auth_user`, `participant`, `participant_service`, `service`, `service_settings`, `service_date`, `plan`, `plan_entry`, `date_participant_availability`) und `revinfo`.
- Einzelzeilen- und Einstellungstabellen:
  - `common_settings`: Keys `min_participation_count`, `default_min_assignments`, `default_max_assignments` (`SCHEDULE_KEYS`, `V3.42`), `security_feature_question`, `security_feature_answer`, `alarm_password` und `vf_api_key`. Frage, Antwort und Key stehen in `INTERNAL_KEYS`; der Key ist AES-256-GCM-verschlüsselt mit AAD = Setting-Key.
  - `selected_state`
  - `winch_book_setting` (id `winch-book`, mit Defekt-Gerät und `winch_driver_service_id`)
  - `member_status` (Statusliste des Vereins)
  - `winch_logbook_text` (PK `text_key`, Vorlagen der Logbuchtexte)
- Lesen mit reinem JDBC, also vorbei an Hibernate und `@TenantId`:
  - `AchievementTexts` liest `achievement_text`, das global bleibt.
  - `WinchLogbookTexts` liest `winch_logbook_text`, das je Verein gilt. Das braucht einen expliziten Vereinsfilter, und der Cache muss je Verein getrennt sein.
- VF: `vf.api.url` global, der Key nur aus `common_settings` (`VFApiKeyStore`). Öffentlich ist nur `GET /auth/login-options` → `{ vfLogin, securityQuestion }`. Mit Key gilt: Ohne Frage wird kein Key gespeichert (`428`), und der Login ist geschlossen (`503`). Die Antwort wird vor jedem VF-Aufruf geprüft. `VFConnector` hält die VF-Sitzung für den Mitgliederimport im Speicher, nach Benutzername. Konten, die der VF-Login anlegt, haben als Passwort die E-Mail im Klartext (nie gültig).
- Lokale Registrierung `/auth/signup` mit Registrierungsschlüssel des Teilnehmers (`pages/register.vue`).
- Keine Feature-Flags und kein FF4j mehr (`V3.19`–`V3.21`). Trophäen sind immer aktiv.
- Admins arbeiten schon heute als anderer Benutzer (`POST /user/{id}/impersonate`, nicht als Admin, JWT-Claim `impersonator`, Banner in `nav-menu.vue`).
- Die Alarmanlage meldet sich per Header `X-Alarm-Passphrase` (`AlarmPassphraseFilter`, Wert aus `common_settings`).
- Kiosk: Betrieb je Gerät im Cookie `kioskOperation` (Winden-, Flug-, Werkstattbetrieb), Sperre bei Fehlversuchen im Speicher nach Benutzername.
- Statistik (`statistics`): reine Lesezugriffe, prüft je Endpunkt die Rechte des Bereichs.
- Logo statisch in `schedule-ui/assets/logo.png`, Farben statisch in `app.config.ts`.
- Geplante Jobs: nur `UserCleanupJob`. Kein `@Async`.
- Zeitzonen: Die JVM läuft überall fest in UTC (`Dockerfile`, `mvnw spring-boot:run`), kein Wert hängt mehr an ihr. Zeitpunkte sind `Instant` in `timestamptz`, Kalendertage `LocalDate` in `date`, „heute“ kommt nur aus `ClubClock` (`schedule.calendar.timezone`; seit Phase 0.6, siehe [Bereinigung der Zeitbehandlung](#bereinigung-der-zeitbehandlung)).
- 2 native Queries (`LogbookEntryRepository`).
- Heute global eindeutig, künftig je Verein:
  - `participant.email` (`unique_email`) und `service.servicename`
  - `maintenance_aircraft.registration`
  - `member_status.name`
  - `winch_day.day_date`, `winch_rope (name, retirement_key)`, `winch_incident_type.name`
  - `winch_logbook_text.text_key` (PK)
  - `alarm.alarm_timestamp`, `alarm_device_status.alarm_timestamp`
  - `common_settings.key`
  - `user_achievement (user_id, achievement_key)`
  - Alle übrigen Eindeutigkeiten hängen an einer Elternzeile und sind damit schon vereinsgebunden.

## Rollback während der Umsetzung

> **Historisch:** Dieser Abschnitt galt bis zum Abschluss am 2026-12-15. Skripte, Werkzeug und Test sind entfernt. Der Weg zurück ist seitdem der Dump, den `build-and-run.sh` vor jeder Migration zieht (README, „Dumps and going back“).

Solange die Mandantenfähigkeit nicht abgeschlossen ist, muss sich das **gesamte System** jederzeit auf den Stand vor der Mandantenfähigkeit zurücksetzen lassen: Datenbank, Backend und Frontend. So bleibt der alte Stand nutzbar, lokal (Arbeit in einem anderen Branch, z. B. `main` oder ein Bugfix-Branch, gegen dieselbe Datenbank) und in Produktion (ein Deploy geht schief oder ein Fehler zeigt sich erst im Betrieb). Abgeschlossen ist die Mandantenfähigkeit erst mit einer ausdrücklichen Entscheidung (Eintrag in [Vorarbeiten und Änderungen am Plan](#vorarbeiten-und-änderungen-am-plan)); erst danach dürfen Schritte folgen, die nicht mehr zurückgehen.

**Bezugspunkt:** der letzte Stand vor der ersten Migration der Mandantenfähigkeit (heute `V3.43`), als Git-Tag (`pre-tenancy`) und als Image-Tag von API und UI. Phase 0 ist im Ein-Verein-Betrieb nützlich und kann einzeln zurückgenommen werden; jeder ihrer PRs bekommt dafür einen eigenen Bezugspunkt (Tag vor dem PR).

### Datenbank

Flyway kennt in der freien Version kein `undo`. Deshalb:

1. **Rückbauskript je Migration:** Zu jeder Migration ab dem Bezugspunkt gehört ein Skript `src/main/resources/db/rollback/U<version>__<name>.sql` (außerhalb von `spring.flyway.locations`, damit Flyway es nie ausführt). Es stellt das Schema des Vorgängers wieder her und **überführt die Daten zurück**, auch die, die erst nach der Migration entstanden sind (z. B. Rollen, Rechte und PIN aus `tenant_membership*` zurück nach `auth_user_roles`/`auth_user_permissions`/`auth_user.kiosk_pin`, `timestamptz` → `timestamp`, `date` → `timestamp`, `tenant_id`-Spalten, RLS-Policies, neue Tabellen und Eindeutigkeiten zurück). Am Ende löscht es seine Zeile aus `flyway_schema_history`. Die Skripte werden in umgekehrter Reihenfolge ausgeführt, jedes in einer Transaktion.
2. **Zurück nur, solange es eindeutig geht:** Hat ein zweiter Verein Daten, lässt sich nichts verlustfrei zurückführen. Das Rückbauskript von `V4` bricht dann mit einer klaren Meldung ab (Prüfung `SELECT count(*) FROM tenant > 1` am Anfang). Weitere Vereine werden in Produktion deshalb erst nach dem Abschluss angelegt.
3. **Nicht umkehrbare Schritte** werden vermieden oder ausdrücklich begründet. Das Umschlüsseln der Settings auf AAD `tenantId:key` (Format `v2:`) braucht einen Rückweg auf das alte Format (Java-Rückbau oder alte Werte bis zum Abschluss aufbewahren). Spalten und Tabellen werden bis zum Abschluss **nicht gelöscht**, nur ergänzt; was entfällt (z. B. `request.participant_id`, `auth_user_roles`), wird erst nach dem Abschluss in einer eigenen Migration entfernt.
4. **Werkzeug:** `./build-and-run.sh rollback --to <version>` (und ein Gegenstück für die lokale DB, z. B. `schedule-api/scripts/db-rollback.sh --to <version>`) zieht zuerst einen `pg_dump`, führt die Rückbauskripte bis zur Zielversion aus, prüft danach `flyway_schema_history` und startet API und UI aus dem passenden Tag. Der Dump bleibt liegen, so dass sich auch der Rückbau selbst zurücknehmen lässt (Wiederherstellen statt erneut migrieren).
5. **Dump vor jeder Migration:** Vor jedem Deploy einer Migration der Mandantenfähigkeit zieht `build-and-run.sh` automatisch einen `pg_dump` (mit Version und Datum im Namen). Das ist die zweite Sicherung, falls ein Rückbauskript fehlschlägt; die Daten seit dem Dump gehen dabei allerdings verloren, deshalb ist das Rückbauskript der Normalweg.
6. **Lokal mit mehreren Branches:** Neben dem Rückbau darf jeder Branch eine eigene lokale Datenbank nutzen (Datenbankname per Umgebungsvariable in `application.properties`, z. B. `schedule_tenancy`), damit der Wechsel zwischen Branches keinen Rückbau braucht. Achtung: Flyway ignoriert auf `main` die unbekannten neueren Migrationen (`ignoreMigrationPatterns` = `*:future`), startet also ohne Fehler und scheitert erst zur Laufzeit an `NOT NULL`-Spalten oder RLS. Wer den Branch wechselt, muss deshalb bewusst zurückbauen oder die andere Datenbank wählen; der Stand der Mandantenfähigkeit prüft beim Start, ob `flyway_schema_history` zu ihm passt, der alte Stand kann das nicht.

### Anwendung

- API und UI eines Stands gehören zusammen: Images werden mit Git-Tag bzw. Commit getaggt, `build-and-run.sh` kann einen Tag starten (`--tag`), statt neu zu bauen.
- Gespeicherte Zustände im Browser, die der neue Stand einführt (letzter Verein im `localStorage`, JWT mit Claim `tenant`), dürfen den alten Stand nicht stören: Der alte Code ignoriert unbekannte Claims und Schlüssel; nach einem Rückbau melden sich alle neu an (der neue Stand hat einen eigenen Signaturschlüssel oder der Rückbau tauscht ihn).

### Nachweis

- **CI-Test je Migration (Testcontainers-Postgres, siehe Phase 7):** Bestand vom Bezugspunkt laden (Testdaten wie in Produktion: Admins, Mitglieder, Pläne, Wartung, Windenbuch), hochmigrieren, Daten über den neuen Stand ändern, zurückbauen und prüfen: Schema gleich dem des Bezugspunkts (Vergleich `pg_dump --schema-only`), alle Zeilen da, Rollen/Rechte/PIN wie vorher, neue Daten richtig zurückgeführt. Danach laufen die Integrationstests des Bezugspunkts gegen die zurückgebaute Datenbank.
- Vor jedem Produktions-Deploy einer Migration: Hoch- und Rückbau an einer Kopie der Produktionsdaten, dann mit dem alten Image starten und anmelden.
- Jeder PR mit Migration enthält das Rückbauskript; ohne Skript kein Merge (Prüfung im Test: zu jeder Migration nach dem Bezugspunkt gibt es ein `U`-Skript).

### Nach dem Abschluss

*(erledigt am 2026-12-15)* Mit der Entscheidung „abgeschlossen“ werden Rückbauskripte, Werkzeug und Test entfernt, die nicht mehr gebrauchten Spalten und Tabellen gelöscht (eigene Migration, auch `common_settings.legacy_value`; `VFApiKeyStore` liest dann kein `v1:` mehr) und erst dann weitere Vereine angelegt. `CLAUDE.md` bekommt den Rückbau nur für die Dauer der Umsetzung (Abschnitt mit Befehl und der Regel „jede Migration mit `U`-Skript“), danach fliegt er wieder heraus.

## Phase 0 – Vorarbeiten im Ein-Verein-Betrieb (`V3.x`, vor `V4`)

Diese Änderungen sind ohne Mandantenfähigkeit nützlich und nehmen den späteren Phasen Risiko ab. Jede ist ein eigener PR.

1. **Super-Admin:** `ROLE_SUPER_ADMIN` in `UserRole` und im Check-Constraint, nicht in `assignable()`, nicht in der Hierarchie über `ROLE_ADMIN`. Migration: alle heutigen `ROLE_ADMIN` bekommen zusätzlich `ROLE_SUPER_ADMIN`; `app.bootstrapSuperAdmin` nur für leere Installationen. Vergeben und Entziehen erst einmal per API für Super-Admins (die Seite folgt in Phase 5).
2. **Bugliste:** Owner-Regeln wie unter [Bugliste](#bugliste): Owner sehen, bearbeiten und löschen nur ihre eigenen Wünsche, Super-Admins alle; Status nur Super-Admins. Damit sind die drei Lücken geschlossen (`fetch`, `save` fremder Wünsche/Status, `delete`). Benachrichtigungen an Super-Admins statt an `ROLE_ADMIN`. UI: Statusauswahl und Abschließen/Ablehnen nur für `isSuperAdmin`, Löschen für Owner und Super-Admins.
3. **Admin-Login** mit Passwort, TOTP und Einladungs-/Rücksetz-Link, noch ohne Vereinswahl. *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*
4. **Zufälliger BCrypt-Hash** statt E-Mail im Passwortfeld bei VF-Konten, dazu eine Migration für die bestehenden Konten. Wer schon ein lokales Passwort hat, behält es. *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*
5. **Hilfe** wie unter [Hilfe](#hilfe-anleitung-in-der-app): PDF-Anleitung und `docs/anleitung-dienstplan/` löschen, HTML-Hilfe für die ganze Anwendung in Deutsch und Englisch mit „?“, Screenshots und Tests. Erst mit diesem PR kommt die Hilfe in `CLAUDE.md` (eigener Abschnitt mit Aufbau, Regel „Hilfe im selben PR in beiden Sprachen anpassen“ und Screenshot-Befehl; der Abschnitt „Member guide“ entfällt). Die Themen zu Super-Admin, Admin-Login und Bugliste aus den Punkten 1–4 gehören hinein. Ab hier passt jede weitere Phase die Hilfe im selben PR an. *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*
6. **Bereinigung der Zeitbehandlung** wie unter [Bereinigung der Zeitbehandlung](#bereinigung-der-zeitbehandlung). *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*

### Bereinigung der Zeitbehandlung

Ziel: Kein gespeicherter oder berechneter Wert hängt mehr von der Zeitzone der JVM ab. Es gibt danach nur noch drei Arten: **Zeitpunkte** (`Instant` in `timestamp with time zone`), **Kalendertage** (`LocalDate` in `date`) und **Ortszeiten des Vereins** (`LocalDateTime`/`LocalTime`, bewusst ohne Zone). „Heute“ und „jetzt als Ortszeit“ kommen nur aus einer Stelle mit `schedule.calendar.timezone`, die in der Mandantenfähigkeit je Verein umgestellt werden kann.

Stand vor der Umsetzung (2026-12-10), was an der JVM-Zone hing (umgesetzt am 2026-12-12, Abweichungen in der [Tabelle](#vorarbeiten-und-änderungen-am-plan)):

- `Instant` in `timestamp` **ohne** Zone: `winch_training.created_at`/`updated_at`, `participant_winch_role.granted_at`, `winch_rope_retirement.retired_at`. Hibernate schreibt die Wanduhrzeit der JVM (Produktion: UTC).
- `java.util.Date` für Kalendertage: `participant.date_of_birth` (`date`), `service_date.date` (`date`), `date_participant_availability.date` (`date`), `plan.date_from`/`date_until` (`timestamp`!), jeweils auch in den `_aud`-Tabellen; dazu `ImportedParticipant`, `AvailabilityMatrix`, `SettingsService`, `ScheduleStatisticsService`, `PlanRepository#findHistoryEntries`/`#findHistoryAnswers` (Parameter `before`) und `PlanService#HISTORY_WITHOUT_START`.
- `java.util.Date` für einen Zeitpunkt: `request.created_at` (`timestamptz`, unkritisch, aber uneinheitlich).
- Umrechnungen mit der JVM-Zone: `ZoneId.systemDefault()` in `Participant` (Alter), `ParticipantService`, `VFMemberImportService`, `Plan`, `PlanService`, `PlanBalancer`, `PlanDayCommentService` (Tage des Plans), `SettingsService` (Feiertage), `ScheduleStatisticsService`; `SimpleDateFormat` ohne Zone in `ParticipantAssignment`, `DateAssignment`, `PlanService` und im `Date`-Serializer von `JacksonConfig` (`yyyy-MM-dd`); `LocalDate.now()` ohne Zone in `Participant#getAge` und `MaintenanceAircraftService`.
- In Ordnung und bleibt: `plan_day_comment.comment_date` (`LocalDate` in `date`, `V3.43`; nur der Abgleich mit den Plangrenzen hängt an `Plan#dateFrom`), `plan_entry.start_time`/`end_time` (`LocalDateTime`, Ortszeit des Vereins, ICS rechnet mit `schedule.calendar.timezone` um), `service_settings`/`service_date` Uhrzeiten (`LocalTime`), alle übrigen `Instant` in `timestamptz`, alle `LocalDate` in `date`. `JwtUtils` nutzt `Date` nur für Zeitpunkte (unkritisch).
- Alarm: `alarm.alarm_timestamp`/`system_timestamp`, `alarm_device_status.alarm_timestamp` sind `LocalDateTime`, wie das Gerät sie schickt. Bleibt so, wird aber als „Ortszeit des Geräts = Ortszeit des Vereins“ dokumentiert; vor der Umsetzung prüfen, in welcher Zone das Gerät sendet.

Schritte (eigene PRs, in dieser Reihenfolge):

1. **JVM-Zone festschreiben:** `-Duser.timezone=UTC` im `ENTRYPOINT` des `schedule-api/Dockerfile` (und `TZ=UTC`), damit sich das Verhalten nicht mit dem Basis-Image ändert. Das ist die Voraussetzung für die Migrationen unten (pgjdbc setzt die Sitzungszone der Datenbank aus der JVM-Zone, die Umwandlung `timestamp` → `timestamptz` liest die alten Werte in dieser Zone).
2. **Zeitpunkte:** die vier `timestamp`-Spalten mit `Instant` per Flyway auf `timestamp with time zone` umstellen (`ALTER TABLE … ALTER COLUMN … SET DATA TYPE timestamp with time zone`, läuft auf Postgres und H2; die alten Werte sind UTC-Wanduhrzeit und werden mit Sitzungszone UTC richtig übernommen). `Request#createdAt` wird `Instant`.
3. **Kalendertage:** `Participant#dateOfBirth`, `ServiceDate#date`, `DateParticipantAvailability#date`, `Plan#dateFrom`/`dateUntil` und die abhängigen Klassen werden `LocalDate`. `plan.date_from`/`date_until` (und `plan_aud`) werden `date`; vorher an einer Kopie der Produktionsdaten prüfen, dass alle Werte auf 00:00 UTC stehen (sonst würde das Abschneiden einen Tag verschieben).
   - API: Der `Date`-Serializer liefert schon heute `yyyy-MM-dd`, `LocalDate` liefert dasselbe – die Antworten ändern sich nicht. Eingehend akzeptiert ein Deserializer übergangsweise auch volle ISO-Zeitstempel (die UI schickt heute UTC-Mitternacht) und nimmt davon das UTC-Datum; danach die UI auf reine Datumswerte umstellen und den Übergang entfernen.
   - Der `Date`-Serializer in `JacksonConfig` entfällt danach.
4. **Eine Uhr für den Verein:** eine Bean (z. B. `ClubClock` mit `today()`, `now()` als `LocalDateTime`, `zone()`), gespeist aus `schedule.calendar.timezone`; alle Stellen, die heute `LocalDate.now(zone)` selbst bilden (Windenbuch, Checklisten, Logbuch, Statistik, ICS, Kiosk-Sperre …) und die beiden ohne Zone nutzen sie. In der Mandantenfähigkeit liefert sie die Zone des aktiven Vereins, falls die Zeitzone je Verein kommt. Tests können die Uhr festsetzen.
5. **Plangenerierung (heikel, siehe `CLAUDE.md`):** In `PlanService` (Stand 2026-12-11 u. a. Z. 245, 301–318 PDF mit Tageskommentar, 472 und 501 Historie, 548, 657–820), `PlanBalancer` (Z. 488), `PlanHistory`/`PlanRepository` (Historie), `Plan` (Z. 68), `ParticipantAssignment` und `DateAssignment` werden **nur** Typen und Datumsvergleiche ersetzt (`Date` + `SimpleDateFormat`/`systemDefault()` → `LocalDate`), keine Logik, keine Reihenfolge, keine Tie-Breaks. Nachweis: Die bestehenden Tests (`PlanServiceUnitTest`, `PlanServiceMinimumAgeUnitTest`, `PlanServiceUnassignableDateUnitTest`, `PlanServiceSpreadUnitTest`, `PlanServiceAssignmentRangeUnitTest`, `PlanBalancerUnitTest`, `PlanBalancerRangeUnitTest`, `PlanHistoryUnitTest`, `PlanServiceInvariantUnitTest`) bleiben unverändert grün; ein zusätzlicher Test erzeugt dieselben Pläne unter verschiedenen JVM-Zonen und vergleicht sie. Dem Auftraggeber werden die geänderten Zeilen genannt; erwartetes Ergebnis: gleiche Pläne wie bisher in Produktion (UTC), lokal unter Europe/Berlin keine verschobenen Tage mehr.
6. **Absichern:**
   - Die Backend-Tests laufen zusätzlich in einer weit entfernten Zone (Surefire-Lauf mit `-Duser.timezone=Pacific/Kiritimati`, UTC+14, und einer mit UTC−10), damit Abhängigkeiten von der JVM-Zone auffallen.
   - ArchUnit-Regeln: kein `java.util.Date` in Entities und DTOs, kein `ZoneId.systemDefault()`, kein `LocalDate.now()`/`LocalDateTime.now()` ohne Zone außerhalb von `ClubClock`, kein `SimpleDateFormat`; `Instant`-Felder nur auf `timestamptz` (Test gegen das Schema).
   - `CLAUDE.md` bekommt die Regel: Zeitpunkte `Instant` + `timestamptz`, Tage `LocalDate` + `date`, Ortszeiten nur mit Begründung, „heute“ nur über `ClubClock`.

## Phase 1 – Datenmodell (Flyway `V4.x`)

Aufgeteilt in drei Schritte (2026-12-13), jeder läuft für sich mit genau einem Verein:

- **1.1** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: Vereinstabellen mit Bestandsverein und Modulen, `tenant_id` an allen Vereinstabellen, Eindeutigkeiten je Verein, Autor der Bugliste am Konto, dazu `@TenantId` aus Phase 2 (Punkt 1).
- **1.2** *(umgesetzt)*: `tenant_membership` mit Rollen, Rechten, PIN und `display_name`, **zusammen** mit der Umstellung des Codes, der sie liest und schreibt (Phase 2, Punkt 2). Nur kopierte Daten wären nach der ersten Änderung auf der Benutzerseite veraltet.
- **1.3** *(umgesetzt)*: RLS mit eigener DB-Rolle (Punkt 7) samt Transaktionsvariable (Phase 2, Punkt 3) und das Umschlüsseln der Secrets auf AAD mit Verein. Dabei ersetzt `current_setting('app.tenant_id')` den festen Vorgabewert der `tenant_id`-Spalten. Ein zweiter Verein darf trotzdem erst mit Phase 2 angelegt werden (bis dahin liefert `CurrentTenant` fest Langenselbold).

`platform_audit_log` entsteht erst mit Phase 5, die es beschreibt. Die Vorlage mit den Vorgaben für neue Vereine (Punkt 4) kommt mit der Vereinsanlage in Phase 4/5.

1. **Neue Tabellen**
   - `tenant`: id, `slug` (eindeutig), name, short_name, Status `ACTIVE`/`DISABLED`/`DELETION_PENDING` (Check-Constraint), `deletion_due_at`.
   - `tenant_branding`: Logo und Favicon als `bytea` mit Content-Type, `primary_color` (Check-Constraint auf eine feste Palette, damit Kontraste stimmen).
   - `tenant_module`: (tenant_id, module) eindeutig, Check-Constraint auf `SCHEDULE`, `MAINTENANCE`, `DEFECTS`, `INVENTORY`, `LOGBOOK`, `CHECKLISTS`, `WINCH`, `ALARM`, `ACHIEVEMENTS`, `STATISTICS` (siehe [Module](#module)).
   - ~~`tenant_vf_config`~~ entfällt. Der verschlüsselte Key bleibt als `vf_api_key` in `common_settings`, das ohnehin `tenant_id` bekommt. Sicherheitsfrage und Antwort bleiben in `common_settings` und gelten damit je Verein.
   - `tenant_membership`: (tenant_id, user_id) eindeutig, `kiosk_pin`, `display_name`, `deleted_at`; darunter `tenant_membership_role` (`ROLE_USER`, `ROLE_ADMIN`) und `tenant_membership_permission` (Check-Constraints wie heute).
   - `tenant_invitation` (aus Phase 0, um `tenant_id` erweitert): Token-Hash, Konto, Zweck (`ADMIN_SETUP`/`PASSWORD_RESET`), `expires_at`, `used_at`.
   - `platform_audit_log`: Super-Admin, Verein, Aktion (Anfrage beim Arbeiten als Verein, Modul an/aus mit entzogenen Rechten, Vereinsstatus), Methode, Pfad, Zeitpunkt.
2. **`auth_user` wird globale Identität:** E-Mail, Passwort, TOTP, `deleted_at` und die globale Rolle `ROLE_SUPER_ADMIN`. `ROLE_USER`/`ROLE_ADMIN`, Rechte und PIN ziehen in die Mitgliedschaft um.
3. **`tenant_id` (NOT NULL, FK auf `tenant` mit `ON DELETE CASCADE`, Index) an jede Vereinstabelle** – auch an Kindtabellen und `_aud`-Tabellen, damit die RLS-Policies einheitlich sind und native und JDBC-Abfragen abgedeckt werden.
   - Betroffen sind:
     - `participant*` (auch `participant_winch_role`), `member_status`
     - `service*`, `plan*` (auch `plan_day_comment`), `date_participant_availability`
     - `common_settings`, `selected_state`
     - alle `maintenance_*` (auch `_inventory_stock`, `_inventory_compatibility`, `_material_usage`, `_logbook_*`)
     - `operations_*`
     - alle `winch_*` (auch `_training`, `_logbook_text`, `_rope_retirement*`, `_incident_question`/`_answer`/`_material`, `_incident_type_material`, `_launch_count`)
     - `alarm`, `alarm_device_status`
     - `user_achievement`
   - Mit **nullable** `tenant_id`: `user_notification` (`NULL` für Plattform-Benachrichtigungen der Bugliste; RLS-Policy `tenant_id IS NULL OR tenant_id = …`) und `request` (nur Anzeige, ohne RLS, siehe Bugliste).
   - **Nicht** betroffen: `country`, `state`, `holiday`, `state_holiday`, `request_comment`, `achievement_text`, `revinfo`, `auth_user`, `auth_role`.
4. **Eindeutigkeiten je Verein:** alle unter Ausgangslage genannten global eindeutigen Spalten bekommen `tenant_id` dazu, z. B. `(tenant_id, email)`, `(tenant_id, servicename)`, PK `winch_logbook_text (tenant_id, text_key)` und `user_achievement (tenant_id, user_id, achievement_key)`. `winch_book_setting` und `selected_state` werden zu einer Zeile je Verein. Ein neuer Verein bekommt bei der Anlage die Vorgaben: Seile, Störungstypen mit Frage, Logbuchtexte, Mitgliedsstatus, Windenbuch-Einstellung und die Dienstplan-Settings (`min_participation_count`, `default_min_assignments`/`default_max_assignments`; `SettingsService#serviceRangeDefaults` fällt ohne Zeile ohnehin auf 2/5 zurück). Diese Vorgaben kommen aus einer Vorlage (heute stehen sie nur in den Migrationen). Sie sind Einstellungen und dürfen nicht in Code-Konstanten landen.
5. **Bugliste:** `request.author_user_id` und `request.tenant_id` anlegen, aus `participant_id` befüllen und `participant_id` danach entfernen (siehe [Bugliste](#bugliste)).
6. **Bestandsmigration:**
   - Den Verein „Aero-Club Langenselbold“ mit fester ID anlegen und alle Zeilen damit befüllen.
   - Jedem Benutzer eine Mitgliedschaft mit seinen bisherigen Rollen (`ROLE_USER`/`ROLE_ADMIN`), Rechten und seiner PIN geben. `ROLE_SUPER_ADMIN` bleibt am Konto.
   - Alle Module aktivieren, `ALARM` nur hier.
   - `common_settings` mit `vf_api_key`, Sicherheitsfrage und Antwort wandern zu Langenselbold. Vorher prüfen, dass Frage und Antwort in Produktion gesetzt sind, sonst ist der VF-Login nach dem Deploy geschlossen.
   - Die verschlüsselten Werte sind heute nur an den Setting-Key gebunden (AAD). Sobald sie auch an den Verein gebunden werden (AAD `tenantId:key`, Format `v2:`), müssen sie neu verschlüsselt werden. SQL kann das nicht; dafür braucht es eine Java-Migration oder ein Umschlüsseln beim ersten Lesen (`v1` lesen, `v2` schreiben). Dasselbe gilt für TOTP-Secrets aus Phase 0, falls sie an den Verein gebunden werden (Vorschlag: nicht, sie gehören zum Konto).
   - Zu jedem Schritt gehört das Rückbauskript (siehe [Rollback während der Umsetzung](#rollback-während-der-umsetzung)); alte Spalten und Tabellen (`auth_user_roles`, `auth_user_permissions`, `auth_user.kiosk_pin`, `request.participant_id`) bleiben bis zum Abschluss stehen.
   - Ablauf je Tabelle: Spalte nullable anlegen → befüllen → NOT NULL. Die Migration muss auf Postgres und H2 laufen, die Entity-Mappings müssen passen (die Tests erzeugen das Schema per Hibernate).
7. **RLS nur für Postgres:** herstellerspezifischer Ordner (`spring.flyway.locations=classpath:db/migration,classpath:db/vendor/{vendor}`).
   - `ENABLE` und `FORCE ROW LEVEL SECURITY`, Policy `tenant_id = current_setting('app.tenant_id')`.
   - Die Anwendung nutzt eine DB-Rolle, der die Tabellen nicht gehören; Flyway läuft als Eigentümer.

## Phase 2 – Backend-Grundlagen

Aufteilung in Teilschritte (Branch `tenancy_phase2`):

- **2.1** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: Verein der Sitzung, Punkte 2, 3, 4 und 7.
- **2.2** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: fremde IDs und Querverweise (Punkt 5), Namen in Kommentaren der Bugliste (Punkt 8), Datumsfilter auf Postgres (Punkt 9).
- **2.3** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: Module (Punkt 6), nur Backend. Die Seite zum Schalten kommt mit Phase 5, das Ausblenden in der UI mit Phase 6.

1. **Vereinsbasis für Entities:** `AbstractTenantEntity extends AbstractPersistentEntity` mit Hibernate `@TenantId` (automatischer Filter, die Spalte wird beim Speichern gesetzt). `CurrentTenantIdentifierResolver` liest aus einem `TenantContext`. Ein ArchUnit-Test stellt sicher, dass jede Entity der Vereinspakete davon erbt.
2. *(umgesetzt mit 2.1)* **`TenantContext`** wird im `AuthTokenFilter` aus dem JWT gesetzt. Rollen und Rechte werden bei jeder Anfrage aus der Mitgliedschaft gelesen (Änderungen wirken sofort), `ROLE_SUPER_ADMIN` aus dem Konto. Eine gelöschte Mitgliedschaft oder ein deaktivierter Verein ergeben `403`.
3. **RLS-Variable** *(umgesetzt mit 1.3, anders als geplant: `TenantDataSource` setzt sie an jeder Verbindung aus dem Pool)*. Die Hibernate-Sitzung behält ihre Verbindung, deshalb muss der Verein feststehen, bevor sie beginnt, und darf sich darin nicht ändern. *Mit 2.1 gelöst:* Für Kontexte ohne Verein (Jobs, Plattformseiten, Bugliste) braucht es eine ausdrückliche Lösung, kein stilles „alles sehen“.
   - Dazu gehören auch die Pfade **vor** dem Login: `VFApiKeyStore` (VF-Login, `login-options`) und der Admin-Login bekommen den Verein als Parameter und setzen Kontext und RLS-Variable selbst, statt einen `TenantContext` aus dem JWT zu erwarten.
   - JDBC-Leser (`WinchLogbookTexts`) filtern ausdrücklich nach dem Verein und cachen je Verein.
4. *(umgesetzt mit 2.1)* **Verein über Thread-Grenzen tragen:** Die Trophäen-Vergabe nach dem Commit (neue Transaktion) und die Benachrichtigungen bekommen den Verein mit (Wrapper für Runnable/TransactionSynchronization). `@Scheduled`-Jobs (`UserCleanupJob`) laufen je Verein in einer Schleife.
5. *(umgesetzt mit 2.2; fremde IDs im Request-Body verhalten sich wie unbekannte, also meist `400`)* **Fremde Vereins-IDs → `404`** (nicht `403`), damit sich keine IDs erraten lassen. Native Queries und `LogbookEntryRepository#deleteDefectLinks`/`#deleteByAircraftId` gezielt prüfen. Querverweise im Request-Body müssen zum Verein gehören: `aircraftId`, `itemId`, `assigneeIds`, `templateIds`, `compatibleItemIds`, `serviceId`/`winchDriverService`, `studentId`/`instructorId`, `ropeId`/`typeId` usw.
6. *(umgesetzt mit 2.3)* **Module:** `ModuleAccess`, die Annotation `@RequiresModule` und die Regeln unter [Module](#module), einschließlich Rechtevergabe (`400`) und Rechteentzug beim Abschalten. Trophäen werden damit erstmals abschaltbar (`ACHIEVEMENTS`). `GET /tenant/current` liefert Verein, Branding und aktive Module.
7. *(umgesetzt mit 2.1)* **`CurrentTenant.LANGENSELBOLD` entfernen:** Die Konstante ist nur der Übergang, solange es genau einen Verein gibt. Die Verwendungen in `@ColumnDefault` (`AbstractTenantEntity`, `ParticipantServiceEntity`) sind mit 1.3 entfallen, die in `CurrentTenant#id()` mit dem `TenantContext` (Punkt 2). Derselbe Vorgabewert steht auch in `V4.3`. Ohne gesetzten Verein gibt es einen Fehler, keinen Rückfall auf Langenselbold. Tests bekommen die ID als eigene Testkonstante. Ein Test stellt sicher, dass weder die Konstante noch die feste ID im Produktivcode steht (Ausnahme: die Migrationen `V4.0`–`V4.3`, die nicht mehr geändert werden).
8. *(umgesetzt mit 2.2, `V4.6`)* **Namen in Kommentaren der Bugliste:** Die Namen der Kommentarautoren werden heute über Teilnehmer und Mitgliedschaften des aktuellen Vereins aufgelöst. Ein Super-Admin oder Mitglied eines anderen Vereins hätte dort keinen Namen. Deshalb den Namen beim Schreiben in `request_comment` mitspeichern, wie `request.author_name` (Migration mit Rückbauskript).
9. *(umgesetzt mit 2.2)* **Datumsfilter auf Postgres:** Das Checklisten-Archiv und die Logbuch-Liste antworten auf Postgres mit `500`, weil Postgres den Typ eines leeren Datumsparameters in `:dateFrom IS NULL` nicht bestimmen kann. Der Fehler hat nichts mit RLS zu tun und fällt auf H2 nicht auf. Lösung: `CAST(:dateFrom AS LocalDate) IS NULL`, mit einem Test auf Postgres.

## Phase 3 – Anmeldung, Vereinswechsel, Kiosk

*Umgesetzt auf dem Branch `tenancy_phase3`, Abweichungen siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan).* Offen aus dieser Liste: der Claim `superAdminImpersonator` (Punkt 1, kommt mit der Impersonation in Phase 5) und die Anzeige von Logo und Favicon auf der Login-Seite (Punkt 7, umgesetzt in Phase 4).

1. **JWT-Claims:** `sub` (Benutzer), `tenant`, Kiosk-Claim wie heute, `loginMethod` (`local`/`vf`/`admin`/`kiosk`).
   - Der bestehende Claim `impersonator` (Admin arbeitet als Benutzer) bleibt.
   - Die Plattform-Impersonation braucht einen eigenen Claim (`superAdminImpersonator`), damit Protokoll und Banner beide Fälle unterscheiden.
   - Die Benutzer-Impersonation ist nur innerhalb des aktiven Vereins möglich.
2. **Lokaler Login:** E-Mail + Passwort. Bei einem Verein geht es direkt hinein. Bei mehreren gibt es eine Auswahlseite (`GET /auth/tenants`); `POST /auth/switch-tenant/{id}` stellt ein neues Token aus (nur zu eigenen Mitgliedschaften, nie in Impersonations- oder Kiosk-Sitzungen). RLS zeigt nur Mitgliedschaften des aktiven Vereins: `GET /auth/tenants` braucht dafür eine eigene Lösung, z. B. eine Policy, die zusätzlich die eigenen Mitgliedschaften des angemeldeten Kontos zeigt (`app.user_id`). Der letzte Verein steht im `localStorage`. Nur für Vereine ohne VF-Key: Wer in einem VF-Verein Mitglied ist, wählt diesen Verein über den VF-Login.
3. **VF-Login:** „Mit Vereinsflieger anmelden“ zeigt eine Vereinsauswahl (`GET /public/tenants?vf=true`, nur Vereine mit gesetztem Key, `VFApiKeyStore#isEnabled(tenant)`).
   - Die Login-Seite schaltet heute ganz auf VF um, wenn ein Key gesetzt ist. Künftig zeigt sie das lokale Formular und zusätzlich den VF-Button, sobald mindestens ein Verein VF nutzt. Dazu kommt immer der Link zum Admin-Login.
   - `GET /auth/login-options?tenant=` liefert `{ vfLogin, securityQuestion }` des gewählten Vereins, nie den Key.
   - `VFConnector#signIn(tenant, …)` nutzt die VF-Konfiguration dieses Vereins, verlangt einen Teilnehmer in diesem Verein (Vereins-Admins ausgenommen) und legt Konto bzw. Mitgliedschaft an. Die Antwort auf die Sicherheitsfrage wird vor dem VF-Aufruf gegen die Einstellung dieses Vereins geprüft. Die VF-Sitzung für den Import wird nach (Verein, Benutzer) gemerkt.
   - **Für alle Logins (aus 2.1):** Der gewählte Verein muss schon in einem Filter feststehen (Parameter oder Header, nicht im Request-Body), weil die Hibernate-Sitzung vor dem Controller beginnt und ihren Verein behält. `AuthTokenFilter` nimmt bis dahin den einzigen aktiven Verein (`Tenants#onlyActive`); bei mehreren kommt niemand hinein.
4. **Admin-Login:** Vereinswahl ergänzen (`POST /auth/admin/signin` mit `tenant`). Für Super-Admins ist der Verein optional.
5. **Kiosk:** Verein + E-Mail + PIN (`POST /auth/kiosk/signin` um `tenantId` erweitert). PIN je Mitgliedschaft, Sperre nach Fehlversuchen je (Verein, Benutzer). Kiosk-Betriebe nur für aktive Module.
6. **Registrierung** (`/auth/signup`): bleibt (Entscheidung 4): Verein abfragen, nur für Vereine ohne Key, Registrierungsschlüssel je Verein; gleiche Fehlerantwort, egal ob die E-Mail anderswo ein Konto hat.
7. **Öffentliche Endpunkte:** `GET /public/tenants/{slug}/branding` (Logo/Favicon auf der Login-Seite nach der Wahl). Die Sicherheitsfrage liefert `login-options`. Antwort und Alarmpasswort bleiben privat.

## Phase 4 – Vereinsbezogene Einstellungen und Benutzer

*Umgesetzt auf dem Branch `tenancy_phase4`, Abweichungen siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan).* Offen aus dieser Liste: der optionale Hinweis auf Ungelesenes in anderen Vereinen (Punkt 4, vorerst nicht gebaut) und die Vorgaben für neue Vereine (kommen mit der Vereinsanlage in Phase 5).

Aus Phase 3 übernommen und gelöst:

- **Beitritt mit reinem VF-Konto:** Die Registrierung mit dem Schlüssel des Vereins geht auch ohne das Passwort des Kontos. Das dabei gewählte Passwort öffnet dann nur diesen Verein (`tenant_membership.password`, Anmeldeart `club`).
- **Löschen anonymisiert nur noch Konten ohne weitere Mitgliedschaft** und ohne Super-Admin-Rolle.

1. **Einstellungen je Verein:**
   - `common_settings`, Bundesland, Mitgliedsstatus, Windenbuch-Einstellungen und Logbuchtexte, VF-Key.
   - Neuer Einstellungs-Tab „Verein“ für Vereins-Admins: Branding, VF (die vorhandene Karte `components/settings/vf-api-key.vue` zieht aus dem Tab „Administration“ dorthin), Admin-Zugänge und Einladungen, aktive Module (nur lesend).
   - Die Testanmeldung beim Speichern des Keys bleibt (VF-Konto = eigener Benutzername). Sie verhindert auch, dass ein Super-Admin beim Arbeiten als Verein dessen Key austauscht.
2. **Benutzerseite:**
   - Zeigt die Mitglieder des aktiven Vereins.
   - „Hinzufügen“ per E-Mail legt eine Mitgliedschaft an, bei Bedarf auch ein Konto; die Antwort verrät nicht, ob das Konto schon bestand.
   - „Löschen“ entfernt die Mitgliedschaft; ein Konto ohne weitere Mitgliedschaft (und ohne `ROLE_SUPER_ADMIN`) wird anonymisiert (`UserService#anonymize` aufteilen), ohne Rückmeldung darüber an den Vereins-Admin.
   - Keine Kontodaten außer der E-Mail, keine Änderung von E-Mail, Passwort oder TOTP durch Vereins-Admins (siehe [Abschottung der Mitgliederdaten](#abschottung-der-mitgliederdaten)).
   - `UserCleanupJob` entfernt je Verein Mitgliedschaften ohne Teilnehmer, Vereins-Admins ausgenommen.
   - Rechte nur für aktive Module.
3. **Teilnehmer und Namen:** Benutzer ↔ Teilnehmer per E-Mail **innerhalb des Vereins**: `linkedParticipant`, „Meine Dienste“, Namensauflösung `Person`, Windenfahrer (`WinchBookAccess`), Windenausbildung.
4. **Benachrichtigungen:** Die Glocke zeigt den aktiven Verein und die Plattform-Benachrichtigungen (`tenant_id IS NULL`), optional einen Hinweis auf Ungelesenes in anderen Vereinen.
5. **Alarm:** `alarm_password` ist eine Vereinseinstellung. `AlarmPassphraseFilter` sucht den Verein mit aktivem Modul `ALARM` und passender Passphrase und setzt dessen Kontext; das Gerät muss nicht umgestellt werden.
6. **Trophäen:** Vergabe, Seltenheit, Punkte und Rangliste je Verein, Kategorien nach aktiven Modulen.
7. **Benutzer beim Import anlegen** (Anforderung vom 2026-12-14): Der Mitgliederimport (CSV und Vereinsflieger) legt für jedes übernommene Mitglied ohne Benutzer einen an.
   - Das gilt auch für unveränderte Mitglieder, die noch keinen Benutzer haben. Der Import zeigt ihre Zahl und legt sie mit „Alle übernehmen“ oder einzeln an.
   - Solche Benutzer gelten als „noch nicht angemeldet“ (`tenant_membership.pending`). Sie haben kein nutzbares Passwort, zählen nicht für die Trophäen und bekommen keine E-Mail.
   - Gibt es das Konto schon in einem anderen Verein, entsteht still nur die Mitgliedschaft. Die Antwort ist dieselbe.
   - Solange jemand wartet, öffnet kein Zugang von anderswo den Verein, sondern nur etwas vom Verein selbst: Registrierungsschlüssel, Einmal-Link oder dessen Vereinsflieger.

## Phase 5 – Super-Admin

Aufgeteilt in vier Schritte (2026-12-14):

- **5.1** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: Seite `/platform` mit Vereinen (anlegen, umbenennen, sperren, ersten Admin einladen), Super-Admins und Protokoll, dazu die Anzeige der eigenen Rolle (Punkt 1 ohne Module und Löschung).
- **5.2** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: „Als Verein arbeiten“ mit Protokoll (Punkt 2) und Module schalten mit Vorschau (aus Punkt 1). Das Ausblenden der Module in der UI ist aus Phase 6 vorgezogen.
- **5.3** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: Löschen mit Karenzzeit (Punkt 3).
- **5.4** *(umgesetzt, siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan))*: Export (Punkt 4). Vor dem Einplanen einer Löschung muss der Verein exportieren können: Danach ist er gesperrt, und seine Admins kommen nicht mehr hinein.

**Vor dem Anlegen des zweiten Vereins prüfen (aus Phase 3):** VF-Sitzungen verlieren die Plattformrolle, sobald es mehrere aktive Vereine gibt. Jeder Super-Admin braucht bis dahin einen Admin-Zugang, sonst kommt niemand mehr auf die Plattform. Das Anlegen muss abgelehnt werden, solange kein Super-Admin einen nutzbaren Zugang hat.

1. **Seiten `/platform`** (Middleware `super-admin`, nicht im Kiosk):
   - Vereine anlegen, bearbeiten und deaktivieren
   - Module zu- und abschalten: Vor dem Abschalten zeigt eine Bestätigung, welche Rechte welchen Mitgliedern entzogen werden.
     - `ModuleService#setModules` (aus 2.3) schaltet den aktuellen Verein und liefert die entzogenen Rechte; hier kommen Endpunkt, Vorschau und `platform_audit_log` dazu.
     - Ein Super-Admin schaltet einen anderen Verein als den seiner Sitzung. Der Verein muss deshalb feststehen, bevor die Hibernate-Sitzung beginnt (im Filter, nicht im Controller).
     - Erst freigeben, wenn die UI nach Modulen ausblendet (Phase 6). Sonst führen Menüs auf Seiten, die `404` bekommen.
   - den ersten Vereins-Admin einladen
   - Super-Admins verwalten
   - Löschung einplanen und zurücknehmen
   - Bugliste aller Vereine

   Fachdaten der Vereine sieht der Super-Admin dort nicht.

   **Eigene Rolle erkennbar** (Anforderung vom 2026-12-14): Super-Admins sehen, dass sie eine besondere Rolle haben, bisher merken sie es nur an der Bugliste.
   - Abzeichen „Super-Admin“ im Kontomenü (`nav-menu.vue`) und unter „Meine Einstellungen“ (`profile.vue`), dort mit einem Satz, was die Rolle erlaubt. Grundlage ist `stores/user.ts` `isSuperAdmin`.
   - Maßgeblich ist die laufende Sitzung: Hat das Konto die Rolle, trägt die Sitzung sie aber nicht (VF-Anmeldung bei mehreren Vereinen), steht unter „Meine Einstellungen“ der Hinweis, sich über die Admin-Anmeldung anzumelden. Dafür muss das Backend es dem Konto selbst mitteilen. Kein Hinweis im Kiosk, beim Arbeiten als anderer Benutzer und bei Anmeldung mit einem Vereinspasswort (sie belegt nicht, dass das Konto der Person gehört).
   - Nur für das eigene Konto: Auf der Benutzerseite und für Vereins-Admins bleibt die Rolle unsichtbar.
   - Texte und Hilfe in beiden Sprachen.
2. **Als Verein arbeiten:** `POST /platform/tenants/{id}/impersonate` stellt ein kurzlebiges Token mit `superAdminImpersonator` und `ROLE_ADMIN` im Verein aus. Ein Filter schreibt jede Anfrage in `platform_audit_log`. Die UI zeigt ein dauerhaftes Banner „Du arbeitest als …“ mit Beenden. Vereins-Admins sehen das Protokoll ihres Vereins (Zugriffe und Moduländerungen).
3. **Löschen:** Ein Job löscht Vereine nach Ablauf der Karenzzeit (Cascade über `tenant`). Konten ohne Mitgliedschaft und ohne Super-Admin-Rolle werden anonymisiert. Wünsche der Bugliste bleiben erhalten (`request.tenant_id SET NULL`). Im Protokoll müssen die Einträge `CLUB_REQUEST` und `RIGHT_REVOKED` des Vereins gelöscht werden, weil sie Mitglieder nennen; `platform_audit_log.tenant_id` wird beim Löschen des Vereins nur geleert (`SET NULL`), die Einträge blieben also stehen.
4. **Export:** `GET /tenant/export` (Vereins-Admin) liefert ein ZIP mit JSON je Tabelle sowie Fotos und Logo; bei großen Datenmengen als Hintergrundauftrag mit Download-Link. Geheimnisse bleiben draußen: `SettingConstants.INTERNAL_KEYS` (VF-Key, Sicherheitsfrage/-antwort), Alarmpasswort, Passwort-Hashes, TOTP-Secrets, PINs und Einladungs-Tokens.

## Phase 6 – Frontend

*Umgesetzt auf dem Branch `tenancy_phase6`, Abweichungen siehe [Änderungen](#vorarbeiten-und-änderungen-am-plan).*

*Mit 5.2 vorgezogen und erledigt: das Ausblenden nach Modulen samt Querverweisen, der `clubs`-Store mit Modulen, die an Module gebundenen `can*`, Gerätepflege für Betriebsadmins, der Platz der Mitgliedsstatus und das Banner. Der Rest (Seitentitel, Backend-Ausgaben, die Hilfe nach aktiven Modulen und die Umbenennung) kam mit Phase 6.*

- `stores/user.ts`: `memberships`, `activeTenant`, `switchTenant`, `isSuperAdmin`; alle `can*` zusätzlich an das Modul gebunden. Ein neuer `tenant`-Store hält Branding und Module (blendet z. B. Trophäen aus, heute `useAchievements().achievementsEnabled`).
- Login-Seite: VF-Vereinsauswahl, Vereinsauswahl nach dem Login, Vereinswahl im Kiosk-Tab, Link zum Admin-Login. Neue Seiten `/login/admin` und `/login/setup`.
- Branding zur Laufzeit (Logo, Primärfarbe und Favicon sind seit Phase 4 umgesetzt; offen sind Seitentitel und Backend-Ausgaben):
  - `nav-menu.vue`, `kiosk-header.vue` und die Login-Seite laden das Logo vom API statt aus `assets/logo.png`.
  - Primärfarbe über `useAppConfig().ui.colors.primary`, Favicon über `useHead`.
  - Seitentitel mit Vereinsname.
- Backend-Ausgaben: PDF-/CSV-Export und ICS (`PRODID`, Kalendername) mit Vereinsname/Logo.
- Neue Seiten: Einstellungs-Tab „Verein“, `/platform`-Seiten, Banner beim Arbeiten als Verein.
- *(umgesetzt mit 5.2)* Nach Modulen ein- und ausblenden: Menüs, Startkacheln, Einstellungs-, Statistik- und Kiosk-Bereiche. Aus 2.3 gehört dazu:
  - Querverweise auf abgeschaltete Module verbergen (Mängel an Aufgaben und im Logbuch, Material, Zähler offener Mängel, Tag des Windenbuchs im Logbuch). Vorhandene Verknüpfungen beim Speichern unverändert mitschicken, sonst gehen sie verloren.
  - Die Knöpfe zum Pflegen der Geräte auch Betriebsadmins zeigen (samt Hilfe); das Backend erlaubt es ihnen seit 2.3.
  - Die Mitgliedsstatus stehen im Tab „Dienstplan-Administration“, gehören aber zur Basis und brauchen ohne `SCHEDULE` einen anderen Platz. Mitgliederseiten laden `GET /service/list`, das ohne `SCHEDULE` und `WINCH` `404` liefert.
- Bugliste: Statusänderung und Abschließen/Ablehnen nur für `isSuperAdmin`, Löschen für Owner und Super-Admins, Autor und Vereinsname nur für Super-Admins.
- Alle Texte in `de-DE.ts` **und** `en-US.ts`; neue Rollen- und Modulnamen unter `users.*`.
- Hilfe: neue Themen (Vereinswahl, Vereinswechsel, Tab „Verein“, Module, Super-Admin), Sichtbarkeit nach aktiven Modulen, Screenshots neu, jeweils in beiden Sprachen.
- Mocks in `tests/setup.ts` und `e2e/support/mock-api.ts` um Verein, Mitgliedschaften, Module und Super-Admin erweitern.

### Umbenennung in ACL CMT

Ein eigener PR am Anfang von Phase 6, ohne Migration. Er gehört hierher, weil das Branding dieselben Stellen anfasst (Kopfzeile, Login-Seite, Seitentitel, ICS) und dabei ohnehin zwischen **Produktname** (überall gleich) und **Vereinsname** (je Verein) getrennt werden muss. So werden Texte, Hilfe und Screenshots nur einmal angepasst. Fachlich hängt der PR von keiner Phase ab und kann bei Bedarf vorgezogen werden.

**Wird umbenannt** (Kurzform „ACL CMT“, ausgeschrieben „ACL Club Management Tool“, in beiden Sprachen gleich):

- UI: `app.name` und `app.shortName` („Mitgliederbereich V1.0“/„Member Area V1.0“; die Schlüssel gibt es, aber keine Seite zeigt sie heute an). Neu: ein Fenstertitel, den die App bisher nicht setzt, und der Produktname auf der Login-Seite (Titel: Produktname, mit dem Branding dazu der Vereinsname). Die Begrüßung `app.welcome` nennt heute fest den ACL; mit dem Branding kommt dort der Verein aus den Vereinsdaten hinein, ebenso in `app.logoAlt`.
- Hilfe: „Mitgliederbereich“/„member area“ in den Texten beider Sprachen durchsehen. Wo die Anwendung gemeint ist, einen i18n-Schlüssel (`{{t:app.shortName}}`) statt des ausgeschriebenen Namens verwenden. `help.spec.ts` verbietet „ACL“ in den Texten als Vereinsname; der Test muss den Produktnamen erlauben. Screenshots neu aufnehmen.
- Authenticator-App: Vorgabe von `app.totpIssuer` („Serviceschedule“). Das gilt nur für neu eingerichtete Zugänge; bestehende funktionieren weiter und behalten in der App den alten Namen.
- ICS: `PRODID`. Die `UID` der Termine (`…@serviceschedule`) bleibt unverändert, sonst erscheinen abonnierte oder erneut importierte Dienste doppelt.
- Doku: Titel und Einleitung von `README.md`, `CLAUDE.md`, `description` in der `pom.xml`, Titel der Swagger-Seite (bisher nicht gesetzt). `banner.txt` ist schon angepasst.
- Tests, die die alten Texte erwarten (`tests/pages/index.spec.ts`, `e2e/navigation.spec.ts`).

**Bleibt** (niemand sieht es, und eine Änderung brächte nur Risiko):

- `schedule-api.jar` (`artifactId`, `finalName`), Java-Pakete `de.ct.manager.schedule`, Ordner `schedule-api/` und `schedule-ui/`
- Images `localhost/schedule-api|schedule-ui`, Datenbank und DB-Rollen (`schedule`, `schedule_app`), `SCHEDULE_DB_NAME`, Properties `schedule.*`, `scheduler.log`, Systembenutzer im `Dockerfile`. Rückbauwerkzeug, `build-and-run.sh` und der Bezugspunkt `pre-tenancy` hängen an diesen Namen.
- Der Fachbegriff „Dienstplan“/„schedule“ (Modul `SCHEDULE`, `PERMISSION_SCHEDULE_MANAGE`): Er meint das Modul, nicht die Anwendung.
- Der Name des Git-Repositorys: Das lässt sich jederzeit unabhängig davon ändern.

**Absicherung:** Ein Test prüft, dass „Mitgliederbereich V1.0“, „Member Area“ und „Serviceschedule“ in keinem sichtbaren Text mehr stehen (Ausnahme: die `UID` im ICS); `pnpm test`, e2e und die Backend-Tests bleiben grün; der Build erzeugt weiter `schedule-api.jar`.

## Phase 7 – Tests und Absicherung

1. `AbstractIntegrationTest` mit zwei Vereinen (`scripts/test-users.sql` erweitern) und Tokens je Verein, inklusive eines Benutzers, der Mitglied in beiden ist, und eines Super-Admins.
2. **Trennungstest-Suite:** Für jede Endpunkt-Familie prüfen, dass Verein B Ressourcen von Verein A weder lesen, ändern, löschen noch verknüpfen kann (`404`) – auch über Querverweise im Request-Body und über JDBC-Leser.
3. **RLS-Test mit Testcontainers-Postgres** (neue Testabhängigkeit, eigenes Maven-Profil); H2 kann RLS nicht prüfen.
4. **Rollen- und Modultests:**
   - Bugliste: Owner sieht, bearbeitet und löscht eigene Wünsche; fremde Wünsche `404` für Mitglieder und Vereins-Admins; Status nur Super-Admin, auch nicht über `save`
   - Mitgliederdaten: die Testsuite aus [Abschottung der Mitgliederdaten](#abschottung-der-mitgliederdaten)
   - Module: `404`, Rechtevergabe `400`, Rechteentzug beim Abschalten, Rechte mit mehreren Modulen
   - Admin-Login: Einladungs-Link (einmalig, Ablauf, setzt vorhandenen Zugang nicht zurück), TOTP, Sperre, Ablehnung ohne Admin-Rolle, verfügbar trotz fehlendem oder unlesbarem Key
5. Tests für Vereinswechsel, VF je Verein, Kiosk mit Vereinswahl, Impersonation mit Protokoll, Export und Vereinslöschung.
6. ArchUnit-Test: Jede Vereins-Entity ist mandantenfähig.
7. **Rollback:** Hoch- und Rückbau jeder Migration mit Daten auf Testcontainers-Postgres, Schemavergleich mit dem Bezugspunkt und Integrationstests des Bezugspunkts gegen die zurückgebaute Datenbank; jede Migration hat ein `U`-Skript (siehe [Rollback während der Umsetzung](#rollback-während-der-umsetzung)). Testcontainers kommt dafür schon mit dem ersten PR mit Migration, nicht erst mit RLS.
8. Hilfe: `tests/help/help.spec.ts` und die e2e-Prüfungen aus [Hilfe](#hilfe-anleitung-in-der-app) bleiben grün; neue Seiten haben ein Thema.

**Umgesetzt (2026-12-14), welcher Test was belegt:**

| Punkt | Nachweis |
| --- | --- |
| 1 Zwei Vereine | `AbstractTwoClubsIntegrationTest` (beide mit Daten aller Module, ein Konto in beiden); `AbstractIntegrationTest` bleibt bei einem Verein, damit die übrigen Tests den Normalfall prüfen |
| 2 Trennung | `ForeignIdsIntegrationTest` (IDs in Pfad, Body und Filtern; neue Verweise fallen jetzt von selbst auf), `ClubReadsIntegrationTest` (jeder GET-Endpunkt antwortet vor und nach dem Füllen des anderen Vereins gleich) |
| 3 RLS | `RowLevelSecurityPostgresTest`, `ClubReadsPostgresTest` (dasselbe unter Postgres, dazu parallele Anfragen beider Vereine über wenige Verbindungen) |
| 4 Rollen, Module, Mitgliederdaten | `MemberDataIntegrationTest`, `RequestIntegrationTest`, `ModulesIntegrationTest`, `AdminAccessIntegrationTest`, `ClubUsersIntegrationTest` |
| 5 Anmeldung, Plattform | `ClubSignInIntegrationTest`, `PlatformIntegrationTest`, `ClubExportIntegrationTest` |
| 6 Entities | `TenantEntitiesUnitTest`, `TenantColumnsUnitTest` |
| 7 Rollback | bis zum Abschluss `MigrationRollbackPostgresTest`, `RollbackScriptsUnitTest`, `scripts/rollback-check.sh`; seitdem `MigrationDataPostgresTest` (nur noch vorwärts) |
| 8 Hilfe | `tests/help/` |

Abweichung zu 7: Statt der Integrationstests des Bezugspunkts startet `rollback-check.sh` dessen JAR auf der zurückgebauten Datenbank und ruft die wichtigsten Seiten ab. Die Integrationstests legen ihr Schema selbst an (`create-drop`) und würden über die zurückgebaute Datenbank nichts aussagen; dass das Schema gleich ist, prüft der Dump-Vergleich.

Es gibt keine CI im Repository: Die Tests laufen nur von Hand.

## Phase 8 – Umsetzungsreihenfolge (einzelne PRs)

**Stand 2026-12-15:** Alle Punkte sind erledigt.

0. Rollback-Grundlage vor dem ersten PR mit Migration: Tag `pre-tenancy`, getaggte Images, Ordner `db/rollback`, Rückbauwerkzeug, Dump vor dem Deploy und der Rückbau-Test (siehe [Rollback während der Umsetzung](#rollback-während-der-umsetzung)). Jeder folgende PR mit Migration bringt sein Rückbauskript mit.
1. Phase 0: Super-Admin (alle heutigen Admins), Bugliste mit Owner-Regeln (Lücken schließen), Admin-Login, zufällige Passwort-Hashes, Hilfe, Bereinigung der Zeitbehandlung – im Ein-Verein-Betrieb. Die Zeitbereinigung muss vor Phase 1 fertig sein (die `V4`-Migration fasst dieselben Tabellen an). Die Bugliste zuerst, sie schließt bestehende Lücken; die Hilfe am Ende von Phase 0, damit sie die neuen Rollen und den Admin-Login schon beschreibt.
2. Datenmodell, Migration und `@TenantId`-Grundlagen, Bestand an Langenselbold. Danach muss alles unverändert funktionieren – mit genau einem Verein.
3. Mitgliedschaften, JWT mit Verein, Vereinswechsel, Benutzerseite.
4. Einstellungen je Verein (inklusive Vorgaben für neue Vereine), VF je Verein, Admin-Login mit Vereinswahl, Kiosk.
5. Module mit Rechteregeln, Alarm-Zuordnung, Trophäen und Benachrichtigungen je Verein.
6. [Umbenennung in ACL CMT](#umbenennung-in-acl-cmt), danach Branding (Backend und UI, PDF/ICS).
7. RLS und Testcontainers.
8. Super-Admin-Seiten, Impersonation, Protokoll.
9. Export und Vereinslöschung.
10. Doku:
    - `CLAUDE.md` (Rollen und Rechte, Module, Bugliste)
    - Hilfe (Vereinswahl beim Login, Einrichtung eines Vereins: Einladung, Admin-Login, VF-Key) – laufend in jedem PR, hier nur die Schlussdurchsicht
    - Deploy-Hinweise (zweite DB-Rolle, `app.bootstrapSuperAdmin` für leere Installationen)

    `app.settingsEncryptionKey` ist Pflicht, da die Keys nur noch in den Einstellungen liegen.

11. **Doku „Erste Schritte“** (Anforderung vom 2026-12-14), zum Abschluss von Phase 8, auf Deutsch und Englisch. Kurz und bündig, Schritt für Schritt, für den Administrator eines frisch eingerichteten Vereins:
    - Was ist nach der Einrichtung des Vereins zu tun (Einladungslink, Admin-Zugang, Vereinsname und Logo, Mitglieder importieren, Rechte vergeben)?
    - Welche Funktionen sind die wesentlichsten?
    - Was muss je Modul eingerichtet sein, damit es sauber läuft (z. B. Dienste und Mitgliedsstatus für die Dienstpläne, Dienst der Windenfahrer für das Windenbuch, Vorlagen für die Checklisten, Passwort der Alarmanlage)?
    - Anmeldung über Vereinsflieger: Die Sicherheitsfrage ist Pflicht, weil die Anfragen an die Vereinsflieger-API limitiert sind. Eine falsche Antwort wird abgewiesen, bevor eine Anfrage hinausgeht.
    - Regel in `CLAUDE.md`: Die Doku wird bei wesentlichen Änderungen im selben PR in beiden Sprachen angepasst, wie die Hilfe.
12. *(erledigt am 2026-12-15)* Abschluss: ausdrücklich entscheiden und eintragen, dann Rückbauskripte, Werkzeug und Test entfernen, überholte Spalten und Tabellen in einer eigenen Migration löschen, erst danach weitere Vereine in Produktion anlegen.

Vor der Migration in Produktion wurden Migration und Rückbau an einer Kopie der Produktionsdaten geprobt (`rollback-check.sh --dump`, mit dem Abschluss entfernt).

## Vorarbeiten und Änderungen am Plan

Hier festhalten, welche vorbereitenden Anpassungen umgesetzt wurden und welche Annahmen oben sich dadurch geändert haben (Datum, Änderung, betroffene Phase).

| Datum | Änderung | Betroffene Phase(n) |
|---|---|---|
| 2026-12-03 | Feature-Flag `vfLoginFeature` entfernt (`V3.19`). VF-Login ist aktiv, sobald ein API-Key gesetzt ist: Admins speichern ihn in den Einstellungen (Common Setting `vf_api_key`, AES-256-GCM-verschlüsselt mit `app.settingsEncryptionKey`, nur schreibbar, Testanmeldung vor dem Speichern), Fallback `vf.api.key`. Öffentlich nur `GET /auth/login-options` → `{ vfLogin }`. Bausteine für später: `util/SecretCipher` (auch für den Appkey je Verein in `tenant_vf_config`), `VFApiKeyStore` (wird je Verein), `SettingConstants.INTERNAL_KEYS`. | 1 (`tenant_vf_config` entfällt, Key bleibt in `common_settings`; Neuverschlüsselung bei AAD mit Verein), 2 (Pfade vor dem Login brauchen den Verein ausdrücklich), 3 (VF-Login je Verein, Login-Seite mit lokalem Formular **und** VF-Button, Property-Fallback entfernen), 4 (VF-Karte in Tab „Verein“), 5 (Export ohne Geheimnisse). Neuer offener Punkt: Konten ohne nutzbares Passwort. Voraussetzung vor Phase 1: Key in Produktion über die Einstellungen eintragen. |
| 2026-12-03 | Feature-Flag `securityQuestionFeature` entfernt (`V3.20`). Die Sicherheitsfrage gehört zum VF-Login: Pflicht, sobald ein Key gesetzt ist (Key nur mit Frage speicherbar, `428`; ohne Frage ist der VF-Login geschlossen, `503`). Sie wird vor jedem VF-Aufruf geprüft, ohne Key nie gefragt. Gepflegt wird sie in der VF-Karte, sie steht in `INTERNAL_KEYS`. Die Frage kommt über `login-options`, der öffentliche Endpunkt `GET /settings/common-setting/{key}` und `PUBLIC_KEYS` sind entfernt. | 1 (kein Schalter für die Sicherheitsfrage; Frage/Antwort wandern mit `common_settings`), 3 (`login-options` je Verein liefert dessen Frage; keine öffentlichen Settings-Endpunkte mehr), 4 (Frage in der VF-Karte im Tab „Verein“) |
| 2026-12-03 | FF4j vollständig entfernt (Abhängigkeiten, `featureflag`-Paket, `/featureflag`, Frontend-Feature-Store), Tabellen `feature_flags_*` gelöscht (`V3.21`). Trophäen sind immer aktiv. | 1 (FF4j-Tabellen entfallen aus der Liste der globalen Tabellen), 2 (`@RequiresModule` ersetzt kein Flag mehr, Trophäen werden erst mit `tenant_module` abschaltbar), 6 (`useFeatureStore` gibt es nicht mehr, Module kommen aus dem neuen `tenant`-Store) |
| 2026-12-07 | Property-Fallback `vf.api.key` entfernt: Der VF-API-Key kommt nur noch aus den Einstellungen (`common_settings.vf_api_key`), `source` ist `DATABASE` oder `NONE`. Der Key ist in Produktion über die Einstellungen eingetragen. | 1 (Voraussetzung erfüllt), 3 (Fallback-Entfernung erledigt) |
| 2026-12-10 | Abgleich mit dem Code bis `V3.40`. **Neue Tabellen** seit dem letzten Stand: `achievement_text` (global), `member_status`, `participant_winch_role`, `winch_training`, `winch_logbook_text`, `winch_incident_question`/`_answer`/`_material`, `winch_incident_type_material`, `winch_rope_retirement`(`_incident`), `maintenance_inventory_compatibility`, `maintenance_inventory_stock`. **Gefunden:** Global eindeutig sind `participant.email`, `service.servicename`, `maintenance_aircraft.registration`, `member_status.name` und PK `winch_logbook_text.text_key`. `WinchLogbookTexts` liest per JDBC an `@TenantId` vorbei. `request.participant_id` verweist aus der globalen Bugliste auf Vereinsdaten. `PERMISSION_MEMBER_MANAGE` ist neu. Rechte gelten für mehrere Module (Windenbuch-Admin = Wartung oder Betrieb). Es gibt Lücken in der Bugliste (`fetch`/`save`/`delete` ohne Prüfung). | 1 (Tabellenliste, Eindeutigkeiten, `request.author_user_id`/`tenant_id`, nullable `tenant_id` in `user_notification`, Vorgaben für neue Vereine), 2 (JDBC-Leser, Querverweise), 4 (Mitgliedsstatus, Logbuchtexte, Windenfahrer je Verein) |
| 2026-12-10 | **Neue Anforderungen:** `ROLE_ADMIN` wird aufgeteilt in Super-Admin (`ROLE_SUPER_ADMIN`, global, ersetzt den „Plattform-Admin“) und Vereins-Admin (`ROLE_ADMIN` je Mitgliedschaft). Die Bugliste verwalten nur Super-Admins, Vereins-Admins haben dort die Rechte aller Mitglieder. Super-Admins schalten Module je Verein; Rechte gibt es nur für aktive Module und sie werden beim Abschalten entzogen. Der Admin-Login ohne Vereinsflieger erlaubt die Einrichtung des Keys und den Zugang ohne Key. | neue Phase 0 (im Ein-Verein-Betrieb vorziehbar), 1 (`tenant_module` erweitert, `tenant_invitation`, Rollen in der Mitgliedschaft), 2 (Modulregeln), 3 (Admin-Login mit Vereinswahl), 5 (Super-Admin), 6, 7, 8 |
| 2026-12-10 | **Rückfragen beantwortet und Abschottung ergänzt:** Einladungen nur als angezeigter Link (SMTP später), TOTP Pflicht, volle Admin-Sitzung, kein lokales Passwort für normale Mitglieder (Registrierung bleibt), Module und Rechte wie vorgeschlagen, alle heutigen Admins werden Super-Admins. Bugliste: Owner sehen, bearbeiten und löschen nur eigene Wünsche, Super-Admins alle, Status nur Super-Admins. Neuer Abschnitt [Abschottung der Mitgliederdaten](#abschottung-der-mitgliederdaten): kein Zugriff und kein Erschließen von Mitglieder- oder Kontodaten anderer Vereine für Nicht-Super-Admins (u. a. `display_name` an die Mitgliedschaft, gleiche Antworten beim Hinzufügen und bei Logins, kein Zurücksetzen fremder Zugänge, kein Vereinswechsel in Impersonation). | 0 (Super-Admin-Migration, Bugliste), 1 (`display_name` → `tenant_membership`), 3 (Logins, `switch-tenant`), 4 (Benutzerseite, Import), 7 (Testsuite Mitgliederdaten) |
| 2026-12-10 | **Hilfe:** `Anleitung-Dienstplan.pdf` und `docs/anleitung-dienstplan/` werden gelöscht und durch eine HTML-Hilfe für die ganze Anwendung (Deutsch und Englisch) in der App ersetzt: über „?“ mit dem Thema der aktuellen Seite, Sprache umschaltbar, Markdown im Repository mit Verweisen auf i18n-Schlüssel, automatisch erzeugte Screenshots, Tests für Vollständigkeit beider Sprachen. In `CLAUDE.md` erst mit dem Hilfe-PR in Phase 0. | 0 (neuer Punkt 5), 6, 7, 8 (Doku) |
| 2026-12-10 | **Rückfragen zur Hilfe beantwortet:** ohne Anmeldung nur die Anmelde-Themen, Admin-Themen für alle Angemeldeten sichtbar, Drucken aus dem Browser statt PDF, Claude schreibt Englisch mit, größere Dialoge bekommen ein eigenes „?“ mit Sprung zum Abschnitt. | 0 (Punkt 5), 7 |
| 2026-12-10 | **Bereinigung der Zeitbehandlung** als Vorarbeit (Phase 0, Punkt 6): JVM-Zone festschreiben, `Instant` nur in `timestamptz` (vier Spalten), Kalendertage als `LocalDate` statt `java.util.Date` (`plan.date_from`/`date_until` → `date`), `ZoneId.systemDefault()`/`SimpleDateFormat` entfernen, eine Uhr `ClubClock` für „heute“, Plangenerierung nur mit Typänderungen und Nachweis, Tests in fremden JVM-Zonen und ArchUnit-Regeln. | 0, offener Punkt Zeitzone, 1 (vor `V4`) |
| 2026-12-11 | **Rollback während der Umsetzung:** Bis zum ausdrücklichen Abschluss muss sich das ganze System (insbesondere die Datenbank samt neuer Daten) auf den Stand vor der Mandantenfähigkeit zurücksetzen lassen, damit der alte Stand auch in anderen Branches nutzbar bleibt. Rückbauskript `U<version>` zu jeder Migration (außerhalb von Flyway), Werkzeug mit Dump, keine Löschungen bis zum Abschluss, Rückbau nur mit einem Verein, CI-Test auf Testcontainers-Postgres. | Entscheidungen, neuer Abschnitt, 1 (Bestandsmigration), 7, 8 (neuer Punkt 0 und 11) |
| 2026-12-11 | **Abgleich mit dem Code bis `V3.43`:** `V3.41` (Dienstanzahl je Dienst an `participant_service`, keine neue Tabelle), `V3.42` (Settings `default_min_assignments`/`default_max_assignments` in `SCHEDULE_KEYS`), `V3.43` (neue Tabelle `plan_day_comment`, Eindeutigkeit `(plan_id, comment_date)` hängt am Plan). `NotificationService#withAdministrators` schickt `CHECKLIST_SUBMITTED` auch an `ROLE_ADMIN`: bleibt vereinsbezogen (Vereins-Admins), nicht Super-Admin. Neue Zeitabhängigkeiten: `PlanDayCommentService`, Tageskommentar im PDF, Plan-Historie (`PlanRepository`, `HISTORY_WITHOUT_START`). Neue Plan-Tests in die Nachweisliste aufgenommen. Bezugspunkt des Rückbaus ist jetzt `V3.43`. | 0 (Zeitbereinigung Schritt 3 und 5, Bezugspunkt), 1 (Tabellenliste, Vorgaben für neue Vereine), Rollenmodell |
| 2026-12-11 | **Umgesetzt (Branch `tenancy_phase0`): Rollback-Grundlage und Phase 0.1 Super-Admin.** Rollback: Tag `pre-tenancy` (= `V3.43`), Ordner `db/rollback` mit `U3.44`, `schedule-api/scripts/db-rollback.sh` (`rollback --to`, `dump`, `pending`; Dump nach `backups/`), `./build-and-run.sh rollback --to` und Dump vor einem Build mit neuen Migrationen, `RollbackScriptsUnitTest` (zu jeder Migration ein `U`-Skript) und `MigrationRollbackPostgresTest` (Testcontainers, Maven-Profil `postgres`, Schema- und Datenvergleich mit dem Bezugspunkt). **Noch offen** aus dem Rollback-Abschnitt: getaggte Images und `--tag` in `build-and-run.sh` (heute: alten Stand auschecken und bauen), eigener DB-Name je Branch, Integrationstests des Bezugspunkts gegen die zurückgebaute Datenbank. Super-Admin: `V3.44` (Rolle, Check-Constraint, alle nicht gelöschten `ROLE_ADMIN` bekommen sie), `/platform/super-admins` (Liste, vergeben, entziehen; der letzte bleibt), `app.bootstrapSuperAdmin`. Abweichend bzw. ergänzend zum Plan: Super-Admins können nicht gelöscht, nicht impersoniert und nicht vom Cleanup entfernt werden; Impersonations- und Kiosk-Sitzungen tragen die Rolle nie; die Benutzerseite zeigt sie nicht und behält sie beim Speichern der Rollen; der VF-Login lässt Super-Admins ohne Teilnehmer hinein. | 0 (Punkt 1 erledigt), 8 (Punkt 0 größtenteils erledigt) |
| 2026-12-11 | **Umgesetzt: Rest der Rollback-Grundlage und Phase 0.2 Bugliste.** Rollback: Jeder Build von `build-and-run.sh` bleibt als Images `localhost/schedule-api|schedule-ui:<commit>[-dirty]` und UI unter `builds/<id>/` erhalten (`builds` listet sie, Git-Tags als Namen), `--tag <ref>` baut/startet einen anderen Stand aus einem Worktree, `--no-build`; vor dem Start wird eine Datenbank neuer als der Code abgelehnt (mit dem Rückbau-Befehl), `rollback [--to] [--tag]` baut zurück und startet den Stand. DB-Name über `SCHEDULE_DB_NAME`, `db-rollback.sh create --from <db>` kopiert eine Datenbank, `version` und `--container`. `scripts/rollback-check.sh`: Bezugspunkt-Jar migriert eine leere Postgres, Referenzdaten, aktueller Stand hoch, `new-state-data.sql`, Rückbau mit dem Werkzeug, Schemavergleich und Start des Bezugspunkt-Jars mit Anmeldung und den Hauptseiten (statt `ddl-auto=validate`, das der Bezugspunkt schon auf seinem eigenen Schema nicht besteht). Bugliste: Mitglieder sehen, bearbeiten und löschen nur eigene Einträge (Autor = Teilnehmer per E-Mail bis Phase 1, fremde `404`, `editable`), nur Super-Admins sehen alle, setzen den Status (`PUT /request/{id}/status`, `/request/save` ändert ihn nicht mehr) und schließen/weisen mit Kommentar ab; `REQUEST_CREATED` geht an Super-Admins statt an `ROLE_ADMIN`. Keine Migration. Einschränkung bis Phase 1: Wer ohne Teilnehmer einen Eintrag anlegt (z. B. ein Super-Admin ohne Mitgliedschaft), hat keinen Autor und sieht ihn nur als Super-Admin wieder. | 0 (Punkt 2 erledigt), 8 (Punkt 0 erledigt) |
| 2026-12-12 | **Umgesetzt: Phase 0.3 Admin-Login.** `V3.45` (`auth_user.totp_secret`/`totp_last_step`, Tabelle `tenant_invitation` mit Rückbauskript), Paket `adminaccess`, Seiten `/login/admin` und `/login/setup`, Abschnitt „Admin-Zugang“ im Profil, Link-Dialog auf der Benutzerseite. JWT-Claim `loginMethod` (`local`/`vf`/`admin`) schon jetzt. **Abweichend bzw. ergänzend:** Der Einmal-Link trägt das Token im Fragment (`/login/setup#token=…` statt `?token=…`), damit es nicht in Webserver-Logs landet. Einladungen laufen bis Phase 5 über `POST /user/{id}/admin-invitation` und nur für bestehende Konten mit Admin-Rolle (kein Anlegen von Konten). Ein Link eines Vereins-Admins ändert auch am Zugang eines Super-Admins nichts, selbst wenn dieser noch keinen hat (sonst könnte sich ein Vereins-Admin selbst zum Super-Admin machen). Rollen von Ersteller und Konto werden beim Einlösen erneut geprüft. Jeder Code gilt einmal; die Einrichtung per Link meldet deshalb direkt an. Die Ersteinrichtung im Profil verlangt nach lokaler Anmeldung das Passwort, nach VF-Anmeldung nicht. „Vorhandener Zugang“ heißt Passwort **und** TOTP: Bei einem Konto, das nur ein lokales Passwort hat (Verein ohne Key), ersetzt auch der Link eines Vereins-Admins dieses Passwort; für Konten in mehreren Vereinen ist das in Phase 3 neu zu bewerten. Sperre je IP bei 50 Fehlversuchen (hinter einem Proxy teilen sich alle eine Adresse). **Gefunden:** Das TOTP-Secret hängt am selben Schlüssel wie der VF-Key (`app.settingsEncryptionKey`). Punkt 5 des Konzepts gilt daher für gelöschte oder beschädigte VF-Keys, nicht für einen geänderten Verschlüsselungsschlüssel; dann hilft nur der in der README beschriebene Eingriff in die Datenbank. | 0 (Punkt 3 erledigt; Punkt 4: `AdminAccessService#needsPassword` erkennt Konten ohne Passwort am Claim `vf`, ältere Token ohne Claim am fehlenden BCrypt-Hash), 1 (`tenant_invitation` gibt es schon), 3 (nur noch die Vereinswahl), 5 (Einladung für neue Konten) |
| 2026-12-12 | **Umgesetzt: Phase 0.4 zufällige Passwort-Hashes.** `VFConnector#signIn` schreibt bei neuen Konten einen zufälligen BCrypt-Hash, `V3.46` ersetzt bei bestehenden alles, was kein BCrypt-Hash ist (je Konto ein anderer Wert; lokale Passwörter und Passwörter von Admin-Zugängen bleiben). Reines SQL: Der Hash wird aus der zufälligen Konto-ID zusammengesetzt statt aus einem Passwort berechnet, weil BCrypt in SQL auf H2 und Postgres ohne Erweiterung fehlt; ein passendes Passwort kennt niemand. **Anders als geplant umkehrbar:** Das Rückbauskript erkennt diese Werte und setzt wieder die E-Mail ein. `auth_user_aud` bleibt unverändert, alte Revisionen enthalten weiter die E-Mail. Ob ein Konto ein eigenes Passwort hat, sieht man am Hash nicht mehr: `AdminAccessService#needsPassword` richtet sich nur noch nach dem Claim `loginMethod`. | 0 (Punkt 4 erledigt) |
| 2026-12-12 | **Umgesetzt: Phase 0.5 Hilfe.** 37 Themen je Sprache unter `schedule-ui/help/<de|en>/`, Seiten `/help` und `/help/<thema>`, „?“ im Kopf, im Kiosk-Kopf, auf der Login-Seite und in den größeren Dialogen, 24 Bilder je Sprache (`pnpm help:screenshots`), Tests `tests/help/`, `tests/middleware/help.spec.ts`, `e2e/help.spec.ts`; PDF (lag unter `docs/`), `docs/anleitung-dienstplan/` und „Member guide“ entfernt. **Festgelegt bzw. abweichend:** Jedes „?“ öffnet eine Seitenleiste statt eines neuen Tabs (Eingaben bleiben; auf dem Kiosk-Tablet bliebe ein zweiter Tab nach dem Abmelden angemeldet). Überschriften haben feste, sprachunabhängige Anker (`{#report}`). Markierungen in Bildern sind Umrandungen, keine Nummern. Die Themen zu Vereinswahl, Vereinswechsel und Modulen folgen mit ihren Phasen. **Dabei behoben:** Icons, die nur in `.ts`-Dateien stehen, fehlten im Build (Flugbetrieb im Kiosk), viele Knöpfe neben dem Seitentitel überdeckten ihn auf Tablets, die Betriebsnamen passten im Kiosk-Login nicht in die Kacheln. | 0 (Punkt 5 erledigt), 7 |
| 2026-12-12 | **Umgesetzt: Phase 0.6 Bereinigung der Zeitbehandlung.** JVM fest in UTC (`Dockerfile`, `spring-boot:run`), `V3.47` (Zeitpunkte in `timestamptz`), `V3.48` (`plan`/`plan_aud`: `date_from`/`date_until` als `date`), jeweils mit Rückbauskript, `java.util.Date` durch `LocalDate` bzw. `Instant` ersetzt, `util/ClubClock`, die UI sendet und rechnet mit reinen Tagen (`composables/useDays.ts`). Absicherung: `TimeRulesArchTest`, `TimeColumnsUnitTest`, `PlanServiceTimeZoneUnitTest`. Plangenerierung: nur Typen und Umrechnungen; 300 Zufallsvereine erzeugen mit altem und neuem Code dieselben Pläne. **Abweichend bzw. ergänzend:** Sechs statt vier Spalten ohne Zone (auch `auth_user.deleted_at`, `participant_winch_role.totals_set_at`). Die Plangrenzen standen nicht auf 00:00 UTC: Die UI schickte Mitternacht in Deutschland, gespeichert war also 22:00 oder 23:00 des Vortags. `V3.48` rundet deshalb auf den gewählten Tag auf, statt abzuschneiden; der Rückbau setzt die Tage auf Mitternacht und stellt die alten Uhrzeiten nicht wieder her. Kein eigener Übergangs-Deserializer: Jackson nimmt für `LocalDate` auch volle ISO-Zeitstempel und davon das UTC-Datum (Test in `PlanIntegrationTest`). `GET /request/…` liefert `createdAt` jetzt als Zeitpunkt statt als Tag. Die Backend-Tests laufen immer in UTC+14 (`tests.timezone`, andere Zone per `-Dtests.timezone=`) statt in zusätzlichen Läufen. **Richtigstellung Alarm:** `alarm_timestamp` setzt der Server in UTC, nur `system_timestamp` kommt vom Gerät; beides unverändert. `alarm_device_status` gibt es nicht mehr. **Dabei behoben:** Für neue Pläne wurde der letzte Tag nie als Termin vorgeschlagen. **Bleibt:** Geburtsdaten, die über „Mitglied hinzufügen“ erfasst wurden, können aus demselben Grund einen Tag zu früh gespeichert sein; das ist in den Daten nicht erkennbar (Importe sind richtig, ein erneuter Import zeigt die Abweichung). | 0 (Punkt 6 und damit Phase 0 erledigt), offener Punkt Zeitzone (Umstellung je Verein nur noch in `ClubClock`), 1 (vor `V4`) |
| 2026-12-13 | **Umgesetzt (Branch `tenancy_phase1`): Phase 1.1 Datenmodell.** `V4.0` (`tenant`, `tenant_branding`, `tenant_module`, Verein Langenselbold mit fester ID und allen Modulen), `V4.1` (`tenant_id` an 69 Vereinstabellen, Eindeutigkeiten je Verein, eine Zeile je Verein in `winch_book_setting` und `selected_state`), `V4.2` (`request.author_user_id`, `request.tenant_id`), jeweils mit Rückbauskript, das bei einem zweiten Verein mit klarer Meldung abbricht, bevor etwas geändert ist. Vorgezogen aus Phase 2: `AbstractTenantEntity` mit `@TenantId`, `CurrentTenant` (liefert noch fest Langenselbold), `WinchLogbookTexts` filtert und cacht je Verein. Absicherung: `TenantEntitiesUnitTest` (jede Entity), `TenantColumnsUnitTest` (jede Tabelle), `TenantSeparationIntegrationTest` (Daten eines zweiten Vereins sind unsichtbar). **Abweichend bzw. ergänzend:** Die Spalte hat vorübergehend einen Vorgabewert, weil Hibernate in Collection- und Join-Tabellen kein `tenant_id` schreibt; mit RLS wird daraus die Variable der Sitzung. Auch `alarm.system_timestamp` war global eindeutig. Bugliste: Der Name des Autors wird beim Anlegen festgehalten und ist das Einzige, was die Antworten vom Autor tragen (`author` entfällt, die UI zeigt `authorName`); wird ein Mitglied gelöscht, gehören seine Wünsche weiter seinem Konto, und auch Konten ohne Mitglied finden ihre Wünsche wieder (Einschränkung aus 0.2 erledigt). `request.participant_id` bleibt bis zum Abschluss stehen und wird beim Rückbau wieder gefüllt. **Vor dem Deploy prüfen:** `SELECT count(*) FROM selected_state` darf höchstens 1 sein, sonst bricht `V4.1` ab (ohne Änderung). | 1 (Punkte 3, 4, 5 sowie Teile von 1 und 6 erledigt, Aufteilung in 1.1–1.3), 2 (Punkt 1 erledigt, JDBC-Leser aus Punkt 3 erledigt) |
| 2026-12-13 | **Umgesetzt (Branch `tenancy_phase1`): Phase 1.2 Mitgliedschaften.** `V4.3` (`tenant_membership`, `tenant_membership_role`, `tenant_membership_permission`, `auth_user.super_admin`) mit Rückbauskript. Jedes Konto bekommt eine Mitgliedschaft in Langenselbold, gelöschte Konten eine beendete mit ihrem Namen. Die alten Tabellen und Spalten bleiben für den Rückbau stehen, werden aber geleert, damit keine veralteten Rechte, PINs und Namen liegen bleiben; das Rückbauskript füllt sie aus der Mitgliedschaft. Der Code liest Rollen, Rechte, PIN und Namen nur noch aus der Mitgliedschaft (`MembershipService`); Benutzerseite, zuweisbare Personen, Empfänger von Benachrichtigungen und die Rangliste kennen nur Mitglieder des aktuellen Vereins. Konten ohne Mitgliedschaft bekommen vorerst `401` (Plan: `403`, kommt mit dem Verein im JWT). Keine `_aud`-Tabelle für Mitgliedschaften, weil Rollen und Rechte auch bisher nicht auditiert wurden. | 1.2 erledigt; aus Phase 2 (Punkt 2) vorgezogen: Rechte aus der Mitgliedschaft; neu in Phase 2: Punkt 8 (Namen der Kommentare); Phase 4: Konten mit weiteren Vereinen beim Löschen nicht anonymisieren |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase1`): Phase 1.3 RLS und Secrets je Verein.** `V4.4` (`common_settings.legacy_value`) und `V4.5` (nur Postgres, `db/vendor/postgresql`: Policies an 73 Tabellen, Vorgabewert `current_setting('app.tenant_id')` statt der festen ID), jeweils mit Rückbauskript. Die Anwendung meldet sich als `schedule_app` an, Flyway als Eigentümer `schedule`. Die Rolle, ihr Passwort (`spring.datasource.password`) und ihre Rechte setzt die Anwendung bei jedem Start selbst (`ApplicationRole`); als Superuser startet sie nicht, weil RLS dann ohne Fehlermeldung wirkungslos wäre. Der VF-Key wird beim Start auf `v2:` (gebunden an Verein und Setting-Key) umgeschlüsselt, der Wert im alten Format bleibt für den Rückbau in `legacy_value`. Absicherung: `RowLevelSecurityPostgresTest`, Rückbautests, `rollback-check.sh`; dazu einmalig alle Integrationstests auf Postgres mit und ohne RLS verglichen, keine Abweichung durch RLS. **Abweichend vom Plan:** Die Variable wird nicht in `doBegin` eines eigenen `JpaTransactionManager` gesetzt, sondern an jeder Verbindung aus dem Pool (`TenantDataSource`), weil Lazy Loading und `JdbcTemplate` auch außerhalb von Transaktionen lesen. Ohne RLS bleiben `tenant_branding` und `tenant_module` (Plattform, Branding ist öffentlich) und `tenant_invitation` (wird vor der Anmeldung eingelöst). TOTP-Secrets bleiben wie vorgeschlagen am Konto. **Vor dem Deploy:** In `application-docker.properties` darf `spring.datasource.username=schedule` nicht stehen; sonst ist nichts vorzubereiten. **Gefunden (unabhängig von RLS):** Datumsfilter in Checklisten-Archiv und Logbuch-Liste scheitern auf Postgres mit `500`. | 1.3 und damit Phase 1 erledigt; 2 (Punkt 3 bis auf Kontexte ohne Verein erledigt, Punkt 7 teilweise), 3 (Mitgliedschaften über Vereine hinweg), 7 (Punkt 3 erledigt), 8 (Punkt 7 erledigt), Abschluss (`legacy_value`, `v1:`) |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase2`): Phase 2.1 Verein der Sitzung.** Keine Migration. `TenantContext` (je Thread), JWT-Claim `tenant`, `AuthTokenFilter` setzt den Verein vor Beginn der Hibernate-Sitzung. Beendete Mitgliedschaft oder nicht aktiver Verein: `403` mit `code: TENANT_ACCESS`, die UI leitet dann auf die Anmeldung. Ohne Verein gibt `CurrentTenant#id()` einen Fehler, Abfragen finden nichts. Super-Admins ohne Mitgliedschaft behalten die Plattform, aber ohne Verein. Alarmanlage: Das Passwort bestimmt den Verein (nur aktive mit Modul `ALARM`; gleiches Passwort in zwei Vereinen öffnet keinen). `UserCleanupJob` und die Aufgaben beim Start laufen je aktivem Verein (`Tenants#forEachActive`, `TenantStartTask`); ein Fehler wird protokolliert und hält weder die anderen Vereine noch den Start auf. Abfragen der Benachrichtigungen nennen den Verein (globale Tabelle, `@TenantId` greift dort nicht). `CurrentTenant.LANGENSELBOLD` ist entfernt. Absicherung: `TenantSessionIntegrationTest`, `NoFixedTenantUnitTest`, `RowLevelSecurityPostgresTest`. **Abweichend vom Plan:** Für Trophäen und Benachrichtigungen ist kein Wrapper nötig, sie laufen im selben Thread. Pfade vor dem Login bekommen den Verein nicht als Parameter, sondern aus dem Kontext. **Beim Deploy:** Alle müssen sich einmal neu anmelden, weil alte Token keinen Verein nennen. | 2 (Punkte 2, 3, 4, 7 erledigt, Aufteilung in 2.1–2.3), 3 (Vereinswahl muss den Filter erreichen), 5 (das Alarmpasswort muss je Verein verschieden sein: beim Anlegen und Ändern prüfen), 8 (Alarm-Zuordnung und Benachrichtigungen je Verein vorgezogen) |
| 2026-12-14 | **Neu geplant: Umbenennung in ACL CMT (Club Management Tool).** Eigener PR am Anfang von Phase 6, nur sichtbare Namen; JAR und technische Namen bleiben. Offen ist, ob andere Vereine „ACL“ im Produktnamen sehen sollen. | 6 (neuer Abschnitt), 8 (Punkt 6), Offene Punkte |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase2`): Phase 2.2 fremde IDs, Namen in Kommentaren, Datumsfilter.** Maßstab: Eine ID eines anderen Vereins verhält sich genau wie eine unbekannte, und der Versuch ändert nichts. IDs im Pfad ergeben `404`; Verweise im Request-Body behalten die Antwort für unbekannte Werte, meist `400` (abweichend vom geplanten `404`). `V4.6` (`request_comment.author_name`) mit Rückbauskript. Absicherung: `ForeignIdsIntegrationTest` (zwei Vereine, alle Endpunkte mit ID im Pfad, ein neuer ohne Eintrag lässt den Test scheitern; Verweise im Request-Body sind von Hand aufgezählt). **Dabei behoben:** Unbekannte Pläne, Dienste und Mitglieder ergaben `500` oder ein leeres `200`, jetzt `404`. Planeinträge nahmen Mitglieder eines anderen Vereins an. Der Einmal-Link für Admins verriet mit `400`, dass ein Konto in einem anderen Verein existiert. Beim Speichern der Diensttermine wurden Termine gelöscht, bevor ein unbekannter Dienst auffiel. Checklisten-Archiv und Logbuch-Liste funktionieren auf Postgres. Plangenerierung: nur die Fehlermeldung für einen unbekannten Plan geändert. **Offen:** Super-Admins ohne Mitgliedsdaten und ohne gespeicherten Namen stehen in neuen Kommentaren mit ihrer E-Mail-Adresse, auch für Mitglieder anderer Vereine lesbar; ohne Mitgliedschaft haben sie keinen Namen. | 2 (Punkte 5, 8 und 9 erledigt), 5 (Name der Super-Admins in der Bugliste) |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase2`): Phase 2.3 Module, damit Phase 2 abgeschlossen.** Nur Backend, keine Migration (`tenant_module` gibt es seit `V4.0`). `ClubModule`, `@RequiresModule` mit `ModuleInterceptor` (`404` vor jeder Rechteprüfung, an Controller und Methode zugleich möglich), `ModuleAccess`, `ModuleService#setModules` mit Rechteentzug und `GET /tenant/current` (Name, Farbe, Module; auch im Kiosk). Rechte kennen ihre Module (`UserPermission`): nur vergebbar, solange eines aktiv ist. **Beim Schalten:** Ungelesene Benachrichtigungen des Moduls werden gelöscht. Mit dem Logbuch werden auch Einträge nachgetragen und aufgefrischt, deren Windenbuchtage sich ohne Logbuch geändert haben (`writeMissing` allein hätte sie veraltet gelassen). **Abweichend bzw. ergänzend:** `MaintenanceAccess#canManage*` prüft keine Module, weil jeder Endpunkt, der es nutzt, schon durch sein Modul geschlossen ist. Trophäen hängen einzeln an Modulen, nicht an der Kategorie (die Kategorie „Wartung“ umfasst vier Module). Neue Verweise auf ein abgeschaltetes Modul ergeben `400`, bestehende bleiben beim Speichern erhalten; gebuchtes Material geht beim Löschen weiter ins Lager zurück. Dienste gibt es mit `SCHEDULE` oder `WINCH` (Windenfahrerdienst). Super-Admins ohne Verein bekommen an Modul-Endpunkten `404`. **Schon wirksam:** Betriebsadmins dürfen Geräte anlegen, ändern und löschen (wie geplant, bisher nur über die API). **Offen:** Das Protokoll entzogener Rechte steht bis Phase 5 nur im Anwendungslog. | 2 (Punkt 6 erledigt), 5 (Schalten, Protokoll), 6 (Ausblenden) |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase3`): Phase 3 Anmeldung, Vereinswechsel, Kiosk.** Keine Migration. Alle Anmeldungen unter `/auth/**` nehmen den Verein als Parameter `?tenant=<id>`, gesetzt im `AuthTokenFilter`; ohne Angabe gilt der einzige aktive Verein. Neu: `GET /public/tenants`, `/public/tenants/{slug}/branding`, `GET /auth/tenants`, `POST /auth/switch-tenant/{id}`; UI `stores/clubs.ts`, Vereinswahl auf allen Anmeldeseiten, Wechsel im Kontomenü, Kiosk-Betriebe nach Modulen. Mit einem Verein bleibt alles wie bisher. **Abweichend:** (1) Keine RLS-Policy mit `app.user_id`: Eigene Vereine werden gefunden, indem jeder aktive Verein in eigener Sitzung gefragt wird (`AccountClubs`, `InClub`), die Policies bleiben streng. (2) Die Vereinsauswahl liefert der lokale Login selbst (`tenants` ohne Token), `GET /auth/tenants` dient nur dem Wechsel. (3) Eine VF-Sitzung öffnet nie einen anderen Verein und trägt bei mehreren Vereinen keine Plattformrolle, weil der Key einem Verein gehört. Ein Verein mit Key verlangt seine eigene Anmeldung, außer für seine Admins mit Admin-Login. (4) Links von Vereins-Admins ändern kein Konto, das auch zu einem anderen Verein gehört. **Bleibende Risiken:** Wer einen gültigen Registrierungsschlüssel kennt, kann am Fehlschlag mit fremdem Passwort auf ein bestehendes Konto schließen. Ein Vereins-Admin kann ein Konto unter einer fremden E-Mail anlegen, bevor der Inhaber es tut. | 3, 4, 5 |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase4`): Phase 4 Einstellungen und Benutzer je Verein.** `V4.7` (`tenant_membership.password`, `pending`) mit Rückbauskript. **Verein:** Tab „Verein“ mit Name, Farbe, Logo, Favicon, Vereinsflieger, Admin-Zugängen und Modulen (nur lesend); `PUT /tenant/current`, `PUT`/`DELETE /tenant/current/logo` und `/favicon`. **Benutzer:** „Hinzufügen“ per E-Mail (`POST /user`, nur für Mitglieder der Mitgliederliste), Löschen beendet die Mitgliedschaft und anonymisiert nur Konten ohne weiteren Verein. **Neu aufgenommen:** Benutzer beim Import (Punkt 7). **Vorgezogen aus Phase 6:** Anzeige von Logo, Farbe und Favicon. **Abweichend:** Die Anmeldung mit dem Passwort eines anderen Vereins gilt nur dort, wo das Konto belegt ist. Eigene Vereine zeigt nur eine lokale oder Admin-Sitzung; VF- und Vereinspasswort-Sitzungen sehen nur den aktuellen. Wer schon anderswo einen Admin-Zugang hat, meldet sich einmal damit über den Einmal-Link des neuen Vereins an. Rechte für noch nicht angemeldete Benutzer sind nur in Vereinen mit VF-Key möglich, sonst erst nach der Registrierung (der Schlüssel ist den Mitglieder-Admins bekannt). **Damit entschärft:** das in Phase 3 notierte Risiko eines Kontos unter fremder E-Mail; es öffnet keinen anderen Verein mehr. **Bleibende Risiken:** Wer einen gültigen Registrierungsschlüssel und die E-Mail kennt, kann sich als dieses Mitglied registrieren. Wem ein anderer das Konto angelegt hat, der nutzt in seinem Verein ein eigenes Passwort; das Passwort des Kontos kann nur ein Super-Admin per Link neu setzen. **Hinweis:** Importierte Mitglieder stehen sofort in Auswahllisten (Mängel, Logbuch), auch ohne je angemeldet gewesen zu sein. | 3 (Punkt 7), 4, 5 (Vorgaben für neue Vereine), 6 (Branding) |
| 2026-12-14 | **Neu geplant: Anzeige der eigenen Super-Admin-Rolle.** Abzeichen im Kontomenü und unter „Meine Einstellungen“, nur für das eigene Konto sichtbar. | 5 (Punkt 1) |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase5`): Phase 5.1 Plattformseite.** `V4.8` (`platform_audit_log`) mit Rückbauskript; `/platform/tenants`, `/platform/super-admins`, `/platform/audit-log`; Seite `/platform`, Abzeichen der eigenen Rolle, Hilfe. Die Vorgaben für neue Vereine (Phase 1, Punkt 4) stehen in `db/template/new-club.sql`. **Ergänzend:** (1) Weitere Vereine sind gesperrt, bis `app.severalClubs=true` gesetzt ist, weil danach kein Rückbau mehr möglich ist. (2) Anlegen und Entsperren verlangt eine Sitzung über den Admin-Login; damit ist belegt, dass mindestens ein Super-Admin danach noch auf die Plattform kommt. (3) Die Kurzadresse ist nach dem Anlegen fest. (4) Den ersten Admin kann die Plattform nur einladen, bis sich einer angemeldet hat. Danach ist es Sache des Vereins. (5) Die Plattform zeigt nicht, wer einen Verein administriert, nur ob sich schon ein Admin angemeldet hat. (6) Neue Vereine bekommen alle Module und keine Sicherheitsfrage (deren Vorgabe kennt jeder). (7) Die eigene Rolle kann man sich auf der Seite nicht entziehen. (8) Ohne Verein angemeldete Super-Admins landen auf `/platform`. **Bleibendes Risiko:** Ein Vereins-Admin kann ein Konto unter fremder E-Mail anlegen; wer es zum Super-Admin ernennt, muss vorher prüfen, wem es gehört (Warnung auf der Seite). **Verschoben:** Module schalten nach 5.2. | 1 (Punkt 4), 5 |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase5`): Phase 5.2 Als Verein arbeiten und Module, Ausblenden der Module aus Phase 6 vorgezogen.** `V4.9` (Methode und Pfad im Protokoll, neue Aktionen) mit Rückbauskript. **Als Verein arbeiten:** Token für höchstens eine Stunde mit `superAdminImpersonator`, `ROLE_ADMIN` im Verein und ohne Plattformrolle; die Rolle wird bei jeder Anfrage neu geprüft. Jede Anfrage steht im Protokoll, bevor sie beantwortet wird. Banner mit „Beenden“; das gilt auch, wenn der Super-Admin dort als Mitglied weiterarbeitet. **Module:** Dialog je Verein mit Vorschau vor dem Abschalten. **UI:** Menüs, Kacheln, Seiten, Einstellungen, Statistik, Kiosk und Querverweise richten sich nach den Modulen des Vereins. **Abweichend bzw. ergänzend:** (1) Die Vorschau nennt nur Recht und Anzahl der Mitglieder, keine Namen, weil die Plattform keine Daten der Vereine zeigt. Die Namen stehen im Protokoll des Vereins. (2) Einzelne Zugriffe und entzogene Rechte stehen nur dort, nicht auf der Plattform. (3) Nicht protokolliert wird, was die Seiten von selbst abfragen und nur die eigene Sitzung betrifft (Benachrichtigungen, Trophäen-Toast, Vereinsprofil). Der Pfad steht ohne Suchparameter im Protokoll. (4) Beim Arbeiten als Verein gibt es keine Trophäen, keine Kiosk-PIN und keinen Admin-Zugang. (5) Ohne Modul `MAINTENANCE` bleibt `/maintenance` als reine Geräteliste für Wartungs- und Betriebsadmins. **Bewusst so:** Was ein Super-Admin dabei anlegt, zeigt im Verein „Unbekannter Benutzer“, wenn er dort kein Mitglied ist. **Offen:** Die Hilfe listet auch Themen nicht genutzter Module. | 5 (Punkt 1 ohne Löschung, Punkt 2), 5.3 (Protokolleinträge löschen), 6 (Ausblenden erledigt) |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase5`): Phase 5.3 Löschen mit Karenzzeit.** `V4.10` (Aktionen im Protokoll) mit Rückbauskript; die Spalten an `tenant` gibt es seit `V4.0`. `POST`/`DELETE /platform/tenants/{id}/deletion`, Job `ClubDeletionJob` (täglich 04:00). **Ergänzend:** (1) Löschen geht nur bei gesperrten Vereinen. Damit bleibt immer ein aktiver Verein übrig, und es braucht zwei bewusste Schritte. (2) Einplanen verlangt den Admin-Login und den eingetippten Vereinsnamen. (3) Die Frist ist 30 Tage (`app.clubDeletionGraceDays`). Nach dem Zurücknehmen ist der Verein wieder gesperrt. (4) Aus dem Protokoll gehen `CLUB_REQUEST` und `RIGHT_REVOKED`, und die E-Mail-Adressen der eingeladenen Admins werden geleert. Die übrigen Einträge behalten den Vereinsnamen. (5) Alles geschieht in einer Transaktion; schlägt etwas fehl, bleibt der Verein ganz erhalten, und der nächste Lauf versucht es erneut. **Geprüft auf Postgres:** Nach dem Löschen steht in keiner Vereinstabelle mehr eine Zeile des Vereins. **Bleibt bestehen:** Einträge der Bugliste samt Autorenname (wie beim Löschen eines Benutzers) und die Datenbank-Dumps unter `backups/`; diese muss der Betreiber selbst entfernen. | 5 (Punkt 3 erledigt), 5.4 (Export vor dem Löschen) |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase5`): Phase 5.4 Datenexport, damit Phase 5 abgeschlossen.** Keine Migration. `GET /tenant/current/export` (`ClubExport`), Karte „Datenexport“ im Tab „Verein“. Das ZIP enthält eine JSON-Datei je Tabelle, Fotos, Logo, Favicon, eine Übersicht und eine Erklärung (de/en). **Abweichend bzw. ergänzend:** (1) Pfad unter `/tenant/current` wie die übrigen Endpunkte des Vereins. (2) Kein Hintergrundauftrag: Die Datei entsteht erst vollständig im temporären Verzeichnis und wird dann gesendet, höchstens eine je Verein gleichzeitig (`409`). Fotos werden einzeln gelesen, der Speicherbedarf bleibt klein. Reicht das nicht mehr (Zeitlimit eines Proxys), ist der Auftrag mit Link nachzurüsten. (3) Neue Tabellen sind automatisch dabei. Ein Test schlägt an, wenn eine neue Spalte nach einem Geheimnis aussieht. (4) Zusätzlich draußen bleiben Registrierungsschlüssel, unbekannte Einstellungen, die Rohdaten der Alarmanlage (Schlüsselnummern sind gekürzt), Benachrichtigungen und die Bugliste, die der Plattform gehört. (5) Gesperrte Vereine können nicht exportieren; darauf weisen die Dialoge zum Sperren und Löschen hin. | 5 (Punkt 4) |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase6`): Phase 6 Umbenennung, Vereinsname und Hilfe nach Modulen.** Keine Migration. **Name:** ACL CMT steht je Schicht an einer Stelle (`util.AppName`, `schedule-ui/app-name.ts`); Fenstertitel „Seite · Verein · ACL CMT“, Produkt- und Vereinsname auf den Anmeldeseiten, Begrüßung und Fußzeile mit dem Verein, Swagger, Authenticator-App, `PRODID`. **Ausgaben:** PDF mit Logo, Verein, Plan und Zeitraum; ICS mit dem Verein als Kalendername. **Bugliste:** Autor und (bei mehreren Vereinen) Verein sehen nur Super-Admins. **Hilfe:** Themen kennen ihre Module und fehlen in Übersicht, Inhalt, Suche und Links, wenn der Verein keines davon nutzt. **Abweichend bzw. ergänzend:** (1) Die CSV bleibt im Inhalt unverändert, weil andere Programme sie einlesen; der Verein steht im Dateinamen. (2) Ins PDF kommen nur Logos als PNG oder JPEG. Die PDF-Bibliothek lädt beim Zeichnen eines SVG fremde Adressen nach, auch wenn man es ihr verbietet. (3) Ein „?“ oder die Adresse öffnet auch ausgelassene Hilfethemen. (4) Die Hilfetexte sagen „die Anwendung“ statt des Produktnamens, `help.spec.ts` verbietet „ACL“ dort weiterhin. (5) Offen bleibt, ob andere Vereine „ACL“ im Produktnamen sehen sollen. | 6 |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase7`): Phase 7 Tests und Absicherung.** Keine Migration. Neue Tests siehe [Phase 7](#phase-7--tests-und-absicherung). **Dabei gefunden und behoben:** (1) `/plan/list`, `/plan/fetch`, `/plan/participantAvailability/fetch` und `/participant/fetchByMail` lieferten jedem Mitglied den Registrierungsschlüssel, die E-Mail und das Geburtsdatum der anderen Mitglieder des eigenen Vereins; mit dem Schlüssel konnte man sich als noch nicht registriertes Mitglied anmelden. Pläne tragen nur noch Namen und Dienste, `fetchByMail` gibt es ohne Recht nur für die eigene Adresse. (2) Jedes Mitglied konnte die Verfügbarkeiten anderer überschreiben (jetzt `403`). (3) IDs von Planeinträgen, Dienstterminen, Verfügbarkeiten und Dienstzeiträumen eines anderen Vereins ergaben `409` statt der Antwort für unbekannte IDs (Daten waren nicht betroffen). |
| 2026-12-14 | **Neu geplant: Doku „Erste Schritte“** für Administratoren neuer Vereine (de/en), zum Abschluss von Phase 8, mit Pflegeregel in `CLAUDE.md`. |
| 2026-12-14 | **Umgesetzt (Branch `tenancy_phase8`): Phase 8 bis auf den Abschluss.** Keine Migration. **Probe mit Produktionsdaten:** `rollback-check.sh --dump <datei>` spielt einen Dump in einen eigenen Container ein, migriert hoch, ruft 28 Seiten ab, vergleicht die Zeilenzahlen, baut zurück, vergleicht jede Zeile und startet den alten Stand darauf. Bestanden mit dem Dump vom 2026-12-12 (Produktion auf `V3.40`): `3.40 → 3.43 → 4.10 → 3.43`, keine Zeile verloren, Schema gleich, VF-Key in beide Richtungen lesbar. Einzige Abweichungen nach dem Rückbau: die Plangrenzen stehen auf Mitternacht (so gewollt, `U3.48`), und der VF-Key ist neu verschlüsselt. **Doku:** Hilfethema „Erste Schritte für neue Vereine“ (de/en), verlinkt aus Startseite, Einstellungen und der Einladung des ersten Admins; Deploy-Anleitung im README; Pflegeregel in `CLAUDE.md`. **Ergänzend:** (1) „Erste Schritte“ ist Teil der Hilfe und keine eigene Datei, damit neue Admins es in der Anwendung finden und die Tests beide Sprachen vergleichen. (2) `build-and-run.sh` baut nicht, solange `application-docker.properties` `spring.datasource.username=schedule` enthält; sonst fiele das erst auf, wenn die alte API schon steht. (3) Dumps im Wurzelverzeichnis ignoriert Git. **Offen:** Punkt 12. Er setzt voraus, dass der neue Stand in Produktion läuft und sich bewährt hat, denn danach gibt es keinen Rückweg mehr. | 8 (Punkte 10 und 11 erledigt) |
| 2026-12-15 | **Entscheidung: Die Mandantenfähigkeit ist abgeschlossen.** Der neue Stand läuft in Produktion ohne Auffälligkeiten. **Entfernt:** Rückbauskripte (`db/rollback`), `rollback-check.sh`, der Befehl `rollback` von `build-and-run.sh`, die Rückbau-Tests; aus `db-rollback.sh` wird `db.sh` (`dump`, `version`, `create`). **`V4.11`** löscht `auth_role`, `auth_user_roles`, `auth_user_permissions`, `auth_user.kiosk_pin`/`display_name`, `request.participant_id` und `common_settings.legacy_value`. `VFApiKeyStore` liest nur noch `v2:`; liegt der Key noch im alten Format vor, bricht `V4.11` mit einer Meldung ab und ändert nichts (einmal den Stand `a211db4` starten, siehe README). **Weitere Vereine** sind freigegeben: `app.severalClubs` und der Zustand `LOCKED` entfallen. **Neu:** Beim Anlegen eines Vereins sind alle Module aus, mindestens eines muss gewählt werden (bisher bekam er alle). | 8 (Punkt 12 erledigt) |
