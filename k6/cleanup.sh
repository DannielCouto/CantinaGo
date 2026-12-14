#!/usr/bin/env bash
# Deletes what SLO1 and SLO3 leave in the database of the Compose stack of this machine: the accounts
# k6-<instant>-<role>-<n>@ua.test, their orders and their reservations. Safe to repeat.
#
# All or nothing: if anything else depends on those rows (a payment, a rental, a problem report), a
# foreign key stops the delete, nothing changes and the script fails.
set -euo pipefail
project="${COMPOSE_PROJECT_NAME:-cantinago}"
db=$(docker ps -q --filter "label=com.docker.compose.project=$project" --filter "label=com.docker.compose.service=db")
if [ -z "$db" ]; then
  echo "no running database in the Compose project $project" >&2
  exit 1
fi
docker exec -i "$db" psql -U cantinago -d cantinago -v ON_ERROR_STOP=1 <<'SQL'
BEGIN;
CREATE TEMP TABLE k6 ON COMMIT DROP AS
  SELECT id FROM users WHERE email ~ '^k6-[0-9]+-(courier|customer)-[0-9]+@ua\.test$';
-- A test that stopped half way can leave a reservation active: give its e-bike back first (BR6).
UPDATE ebikes SET status = 'AVAILABLE' WHERE status = 'RESERVED' AND id IN
  (SELECT ebike_id FROM reservations WHERE status = 'ACTIVE' AND courier_id IN (SELECT id FROM k6));
DELETE FROM reservations WHERE courier_id IN (SELECT id FROM k6);
DELETE FROM orders WHERE customer_id IN (SELECT id FROM k6);
DELETE FROM users WHERE id IN (SELECT id FROM k6);
COMMIT;
SQL
