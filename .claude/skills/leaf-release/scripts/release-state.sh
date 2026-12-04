#!/bin/sh
# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# Where Leaf's releases stand, for the leaf-release skill to start from: release-state.sh
#
# Fetches origin, then prints the version on origin/main, what latest.json announces, the last release tag, the commits
# since it, CI on origin/main, Release Build runs that haven't ended, and draft releases. Always exits 0: a part it
# can't read says so, as the skill reads its output when it loads.

set -u
. "$(dirname "$0")/lib.sh"

root=$(git rev-parse --show-toplevel 2>/dev/null) || {
    echo "Not in a checkout of Leaf."
    exit 0
}
cd "$root" || exit 0

if ! fetched=$(git fetch -q origin 2>&1); then
    echo "Couldn't fetch origin, so what follows may be old: $fetched"
fi

head=$(git rev-parse -q --verify origin/main) || {
    echo "There's no origin/main."
    exit 0
}

version=$(git show "origin/main:$gradle_file" 2>/dev/null | project_version)
code=$(git show "origin/main:$constants_file" 2>/dev/null | app_version_code)
announced=$(git show origin/main:latest.json 2>/dev/null | sed -n 's/^ *"appVersion": "\(.*\)",$/\1/p')
last_tag=$(git describe --tags --abbrev=0 --match 'leaf-*' origin/main 2>/dev/null)

echo "origin/main: $(git log -1 --format='%h %s' origin/main)"
echo "Version on origin/main: ${version:-?} (code ${code:-?})"
echo "latest.json announces: ${announced:-?}"

if [ -n "$last_tag" ]; then
    echo "Last release tag: $last_tag ($(git log -1 --format='%h, %cs' "$last_tag"))"
    count=$(git rev-list --count --no-merges "$last_tag..origin/main")
    echo "Commits on origin/main since $last_tag: $count"
    git log --no-merges --format='  %h %s' -n 80 "$last_tag..origin/main"
    [ "$count" -le 80 ] || echo "  (and $((count - 80)) older)"
else
    echo "Last release tag: none"
fi

if ! command -v gh >/dev/null 2>&1; then
    echo "gh isn't installed, so CI, runs and drafts are unknown."
    exit 0
fi

ci=$(gh run list -R "$repository" --workflow build_with_tests.yml --commit "$head" --limit 1 \
    --json status,conclusion,url --jq '.[] | "\(.status) \(.conclusion) \(.url)"' 2>&1) ||
    ci="unknown: $ci"
echo "CI on origin/main: ${ci:-no run}"

runs=$(gh run list -R "$repository" --workflow release.yml --limit 10 \
    --json status,headBranch,url --jq '.[] | select(.status != "completed") | "  \(.headBranch) \(.status) \(.url)"' 2>&1) ||
    runs="  unknown: $runs"
echo "Release Build runs that haven't ended:"
echo "${runs:-  none}"

drafts=$(gh release list -R "$repository" --limit 20 --json tagName,isDraft \
    --jq '.[] | select(.isDraft) | "  \(.tagName)"' 2>&1) ||
    drafts="  unknown: $drafts"
echo "Draft releases:"
echo "${drafts:-  none}"

exit 0
