# SCRUM-44 (US5.1) — Alternar disponibilidade: design

**Intent.** A courier switches "disponível" on and off so they only get order offers when they can
take them (US5.1, Should). It is the base for SCRUM-45, SCRUM-46 and SCRUM-49.

**Approved in conversation (2026-12-05):** order 44 → 49 → 59 → 45 → 46; free time (SCRUM-45) is a plan
only, so offers depend on this switch alone.

## Approaches

1. **Availability owned by dispatch (orders module)** — chosen. The switch exists to gate offers, and
   switching off must withdraw the courier's live proposal, both in `DispatchService`. No new
   cross-module interface.
2. Availability in `accounts` (column on `users`) with an interface read by dispatch. It matches the
   conceptual model ("Estafeta: disponível"), but switching off would need an event back to dispatch to
   withdraw the proposal. More moving parts, no benefit to the user.
3. Derive availability from having an e-bike in use. No switch at all; it contradicts the story.

## Design

- **Data:** migration `V18__courier_availability.sql`, table `courier_availability (courier_id PK →
  users ON DELETE CASCADE, available BOOLEAN NOT NULL, changed_at TIMESTAMPTZ NOT NULL)`. No row means
  unavailable: a newly approved courier gets no offers until they switch on.
- **Dispatch:** `DispatchService.availability(courierId)` and `setAvailable(courierId, boolean)`.
  - `offer()` returns nothing and `waiting()` returns 0 while unavailable. The BR8 bike check stays
    first, so its error is unchanged.
  - Switching off withdraws the courier's active proposal (status `EXPIRED`). The order is free for
    other couriers at once, and it can be offered again to the same courier later (unlike `REFUSED`).
  - Orders already accepted stay with the courier to deliver.
- **API (COURIER):** `GET /api/couriers/me/availability` and `PUT` with `{"available": true}` both
  return `{"available", "changedAt"}`; `changedAt` is null when the courier never switched.
- **Frontend:** a "Disponível para receber pedidos" switch at the top of the Entregas tab. While off, the
  panel neither asks for offers nor counts waiting orders, and says so; orders in hand are still shown.
- **Gherkin:** `disponibilidade.feature` (`@SCRUM-44 @US5.1`): off gets no offer; on gets it again;
  switching off frees a proposed order for other couriers. No BR applies.
- **Existing scenarios:** a courier who unlocks an e-bike in the dispatch steps also switches on, so
  the BR8 and BR17 scenarios keep failing for their own reason, not for availability.

## Left to the builder

Names, panel copy, test layout.
