# Test / production environment split — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A green CI on `dev` deploys to a test environment; a green CI on `main` (release PR merged) or an iteration tag deploys to production, reusing the images already tested on `dev`.

**Architecture:** Two Docker Compose projects on the same VM (deti-tqs-23) and the same self-hosted runner: `cantinago-test` (new, port 8001, empty DB) and `cantinago-prod` (today's stack, port 8000, data kept). `cd.yml` gets a small `target` job that picks the environment from the event and branch, through a tested shell script; the deploy job takes the project name, port, GitHub environment and concurrency group from it. k6 (after deploy and `load-tests.yml`) only runs on test.

**Tech Stack:** GitHub Actions, Bash, Docker Compose ≥ 2.24.4, GHCR, k6.

**Spec:** the design explained in the session of 2026-12-15 (no separate spec file); summarised in this header and in Global Constraints.

## Global Constraints

- Production stays `COMPOSE_PROJECT_NAME=cantinago-prod`: its DB volume must survive. Never rename it.
- Test: `COMPOSE_PROJECT_NAME=cantinago-test`, GitHub environment `test`, `FRONTEND_PORT=8001` set as an environment variable of `test`.
- Production: GitHub environment `production` (unchanged secrets), port from the existing `FRONTEND_PORT` repo variable (8000).
- Routing: `workflow_run` from `dev` → test; `workflow_run` from `main` → production; tag push (`iter*`, `final*`) → production; `workflow_dispatch` → the chosen input `environment` (choice `test`/`production`, default `test`). Anything else: fail, never guess.
- Only CI runs of event `push` deploy (keeps the existing guard against PRs from a branch called `dev`).
- Production reuses the images of the merge commit's second parent only when that commit's tree equals `main`'s tree and all three images (`backend`, `frontend`, `simulator`) exist in GHCR with that SHA; otherwise it builds.
- `latest` is pushed only for `dev` builds.
- k6 never runs against production (neither `cd.yml` nor `load-tests.yml`).
- Runner label stays `cantinago-production` (no server change; `.github/actionlint.yaml` unchanged).
- Code, comments, commits in English; README, Quality Manual in Portuguese. Commits `ci(SCRUM-1132): ...` / `docs(SCRUM-1132): ...`, no Claude attribution.
- `cd.yml` runs from `main`: the change only takes effect after a `dev` → `main` PR.

## Review Focus

1. **Concurrency collision:** for `workflow_run`, `github.ref` is always `refs/heads/main`, so dev and main deploys would share the top-level group `cd-push-refs/heads/main` and a main run could replace a waiting dev deploy. Group must use `github.event.workflow_run.head_branch`. Checked in Task 2 step "Inspect the concurrency keys".
2. **Merge commit whose tree differs from dev's head** (conflict resolved on the PR, a direct push to main): must build, not reuse. Test `reuse_sha_different_tree` in Task 1.
3. **Squash or rebase merge into main** (one parent): must build. Test `reuse_sha_single_parent` in Task 1.
4. **CI of the dev → main PR** (event `pull_request`, head branch `dev`): must deploy nothing, to neither environment. Test `route_rejects_pull_request` in Task 1, plus the existing `event == 'push'` guard kept in Task 2.
5. **Load tests or cleanup pointed at production** by a leftover `cantinago-prod`: `grep` check in Task 3.

---

### Task 1: Routing script with tests

**Files:**
- Create: `.github/scripts/deploy-target.sh`
- Create: `.github/scripts/deploy-target.test.sh`
- Modify: `.github/workflows/ci.yml` (new job `deploy-scripts`)

**Interfaces:**
- Produces:
  - `deploy-target.sh route <event> <head_branch> <ref_type> <input_environment>` → stdout `environment=<test|production>` and `project=<cantinago-test|cantinago-prod>` (one per line, ready for `>> "$GITHUB_OUTPUT"`), exit 0; for anything not in the routing table, message on stderr and exit 1. `<event>` is `github.event_name`; `<head_branch>` is `github.event.workflow_run.head_branch` (empty otherwise); for `workflow_run`, the caller passes the CI run's event separately — see next line.
  - Callers pass the CI run's own event as an env var `CI_EVENT` (`github.event.workflow_run.event`); `route` exits 1 for `workflow_run` when `CI_EVENT != push`.
  - `deploy-target.sh reuse-sha` (run inside a checkout with history) → prints the SHA of `HEAD^2` when `HEAD` has exactly two parents and `git diff --quiet HEAD^2 HEAD`; prints nothing otherwise. Always exit 0.

- [ ] **Step 1: Write the failing tests** in `deploy-target.test.sh` (plain Bash, `set -u`, a small `check <name> <expected> <actual>` helper, exit 1 if any check failed). Cases:
  - `route_dev`: `CI_EVENT=push route workflow_run dev branch ""` → `environment=test` / `project=cantinago-test`
  - `route_main`: `CI_EVENT=push route workflow_run main branch ""` → `environment=production` / `project=cantinago-prod`
  - `route_tag`: `route push "" tag ""` → production
  - `route_dispatch_test` / `route_dispatch_production`: `route workflow_dispatch "" branch test|production` → that environment
  - `route_rejects_pull_request`: `CI_EVENT=pull_request route workflow_run dev branch ""` → exit 1, empty stdout
  - `route_rejects_other_branch`: `CI_EVENT=push route workflow_run feature/x branch ""` → exit 1
  - `route_rejects_dispatch_without_env`: `route workflow_dispatch "" branch ""` → exit 1
  - `reuse_sha_same_tree`: temp repo (`git init` in `mktemp -d`), commit A on main, branch dev with commit B, `git merge --no-ff dev` on main → prints B's SHA
  - `reuse_sha_different_tree`: same, but the merge is followed by `git commit --amend` adding a file → prints nothing
  - `reuse_sha_single_parent`: plain commit on main → prints nothing

- [ ] **Step 2: Run and see it fail**
  Run: `bash .github/scripts/deploy-target.test.sh`
  Expected: FAIL (script missing).

- [ ] **Step 3: Implement `deploy-target.sh`** with the two subcommands above (`set -euo pipefail`; `case` on the arguments; `git rev-list --parents -n1 HEAD` to count parents).

- [ ] **Step 4: Run and see it pass**
  Run: `bash .github/scripts/deploy-target.test.sh`
  Expected: every check PASS, exit 0. Then break one rule on purpose (route `main` to test), rerun, see `route_main` FAIL, revert.

- [ ] **Step 5: Add CI job** `deploy-scripts` ("Deploy scripts (shell tests)", `ubuntu-latest`, checkout, `git config` user for the temp repos, run the test file).

- [ ] **Step 6: Commit**
  `git commit -m "ci(SCRUM-1132): route each deploy to the test or production environment"`

### Task 2: cd.yml uses the route

**Files:**
- Modify: `.github/workflows/cd.yml`

**Interfaces:**
- Consumes: Task 1 `route`, `reuse-sha`.
- Produces: job `target` with outputs `environment`, `project`.

- [ ] **Step 1: Triggers and inputs**: `workflow_run.branches: [dev, main]`; add `workflow_dispatch` input `environment` (type `choice`, options `test`, `production`, default `test`). Update the header comment (test/production, k6 on test only).

- [ ] **Step 2: Top-level concurrency**: `group: cd-${{ github.event.workflow_run.event || github.event_name }}-${{ github.event.workflow_run.head_branch || github.ref }}`.

- [ ] **Step 3: New job `target`** (`ubuntu-latest`, sparse checkout of `.github/scripts`, `if: github.event_name != 'workflow_run' || (github.event.workflow_run.conclusion == 'success' && github.event.workflow_run.event == 'push')` — so the CI of a dev → main PR skips the run as today instead of failing in `route`, whose rejection is only the safety net; not gated on `DEPLOY_ENABLED`, because publish needs it), one step: `CI_EVENT=... .github/scripts/deploy-target.sh route "$GITHUB_EVENT_NAME" "$HEAD_BRANCH" "$GITHUB_REF_TYPE" "$INPUT_ENV" >> "$GITHUB_OUTPUT"`, values passed through `env:` (never inline `${{ }}` in `run:`).

- [ ] **Step 4: publish** — `needs: target`; checkout with `fetch-depth: 0`; after "Log in to GHCR" (moved before the build), a step `reuse` that, only when `needs.target.outputs.environment == 'production'` and the event is `workflow_run`, runs `reuse-sha` and keeps the SHA only if `docker manifest inspect` succeeds for all three images; build, scan and push run only when `steps.reuse.outputs.sha == ''`. Job output `image_tag: ${{ steps.reuse.outputs.sha || steps.tags.outputs.sha }}`. `latest` only when `head_branch == dev`.

- [ ] **Step 5: deploy** — `needs: [target, publish]`, condition also requires `needs.target.result == 'success'`; name `Deploy to ${{ needs.target.outputs.environment }}`; `environment.name: ${{ needs.target.outputs.environment }}`, `url: ${{ needs.target.outputs.environment == 'test' && vars.TEST_URL || vars.PRODUCTION_URL }}`; job concurrency `deploy-${{ needs.target.outputs.environment }}`; `COMPOSE_PROJECT_NAME: ${{ needs.target.outputs.project }}`; the k6 step gets `if: success() && needs.target.outputs.environment == 'test'`.

- [ ] **Step 6: Inspect the concurrency keys** (Review Focus 1): write out the group value for (a) CI push on dev, (b) CI push on main, (c) CI of the dev → main PR, (d) tag push, (e) manual run, and confirm (a) ≠ (b) and (c) ≠ (a).

- [ ] **Step 7: Lint**
  Run: `docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:latest`
  Expected: no errors (needs Docker with internet: VPN off).

- [ ] **Step 8: Commit**
  `git commit -m "ci(SCRUM-1132): deploy dev to the test environment and main to production"`

### Task 3: Load tests on the test environment

**Files:**
- Modify: `.github/workflows/load-tests.yml` (`environment: test`, `COMPOSE_PROJECT_NAME: cantinago-test`, header comment)
- Modify: `k6/README.md` (cleanup command with `cantinago-test`; "Depois de cada deploy" says test environment)

- [ ] **Step 1: Edit both files.**
- [ ] **Step 2: Check nothing k6-related still targets production** (Review Focus 5)
  Run: `grep -rn "cantinago-prod" .github/workflows/load-tests.yml k6/`
  Expected: no matches (except `k6/RESULTS.md` history, which stays as written).
- [ ] **Step 3: Commit** `ci(SCRUM-1132): run the load tests on the test environment`

### Task 4: Documentation

**Files:**
- Modify: `README.md` ("Entrega contínua": two environments, routing table, one-time setup adds the `test` environment with `DB_PASSWORD`, `JWT_SECRET`, `DEMO_PASSWORD`, `FRONTEND_PORT=8001`, repo variable `TEST_URL`; rollback now asks for the environment; the transition note below)
- Modify: `AGENTS.md` (the "Production runs `dev`" comment line: `dev` → test environment, `main` → production)
- Modify: `deliverables/TQS26- Quality Manual report (template).docx` — rows `cd.yml` (when/what), `k6` (SLO4/SLO2 after each deploy to test; load-tests on test), "Ambiente de deploy" paragraph (two environments, ports 8000 and 8001, secrets of `production` and `test`, shared VM: a load test slows production). Edit `word/document.xml` text runs only; repack keeping file order; verify with the docx skill's `validate.py` and by converting with Windows LibreOffice (`/mnt/c/Program Files/LibreOffice/program/soffice.exe`).

- [ ] **Step 1: README + AGENTS.md.**
- [ ] **Step 2: Quality Manual** (paragraph count unchanged, validation passes, PDF opens).
- [ ] **Step 3: Commit** `docs(SCRUM-1132): document the test and production environments`

### Task 5: Ship

- [ ] **Step 1:** Run `bash .github/scripts/deploy-target.test.sh` and actionlint again; push; open the PR into `dev` (Portuguese body: what changes, manual setup the user must do before the `dev` → `main` PR, the transition gap).
- [ ] **Step 2:** Push the `chore(SCRUM-1132): remove design notes` commit deleting this plan.

**Manual steps for the user (in the PR body, not done by the agent):**
1. On the VM: `free -h` (room for a second stack, about 1 GB), and from a PC on the UA VPN check that port 8001 answers once the test stack runs.
2. GitHub → Settings → Environments → `test`: secrets `DB_PASSWORD`, `JWT_SECRET`, `DEMO_PASSWORD`; variable `FRONTEND_PORT=8001`. Repo variable `TEST_URL=http://deti-tqs-23.ua.pt:8001`.
3. **Transition:** until the `dev` → `main` PR is merged, `main`'s old `cd.yml` keeps deploying `dev` to production. Merging that PR runs the first production deploy from `main`; the next push to `dev` creates the test environment.
