#!/usr/bin/env bash
# The database of a compose file: dump it, print its newest migration or create a copy (one per branch).
# build-and-run.sh uses it to dump the database before new code migrates it.
set -euo pipefail

script_dir="$(cd "$(dirname "$(readlink -f "$0")")" && pwd)"
repo_dir="$(cd "$script_dir/../.." && pwd)"

usage() {
    cat <<USAGE
Usage: schedule-api/scripts/db.sh <command> [options]

Commands:
  dump                      Write a dump (backups/<db>-V<version>-<time>.sql.gz)
  version                   Print the newest migration applied to the database (nothing for an empty one)
  create [--from <db>]      Create the database (--db) if it does not exist, e.g. one per branch (SCHEDULE_DB_NAME),
                            with --from as a copy of another database (nobody may be connected to that one)

Options:
  --compose-file <file>     Compose file with the database service (default: docker-compose-local-db.yml)
  --service <name>          Database service (default: db)
  --db <name>               Database (default: schedule)
  --user <name>             Database user (default: schedule)
  -h, --help                Show this help

Restore a dump: gunzip -c <file> | podman compose -f <file> exec -T db psql -U schedule -d postgres
(the dump drops and recreates the database; stop the API first).
USAGE
}

die() { printf 'Error: %s\n' "$*" >&2; exit 1; }
log() { printf '==> %s\n' "$*" >&2; }

command_name=""
compose_file="docker-compose-local-db.yml"
service="db"
db="schedule"
user="schedule"
from_db=""

while (($# > 0)); do
    case "$1" in
        dump | version | create) command_name="$1" ;;
        --compose-file) compose_file="${2:-}"; shift ;;
        --service) service="${2:-}"; shift ;;
        --db) db="${2:-}"; shift ;;
        --user) user="${2:-}"; shift ;;
        --from) from_db="${2:-}"; shift ;;
        -h | --help) usage; exit 0 ;;
        *) usage >&2; exit 2 ;;
    esac
    shift
done
[[ -n "$command_name" ]] || { usage >&2; exit 2; }

cd "$repo_dir"
[[ -f "$compose_file" ]] || die "compose file $compose_file not found"

# runs a command in the database container
in_db() {
    podman compose -f "$compose_file" exec -T "$service" "$@"
}

psql_db() {
    in_db psql -X -q -v ON_ERROR_STOP=1 -U "$user" -d "$db" "$@"
}

# newest applied version
applied_version() {
    if [[ "$(psql_db -At -c "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL" </dev/null)" == "t" ]]; then
        psql_db -At -c "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL" </dev/null | sort -V | tail -n 1
    fi
}

cmd_dump() {
    local version file
    version="$(applied_version)"
    mkdir -p backups
    file="backups/${db}-V${version:-none}-$(date +%Y%m%d-%H%M%S).sql.gz"
    log "Dumping database $db (V${version:-none}) to $file"
    in_db pg_dump -U "$user" --clean --create "$db" </dev/null | gzip > "$file"
    [[ -s "$file" ]] || die "dump $file is empty"
    printf '%s\n' "$file"
}

cmd_create() {
    [[ "$db" =~ ^[a-z_][a-z0-9_]*$ ]] || die "invalid database name $db"
    if [[ "$(in_db psql -X -At -U "$user" -d postgres \
            -c "SELECT 1 FROM pg_database WHERE datname = '$db'" </dev/null)" == "1" ]]; then
        log "Database $db exists already"
    else
        local template=""
        if [[ -n "$from_db" ]]; then
            [[ "$from_db" =~ ^[a-z_][a-z0-9_]*$ ]] || die "invalid database name $from_db"
            template=" TEMPLATE $from_db"
        fi
        in_db psql -X -q -v ON_ERROR_STOP=1 -U "$user" -d postgres -c "CREATE DATABASE $db$template" </dev/null
        log "Created database $db${from_db:+ as a copy of $from_db}"
    fi
}

case "$command_name" in
    version) applied_version ;;
    create) cmd_create ;;
    dump) cmd_dump ;;
esac
