#!/usr/bin/env bash
# Runs k6 scripts, in order, against the Compose stack of this machine, from inside its network.
# Usage: ADMIN_PASSWORD=... k6/run.sh slo4-station-ebikes slo2-telemetry
# Every script runs even when an earlier one fails; exits with 1 if any failed.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
project="${COMPOSE_PROJECT_NAME:-cantinago}"
status=0
for script in "$@"; do
  echo "::group::$script"
  docker run --rm --user "$(id -u)" --network "${project}_default" \
    -e BASE_URL=http://frontend -e ADMIN_PASSWORD -e HOLD -v "$PWD:/scripts" -w /scripts \
    grafana/k6:2.3.0 run --quiet --no-usage-report "$script.js" || status=1
  echo "::endgroup::"
done
if [ "$status" -ne 0 ]; then
  echo "::error::A k6 test failed (SLO not met, or not measurable): see the k6 output above."
fi
exit "$status"
