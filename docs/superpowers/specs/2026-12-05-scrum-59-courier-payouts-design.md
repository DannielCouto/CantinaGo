# SCRUM-59 (US9.3) — Gerar os pagamentos dos estafetas: design

**Intent.** "Como administradora, quero gerar os pagamentos mensais/semanais dos estafetas, para pagar a
tempo e sem erros." Scenario C5: at the end of the month Marta (manager) generates the payouts and Tiago sees
the month's total with tips in the app. Out of scope (Product Specs §1): transferring money — US9.3
computes the amounts, it does not transfer them.

**Approved (2026-12-05):** week or month (Lisbon calendar); one payout per courier = fee + tip of the
deliveries completed in the period (BR14, 100 %); persisted; never generated twice for the same period;
no money moves; the manager sees a list; the courier sees theirs in Ganhos.

## Approaches

1. **Payout runs + one payout per courier, each delivery marked with the payout that paid it** — chosen.
   "Sem erros": a delivery is paid exactly once even when weekly and monthly runs overlap, and a period
   cannot be generated twice (unique period).
2. Compute on read from the orders (no table). Nothing to show "already paid", amounts change if an order
   is corrected later, and nothing stops paying twice.
3. Payout rows only, unique per courier and period. Weekly + monthly runs would pay the same delivery twice.

## Design

- **Data (V20, stacked on SCRUM-49):** `payout_runs` (period `WEEK`/`MONTH`, first and last day, generated at/by; unique on
  period + first day); `courier_payouts` (run, courier, deliveries, fees, tips, total); `orders.payout_id`
  (nullable FK) set on every delivery a payout covers.
- **Periods:** a week runs Monday–Sunday, a month from the 1st; only periods already over (last day before
  today in Lisbon) can be generated — paying an open period would leave out its last deliveries.
- **Generate:** delivered orders with `delivered_at` inside the period (Lisbon days) and no payout yet,
  grouped by courier; couriers with nothing get no payout; an empty run is still recorded.
- **API:** `POST /api/payouts {period, start}` (MANAGER, ADMIN) → 201 with the run; 409 if the period was
  generated; 400 if `start` is not a Monday / 1st, or the period is not over. `GET /api/payouts` (MANAGER,
  ADMIN) → runs, newest first, with courier names. `GET /api/payouts/me` (COURIER) → the courier's payouts.
- **Frontend:** "Pagamentos aos estafetas" panel in the management space (manager or admin): period,
  start, "Gerar pagamentos", then the runs with one row per courier. In Ganhos, a "Pagamentos" list.
- **Gherkin** `pagamentos.feature` (`@SCRUM-59 @US9.3`, `@BR14` where amounts are checked).

## Left to the builder

Names; the module is `orders` (payouts come from deliveries, next to US9.1 earnings).
