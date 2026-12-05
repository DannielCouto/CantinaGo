# SCRUM-45 (US5.2) — Indicar os tempos livres na semana: design

**Intent.** "Como estafeta, quero indicar os meus tempos livres na semana, para que a app não me proponha
turnos durante as aulas." Feeds SCRUM-46 (couriers expected per hour).

**Approved (2026-12-05):** free time is a plan only; it does not block offers (offers depend on the SCRUM-44
switch). Weekly slots (day of week, start, end); overlapping or invalid slots are refused.

## Approaches

1. **Replace the whole week at once (PUT a list of slots)** — chosen. One request, validated as a whole
   (no overlaps inside the week), simple to edit in a form; matches "indicar os meus tempos livres na semana".
2. One resource per slot (POST/DELETE). More requests and partial states while editing.
3. A day × hour grid of booleans. Can't express 13:30–15:00 and is heavy on a phone.

## Design

- **Data (V21):** `courier_free_time` (courier, day of week 1–7, start, end; CHECK start < end).
- **Rules:** start before end, same day (no slot past midnight), times on the quarter hour, at most 20
  slots; slots of one day must not overlap (touching, e.g. 10:00–12:00 and 12:00–14:00, is allowed).
  Invalid → 400 problem detail naming the day.
- **API (COURIER):** `GET /api/couriers/me/free-time` → slots by day and start;
  `PUT /api/couriers/me/free-time` with `[{day: "MONDAY", start: "14:00", end: "18:00"}]` → the saved week.
- **For SCRUM-46:** `FreeTimeService.all()` returns every courier's slots.
- **Frontend:** "Tempos livres" tab in the courier space: list per day, add (day, start, end), remove, save.
- **Gherkin** `tempos-livres.feature` (`@SCRUM-45 @US5.2`).
