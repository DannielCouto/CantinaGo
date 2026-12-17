# AGENTS.md — CantinaGo

Instructions for AI coding agents (and humans) working in this repository. Keep in sync with the
Quality Manual (sections 3.1, 4.1, 5.2, 5.3, 6.1): a PR that changes one updates the other.

## Product

University meal delivery by student couriers using the UA e-bike fleet. Specs live in
`docs/` (Product Specs report): user stories (US*), business rules (BR1–BR17),
lifecycles (3.3), reference data (3.4), SLOs (4.2).

## Layout

| Path         | What                                                                 |
|--------------|----------------------------------------------------------------------|
| `backend/`   | Spring Boot 4 / Java 21 modular monolith (`pt.ua.cantinago.<module>`) |
| `frontend/`  | React + Vite + TypeScript SPA                                        |
| `simulator/` | Python fleet telemetry simulator, publishes to MQTT                  |
| `infra/`     | Config for infrastructure containers (Mosquitto)                     |
| `k6/`        | k6 load tests, one script per SLO (Product Specs 4.2)                |
| `docs/`      | Reports (Product Specs, Quality Manual), diagrams and the final presentation |
| `demo-data/` | Synthetic four-week history for demos (D4), loaded by Actions → Demo data |

Backend modules (one package each): `accounts`, `fleet`, `rentals`, `maintenance`, `catalog`,
`orders`, `payments`, `telemetry`, `backoffice`. Modules talk through Java interfaces/events,
never HTTP. External systems (MQTT, payment gateway) sit behind adapters.

## Commands

```bash
cd backend && mvn verify          # unit (*Test, Surefire) + integration/Cucumber (*IT, Failsafe; needs Docker)
cd backend && mvn test            # unit tests only, no Docker
cd frontend && npm ci && npm test # Vitest (needs Node >= 22.19, e.g. `nvm use 22`)
cd frontend && npm run lint       # oxlint
cd simulator && python -m unittest # simulator unit tests (needs requirements.txt installed)
docker compose up --build         # full stack at http://localhost (FRONTEND_PORT=8000 if port 80 is taken)
cd e2e && npm ci && npx playwright install chromium && npx playwright test  # E2E + axe against a running stack (E2E_BASE_URL)
# Deploys (.github/workflows/cd.yml, README "Entrega contínua"): a green CI on `dev` deploys to the test environment (port 8001, k6 SLO4/SLO2 after it); a green CI on `main` deploys to production (port 8000) with the images built for the `dev` commit it merges; an iteration tag also deploys to production, reusing the images of its commit (or of the `dev` commit it merges) and adding the tag name
# k6 load tests against the SLOs: see k6/README.md
COMPOSE_PROJECT_NAME=cantinago-test demo-data/load.sh  # 4 weeks of synthetic demo history (or Actions -> Demo data); re-run replaces it
cd demo-data && python3 -m unittest   # demo data generator tests (standard library only)
```

## Rules

- Code, identifiers, commits and comments in **English**; docs and reports in **Portuguese**.
  Gherkin features are in Portuguese (`# language: pt`).
- Java: Google Java Style. Frontend: functional components with hooks.
- Commits: Conventional Commits with the story key, e.g. `feat(SCRUM-54): reserve e-bike`.
- Branches: `feature/SCRUM-XX-short-name` from `dev`; PR into `dev`, then `dev` into `main`; merge only via PR.
- REST: plural resources under `/api`, correct status codes, errors as RFC 9457 problem details.
- API docs (springdoc, Swagger UI at `/api/docs/swagger-ui.html`): every controller has a `@Tag`
  and every endpoint an `@Operation(summary = ...)` plus `@ApiResponse` for its success code and its
  own business errors, texts in Portuguese. Public endpoints get `@SecurityRequirements`; roles enforced
  only in `SecurityConfig` get `@ApiRoles`. `OpenApiConfig` adds the common errors and the
  `@PreAuthorize` roles; `ApiDocsIT` fails on an undocumented endpoint or on documented access that
  is not the real one.
- Schema changes only through new Flyway migrations (`backend/src/main/resources/db/migration`);
  never edit an applied migration.
- Every business rule (BRx) gets unit tests at its boundary values from the rules table.
  Calculation rules (BR5, BR9, BR13, BR15) are written test-first.
- Gherkin features carry the Jira story key (e.g. `@SCRUM-7`) and scenarios the rule tag (`@BRx`).
  **Every scenario must also carry its Xray Test key tag** (e.g. `@BR1 @SCRUM-66`); an untagged
  scenario never gets a result in Xray. Features are the source of truth for acceptance; CI imports
  results into Xray (project `SCRUM`) on every push to `dev`. See [Xray](#xray).
- Time-dependent logic uses the injected `java.time.Clock`, never `Instant.now()` directly.
- Test data is synthetic. Never put real personal data, secrets or credentials in code, tests,
  config or prompts.

## Xray

Jira site `cantinago.atlassian.net`, project `SCRUM`. The CI job "Import test results into Xray"
runs only on pushes to `dev` and needs the repo secrets `XRAY_CLIENT_ID` and `XRAY_CLIENT_SECRET`
(set them in GitHub → Settings → Secrets and variables → Actions). On each run it:

1. imports the `.feature` files (`/import/feature`), which creates or updates one Xray Test per
   scenario and links it to the story from the feature tag;
2. imports the Cucumber results, matched to Tests by the scenario's Test key tag;
3. imports the JUnit results (unit and integration tests), creating Tests on first sight.

**Every Gherkin scenario must carry its Xray Test key tag.** Without it the results import cannot
match the scenario to its Test, which then stays NOTRUN / TO DO in Jira even though the scenario
passes in CI.

For a new scenario:

1. Merge it into `dev`; that `dev` run creates its Test (the key is in the job log and in Jira, linked to
   the story with "is tested by").
2. Straight away, open a follow-up PR into `dev` that tags the scenario with that key
   (`@BR1 @SCRUM-66`), on the same line as its other tags.
3. After that PR is merged into `dev`, check the story's Test Coverage panel in Jira: the Test shows PASS.

Before merging `dev` into `main`, check that no scenario lacks a Test key: the `dev` runs
have already created them all. Unit and integration tests (JUnit) are matched by name and need no tags.

The story tagged on a feature must be a coverable work type in Xray (Settings → Test Coverage:
currently Épico, História, Tarefa); otherwise the import fails with "is not a coverable issue".

## Definition of done

Acceptance criteria met and Gherkin green; unit tests for new logic; integration tests for
adapters/persistence; CI and quality gate green; PR approved by another team member with AI
review findings answered; tests linked in Xray (every scenario tagged with its Test key and
showing PASS); merged and deployed; PO accepted in Jira.

## Agents must not

- Approve or merge PRs.
- Weaken or delete tests to make CI pass.
- Add tests that do not fail when the behaviour is wrong.
