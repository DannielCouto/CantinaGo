#!/usr/bin/env bash
# Loads four weeks of synthetic history (SCRUM-1286, D4) into the database of a Compose stack of this
# machine, replacing the one loaded before. All or nothing: one transaction.
#
#   COMPOSE_PROJECT_NAME=cantinago-test demo-data/load.sh [--seed N] [--end ISO-8601]
#
# A re-run also deletes the real rows that only exist because of the previous synthetic history (a
# tip, refund or problem report on a synthetic order, a payout run that paid synthetic orders) and
# prints how many. Needs Docker only: the generator runs in python:3.12-slim.
set -euo pipefail
seed=42
end=""
while [ $# -gt 0 ]; do
  case "$1" in
    --seed) seed="${2:-}"; shift 2 ;;
    --end) end="${2:-}"; shift 2 ;;
    *) echo "usage: $0 [--seed N] [--end ISO-8601]" >&2; exit 2 ;;
  esac
done
if ! [[ "$seed" =~ ^[0-9]+$ ]]; then
  echo "--seed must be a whole number" >&2
  exit 2
fi
here=$(cd "$(dirname "$0")" && pwd)
project="${COMPOSE_PROJECT_NAME:-cantinago}"
db=$(docker ps -q --filter "label=com.docker.compose.project=$project" --filter "label=com.docker.compose.service=db")
if [ -z "$db" ]; then
  echo "no running database in the Compose project $project" >&2
  exit 1
fi
psql() { docker exec -i "$db" psql -U cantinago -d cantinago -v ON_ERROR_STOP=1 "$@"; }

snapshot=$(psql -At < "$here/snapshot.sql")
args=(--snapshot - --seed "$seed")
if [ -n "$end" ]; then
  args+=(--end "$end")
fi
sql=$(printf '%s' "$snapshot" | docker run --rm -i -e PYTHONDONTWRITEBYTECODE=1 -v "$here:/app:ro" \
  python:3.12-slim python3 /app/generate.py "${args[@]}")
printf '%s\n' "$sql" | psql -q
psql -c "SELECT
  (SELECT count(*) FROM orders WHERE demo_data) AS orders,
  (SELECT count(*) FROM rentals WHERE demo_data) AS rentals,
  (SELECT count(*) FROM tickets WHERE demo_data) AS tickets,
  (SELECT count(*) FROM charges WHERE demo_data) AS charges,
  (SELECT count(*) FROM payout_runs WHERE demo_data) AS payout_runs"
