#!/bin/sh
# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# The version after <current>: next-version.sh <current> [patch | minor | major | X.Y.Z]. Patch when none is given.

set -eu
. "$(dirname "$0")/lib.sh"

[ $# -ge 1 ] && [ $# -le 2 ] || fail "usage: next-version.sh <current> [patch | minor | major | X.Y.Z]"
current=$1
is_version "$current" || fail "\"$current\" isn't a version, such as 1.11.1"

major=$(printf %s "$current" | cut -d . -f 1)
minor=$(printf %s "$current" | cut -d . -f 2)
patch=$(printf %s "$current" | cut -d . -f 3)

case ${2:-patch} in
    patch) next="$major.$minor.$((patch + 1))" ;;
    minor) next="$major.$((minor + 1)).0" ;;
    major) next="$((major + 1)).0.0" ;;
    *)
        next=$2
        is_version "$next" || fail "\"$next\" isn't patch, minor, major or a version such as 1.12.0"
        is_newer "$next" "$current" || fail "$next isn't newer than $current"
        ;;
esac

echo "$next"
