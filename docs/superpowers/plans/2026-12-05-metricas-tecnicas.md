# Métricas técnicas (SCRUM-586) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `GET /api/kpis/technical` and a "Métricas técnicas" panel in Gestão with API latency, error rate and telemetry delay since the last backend start.

**Architecture:** In-memory counters in the `backoffice` module: a servlet filter feeds `ApiMetrics` per method + Spring route; `TelemetryHandler` feeds a `TelemetryLagRecorder` (telemetry module) that implements `backoffice.TelemetryLagSource`. Both use one fixed-bucket `LatencyHistogram`. A service composes them for the controller; a React panel polls every 10 s.

**Tech Stack:** Spring Boot 4 / Java 21, JUnit 5 + AssertJ + Mockito, Cucumber (pt), React + Vitest.

**Spec:** `docs/superpowers/specs/2026-12-05-metricas-tecnicas-design.md`

## Global Constraints

- Window: since the backend started, in memory only; no tables, no migration.
- Histogram bounds (ms): 1, 2, 5, 10, 25, 50, 100, 150, 200, 250, 300, 400, 500, 600, 800, 1000, 1500, 2000, 3000, 5000, 10000, plus overflow.
- SLO routes: `POST /api/reservations` 500 ms (SLO1), `POST /api/orders` 800 ms (SLO3), `GET /api/stations/{id}/ebikes` 300 ms (SLO4). Telemetry target 5000 ms (SLO2).
- Error rate = 5xx / total; 4xx is a separate count. Rates, means and p95 are `null` with no data.
- Not counted: `/actuator/**`, `/api/kpis/technical`. Requests without a Spring route (404, Security 401/403) count under path `outros`.
- Access: MANAGER or ADMIN; others 403, no token 401.
- Times from the injected `java.time.Clock` (never `Instant.now()`); request durations from `System.nanoTime()`.
- Code/comments English, UI text Portuguese, Gherkin `# language: pt`, Google Java Style. Commits `feat(SCRUM-586): …`, no Claude attribution.

## Review Focus

- Metrics are a singleton shared by every test in a Spring context (Cucumber, ITs): assertions must compare before/after deltas, never absolute counts. → Tasks 5 and 7 use deltas.
- A `@Component` servlet filter is picked up by all 10 `@WebMvcTest` slices and would break them for lack of an `ApiMetrics` bean. → Task 3 registers it through a `@Configuration` `FilterRegistrationBean`; Task 3 step 6 runs `mvn test` to prove the slices still start.
- An exception escaping the chain must still be counted (as 500) and rethrown. → Task 3 test `exceptionCountsAsServerErrorAndPropagates`.
- Concurrent requests: histogram counters must be thread-safe. → Task 1 test `recordsFromManyThreads`.
- A telemetry clock ahead of the server gives a negative delay: count as 0, never a negative max/mean. → Task 4 test `readingFromTheFutureCountsAsNoDelay`.

---

### Task 1: LatencyHistogram

**Files:**
- Create: `backend/src/main/java/pt/ua/cantinago/backoffice/metrics/LatencyHistogram.java`
- Test: `backend/src/test/java/pt/ua/cantinago/backoffice/metrics/LatencyHistogramTest.java`

**Interfaces:**
- Produces: `public final class LatencyHistogram` with `void record(Duration d)` (negative → zero), `long count()`, `Double meanMs()`, `Long p95Ms()`, `Double maxMs()`, `Double share(long limitMs)` (limit must be one of the bounds, else `IllegalArgumentException`); `static final long[] BOUNDS_MS`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void emptyHasNoStats()            // count 0; meanMs, p95Ms, maxMs, share(300) all null
@Test void exactlyOnTheBoundIsInside()  // record 300 ms → share(300) == 1.0
@Test void justAboveTheBoundIsOutside() // record 300 ms + 1 ns → share(300) == 0.0, share(400) == 1.0
@Test void p95WithNineteenOfTwentyFast()  // 19×10 ms, 1×900 ms → p95Ms == 10
@Test void p95WithEighteenOfTwentyFast()  // 18×10 ms, 2×900 ms → p95Ms == 1000
@Test void p95InTheOverflowIsTheMaxRoundedUp() // 1×12_345.2 ms → p95Ms == 12_346, maxMs == 12_345.2
@Test void meanAndMax()                 // 10 ms, 30 ms → meanMs == 20.0, maxMs == 30.0
@Test void negativeCountsAsZero()       // record(-5 s) → count 1, maxMs == 0.0, share(1) == 1.0
@Test void shareNeedsABound()           // share(301) throws IllegalArgumentException
@Test void recordsFromManyThreads()     // 8 threads × 10_000 records of 5 ms → count == 80_000, share(5) == 1.0
```

- [ ] **Step 2: Run, expect compilation failure** — `cd backend && mvn -q test -Dtest=LatencyHistogramTest`
- [ ] **Step 3: Implement** — one `LongAdder` per bucket (value in nanos ≤ bound×1_000_000 → that bucket), `LongAdder` total nanos, `AtomicLong` max nanos (`accumulateAndGet(Math::max)`). p95: smallest bucket whose cumulative count ≥ `ceil(0.95 × count)`; overflow bucket → `ceil(maxMs)`.
- [ ] **Step 4: Run, expect PASS**
- [ ] **Step 5: Commit** — `feat(SCRUM-586): latency histogram with SLO bucket bounds`

### Task 2: ApiMetrics and the response records

**Files:**
- Create: `backend/src/main/java/pt/ua/cantinago/backoffice/metrics/ApiMetrics.java`, `ApiStats.java`, `EndpointStats.java` (same package)
- Test: `backend/src/test/java/pt/ua/cantinago/backoffice/metrics/ApiMetricsTest.java`

**Interfaces:**
- Consumes: `LatencyHistogram` (Task 1).
- Produces:
  - `record ApiStats(long requests, long serverErrors, Double errorRate, long clientErrors, Long p95Ms, Double meanMs, Double maxMs, List<EndpointStats> endpoints)`
  - `record EndpointStats(String method, String path, long requests, long serverErrors, Double errorRate, Long p95Ms, Double meanMs, Double maxMs, Long sloMs, Double withinSlo)`
  - `@Component public class ApiMetrics` with `void record(String method, String route, int status, Duration d)` (`route == null` → `"outros"`) and `ApiStats snapshot()`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void sloRoutesAreAlwaysListedFirstEvenWithoutRequests()
    // fresh → endpoints are exactly POST /api/reservations (500), POST /api/orders (800),
    //   GET /api/stations/{id}/ebikes (300), in that order, requests 0, errorRate/p95Ms/withinSlo null
@Test void serverAndClientErrorsAreCountedApart()
    // GET /api/vendors: 200, 404, 409, 500, 503 → requests 5, serverErrors 2, errorRate 0.4, clientErrors 2
@Test void requestWithoutRouteCountsAsOutros()
    // record("GET", null, 401, 3 ms) → an endpoint GET "outros" with 1 request
@Test void withinSloOnlyOnSloRoutes()
    // POST /api/orders 800 ms and 801 ms → withinSlo 0.5, sloMs 800; GET /api/vendors → sloMs null, withinSlo null
@Test void otherRoutesByRequestsAtMostTen()
    // 12 other routes with 1..12 requests → after the 3 SLO routes, 10 routes, the one with 12 first, the ones with 1 and 2 absent
@Test void totalsAddUpAllRoutes()
    // 2 routes, 3 requests → requests 3, p95Ms/meanMs/maxMs over all three durations
```

- [ ] **Step 2: Run, expect compilation failure** — `mvn -q test -Dtest=ApiMetricsTest`
- [ ] **Step 3: Implement** — `ConcurrentHashMap<String, Route>` keyed `method + " " + path`; each `Route` has a `LatencyHistogram` and `LongAdder`s for 5xx/4xx; a global `LatencyHistogram` + adders for totals. SLO targets in a `static final Map<String, Long>` (LinkedHashMap, spec order).
- [ ] **Step 4: Run, expect PASS**
- [ ] **Step 5: Commit** — `feat(SCRUM-586): API request metrics per route`

### Task 3: ApiMetricsFilter and its registration

**Files:**
- Create: `backend/src/main/java/pt/ua/cantinago/backoffice/metrics/ApiMetricsFilter.java`, `ApiMetricsConfig.java`
- Test: `backend/src/test/java/pt/ua/cantinago/backoffice/metrics/ApiMetricsFilterTest.java`

**Interfaces:**
- Consumes: `ApiMetrics.record(...)` (Task 2).
- Produces: `public class ApiMetricsFilter extends OncePerRequestFilter` (constructor `ApiMetricsFilter(ApiMetrics)`), registered by `@Configuration ApiMetricsConfig` as `FilterRegistrationBean` with order `Ordered.HIGHEST_PRECEDENCE` and URL pattern `/api/*`, so it wraps Spring Security. Not a `@Component`.

- [ ] **Step 1: Write the failing tests** (`MockHttpServletRequest`/`Response`, `MockFilterChain` or lambda chain, real `ApiMetrics` with a fixed clock)

```java
@Test void recordsMethodRouteAndStatus()
    // chain sets request attribute HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE = "/api/stations/{id}/ebikes"
    // and status 200 for GET /api/stations/4/ebikes → that SLO route has 1 request
@Test void withoutRouteGoesToOutros()      // chain sets 401, no attribute → GET "outros" 1 request
@Test void ownEndpointIsNotCounted()       // GET /api/kpis/technical → snapshot().requests() == 0
@Test void exceptionCountsAsServerErrorAndPropagates()
    // chain throws ServletException → assertThatThrownBy(...) and serverErrors == 1
```

- [ ] **Step 2: Run, expect compilation failure** — `mvn -q test -Dtest=ApiMetricsFilterTest`
- [ ] **Step 3: Implement** — `shouldNotFilter` true for `/api/kpis/technical`; time with `System.nanoTime()` in try/finally; status 500 when the chain threw.
- [ ] **Step 4: Run, expect PASS**
- [ ] **Step 5: Run every unit test** — `mvn -q test`; expect all pass (the 10 `@WebMvcTest` slices must still start).
- [ ] **Step 6: Commit** — `feat(SCRUM-586): time every API request in a servlet filter`

### Task 4: Telemetry delay

**Files:**
- Create: `backend/src/main/java/pt/ua/cantinago/backoffice/metrics/TelemetryStats.java`, `TelemetryLagSource.java`
- Create: `backend/src/main/java/pt/ua/cantinago/telemetry/TelemetryLagRecorder.java`
- Modify: `backend/src/main/java/pt/ua/cantinago/telemetry/TelemetryHandler.java` (constructor gains `TelemetryLagRecorder lag`; after a valid reading with `timestamp`, `lag.record(reading.timestamp())`)
- Test: `backend/src/test/java/pt/ua/cantinago/telemetry/TelemetryLagRecorderTest.java`, modify `TelemetryHandlerTest.java`

**Interfaces:**
- Consumes: `LatencyHistogram` (Task 1).
- Produces: `record TelemetryStats(long readings, Long p95Ms, Double meanMs, Double maxMs, long sloMs, Double withinSlo, Instant lastReadingAt)`; `public interface TelemetryLagSource { TelemetryStats telemetryStats(); }`; `@Component public class TelemetryLagRecorder implements TelemetryLagSource` with `TelemetryLagRecorder(Clock)` and `void record(Instant readAt)` (delay = `clock.instant() − readAt`; `lastReadingAt` = `clock.instant()`).

- [ ] **Step 1: Write the failing tests**

```java
// TelemetryLagRecorderTest (fixed clock at NOW)
@Test void noReadingsNoStats()            // readings 0, p95Ms/meanMs/maxMs/withinSlo/lastReadingAt null, sloMs 5000
@Test void delayIsReceivedMinusRead()     // record(NOW − 2 s) → maxMs 2000.0, withinSlo 1.0, lastReadingAt NOW
@Test void fiveSecondsIsWithinSlo()       // record(NOW − 5 s) → withinSlo 1.0
@Test void overFiveSecondsIsNot()         // record(NOW − 5 s − 1 ms) → withinSlo 0.0
@Test void readingFromTheFutureCountsAsNoDelay() // record(NOW + 3 s) → maxMs 0.0, meanMs 0.0
// TelemetryHandlerTest
@Test void validReadingWithTimestampRecordsItsDelay()  // payload with "timestamp" → verify(lag).record(that instant)
@Test void readingWithoutTimestampRecordsNoDelay()     // verify(lag, never()).record(any())
@Test void invalidReadingRecordsNoDelay()              // battery 120 with timestamp → never
```

- [ ] **Step 2: Run, expect failures** — `mvn -q test -Dtest='TelemetryLagRecorderTest,TelemetryHandlerTest'`
- [ ] **Step 3: Implement** — record the delay for any valid reading (battery/code valid), whether or not the e-bike is known, before `applyTelemetry`.
- [ ] **Step 4: Run, expect PASS**
- [ ] **Step 5: Commit** — `feat(SCRUM-586): measure telemetry delay (SLO2)`

### Task 5: Endpoint, service and integration test

**Files:**
- Create: `backend/src/main/java/pt/ua/cantinago/backoffice/metrics/TechnicalMetrics.java`, `TechnicalMetricsService.java`
- Create: `backend/src/main/java/pt/ua/cantinago/backoffice/api/TechnicalMetricsController.java`
- Test: `backend/src/test/java/pt/ua/cantinago/backoffice/api/TechnicalMetricsControllerTest.java`, `backend/src/test/java/pt/ua/cantinago/backoffice/metrics/TechnicalMetricsIT.java`

**Interfaces:**
- Consumes: `ApiMetrics.snapshot()`, `TelemetryLagSource.telemetryStats()`.
- Produces: `record TechnicalMetrics(Instant since, Instant at, ApiStats api, TelemetryStats telemetry)`; `@Service TechnicalMetricsService(ApiMetrics, TelemetryLagSource, Clock)` with `TechnicalMetrics metrics()` (`since` = clock instant at construction); `GET /api/kpis/technical` → `TechnicalMetrics` JSON, `@PreAuthorize("hasAnyRole('MANAGER','ADMIN')")`.

- [ ] **Step 1: Write the failing tests**

```java
// TechnicalMetricsControllerTest (@WebMvcTest, @Import SecurityConfig + ClockConfig, @MockitoBean TechnicalMetricsService)
@Test void managerSeesTheMetrics()   // 200, $.since, $.api.endpoints[0].path == "/api/reservations", $.telemetry.sloMs == 5000
@Test void adminSeesTheMetrics()     // 200
@Test void customerIsForbidden()     // 403, service never called
@Test void withoutTokenIs401()
// TechnicalMetricsIT (@SpringBootTest RANDOM_PORT, Testcontainers PostgreSQL, mqtt disabled, RestClient)
@Test void requestsAreCountedByRouteThroughTheRealFilter()
    // before = service.metrics(); GET /api/stations/{first id}/ebikes twice; GET /api/kpis (no token → 401) once
    // after: SLO4 route +2, "outros" (GET) +1, total requests +3 (the metrics calls themselves add nothing)
@Test void actuatorIsNotCounted()    // GET /actuator/health → total unchanged
```

- [ ] **Step 2: Run, expect compilation failure** — `mvn -q test -Dtest=TechnicalMetricsControllerTest`
- [ ] **Step 3: Implement** the record, service and controller.
- [ ] **Step 4: Run** — `mvn -q test -Dtest=TechnicalMetricsControllerTest` then `mvn -q verify -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=TechnicalMetricsIT`; expect PASS.
- [ ] **Step 5: Commit** — `feat(SCRUM-586): technical metrics endpoint for the manager and admin`

### Task 6: Acceptance scenarios

**Files:**
- Create: `backend/src/test/resources/features/metricas-tecnicas.feature`, `backend/src/test/java/pt/ua/cantinago/acceptance/TechnicalMetricsSteps.java`

**Interfaces:**
- Consumes: existing steps `que {string} entrou na aplicação`, `o pedido é recusado com o estado {int}`; `Api`, `TestClock`, the MQTT publish pattern in `FleetSteps.simulatorSendsReading`.

- [ ] **Step 1: Write the feature** (tags: feature `@SCRUM-586 @US11.4`; no Xray keys yet)

```gherkin
# language: pt
@SCRUM-586 @US11.4
Funcionalidade: Métricas técnicas da plataforma

  Cenário: A gestora vê os pedidos à API com a latência
    Dado que "marta@ua.test" entrou na aplicação
    E que as métricas técnicas foram consultadas
    Quando as e-bikes de uma estação são consultadas 3 vezes
    E as métricas técnicas são consultadas
    Então a rota "GET /api/stations/{id}/ebikes" tem mais 3 pedidos, com p95 e alvo de 300 ms

  Cenário: O administrador vê as métricas técnicas
    Dado que "admin@ua.test" entrou na aplicação
    Quando as métricas técnicas são consultadas
    Então as métricas técnicas mostram desde quando contam

  Cenário: Só a gestora e o administrador veem as métricas técnicas
    Dado que "ines@ua.test" entrou na aplicação
    Quando as métricas técnicas são consultadas
    Então o pedido é recusado com o estado 403

  Cenário: O atraso de uma leitura de telemetria aparece nas métricas
    Dado que "marta@ua.test" entrou na aplicação
    E que as métricas técnicas foram consultadas
    Quando o simulador envia para a e-bike "EB-07" uma leitura feita há 2 segundos
    E as métricas técnicas são consultadas
    Então há mais 1 leitura de telemetria e o atraso máximo é de pelo menos 2 s
```

- [ ] **Step 2: Run, expect undefined steps** — `mvn -q verify -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=CucumberIT`
- [ ] **Step 3: Implement the steps** — keep the previous response in a field for deltas; the telemetry step publishes `{"code","battery":80,"locked":true,"timestamp": testClock.instant() − 2 s}` and waits (Awaitility, 5 s) until `readings` grew by 1. TestClock does not tick, so the delay is exactly 2 s.
- [ ] **Step 4: Run, expect all scenarios PASS**
- [ ] **Step 5: Commit** — `test(SCRUM-586): acceptance scenarios for the technical metrics`

### Task 7: Frontend panel

**Files:**
- Modify: `frontend/src/api.ts` (types + `fetchTechnicalMetrics(token: string): Promise<TechnicalMetrics>` → `GET /api/kpis/technical`)
- Create: `frontend/src/TechnicalMetricsPanel.tsx`, `frontend/src/TechnicalMetricsPanel.test.tsx`
- Modify: `frontend/src/App.tsx` (`ManagementSpace`: `{(manager || admin) && <TechnicalMetricsPanel token={token} />}` after `RulesPanel`), `frontend/src/Spaces.test.tsx`

**Interfaces:**
- Consumes: the JSON of Task 5 (field names identical to the Java records).
- Produces: default export `TechnicalMetricsPanel({ token }: { token: string })`, section `aria-label="Métricas técnicas"`.

- [ ] **Step 1: Write the failing tests**

```tsx
it('shows the API and telemetry cards')
  // cards: 'Pedidos à API' 1520, 'Latência p95' '≤ 250 ms', 'Taxa de erros' '0,2 %', 'Erros 4xx' 41,
  //        'Atraso da telemetria p95' '≤ 100 ms', 'Leituras dentro do SLO' '100 %'; text 'desde 05/12, 09:00'
it('lists the routes with their SLO')
  // table 'Rotas da API': row POST /api/orders has '≤ 600 ms' and '≤ 800 ms: 98 %'; a route without SLO shows '—' in SLO
it('shows a dash without data')        // p95/errorRate/withinSlo null → '—'
it('refreshes every 10 seconds')       // fake timers: 2nd fetch after 10_000 ms
it('shows an error when the metrics cannot be loaded') // 500 → alert 'Não foi possível carregar as métricas técnicas.'
// Spaces.test.tsx
it.each(['MANAGER','ADMIN'])('shows %s the technical metrics') ; it('hides them from an operator')
```

- [ ] **Step 2: Run, expect failure** — `cd frontend && npx vitest run src/TechnicalMetricsPanel.test.tsx src/Spaces.test.tsx` (Node 22: `source ~/.nvm/nvm.sh && nvm use 22`)
- [ ] **Step 3: Implement** — reuse the `counts` and `fleet` table CSS from the other panels; p95 as `≤ N ms`; error rate with one decimal and a comma; `since` with `dayHourMinute`; interval cleared on unmount.
- [ ] **Step 4: Run** — `npx vitest run`, `npm run lint`, `npx tsc -b`; expect all pass.
- [ ] **Step 5: Commit** — `feat(SCRUM-586): Métricas técnicas panel in the management space`

### Task 8: Whole-branch check and PR

- [ ] `cd backend && mvn clean verify` → BUILD SUCCESS; frontend tests, lint, tsc green.
- [ ] Push, open PR into `dev` (Portuguese body, no attribution).
- [ ] Then commit `chore(SCRUM-586): remove design notes` deleting this plan and the design doc; push.
