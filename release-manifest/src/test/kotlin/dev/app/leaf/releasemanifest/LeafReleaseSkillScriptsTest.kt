// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.releasemanifest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The scripts of the leaf-release skill (`.claude/skills/leaf-release/scripts/`): against a repository with copies of
 * Leaf's own version files and an origin, and a stand-in for gh with a release whose manifest `sign-manifest.sh`
 * signed. A change to either format fails here.
 */
@DisabledOnOs(OS.WINDOWS)
class LeafReleaseSkillScriptsTest {
    @TempDir
    lateinit var dir: File

    private val scripts = File("../.claude/skills/leaf-release/scripts").absoluteFile
    private val gradleFile = "app/build.gradle.kts"
    private val constantsFile = "app/src/main/kotlin/dev/app/leaf/AppConstants.kt"

    private lateinit var repository: File
    private lateinit var current: String
    private var currentCode = 0
    private lateinit var next: String

    private val gh get() = File(dir, "gh")
    private val release get() = File(gh, "release")
    private val calls get() = File(gh, "calls.log").takeIf { it.exists() }?.readLines().orEmpty()

    private data class Run(val exitCode: Int, val output: String)

    @BeforeEach
    fun setUp() {
        repository = File(dir, "repository")
        for (path in listOf(gradleFile, constantsFile, "latest.json")) {
            File("../$path").copyTo(File(repository, path))
        }
        val constants = File(repository, constantsFile).readText()
        current = Regex("""const val APP_VERSION = "(.*)"""").find(constants)!!.groupValues[1]
        currentCode = Regex("""const val APP_VERSION_CODE = (\d+)""").find(constants)!!.groupValues[1].toInt()
        next = current.split(".").let { (major, minor, patch) -> "$major.$minor.${patch.toInt() + 1}" }

        git(dir, "init", "-q", "--bare", "origin.git")
        git(repository, "init", "-q", "-b", "main")
        git(repository, "add", ".")
        git(repository, "commit", "-q", "-m", "Leaf $current")
        git(repository, "remote", "add", "origin", File(dir, "origin.git").path)
        git(repository, "push", "-q", "origin", "main")
        git(repository, "tag", "leaf-$current")
        git(repository, "push", "-q", "origin", "refs/tags/leaf-$current")

        gh.mkdirs()
        writeGh()
    }

    // next-version.sh

    @Test
    fun `the next version is a patch by default, or what is asked`() {
        assertEquals("1.11.2", run("next-version.sh", "1.11.1").output)
        assertEquals("1.11.2", run("next-version.sh", "1.11.1", "patch").output)
        assertEquals("1.12.0", run("next-version.sh", "1.11.1", "minor").output)
        assertEquals("2.0.0", run("next-version.sh", "1.11.1", "major").output)
        assertEquals("1.11.10", run("next-version.sh", "1.11.9").output)
        assertEquals("1.13.0", run("next-version.sh", "1.11.1", "1.13.0").output)
    }

    @Test
    fun `a version that isn't newer, or isn't a version, is refused`() {
        for (asked in listOf("1.11.1", "1.11.0", "1.9.99", "1.12", "v1.12.0", "1.12.0-beta", "next")) {
            val result = run("next-version.sh", "1.11.1", asked)
            assertEquals(1, result.exitCode, asked)
            assertTrue(result.output.startsWith("next-version.sh: "), result.output)
        }
    }

    // bump-version.sh

    @Test
    fun `bumping sets the four fields and the code one higher, and changes nothing else`() {
        val result = run("bump-version.sh", repository.path, next)

        assertEquals(0, result.exitCode, result.output)
        assertEquals("Leaf $current ($currentCode) -> $next (${currentCode + 1})", result.output)
        val gradle = File(repository, gradleFile).readText()
        val constants = File(repository, constantsFile).readText()
        assertTrue(gradle.contains("\nval projectVersion = \"$next\"\n"))
        assertTrue(gradle.contains("\nval projectVersionSimplified = \"$next\"\n"))
        assertTrue(constants.contains("\n    const val APP_VERSION = \"$next\"\n"))
        assertTrue(constants.contains("\n    const val APP_VERSION_CODE = ${currentCode + 1}\n"))
        assertEquals(
            listOf("2\t2\t$gradleFile", "2\t2\t$constantsFile"),
            git(repository, "diff", "--numstat").lines().sorted(),
        )
    }

    @Test
    fun `bumping refuses a version that isn't newer, and changes nothing`() {
        for (version in listOf(current, "0.1.0")) {
            val result = run("bump-version.sh", repository.path, version)
            assertEquals(1, result.exitCode)
            assertTrue(result.output.contains("isn't newer than $current"), result.output)
        }
        assertEquals("", git(repository, "status", "--porcelain"))
    }

    @Test
    fun `bumping refuses a version whose tag exists here or on origin`() {
        git(repository, "tag", "leaf-$next")
        assertTrue(run("bump-version.sh", repository.path, next).output.contains("The tag leaf-$next exists already"))

        git(repository, "push", "-q", "origin", "refs/tags/leaf-$next")
        git(repository, "tag", "-d", "leaf-$next")
        val onOrigin = run("bump-version.sh", repository.path, next)

        assertEquals(1, onOrigin.exitCode)
        assertTrue(onOrigin.output.contains("origin has the tag leaf-$next already"), onOrigin.output)
        assertEquals("", git(repository, "status", "--porcelain"))
    }

    @Test
    fun `bumping refuses versions that don't agree`() {
        val gradle = File(repository, gradleFile)
        gradle.writeText(gradle.readText().replace("val projectVersionSimplified = \"$current\"", "val projectVersionSimplified = \"0.0.1\""))

        val result = run("bump-version.sh", repository.path, next)

        assertEquals(1, result.exitCode)
        assertTrue(result.output.contains("The versions don't agree"), result.output)
    }

    // check-draft.sh and publish.sh

    @Test
    fun `a draft with every file, its checksum, the manifest and its signature is complete`() {
        draftRelease(next)

        val result = run("check-draft.sh", next)

        assertEquals(0, result.exitCode, result.output)
        assertEquals(
            "leaf-$next is complete: ${ReleaseFileKind.entries.size} files with their checksums, the manifest and its signature",
            result.output,
        )
    }

    @Test
    fun `a draft that misses anything names it`() {
        draftRelease(next)
        File(release, "leaf-update.json.github.sig").delete()
        File(release, ReleaseFileKind.WINDOWS_X64_SETUP.fileName(next) + ".sha256").delete()
        File(release, ReleaseFileKind.LINUX_ARM64_DEB.fileName(next)).delete()

        val result = run("check-draft.sh", next)

        assertEquals(1, result.exitCode)
        assertEquals(
            "check-draft.sh: leaf-$next is missing: leaf-update.json.github.sig ${ReleaseFileKind.LINUX_ARM64_DEB.fileName(next)}" +
                " ${ReleaseFileKind.WINDOWS_X64_SETUP.fileName(next)}.sha256",
            result.output,
        )
    }

    @Test
    fun `a draft without its manifest isn't signed yet`() {
        draftRelease(next)
        File(release, "leaf-update.json").delete()

        assertTrue(run("check-draft.sh", next).output.contains("has no leaf-update.json yet"))
    }

    @Test
    fun `a release that isn't there, or isn't a draft, or whose manifest is another version's, isn't complete`() {
        assertTrue(run("check-draft.sh", next).output.contains("There's no release leaf-$next yet"))

        draftRelease(next, manifestVersion = current)
        assertTrue(run("check-draft.sh", next).output.contains("leaf-update.json is for \"$current\", not $next"))

        draftRelease(next)
        File(gh, "isDraft").writeText("false\n")
        assertTrue(run("check-draft.sh", next).output.contains("leaf-$next is published already"))
    }

    @Test
    fun `publishing publishes a complete draft with its notes, as the latest`() {
        draftRelease(next)
        val notes = File(dir, "notes.md").apply { writeText("Leaf $next fixes things.\n") }

        val result = run("publish.sh", next, notes.path)

        assertEquals(0, result.exitCode, result.output)
        assertTrue(result.output.endsWith("Published https://github.com/zzhelev/Leaf/releases/tag/leaf-$next"))
        assertTrue(calls.contains("release edit leaf-$next -R zzhelev/Leaf --notes-file ${notes.path} --draft=false --latest"), "$calls")
        assertEquals("Leaf $next fixes things.\n", File(gh, "notes").readText())
    }

    @Test
    fun `an incomplete draft, or no notes, publishes nothing`() {
        draftRelease(next)
        File(release, "leaf-update.json.github.sig").delete()
        val notes = File(dir, "notes.md").apply { writeText("Notes\n") }

        assertEquals(1, run("publish.sh", next, notes.path).exitCode)
        File(release, "leaf-update.json.github.sig").writeText("signature")
        assertEquals(1, run("publish.sh", next, File(dir, "none.md").path).exitCode)

        assertFalse(calls.any { it.startsWith("release edit") }, "$calls")
        assertEquals("true", File(gh, "isDraft").readText().trim())
    }

    // announce.sh

    @Test
    fun `announcing a published release writes latest json as Leaf reads it`() {
        run("bump-version.sh", repository.path, next)
        draftRelease(next)
        File(gh, "isDraft").writeText("false\n")

        val result = run("announce.sh", repository.path, next)

        assertEquals(0, result.exitCode, result.output)
        assertEquals(
            "{\n  \"appVersion\": \"$next\",\n  \"appCode\": ${currentCode + 1},\n" +
                "  \"downloadUrl\": \"https://github.com/zzhelev/Leaf/releases/tag/leaf-$next\"\n}\n",
            File(repository, "latest.json").readText(),
        )
    }

    @Test
    fun `a draft, a missing release, or a checkout of another version is never announced`() {
        val before = File(repository, "latest.json").readText()
        run("bump-version.sh", repository.path, next)

        assertTrue(run("announce.sh", repository.path, next).output.contains("There's no release leaf-$next"))
        draftRelease(next)
        assertTrue(run("announce.sh", repository.path, next).output.contains("leaf-$next is still a draft"))
        File(gh, "isDraft").writeText("false\n")
        assertTrue(run("announce.sh", repository.path, "9.9.9").output.contains("has $next, not 9.9.9"))

        assertEquals(before, File(repository, "latest.json").readText())
    }

    // release-state.sh

    @Test
    fun `the state names the version, what is announced, the last tag and the commits since`() {
        File(repository, "README.md").writeText("Leaf\n")
        git(repository, "add", ".")
        git(repository, "commit", "-q", "-m", "Fix the update download")
        git(repository, "push", "-q", "origin", "main")
        File(gh, "runs").writeText("completed success https://example.invalid/run\n")

        val result = run("release-state.sh", directory = repository)
        val announced = Regex(""""appVersion": "(.*)"""").find(File(repository, "latest.json").readText())!!.groupValues[1]

        assertEquals(0, result.exitCode, result.output)
        assertTrue(result.output.contains("Version on origin/main: $current (code $currentCode)"), result.output)
        assertTrue(result.output.contains("latest.json announces: $announced"), result.output)
        assertTrue(result.output.contains("Last release tag: leaf-$current"), result.output)
        assertTrue(result.output.contains("Commits on origin/main since leaf-$current: 1\n  "), result.output)
        assertTrue(result.output.contains(" Fix the update download\n"), result.output)
        assertTrue(result.output.contains("CI on origin/main: completed success https://example.invalid/run"), result.output)
    }

    @Test
    fun `the state outside a repository says so, and exits 0`() {
        val result = run("release-state.sh", directory = File(dir, "gh"))

        assertEquals(0, result.exitCode)
        assertEquals("Not in a checkout of Leaf.", result.output)
    }

    // Helpers

    /** A draft release in the stand-in: every file and its checksum, and a manifest that sign-manifest.sh signed. */
    private fun draftRelease(version: String, manifestVersion: String = version) {
        release.deleteRecursively()
        release.mkdirs()
        val files = File(dir, "files-$manifestVersion").apply { mkdirs() }
        for (kind in ReleaseFileKind.entries) {
            File(files, kind.fileName(manifestVersion)).writeText(kind.key.repeat(10))
            File(release, kind.fileName(version)).writeText(kind.key.repeat(10))
            File(release, kind.fileName(version) + ".sha256").writeText("not read\n")
        }

        val keys = TestKeys(dir)
        val key = keys.newKey("github-$manifestVersion-${System.nanoTime()}")
        val trusted = File(dir, "trusted-$manifestVersion").apply { writeText("github ${keys.publicKeyLine(key)}\n") }
        val signed = File(dir, "signed-$manifestVersion-${System.nanoTime()}")
        val process = ProcessBuilder(
            File("sign-manifest.sh").absolutePath, manifestVersion, "${currentCode + 1}", files.path, key.path, "github",
            signed.path,
        )
            .redirectErrorStream(true)
            .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
            .also {
                it.environment().remove("SSH_AUTH_SOCK")
                it.environment()["LEAF_TRUSTED_RELEASE_KEYS"] = trusted.path
            }
            .start()
        val output = process.inputStream.readAllBytes().toString(Charsets.UTF_8)
        check(process.waitFor(60, TimeUnit.SECONDS) && process.exitValue() == 0) { "sign-manifest.sh: $output" }

        File(signed, "leaf-update.json").copyTo(File(release, "leaf-update.json"))
        File(signed, "leaf-update.json.github.sig").copyTo(File(release, "leaf-update.json.github.sig"))
        File(gh, "isDraft").writeText("true\n")
    }

    /** gh as the scripts use it: release view, download, edit and list, and run list. */
    private fun writeGh() {
        File(dir, "bin/gh").apply {
            parentFile.mkdirs()
            writeText(
                $$"""
                #!/bin/sh
                state='$${gh.path}'
                printf '%s\n' "$*" >> "$state/calls.log"
                case "$1 $2" in
                    "release view")
                        [ -d "$state/release" ] || { echo "release not found" >&2; exit 1; }
                        case "$*" in
                            *"--json isDraft "*) cat "$state/isDraft" ;;
                            *"--json assets "*) ls "$state/release" ;;
                            *) echo "unexpected: gh $*" >&2; exit 2 ;;
                        esac
                        ;;
                    "release download")
                        shift 3
                        while [ $# -gt 0 ]; do
                            case $1 in
                                -p) name=$2; shift 2 ;;
                                -D) out=$2; shift 2 ;;
                                *) shift ;;
                            esac
                        done
                        cp "$state/release/$name" "$out/$name"
                        ;;
                    "release edit")
                        shift 3
                        while [ $# -gt 0 ]; do
                            case $1 in
                                --notes-file) cp "$2" "$state/notes"; shift 2 ;;
                                --draft=false) echo false > "$state/isDraft"; shift ;;
                                *) shift ;;
                            esac
                        done
                        ;;
                    "run list") [ ! -f "$state/runs" ] || cat "$state/runs" ;;
                    "release list") ;;
                    *) echo "unexpected: gh $*" >&2; exit 2 ;;
                esac
                """.trimIndent() + "\n"
            )
            setExecutable(true)
        }
    }

    private fun run(script: String, vararg arguments: String, directory: File = dir): Run {
        val process = ProcessBuilder(listOf(File(scripts, script).path) + arguments)
            .directory(directory)
            .redirectErrorStream(true)
            .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
            .also {
                it.environment()["PATH"] = "${File(dir, "bin").path}:${System.getenv("PATH")}"
                it.environment()["GIT_CONFIG_GLOBAL"] = "/dev/null"
                it.environment()["GIT_CONFIG_NOSYSTEM"] = "1"
                it.environment()["LEAF_RELEASE_REPOSITORY"] = "zzhelev/Leaf"
            }
            .start()
        val output = process.inputStream.readAllBytes().toString(Charsets.UTF_8)
        check(process.waitFor(60, TimeUnit.SECONDS)) { "$script didn't end" }

        return Run(process.exitValue(), output.trim())
    }

    private fun git(directory: File, vararg arguments: String): String {
        directory.mkdirs()
        val process = ProcessBuilder(listOf("git", "-c", "user.name=Test", "-c", "user.email=test@example.com") + arguments)
            .directory(directory)
            .redirectErrorStream(true)
            .also {
                it.environment()["GIT_CONFIG_GLOBAL"] = "/dev/null"
                it.environment()["GIT_CONFIG_NOSYSTEM"] = "1"
            }
            .start()
        val output = process.inputStream.readAllBytes().toString(Charsets.UTF_8)
        check(process.waitFor(30, TimeUnit.SECONDS) && process.exitValue() == 0) { "git ${arguments.toList()}: $output" }

        return output.trim()
    }
}
