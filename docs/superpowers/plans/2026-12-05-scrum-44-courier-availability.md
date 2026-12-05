# SCRUM-44 Courier Availability Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Couriers switch availability on/off; only available couriers get order offers.

**Architecture:** A `courier_availability` table owned by the orders module; `DispatchService` gates
`offer()`/`waiting()` on it and withdraws the live proposal when a courier switches off. REST on
`DeliveryController`; a switch in `DeliveriesPanel`.

**Tech Stack:** Spring Boot 4 / JPA / Flyway / PostgreSQL; React + Vitest.

**Spec:** `docs/superpowers/specs/2026-12-05-scrum-44-courier-availability-design.md`

## Global Constraints

- Code/commits in English, Gherkin in Portuguese with `@SCRUM-44 @US5.1`; Conventional Commits `feat(SCRUM-44): …`.
- Schema only via new migration V18. Time via injected `Clock`. No attribution lines in commits.

## Review Focus

1. Switching off while a proposal is live: the order must be offered to another courier at once.
2. Switching off while carrying orders: they stay assigned and can be delivered.
3. Switching on twice / off when never on: idempotent, no error.
4. A courier with no row (never switched): treated as unavailable everywhere (offer, waiting).
5. Frontend: a slow availability response after toggling must not leave the switch showing the old state.

---

### Task 1: Persistence and dispatch gating

**Files:** Create `db/migration/V18__courier_availability.sql`, `orders/domain/CourierAvailability.java`,
`orders/domain/CourierAvailabilityRepository.java`. Modify `orders/DispatchService.java`,
`orders/domain/Proposal.java` (`withdraw()`). Test `orders/DispatchServiceTest.java`.

**Interfaces — Produces:** `DispatchService.availability(long): CourierAvailability` (transient
unavailable when no row), `DispatchService.setAvailable(long, boolean): CourierAvailability`;
`CourierAvailability.isAvailable()`, `getChangedAt()` (null when never switched).

- [ ] Tests first (DispatchServiceTest, availability mocked on by default for TIAGO):
  `unavailableCourierGetsNoOffer`, `unavailableCourierSeesNoWaitingOrders`,
  `neverSwitchedCourierIsUnavailable`, `switchingOffWithdrawsTheLiveProposal` (status EXPIRED, order
  offered to another courier), `switchingOffKeepsAcceptedOrders`, `switchingOnRecordsTheTime`.
- [ ] Run: `mvn -q test -Dtest=DispatchServiceTest` → FAIL (no such methods).
- [ ] Implement; run → PASS. Commit `feat(SCRUM-44): only available couriers get order offers`.

### Task 2: REST API

**Files:** Modify `orders/api/DeliveryController.java`; test `orders/api/DeliveryControllerTest.java`.

- [ ] Tests: `availabilityDefaultsToOff` (GET → `available:false`, `changedAt:null`),
  `courierSwitchesOn` (PUT → 200, `available:true`), `putWithoutBodyIs400`,
  `customerCannotSwitch` (403), `anonymousIs401`.
- [ ] Run → FAIL; implement `GET`/`PUT /api/couriers/me/availability`; run → PASS. Commit.

### Task 3: Acceptance and integration

**Files:** Create `features/disponibilidade.feature`, `acceptance/AvailabilitySteps.java`; modify
`acceptance/DispatchSteps.java` (unlock also switches on), `acceptance/ScenarioReset.java` (clear table),
`acceptance/CourierApplicationSteps.java` if its offer check needs it.

- [ ] Write the feature (3 scenarios from the spec) → run CucumberIT → FAIL on undefined steps.
- [ ] Steps; run full `mvn -q clean verify` → PASS (all scenarios, ITs). Commit.

### Task 4: Frontend switch

**Files:** Modify `frontend/src/api.ts` (`fetchAvailability`, `setAvailability`, `Availability`),
`frontend/src/DeliveriesPanel.tsx`; tests `frontend/src/DeliveriesPanel.test.tsx`.

- [ ] Tests: shows the switch off and does not ask for offers or waiting count; switching on calls PUT
  and starts asking; switching off stops asking and keeps orders in hand; a failed PUT shows the error
  and the switch reverts.
- [ ] Run `npm test` → FAIL; implement; `npm test` and `npm run lint` → PASS. Commit.
