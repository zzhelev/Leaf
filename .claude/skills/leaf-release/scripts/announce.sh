#!/bin/sh
# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# Writes latest.json in a checkout for the published release leaf-<version>: announce.sh <checkout> <version>
#
# Installed copies of Leaf read latest.json on main when they start and every 4 hours, and offer the release it
# names. So it names only a release that is published, and whose version the checkout's AppConstants.kt has. Commits
# nothing.

set -eu
. "$(dirname "$0")/lib.sh"

[ $# -eq 2 ] || fail "usage: announce.sh <checkout> <version>"
checkout=$1
version=$2
is_version "$version" || fail "\"$version\" isn't a version, such as 1.11.2"
[ -f "$checkout/$constants_file" ] || fail "$checkout isn't a checkout of Leaf"

constant=$(app_version < "$checkout/$constants_file")
code=$(app_version_code < "$checkout/$constants_file")
[ "$constant" = "$version" ] || fail "AppConstants.kt in $checkout has $constant, not $version"

is_draft=$(gh release view "leaf-$version" -R "$repository" --json isDraft --jq .isDraft 2>/dev/null) ||
    fail "There's no release leaf-$version"
[ "$is_draft" = false ] || fail "leaf-$version is still a draft: publish it first"

{
    printf '{\n'
    printf '  "appVersion": "%s",\n' "$version"
    printf '  "appCode": %s,\n' "$code"
    printf '  "downloadUrl": "https://github.com/%s/releases/tag/leaf-%s"\n' "$repository" "$version"
    printf '}\n'
} > "$checkout/latest.json"

echo "latest.json names Leaf $version ($code)"
