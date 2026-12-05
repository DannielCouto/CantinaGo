# SCRUM-59 Courier Payouts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans.

**Goal:** The manager generates weekly or monthly payouts (fee + tip, BR14) once per period; couriers see theirs.
**Spec:** `docs/superpowers/specs/2026-12-05-scrum-59-courier-payouts-design.md`

## Global Constraints
- Lisbon calendar (`CatalogService.LISBON`), injected Clock. Schema via V20. Gherkin `@SCRUM-59 @US9.3`, `@BR14`.
- Errors RFC 9457: 409 period already generated, 400 misaligned or unfinished period.

## Review Focus
1. Delivery at 23:30 Lisbon on the last day (UTC next/previous day) falls in the right period.
2. A delivery already paid by a weekly run is not paid again by the monthly run.
3. Two managers generating the same period at once: one 201, one 409 (unique index), never two runs.
4. Courier with no deliveries: no payout row; empty period still recorded.
5. Courier sees only their own payouts.

### Task 1: Period — `orders/domain/PayoutPeriod` (kind, start → end, alignment, isOver) + `PayoutPeriodTest` (test-first).
### Task 2: Generation — V20, entities `PayoutRun`/`CourierPayout`, `Order.payout_id`, `PayoutService.generate/runs/mine`; `PayoutServiceTest`.
### Task 3: API — `PayoutController` (POST/GET `/api/payouts`, GET `/api/payouts/me`), `PayoutControllerTest`; Gherkin `pagamentos.feature` + steps.
### Task 4: Frontend — `PayoutsPanel` (management, manager/admin) and payouts list in Ganhos; Vitest.
