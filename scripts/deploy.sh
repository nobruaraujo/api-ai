#!/usr/bin/env bash
# Deploys a published image on the VPS: deploy.sh <full commit SHA>
# Over SSH the key is locked to this script and the SHA arrives in SSH_ORIGINAL_COMMAND.
# If the new version does not become healthy, the previous one is started again.
set -euo pipefail

IMAGE=ghcr.io/nobruaraujo/api-ai
CONTAINER=api-ai-app
BACKUP_DIR=${BACKUP_DIR:-$HOME/backups/pre-deploy}
KEEP_BACKUPS=10
FAILURE_LOG_DIR=${FAILURE_LOG_DIR:-$HOME/logs/failed-deploy}
KEEP_FAILURE_LOGS=10

compose() { docker compose -f docker-compose.prod.yaml "$@"; }
start_app() { APP_TAG=$1 compose up -d --no-deps --no-build --wait --wait-timeout 180 app; }

save_tag() {
  if grep -q '^APP_TAG=' .env; then
    sed -i "s/^APP_TAG=.*/APP_TAG=$1/" .env
  else
    printf '\nAPP_TAG=%s\n' "$1" >> .env
  fi
}

# Removes all but the newest $3 files matching $2 in directory $1.
prune() {
  find "$1" -name "$2" -printf '%T@ %p\n' | sort -rn | tail -n +$(($3 + 1)) | cut -d' ' -f2- | xargs -r -d '\n' rm -f
}

# Saves the application log of a failed version in a file only the deploy user can read. Prints its path.
# Each step is checked because set -e does not apply where this is called.
save_failure_log() {
  local file
  (umask 077; mkdir -p "$FAILURE_LOG_DIR") || return 1
  file="$FAILURE_LOG_DIR/$(date +%Y%m%d_%H%M%S)_${1:0:12}.log"
  if ! (umask 077; compose logs --no-color --tail 500 app > "$file" 2>&1); then
    rm -f "$file"
    return 1
  fi
  prune "$FAILURE_LOG_DIR" '*.log' "$KEEP_FAILURE_LOGS" || true
  printf '%s\n' "$file"
}

# Everything lives in main() so bash has read the whole file before git updates it.
main() {
  local sha=${SSH_ORIGINAL_COMMAND:-${1:-}}
  [[ $sha =~ ^[0-9a-f]{40}$ ]] || { echo "usage: deploy.sh <full commit SHA>" >&2; exit 2; }

  cd "$(dirname "$(readlink -f "$0")")/.."
  exec 9> "$HOME/.api-ai-deploy.lock"
  flock -n 9 || { echo "another deploy is running" >&2; exit 1; }

  echo "==> Updating compose files"
  git fetch -q origin main
  git merge -q --ff-only origin/main

  echo "==> Pulling $IMAGE:$sha"
  APP_TAG=$sha compose pull -q app

  local current previous
  current=$(docker inspect -f '{{.Config.Image}}' "$CONTAINER")
  if [[ $current == "$IMAGE":* ]]; then
    previous=${current##*:}
  else
    # First deploy from the registry: keep the image that was built on the VPS.
    previous=pre-registry
    docker tag "$(docker inspect -f '{{.Image}}' "$CONTAINER")" "$IMAGE:$previous"
  fi

  # Hibernate changes the schema on startup, so take a dump first.
  echo "==> Backing up the database"
  local backup
  (umask 077; mkdir -p "$BACKUP_DIR")
  backup="$BACKUP_DIR/$(date +%Y%m%d_%H%M%S).sql.gz"
  # shellcheck disable=SC2016  # expanded inside the container
  if ! (umask 077; compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' < /dev/null | gzip > "$backup"); then
    rm -f "$backup"
    echo "backup failed, nothing was deployed" >&2
    exit 1
  fi

  echo "==> Starting $sha (previous: $previous)"
  if ! start_app "$sha"; then
    echo "==> New version is not healthy" >&2
    local failure_log
    if failure_log=$(save_failure_log "$sha"); then
      echo "Application log saved on the server: $failure_log" >&2
    else
      echo "Could not save the application log" >&2
    fi
    echo "==> Rolling back to $previous" >&2
    start_app "$previous" || echo "ROLLBACK FAILED, the app may be down" >&2
    echo "Schema changes are not undone. Backup: $backup" >&2
    exit 1
  fi
  save_tag "$sha"

  # Keep the current and previous images here; older ones remain in the registry.
  docker image ls "$IMAGE" --format '{{.Tag}}' | while read -r tag; do
    [[ $tag == "$sha" || $tag == "$previous" ]] || docker image rm "$IMAGE:$tag" > /dev/null || true
  done
  prune "$BACKUP_DIR" '*.sql.gz' "$KEEP_BACKUPS"

  echo "==> Deployed $sha"
}

main "$@"
exit
