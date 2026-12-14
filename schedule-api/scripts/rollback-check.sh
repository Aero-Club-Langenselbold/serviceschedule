#!/usr/bin/env bash
# Proves for the tenancy work (docs/mandantenfaehigkeit-plan.md, "Rollback während der Umsetzung") that the state
# before it still runs on a database that was migrated up and rolled back:
#   1. the reference (git tag pre-tenancy) builds its schema on an empty PostgreSQL, the data of production is loaded
#      (src/test/resources/scripts/rollback/reference-data.sql),
#   2. the code of the working tree migrates it up, the new state writes its data (…/new-state-data.sql),
#   3. scripts/db-rollback.sh rolls it back to the newest migration of the reference,
#   4. the schema equals the one of the reference before (pg_dump), and the reference starts on it as in production
#      (Flyway validation) and answers real requests (sign in, users page, own settings, notifications, trophies …).
# Hibernate's schema validation cannot be used: the reference fails it already on its own fresh schema
# (java.util.Date fields on date columns, cleaned up since). The row by row comparison is in
# MigrationRollbackPostgresTest (-Ppostgres).
# With --dump a dump of production takes the place of the invented data (it may be older than the reference, which then
# migrates it first): every table must hold as many rows after the migration as before, the main pages must answer in
# both directions, and after the rollback the rows are compared with the ones of before. Only tables and numbers are
# printed, never their content; the copy of the data is deleted at the end (unless --keep).
# Needs podman, java, mvn, curl and python3. Run it for every migration before it is deployed.
set -euo pipefail

script_dir="$(cd "$(dirname "$(readlink -f "$0")")" && pwd)"
api_dir="$(cd "$script_dir/.." && pwd)"
repo_dir="$(cd "$api_dir/.." && pwd)"

usage() {
    cat <<USAGE
Usage: schedule-api/scripts/rollback-check.sh [--ref <git ref>] [--dump <file>] [--keep]

  --ref <git ref>   The state to roll back to (default: pre-tenancy)
  --dump <file>     Check with a dump of production (.sql or .sql.gz, pg_dump in plain format) instead of invented data.
                    SETTINGS_ENCRYPTION_KEY = app.settingsEncryptionKey of production also checks the stored API key
  --keep            Keep the database container and the work directory for a look afterwards
USAGE
}

ref="pre-tenancy"
keep=false
dump=""
while (($# > 0)); do
    case "$1" in
        --ref) ref="${2:-}"; shift ;;
        --dump) dump="${2:-}"; [[ -n "$dump" ]] || { usage >&2; exit 2; }; shift ;;
        --keep) keep=true ;;
        -h | --help) usage; exit 0 ;;
        *) usage >&2; exit 2 ;;
    esac
    shift
done

log() { printf '==> %s\n' "$*" >&2; }
die() { printf 'Error: %s\n' "$*" >&2; exit 1; }
for command in podman java mvn curl git python3; do
    command -v "$command" >/dev/null || die "$command is not installed"
done

[[ -z "$dump" || -f "$dump" ]] || die "dump $dump not found"
[[ -z "$dump" ]] || dump="$(readlink -f "$dump")"

cd "$repo_dir"
git rev-parse --verify -q "$ref^{commit}" >/dev/null || die "unknown git ref $ref"
ref_commit="$(git rev-parse --short "$ref^{commit}")"
ref_version="$(git ls-tree --name-only "$ref" schedule-api/src/main/resources/db/migration/ | sed -nE 's|.*/V([0-9.]+)__.*|\1|p' | sort -V | tail -n 1)"

work_dir="$(mktemp -d "${TMPDIR:-/tmp}/rollback-check-XXXXXX")"
container="rollback-check-$$"
app_pid=""
worktree=""

cleanup() {
    [[ -n "$app_pid" ]] && kill "$app_pid" 2>/dev/null && wait "$app_pid" 2>/dev/null || true
    [[ -n "$worktree" ]] && git worktree remove --force "$worktree" >/dev/null 2>&1 || true
    if [[ "$keep" == true ]]; then
        printf 'Kept: container %s, work directory %s\n' "$container" "$work_dir" >&2
    else
        podman rm -f "$container" >/dev/null 2>&1 || true
        rm -rf "$work_dir"
    fi
}
trap cleanup EXIT

free_port() {
    python3 -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1]); s.close()'
}

# --- jars -----------------------------------------------------------------------------------------------------------

cache_dir="$api_dir/target/rollback-check"
mkdir -p "$cache_dir"
reference_jar="$cache_dir/reference-$ref_commit.jar"
if [[ ! -f "$reference_jar" ]]; then
    log "Building the reference $ref ($ref_commit)"
    worktree="$work_dir/reference"
    git worktree add --detach "$worktree" "$ref" >/dev/null
    (cd "$worktree/schedule-api" && mvn -q -DskipTests package)
    cp "$worktree/schedule-api/target/schedule-api.jar" "$reference_jar"
    git worktree remove --force "$worktree" >/dev/null
    worktree=""
fi
log "Building the working tree"
(cd "$api_dir" && mvn -q -DskipTests package)
current_jar="$work_dir/current.jar"
cp "$api_dir/target/schedule-api.jar" "$current_jar"

# --- database -------------------------------------------------------------------------------------------------------

db_port="$(free_port)"
log "Starting PostgreSQL 17 ($container, port $db_port)"
podman run -d --name "$container" -p "127.0.0.1:$db_port:5432" -e POSTGRES_USER=schedule -e POSTGRES_PASSWORD=password \
    docker.io/library/postgres:17 >/dev/null
for _ in $(seq 1 60); do
    podman exec "$container" pg_isready -h 127.0.0.1 -U schedule -d schedule >/dev/null 2>&1 && break
    sleep 1
done
podman exec "$container" pg_isready -h 127.0.0.1 -U schedule -d schedule >/dev/null || die "PostgreSQL did not start"

psql_run() {
    podman exec -i "$container" psql -X -q -v ON_ERROR_STOP=1 -U schedule -d schedule "$@"
}

# --- application ----------------------------------------------------------------------------------------------------

api_port=""
start_app() {
    local name="$1" jar="$2"
    shift 2
    api_port="$(free_port)"
    log "Starting $name on port $api_port"
    # UTC as in the Dockerfile
    java -Duser.timezone=UTC -jar "$jar" \
        --spring.datasource.url="jdbc:postgresql://127.0.0.1:$db_port/schedule" \
        --spring.datasource.password=password "$@" \
        --server.port="$api_port" \
        --logging.file.path="$work_dir/logs-$name" \
        --schedule.user-cleanup.cron=- \
        > "$work_dir/$name.out" 2>&1 &
    app_pid=$!
    local deadline=$((SECONDS + 180))
    until curl -fsS -o /dev/null "http://127.0.0.1:$api_port/api/v1/actuator/health" 2>/dev/null; do
        if ! kill -0 "$app_pid" 2>/dev/null || ((SECONDS >= deadline)); then
            grep -E "ERROR|Caused by|Exception" "$work_dir/$name.out" | head -20 >&2 || true
            die "$name did not start (log: $work_dir/$name.out, use --keep)"
        fi
        sleep 2
    done
}

stop_app() {
    kill "$app_pid" 2>/dev/null || true
    wait "$app_pid" 2>/dev/null || true
    app_pid=""
}

api() {
    local method="$1" path="$2" token="${3:-}" body="${4:-}"
    local args=(-sS -o "$work_dir/body" -w '%{http_code}' -X "$method" -H 'Content-Type: application/json')
    [[ -n "$token" ]] && args+=(-H "Authorization: Bearer $token")
    [[ -n "$body" ]] && args+=(--data "$body")
    curl "${args[@]}" "http://127.0.0.1:$api_port/api/v1/$path"
}

expect() {
    local status="$1" method="$2" path="$3" token="${4:-}" body="${5:-}" got
    got="$(api "$method" "$path" "$token" "$body")"
    [[ "$got" == "$status" ]] || die "$method /$path answered $got, expected $status: $(head -c 300 "$work_dir/body")"
    printf '   %s %s → %s\n' "$method" "/$path" "$got" >&2
}

sign_in() {
    expect 200 POST auth/signin "" "{\"username\":\"$1\",\"password\":\"secret\"}"
    sed -nE 's/.*"token":"([^"]+)".*/\1/p' "$work_dir/body"
}

schema() {
    # pg_dump prints a random token for \restrict since 17.6
    podman exec "$container" pg_dump -U schedule --schema-only --no-owner --no-privileges \
        --exclude-table=flyway_schema_history schedule | sed -E '/^\\(un)?restrict /d'
}

# --- with a dump of production --------------------------------------------------------------------------------------

load_dump() {
    local read=(cat)
    [[ "$dump" == *.gz ]] && read=(gunzip -c)
    log "Loading the dump $(basename "$dump")"
    # the dumps of db-rollback.sh and build-and-run.sh drop and create the database, others only fill it
    local target=schedule
    if "${read[@]}" "$dump" | grep -E '^CREATE DATABASE ' >/dev/null; then target=postgres; fi
    # some tools drop the \restrict of newer pg_dump versions but keep the \unrestrict, which psql then refuses
    "${read[@]}" "$dump" | sed -E '/^\\(un)?restrict [A-Za-z0-9]+$/d' | podman exec -i "$container" psql -X -q -o /dev/null -v ON_ERROR_STOP=1 -U schedule -d "$target"
}

# PostgreSQL writes some check constraints differently once they went through a dump, as the ones of production did
# (… = ANY ((ARRAY[…])::text[])), so both schemas are restored and dumped once more before they are compared
restored_schema() {
    schema > "$1"
    podman exec "$container" psql -X -q -U schedule -d postgres -c "DROP DATABASE IF EXISTS schema_check" -c "CREATE DATABASE schema_check TEMPLATE template0"
    podman exec -i "$container" psql -X -q -o /dev/null -v ON_ERROR_STOP=1 -U schedule -d schema_check < "$1"
    podman exec "$container" pg_dump -U schedule --schema-only --no-owner --no-privileges schema_check \
        | sed -E '/^\\(un)?restrict /d' > "$1.restored"
    mv "$1.restored" "$1"
}

tables() {
    psql_run -At -c "SELECT tablename FROM pg_tables WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history' ORDER BY 1" </dev/null
}

# one file per table with its rows in a fixed order
rows() {
    local directory="$1" table
    mkdir -p "$directory"
    for table in $(tables); do
        psql_run -c "COPY (SELECT * FROM \"$table\") TO STDOUT" </dev/null | LC_ALL=C sort > "$directory/$table"
    done
}

# Nobody's password is known here, so the sessions are signed with the secret the application is started with.
session() {
    JWT_SECRET="$jwt_secret" python3 -I - "$1" "${2:-}" <<'PYTHON'
import base64, hashlib, hmac, json, os, sys, time
encode = lambda data: base64.urlsafe_b64encode(data).rstrip(b'=')
claims = {'sub': sys.argv[1], 'iat': int(time.time()), 'exp': int(time.time()) + 3600}
if sys.argv[2]:
    claims |= {'tenant': sys.argv[2], 'loginMethod': 'local'}
content = encode(json.dumps({'alg': 'HS512'}).encode()) + b'.' + encode(json.dumps(claims).encode())
key = base64.b64decode(os.environ['JWT_SECRET'])
print((content + b'.' + encode(hmac.new(key, content, hashlib.sha512).digest())).decode())
PYTHON
}

# GET for a person of the dump; on a failure no content, it may name members
expect_page() {
    local got
    got="$(api GET "$1" "$2")"
    [[ "$got" == 200 ]] || die "GET /$1 answered $got (--keep: $work_dir/body)"
    printf '   GET /%s → %s\n' "$1" "$got" >&2
}

main_pages() {
    local page
    for page in user/me/settings notifications achievements plan/list plan/mine service/list "participant/page?page=0&size=20" user/page \
        "request/page?page=0&size=20" maintenance/aircraft maintenance/defects maintenance/inventory maintenance/logbook \
        maintenance/winch/settings operations/overview operations/checklists winch-training settings/common-settings \
        settings/schedule settings/member-statuses settings/vf-api-key statistics/winch statistics/maintenance \
        statistics/defects statistics/inventory statistics/checklists statistics/alarm statistics/schedule; do
        expect_page "$page" "$1"
    done
}

check_dump() {
    jwt_secret="$(python3 -c 'import base64, os; print(base64.b64encode(os.urandom(64)).decode())')"
    local arguments=(--app.jwtSecret="$jwt_secret" --app.bootstrapSuperAdmin=)
    load_dump
    local dump_version admin tenant table before after different=0
    dump_version="$(psql_run -At -c "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL" | sort -V | tail -n 1)"
    [[ "$(printf '%s\n%s\n' "$dump_version" "$ref_version" | sort -V | tail -n 1)" == "$ref_version" ]] \
        || die "the dump is at $dump_version, newer than $ref ($ref_version)"
    start_app "reference-$ref_commit" "$reference_jar" --spring.datasource.username=schedule "${arguments[@]}"
    stop_app
    log "The dump went from $dump_version to $ref_version ($ref)"
    restored_schema "$work_dir/schema-reference.sql"
    rows "$work_dir/rows-reference"
    admin="$(psql_run -At -c "SELECT u.username FROM auth_user u JOIN auth_user_roles ur ON ur.user_id = u.id JOIN auth_role r ON r.id = ur.role_id
        WHERE r.name = 'ROLE_ADMIN' AND u.deleted_at IS NULL ORDER BY u.id LIMIT 1")"
    [[ -n "$admin" ]] || die "the dump has no administrator"

    start_app current "$current_jar" "${arguments[@]}"
    log "Migrated from $ref_version to $(psql_run -At -c "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL" | sort -V | tail -n 1)"
    tenant="$(psql_run -At -c "SELECT id FROM tenant")"
    main_pages "$(session "$admin" "$tenant")"
    stop_app
    grep -E ' (ERROR|WARN) ' "$work_dir/current.out" | sed -E 's/^[^ ]+ +//' | cut -c1-200 | sort | uniq -c >&2 || true
    rows "$work_dir/rows-current"
    if [[ -n "${SETTINGS_ENCRYPTION_KEY:-}" ]]; then
        [[ "$(psql_run -At -c "SELECT count(*) FROM common_settings WHERE setting_key = 'vf_api_key' AND setting_value NOT LIKE 'v2:%'")" == 0 ]] \
            || die "the stored Vereinsflieger API key was not converted: is SETTINGS_ENCRYPTION_KEY the one of production?"
        log "The Vereinsflieger API key can be read and is bound to its club"
    fi
    for table in "$work_dir/rows-reference"/*; do
        table="$(basename "$table")"
        before="$(wc -l < "$work_dir/rows-reference/$table")"
        after="$(wc -l < "$work_dir/rows-current/$table")"
        # emptied on purpose: these are in tenant_membership_role and tenant_membership_permission now
        case "$table" in
            auth_role | auth_user_permissions) continue ;;
            auth_user_roles) after="$(wc -l < "$work_dir/rows-current/tenant_membership_role")" ;;
        esac
        [[ "$before" == "$after" ]] || { printf '   %s: %s rows before, %s after the migration\n' "$table" "$before" "$after" >&2; different=1; }
    done
    ((different == 0)) || die "rows were lost or added by the migration"
    log "Every table has as many rows as before"

    bash "$script_dir/db-rollback.sh" rollback --to "$ref_version" --container "$container" --backup-dir "$work_dir/backups" --yes
    restored_schema "$work_dir/schema-rolled-back.sql"
    diff -u "$work_dir/schema-reference.sql" "$work_dir/schema-rolled-back.sql" >&2 || die "the rolled back schema differs from the one of the reference (see above)"
    log "The rolled back schema equals the one of the reference"
    rows "$work_dir/rows-rolled-back"
    for table in "$work_dir/rows-reference"/*; do
        table="$(basename "$table")"
        after="$(LC_ALL=C comm -3 "$work_dir/rows-reference/$table" "$work_dir/rows-rolled-back/$table" | grep -c . || true)"
        [[ "$after" == 0 ]] && continue
        case "$table" in
            # U3.48: plans stored as 22:00 or 23:00 of the day before come back as midnight of the day that was chosen
            plan | plan_aud) printf '   %s: %s lines differ (expected, see U3.48__plan_days.sql)\n' "$table" "$after" >&2 ;;
            # U4.4: the API key is encrypted anew, in the former format; checked below that the reference can read it
            common_settings)
                diff <(grep -v -P '\tvf_api_key\t' "$work_dir/rows-reference/$table") <(grep -v -P '\tvf_api_key\t' "$work_dir/rows-rolled-back/$table") >/dev/null \
                    || { printf '   %s: %s lines differ\n' "$table" "$after" >&2; different=1; } ;;
            *) printf '   %s: %s lines differ\n' "$table" "$after" >&2; different=1 ;;
        esac
    done
    ((different == 0)) || die "rows differ after the rollback (--keep: $work_dir/rows-*)"
    log "Every other row equals the one of before"

    start_app "reference-$ref_commit-after-rollback" "$reference_jar" --spring.datasource.username=schedule "${arguments[@]}"
    main_pages "$(session "$admin")"
    if [[ -n "${SETTINGS_ENCRYPTION_KEY:-}" ]] && grep -q -P '\tvf_api_key\t' "$work_dir/rows-reference/common_settings"; then
        expect_page settings/vf-api-key "$(session "$admin")"
        grep -q '"unreadable":false' "$work_dir/body" || die "the reference cannot read the Vereinsflieger API key any more"
        log "The reference reads the Vereinsflieger API key again"
    fi
    stop_app
    log "Check with the dump passed: $dump_version → $ref_version → current → $ref_version"
}

if [[ -n "$dump" ]]; then
    check_dump
    exit 0
fi

# --- 1. the reference with the data of production -------------------------------------------------------------------

start_app "reference-$ref_commit" "$reference_jar" --spring.datasource.username=schedule
stop_app
[[ "$(psql_run -At -c "SELECT max(version) FILTER (WHERE version = '$ref_version') FROM flyway_schema_history")" == "$ref_version" ]] \
    || die "the reference did not migrate to $ref_version"
psql_run < "$api_dir/src/test/resources/scripts/rollback/reference-data.sql"
# a local password for the sign in (pgcrypto in the maintenance database, so the schema stays untouched)
hash="$(podman exec -i "$container" psql -X -q -At -U schedule -d postgres \
    -c "CREATE EXTENSION IF NOT EXISTS pgcrypto" -c "SELECT crypt('secret', gen_salt('bf', 10))" | tail -n 1)"
psql_run -c "UPDATE auth_user SET password = '$hash' WHERE id IN ('u-admin', 'u-member')"
schema > "$work_dir/schema-reference.sql"

# --- 2. up with the working tree, data of the new state -------------------------------------------------------------

# with its own database role (schedule_app), for which the row level security applies
start_app current "$current_jar"
current_version="$(psql_run -At -c "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL" | sort -V | tail -n 1)"
log "Migrated from $ref_version to $current_version"
admin_token="$(sign_in admin@club.de)"
expect 200 GET user/page "$admin_token"
stop_app
new_state="$api_dir/src/test/resources/scripts/rollback/new-state-data.sql"
[[ -f "$new_state" ]] && psql_run < "$new_state"

# --- 3. roll back with the tool ---------------------------------------------------------------------------------------

bash "$script_dir/db-rollback.sh" rollback --to "$ref_version" --container "$container" --backup-dir "$work_dir/backups" --yes

# --- 4. the reference on the rolled back database --------------------------------------------------------------------

schema > "$work_dir/schema-rolled-back.sql"
if ! diff -u "$work_dir/schema-reference.sql" "$work_dir/schema-rolled-back.sql" >&2; then
    die "the rolled back schema differs from the one of the reference (see above)"
fi
log "The rolled back schema equals the one of the reference"
[[ "$(psql_run -At -c "SELECT setting_value FROM common_settings WHERE setting_key = 'a_secret'")" == "v1:former" ]] \
    || die "the encrypted setting is not in the former format"

start_app "reference-$ref_commit-after-rollback" "$reference_jar" --spring.datasource.username=schedule
admin_token="$(sign_in admin@club.de)"
member_token="$(sign_in member@club.de)"
expect 200 GET user/page "$admin_token"
grep -q '"username":"admin@club.de"' "$work_dir/body" || die "the users page lacks the administrator"
expect 200 GET user/roles "$admin_token"
expect 403 GET user/page "$member_token"
expect 200 GET user/me/settings "$member_token"
expect 200 GET notifications "$member_token"
expect 200 GET achievements "$member_token"
expect 200 GET maintenance/defects "$member_token"
expect 200 GET "plan/mine" "$member_token"
expect 200 GET "request/page?page=0&size=20" "$admin_token"
expect 200 GET plan/list "$admin_token"
grep -q '"dateFrom":"2026-07-01' "$work_dir/body" || die "the plan of the new state lost its first day: $(head -c 600 "$work_dir/body")"
stop_app

log "Rollback check passed: $current_version → $ref_version, $ref ($ref_commit) runs on the rolled back database"
