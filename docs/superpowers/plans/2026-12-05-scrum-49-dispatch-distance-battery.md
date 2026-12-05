# SCRUM-49 Distance and Battery Dispatch Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans.

**Goal:** Offer only orders the e-bike's battery can finish (BR18), nearest pick-up first among equally urgent.
**Spec:** `docs/superpowers/specs/2026-12-05-scrum-49-dispatch-distance-battery-design.md`

## Global Constraints
- BR18 is a calculation rule: tests first, at its boundary values (12 % / 11 % for 5.0 km at 0.5 km/% and 20 %).
- Schema only via V19. Gherkin `@SCRUM-49 @US6.3`, scenarios `@BR18`. Commits `feat(SCRUM-49): …`.

## Review Focus
1. Bike with no telemetry position yet (fresh unlock): falls back to the start station, not (0,0).
2. `waiting()` and `offer()` agree: never count an order that would not be offered.
3. Rules update with invalid range values (0 or negative km/%, negative margin) → 400.
4. Battery below the reserve for every order → no offer, 204, not an error.
5. Ordering stays stable for same delivery time and same distance (creation order).

### Task 1: BR18 calculation — `orders/domain/BatteryRange` + `BatteryRangeTest` (boundaries, margin 0, zero battery).
### Task 2: Rules — `OrderRules` (+2 fields, validation, defaults), entity, controller request, V19; tests in `OrderRulesTest`/`RulesControllerTest`.
### Task 3: Positions and dispatch — V19 vendor coordinates; `CourierBikes.bikeInUse`, `VendorPositions`; `DispatchService` filter and ranking; `DispatchServiceTest` cases; adapters.
### Task 4: Acceptance — `propostas.feature` + steps; full `mvn clean verify`.
### Task 5: Frontend — rules panel fields for the two values; `RulesPanel.test.tsx`.
