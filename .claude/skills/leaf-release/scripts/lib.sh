# SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
# SPDX-License-Identifier: AGPL-3.0-only

# What the leaf-release skill's scripts share. Sourced, not run.

repository=${LEAF_RELEASE_REPOSITORY:-zzhelev/Leaf}
gradle_file=app/build.gradle.kts
constants_file=app/src/main/kotlin/dev/app/leaf/AppConstants.kt

fail() {
    echo "$(basename "$0"): $*" >&2
    exit 1
}

# Three numbers, as ReleaseManifest.kt's isReleaseVersion
is_version() {
    case $1 in
        '' | *[!0-9.]* | .* | *. | *..*) return 1 ;;
    esac
    [ "$(printf %s "$1" | tr -cd . | wc -c | tr -d ' ')" = 2 ]
}

# Whether version $1 is newer than version $2
is_newer() {
    [ "$1" != "$2" ] && [ "$(printf '%s\n%s\n' "$1" "$2" | sort -t . -k 1,1n -k 2,2n -k 3,3n | tail -n 1)" = "$1" ]
}

# The four places of a version, read from a file's text on stdin
project_version() { sed -n 's/^val projectVersion = "\(.*\)"$/\1/p'; }
project_version_simplified() { sed -n 's/^val projectVersionSimplified = "\(.*\)"$/\1/p'; }
app_version() { sed -n 's/^ *const val APP_VERSION = "\(.*\)"$/\1/p'; }
app_version_code() { sed -n 's/^ *const val APP_VERSION_CODE = \([0-9][0-9]*\)$/\1/p'; }
