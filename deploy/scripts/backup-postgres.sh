#!/usr/bin/env sh
set -eu

# 用法：./backup-postgres.sh [输出目录]
BACKUP_DIR="${1:-./backups}"
TIMESTAMP="$(date +%Y%m%dT%H%M%S)"
mkdir -p "$BACKUP_DIR"

# shellcheck disable=SC1091
. "$(dirname "$0")/../.env"

docker compose -f "$(dirname "$0")/../docker-compose.yml" exec -T postgres \
  pg_dump -U "$DB_USERNAME" -d "$DB_NAME" -Fc \
  > "$BACKUP_DIR/teamflow-$TIMESTAMP.dump"

echo "backup written to $BACKUP_DIR/teamflow-$TIMESTAMP.dump"
