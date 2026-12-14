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
# Needs podman, java, mvn and curl. Run it for every migration before it is deployed.
set -euo pipefail

script_dir="$(cd "$(dirname "$(readlink -f "$0")")" && pwd)"
api_dir="$(cd "$script_dir/.." && pwd)"
repo_dir="$(cd "$api_dir/.." && pwd)"

usage() {
    cat <<USAGE
Usage: schedule-api/scripts/rollback-check.sh [--ref <git ref>] [--keep]

  --ref <git ref>   The state to roll back to (default: pre-tenancy)
  --keep            Keep the database container and the work directory for a look afterwards
USAGE
}

ref="pre-tenancy"
keep=false
while (($# > 0)); do
    case "$1" in
        --ref) ref="${2:-}"; shift ;;
        --keep) keep=true ;;
        -h | --help) usage; exit 0 ;;
        *) usage >&2; exit 2 ;;
    esac
    shift
done

log() { printf '==> %s\n' "$*" >&2; }
die() { printf 'Error: %s\n' "$*" >&2; exit 1; }
for command in podman java mvn curl git; do
    command -v "$command" >/dev/null || die "$command is not installed"
done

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
