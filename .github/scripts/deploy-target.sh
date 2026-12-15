#!/usr/bin/env bash
# Deploy routing for cd.yml (SCRUM-1132). Tests: deploy-target.test.sh.
#
# route <event> <head_branch> <ref_type> <input_environment>
#   Prints, for $GITHUB_OUTPUT, the environment a CD run deploys to, its Compose project and, for
#   test, its port (production keeps the FRONTEND_PORT variable) and the backend's JVM options:
#     CI passed on a push to dev   -> test        (cantinago-test)
#     CI passed on a push to main  -> production  (cantinago-prod)
#     iteration tag pushed         -> production
#     manual run                   -> the environment chosen in the run
#   <event> is github.event_name; CI_EVENT (env) is the event of the CI run behind a workflow_run.
#   Anything else fails: a run that cannot be routed must never deploy.
#
# reuse-sha
#   In a checkout of main with history: when HEAD merges a commit whose tree is the same as HEAD's
#   (a release PR from dev), prints that commit's SHA, whose images were built and tested on dev.
#   Prints nothing otherwise (squash or rebase merge, conflicts resolved in the merge, a direct push).
set -euo pipefail

emit() {
  case "$1" in
    # The test port is fixed here, not in a GitHub variable: a missing variable would give the test
    # stack production's port (FRONTEND_PORT), and serve it to production's users if prod were down.
    # The test backend's heap is capped (the JVM default is a quarter of the VM's RAM): both stacks
    # share the VM, and a load test must not take the memory production needs.
    test) printf 'environment=test\nproject=cantinago-test\nport=8001\nbackend_java_options=-Xmx512m\n' ;;
    production) printf 'environment=production\nproject=cantinago-prod\n' ;;
  esac
}

fail() {
  echo "deploy-target: $*" >&2
  exit 1
}

route() {
  local event="$1" head_branch="$2" ref_type="$3" input_environment="$4"
  case "$event" in
    workflow_run)
      [ "${CI_EVENT:-}" = push ] || fail "the CI run was a '${CI_EVENT:-}', not a push"
      case "$head_branch" in
        dev) emit test ;;
        main) emit production ;;
        *) fail "no environment for branch '$head_branch'" ;;
      esac
      ;;
    push)
      [ "$ref_type" = tag ] || fail "only tag pushes deploy"
      emit production
      ;;
    workflow_dispatch)
      case "$input_environment" in
        test | production) emit "$input_environment" ;;
        *) fail "unknown environment '$input_environment'" ;;
      esac
      ;;
    *) fail "unknown event '$event'" ;;
  esac
}

reuse_sha() {
  local parents
  read -ra parents <<<"$(git rev-list --parents -n 1 HEAD)"
  # parents = (HEAD first-parent second-parent): exactly a two-parent merge.
  if [ "${#parents[@]}" -eq 3 ] && git diff --quiet "${parents[2]}" HEAD; then
    echo "${parents[2]}"
  fi
}

case "${1:-}" in
  route)
    [ "$#" -eq 5 ] || fail "usage: route <event> <head_branch> <ref_type> <input_environment>"
    route "$2" "$3" "$4" "$5"
    ;;
  reuse-sha) reuse_sha ;;
  *) fail "usage: $0 route|reuse-sha ..." ;;
esac
