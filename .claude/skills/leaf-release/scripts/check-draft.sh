#!/bin/sh
# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# Whether the draft release leaf-<version> is complete: check-draft.sh <version>
#
# Complete is: a draft, its signed update manifest leaf-update.json for this version, the manifest's signature by the
# release workflow's key (leaf-update.json.github.sig), and every file that the manifest lists with its .sha256.
# Exits 0 when complete, 1 with what's missing otherwise.

set -eu
. "$(dirname "$0")/lib.sh"

[ $# -eq 1 ] || fail "usage: check-draft.sh <version>"
version=$1
is_version "$version" || fail "\"$version\" isn't a version, such as 1.11.2"
tag=leaf-$version

is_draft=$(gh release view "$tag" -R "$repository" --json isDraft --jq .isDraft 2>/dev/null) ||
    fail "There's no release $tag yet: the release workflow makes the draft once every build is done"
[ "$is_draft" = true ] || fail "$tag is published already"

assets=$(gh release view "$tag" -R "$repository" --json assets --jq '.assets[].name')
has_asset() { printf '%s\n' "$assets" | grep -qxF "$1"; }

has_asset leaf-update.json ||
    fail "$tag has no leaf-update.json yet: the sign job waits for approval, or the attach job hasn't run"

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
gh release download "$tag" -R "$repository" -p leaf-update.json -D "$work" >/dev/null ||
    fail "Couldn't download $tag's leaf-update.json"

manifest_version=$(sed -n 's/^ *"appVersion": "\(.*\)",$/\1/p' "$work/leaf-update.json")
[ "$manifest_version" = "$version" ] || fail "$tag's leaf-update.json is for \"$manifest_version\", not $version"

files=$(sed -n 's/^ *"name": "\(.*\)",$/\1/p' "$work/leaf-update.json")
[ -n "$files" ] || fail "$tag's leaf-update.json lists no files"

missing=""
for name in leaf-update.json.github.sig $files; do
    has_asset "$name" || missing="$missing $name"
done
for name in $files; do
    has_asset "$name.sha256" || missing="$missing $name.sha256"
done

[ -z "$missing" ] || fail "$tag is missing:$missing"

echo "$tag is complete: $(printf '%s\n' "$files" | wc -l | tr -d ' ') files with their checksums, the manifest and its signature"
