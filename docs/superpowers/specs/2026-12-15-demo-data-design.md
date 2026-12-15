# Demo data (D4): four weeks of synthetic history — design

## Intent

The Product Specs promise (D4): "O ambiente de produção é carregado com dados representativos,
gerados por script com dados sintéticos. Inclui quatro semanas de histórico de usos, pedidos e
tickets, para que os KPIs e os dashboards tenham conteúdo desde o primeiro deploy." It is also the
class checkpoint item "MVP with representative data".

**Why now:** the presentation is on Friday 2026-12-18 and the demo video is recorded before it
(Wednesday or Thursday). The data is **mainly for the demo**: dashboards and histories must look
alive and believable on screen. Nobody checks exact KPI values against it.

## Goals

- Four weeks of history ending at the moment the script runs: rentals (with deposit, refund and
  overtime charges), food orders (lines, courier, timestamps, charges, tips, ratings, a few incidents
  and cancellations), maintenance tickets (closed, mostly within SLA) and weekly courier payouts.
- Realistic variety: lunch and dinner peaks, quieter weekends, some late deliveries, some
  cancellations, a few overtimes, a couple of SLA breaches, mostly good ratings with a few low ones.
- Uses the existing demo accounts (`*@ua.test`: 15 couriers, 40 customers, 2 technicians,
  managers), so logging in as any of them in the demo shows their own history.
- Values follow the business rules (BR4 deposit/refund, BR5 overtime, BR9 SLA deadline, BR13 delivery
  fee), using the rule values stored in the database (`usage_rules`, `order_rules`), not constants.
- **Re-runnable:** each run deletes the synthetic history of the previous run and generates it again,
  ending "now". So it can be run right before recording the video. It does not touch real data, with
  one exception decided by the user: real rows that only exist because of the synthetic history (a
  tip, refund or problem report on a generated order, a payout run that paid generated orders) are
  deleted with it, since they mean nothing once the history is regenerated.
- Runs on the server for `test` or `production`, by hand, from GitHub Actions.

## Non-goals

- Exact, predictable KPI values (it is for the demo, not for checking).
- Telemetry history, reservations history, e-bike moves, problem reports, courier applications,
  courier availability/free time: not needed for the dashboards in the demo.
- Changing the current state of the fleet (e-bike status, battery, station) or of any account.
- Running automatically on deploy.

## Anti-goals (failure even if it "works")

- Anything on screen that contradicts the rules (wrong overtime, deposit not refunded, delivery fee
  wrong, a delivery before its order was created).
- Deleting or altering non-synthetic rows on a re-run, other than the rows tied to synthetic ones
  described in Goals (and, for real orders that were paid in such a payout run, `payout_id` set back
  to NULL so they can be paid again).
- Leaving the database half-loaded (it must be all or nothing).
- Breaking the app's invariants: an active rental/reservation/open ticket left behind, two rentals of
  one courier or one e-bike overlapping in time, an order counted as both delivered and cancelled.
- Strangers in the demo: the history belongs to the seeded demo accounts.

## Constraints

- Schema changes only through a new Flyway migration; never edit an applied one. JPA runs with
  `ddl-auto: validate`, which tolerates extra columns not mapped by entities.
- KPIs read: `orders` (`ready_at`→`delivered_at` for delivery time, `created_at` and `status` for
  orders and cancellations), `rentals` (`started_at`/`ended_at`, per day in Lisbon time), `tickets`
  (`closed_at`, `sla_deadline`, `opened_at`). KPIs are per calendar month (Lisbon), up to now.
- Partial unique indexes: one ACTIVE rental/reservation per courier and per e-bike, one non-CLOSED
  ticket per e-bike, one charge per (rental, type) and (order, type), unique `pickup_token`,
  `payout_runs` unique per (period_kind, period_start). `delivery_code` is only checked to be 4 digits.
- BR16: orders only on weekdays (`ServiceHours.isServiceDay`); `product_days` has MONDAY–FRIDAY only.
  `vendor_hours` (canteens lunch and dinner 19:00–21:00, bars no dinner) and `vendor_order_hours` are
  checked against `deliver_at`.
- `cd.yml` deploys the migration; `workflow_dispatch` only offers workflows present on `main`.
- With the UA VPN on, only the server reaches the database; the script runs on the server through the
  self-hosted runner, like `k6/cleanup.sh`. `production` only accepts runs from `main` and tags.
- Test data is synthetic; no real personal data.

## Approaches

- **A. Python generator, writes straight into the database (chosen by the user).** Builds the
  history in memory, computes values with the same rules as the backend (reading the rule values from
  the database), inserts it all in one transaction. Fast to build and to run, easy to tune. Cost: the
  rule formulas are copied into Python; a future change to BR5/BR13 in Java will not follow.
- B. Java seeder inside the backend driving the real services with a clock in the past. Right by
  construction, but the services' side effects (gateway, telemetry, expiry jobs, e-bike state) make
  driving four weeks fragile; not realistic by Friday.
- C. Pure SQL with `generate_series`. No new language, but rhythms, randomness and rules in plain SQL
  are hard to read and tune. Worse than A except for having no Python.

## Design (decided)

### Marker: new migration

`V27__demo_data_marker.sql` adds `demo_data BOOLEAN NOT NULL DEFAULT FALSE` to `orders`, `charges`,
`rentals`, `tickets` and `payout_runs` (order lines and courier payouts go with their parent through
`ON DELETE CASCADE`). The app never sets it, so everything real stays `FALSE`.

### Generator: pure, testable

`demo-data/generate.py` (Python 3, standard library only). Input: a JSON snapshot of what it needs
from the database (rule values, demo accounts by role with ids, vendors with hours, coordinates and
products with prices and weekdays, buildings with rooms, e-bike ids/codes, station ids), the end
instant (default: now) and a random seed (default: fixed, so a run is reproducible; a `--seed` option
changes it). Output: one SQL script on stdout:

1. `BEGIN;`
2. delete the previous synthetic history and what hangs on it, in this order (every foreign key into
   these tables was checked: `charges.order_id`/`rental_id`, `problem_reports.order_id`,
   `orders.payout_id`; `order_lines`, `order_proposals`, `problem_report_lines` and `courier_payouts`
   cascade):
   1. payout runs that are synthetic or paid any synthetic order: first `payout_id = NULL` on the
      real orders they paid, then delete the runs (payouts cascade);
   2. `charges` that are synthetic or point at a synthetic order or rental;
   3. `problem_reports` on synthetic orders (lines cascade);
   4. `orders`, `rentals`, `tickets` `WHERE demo_data`.
   The script prints how many real rows tied to the synthetic history it removed, so it is visible;
3. the inserts, every row with `demo_data = TRUE`;
4. `COMMIT;`

Generated rows use explicit ids from their sequences (`nextval`) or `INSERT ... RETURNING` via CTEs —
builder's choice — but never fixed ids that could collide with real rows.

### What it generates (my calls on volume and shape; tunable constants at the top of the script)

Window: from the Monday four weeks before the end instant (00:00 Lisbon) to the end instant, so every
week before the current one is complete (my call: no partial first week left unpaid). Nothing in the
future; nothing left open. The generated history avoids real activity: the snapshot includes the busy
intervals of non-synthetic rentals, deliveries and tickets in the window (and any still active), and
the generator never schedules a courier or an e-bike on top of them (my call).

- **Orders:** weekdays only (BR16), about 45 a day (±30 %); none at weekends. About 70 % at lunch,
  the rest at dinner, with `deliver_at` inside the vendor's `vendor_hours` and `vendor_order_hours`
  (so dinner only at the two canteens). Products
  from that vendor, respecting `product_days` for daily-menu items; 1–3 lines. Location: mostly
  `CAMPUS` (building + room), about 15 % `ADDRESS` inside the service radius. `deliver_at` at least
  `min_lead_minutes` after `created_at`. Fee per BR13 (`campus_fee`/`address_fee`).
  - About 4 % `CANCELLED` (no courier, no delivery timestamps, ORDER charge then REFUND).
  - The rest `DELIVERED`: `ready_at` a little before `deliver_at`, `assigned_at`, `picked_up_at`,
    `delivered_at`; ready→delivered about 15 min on average, about 8 % noticeably late (after
    `deliver_at` + 10 min). A courier who is not on another delivery at that time.
  - About 60 % rated: 5★ 55 %, 4★ 30 %, 3★ 10 %, 1–2★ 5 %; a few with a short comment.
  - About 2 % with an incident `CUSTOMER_ABSENT`, closed the way the app does it
    (`Order.confirmByAssistance`): `incident_*` set, `assisted_by` an operator (`OPERATOR` role),
    `assistance_reason`, `assisted_at` = `delivered_at`. (My call; operators added to the snapshot.)
  - Charges: `ORDER` (items + fee), `TIP` on about 30 % (0.50–2.00 €), all `ACCEPTED`.
  - `payment_method` MBWAY or CARD; random `delivery_code` (4 digits) and unique `pickup_token`.
- **Rentals:** a courier's deliveries in a meal period are grouped into rentals that each start 5–15
  min before their first pickup and end after their last delivery; a group closes before it would
  exceed `max_rental_minutes` (120), except about 10 % of rentals that are allowed to run 1–40 min
  over (my call: keeps overtime rare and believable). Each on an e-bike not in use by anyone at that
  time, from and back to a station. Charges per BR4/BR5: `DEPOSIT` at start, `DEPOSIT_REFUND` at the
  end, `OVERTIME` when over the limit, with the same block rule as `Overtime.charge`. All `ENDED`.
  No rentals at weekends (there are no deliveries).
- **Tickets:** about one every two days, weekends included (faults do not follow BR16), on random e-bikes, never two at once on one e-bike. 20 %
  `CRITICAL`. `sla_deadline` per BR9 (`sla_normal_hours`/`sla_critical_hours`). All `CLOSED` by a
  technician, about 85 % within the deadline; sources mixed (OPERATOR, COURIER, TELEMETRY); short
  realistic descriptions and interventions.
- **Payouts:** one `WEEK` run per complete Monday–Sunday week inside the window that has no real
  payout run yet (weeks already paid for real are skipped, my call), generated by a manager on the
  following Monday, with one row per courier who delivered that week (fees + tips), and
  the week's delivered orders pointing at it (`payout_id`). The current, incomplete week stays unpaid.

### Running it

`demo-data/load.sh`, on the server, for a Compose project (`COMPOSE_PROJECT_NAME`, like
`k6/cleanup.sh`): finds the `db` container, exports the snapshot with `psql` (a fixed query, JSON
out), runs the generator (`docker run python:3.12-slim`, standard library only) and pipes the SQL into
`psql -v ON_ERROR_STOP=1`. Prints counts of what it inserted.

Manual workflow `.github/workflows/demo-data.yml`: input `environment` (`test`/`production`, default
`test`) and optional `seed`; runs on the self-hosted runner with that GitHub environment and
`COMPOSE_PROJECT_NAME` `cantinago-test` or `cantinago-prod`. `production` is therefore only possible
from `main` (environment rule). Before writing to production the workflow takes a `pg_dump` of the
database into the runner's work directory (kept on the VM, not uploaded), so a bad load can be undone.

### Tests

- Unit tests (`python -m unittest`, in a new CI job like the simulator's) on the generator with a
  fixed snapshot: rule values at their boundaries (overtime 0 at exactly the limit and one block one
  second over; fee per location kind; SLA deadline per severity), and invariants over a whole
  generated history: everything inside the window and not in the future; no overlapping rentals per
  courier or per e-bike; every delivered order has a courier and ordered timestamps
  (created ≤ ready ≤ picked up ≤ delivered); cancelled orders have no delivery data; at most one
  ticket open at a time per e-bike and all closed; every row marked `demo_data`.
- Against a real database: the CI `stack` job (Docker Compose) runs `load.sh` twice and then checks
  that `GET /api/kpis` (as the manager) shows deliveries, rentals and closed tickets, and that the
  second run left the same counts (re-run replaces, does not add). It reads the KPIs of an explicit
  month that has data (`?month=` of the window's last complete week), not the current month, which is
  empty in the first hours of a month. This also catches schema drift:
  if a migration changes a table the generator writes, CI goes red.

### Release (user's decision: before recording)

The video is recorded on an environment loaded by the workflow, so the work must reach `main` before
the recording (Wednesday or Thursday): PR into `dev` with a teammate's review, then a `dev` → `main`
release PR. Merging into `dev` deploys V27 to test; the release deploys it to production and makes
"Demo data" appear in Actions. Then: run it on `test`, check, run it on `production` right before
recording.

### Docs

README (how and when to run it, before recording the demo), AGENTS.md (command), Quality Manual is
updated by hand by the user if needed.

## Left to the builder

- SQL shape (CTEs with `RETURNING` vs `nextval` ids), exact description/comment texts, constants'
  exact values within the ranges above, structure of the Python module.
- The snapshot query, as long as it reads rules and reference data from the database.
