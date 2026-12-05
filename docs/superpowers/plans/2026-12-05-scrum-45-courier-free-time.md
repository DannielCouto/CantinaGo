# SCRUM-45 Courier Free Time Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans.

**Goal:** Couriers keep a weekly list of free-time slots; overlapping or invalid ones are refused.
**Spec:** `docs/superpowers/specs/2026-12-05-scrum-45-courier-free-time-design.md`

## Global Constraints
- V21; Gherkin `@SCRUM-45 @US5.2`; commits `feat(SCRUM-45): …`; errors RFC 9457.

## Review Focus
1. Touching slots accepted, overlapping refused, also when given out of order.
2. Empty list clears the week.
3. A courier never reads or changes someone else's slots.
4. Times not on the quarter hour, end 00:00 / past midnight → 400.
5. Saving replaces atomically (a refused week leaves the old one).

### Task 1: `orders/domain/FreeTimeSlot` + `WeekPlan.validate` (test-first, `WeekPlanTest`).
### Task 2: V21, entity/repository, `FreeTimeService` (mine, replace, all), `FreeTimeServiceTest`.
### Task 3: API in `FreeTimeController` + `FreeTimeControllerTest`; Gherkin + steps.
### Task 4: Frontend `FreeTimePanel` tab; Vitest.
