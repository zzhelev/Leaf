// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.eclipse.jgit.util.FileUtils
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/** The files that an install keeps in the updates folder, on every system (docs/fork/auto-update.md, step 3). */
object InstallFiles {
    /** What the install does, for the next start to complete it. */
    const val RECORD = "install.json"

    /** What it came to, which the next start keeps for the dialog or the strip. */
    const val OUTCOME = "install-outcome.json"

    /** What the install script did. A line `failed: <reason>` is what the next start tells the user. */
    const val LOG = "install.log"
}

/** What the last install came to, for the next start to tell the user. */
@Serializable
data class InstallOutcome(val from: String, val to: String, val isUpdated: Boolean, val reason: String? = null)

/** How an install script waits, in seconds: tests make them short. */
data class InstallWaits(val forQuit: Int = 120, val forStart: Int = 30, val forSlowStart: Int = 120)

internal val installJson = Json { ignoreUnknownKeys = true }

/** Keeps [value] for [takeInstallOutcome]. */
internal fun writeInstallOutcome(folder: File, value: InstallOutcome) {
    File(folder, InstallFiles.OUTCOME).writeText(installJson.encodeToString(InstallOutcome.serializer(), value))
}

/** What the last install came to, once: the next call has none. */
internal fun takeInstallOutcome(folder: File): InstallOutcome? {
    val file = File(folder, InstallFiles.OUTCOME)
    val read = try {
        if (file.isFile) installJson.decodeFromString(InstallOutcome.serializer(), file.readText()) else null
    } catch (e: SerializationException) {
        null
    }

    file.delete()

    return read
}

/** The reason that the install script's log gives, from its last `failed: ` line. */
internal fun failureInInstallLog(folder: File): String? = File(folder, InstallFiles.LOG)
    .takeIf { it.isFile }
    ?.readLines()
    ?.lastOrNull { it.contains("failed: ") }
    ?.substringAfter("failed: ")

internal data class CommandResult(val exitCode: Int, val output: String)

/** Runs [command] with nothing on its input, and gives its exit code and what it printed, both streams in one. */
internal fun runCommand(vararg command: String, timeoutSeconds: Long = 60): CommandResult = try {
    val process = ProcessBuilder(*command)
        .redirectErrorStream(true)
        .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
        .start()
    val output = process.inputStream.readAllBytes().toString(Charsets.UTF_8)

    if (process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
        CommandResult(process.exitValue(), output)
    } else {
        process.destroyForcibly()
        CommandResult(-1, "${command.first()} didn't end in $timeoutSeconds s")
    }
} catch (e: IOException) {
    CommandResult(-1, e.message ?: e.toString())
}

/** Deletes [file], a folder with what's in it, without following links. */
internal fun deleteInstallFile(file: File) {
    if (file.exists() || Files.isSymbolicLink(file.toPath())) {
        FileUtils.delete(file, FileUtils.RECURSIVE or FileUtils.SKIP_MISSING or FileUtils.IGNORE_ERRORS)
    }
}
