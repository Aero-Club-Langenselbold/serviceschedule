# ACL CMT

The ACL Club Management Tool for gliding clubs. This file covers how to start, set up and deploy it. How to use it is explained in the application itself: the **?** in the header or `/help`. Notes for developers (code structure, conventions, tests) are in [CLAUDE.md](CLAUDE.md).

| Part | Stack | Directory |
| --- | --- | --- |
| Backend | Spring Boot 4.2, Java 25, PostgreSQL 17, Flyway | [schedule-api/](schedule-api/) |
| Frontend | Nuxt 4 (SPA), Nuxt UI 4, Pinia, i18n (de/en) | [schedule-ui/](schedule-ui/) |

Repository, jar, images and database keep their former technical name (`serviceschedule`, `schedule-api` …).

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

## Configuration

Local defaults are in `schedule-api/src/main/resources/application.properties`, the container stack reads `application-docker.properties` (see [Run the whole stack](#run-the-whole-stack-containers)). The settings an installation usually needs to look at:

| Property | Default | Purpose |
| --- | --- | --- |
| `app.jwtSecret` | example value | Signs the sessions. Set your own secret in production. |
| `app.settingsEncryptionKey` | none | Encrypts stored API keys and admin accesses (Base64, 32 bytes: `openssl rand -base64 32`). Neither can be set up without it. Keep it with the database backups: if it is lost or changed, they can no longer be read. |
| `app.bootstrapSuperAdmin` | example address | E-mail address of the user who becomes super administrator at start while nobody holds the role. Leave it empty otherwise. |
| `cors.allowed-origins` | `localhost:3000`, `localhost:8081` | Addresses the UI is served from (`CORS_ALLOWEDORIGINS` in the container stack). |
| `schedule.calendar.timezone` | `Europe/Berlin` | Time zone of the clubs. |
| `app.totpIssuer` | `ACL CMT` | Name shown in authenticator apps. Existing entries keep the old one. |
| `app.jwtExpirationMs` | 24 hours | Length of a session. |
| `app.jwtKioskExpirationMs` | 8 hours | Length of a kiosk session. |
| `app.jwtImpersonationExpirationMs` | 1 hour | Length of a session in which a super administrator works as a club. |
| `app.flightPreparationDirectory` | `data/flight-preparation` | Where the thermal maps of the module **Flight preparation** are kept. They take up to 5 GB, are only made while at least 2 GB of the disk are free, and need no backup: without them the application makes them anew. |
| `app.clubDeletionGraceDays` | 30 | Days between planning the deletion of a club and deleting it. |
| `server.forward-headers-strategy` | not set | Set it to `native` behind a reverse proxy, otherwise all requests share the address of the proxy and with it the limit of 50 failed sign ins per address. |

Scheduled jobs (Spring cron expressions, `-` switches a job off):

| Property | Default | Job |
| --- | --- | --- |
| `schedule.flight-ops-day-end.cron` | 00:05 | Ends flight operations left running on an earlier day |
| `schedule.user-cleanup.cron` | 03:30 | Deletes users who are no longer in the member list |
| `schedule.event-deletion.cron` | 03:45 | Deletes events after the retention period and sends the reminders |
| `schedule.club-deletion.cron` | 04:00 | Deletes clubs whose grace period is over |
| `schedule.aviation-import.cron` | 04:20 | Loads the airspaces, airfields and reporting points of openAIP for clubs with the module **Flight preparation** and an API key |
| `schedule.thermal-ingest.cron` | every 10 minutes | Looks for new runs of the weather models of the DWD and makes the thermal maps, for clubs with the module **Flight preparation** (about 3 GB of downloads a day, once for all clubs) |
| `schedule.event-polls.cron` | every 5 seconds | Closes polls whose time is up |

**Outgoing connections:** the module **Flight preparation** needs outgoing HTTPS from the API to the addresses in **Settings › Flight preparation** (by default `api.core.openaip.net`, `api.open-meteo.com`, `aviationweather.gov` and `opendata.dwd.de`; internal addresses are refused, a proxy is not supported). The browsers of the members load the maps themselves (by default `tiles.openfreemap.org` and `tiles.mapterhorn.com`); a `Content-Security-Policy` in front of the UI has to allow them.

The UI takes the address of the API from `API_URL` in `schedule-ui/.env` (development) or `schedule-ui/.env.production`, at build time. The links to the legal notice, privacy policy and contact in the footer are in [schedule-ui/legal-links.ts](schedule-ui/legal-links.ts); whoever runs the application for somebody else changes them there and builds the UI anew.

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

The database files live in `volumes/postgres`, the thermal maps in `volumes/flight-preparation`. The API runs as user 1001 in its container and has to be able to write there; `build-and-run.sh` creates the directory that way, with Docker do it once yourself (`mkdir -p volumes/flight-preparation && chmod 777 volumes/flight-preparation`). New Flyway migrations run automatically the next time the API starts.

## Setting up an empty installation

There is nobody yet who could add members or grant rights, so the first administrator is prepared in the database (`docker compose exec db psql -U schedule`, or `podman compose`):

1. Create a participant with a registration key, e.g.
   ```sql
   SET app.tenant_id = '7e0a0000-0000-4000-8000-000000000001';  -- the club the rows belong to
   INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth, registration_key)
   VALUES (gen_random_uuid()::text, 0, 'Ada', 'Admin', 'admin@example.org', '1980-01-01', 'first-key');
   ```
2. Choose **Register** on the login page and register with this e-mail address and the key `first-key`.
3. Make the user an administrator:
   ```sql
   SET app.tenant_id = '7e0a0000-0000-4000-8000-000000000001';
   INSERT INTO tenant_membership_role (membership_id, role)
   SELECT m.id, 'ROLE_ADMIN' FROM tenant_membership m JOIN auth_user u ON u.id = m.user_id
   WHERE u.username = 'admin@example.org';
   ```
4. Set `app.bootstrapSuperAdmin=admin@example.org` and restart the API. The user becomes super administrator, who manages the clubs under **Platform**. Empty the setting afterwards.
5. Set `app.settingsEncryptionKey`, sign in and set up **Admin access** under **My settings**. It works independently of Vereinsflieger, so do it before switching the sign in. Have at least two super administrators with an admin access: only they can reset a lost one.

Everything else happens in the application. The help topic **Getting started with a new club** (`/help/settings/getting-started`) leads through it, from the sign in through Vereinsflieger to the first import of members.

## Deploying a new version

1. **Check `application-docker.properties`:**
   - `spring.datasource.username` must not be `schedule` (remove the line). `build-and-run.sh` refuses to build otherwise. The second database role `schedule_app` is created by itself (see above).
   - `app.settingsEncryptionKey` is mandatory: API keys and admin accesses are stored encrypted with it. Keep it with the database backups.
   - `app.bootstrapSuperAdmin` is only needed for empty installations. Leave it empty otherwise (`app.bootstrapSuperAdmin=`), as `application.properties` holds an example address.
   - `app.severalClubs` no longer exists, remove the line.
2. **Deploy** with `./build-and-run.sh`. It dumps the database to `backups/` before migrating.

**WhatsApp:** a club can send its notifications through a gateway with the API of [wwebjs-api](https://github.com/avoylenko/wwebjs-api) (**Settings › Club › WhatsApp**). The API sends the messages, so the messaging URL has to be reachable from its container: `127.0.0.1` there is the container itself. Use the name of the gateway's container in the same network or `host.containers.internal` (Podman) for a gateway on the host. The gateway must not be reachable from the internet without need. Failures are logged by the API (`WhatsAppNotifier`).

**Databases from before multi-club support** (older than `V4.10`) with a stored Vereinsflieger API key need a step in between: the version of commit `a211db4` converts the key at its start, later ones only read the new format. Without it migration `V4.11` stops with a message and changes nothing. Start that version once (`./build-and-run.sh --tag a211db4`, or `git checkout a211db4` and `./mvnw spring-boot:run` for the local database), then the current one. Or delete the key (`DELETE FROM common_settings WHERE setting_key = 'vf_api_key';`) and enter it again in the settings.

## Reverse proxy

**Uploads:** the API accepts requests up to 51 MB (`spring.servlet.multipart.*`). The proxy has to let them through, e.g. `client_max_body_size 51m;` for nginx (its default is 1 MB), otherwise uploads end with `413`.

**Client addresses:** see `server.forward-headers-strategy` under [Configuration](#configuration).

### Live channel through a reverse proxy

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

Dumps hold personal data, also of clubs and events deleted since: never pass them on and remove old ones.

## Nobody can sign in any more

This happens when `app.settingsEncryptionKey` is lost or changed while the members sign in through Vereinsflieger: neither the stored API key nor the admin accesses can be read. Restore the former key if you can. Otherwise:

1. Delete the stored API key in the database, for one club or, as here, for all of them:
   ```sql
   DELETE FROM common_settings WHERE setting_key = 'vf_api_key';
   ```
2. Sign in on the normal login page with the password of your admin access.
3. Set up the admin access and the API key again.
