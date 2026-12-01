# CLAUDE.md

Notes for working on this repo.

## What this is

Member area of a gliding club (Aero-Club Langenselbold): service schedules (participants, services, plans, availabilities, PDF/CSV export), bug & feature requests with comments, an alarm system event log, user/permission administration and the **maintenance module** (aircraft, kanban tasks, task templates, defects/findings – the functionality of [vereins-wartung](https://github.com/Double-N-Studio/vereins-wartung), rebuilt on this stack).

- `schedule-api/` – Spring Boot 3.5 backend (Java 25, Maven, PostgreSQL, Flyway, JPA/Hibernate, Spring Security with JWT), REST under context path `/api/v1`
- `schedule-ui/` – Nuxt 4 SPA (`ssr: false`) with Nuxt UI 4, Pinia, `@nuxtjs/i18n` (de/en), Tailwind 4; deployed as static files (`nuxt generate`) behind nginx
- Root: `docker-compose.yml` (db + api + nginx), `build-and-run.sh` (Podman), `docker-compose-local-db.yml` (only a local Postgres)

## Commands

```bash
# local database only (user/db "schedule", password "password", port 5432)
docker compose -f docker-compose-local-db.yml up -d

cd schedule-api
./mvnw spring-boot:run          # http://localhost:8080/api/v1, Swagger UI under /api/v1/swagger-ui/index.html
./mvnw test                     # H2 in memory, ~320 tests (unit + @SpringBootTest integration)
./mvnw -Dtest=MaintenanceIntegrationTest test

cd schedule-ui
pnpm install
pnpm dev                        # http://localhost:3000, API from API_URL in .env
pnpm test                       # vitest (unit/component tests, API mocked in tests/setup.ts)
pnpm test:e2e                   # playwright against a production build, API mocked in e2e/support/mock-api.ts
pnpm exec nuxt generate         # static build to .output/public

./build-and-run.sh              # whole stack in Podman (see --help); UI http://localhost:8081, API http://localhost:8080
```

Run the backend tests when `schedule-api` changed and `pnpm test` when `schedule-ui` changed. The first vitest run after a cold start is occasionally flaky (workers time out, `localStorage` undefined) – rerun before investigating.

## Backend conventions

- Package per module under `de.ct.manager.schedule` (`participant`, `service`, `plan`, `request`, `alarm`, `user`, `maintenance` …): entity, repository, service, controller, DTOs.
- Entities extend `util.AbstractPersistentEntity` (`id` = UUID string, `@Version version` for optimistic locking). `OptimisticLockingFailureException` becomes `409` in `GlobalExceptionHandler`.
- **Schema changes only through Flyway** (`src/main/resources/db/migration/V<major>.<minor>__name.sql`, never edit an applied migration). Write SQL that runs on PostgreSQL *and* H2: the tests run Flyway on H2 first and then let Hibernate recreate the schema from the entities (`ddl-auto=create-drop`). So entity mappings must match the SQL (column names, lengths, `@OnDelete` for `ON DELETE CASCADE/SET NULL`), otherwise production and tests diverge.
- Clean structures: foreign keys with explicit `ON DELETE` behaviour, check constraints for enums stored as strings, unique constraints, indexes on foreign keys used for lookups.
- Errors: throw `ResponseStatusException` (→ `{ error }` with the status) or `AccessDeniedException` (→ 403). Validation via `jakarta.validation` on request records (→ 400).
- Integration tests extend `util.AbstractIntegrationTest` (real HTTP via `TestRestTemplate`, JWT for `test@test.com` = `ROLE_USER` or `admin@test.de` = `ROLE_ADMIN`, users from `scripts/test-users.sql`). Clean up your tables with `@Sql(..., AFTER_TEST_METHOD)`; with method level `@Sql` add `@SqlMergeMode(MERGE)` so the class level cleanup is not replaced. Delete rows referencing `auth_user` before the class teardown deletes the users.

## Roles and rights

- Only two roles (`UserRole`, table `auth_role`, check constraint): `ROLE_USER` and `ROLE_ADMIN`. Everything a member may administer is a right. `V3.7__roles_admin_and_user_only.sql` turned the former module roles (`ROLE_SCHEDULE_ADMIN`, `ROLE_ALARM_ADMIN`, `ROLE_MAINTENANCE_ADMIN`) into the matching rights. Administrators assign `ROLE_ADMIN` on the users page (`GET /user/roles` = `UserRole.assignable()`, `PUT /user/{id}/roles`); `ROLE_USER` stays as it is (a user left without roles gets it); administrators cannot revoke their own `ROLE_ADMIN` (`400`); unknown role names are `400`. Authorities are read from the database on every request, so changes apply at once.
- Rights (`UserPermission`, table `auth_user_permissions`, check constraint) are granted by administrators at runtime on the users page: `PERMISSION_SCHEDULE_MANAGE`, `PERMISSION_ALARM_MANAGE`, `PERMISSION_MAINTENANCE_MANAGE`, `PERMISSION_OPERATIONS_MANAGE` ("Betriebsadmin").
- `WebSecurityConfig#roleHierarchy`: `ROLE_ADMIN > PERMISSION_*`. Controllers check rights, e.g. `@PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")` admits administrators and holders of the right; pages for every member use `hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')`. Checks inside services use the hierarchy too (`MaintenanceAccess#canManage`, `#canManageOperations`, `#holds`), never compare role names directly. The alarm passphrase filter grants `PERMISSION_ALARM_MANAGE`.
- Frontend mirrors this in `stores/user.ts` (`isAdmin`, `canManageSchedule`, `canManageAlarm`, `canManageMaintenance`, `canManageOperations`, `canManageChecklists`) and in route middlewares (`middleware/*-admin.ts`). A new right also needs: i18n names under `users.permissionNames`.
- The frontend only hides controls; the backend enforces every rule.

## Plan generation and requests

- After `POST /plan/generate/{id}` the plan list fetches `GET /plan/unfilled/{id}` (services of the plan with fewer people than `mandatoryAssignees`, by day) and shows them in `components/plan-unfilled-dialog.vue`.
- `POST /request/{id}/comments` takes an optional `status` (`CLOSED`/`REJECTED`): administrators close or reject an entry with the comment (split button in `components/request-comments.vue`), anybody else gets `403`.

## My services

`GET /plan/mine` (`?past=true` includes past services) and `/plan/mine/ics` list the plan entries of the signed in user: user ↔ participant by e-mail, only published plans, with the colleagues of the same service and time. Page `pages/plan/mine.vue`. Plan times are local wall clock times (`LocalDateTime`); the ICS export converts them to UTC with `schedule.calendar.timezone` (default `Europe/Berlin`).

## Maintenance module

Backend `schedule-api/.../maintenance/`, migrations `V3.2__maintenance.sql`, `V3.4__maintenance_workshop_schedule_inventory.sql`, `V3.5__maintenance_task_workshop_slot.sql`, `V3.6__defect_book_and_notifications.sql` and `V3.14__maintenance_logbook.sql`, frontend `pages/maintenance/`, `components/maintenance/`, `composables/useMaintenance.ts`, `types/maintenance.ts`. API under `/api/v1/maintenance`.

Tables: `maintenance_aircraft` → `maintenance_task` (+ `_checklist_item`, `_note`, `_history`), `maintenance_defect` (+ `_assignee`, `_event`) and `maintenance_workshop_slot`; `maintenance_template` (+ `_aircraft_type`, `_checklist_item`); `maintenance_inventory_item` (+ `_aircraft_type`) → `maintenance_inventory_history`. Deleting an aircraft cascades to its tasks, defects and workshop periods; deleting a template, defect or workshop period only unlinks tasks; deleting a user keeps the records (`SET NULL`).

Rules (enforced in `MaintenanceTaskService` / `MaintenanceDefectService`):

- Every signed in user (menu entry "Wartung"): sees all aircraft, works on tasks (start, back to open, report done, reopen), ticks checklist steps, adds notes, reports and works on defects (see defect book).
- Maintenance administrators: aircraft and templates (CRUD), create/edit/delete tasks, "Aus Vorlagen anlegen" (dialog `components/maintenance/template-import.vue`: the admin picks templates, nothing preselected; `POST /aircraft/{id}/import-templates` with `{ workshopId, templateIds }` creates a task per chosen template on that board, skips templates already on it, `400` for templates not applying to the aircraft type; templates with no aircraft types apply to all), sign off and withdraw sign-off, delete any note, assign/sign off/edit/delete any defect.
- Status: `OPEN → IN_PROGRESS → DONE`. The checklist drives it: the first tick starts the task, the last tick finishes it, unticking a done task reopens it. The other way round, finishing a task (button or drag to `DONE`) and signing it off tick all remaining steps (`completeChecklist`); reopening leaves them ticked. Signed off tasks are locked (`409`) for everything except withdrawing the sign-off and deleting.
- Cards are moved between the board columns by drag and drop (native HTML5 DnD, `PUT /maintenance/tasks/{id}/status`). Jumps over a column are logged as the single steps (OPEN → DONE = `STARTED` + `FINISHED`).
- History is append-only and stores an action enum (`TaskHistoryAction`); the UI translates it (`maintenance.task.actions.*`).
- Editing a task's checklist keeps ticked steps whose text is unchanged; items are updated in place by position (unique `(task_id, position)`).
- Notes: authors delete their own, maintenance administrators all. Responses carry `deletable`/`editable` so the UI does not duplicate those rules.
- A task resolves at most one defect of the same aircraft, a defect is linked to at most one task.
- People are returned as `{ id, name }`, name = participant full name if one exists for the username, else the username.

Workshop schedule (`/maintenance/workshop`, page `pages/maintenance/schedule.vue`, Gantt chart):

- Every period is a **workshop visit with its own board**: `maintenance_task.workshop_slot_id` (nullable, same aircraft, `400` otherwise). `GET /aircraft/{id}/tasks?workshopId=` returns the board of a visit, without the parameter the board "Ohne Werkstattzeitraum" (tasks outside the workshop, e.g. defect fixes). The board page picks the visit via `?visit=<slotId|none>`, default: the visit running today or else the next one, else the board without period – finished visits open only when chosen (own group "Abgeschlossene Aufenthalte" in the select). The overview cards (`pages/maintenance/index.vue`) link every running/upcoming visit with its progress; finished ones appear after "… abgeschlossene Aufenthalte anzeigen". A visit with tasks cannot move to another aircraft (`409`).
- Maintenance administrators plan periods (`maintenance_workshop_slot`, dates inclusive) – an aircraft any number of times, periods of different aircraft may overlap, periods of the same aircraft must not (`409`). Everybody sees the chart.
- A click on a bar opens a dropdown below it (`components/maintenance/workshop-slot-panel.vue` in a `UPopover`): period, progress and a link to the board of that visit (`/maintenance/{aircraftId}?visit={slotId}`); maintenance administrators change dates/note or delete there. The modal `workshop-slot-form.vue` is only used for new periods and the edit button in the list.
- `WorkshopSlotResponse` carries the progress of its board: `taskCount`/`doneCount`/`signedCount` and `stepCount`/`stepDoneCount` (checklist steps; a task without checklist counts as one step, done when the task is `DONE`). Every bar shows its own progress; the row header and the overview card show `AircraftResponse.workshop` (the period running today or else the next one). `AircraftResponse.unscheduledTaskCount` counts the tasks without period.

Defect book (`/maintenance/defects`, page `pages/maintenance/defects.vue`, components `defect-detail.vue`/`defect-form.vue`, menu entry "Mängelbuch"):

- A defect belongs to an aircraft or other equipment (a winch is just a `maintenance_aircraft` with type "Winde"), never to a workshop visit. The board page only links to the book (`?aircraft=<id>`); "Aufgabe erstellen" in the detail opens the task form on the board via `?newTaskFor=<defectId>`.
- `GET /maintenance/defects` (optional `?aircraftId=`) lists all; the page filters client side by aircraft, status (Offen = `OPEN`/`IN_PROGRESS`, Abnahme offen = `DONE`/`REJECTED` not signed, Abgenommen, Alle) and "nur mir zugewiesene". Filters and the open defect live in the URL (`?aircraft=&status=&mine=1&defect=`).
- Everybody works on every defect: `PUT /defects/{id}/status` with `OPEN`/`IN_PROGRESS`/`DONE`. Only maintenance admins reject (`REJECTED`, needs a `comment`, else `400`) and take a rejection back (`403` for others). Everybody comments (`POST/DELETE /defects/{id}/comments`, authors and maintenance admins delete). Reporters, assignees and maintenance admins edit title/description/priority; only maintenance admins change assignees (`assigneeIds` in the request, `null` = unchanged) and list `GET /defects/assignable-users`. Reporters delete until sign-off, maintenance admins always.
- Only maintenance admins sign off (`POST /defects/{id}/sign`, only `DONE`/`REJECTED`, else `409`) and withdraw (`DELETE`). Signed off defects are locked (`409`) for everything except withdrawing and deleting.
- Activity log `maintenance_defect_event` (append-only, action enum `DefectEventAction`, translated as `maintenance.defect.actions.*`; only `COMMENTED` entries can be deleted). Write endpoints answer with `DefectDetail` `{ defect, events }`.
- `openDefectCount` counts `OPEN` + `IN_PROGRESS`.

Notifications (package `notification`, table `user_notification`, `components/notification-bell.vue` next to the account menu): assigning a defect notifies the assignee (not oneself); taking the assignment back removes the unread notification; deleting the defect removes them all. `GET /notifications` (latest 30 + `unreadCount`), `PUT /notifications/{id}/read` (own only, else `404`), `PUT /notifications/read-all`. The bell refreshes on open, on route change and every minute; a click marks read and opens `/maintenance/defects?defect=<id>`.

Inventory (`/maintenance/inventory`, page `pages/maintenance/inventory.vue`), modelled on the "Inventur" of vereins-wartung:

- Items are consumables or spare parts (spare parts list the aircraft types they fit, none = all), counted as `COUNT` (units, optional unit and minimum stock) or `LEVEL` (0 = empty, 1 = low, 2 = enough). The stock status `OK`/`LOW`/`EMPTY` is derived (`MaintenanceInventoryItem#getStatus`).
- Every signed in user counts (`PUT /maintenance/inventory/{id}/quantity`); maintenance administrators create, edit (incl. comment) and delete items. History is kept per item; counts of the same user within 15 minutes are merged into one entry, so a stepper does not flood it.

Winch book ("Windenbuch", menu "Betrieb", package `winch`, API under `/maintenance/winch` so kiosk sessions reach it, migration `V3.11__winch_book.sql`, pages `pages/maintenance/winch/` (today, `history`, `days/[date]`, `settings`), components `components/maintenance/winch-*.vue`, `types/winch.ts`, `composables/useWinch.ts`):

- One global book for the club's winch, independent of `maintenance_aircraft` and the defect book. Maintenance administrators maintain the ropes (`winch_rope`, default "Seil 1"/"Seil 2") and incident types (`winch_incident_type`, defaults Seilriss, Sollbruchstellenriss, Vorseilriss, Schlaufe, Sonstiges) under `/settings/{ropes|incident-types}` (create, rename/(de)activate, `order`). Names are unique ignoring case (`409`). `DELETE` deletes unused options and only deactivates used ones; inactive ones stay in the entries but can no longer be chosen (`400`).
- `winch_day` is the page of one day (unique date, general remark), created with its first entry and removed once nothing is left on it. Everybody who writes into the page of today becomes a winch driver of the day (`winch_day_driver`, excluded from optimistic locking).
- Every member (also kiosk) writes into today only: incidents (`POST /incidents`, any number, driver = caller, optional comment), photos per rope (`POST /ropes/{id}/photos` multipart `file`, JPEG/PNG/WebP/GIF up to 10 MB, `413` above; stored as `bytea` in `winch_photo_content`; the UI scales them to 1600 px JPEG first and loads them as blob with the token), remarks of the day and per rope (`PUT /days/{date}/remark`, `/days/{date}/ropes/{id}/remark`, `{ text, version }`; a remark changed by somebody else since loading answers `409`, blank removes it). Members delete their own incidents/photos of today.
- Launch counter (`V3.15__winch_launch_count.sql`): `winch_launch_count` (one row per day and rope, `launches > 0`, kept apart from `winch_rope_day` so counting does not bump the remark version) and `winch_rope.launch_offset`. The total is derived: offset + launches of all days (`OptionResponse.launchTotal`, `RopeEntries.launchTotal`). Maintenance administrators set the total on the settings page ("Starts gesamt", e.g. 0 after the rope was replaced): `PUT /settings/ropes/{id}/launch-total` `{ launchTotal }` (0–999999) stores offset = total − launches of all days, so the offset is negative after a reset and the day counts stay in the book (correcting a day before a reset still moves the total by the difference); `DaySummary.launchCount` sums a day. `POST /ropes/{id}/launches` counts one more today (row locked `PESSIMISTIC_WRITE`, so taps on several devices add up; the first count of a rope racing with another answers `409`); `PUT /days/{date}/ropes/{id}/launches` `{ launches }` (0–9999, last write wins, 0 removes) follows the remark rules (today everybody, earlier days maintenance administrators). Counting makes the caller a winch driver of today. Inactive ropes can not be counted anew, only an existing count corrected.
- Link to the defect book (`V3.13__winch_defect_aircraft.sql`, single row `winch_book_setting` id `winch-book`, created on first save if missing, `SET NULL` when the equipment is deleted): maintenance administrators choose the equipment that is the winch on the settings page (`PUT /settings/defect-aircraft` `{ aircraftId | null }`, unknown id `400`); `GET /settings` returns it as `defectAircraft` `{ id, label }`. With a link the page of today shows "Mangel melden" (the defect book's `defect-form.vue`, preset to the winch), a button to `/maintenance/defects?aircraft=<id>` with the open count, a button to the logbook of the winch (`/maintenance/logbook?aircraft=<id>`) and a compact list of the open defects (first 5); without a link all of it is hidden.
- Earlier days: everybody reads them (`GET /days/{date}`, only the ropes with entries), maintenance administrators correct remarks and delete incidents/photos, nobody adds incidents or photos. `GET /days?year=` (default current year, paged, newest first) lists `DaySummary` (drivers, counts per type, photos, remarks), `GET /years` the years with entries.

Logbook ("Logbuch", menu "Wartung" and kiosk tile, package `logbook`, API under `/maintenance/logbook` so kiosk sessions reach it, migration `V3.14__maintenance_logbook.sql`, page `pages/maintenance/logbook.vue`, components `components/maintenance/logbook-form.vue`/`logbook-entry-detail.vue`, `composables/useLogbook.ts`):

- One logbook per aircraft/equipment (`maintenance_logbook_entry`, `ON DELETE CASCADE` with the aircraft): date (today or earlier, future `400`, "today" in `schedule.calendar.timezone`), kind `REPAIR`/`MAINTENANCE`, summary (≤ 200), details, performers (`_performer`, at least one, preset in the UI with the signed in user; `GET /maintenance/logbook/people` lists every user that is not deleted, for everybody; deleted users stay but cannot be added anew), photos (`_photo` + `_photo_content`, same rules as the winch book via `util.PhotoUpload`, uploaded by the form right after saving).
- Rights: everybody (also kiosk) reads and writes entries. The creator, every performer and maintenance administrators edit and delete an entry and its photos (`403` otherwise; responses carry `editable`/`deletable`). Updates send the loaded `version`, a stale one is `409`.
- Defects n:m (`_defect`): only defects of the same aircraft (`400`), signed off ones too (the link belongs to the entry, the defect stays locked). Linking/unlinking/deleting the entry writes `LOGBOOK_LINKED`/`LOGBOOK_UNLINKED` into the defect's activity log; `markDefectsDone` reports the linked `OPEN`/`IN_PROGRESS` defects as `DONE` (as every member may). `GET /maintenance/logbook?defectId=` lists the entries of a defect (shown in `defect-detail.vue`, "Im Logbuch dokumentieren" opens `/maintenance/logbook?new=1&aircraft=&defect=`). Deleting a defect only removes the link; `LogbookEntryRepository#deleteDefectLinks`/`#deleteByAircraftId` do explicitly what the database cascades, because the Hibernate test schema has no cascade on the inverse FK.
- Material (`_material`, 1:n): lines reference inventory items (spare parts must fit the aircraft type, `400`; every item once). `COUNT` items need a quantity and are booked out of the stock (`MaintenanceInventoryService#bookForLogbook`, never below 0, history `LOGBOOK_CONSUMED`/`LOGBOOK_RETURNED`); editing books the difference, removing a line or deleting the entry books it back. `LEVEL` items are only noted. Name/unit are kept, so a line survives deleting its item (`item_id SET NULL`); requests keep existing lines by `id` and add new ones by `itemId`.
- List `GET /maintenance/logbook` (paged, latest date first, filters `aircraftId`, `kind`, `from`, `to`, `defectId`); the page keeps `?aircraft=&kind=&page=&entry=` in the URL. The board links to `?aircraft=<id>`.
- Possible follow-up (not built): link entries to kanban tasks/workshop visits, or suggest an entry when a task is finished.

Not ported from vereins-wartung (possible follow-ups): seasons/archive, leads per workshop day, documents and file/photo uploads, deadlines and the Vereinsflieger sync, the order list of the inventory, FAQ, offline sync.

## Statistics

Backend package `statistics` (`StatisticsController`, API under `/api/v1/statistics`, read only, no migration), page `pages/statistics/index.vue` (middleware `statistics`, icon entry "Statistik" in the header), components `components/statistics/*` (one `*-section.vue` per evaluation, `chart.vue` wraps Chart.js via `vue-chartjs`, `heatmap.vue`, `tile.vue`, `card.vue`), `composables/useStatistics.ts`, `types/statistics.ts`.

- Not reachable in kiosk sessions (URL rule in `WebSecurityConfig` + `kiosk.global.ts`). Visible for administrators of any area (`stores/user.ts` `canSeeStatistics`); each endpoint checks its right: `winch`, `checklists` → `PERMISSION_OPERATIONS_MANAGE`; `maintenance` → `PERMISSION_MAINTENANCE_MANAGE`; `defects`, `inventory` → maintenance **or** operations; `alarm` → `PERMISSION_ALARM_MANAGE`; `schedule` → `PERMISSION_SCHEDULE_MANAGE`. The page shows one tab per allowed area (Betrieb = winch + checklists, Wartung, Mängel & Inventar, Alarmanlage, Dienstpläne).
- Period `?from=&to=` (ISO dates, inclusive, `StatisticsPeriod`, days in `schedule.calendar.timezone`); a missing bound is the start/end of the other one's year, none = current year; `from > to` or more than 10 years → `400`. Monthly rows cover every month of the period. The page keeps `?tab=&from=&to=` in the URL (presets this year / last year / last 12 months / custom).
- Evaluations are computed in Java from the rows of the period (club sized data). Notes: winch launches are counted per day and rope, so a driver gets all launches of the days they drove (`WinchDriverRow`), incidents are broken down by type id and filtered client side; checklists "worked off" = `SUBMITTED`/`APPROVED`; task lead time = first `STARTED` history entry (else creation) → `doneAt`; actual workshop stay = first task started → last task done (null while a task is open); defects "resolved" = `DONE` with `doneAt` in the period (resolution time from `reportedAt`), open defects and inventory shortages are the current state; inventory consumption comes from the differences between successive history entries (they store the stock after the action, `LOGBOOK_RETURNED` reduces consumption); alarm armings/disarmings/alarms/zones count *changes* of the device state (rows without key, raw data and internal time; the state before the period counts as previous), keys are shown anonymised like the alarm list; schedule rows list every active participant (also with 0), removed participants by kept name, `publishedOnly` (default true).
- Chart colours: tokens `--chart-1` … `--chart-8` in `assets/css/main.css` (validated categorical order), assigned per entity (incident type, service) so filtering does not repaint. Every chart has a table with the same numbers next to it. In vitest `vue-chartjs` is mocked in `tests/setup.ts` (renders `data-chart-data` JSON); Playwright renders the real canvas.
- Tests: `StatisticsIntegrationTest` (data in `scripts/test-statistics.sql`, year 2025), `StatisticsPeriodUnitTest`, `tests/pages/statistics.spec.ts`, `e2e/statistics.spec.ts`.

## Operations checklists

Backend package `operations` (`OperationsChecklistService`, API under `/api/v1/operations`), migrations `V3.8__operations_checklists.sql` and `V3.10__operations_checklist_template_link.sql`, frontend `pages/operations/`, `components/operations/`, `composables/useOperations.ts`, `types/operations.ts`, menu "Betrieb".

- Every aircraft/equipment (`maintenance_aircraft`) has at most one template per kind (`START` = Betriebsbeginn, `END` = Betriebsende): `operations_checklist_template` (+ `_item`, element collection). Maintenance and operations administrators create/replace (`PUT /aircraft/{id}/templates/{kind}`, blank lines dropped, at least one item) and delete them.
- `operations_checklist` is the checklist of one day, unique `(aircraft_id, kind, checklist_date)`; "today" is `LocalDate.now(schedule.calendar.timezone)`. `POST /aircraft/{id}/checklists/{kind}/today` starts it (copies the template items, `409` if it exists, `404` without template); the starter is `created_by` (initial recorder, never changed). `GET …/today` returns `{ templateItems, checklist }` and is the target of the QR code (`/operations/checklist/{aircraftId}/{start|end}`, print view `/operations/print/{aircraftId}/{kind}` with `layout: false`, library `qrcode`).
- A checklist remembers its template (`template_id`, `V3.10__operations_checklist_template_link.sql`, `SET NULL`). If the template is deleted and created anew, today's checklist still `IN_PROGRESS` is outdated (`OperationsChecklistService#isOutdated`): opening it (`GET …/today`) or starting (`POST …/today`) discards it, the overview shows it as not started; until then it stays in the archive. Submitted/approved checklists, a changed template (`PUT`) or a template only deleted keep it.
- Everybody checks items (`PUT /checklists/{id}/items/{itemId}` with `result` `OK`/`NOT_OK`/`null` and `comment`; checker recorded) and reports defects from an item (`POST …/items/{itemId}/defect`, uses `MaintenanceDefectService#report`, item becomes `NOT_OK` and stays so). Only today's `IN_PROGRESS` checklist is editable (`409`).
- `POST /checklists/{id}/submit` (all items checked, else `409`) sets `SUBMITTED` and notifies users holding `PERMISSION_OPERATIONS_MANAGE` explicitly (not administrators, not the submitter; `NotificationType.CHECKLIST_SUBMITTED`). Operations admins `approve` (`SUBMITTED → APPROVED`, marks the others' notifications read) and `reopen` today's checklist (deletes unread notifications).
- Archive `GET /operations/checklists` (operations admins, paged, filters `aircraftId`, `kind`, `status`, `from`, `to`, `search`). Members read checklists of today only (`403` otherwise). Responses carry `editable`/`submittable`/`approvable`/`reopenable`.

## Users, participants and deletion

Migration `V3.12__user_deletion.sql`. A user is linked to a participant by e-mail (compared ignoring case in `UserService#linkedParticipant` and at the VF sign in; name resolution elsewhere matches exactly).

- VF sign in (`VFConnector#signIn`) refuses members without participant with `403` (no account is created); administrators get in anyway. INACTIVE participants count as linked. The login page shows `error.noParticipant`.
- Users are **never removed from `auth_user`**: deleting anonymises the row (`UserService#anonymize`: username `<id without dashes>@deleted.invalid`, random password, PIN/roles/rights/notifications removed, `deleted_at` set) and keeps `display_name`, the last known participant name. Everything referencing the user keeps the reference. Deleted users are excluded from the users page, `findUser`, assignable users; they may stay assigned to a defect but cannot be assigned anew.
- `DELETE /user/{id}` (administrators; not oneself, not other administrators → `400`; users with participant may be deleted). `UserCleanupJob` (`schedule.user-cleanup.cron`, default 03:30 in `schedule.calendar.timezone`, `-` disables) deletes every non-admin user without participant and refreshes `display_name` of the others.
- Names: participant name, else `User#fallbackName()` (`display_name`, else username; `null` for a deleted user without name). `Person.name` can therefore be `null`; the UI shows `common.unknownUser` (or the module's `unknownUser`).
- Deleting a participant (`ParticipantService#deleteParticipant`) keeps plan entries and requests: `participant_id`/`author` become `null`, `plan_entry.participant_name`/`request.author_name` keep the name (FKs `ON DELETE SET NULL`); availabilities are deleted. The plan editor shows such entries with the sentinel id `removed:<entryId>` and saves them back unchanged; statistics skip them, PDF/CSV print the name or "Unbekannter Benutzer".

## Personal settings

`pages/profile.vue`, opened from the username in the account menu. `GET /user/me/settings`, `PUT /user/me/kiosk-pin` (`{ pin }`, exactly 6 digits, else `400`), `DELETE /user/me/kiosk-pin`. The PIN is BCrypt hashed (`auth_user.kiosk_pin`, `V3.9__kiosk_pin.sql`, `@NotAudited`) and never returned, only `kioskPinSet`; `UserService#matchesKioskPin` checks it.

## Kiosk mode

Members sign in on a shared tablet with e-mail address and PIN (`POST /auth/kiosk/signin` `{ username, pin }`, `KioskAuthService`). The PIN is checked locally, so it works with and without `vfLoginFeature`; no password, security answer or 2FA code. Unknown user, no PIN set and wrong PIN all answer `401`; after 5 failures an account is locked out of the kiosk sign in for 15 minutes (`429`, in memory).

- The token carries the claim `kiosk` and expires after `app.jwtKioskExpirationMs` (default 8 h). `AuthTokenFilter` turns such a session into `UserDetailsImpl.kiosk(...)`: authorities `ROLE_USER` + `KIOSK` only, so administrator role and rights are ignored. `WebSecurityConfig` admits `KIOSK` sessions only to `/maintenance/**` and `/operations/**` (plus the public endpoints), everything else is `403` (bug list, notifications, personal settings, schedules …). `JwtResponse.kiosk` tells the UI.
- Login page: tabs "Regulär"/"Kiosk", the choice is kept on the device (`localStorage.loginMode`, `composables/useKiosk.ts`); the PIN submits itself when complete. A kiosk session opens `/kiosk` (tiles).
- Frontend: `stores/user.ts` `isKiosk`/`loginKiosk`; `middleware/kiosk.global.ts` sends kiosk sessions from every page outside `isKioskPath` to `/kiosk` (and regular sessions away from it). `layouts/default.vue` renders `components/kiosk-header.vue` instead of `NavMenu` (areas, sign out, no bell/account menu), sets `html[data-kiosk]` for the tablet styles in `assets/css/main.css` (larger text, touch sizes on every width). There is no automatic sign out on inactivity, the session ends with the token (8 h) or the sign out button.

## Frontend conventions

- Pages use `AppPage` (title, description, `#actions`, error/success messages, width). Tables use `DataTable` (turns into cards below `md`). Delete confirmation via `ConfirmationDialog`. Lists of cards: `rounded-xl border border-default bg-default p-4`, like the home page tiles.
- The club logo (`assets/logo.png`) replaces the app name at the top left of the header (`components/nav-menu.vue`).
- Light theme only; colors via Nuxt UI semantic colors (`primary` teal, `neutral` stone …, see `app.config.ts`) and tokens (`text-muted`, `bg-elevated` …), no hex values. Touch-friendly sizes below `lg` come from `app.config.ts`.
- API calls through `useAPI` (returns `{ data, error }`, never throws; `error.value.statusCode` for status specific handling). The plugin `plugins/api.ts` adds the JWT and redirects to `/login` on 401.
- All user facing text through i18n in **both** `i18n/locales/de-DE.ts` and `en-US.ts`. Tests run in English.
- `USelect` items need non-empty values: use sentinels (`NO_SELECTION`, duration `0`) and map to `null` in the form.
- Component tests: `mountSuspended`; API answers are mocked in `tests/setup.ts` (add new endpoints and test users there). Components that render `UTooltip` (e.g. `ConfirmationDialog`) need `global.stubs` in page tests, the test mount has no `UApp` tooltip provider.

## Member guide

`Anleitung-Dienstplan.pdf` (root) is a step-by-step guide for members (log in via Vereinsflieger with security question and 2FA code, enter availabilities, published plan, my services, mobile). It assumes the production setup: `vfLoginFeature` and `securityQuestionFeature` active, so there is no registration; the security answer is deliberately not shown. Sources in `docs/anleitung-dienstplan/`: `anleitung.html` (text) and `generate.cjs` (screenshots with invented sample data against the static UI build, then Chromium prints the PDF). Regenerate after UI changes to those pages: `(cd schedule-ui && pnpm exec nuxt generate) && NODE_PATH=schedule-ui/node_modules node docs/anleitung-dienstplan/generate.cjs`.

## Configuration

- `schedule-api/src/main/resources/application.properties` – local defaults (Postgres on localhost, CORS for `localhost:3000`/`8081`).
- `application-docker.properties` – production profile, **not in git**, required by `build-and-run.sh`.
- Root `.env` – `CORS_ALLOWEDORIGINS` etc. for compose, **not in git**.
- `schedule-ui/.env` / `.env.production` – `API_URL` the UI talks to.
