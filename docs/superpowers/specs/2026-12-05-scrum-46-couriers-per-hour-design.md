# SCRUM-46 (US5.3) — Ver quantos estafetas estão previstos por hora: design

**Intent.** "Como administradora, quero ver quantos estafetas estão previstos por hora, para saber quando
faltam pessoas." Scenario C5: the manager sees "as horas com falta de estafetas" in the indicators.

**Approved (2026-12-05):** a day × hour grid counting couriers whose free time (SCRUM-45) covers each
hour; hours below a configurable minimum (default 2, in the delivery rules) are highlighted; in the KPI area.

## Approaches

1. **Count couriers whose free time covers the whole hour** — chosen. A courier free 14:30–15:30 is not
   counted at 14:00 or 15:00: never shows more people than there are, so shortages are not hidden.
2. Count any overlap with the hour. Overstates: a courier free 14:45–15:00 would fill 14:00.
3. Weighted by minutes. Harder to read ("1,5 estafetas").

## Design

- **Coverage (pure, test-first):** per courier and day, touching slots are merged (10:00–11:30 + 11:30–13:00
  covers 11:00–12:00); hours 08:00–22:00 (starts 8…21), Monday to Sunday; a cell is short when its count is
  below the minimum.
- **Rules (V22):** `order_rules.min_couriers_per_hour` (default 2, ≥ 0), in `GET/PUT /api/rules/orders`.
- **Modules:** `backoffice.FreeTimeSource` (courier slots), implemented in `orders` over `FreeTimeService.all()`.
- **API:** `GET /api/kpis/couriers-per-hour` (MANAGER, ADMIN) →
  `{minimum, hours: [8…21], days: [{day: "MONDAY", counts: [...]}]}`.
- **Frontend:** "Estafetas previstos por hora" panel after the indicators (manager or admin): table day ×
  hour, short cells marked (class and text "em falta" for screen readers), a count of short hours.
- **Gherkin** `estafetas-por-hora.feature` (`@SCRUM-46 @US5.3`).
