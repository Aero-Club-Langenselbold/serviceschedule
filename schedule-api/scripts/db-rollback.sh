#!/usr/bin/env bash
# Rollback during the tenancy work (docs/mandantenfaehigkeit-plan.md, "Rollback während der Umsetzung"): runs the
# rollback scripts db/rollback/U<version>__*.sql of every applied migration newer than the target version, newest
# first, each in one transaction, after a pg_dump of the database. Talks to the database container of a compose file.
set -euo pipefail

script_dir="$(cd "$(dirname "$(readlink -f "$0")")" && pwd)"
repo_dir="$(cd "$script_dir/../.." && pwd)"
rollback_dir="$script_dir/../src/main/resources/db/rollback"
# the common migrations and the ones only for PostgreSQL
migration_dirs=("$script_dir/../src/main/resources/db/migration" "$script_dir/../src/main/resources/db/vendor/postgresql")

usage() {
    cat <<USAGE
Usage: schedule-api/scripts/db-rollback.sh <command> [options]

Commands:
  rollback --to <version>   Dump the database, then roll back every applied migration newer than <version>
  dump                      Only write a dump (backups/<db>-V<version>-<time>.sql.gz)
  pending                   Exit 0 if the code has migrations the database has not applied yet, else 1
  version                   Print the newest migration applied to the database (nothing for an empty one)
  create [--from <db>]      Create the database (--db) if it does not exist, e.g. one per branch (SCHEDULE_DB_NAME),
                            with --from as a copy of another database (nobody may be connected to that one)

Options:
  --compose-file <file>     Compose file with the database service (default: docker-compose-local-db.yml)
  --container <name>        A database container instead of a compose service (podman exec)
  --backup-dir <dir>        Where dumps go (default: backups)
  --service <name>          Database service (default: db)
  --db <name>               Database (default: schedule)
  --user <name>             Database user (default: schedule)
  --yes                     Do not ask before rolling back
  -h, --help                Show this help

Restore a dump: gunzip -c <file> | podman compose -f <file> exec -T db psql -U schedule -d postgres
(the dump drops and recreates the database).
USAGE
}

die() { printf 'Error: %s\n' "$*" >&2; exit 1; }
log() { printf '==> %s\n' "$*" >&2; }

command_name=""
target=""
compose_file="docker-compose-local-db.yml"
service="db"
db="schedule"
user="schedule"
assume_yes=false
from_db=""
container=""
backup_dir="backups"

while (($# > 0)); do
    case "$1" in
        rollback | dump | pending | version | create) command_name="$1" ;;
        --to) target="${2:-}"; shift ;;
        --compose-file) compose_file="${2:-}"; shift ;;
        --service) service="${2:-}"; shift ;;
        --container) container="${2:-}"; shift ;;
        --backup-dir) backup_dir="${2:-}"; shift ;;
        --db) db="${2:-}"; shift ;;
        --user) user="${2:-}"; shift ;;
        --from) from_db="${2:-}"; shift ;;
        --yes) assume_yes=true ;;
        -h | --help) usage; exit 0 ;;
        *) usage >&2; exit 2 ;;
    esac
    shift
done
[[ -n "$command_name" ]] || { usage >&2; exit 2; }

cd "$repo_dir"
[[ -n "$container" || -f "$compose_file" ]] || die "compose file $compose_file not found"

# runs a command in the database container
in_db() {
    if [[ -n "$container" ]]; then
        podman exec -i "$container" "$@"
    else
        podman compose -f "$compose_file" exec -T "$service" "$@"
    fi
}

psql_db() {
    in_db psql -X -q -v ON_ERROR_STOP=1 -U "$user" -d "$db" "$@"
}

# applied versions, one per line, in the order of version
applied_versions() {
    if [[ "$(psql_db -At -c "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL" </dev/null)" == "t" ]]; then
        psql_db -At -c "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL" </dev/null | sort -V
    fi
}

# true if version $1 is newer than version $2
is_newer() {
    [[ "$1" != "$2" && "$(printf '%s\n%s\n' "$1" "$2" | sort -V | tail -n 1)" == "$1" ]]
}

latest_code_version() {
    find "${migration_dirs[@]}" -name 'V*__*.sql' | sed -nE 's|.*/V([0-9.]+)__.*|\1|p' | sort -V | tail -n 1
}

dump() {
    local version file
    version="$(applied_versions | tail -n 1)"
    mkdir -p "$backup_dir"
    file="$backup_dir/${db}-V${version:-none}-$(date +%Y%m%d-%H%M%S).sql.gz"
    log "Dumping database $db (V${version:-none}) to $file"
    in_db pg_dump -U "$user" --clean --create "$db" </dev/null | gzip > "$file"
    [[ -s "$file" ]] || die "dump $file is empty"
    printf '%s\n' "$file"
}

cmd_pending() {
    local code db_version
    code="$(latest_code_version)"
    db_version="$(applied_versions | tail -n 1)"
    [[ -z "$db_version" ]] && exit 1   # empty database: nothing to keep
    is_newer "$code" "$db_version"
}

cmd_rollback() {
    [[ -n "$target" ]] || die "--to <version> is required"
    local versions=() version script
    while read -r version; do
        is_newer "$version" "$target" && versions=("$version" ${versions[@]+"${versions[@]}"})
    done < <(applied_versions)
    applied_versions | grep -qx "$target" || die "version $target is not applied in database $db"

    if ((${#versions[@]} == 0)); then
        log "Database $db is at $target already, nothing to roll back"
        return
    fi
    for version in "${versions[@]}"; do
        compgen -G "$rollback_dir/U${version}__*.sql" >/dev/null || die "no rollback script U${version}__*.sql in $rollback_dir"
    done

    log "Rolling back database $db from ${versions[0]} to $target: ${versions[*]}"
    printf 'Stop the API first (it would run the newer code against the older schema).\n'
    if [[ "$assume_yes" != true ]]; then
        read -r -p "Continue? [y/N] " answer
        [[ "$answer" == [yY]* ]] || die "aborted"
    fi

    dump >/dev/null
    for version in "${versions[@]}"; do
        script="$(compgen -G "$rollback_dir/U${version}__*.sql" | head -n 1)"
        log "Running $(basename "$script")"
        psql_db --single-transaction < "$script"
    done

    version="$(applied_versions | tail -n 1)"
    [[ "$version" == "$target" ]] || die "database is at $version after the rollback, expected $target"
    log "Database $db is at $target. Start the code of that version (e.g. ./build-and-run.sh --tag pre-tenancy)."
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
    version) applied_versions | tail -n 1 ;;
    create) cmd_create ;;
    dump) dump ;;
    pending) cmd_pending ;;
    rollback) cmd_rollback ;;
esac
