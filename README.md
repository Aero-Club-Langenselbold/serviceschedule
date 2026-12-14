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

Administrators then grant further rights (schedules, members, alarm system, maintenance, operations) in the app under **Users** and assign `ROLE_ADMIN` there.

**Switching to the Vereinsflieger sign in** (administrators, **Settings › Administration**): set `app.settingsEncryptionKey` in `application-docker.properties` first (`openssl rand -base64 32`, keep it with the database backups), then set the security question and answer, then store the API key. The key is only stored after a test sign in at Vereinsflieger with your own account, whose e-mail must be your username here, so a wrong key cannot lock everybody out. From then on the login page asks for the Vereinsflieger credentials. Accounts created by this sign in have no local password. If the key is deleted, those members cannot sign in until it is stored again; administrators use their admin access (below). Passwords of members who registered locally before are kept.

**Admin access:** administrators and super administrators can also sign in without Vereinsflieger, with their own password and the code of an authenticator app (**Zugang für Vereins-Admins** at the bottom of the login page, `/login/admin`). It keeps working when the API key was deleted or cannot be read, or Vereinsflieger is down, so set it up in time:

- **Set it up yourself:** sign in as usual, open **Meine Einstellungen** (account menu) and choose **Einrichten** under **Admin-Zugang**: scan the QR code, enter the code the app shows and a password of at least 12 characters. Password and app are changed in the same place, with the current password and code.
- **Invite another administrator:** **Benutzer › Admin-Zugang** on their row creates a one-time link (valid for 72 hours, shown only once). Pass it on yourself, the app sends no e-mails. It only sets up a new access.
- **Password or phone lost:** a super administrator creates a link the same way; theirs resets an existing access. Have at least two super administrators with an admin access.
- After 5 failed attempts an account is locked for 15 minutes. There is also a limit of 50 failures per address. Behind a reverse proxy all requests share its address unless `server.forward-headers-strategy=native` is set.

It needs `app.settingsEncryptionKey`. If that key is lost or changed, the admin accesses can no longer be read either. While the Vereinsflieger sign in also depends on it, nobody gets in; then delete the stored API key in the database (`DELETE FROM common_settings WHERE setting_key = 'vf_api_key';`), sign in on the normal login page with your admin password and set up the admin access and the API key again. The name shown in the authenticator app can be changed with `app.totpIssuer` (default `ACL CMT`; accesses set up before keep the name they were added with).

**Kiosk:** members who set a 6-digit PIN under their profile sign in on a shared tablet with e-mail and PIN (tab **Kiosk** on the login page); kiosk sessions only reach maintenance and operations.

**Super administrators** run the platform (menu entry **Plattform**: clubs, super administrators, log, the modules a club uses) and the bug list. They see their role in the account menu and under **Meine Einstellungen**. Every administrator became one with migration `V3.44`. On an empty installation, set `app.bootstrapSuperAdmin=<e-mail>` (e.g. in `application-docker.properties`): the user with this e-mail gets the role at start as long as nobody holds it. Super administrators grant or revoke the role of others on the tab **Super-Admins**. The role is never shown or assignable on the **Users** page and grants nothing within the club.

**Helping a club:** the platform shows no data of the clubs. With **Plattform › Als Verein arbeiten** a super administrator gets the rights of its administrator for up to an hour (`app.jwtImpersonationExpirationMs`). Every access is logged, the administrators of the club read the log under **Einstellungen › Verein › Protokoll**.

**Taking the data along:** administrators of a club download all of its data as a ZIP under **Einstellungen › Verein › Datenexport** (`GET /tenant/current/export`: a JSON file per table, photos, logo; no credentials, no notifications, no bug list). A disabled club cannot export any more, so do it before disabling or deleting it. The file is written to the temporary folder of the API first and deleted after the download; it needs about as much space there as the photos of the club.

**Deleting a club:** only a disabled one, after the admin sign in and with its name typed in (**Plattform › Löschen**). It is deleted by the nightly job (`schedule.club-deletion.cron`, default 04:00, `-` switches it off) once `app.clubDeletionGraceDays` (default 30) are over, until then it can be taken back. All of its data goes, and the accounts that belong to no other club are anonymised. Database dumps (`backups/`) still contain the club, remove them yourself.

**Several clubs** are still locked: once there is a second club, the version before the multi-club work (`pre-tenancy`) can no longer be restored. To try it on a copy of the database, start the API with `APP_SEVERALCLUBS=true` (property `app.severalClubs`), sign in with the admin access and use **Plattform › Verein anlegen**, then **Admin einladen**.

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
# tests against a real PostgreSQL (Testcontainers, e.g. the rollback test); with Podman:
DOCKER_HOST=unix://$XDG_RUNTIME_DIR/podman/podman.sock TESTCONTAINERS_RYUK_DISABLED=true ./mvnw test -Ppostgres
bash schedule-api/scripts/rollback-check.sh   # migrate up and roll back, then start the old version against it (Podman)
                                              # --dump <file>: the same with a dump of production, see Deploying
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
./build-and-run.sh --tag pre-tenancy   # build (first time, from a git worktree) and start another git tag or commit
./build-and-run.sh builds       # list the kept builds
./build-and-run.sh stop | logs | status
```

Every build is kept: images `localhost/schedule-api:<commit>` / `localhost/schedule-ui:<commit>` (suffix `-dirty` for uncommitted changes, plus `:latest`) and the static UI in `builds/<commit>/`. Remove old images with `podman rmi` when no longer needed.

Before a start the script compares the database with the code: a database migrated further than the code is refused (with the command to roll it back), and when the code brings new migrations the database is dumped to `backups/` first.

This needs two files that are not in the repository:

- `.env` in the root directory, at least `CORS_ALLOWEDORIGINS=http://localhost:8081`
- `schedule-api/src/main/resources/application-docker.properties` (profile `docker`: database `db:5432`, JWT secret, CORS, logging; template: `application.properties`)

With Docker instead of Podman: build backend and UI as above, then run `docker compose up -d --build`.

The application uses two database roles: Flyway signs in as the owner `schedule` (`spring.flyway.user`), everything else as `schedule_app` (`spring.datasource.username`), for which PostgreSQL keeps the data of the clubs apart (row level security). The role is created at the start with the password `spring.datasource.password`; by default that is also the password of the owner, a separate one for the owner goes into `spring.flyway.password`. Do not set `spring.datasource.username=schedule`: the owner is a superuser and would see every club, so the application refuses to start.

The database files live in `volumes/postgres`. New Flyway migrations (e.g. `V3.2__maintenance.sql` for the maintenance module) run automatically the next time the API starts.

## Deploying multi-club support

The first deployment of multi-club support changes nearly every table, so rehearse it with the data of production:

1. **Rehearse with a fresh dump** (`pg_dump` in plain format, `.sql` or `.sql.gz`). Put it in the root directory, where git ignores it: it holds personal data. Delete it afterwards.
   ```bash
   SETTINGS_ENCRYPTION_KEY=<app.settingsEncryptionKey of production> \
     bash schedule-api/scripts/rollback-check.sh --dump <dump.sql>
   ```
   In a container of its own, the script migrates the dump up, opens the main pages, compares the number of rows, rolls everything back, compares every row and starts the former version on it. It prints tables and numbers only. The key is optional; with it the stored Vereinsflieger API key is checked too. The running database is never touched.
2. **Check `application-docker.properties`:**
   - `spring.datasource.username` must not be `schedule` (remove the line). `build-and-run.sh` refuses to build otherwise. The second database role `schedule_app` is created by itself (see above).
   - `app.settingsEncryptionKey` is mandatory: API keys and admin accesses are stored encrypted with it. Keep it with the database backups.
   - `app.bootstrapSuperAdmin` is only needed for empty installations. Leave it empty otherwise (`app.bootstrapSuperAdmin=`), as `application.properties` holds an example address.
   - Leave `app.severalClubs` unset until the multi-club work is declared finished.
3. **Deploy** with `./build-and-run.sh`. It dumps the database to `backups/` before migrating.
4. **Afterwards** everybody has to sign in once more. All former administrators are super administrators now. At least two of them should set up their admin access right away (**Meine Einstellungen › Admin-Zugang**).

If something goes wrong, go back as described in the next section.

**Further clubs:** a super administrator creates the club under **Plattform** and invites its first administrator. For them the help has the topic **Erste Schritte für neue Vereine** / **Getting started with a new club** (`/help/settings/getting-started`), which covers everything from the invitation link to the settings of each module.

## Going back to the version before multi-club support (temporary)

While multi-club support is being built (branch `tenancy_phase0` and following), the database can be returned to the state of the git tag `pre-tenancy` (migration `V3.43`), including data created since, as far as the old schema can hold it:

```bash
./build-and-run.sh rollback --tag pre-tenancy    # container stack: stop the API, dump, roll back, start the old version
bash schedule-api/scripts/db-rollback.sh pending           # local database: which migrations a rollback would undo
bash schedule-api/scripts/db-rollback.sh rollback --to 3.43   # dumps to backups/ first, then git checkout pre-tenancy
bash schedule-api/scripts/db-rollback.sh dump | version
```

To try something on a copy of the local database: `bash schedule-api/scripts/db-rollback.sh create --from schedule --db schedule_copy`, then start the backend with `SCHEDULE_DB_NAME=schedule_copy ./mvnw spring-boot:run`.
