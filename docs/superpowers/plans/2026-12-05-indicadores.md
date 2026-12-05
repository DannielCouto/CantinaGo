# Painel de indicadores Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `GET /api/kpis?month=YYYY-MM` (MANAGER) and an "Indicadores" panel in the Gestão space with the service (US11.1) and fleet (US11.3) KPIs for a month.

**Architecture:** The `backoffice` package owns the KPI contracts (records + four source interfaces) and a `KpiService` that composes them; `orders`, `rentals`, `maintenance` and `fleet` each implement one source as a `@Component`. `backoffice` imports nothing from the other modules (they already depend on it), so there is no package cycle.

**Tech Stack:** Spring Boot 4 / Java 21, Spring Data JPA, JUnit 5 + Mockito + AssertJ, Testcontainers, Cucumber (pt); React + TS, Vitest + Testing Library.

**Spec:** `docs/superpowers/specs/2026-12-05-indicadores-design.md`

## Global Constraints

- Branch `feature/SCRUM-585-kpi-dashboard`, PR into `dev`. Commits: Conventional Commits with the story key (`SCRUM-585` for fleet and shared work, `SCRUM-63` for service-only work), no Claude attribution.
- Code, identifiers, comments in English; Gherkin in Portuguese (`# language: pt`); UI copy in Portuguese.
- Time via the injected `java.time.Clock`; calendar zone `CatalogService.LISBON` (`Europe/Lisbon`).
- Period: `[start of month in Lisbon, min(start of next month, now))`. Future month or bad format → 400 problem details.
- Rates in `[0,1]`; averages and rates are `null` when their denominator is 0.
- No new Flyway migration (no schema change).
- Every Gherkin scenario gets the story tag on the feature; scenario Xray keys come in a follow-up PR (AGENTS.md).

## Review Focus

1. A rental that started in November and ended in December: only its December minutes count, and it is not a December "use". → Task 3 test `rentalAcrossMonthStartIsClipped`.
2. A ticket closed exactly at its deadline is within SLA; one minute later is late (BR9, same rule as `Ticket.isOverdueAt`). → Task 4 tests.
3. The current month: the period ends at "now", so utilisation and per-day lists do not include future days. → Task 1 test `currentMonthEndsNow`, Task 3 test `perDayCoversEveryDayOfThePeriod`.
4. A month with no data returns nulls, not division by zero or NaN, and the panel shows "—". → Task 1 test `emptyMonthHasNullRates`, Task 7 test.
5. A manager's panel when `/api/kpis` fails (e.g. 404 in the Spaces test stub) shows an error instead of crashing the Gestão space. → Task 7 test.

---

### Task 1: KPI contracts, composer and endpoint (backoffice)

**Files:**
- Create in `backend/src/main/java/pt/ua/cantinago/backoffice/`: `DeliveryStats.java`, `DeliveryStatsSource.java`, `RentalStats.java`, `DailyCount.java`, `RentalStatsSource.java`, `RepairStats.java`, `LateTicket.java`, `RepairStatsSource.java`, `FleetStats.java`, `FleetStatsSource.java`, `Kpis.java`, `KpiService.java`, `FutureMonthException.java`
- Create: `backend/src/main/java/pt/ua/cantinago/backoffice/api/KpiController.java`
- Test: `backend/src/test/java/pt/ua/cantinago/backoffice/KpiServiceTest.java`, `backend/src/test/java/pt/ua/cantinago/backoffice/api/KpiControllerTest.java`

**Interfaces (Produces):**
```java
public record DeliveryStats(long deliveries, Double averageDeliveryMinutes, long ordersCreated, long cancelled) {}
public interface DeliveryStatsSource { DeliveryStats deliveryStats(Instant from, Instant to); }
public record DailyCount(LocalDate date, long count) {}
public record RentalStats(long rentals, long minutesInUse, List<DailyCount> perDay) {}
public interface RentalStatsSource { RentalStats rentalStats(Instant from, Instant to, ZoneId zone); }
public record LateTicket(long id, String ebikeCode, String severity, Instant openedAt, Instant slaDeadline, Instant closedAt) {}
public record RepairStats(long ticketsClosed, long ticketsWithinSla, Double averageRepairMinutes, Long maxRepairMinutes, List<LateTicket> lateTickets) {}
public interface RepairStatsSource { RepairStats repairStats(Instant from, Instant to); }
public record FleetStats(long ebikes, long availableNow) {}
public interface FleetStatsSource { FleetStats fleetStats(); }

public record Kpis(YearMonth month, Instant from, Instant to, Service service, Fleet fleet) {
    public record Service(long deliveries, Double averageDeliveryMinutes, long ordersCreated, long cancelled, Double cancellationRate) {}
    public record Fleet(long ebikes, long availableNow, Double availabilityNow, Double utilisation,
                        long rentals, List<DailyCount> rentalsPerDay,
                        long ticketsClosed, long ticketsWithinSla, Double slaCompliance,
                        Double averageRepairMinutes, Long maxRepairMinutes, List<LateTicket> lateTickets) {}
}
// KpiService(DeliveryStatsSource, RentalStatsSource, RepairStatsSource, FleetStatsSource, Clock)
public Kpis kpis(YearMonth month); // null → current Lisbon month
```
`utilisation = minutesInUse / (ebikes × minutes(from,to))`, `availabilityNow = availableNow / ebikes`, `cancellationRate = cancelled / ordersCreated`, `slaCompliance = ticketsWithinSla / ticketsClosed`; each `null` when its denominator is 0. `FutureMonthException extends ErrorResponseException` (400, detail "Month 2027-01 is in the future"), like the existing exceptions.

Controller: `GET /api/kpis`, `@PreAuthorize("hasRole('MANAGER')")`, `@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month`, returns `Kpis` as JSON (dates ISO).

- [ ] **Step 1: Write the failing tests** in `KpiServiceTest` with hand-written stub sources (lambdas) and `Clock.fixed(Instant.parse("2026-12-20T18:00:00Z"), UTC)`:
  - `currentMonthEndsNow`: `kpis(null)` → `month == 2026-12`, `from == 2026-12-01T00:00:00Z` (Lisbon is UTC in winter), `to == 2026-12-20T18:00:00Z`; the sources receive exactly that `from`/`to` and zone `Europe/Lisbon`.
  - `pastMonthCoversTheWholeMonth`: `kpis(2026-11)` → `from 2026-11-01T00:00:00Z`, `to 2026-12-01T00:00:00Z`.
  - `futureMonthIsRefused`: `kpis(2027-01)` throws `FutureMonthException`.
  - `ratesAreComputed`: delivery `(2, 15.0, 4, 1)`, rental `(3, 600, [...])`, repair `(4, 3, 120.0, 300L, [])`, fleet `(10, 8)`, month 2026-11 (43 200 min) → `cancellationRate 0.25`, `slaCompliance 0.75`, `availabilityNow 0.8`, `utilisation` `600 / (10 × 43200)` within 1e-9.
  - `emptyMonthHasNullRates`: all zero counts → `cancellationRate`, `slaCompliance`, `availabilityNow`, `utilisation`, averages are `null`.
- [ ] **Step 2: Run** `cd backend && mvn -q test -Dtest=KpiServiceTest` → FAIL (classes missing).
- [ ] **Step 3: Implement** the records, interfaces, `FutureMonthException`, `KpiService`.
- [ ] **Step 4: Run** the same → PASS.
- [ ] **Step 5: Write the failing tests** in `KpiControllerTest` (`@WebMvcTest(KpiController.class)`, `@Import({SecurityConfig.class, ClockConfig.class})`, `@MockitoBean KpiService`), pattern of `RulesControllerTest`:
  - `managerGetsTheKpis`: ROLE_MANAGER, `?month=2026-12` → 200, `$.month == "2026-12"`, `$.service.deliveries`, `$.fleet.lateTickets[0].ebikeCode`, `$.fleet.rentalsPerDay[0].date == "2026-12-01"`; `verify(kpis).kpis(YearMonth.of(2026, 12))`.
  - `withoutMonthUsesCurrent`: no param → `verify(kpis).kpis(null)`.
  - `otherRolesAreForbidden`: ROLE_OPERATOR → 403.
  - `anonymousIsUnauthorized`: no jwt → 401.
  - `badMonthIsBadRequest`: `?month=dezembro` → 400.
  - `futureMonthIsBadRequest`: service throws `FutureMonthException` → 400 with `application/problem+json`.
- [ ] **Step 6: Run** `mvn -q test -Dtest=KpiControllerTest` → FAIL; **implement** `KpiController`; run → PASS.
- [ ] **Step 7: Commit** `feat(SCRUM-585): compose the manager's KPIs for a month`

### Task 2: Delivery stats (orders, US11.1)

**Files:**
- Modify: `backend/src/main/java/pt/ua/cantinago/orders/domain/OrderRepository.java`
- Create: `backend/src/main/java/pt/ua/cantinago/orders/OrderDeliveryStats.java` (`@Component implements DeliveryStatsSource`)
- Test: `backend/src/test/java/pt/ua/cantinago/orders/OrderDeliveryStatsTest.java`

**Interfaces:** Consumes `DeliveryStatsSource`, `DeliveryStats` (Task 1). Repository additions:
`List<Order> findByDeliveredAtGreaterThanEqualAndDeliveredAtLessThan(Instant from, Instant to)`,
`long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to)`,
`long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus status, Instant from, Instant to)`.

- [ ] **Step 1: Failing tests** (mock repository; orders from `OrderFixtures.order(DELIVERED)` with `readyAt`/`deliveredAt` set by `ReflectionTestUtils`):
  - `averageIsFromReadyToDelivered`: two deliveries of 10 and 20 min → `deliveries 2`, `averageDeliveryMinutes 15.0`.
  - `deliveryWithoutReadyTimeIsCountedButNotAveraged`: one with `readyAt null` + one of 12 min → `deliveries 2`, average `12.0`.
  - `noDeliveriesMeansNullAverage`.
  - `cancellationsAreCountedOverOrdersCreatedInThePeriod`: counts 4 created, 1 cancelled → `ordersCreated 4`, `cancelled 1`; verify the repository was asked with `OrderStatus.CANCELLED` and the same `from`/`to`.
- [ ] **Step 2: Run** `mvn -q test -Dtest=OrderDeliveryStatsTest` → FAIL.
- [ ] **Step 3: Implement** the repository methods and `OrderDeliveryStats`.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(SCRUM-63): delivery and cancellation stats for the KPIs`

### Task 3: Rental stats (rentals, US11.3)

**Files:**
- Modify: `backend/src/main/java/pt/ua/cantinago/rentals/domain/RentalRepository.java`
- Create: `backend/src/main/java/pt/ua/cantinago/rentals/RentalUsageStats.java` (`@Component implements RentalStatsSource`)
- Test: `backend/src/test/java/pt/ua/cantinago/rentals/RentalUsageStatsTest.java`

**Interfaces:** Consumes `RentalStatsSource`, `RentalStats`, `DailyCount`. Repository addition:
```java
@Query("select r from Rental r where r.status <> pt.ua.cantinago.rentals.domain.RentalStatus.CANCELLED"
     + " and r.startedAt < :to and (r.endedAt is null or r.endedAt > :from)")
List<Rental> findOverlapping(Instant from, Instant to);
```
Rules: cancelled rentals (US7.2, cancelled at no cost) count for nothing. `minutesInUse` = sum over overlapping rentals of `[max(startedAt, from), min(endedAt ?? to, to))` in whole minutes (sum seconds, then floor ÷ 60). `rentals` and `perDay` count only rentals with `startedAt` in `[from, to)`, by `startedAt` date in `zone`; `perDay` has one entry for each date from `from`'s date to `to.minusNanos(1)`'s date, ascending, 0 where none.

- [ ] **Step 1: Failing tests** (mock repository; `new Rental(courier, ebike, code, station, startedAt, 120)` then `end(...)`):
  - `minutesInUseSumsTheRentals`: 30 min + 45 min, both inside → `minutesInUse 75`, `rentals 2`.
  - `rentalAcrossMonthStartIsClipped`: started 2026-11-30T23:40Z, ended 2026-12-01T00:20Z, period December → `minutesInUse 20`, `rentals 0`.
  - `activeRentalCountsUntilTheEndOfThePeriod`: started 20 min before `to`, still active → `minutesInUse 20`, `rentals 1`.
  - `perDayCoversEveryDayOfThePeriod`: period 2026-12-01T00:00Z → 2026-12-03T10:00Z, rentals on 1 Dec (×2) and 3 Dec → `[(12-01,2),(12-02,0),(12-03,1)]`.
  - `perDayUsesTheLisbonCalendar`: a rental at 2026-07-01T23:30Z (00:30 on 2 July in Lisbon, summer) is counted on `2026-07-02`.
- [ ] **Step 2: Run** `mvn -q test -Dtest=RentalUsageStatsTest` → FAIL.
- [ ] **Step 3: Implement** `findOverlapping` and `RentalUsageStats`.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(SCRUM-585): rental usage stats for the fleet KPIs`

### Task 4: Repair and SLA stats (maintenance, US11.3, BR9)

**Files:**
- Modify: `backend/src/main/java/pt/ua/cantinago/maintenance/domain/TicketRepository.java`
- Create: `backend/src/main/java/pt/ua/cantinago/maintenance/TicketRepairStats.java` (`@Component implements RepairStatsSource`)
- Test: `backend/src/test/java/pt/ua/cantinago/maintenance/TicketRepairStatsTest.java`

**Interfaces:** Consumes `RepairStatsSource`, `RepairStats`, `LateTicket`. Repository addition:
`List<Ticket> findByClosedAtGreaterThanEqualAndClosedAtLessThan(Instant from, Instant to)`.
Rules: within SLA ⇔ `!closedAt.isAfter(slaDeadline)` (reuse `Ticket.isOverdueAt(closedAt)` negated). Repair minutes from `Ticket.repairTime()`; average as double, max as whole minutes. `lateTickets`: CRITICAL first, then by delay (`closedAt − slaDeadline`) descending; `severity` as the enum name.

- [ ] **Step 1: Failing tests** (`Ticket.open(...)` with 24 h / 4 h SLA, then `close(...)`; ids via `ReflectionTestUtils`):
  - `ticketClosedAtTheDeadlineIsWithinSla`: critical opened 10:00, closed 14:00 → `ticketsWithinSla 1`, `lateTickets` empty.
  - `ticketClosedAMinuteLateIsLate`: closed 14:01 → `ticketsWithinSla 0`, one `LateTicket` with that code and `"CRITICAL"`.
  - `repairTimeAverageAndMax`: repairs of 60, 120 and 300 min → `averageRepairMinutes 160.0`, `maxRepairMinutes 300`, `ticketsClosed 3`.
  - `lateTicketsCriticalFirstThenMostLate`: normal 3 h late, critical 1 h late, critical 2 h late → order: critical 2 h, critical 1 h, normal.
  - `noTicketsMeansNullAverages`.
- [ ] **Step 2: Run** `mvn -q test -Dtest=TicketRepairStatsTest` → FAIL.
- [ ] **Step 3: Implement**.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(SCRUM-585): repair time and SLA compliance for the fleet KPIs`

### Task 5: Fleet availability (fleet, US11.3)

**Files:**
- Modify: `backend/src/main/java/pt/ua/cantinago/fleet/domain/EBikeRepository.java`
- Create: `backend/src/main/java/pt/ua/cantinago/fleet/FleetAvailabilityStats.java` (`@Component implements FleetStatsSource`)
- Test: `backend/src/test/java/pt/ua/cantinago/fleet/FleetAvailabilityStatsTest.java`

**Interfaces:** Repository additions `long countByStatusNot(EBikeStatus status)`, `long countByStatusNotIn(Collection<EBikeStatus> statuses)`. `ebikes` = not RETIRED; `availableNow` = not in {RETIRED, MAINTENANCE}.

- [ ] **Step 1: Failing test** `countsExcludeRetiredAndMaintenance`: stubs `countByStatusNot(RETIRED) → 20`, `countByStatusNotIn({RETIRED, MAINTENANCE}) → 17` → `FleetStats(20, 17)`; verify the exact arguments.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(SCRUM-585): fleet availability for the KPIs`

### Task 6: Integration and acceptance

**Files:**
- Create: `backend/src/test/java/pt/ua/cantinago/backoffice/KpiIT.java`
- Create: `backend/src/test/java/pt/ua/cantinago/acceptance/KpiSteps.java`
- Create: `backend/src/test/resources/features/indicadores-servico.feature`, `indicadores-frota.feature`

**Interfaces:** Consumes `KpiService.kpis(YearMonth)` and the four sources through Spring.

- [ ] **Step 1: Write `KpiIT`** (`@SpringBootTest(properties = {"cantinago.mqtt.enabled=false"})`, `@Testcontainers`, PostgreSQL `@ServiceConnection` as in `ReservationConcurrencyIT`; `@AfterEach` deletes the rows it inserted). Insert through the repositories (entities built with `OrderFixtures`, `Rental`, `Ticket.open`, fields set with `ReflectionTestUtils` where needed), then call `kpis(2026-11)`:
  - `kpisComeFromTheDatabase`: November has 2 delivered orders (10 and 20 min), 1 cancelled, 1 paid; 1 rental of 30 min on seeded e-bike; 1 critical ticket closed 1 min late → `service.deliveries 2`, `averageDeliveryMinutes 15.0`, `cancellationRate 0.25`, `fleet.rentals 1`, `slaCompliance 0.0`, one late ticket; an order delivered on 2026-12-01 is not counted.
  - Run `mvn -q verify -Dit.test=KpiIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → PASS (the repository queries are exercised here for the first time; on failure fix the query, not the test).
- [ ] **Step 2: Write the features** (Portuguese, `# language: pt`):
  - `indicadores-servico.feature`, `@SCRUM-63 @US11.1`, `Funcionalidade: Indicadores do serviço`:
    - `Cenário: A gestora vê as entregas, o tempo médio e a taxa de cancelamento do mês` — `Dado que hoje é "2026-12-20T18:00:00Z"`; `E que em dezembro houve os pedidos:` table `| estado | pronto | entregue |` with DELIVERED 12:00→12:10, DELIVERED 12:00→12:20, CANCELLED, PAID; `E que "marta@ua.test" entrou na aplicação`; `Quando consulta os indicadores de "2026-12"`; `Então vê 2 entregas com um tempo médio de 15 minutos`; `E vê uma taxa de cancelamento de 25 %`.
    - `Cenário: Só a gestora vê os indicadores` — `Dado que "joao@ua.test" entrou na aplicação` (operator); `Quando consulta os indicadores de "2026-12"`; `Então o pedido é recusado por falta de permissão` (reuse the existing 403 step if one exists, else add it to `KpiSteps`).
  - `indicadores-frota.feature`, `@SCRUM-585 @US11.3`, `Funcionalidade: Indicadores da frota`:
    - `@BR9 Cenário: Um ticket crítico fechado depois do prazo conta contra o SLA` — tickets: critical EB-01 opened 10:00 closed 15:00 (4 h SLA), normal EB-02 opened 10:00 closed 12:00, both in December; → `Então o cumprimento do SLA é de 50 %` and `E o ticket da e-bike "EB-01" aparece fora do SLA`.
    - `Cenário: A gestora vê os usos por dia` — rentals: two on 2026-12-02, one on 2026-12-05; `Quando consulta os indicadores de "2026-12"`; `Então vê 3 usos no mês` and `E no dia "2026-12-02" houve 2 usos`.
- [ ] **Step 3: Run** `mvn -q verify -Dit.test=CucumberIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dcucumber.filter.tags="@SCRUM-63 or @SCRUM-585"` → FAIL (undefined steps).
- [ ] **Step 4: Implement `KpiSteps`**: `que hoje é {string}` → `TestClock.setTo` (reuse if a step exists); inserts through repositories (`ScenarioReset` already deletes orders, rentals and tickets after each scenario); `consulta os indicadores de {string}` → `GET /api/kpis?month=...` via `Api.asCurrent`, `api.remember(status, body)`; assertions read `api.lastBody()`.
- [ ] **Step 5: Run** the same → PASS. Mutation check: temporarily make `TicketRepairStats` treat "at the deadline" as late, or drop the CANCELLED count → the matching scenario fails; revert.
- [ ] **Step 6: Commit** `test(SCRUM-585): KPI integration test and acceptance scenarios`

### Task 7: "Indicadores" panel (frontend)

**Files:**
- Modify: `frontend/src/api.ts` (types `Kpis`, `DailyCount`, `LateTicket`; `fetchKpis(token: string, month: string): Promise<Kpis>` → `GET /api/kpis?month=${month}`)
- Create: `frontend/src/KpiPanel.tsx`, `frontend/src/KpiPanel.test.tsx`
- Modify: `frontend/src/App.tsx` (`{manager && <KpiPanel token={token} />}` as the first line of `ManagementSpace`), `frontend/src/Spaces.test.tsx`

**Copy (exact):** `<section aria-label="Indicadores">`, `<h2>Indicadores</h2>`, month input label `Mês` (`type="month"`, default and `max` = current local month `YYYY-MM`). Block headings `Serviço` and `Frota`. Cards (label → value): `Entregas` → `2`; `Tempo médio de entrega` → `15 min`; `Taxa de cancelamento` → `25 %`; `Utilização da frota` → `12 %`; `Disponibilidade agora` → `17 de 20 (85 %)`; `Usos no mês` → `61`; `Tempo médio de reparação` → `3 h 10 min` (≥ 60 min shown as `H h M min`); `Cumprimento do SLA` → `8 de 9 (89 %)`. Percentages rounded to integers, `null` → `—`. `Usos por dia`: a list (`aria-label="Usos por dia"`) with one item per day, text `2 dez: 4`, bar width proportional to the max. Table `Tickets fora do SLA` (`E-bike`, `Gravidade`, `Prazo`, `Fechado`); `CRITICAL` → `Crítico`, `NORMAL` → `Normal`; no late tickets → `Todos os tickets cumpriram o SLA.` Load error → `Não foi possível carregar os indicadores.`

- [ ] **Step 1: Failing tests** in `KpiPanel.test.tsx` (stub `fetch` like `RulesPanel.test.tsx`):
  - `shows the service and fleet KPIs for the current month`: asserts the request URL has the current month and the card texts above.
  - `shows a dash when a rate has no data`: `cancellationRate: null` → `Taxa de cancelamento` card shows `—`.
  - `lists the tickets that missed the SLA, critical in Portuguese`.
  - `loads another month when the manager picks it`: change `Mês` to `2026-11` → a request with `month=2026-11`.
  - `shows an error when the KPIs cannot be loaded`: 500 → error text.
- [ ] **Step 2: Run** `cd frontend && npx vitest run src/KpiPanel.test.tsx` → FAIL.
- [ ] **Step 3: Implement** `fetchKpis` and `KpiPanel` (functional component with hooks; reuse existing CSS classes; add minimal CSS for the bars in `index.css`).
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5:** In `Spaces.test.tsx`, extend `shows the service manager the courier applications to decide` or add `shows the service manager the KPIs (SCRUM-585)`: MANAGER → `findByRole('region', { name: 'Indicadores' })`; an OPERATOR does not get it. Run → FAIL, wire `App.tsx`, run → PASS.
- [ ] **Step 6: Run** `npm test && npm run lint && npm run build` → all green.
- [ ] **Step 7: Commit** `feat(SCRUM-585): Indicadores panel for the service manager`

### Task 8: Full verification and cleanup

- [ ] **Step 1:** `cd backend && mvn verify` → BUILD SUCCESS (unit, IT, Cucumber); `cd frontend && npm test && npm run lint` → green.
- [ ] **Step 2:** Delete `docs/superpowers/specs/2026-12-05-indicadores-design.md` and this plan (user's request), commit `chore(SCRUM-585): remove design notes`.
