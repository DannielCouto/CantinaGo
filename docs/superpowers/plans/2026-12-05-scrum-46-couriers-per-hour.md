# SCRUM-46 Couriers per Hour Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans.

**Goal:** The manager sees, per weekday and hour, how many couriers are expected, with short hours marked.
**Spec:** `docs/superpowers/specs/2026-12-05-scrum-46-couriers-per-hour-design.md`

## Global Constraints
- V22; Gherkin `@SCRUM-46 @US5.3`; commits `feat(SCRUM-46): …`.

## Review Focus
1. Touching slots of one courier cover the hour across the join; two couriers each covering half do not.
2. A courier with two slots in the same hour is counted once.
3. Minimum 0 → nothing short; no couriers at all → every hour short.
4. Hours at the edges (08:00, 21:00–22:00) and slots ending 23:45.
5. Courier-only data is not exposed (no names, counts only).

### Task 1: `backoffice/CourierCoverage` + `CourierCoverageTest` (test-first).
### Task 2: Rules `minCouriersPerHour` (V22), tests in `OrderRulesTest`/`RulesControllerTest`.
### Task 3: `FreeTimeSource` + orders adapter; `CourierCoverageService`; endpoint in `KpiController`; tests; Gherkin.
### Task 4: Frontend `CourierCoveragePanel`; Vitest; App wiring.
