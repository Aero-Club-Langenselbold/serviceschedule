#!/usr/bin/env bash
# Builds schedule-api and schedule-ui and runs the whole stack in Podman.
#
# Every build is kept under an id (short commit hash, "-dirty" for uncommitted changes): images
# localhost/schedule-api:<id> and localhost/schedule-ui:<id>, the static UI in builds/<id>/ui. Git tags on the commit
# name the same build (image tag and builds/<tag> link), so an earlier state can be started again with --tag, e.g.
# after a rollback of the database (tenancy work, see docs/mandantenfaehigkeit-plan.md).
set -euo pipefail

cd "$(dirname "$(readlink -f "$0")")"
repo_dir="$(pwd)"

API_HEALTH_URL="http://localhost:8080/api/v1/actuator/health"
UI_URL="http://localhost:8081/"
START_TIMEOUT_SECONDS=180
# the common migrations and the ones only for PostgreSQL
MIGRATION_DIRS=("schedule-api/src/main/resources/db/migration" "schedule-api/src/main/resources/db/vendor/postgresql")
DOCKER_PROPERTIES="schedule-api/src/main/resources/application-docker.properties"

usage() {
    cat <<USAGE
Usage: ./build-and-run.sh [command] [options]

Commands:
  up       Build everything and start the stack (default)
  stop     Stop the containers, the database content is kept
  logs     Follow the container logs
  status   Show the container status
  builds   List the kept builds and the git tags naming them
  rollback [--to <version>] [--tag <git ref>]
           Stop the API, dump the database and roll it back to <version> (tenancy work, see
           schedule-api/scripts/db-rollback.sh). With --tag the stack of that state is started afterwards;
           without --to the newest migration of that state is the target.

Options for up:
  --no-build      Start the last started build again
  --tag <ref>     Start the build of a git tag or commit, e.g. pre-tenancy; built from a git worktree
                  the first time (the configuration files not in git are copied from here)
  --tests         Run the backend tests during the build
  --prod          Build the UI against the API URL from .env.production
                  (default: .env, which points to the local API)
  -h, --help      Show this help
USAGE
}

log() { printf '\n==> %s\n' "$*"; }
die() { printf 'Error: %s\n' "$*" >&2; exit 1; }

require_command() {
    command -v "$1" >/dev/null || die "$1 is not installed."
}

compose() {
    podman compose "$@"
}

ensure_podman_socket() {
    # podman compose delegates to docker-compose, which talks to the Podman API socket.
    if [[ "$(podman info --format '{{.Host.RemoteSocket.Exists}}')" != "true" ]]; then
        systemctl --user start podman.socket \
            || die "Could not start podman.socket, run: systemctl --user enable --now podman.socket"
    fi
}

check_config() {
    [[ -f .env ]] || die ".env is missing, it has to define CORS_ALLOWEDORIGINS (e.g. http://localhost:8081)."
    [[ -f "$DOCKER_PROPERTIES" ]] || die "$DOCKER_PROPERTIES is missing (not in git)."
    # the new API would refuse to start with it, after the former one is stopped; kept builds have their own copy
    if [[ "$build" == true && -z "$start_ref" ]] && grep -qE '^[[:space:]]*spring\.datasource\.username[[:space:]]*[=:][[:space:]]*schedule[[:space:]]*$' "$DOCKER_PROPERTIES"; then
        die "remove spring.datasource.username=schedule from $DOCKER_PROPERTIES: the API signs in as schedule_app (README, Deploying)."
    fi
}

# --- builds ---------------------------------------------------------------------------------------------------------

# image tags allow letters, digits, _ . - only
tag_name() {
    printf '%s' "$1" | sed -E 's/[^A-Za-z0-9_.-]+/-/g'
}

tree_build_id() {
    local id
    id="$(git rev-parse --short HEAD)"
    [[ -z "$(git status --porcelain)" ]] || id="$id-dirty"
    printf '%s' "$id"
}

# newest migration of the working tree (no argument) or of a git ref
newest_migration() {
    local files
    if [[ -n "${1:-}" ]]; then
        files="$(git ls-tree --name-only "$1" "${MIGRATION_DIRS[@]/%//}")"
    else
        files="$(find "${MIGRATION_DIRS[@]}" -name 'V*__*.sql')"
    fi
    printf '%s\n' "$files" | sed -nE 's|.*/V([0-9.]+)__.*|\1|p' | sort -V | tail -n 1
}

image_exists() {
    podman image exists "$1"
}

build_exists() {
    image_exists "localhost/schedule-api:$1" && image_exists "localhost/schedule-ui:$1" && [[ -d "builds/$1/ui" ]]
}

# Builds jar, UI and images from a source directory and keeps them as build <id>.
build_stack() {
    local src="$1" id="$2"
    require_command mvn
    require_command pnpm

    log "Building schedule-api ($id)"
    local args=(clean package)
    [[ "$run_tests" == true ]] || args+=(-DskipTests)
    (cd "$src/schedule-api" && mvn -q "${args[@]}")

    log "Building schedule-ui ($id, API URL from $ui_env_file)"
    (
        cd "$src/schedule-ui"
        pnpm install --frozen-lockfile
        pnpm exec nuxt generate --dotenv "$ui_env_file"
    )

    log "Building container images ($id)"
    podman build -q -t "localhost/schedule-api:$id" -t localhost/schedule-api:latest "$src/schedule-api" >/dev/null
    podman build -q -t "localhost/schedule-ui:$id" -t localhost/schedule-ui:latest -f "$src/Dockerfile-nginx" "$src" >/dev/null

    rm -rf "builds/$id"
    mkdir -p "builds/$id"
    cp -a "$src/schedule-ui/.output/public" "builds/$id/ui"
    git -C "$src" rev-parse HEAD > "builds/$id/commit"
}

# Names build <id> after a git tag too: image tags and the link builds/<tag>.
name_build() {
    local id="$1" name
    name="$(tag_name "$2")"
    [[ "$name" != "$id" ]] || return 0
    podman tag "localhost/schedule-api:$id" "localhost/schedule-api:$name"
    podman tag "localhost/schedule-ui:$id" "localhost/schedule-ui:$name"
    ln -sfn "$id" "builds/$name"
}

# Builds an earlier state from a git worktree (the files not in git come from this checkout).
build_ref() {
    local ref="$1" id="$2" worktree
    worktree="$(mktemp -d "${TMPDIR:-/tmp}/schedule-build-XXXXXX")"
    log "Checking out $ref into $worktree"
    git worktree add --detach "$worktree" "$ref" >/dev/null
    # shellcheck disable=SC2064
    trap "git worktree remove --force '$worktree' >/dev/null 2>&1 || true" EXIT
    cp "$DOCKER_PROPERTIES" "$worktree/$DOCKER_PROPERTIES"
    for env_file in schedule-ui/.env schedule-ui/.env.production; do
        [[ -f "$env_file" ]] && cp "$env_file" "$worktree/$env_file"
    done
    build_stack "$worktree" "$id"
    git worktree remove --force "$worktree" >/dev/null
    trap - EXIT
}

# Sets build_id and code_version: the build to start and the newest migration it knows (nothing is built yet).
resolve_build() {
    if [[ -n "$start_ref" ]]; then
        git rev-parse --verify -q "$start_ref^{commit}" >/dev/null || die "unknown git ref $start_ref"
        build_id="$(git rev-parse --short "$start_ref^{commit}")"
        code_version="$(newest_migration "$start_ref")"
    elif [[ "$build" == true ]]; then
        build_id="$(tree_build_id)"
        code_version="$(newest_migration)"
    else
        [[ -L builds/current ]] || die "there is no last build, build first"
        build_id="$(readlink builds/current)"
        build_exists "$build_id" || die "build $build_id is gone, build first"
        if [[ "$build_id" == *-dirty ]]; then
            code_version="$(newest_migration)"
        else
            code_version="$(newest_migration "$(cat "builds/$build_id/commit")")"
        fi
    fi
    export IMAGE_TAG="$build_id"
    export UI_DIST="./builds/$build_id/ui"
}

# Builds what resolve_build chose, unless it is kept already.
ensure_build() {
    if [[ -n "$start_ref" ]]; then
        if build_exists "$build_id"; then
            log "Using the kept build $build_id of $start_ref"
        else
            build_ref "$start_ref" "$build_id"
        fi
        if git show-ref --verify -q "refs/tags/$start_ref"; then
            name_build "$build_id" "$start_ref"
        fi
    elif [[ "$build" == true ]]; then
        build_stack "$repo_dir" "$build_id"
        if [[ "$build_id" != *-dirty ]]; then
            while read -r git_tag; do
                [[ -n "$git_tag" ]] && name_build "$build_id" "$git_tag"
            done < <(git tag --points-at HEAD)
        fi
    fi
}

cmd_builds() {
    [[ -d builds ]] || { printf 'No builds yet.\n'; return; }
    local current=""
    [[ -L builds/current ]] && current="$(readlink builds/current)"
    for dir in builds/*/; do
        local id names
        id="$(basename "$dir")"
        [[ -L "builds/$id" ]] && continue
        names="$(find builds -maxdepth 1 -type l -lname "$id" ! -name current -printf '%f ')"
        printf '%s%s %s\n' "$id" "$([[ "$id" == "$current" ]] && printf ' (current)')" "${names:+[$names]}"
    done
}

# --- database -------------------------------------------------------------------------------------------------------

db_tool() {
    bash schedule-api/scripts/db-rollback.sh "$@" --compose-file docker-compose.yml
}

start_database() {
    compose up -d db
    local deadline=$((SECONDS + START_TIMEOUT_SECONDS))
    until compose exec -T db pg_isready -h 127.0.0.1 -U schedule -d schedule </dev/null >/dev/null 2>&1; do
        ((SECONDS < deadline)) || die "the database did not become ready within ${START_TIMEOUT_SECONDS}s."
        sleep 2
    done
}

is_newer() {
    [[ "$1" != "$2" && "$(printf '%s\n%s\n' "$1" "$2" | sort -V | tail -n 1)" == "$1" ]]
}

# Code older than the database would start anyway (Flyway ignores unknown newer migrations) and fail later, so that
# is refused before anything is built.
check_database_version() {
    log "Starting the database"
    start_database
    db_version="$(db_tool version 2>/dev/null | tail -n 1)"
    if [[ -n "$db_version" ]] && is_newer "$db_version" "$code_version"; then
        die "the database is at $db_version, build $build_id only knows up to $code_version. Roll it back first:
  ./build-and-run.sh rollback --to $code_version${start_ref:+ --tag $start_ref}"
    fi
}

# Until the tenancy work is finished every migration has to be reversible: dump the database right before new code
# migrates it (the rollback scripts are the normal way back, the dump the second one).
backup_before_migration() {
    if [[ -n "$db_version" ]] && is_newer "$code_version" "$db_version"; then
        log "Build $build_id migrates the database from $db_version to $code_version, dumping it first"
        db_tool dump >/dev/null
    fi
}

cmd_rollback() {
    require_command podman
    ensure_podman_socket
    if [[ -z "$rollback_target" && -n "$start_ref" ]]; then
        rollback_target="$(newest_migration "$start_ref")"
    fi
    [[ -n "$rollback_target" ]] || die "rollback needs --to <version> or --tag <git ref>"
    log "Stopping the API"
    compose stop schedule-api || true
    start_database
    db_tool rollback --to "$rollback_target"
    if [[ -n "$start_ref" ]]; then
        build=false
        cmd_up
    else
        printf 'Start the matching state, e.g.: ./build-and-run.sh --tag pre-tenancy\n'
    fi
}

# --- stack ----------------------------------------------------------------------------------------------------------

wait_for() {
    local name="$1" url="$2" deadline=$((SECONDS + START_TIMEOUT_SECONDS))
    printf 'Waiting for %s ' "$name"
    until curl -fsS -o /dev/null --max-time 3 "$url" 2>/dev/null; do
        if ((SECONDS >= deadline)); then
            printf '\n'
            compose ps -a || true
            compose logs --tail 40 schedule-api || true
            die "$name did not become available within ${START_TIMEOUT_SECONDS}s."
        fi
        printf '.'
        sleep 3
    done
    printf ' ok\n'
}

cmd_up() {
    require_command podman
    require_command curl
    require_command git
    check_config
    ensure_podman_socket

    resolve_build
    check_database_version
    ensure_build
    backup_before_migration

    log "Starting build $build_id"
    compose up -d --no-build
    # the API and the UI of another build, or the same build with a new UI directory: always recreate them
    compose up -d --no-build --no-deps --force-recreate schedule-api schedule-ui
    ln -sfn "$build_id" builds/current

    wait_for "the API" "$API_HEALTH_URL"
    wait_for "the UI" "$UI_URL"

    log "Stack is running (build $build_id)"
    printf 'UI:  %s\nAPI: %s\n' "$UI_URL" "${API_HEALTH_URL%/actuator/health}"
}

command_name="up"
build=true
run_tests=false
ui_env_file=".env"
rollback_target=""
start_ref=""
build_id=""
code_version=""
db_version=""

while (($# > 0)); do
    case "$1" in
        up | stop | logs | status | rollback | builds) command_name="$1" ;;
        --to) rollback_target="${2:-}"; shift ;;
        --tag) start_ref="${2:-}"; [[ -n "$start_ref" ]] || die "--tag needs a git tag or commit"; shift ;;
        --no-build) build=false ;;
        --tests) run_tests=true ;;
        --prod) ui_env_file=".env.production" ;;
        -h | --help) usage; exit 0 ;;
        *) usage >&2; exit 2 ;;
    esac
    shift
done

case "$command_name" in
    up) cmd_up ;;
    stop) compose stop ;;
    logs) compose logs -f ;;
    status) compose ps -a ;;
    builds) cmd_builds ;;
    rollback) cmd_rollback ;;
esac
