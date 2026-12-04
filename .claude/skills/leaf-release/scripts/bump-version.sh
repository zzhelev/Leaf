#!/bin/sh
# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# Sets Leaf's version in a checkout, and its version code one higher: bump-version.sh <checkout> <version>
#
# Writes projectVersion and projectVersionSimplified in app/build.gradle.kts, and APP_VERSION and APP_VERSION_CODE
# in AppConstants.kt. Refuses a version that isn't newer, or whose tag leaf-<version> exists here or on origin.
# Commits nothing.

set -eu
. "$(dirname "$0")/lib.sh"

[ $# -eq 2 ] || fail "usage: bump-version.sh <checkout> <version>"
checkout=$1
version=$2

is_version "$version" || fail "\"$version\" isn't a version, such as 1.11.2"
[ -f "$checkout/$gradle_file" ] && [ -f "$checkout/$constants_file" ] || fail "$checkout isn't a checkout of Leaf"

current=$(project_version < "$checkout/$gradle_file")
simplified=$(project_version_simplified < "$checkout/$gradle_file")
constant=$(app_version < "$checkout/$constants_file")
code=$(app_version_code < "$checkout/$constants_file")

[ -n "$current" ] && [ -n "$code" ] || fail "Can't read the version in $gradle_file and $constants_file"
[ "$simplified" = "$current" ] && [ "$constant" = "$current" ] ||
    fail "The versions don't agree: projectVersion $current, projectVersionSimplified $simplified, APP_VERSION $constant"
is_newer "$version" "$current" || fail "$version isn't newer than $current"

tag=leaf-$version
git -C "$checkout" rev-parse -q --verify "refs/tags/$tag" >/dev/null && fail "The tag $tag exists already"

set +e
git -C "$checkout" ls-remote --exit-code --tags origin "refs/tags/$tag" >/dev/null 2>&1
found=$?
set -e
case $found in
    0) fail "origin has the tag $tag already" ;;
    2) ;;
    *) fail "Couldn't ask origin for the tag $tag" ;;
esac

next_code=$((code + 1))

# Replaces whole lines that match $2 in file $1 with $3, and fails unless exactly one did
replace_line() {
    file=$1
    pattern=$2
    line=$3
    count=$(grep -c "$pattern" "$file" || true)
    [ "$count" = 1 ] || fail "$file has $count lines like $pattern, not one"
    awk -v pattern="$pattern" -v line="$line" '$0 ~ pattern { print line; next } { print }' "$file" > "$file.tmp"
    mv "$file.tmp" "$file"
}

indent=$(sed -n 's/^\( *\)const val APP_VERSION = .*/\1/p' "$checkout/$constants_file")

replace_line "$checkout/$gradle_file" '^val projectVersion = ' "val projectVersion = \"$version\""
replace_line "$checkout/$gradle_file" '^val projectVersionSimplified = ' "val projectVersionSimplified = \"$version\""
replace_line "$checkout/$constants_file" '^ *const val APP_VERSION = ' "${indent}const val APP_VERSION = \"$version\""
replace_line "$checkout/$constants_file" '^ *const val APP_VERSION_CODE = ' "${indent}const val APP_VERSION_CODE = $next_code"

[ "$(project_version < "$checkout/$gradle_file")" = "$version" ] &&
    [ "$(project_version_simplified < "$checkout/$gradle_file")" = "$version" ] &&
    [ "$(app_version < "$checkout/$constants_file")" = "$version" ] &&
    [ "$(app_version_code < "$checkout/$constants_file")" = "$next_code" ] ||
    fail "The files don't read back as $version ($next_code)"

echo "Leaf $current ($code) -> $version ($next_code)"
