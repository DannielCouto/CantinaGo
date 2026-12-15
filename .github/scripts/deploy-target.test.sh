#!/usr/bin/env bash
# Tests for deploy-target.sh: which environment each CD run deploys to, and when production may reuse
# the images already tested on dev. Run: bash .github/scripts/deploy-target.test.sh
set -u
script="$(cd "$(dirname "$0")" && pwd)/deploy-target.sh"
failed=0

check() { # check <name> <expected> <actual>
  if [ "$2" = "$3" ]; then
    echo "PASS $1"
  else
    echo "FAIL $1"
    echo "  expected: $(printf '%q' "$2")"
    echo "  actual:   $(printf '%q' "$3")"
    failed=1
  fi
}

# route: prints stdout and the exit code, so one comparison checks both.
route() { # route <ci_event> <event> <head_branch> <ref_type> <input_environment>
  local out
  out=$(CI_EVENT="$1" bash "$script" route "$2" "$3" "$4" "$5" 2>/dev/null)
  echo "$out|exit=$?"
}

# The test stack's port is fixed here, so it can never take production's (FRONTEND_PORT), and its
# backend heap is capped, so a load test cannot take the memory production needs on the shared VM.
test_env=$'environment=test\nproject=cantinago-test\nport=8001\nbackend_java_options=-Xmx512m|exit=0'
prod_env=$'environment=production\nproject=cantinago-prod|exit=0'

check route_dev "$test_env" "$(route push workflow_run dev branch '')"
check route_main "$prod_env" "$(route push workflow_run main branch '')"
check route_tag "$prod_env" "$(route '' push '' tag '')"
check route_dispatch_test "$test_env" "$(route '' workflow_dispatch '' branch test)"
check route_dispatch_production "$prod_env" "$(route '' workflow_dispatch '' branch production)"
check route_rejects_pull_request "|exit=1" "$(route pull_request workflow_run dev branch '')"
check route_rejects_other_branch "|exit=1" "$(route push workflow_run feature/x branch '')"
check route_rejects_dispatch_without_env "|exit=1" "$(route '' workflow_dispatch '' branch '')"
check route_rejects_workflow_run_without_ci_event "|exit=1" "$(route '' workflow_run dev branch '')"
check route_rejects_branch_push "|exit=1" "$(route '' push '' branch '')"

# reuse-sha, in throwaway repositories: main <- merge --no-ff of a dev commit.
repo() {
  local dir
  dir=$(mktemp -d)
  git -C "$dir" init -q -b main
  git -C "$dir" -c user.name=t -c user.email=t@example.test commit -q --allow-empty -m A
  git -C "$dir" checkout -q -b dev
  echo b > "$dir/b.txt"
  git -C "$dir" add b.txt
  git -C "$dir" -c user.name=t -c user.email=t@example.test commit -q -m B
  git -C "$dir" checkout -q main
  echo "$dir"
}
reuse() {
  local out
  out=$(cd "$1" && bash "$script" reuse-sha)
  echo "$out|exit=$?"
}

dir=$(repo)
git -C "$dir" -c user.name=t -c user.email=t@example.test merge -q --no-ff dev -m M
check reuse_sha_same_tree "$(git -C "$dir" rev-parse dev)|exit=0" "$(reuse "$dir")"
rm -rf "$dir"

# cd.yml checks out with fetch-depth: 2; the merge's second parent and its tree must still be there.
dir=$(repo)
git -C "$dir" -c user.name=t -c user.email=t@example.test merge -q --no-ff dev -m M
shallow=$(mktemp -d)
git clone -q --depth 2 "file://$dir" "$shallow"
check reuse_sha_shallow_clone "$(git -C "$dir" rev-parse dev)|exit=0" "$(reuse "$shallow")"
rm -rf "$dir" "$shallow"

dir=$(repo)
git -C "$dir" -c user.name=t -c user.email=t@example.test merge -q --no-ff dev -m M
echo extra > "$dir/extra.txt"
git -C "$dir" add extra.txt
git -C "$dir" -c user.name=t -c user.email=t@example.test commit -q --amend -m M
check reuse_sha_different_tree "|exit=0" "$(reuse "$dir")"
rm -rf "$dir"

dir=$(repo)
git -C "$dir" -c user.name=t -c user.email=t@example.test merge -q --squash dev >/dev/null
git -C "$dir" -c user.name=t -c user.email=t@example.test commit -q -m S
check reuse_sha_single_parent "|exit=0" "$(reuse "$dir")"
rm -rf "$dir"

exit "$failed"
