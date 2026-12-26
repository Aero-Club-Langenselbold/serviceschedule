# ACL CMT

The ACL Club Management Tool for gliding clubs: members and service schedules, aircraft maintenance (kanban tasks, templates, defects, logbook, inventory), winch book, checklists, an alarm system event log, user rights and bug/feature requests. Repository, jar, images and database keep their former technical name (`serviceschedule`, `schedule-api` …).

| Part | Stack | Directory |
| --- | --- | --- |
| Backend | Spring Boot 4.2, Java 25, PostgreSQL 17, Flyway | [schedule-api/](schedule-api/) |
| Frontend | Nuxt 4 (SPA), Nuxt UI 4, Pinia, i18n (de/en) | [schedule-ui/](schedule-ui/) |

Notes on code structure, conventions, roles/rights and the maintenance module are in [CLAUDE.md](CLAUDE.md).

## Prerequisites

- Java 25 (JDK), Maven 3.9+ (or the bundled wrapper `./mvnw`)
- Node.js 22+ and pnpm
- Docker or Podman (for the database or the whole stack)

## Local development

**1. Start the database** (PostgreSQL on port 5432, user/database `schedule`, password `password`):

```bash
docker compose -f docker-compose-local-db.yml up -d
```

**2. Start the backend** – Flyway creates or migrates the schema on startup:

```bash
cd schedule-api
./mvnw spring-boot:run
```

The API runs at http://localhost:8080/api/v1, Swagger UI at http://localhost:8080/api/v1/swagger-ui/index.html, the health check at http://localhost:8080/api/v1/actuator/health.

**3. Start the frontend:**

```bash
cd schedule-ui
pnpm install
pnpm dev
```

The UI runs at http://localhost:3000 and talks to the API configured as `API_URL` in `schedule-ui/.env` (default: `http://localhost:8080/api/v1/`).

## Legal notice, privacy policy and contact

The footer of every page, also before signing in, links to these pages of the operator of the application. The addresses are in [schedule-ui/legal-links.ts](schedule-ui/legal-links.ts) and are the same for every club; whoever runs the application for somebody else changes them there and builds the UI anew.

## Signing in and the first users

How members sign in depends on whether a Vereinsflieger API key is stored (**Settings › Administration**):

- **Without a key (local sign in):** members register once under **Register** on the login page with their e-mail address, a strong password (checked on the page) and the registration key of their participant (column in the member list, created for every participant), then sign in with e-mail and password. Only people set up as participants can register.
- **With a key (Vereinsflieger sign in):** members sign in with their Vereinsflieger credentials, the answer to the club's security question and, if enabled for their Vereinsflieger account, the 2FA code. There is no registration: the account is created at the first sign in, but only for members with a participant of the same e-mail address (import them under **Mitglieder › Import**, from Vereinsflieger or CSV). Administrators and super administrators get in without a participant.

**Empty installation:** there is nobody yet who could create participants or grant rights, so the first administrator is prepared in the database:

1. Create a participant with a registration key, e.g.
   ```sql
   SET app.tenant_id = '7e0a0000-0000-4000-8000-000000000001';  -- the club the rows belong to
   INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth, registration_key)
   VALUES (gen_random_uuid()::text, 0, 'Ada', 'Admin', 'admin@example.org', '1980-01-01', 'first-key');
   ```
2. Register under **Register** on the login page with this e-mail address and the key `first-key`.
3. Make the user an administrator:
   ```sql
   SET app.tenant_id = '7e0a0000-0000-4000-8000-000000000001';
   INSERT INTO tenant_membership_role (membership_id, role)
   SELECT m.id, 'ROLE_ADMIN' FROM tenant_membership m JOIN auth_user u ON u.id = m.user_id
   WHERE u.username = 'admin@example.org';
   ```
   For the platform role set `app.bootstrapSuperAdmin=admin@example.org` as well (see below).

Administrators then grant further rights (schedules, members, alarm system, maintenance, operations, events) in the app under **Users** and assign `ROLE_ADMIN` there.

**Switching to the Vereinsflieger sign in** (administrators, **Settings › Administration**): set `app.settingsEncryptionKey` in `application-docker.properties` first (`openssl rand -base64 32`, keep it with the database backups), then set the security question and answer, then store the API key. The key is only stored after a test sign in at Vereinsflieger with your own account, whose e-mail must be your username here, so a wrong key cannot lock everybody out. From then on the login page asks for the Vereinsflieger credentials. Accounts created by this sign in have no local password. If the key is deleted, those members cannot sign in until it is stored again; administrators use their admin access (below). Passwords of members who registered locally before are kept.

**Admin access:** administrators and super administrators can also sign in without Vereinsflieger, with their own password and the code of an authenticator app (**Zugang für Vereins-Admins** at the bottom of the login page, `/login/admin`). It keeps working when the API key was deleted or cannot be read, or Vereinsflieger is down, so set it up in time:

- **Set it up yourself:** sign in as usual, open **Meine Einstellungen** (account menu) and choose **Einrichten** under **Admin-Zugang**: scan the QR code, enter the code the app shows and a password of at least 12 characters. Password and app are changed in the same place, with the current password and code.
- **Invite another administrator:** **Benutzer › Admin-Zugang** on their row creates a one-time link (valid for 72 hours, shown only once). Pass it on yourself, the app sends no e-mails. It only sets up a new access.
- **Password or phone lost:** a super administrator creates a link the same way; theirs resets an existing access. Have at least two super administrators with an admin access.
- After 5 failed attempts an account is locked for 15 minutes. There is also a limit of 50 failures per address. Behind a reverse proxy all requests share its address unless `server.forward-headers-strategy=native` is set.

It needs `app.settingsEncryptionKey`. If that key is lost or changed, the admin accesses can no longer be read either. While the Vereinsflieger sign in also depends on it, nobody gets in; then delete the stored API key in the database (`DELETE FROM common_settings WHERE setting_key = 'vf_api_key';`), sign in on the normal login page with your admin password and set up the admin access and the API key again. The name shown in the authenticator app can be changed with `app.totpIssuer` (default `ACL CMT`; accesses set up before keep the name they were added with).

**Links and QR codes:** whoever opens a page without being signed in gets to it after signing in, whichever way they sign in (`/login?redirect=<path>`, only pages of the application). On a kiosk tablet this is limited to the areas of the chosen operation.

**Kiosk:** members who set a 6-digit PIN under their profile sign in on a shared tablet with e-mail and PIN (tab **Kiosk** on the login page); kiosk sessions only reach maintenance and operations.

**Super administrators** run the platform (menu entry **Plattform**: clubs, super administrators, log, the modules a club uses) and the bug list. They see their role in the account menu and under **Meine Einstellungen**. Every administrator became one with migration `V3.44`. On an empty installation, set `app.bootstrapSuperAdmin=<e-mail>` (e.g. in `application-docker.properties`): the user with this e-mail gets the role at start as long as nobody holds it. Super administrators grant or revoke the role of others on the tab **Super-Admins**. The role is never shown or assignable on the **Users** page and grants nothing within the club.

**Helping a club:** the platform shows no data of the clubs. With **Plattform › Als Verein arbeiten** a super administrator gets the rights of its administrator for up to an hour (`app.jwtImpersonationExpirationMs`). Every access is logged, the administrators of the club read the log under **Einstellungen › Verein › Protokoll**.

**Taking the data along:** administrators of a club download all of its data as a ZIP under **Einstellungen › Verein › Datenexport** (`GET /tenant/current/export`: a JSON file per table, photos, logo; no credentials, no notifications, no bug list). A disabled club cannot export any more, so do it before disabling or deleting it. The file is written to the temporary folder of the API first and deleted after the download; it needs about as much space there as the photos of the club.

**Votes** (module **Veranstaltungen**): prepare them on **Veranstaltungen › Verwalten** and open them one by one while the event is running. A poll with a time limit is closed by a job every 5 seconds (`schedule.event-polls.cron`, `-` disables); late votes are refused in any case. Members entered by hand vote in the room: after closing, enter their votes, only then is the result shown. Anonymous votes are stored without any reference to the person and shuffled with every further vote; somebody who watches the database server continuously could still link them.

**Minutes and deletion of events:** after the event has ended, download the minutes on **Veranstaltungen › Verwalten › Protokoll** (German or English), have them signed and keep them outside of the application. A nightly job (`schedule.event-deletion.cron`, default 03:45, `-` switches it off) deletes events once the retention period of the club is over (**Einstellungen › Veranstaltungen**, default 90 days after the end, can be switched off). An ended event is only deleted after its minutes were downloaded or the club did without them, a running one never: end it first. The same job reminds the event administrators through the bell 14 days before a deletion, and every 14 days while the minutes are missing or nobody ended the event. Database dumps (`backups/`) still contain deleted events.

**Deleting a club:** only a disabled one, after the admin sign in and with its name typed in (**Plattform › Löschen**). It is deleted by the nightly job (`schedule.club-deletion.cron`, default 04:00, `-` switches it off) once `app.clubDeletionGraceDays` (default 30) are over, until then it can be taken back. All of its data goes, and the accounts that belong to no other club are anonymised. Database dumps (`backups/`) still contain the club, remove them yourself.

**Creating a club:** sign in with the admin access (with several clubs a Vereinsflieger session does not carry the platform role), then use **Plattform › Verein anlegen**. Choose the modules the club uses: none is preselected and at least one is needed. They can be changed later with **Module**. The module **Veranstaltungen** (events) is still being built: events can be planned, members join them with a code or QR code and vote in them (see **Votes** below), their minutes come as PDF and the bell tells members about them. Switch it on for a club only after a trial run without binding resolutions; the help topic **Checkliste für Vereine** / **Checklist for clubs** (`/help/events/club-checklist`) lists what the club has to settle first (bylaws, invitation, data protection). **Admin einladen** then creates the one-time link for its first administrator, for whom the help has the topic **Erste Schritte für neue Vereine** / **Getting started with a new club** (`/help/settings/getting-started`).

## Closing a service plan

Administrators and holders of the right for the schedules close a generated plan with **Schließen** in the plan list. Everybody can still read and export it, but nobody can change it any more: no new generation, no changes of entries, days, day comments or availabilities, and it cannot be deleted. A service with dates in a closed plan cannot be deleted either. **Closing is final**, there is no button to open the plan again.

## Task areas (maintenance)

Maintenance administrators keep the task areas (**Aufgabenbereiche**, e.g. Rumpf, Tragflächen, Anhänger: the part that is worked on; in the code and API `taskCategory`) at the top of **Wartung › Vorlagen** (a row of areas with their number of templates; **Bearbeiten** opens the list to add, rename, put in order and delete). They are not the **Geräteart** (Flugzeug, Fahrzeug, Sonstiges Gerät; `category` in the code) a template or spare part applies to. Every area has a colour (12 to choose from, a new area gets the one used least; the colour field in front of the name changes it): the board draws the whole card in shades of it (light background, strong strip on the left, badge). Below it the templates are grouped by area (the ones without last); the plus next to an area heading adds a template in that area. An area is optional on every task and template. Tasks created from a template, and copies of a task, take over its area. **Aus Vorlagen anlegen** on the board of an aircraft groups the templates by area, so one tick takes every template of an area for that aircraft. The board shows the area on the cards and filters by it (`?category=<id>`, `none` = without). Deleting an area keeps its tasks and templates, only without area. Existing tasks start without area (migration `V4.30`).

## Photo and manual of aircraft and equipment

Maintenance and operations administrators add a photo and a manual to an aircraft or other equipment: open it for editing (**Bearbeiten** on the board, or the pencil on **Geräte** without the module Wartung) and use the section below the form, which stores at once. The photo (JPEG, PNG, WebP or GIF, scaled down in the browser) is shown above the registration on the checklist page and on the cards of the maintenance overview; a new one replaces it. The manual is called **Flughandbuch** for aircraft and **Betriebsanleitung** for vehicles and other equipment. It is either an uploaded PDF of up to 50 MB or a link (http/https); adding one removes the other. Every member opens it from the cards (a link in a new tab, the PDF loaded with the session). Both are part of the data export (`files/aircraft/`) and go with the equipment.

**Uploads of up to 50 MB:** the API accepts multipart requests up to 51 MB (`spring.servlet.multipart.*` in `application.properties`). A reverse proxy in front of it has to let them through, e.g. `client_max_body_size 51m;` for nginx (its default is 1 MB), otherwise uploading a manual ends with `413` from the proxy.

## Colours of the checklist page

**Betrieb › Checklisten** colours every card by the checklist of the start of operations (**Betriebsbeginn**) of today: red = not started, orange = in progress, blue = confirmed and waiting for approval, green = approved (or confirmed, for a checklist without approval). The end of operations does not change the colour; equipment without a start of operations checklist stays white.

A checklist is not started by a button: its page shows the items at once, ready to fill in, as **Noch nicht begonnen**. The first item answered or commented (or a defect reported from it) starts it: it is **In Bearbeitung** from then on and whoever did it is its recorder. Opening the page alone changes nothing, so the card stays red until somebody really checks something.

## The logbook in the header

The logbook has its own book icon in the header, before the statistics, and is no longer in the menu **Wartung**: besides repairs and maintenance it holds incidents, the days of the winch book and of the flight operations.

## Classifications of defects

A defect may get one classification when it is reported or edited, e.g. **Lackschäden**, **Unklar** or **Piloteninfos**. Choosing it presets the priority (Lackschäden low, Unklar high, Piloteninfos normal); the member can still change the priority, and it stays the defect's own afterwards. Maintenance administrators keep the list with **Klassifizierungen** at the top of the defect book: names, the priority each presets, the order, new ones; a removed classification disappears from its defects, their priority stays. Every club starts with the three above (existing clubs by migration `V4.40`, new ones from the template).

The priority **Sehr niedrig** is gone: there are three priorities (Hoch, Normal, Niedrig), defects that had it became **Niedrig** (`V4.40`).

## Damage map: where a defect is on the aircraft

Every aircraft (kind **Flugzeug**, not vehicles or other equipment) can get a **Schema für Mängel** in its edit dialog (once saved, needs the defect book): a few properties – engine (none, retractable, FES, nose engine), tail (T, cross, conventional, V), wing position, span, seats, landing gear, winglets, flaps, airbrakes, struts – make a uniform drawing from above, below and both sides. Presets (single-seat glider, flapped, V-tail, two-seater, motor gliders, touring motor glider, low and high wing powered aircraft) and **Von anderem Flugzeug** fill the form, the preview shows the result at once. The schema belongs to the aircraft, not to its type, because e.g. winglets differ between aircraft of the same type. Maintenance and operations administrators set it (`PUT`/`DELETE /maintenance/aircraft/{id}/schema`, migration `V4.50`); changing the kind of the aircraft away from **Flugzeug** removes it.

When a defect of such an aircraft is reported (defect book or checklist), its place can be marked on the drawing (optional; other open defects show as grey dots, the views can be zoomed). A defect has at most one place, shown in the detail as a drawing and in words (e.g. „Linker Flügel · Unten · nahe der Spitze“) and in the lists. Every member can mark, change or remove it later until sign-off (`PUT`/`DELETE /maintenance/defects/{id}/location`), every change is in the activity log. Places are stored relative to the part, so they stay on it when the schema changes; a part that no longer exists shows the place approximately and says so.

Filtered to an aircraft with a schema, the defect book switches between **Liste** and **Karte**: the **Schadenskarte** shows every open defect with a place, coloured by priority, filterable by classification, with the number per view and of the open defects without place; a dot opens the defect. The checklist page links to it when an open defect has a place.

Maintenance administrators also get the **Mängelübersicht** (menu **Wartung**, `/maintenance/defect-overview`): every aircraft with all four views of its drawing and all open defects on them. A dot opens the defect; open defects without a place are listed below the drawing, an aircraft without schema can get one right there.

The cards of **Flugzeuge & Aufgaben** lead straight to the defects of an aircraft (**… offene Mängel**, also with none open) and to its **Schadenskarte**; maintenance and operations administrators edit an aircraft with the pencil on its card, without opening the board. The dialogs for reporting a defect and for editing an aircraft use the whole window when the aircraft has a schema, so the drawing is as large as possible: beside the fields on wide screens, below them on tablets and phones.

Marking is optional for now. Making it mandatory later per classification is prepared but not built.

## Defects on the checklist page

The checklist of a day shows the known open defects of its aircraft or equipment above the items (open or in progress, the highest priority first, each linked to the defect book), already before the checklist is started. **Mangel melden** is one button at the bottom of the page that stays in view while the list scrolls (together with **Abgeschlossen** and the approval). The dialog asks for the item the defect was noticed at, the item just checked as not OK is suggested; that item is then marked not OK. **Kein bestimmter Prüfpunkt** reports a defect of the aircraft that belongs to no item and leaves the checklist as it is.

## Photos of defects

Every member adds photos to a defect: when reporting it (also from a checklist item; the photos are uploaded right after saving) and in the detail of the defect. On phones and tablets the main button opens the camera, the second one the gallery, as in the winch book. Photos are scaled down in the browser, up to 10 MB are accepted. Whoever uploaded a photo and maintenance administrators delete it until the defect is signed off; adding and removing shows in the activity of the defect. The photos are exported (`files/defects/`) and go with the defect.

## Photos of inventory items

Maintenance administrators add a photo to an item of the inventory in its form (**Foto auswählen**; on phones and tablets the camera first). It is uploaded with **Speichern**, also for a new item, and removed the same way. The browser scales it down and makes a small version of it (160 px), which shows next to the item in the inventory list (tap it to see the photo large) and in every list where material is chosen: tasks, defects, logbook, winch book incidents, the material of an incident type and the compound material. **Duplizieren** copies the photo. The photo is part of the data export (`files/inventory/`, the small version is not) and goes with the item.

## Defects in the logbook

When a defect is set to done or rejected in the defect book, the logbook of its aircraft or equipment gets an entry linked to it (today, kind **Reparatur**, the title of the defect as summary, the comment of the closing, e.g. the reason of a rejection, as details, the member who closed it as performer), unless an entry already documents the defect (e.g. the one that reported it as done). Closing it again after reopening writes no second entry. It is an ordinary entry, editable and deletable like any other. New entries written by hand start without performer.

## Changes and deletions in the logbook

Some records of an aircraft or equipment leave an entry of the kind **Änderung** in its logbook when they change or go, so nothing disappears without a trace (written by the application, today, the member who did it as performer; read only for everybody, also administrators):

- a checklist of the operations (Betriebsbeginn/Betriebsende) changed (items removed or added, approval required) or deleted (its items),
- the started checklist of today discarded because its checklist was deleted and created anew (its items with what was ticked),
- a defect deleted (description, status, priority),
- a maintenance task deleted (description, status, its checklist with what was done).

Creating a checklist, a defect or a task writes nothing, nor do changes of defects and tasks (they have their own history). The filter **Änderung** of the logbook shows only these entries; the statistics do not count them. Deleting the aircraft still deletes its whole logbook.

## The logbook

The logbook is no module of its own: every club that uses the maintenance, the defect book, the checklists or the winch book has it, and the winch book, the defect book and the records of changes always write into it. Clubs without any of these see no logbook.

Entries no longer need an aircraft or equipment. Members write incidents without equipment by hand (kind **Vorfall**, e.g. a near collision on the taxiway); repairs and maintenance still name their equipment, and defects and material can only be linked to an entry with equipment. The filter **Ohne Gerät** shows the entries without equipment.

## Flight directors, flight instructors and the operations settings

Operations administrators set up the operations under **Einstellungen › Betrieb**:

- **Rollen**: the services that make a member a flight director ("Betriebsleiter", e.g. the services Betriebsleiter and Flugleiter) or a flight instructor ("Fluglehrer"), like the service of the winch drivers. The import from Vereinsflieger gives the services named like the functions, so add the services before importing. Flight instructors approve and reopen checklists, read the checklist archive and get the notification of a submitted checklist; flight directors run the flight operations. Operations administrators may do both.
- **Richtungen und Sektoren**: the operating directions (e.g. 25 and 07) and the sectors the flight director chooses from.
- **Kontakte**: phone numbers and emergency numbers, shown to flight directors and operations administrators only.
- **Dokumente**: manuals and how-tos (PDF, Word, ODT, text, PNG, JPEG, up to 50 MB) the flight directors download; they are part of the data export (`files/operations/`).
- **Seilpositionen**: where the ropes lie at the winch (e.g. links, rechts) and which rope lies where, for every direction when the positions change with it. A rope keeps its name ("Stoffseil") and is shown as "Seil links (Stoffseil)"; a retired rope hands its positions to the rope that takes its place.

Renaming or removing a direction, sector or position changes nothing that was already recorded.

## Flight operations

**Betrieb › Flugbetrieb** (flight directors and operations administrators; every member reads it, also older days through the logbook) records the operations of a day:

- **Flugbetrieb beginnen** (optionally with the direction) makes the user the responsible flight director. Only that flight director enters the direction and the releases; another one takes over with their own account (**Betriebsleitung übernehmen**). "Entered by" is always the signed in user.
- **Betriebsrichtung**: the direction of the moment, changeable during the day. The page shows where the ropes lie in it ("Seil links (Stoffseil)"), the winch book uses the same names.
- **Sektorenfreigaben**: a sector of the settings with lower limit (GND or an altitude) and upper limit in FL or ft MSL, who granted it (free text) and the time (now when left empty; only today, not in the future). Withdrawing records who withdrew it.
- **Betrieb beenden** withdraws every open release and ends the day. Nobody did? The job `schedule.flight-ops-day-end.cron` (default 00:05, `-` disables) ends every earlier day still running: the releases are withdrawn at the end of that day, marked as automatic. The operations can be started again the same day.
- Contacts, emergency numbers and documents of the operations settings are shown to flight directors and operations administrators.
- **Protokoll (PDF)** downloads the minutes of a day for every member.

Every event is only ever added, never changed or deleted (the database role of the application may not update or delete them; only deleting the whole club removes them). A mistake is put right with **Korrigieren**: a new event that names the corrected one, says what it should have been (time, direction, limits, contact) or takes it back, with a required reason. Flight directors correct on the same day, afterwards only operations administrators. Every day has one logbook entry of the kind **Flugbetrieb** without equipment (directions as title, flight directors as performers), read only, rewritten with every event; it opens the day and its minutes. On a kiosk tablet in the operation **Flugbetrieb** the page is an area for flight directors. Several devices follow each other live.

## Using the bug list

Under **Bugs & Wünsche** every member reports bugs and feature requests:

- Members see only their own entries and may edit (subject, description, type) or delete them. They comment on open entries.
- Super administrators see the entries of everybody, change the status in the edit dialog and close or reject an entry together with a comment ("Kommentieren und schließen/abweisen"). They are notified about every new entry; the author is notified when the status changes.
- Administrators of the club have no special rights here.

The author is the account that wrote the entry, shown with the name its member had then (without a member the account's name). Entries from before the accounts were stored belong to the account with the member's e-mail address.

## Help in the application

The **?** in the header opens the help for the current page in a panel on the right; what you typed into the page stays. Larger dialogs have their own **?** that leads to the matching section. **Alle Themen** lists every topic, `/help` shows them as a page with search and table of contents; a topic is printed with **Drucken** there. The help follows the language of the interface (German, English) and also works on the kiosk tablet. Topics about modules the club does not use are left out. Without signing in only the topics about signing in are readable. It replaces the former PDF guide.

The texts are Markdown files in `schedule-ui/help/de` and `schedule-ui/help/en` and are delivered with the UI build. After a change to a page, adapt both languages and take its pictures anew:

```bash
cd schedule-ui && pnpm help:screenshots                  # all pictures (public/help/), needs Playwright's chromium
cd schedule-ui && pnpm help:screenshots -g plan-details  # one picture
```

`pnpm test` checks that every page has a topic, that both languages match and that links, names of buttons and pictures exist.

## Tests

```bash
cd schedule-api && ./mvnw test      # backend: unit and integration tests against H2, no database needed
# they run with the JVM in a far time zone on purpose (Pacific/Kiritimati, UTC+14); another one:
./mvnw test -Dtests.timezone=Pacific/Honolulu
# tests against a real PostgreSQL (Testcontainers, e.g. the migrations and the row level security); with Podman:
DOCKER_HOST=unix://$XDG_RUNTIME_DIR/podman/podman.sock TESTCONTAINERS_RYUK_DISABLED=true ./mvnw test -Ppostgres
cd schedule-ui && pnpm test         # frontend: Vitest, API mocked
cd schedule-ui && pnpm test:e2e     # E2E: Playwright against a production build, API mocked
                                    # (once: pnpm exec playwright install chromium webkit)
```

## Build

```bash
cd schedule-api && ./mvnw clean package            # target/schedule-api.jar (-DskipTests to skip tests)
cd schedule-ui && pnpm exec nuxt generate          # static files in .output/public
cd schedule-ui && pnpm exec nuxt generate --dotenv .env.production   # against the production API
```

## Run the whole stack (containers)

`build-and-run.sh` builds API and UI and starts database, API and nginx with Podman Compose:

```bash
./build-and-run.sh              # build and start (UI: http://localhost:8081, API: http://localhost:8080/api/v1)
./build-and-run.sh --tests      # run the backend tests during the build
./build-and-run.sh --prod       # build the UI against the API URL from schedule-ui/.env.production
./build-and-run.sh --no-build   # start the last build
./build-and-run.sh --tag <ref>     # build (first time, from a git worktree) and start another git tag or commit
./build-and-run.sh builds       # list the kept builds
./build-and-run.sh stop | logs | status
```

Every build is kept: images `localhost/schedule-api:<commit>` / `localhost/schedule-ui:<commit>` (suffix `-dirty` for uncommitted changes, plus `:latest`) and the static UI in `builds/<commit>/`. Remove old images with `podman rmi` when no longer needed.

Before a start the script compares the database with the code: a database migrated further than the code is refused, and when the code brings new migrations the database is dumped to `backups/` first.

This needs two files that are not in the repository:

- `.env` in the root directory, at least `CORS_ALLOWEDORIGINS=http://localhost:8081`
- `schedule-api/src/main/resources/application-docker.properties` (profile `docker`: database `db:5432`, JWT secret, CORS, logging; template: `application.properties`)

With Docker instead of Podman: build backend and UI as above, then run `docker compose up -d --build`.

The application uses two database roles: Flyway signs in as the owner `schedule` (`spring.flyway.user`), everything else as `schedule_app` (`spring.datasource.username`), for which PostgreSQL keeps the data of the clubs apart (row level security). The role is created at the start with the password `spring.datasource.password`; by default that is also the password of the owner, a separate one for the owner goes into `spring.flyway.password`. Do not set `spring.datasource.username=schedule`: the owner is a superuser and would see every club, so the application refuses to start.

The database files live in `volumes/postgres`. New Flyway migrations (e.g. `V3.2__maintenance.sql` for the maintenance module) run automatically the next time the API starts.

## Deploying a new version

1. **Check `application-docker.properties`:**
   - `spring.datasource.username` must not be `schedule` (remove the line). `build-and-run.sh` refuses to build otherwise. The second database role `schedule_app` is created by itself (see above).
   - `app.settingsEncryptionKey` is mandatory: API keys and admin accesses are stored encrypted with it. Keep it with the database backups.
   - `app.bootstrapSuperAdmin` is only needed for empty installations. Leave it empty otherwise (`app.bootstrapSuperAdmin=`), as `application.properties` holds an example address.
   - `app.severalClubs` no longer exists, remove the line.
2. **Deploy** with `./build-and-run.sh`. It dumps the database to `backups/` before migrating.

**Databases from before multi-club support** (older than `V4.10`) with a stored Vereinsflieger API key need a step in between: the version of commit `a211db4` converts the key at its start, later ones only read the new format. Without it migration `V4.11` stops with a message and changes nothing. Start that version once (`./build-and-run.sh --tag a211db4`, or `git checkout a211db4` and `./mvnw spring-boot:run` for the local database), then the current one. Or delete the key (`DELETE FROM common_settings WHERE setting_key = 'vf_api_key';`) and enter it again in the settings.

## Live channel through a reverse proxy

The API can keep a connection open and send signals to a page (server-sent events, for the pages of the events; without it they refresh every 10 seconds). A proxy in front of it must pass them on at once and must not close the connection while it is quiet. The API asks nginx for it itself (`X-Accel-Buffering: no`, a sign of life every 15 seconds), so the default configuration of nginx is enough. To check an installation, sign in as super administrator, copy the token in the browser console (`JSON.parse(localStorage.session).token`) and run:

```bash
read -rs TOKEN   # paste the token, so it does not end up in the history of the shell
curl -sSN -H "Authorization: Bearer $TOKEN" https://<host>/api/v1/platform/live-test | while IFS= read -r line || [ -n "$line" ]; do echo "$(date +%T) $line"; done
```

It is fine if `event:connected` appears at once, a line with `:` follows every 15 seconds and the connection ends by itself after 5 minutes. Nothing for a long time means that the proxy collects the answer (`proxy_buffering off;`), an earlier end that its timeout is too short (`proxy_read_timeout` of at least 30 seconds). An answer with `"status":401` is no statement about the proxy: the token is missing, incomplete or expired (sign in again and copy it without quotation marks; `echo ${#TOKEN}` shows whether it was pasted), or the proxy drops the header `Authorization`.

## Dumps and going back

Migrations cannot be undone. The way back after a failed deployment is the dump from right before it; what was entered since is lost:

```bash
./build-and-run.sh stop
podman compose up -d db
gunzip -c backups/<file>.sql.gz | podman compose exec -T db psql -U schedule -d postgres   # drops and recreates the database
./build-and-run.sh --tag <former git tag or commit>
```

`schedule-api/scripts/db.sh` works on the local database (`--compose-file docker-compose.yml` for the one of the stack):

```bash
bash schedule-api/scripts/db.sh dump       # to backups/<database>-V<version>-<time>.sql.gz
bash schedule-api/scripts/db.sh version    # newest migration of the database
bash schedule-api/scripts/db.sh create --from schedule --db schedule_copy   # a copy to try something on
cd schedule-api && SCHEDULE_DB_NAME=schedule_copy ./mvnw spring-boot:run     # start the backend with it
```

Dumps hold personal data and clubs deleted since: never pass them on and remove old ones.
