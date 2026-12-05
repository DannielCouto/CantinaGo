# SCRUM-49 (US6.3) — Propor pedidos por distância e bateria: design

**Intent.** "Como sistema, quero propor pedidos tendo em conta a distância e a bateria da e-bike, para que
as entregas sejam rápidas e possíveis." Builds on SCRUM-44 (stacked on its branch).

**Approved (2026-12-05):** new rule **BR18**; delivery time stays the first criterion, distance breaks ties.

## Approaches

1. **Filter by battery range, then rank by delivery time, distance, creation** — chosen. Never offers an
   order the bike cannot finish ("possíveis"); among equally urgent orders, the nearest pick-up first
   ("rápidas"); never delays an order about to be late.
2. Rank by a weighted score of urgency and distance. Harder to explain and test, and an urgent far order
   can lose to a near one.
3. Nearest first. Late orders starve.

## Design

- **BR18:** an order is offered only if the e-bike's battery covers the trip with a margin:
  `trip × (100 + margin) / 100 ≤ battery × kmPerPercent`, trip = bike → point of sale → delivery address
  (haversine). Initial values: **0.5 km per % of battery, 20 % margin**. For a 5.0 km trip: 12 % offers
  (6.0 ≤ 6.0), 11 % does not (5.5 < 6.0). Pure function `BatteryRange.canComplete`, written test-first.
- **Rules:** `OrderRules` gains `kmPerBatteryPercent` and `rangeMarginPercent` (migration V19 adds the two
  `order_rules` columns); editable in the rules panel like the others.
- **Positions:** migration V19 adds `latitude`/`longitude` to `vendors` and seeds the four points of sale.
  The bike is where telemetry last put it, else at the station where the use started, else at the campus
  centre; a point of sale without coordinates counts as the campus centre.
- **Dispatch:** `CourierBikes.bikeInUse(courierId)` returns type, battery and position. `offer()` and
  `waiting()` use the same candidate list: ready, not taken, not refused, within BR18; ordered by delivery
  time, then distance bike → point of sale, then creation.
- **Gherkin:** `propostas.feature` (`@SCRUM-49 @US6.3`): BR18 outline at 12 % / 11 % for a 5 km trip;
  equal delivery times → the nearer point of sale first; an earlier delivery time beats a nearer one.

## Left to the builder

Names; where the vendor position lookup lives (an interface in `orders`, adapter over `catalog`).
