#!/bin/sh
# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# Publishes the draft release leaf-<version> with its notes, as the latest release: publish.sh <version> <notes file>
#
# Only a draft that check-draft.sh finds complete: once published, installed copies of Leaf can find it.

set -eu
. "$(dirname "$0")/lib.sh"

[ $# -eq 2 ] || fail "usage: publish.sh <version> <notes file>"
version=$1
notes=$2
[ -s "$notes" ] || fail "There are no notes in $notes"

"$(dirname "$0")/check-draft.sh" "$version"
gh release edit "leaf-$version" -R "$repository" --notes-file "$notes" --draft=false --latest >/dev/null

[ "$(gh release view "leaf-$version" -R "$repository" --json isDraft --jq .isDraft)" = false ] ||
    fail "leaf-$version is still a draft"

echo "Published https://github.com/$repository/releases/tag/leaf-$version"
