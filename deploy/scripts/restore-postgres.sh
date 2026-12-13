#!/usr/bin/env sh
set -eu

# 用法：./restore-postgres.sh <备份文件>
if [ "$#" -ne 1 ]; then
  echo "usage: $0 <dump-file>" >&2
  exit 1
fi

DUMP_FILE="$1"
# shellcheck disable=SC1091
. "$(dirname "$0")/../.env"

docker compose -f "$(dirname "$0")/../docker-compose.yml" exec -T postgres \
  pg_restore -U "$DB_USERNAME" -d "$DB_NAME" --clean --if-exists < "$DUMP_FILE"

echo "restore finished from $DUMP_FILE"
