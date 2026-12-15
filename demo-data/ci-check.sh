#!/usr/bin/env bash
# Checks demo-data/load.sh against a real stack (CI "stack" job; also runs on a local stack):
#  1. a k6 account never gets a synthetic history;
#  2. the manager's KPIs show deliveries, rentals and closed tickets;
#  3. a re-run replaces the history (same counts) and also removes the real rows tied to it (a tip and
#     a problem report on a synthetic order, a real payout run that paid one), while a real order
#     paid in that run stays, unpaid again.
#
#   COMPOSE_PROJECT_NAME=cantinago demo-data/ci-check.sh http://localhost [demo password]
set -euo pipefail
base="${1:?usage: $0 BASE_URL [DEMO_PASSWORD]}"
password="${2:-cantinago}"
here=$(cd "$(dirname "$0")" && pwd)
project="${COMPOSE_PROJECT_NAME:-cantinago}"
db=$(docker ps -q --filter "label=com.docker.compose.project=$project" --filter "label=com.docker.compose.service=db")
q() { docker exec -i "$db" psql -U cantinago -d cantinago -v ON_ERROR_STOP=1 -tAq -c "$1"; }
fail() { echo "FAIL: $*" >&2; exit 1; }
# Both loads end at the same instant, so the same seed must give the same history.
end=$(date -u +%Y-%m-%dT%H:%M:%S+00:00)

k6=$(q "INSERT INTO users (name, email) VALUES ('k6 courier', 'k6-1-courier-1@ua.test')
        ON CONFLICT DO NOTHING RETURNING id")
k6=${k6:-$(q "SELECT id FROM users WHERE email = 'k6-1-courier-1@ua.test'")}
q "INSERT INTO user_roles (user_id, role) VALUES ($k6, 'COURIER') ON CONFLICT DO NOTHING"

"$here/load.sh" --end "$end"
counts() {
  q "SELECT (SELECT count(*) FROM orders WHERE demo_data) || '/' || (SELECT count(*) FROM rentals WHERE demo_data)
       || '/' || (SELECT count(*) FROM tickets WHERE demo_data) || '/' || (SELECT count(*) FROM charges WHERE demo_data)
       || '/' || (SELECT count(*) FROM payout_runs WHERE demo_data)"
}
first=$(counts)
[ "$(q "SELECT count(*) FROM orders WHERE demo_data AND (courier_id = $k6 OR customer_id = $k6)")" = 0 ] \
  || fail "a k6 account got synthetic orders"
[ "$(q "SELECT count(*) FROM rentals WHERE demo_data AND courier_id = $k6")" = 0 ] \
  || fail "a k6 account got synthetic rentals"
echo "k6 account left out"

login() {
  curl -fs -H 'Content-Type: application/json' -d "{\"email\":\"$1\",\"password\":\"$password\"}" \
    "$base/api/auth/login" | python3 -c 'import json, sys; print(json.load(sys.stdin)["token"])'
}
# What the demo users see must load: the application reads the synthetic rows like its own.
ok() {
  local code
  code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $(login "$1")" "$base$2")
  [ "$code" = 200 ] || fail "$1 GET $2 answered $code"
}
customer=$(q "SELECT u.email FROM users u JOIN orders o ON o.customer_id = u.id WHERE o.demo_data
              GROUP BY u.email ORDER BY count(*) DESC, u.email LIMIT 1")
courier=$(q "SELECT u.email FROM users u JOIN orders o ON o.courier_id = u.id WHERE o.demo_data
             GROUP BY u.email ORDER BY count(*) DESC, u.email LIMIT 1")
ok "$customer" /api/orders
ok "$courier" /api/earnings
ok "$courier" /api/payouts/me
ok marta@ua.test /api/payouts
echo "demo users' pages load ($customer, $courier, marta@ua.test)"

month=$(date -u -d '14 days ago' +%Y-%m)
token=$(login marta@ua.test)
curl -fs -H "Authorization: Bearer $token" "$base/api/kpis?month=$month" | python3 -c '
import json, sys
k = json.load(sys.stdin)
got = (k["service"]["deliveries"], k["fleet"]["rentals"], k["fleet"]["ticketsClosed"])
print("KPIs of", k["month"], "deliveries/rentals/closed tickets:", got)
sys.exit(0 if all(n > 0 for n in got) else "FAIL: empty KPIs")'

# Real use of the synthetic history: a tip and a problem report on a synthetic order, and a real
# payout run that paid it together with a real order. The real order is from January 2020, the week
# of that run: inside the snapshot's six weeks its courier would be busy, the second history would
# differ and the counts could not be compared.
order=$(q "SELECT id FROM orders o WHERE demo_data AND status = 'DELIVERED'
           AND NOT EXISTS (SELECT 1 FROM charges c WHERE c.order_id = o.id AND c.type = 'TIP') ORDER BY id LIMIT 1")
q "INSERT INTO charges (type, amount, status, order_id, created_at) VALUES ('TIP', 1.00, 'ACCEPTED', $order, now())"
q "INSERT INTO problem_reports (order_id, customer_id, description, refund_amount, status, reported_at)
   SELECT id, customer_id, 'CI: faltava a bebida', 0.60, 'PENDING', now() FROM orders WHERE id = $order"
real=$(q "INSERT INTO orders (customer_id, vendor_id, vendor_name, status, location_kind, building_id, building_name,
            room, address, latitude, longitude, deliver_at, created_at, items_total, delivery_fee, tip, payment_method,
            delivery_code, pickup_token, courier_id, ready_at, assigned_at, picked_up_at, delivered_at)
          SELECT customer_id, vendor_id, vendor_name, status, location_kind, building_id, building_name, room, address,
            latitude, longitude, deliver_at + s, created_at + s, items_total, delivery_fee, tip, payment_method,
            delivery_code, 'ci-real-order', courier_id, ready_at + s, assigned_at + s, picked_up_at + s, delivered_at + s
          FROM orders, LATERAL (SELECT TIMESTAMPTZ '2020-01-08 12:00Z' - deliver_at AS s) shift WHERE id = $order
          RETURNING id")
q "WITH r AS (INSERT INTO payout_runs (period_kind, period_start, period_end, generated_at, generated_by)
                VALUES ('WEEK', DATE '2020-01-06', DATE '2020-01-12', now(),
                        (SELECT user_id FROM user_roles WHERE role = 'MANAGER' LIMIT 1)) RETURNING id),
        p AS (INSERT INTO courier_payouts (run_id, courier_id, deliveries, fees, tips, total)
                SELECT r.id, o.courier_id, 2, 3.00, 0.00, 3.00 FROM r, orders o WHERE o.id = $order RETURNING id)
   UPDATE orders SET payout_id = p.id FROM p WHERE orders.id IN ($order, $real)"

"$here/load.sh" --end "$end"
second=$(counts)
[ "$first" = "$second" ] || fail "re-run changed the counts: $first then $second"
[ "$(q "SELECT count(*) FROM charges WHERE order_id = $order")" = 0 ] || fail "real tip left behind"
[ "$(q "SELECT count(*) FROM problem_reports WHERE order_id = $order")" = 0 ] || fail "problem report left behind"
[ "$(q "SELECT count(*) FROM payout_runs WHERE period_start = DATE '2020-01-06'")" = 0 ] \
  || fail "real payout run of synthetic orders left behind"
[ "$(q "SELECT count(*) FROM orders WHERE id = $real AND payout_id IS NULL AND NOT demo_data")" = 1 ] \
  || fail "the real order should stay, unpaid again"
q "DELETE FROM orders WHERE id = $real"
echo "re-run replaced the history ($second) and removed the real rows tied to it"

# A real delivery left unpaid in a past week keeps that week free of synthetic runs, so the manager
# can still pay it weekly.
week=$(q "SELECT period_start FROM payout_runs WHERE demo_data ORDER BY period_start DESC LIMIT 1")
unpaid=$(q "INSERT INTO orders (customer_id, vendor_id, vendor_name, status, location_kind, building_id, building_name,
              room, address, latitude, longitude, deliver_at, created_at, items_total, delivery_fee, tip, payment_method,
              delivery_code, pickup_token, courier_id, ready_at, assigned_at, picked_up_at, delivered_at)
            SELECT customer_id, vendor_id, vendor_name, status, location_kind, building_id, building_name, room, address,
              latitude, longitude, deliver_at, created_at, items_total, delivery_fee, tip, payment_method, delivery_code,
              'ci-unpaid-order', courier_id, ready_at, assigned_at, picked_up_at, delivered_at
            FROM orders WHERE demo_data AND status = 'DELIVERED' AND payout_id IN
              (SELECT cp.id FROM courier_payouts cp JOIN payout_runs r ON r.id = cp.run_id WHERE r.period_start = '$week')
            ORDER BY id LIMIT 1 RETURNING id")
"$here/load.sh" --end "$end" > /dev/null
[ "$(q "SELECT count(*) FROM payout_runs WHERE period_start = '$week'")" = 0 ] \
  || fail "the week $week of a real unpaid delivery got a synthetic payout run"
q "DELETE FROM orders WHERE id = $unpaid"
echo "week $week with a real unpaid delivery left payable"
