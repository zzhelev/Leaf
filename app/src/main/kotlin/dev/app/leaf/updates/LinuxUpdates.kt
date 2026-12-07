// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.common.printError
import dev.app.leaf.common.printLog
import dev.app.leaf.common.storage.AppStorage
import dev.app.leaf.common.storage.PACKAGED_JAR_ATTRIBUTE
import dev.app.leaf.domain.AppFilesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.jar.JarFile
import java.util.zip.ZipException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LinuxUpdates"

/** The `Main-Class` of Leaf's jar (`fatJarLinux` in app/build.gradle.kts), which an update's jar must have too. */
private const val LEAF_MAIN_CLASS = "dev.app.leaf.MainKt"

/** The `.deb`'s package name (`linux.packageName` in app/build.gradle.kts). */
const val LEAF_PACKAGE = "leaf"

/** How long installing the `.deb` may take, the password prompt included. */
private const val APT_TIMEOUT_SECONDS = 30 * 60L

/** How long apt-get waits for another apt, such as an unattended upgrade, to let go of dpkg's lock. */
private const val DPKG_LOCK_TIMEOUT_SECONDS = 120

/** pkexec's own exit codes: the user closed the password prompt, or pkexec couldn't run the program as root. */
private const val PKEXEC_DISMISSED = 126
private const val PKEXEC_NOT_AUTHORIZED = 127

/**
 * What pkexec says when nothing can ask for the password: no polkit agent, and, without one, no terminal for a text
 * prompt of its own, as for a program that a desktop started (polkit 124, Ubuntu 24.04).
 */
private val NO_AGENT = listOf("No authentication agent", "Error creating textual authentication agent")

/** Where programs are when Leaf's PATH, as a desktop launcher gives it, lacks them. */
private val SYSTEM_PROGRAM_FOLDERS = listOf("/usr/bin", "/bin", "/usr/sbin", "/sbin")

/** The program [name] on [path], or in the system's folders, or null when it's nowhere. */
fun linuxProgram(name: String, path: String? = System.getenv("PATH")): String? =
    (path.orEmpty().split(':').filter { it.startsWith("/") } + SYSTEM_PROGRAM_FOLDERS)
        .map { File(it, name) }
        .firstOrNull { it.isFile && it.canExecute() }
        ?.path

/** The programs that install the `.deb`: pkexec is null where the system has none, as WSL and minimal systems. */
data class LinuxPrograms(
    val pkexec: String?,
    val aptGet: String?,
    val dpkgDeb: String = "dpkg-deb",
    val dpkgQuery: String = "dpkg-query",
) {
    companion object {
        fun find() = LinuxPrograms(
            pkexec = linuxProgram("pkexec"),
            aptGet = linuxProgram("apt-get"),
            dpkgDeb = linuxProgram("dpkg-deb") ?: "dpkg-deb",
            dpkgQuery = linuxProgram("dpkg-query") ?: "dpkg-query",
        )
    }
}

/**
 * The jar that runs this Leaf: [codeSource], where Leaf's classes come from, when it's Leaf's packaged jar. A link is
 * followed to its file, which the update then replaces, so that the link goes on pointing at Leaf.
 */
fun linuxJarOf(codeSource: File?, isPackagedJar: (File?) -> Boolean = AppStorage::isPackagedJar): File? {
    if (codeSource == null || !isPackagedJar(codeSource)) return null

    return try {
        codeSource.toPath().toRealPath().toFile()
    } catch (e: IOException) {
        null
    }
}

/** Whether Leaf can replace the jar that runs it, or the user downloads the release by hand. */
sealed interface LinuxJarPlace {
    data class Updatable(val jar: File) : LinuxJarPlace

    /** [reason] says why, for the user. */
    data class ByHand(val reason: String) : LinuxJarPlace
}

fun linuxJarPlace(jar: File?, canWrite: (File) -> Boolean = { Files.isWritable(it.toPath()) }): LinuxJarPlace {
    val folder = jar?.parentFile

    return when {
        jar == null || folder == null -> LinuxJarPlace.ByHand("Leaf can't tell which jar runs it.")
        // A rename replaces the jar, which needs its folder only
        !canWrite(folder) -> LinuxJarPlace.ByHand("Leaf can't write to ${folder.path}.")
        else -> LinuxJarPlace.Updatable(jar)
    }
}

/** What preparing an update's jar or `.deb` came to. */
sealed interface LinuxPrepared {
    /** [file] is the release's file, checked: the jar next to the running one, or the `.deb`. */
    data class Ready(val file: File) : LinuxPrepared

    /** The file isn't the release's: [reason] says why, for the user. */
    data class Refused(val reason: String) : LinuxPrepared

    /** Something on this computer failed: [reason] says why, for the user. */
    data class Failed(val reason: String) : LinuxPrepared
}

/** What installing the `.deb` while Leaf runs came to. */
sealed interface DebInstall {
    data object Installed : DebInstall

    /** The user closed the password prompt: nothing changed. */
    data object Dismissed : DebInstall

    /** Nothing can ask for the user's password here, so the user installs it from a terminal. */
    data object NoPasswordPrompt : DebInstall

    /** pkexec or apt-get failed: [reason] says why, for the user, and [details] what they printed. */
    data class Failed(val reason: String, val details: String? = null) : DebInstall
}

@Serializable
enum class LinuxInstallKind { JAR, DEB }

/** An update on Linux, kept in `install.json` for the next start, which completes it. */
@Serializable
data class LinuxInstallRecord(
    val kind: LinuxInstallKind,
    val from: String,
    val to: String,
    /** The jar that runs Leaf, or the `.deb`'s launcher. */
    val target: String,
    /** The release's jar next to [target], which the script moves into its place, or the downloaded `.deb`. */
    val prepared: String,
    /** Where the script moves the installed jar, which the new Leaf deletes once it runs. */
    val old: String? = null,
    /** Where the script moves the new jar when it didn't start, putting [old] back. */
    val failed: String? = null,
)

/**
 * Installs a release over the Linux Leaf that runs (fork-only, docs/fork/auto-update.md, section 17):
 * - the jar: [prepareJar] copies the release's jar next to the running one and checks it, [startJarInstall] starts the
 *   script that renames it over the running jar once Leaf has quit and starts it with the same java and options;
 * - the `.deb`: [prepareDeb] checks the package, [installDeb] installs it with `pkexec apt-get install` while Leaf runs,
 *   and [startRestart] starts Leaf's launcher again once Leaf has quit.
 *
 * [finishAtStart], early in the next start, completes either.
 */
@Singleton
class LinuxUpdates(
    private val updatesFolder: () -> File,
    val programs: LinuxPrograms = LinuxPrograms.find(),
    private val waits: InstallWaits = InstallWaits(),
) {
    @Inject
    constructor(appFilesManager: AppFilesManager) : this(
        updatesFolder = { File(appFilesManager.getAppFolder(), ReleaseUpdates.UPDATES_FOLDER_NAME) },
    )

    private val record get() = File(updatesFolder(), InstallFiles.RECORD)
    private val log get() = File(updatesFolder(), InstallFiles.LOG)

    /**
     * Copies the release's [download] next to [jar], as the hidden `.Leaf-<version>.jar`, with the jar's permissions,
     * and checks the copy: a jar whose manifest is Leaf's packaged one, of [version]. The download is deleted once the
     * copy checks out; otherwise no copy is kept.
     */
    suspend fun prepareJar(download: File, jar: File, version: String): LinuxPrepared = withContext(Dispatchers.IO) {
        val copy = File(jar.parentFile, ".Leaf-$version.jar")
        var isReady = false

        try {
            deleteInstallFile(copy)

            try {
                Files.copy(download.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING)
                keepPermissionsOf(jar, copy)
            } catch (e: IOException) {
                printError(TAG, "Copying $download to $copy failed: $e")
                return@withContext LinuxPrepared.Failed("Leaf couldn't copy ${download.name} to ${copy.parent}: ${e.message}")
            }

            if (copy.length() != download.length()) {
                return@withContext LinuxPrepared.Failed("Leaf couldn't copy all of ${download.name} to ${copy.parent}.")
            }

            val attributes = try {
                JarFile(copy).use { it.manifest?.mainAttributes }
            } catch (e: ZipException) {
                null
            } catch (e: IOException) {
                printError(TAG, "Reading $copy failed: $e")
                return@withContext LinuxPrepared.Failed("Leaf couldn't read ${download.name}: ${e.message}")
            }

            val appVersion = attributes?.getValue("Implementation-Version")

            when {
                attributes == null -> refused("${download.name} isn't a jar.")
                attributes.getValue(PACKAGED_JAR_ATTRIBUTE) != "true" ||
                    attributes.getValue("Main-Class") != LEAF_MAIN_CLASS -> refused("${download.name} isn't Leaf's jar.")

                appVersion != version -> refused("${download.name} is version $appVersion, not $version.")
                else -> {
                    isReady = true
                    download.delete()
                    printLog(TAG, "Prepared $copy")
                    LinuxPrepared.Ready(copy)
                }
            }
        } finally {
            if (!isReady) deleteInstallFile(copy)
        }
    }

    /**
     * Starts the script that renames [copy] over [jar] once this Leaf (its process) has quit, and keeps what it does
     * in `install.json`, for the next start. The caller then quits Leaf. With [reopen], the script starts the new jar
     * with [javaCommand], Leaf's java and its options, and puts the old jar back when the new one doesn't start;
     * without it (When Leaf quits), the new Leaf finishes the install the next time it starts.
     */
    fun startJarInstall(
        jar: File,
        copy: File,
        from: String,
        to: String,
        javaCommand: List<String>,
        pid: Long = ProcessHandle.current().pid(),
        reopen: Boolean = true,
    ) {
        val folder = updatesFolder().apply { mkdirs() }
        val install = LinuxInstallRecord(
            kind = LinuxInstallKind.JAR,
            from = from,
            to = to,
            target = jar.path,
            prepared = copy.path,
            old = File(jar.parentFile, ".Leaf-$from-old.jar").path,
            failed = File(jar.parentFile, ".Leaf-$to-failed.jar").path,
        )
        writeRecord(install)
        File(folder, InstallFiles.OUTCOME).delete()
        val script = File(folder, INSTALL_JAR_SCRIPT).apply { writeText(JAR_INSTALL_SCRIPT) }
        log.writeText("")

        printLog(TAG, "Installing Leaf $to over $jar once Leaf quits" + if (reopen) ", then starting it" else "")

        startScript(
            listOf(
                "/bin/sh", script.path, pid.toString(), install.target, install.prepared, checkNotNull(install.old),
                checkNotNull(install.failed), from, to, log.path,
            ) + javaCommand,
            reopen,
        )
    }

    /**
     * Checks that [deb] is Leaf's package of [version], for [architecture] (`amd64`, `arm64`), with dpkg-deb. The
     * `.deb` stays in the updates folder, where apt installs it from.
     */
    suspend fun prepareDeb(deb: File, version: String, architecture: String): LinuxPrepared = withContext(Dispatchers.IO) {
        val read = runCommand(programs.dpkgDeb, "--field", deb.path, "Package", "Version", "Architecture")

        if (read.exitCode == -1) {
            printError(TAG, "Running dpkg-deb failed: ${read.output}")
            return@withContext LinuxPrepared.Failed("Leaf couldn't read ${deb.name}: ${read.output.trim()}")
        }

        if (read.exitCode != 0) {
            printError(TAG, "dpkg-deb can't read $deb: ${read.output}")
            return@withContext refused("${deb.name} isn't a package that apt can install.")
        }

        val fields = debFields(read.output)
        val packageVersion = fields["Version"]

        when {
            fields["Package"] != LEAF_PACKAGE -> refused("${deb.name} is the package ${fields["Package"]}, not Leaf's.")
            packageVersion == null || !isDebVersionOf(packageVersion, version) ->
                refused("${deb.name} is version $packageVersion, not $version.")

            fields["Architecture"] != architecture ->
                refused("${deb.name} is for ${fields["Architecture"]}, not $architecture.")

            else -> {
                printLog(TAG, "Checked $deb")
                LinuxPrepared.Ready(deb)
            }
        }
    }

    /**
     * Keeps the `.deb` of [to] in `install.json`, so that the next start of that version, however it was installed
     * (by [installDeb], or by the user from a terminal), says that Leaf was updated and deletes the `.deb`.
     */
    fun recordDeb(deb: File, launcher: File, from: String, to: String) {
        updatesFolder().mkdirs()
        writeRecord(LinuxInstallRecord(LinuxInstallKind.DEB, from = from, to = to, target = launcher.path, prepared = deb.path))
        File(updatesFolder(), InstallFiles.OUTCOME).delete()
    }

    /** The command that installs [deb] from a terminal, where nothing can ask for the user's password. */
    fun aptInstallCommand(deb: File, home: String? = System.getProperty("user.home")): String =
        "sudo apt install ${shownPath(deb.absolutePath, home)}"

    /**
     * Installs [deb] with `pkexec apt-get install`, while Leaf runs: the desktop asks for the user's password. Then
     * the installed package must be of [to].
     */
    suspend fun installDeb(deb: File, to: String): DebInstall = withContext(Dispatchers.IO) {
        val pkexec = programs.pkexec ?: return@withContext DebInstall.NoPasswordPrompt
        val aptGet = programs.aptGet ?: return@withContext DebInstall.Failed("Leaf can't find apt-get.")

        printLog(TAG, "Installing $deb with apt-get")
        val install = runCommand(
            pkexec, aptGet, "install", "-y", "-o", "DPkg::Lock::Timeout=$DPKG_LOCK_TIMEOUT_SECONDS", deb.absolutePath,
            timeoutSeconds = APT_TIMEOUT_SECONDS,
        )

        when (install.exitCode) {
            0 -> {
                val installed = runCommand(programs.dpkgQuery, "--show", "--showformat=\${Version}", LEAF_PACKAGE).output.trim()

                if (isDebVersionOf(installed, to)) {
                    printLog(TAG, "apt-get installed Leaf $installed")
                    DebInstall.Installed
                } else {
                    printError(TAG, "After apt-get, the package leaf is at \"$installed\": ${install.output}")
                    DebInstall.Failed("apt-get ran, but Leaf's package is at version $installed, not $to.", install.output)
                }
            }

            PKEXEC_DISMISSED -> {
                printLog(TAG, "The password prompt was closed")
                DebInstall.Dismissed
            }

            else -> if (install.exitCode == PKEXEC_NOT_AUTHORIZED && NO_AGENT.any { it in install.output }) {
                printLog(TAG, "pkexec has no agent to ask for the password: ${install.output.trim()}")
                DebInstall.NoPasswordPrompt
            } else {
                printError(TAG, "Installing $deb failed with ${install.exitCode}: ${install.output}")
                DebInstall.Failed(aptFailure(install), install.output.trim().ifEmpty { null })
            }
        }
    }

    /** Starts the script that starts [launcher] once this Leaf (its process) has quit, after [installDeb]. */
    fun startRestart(launcher: File, to: String, pid: Long = ProcessHandle.current().pid()) {
        val folder = updatesFolder().apply { mkdirs() }
        val script = File(folder, RESTART_SCRIPT).apply { writeText(RESTART_AFTER_APT_SCRIPT) }
        log.writeText("")

        printLog(TAG, "Starting $launcher once Leaf quits")
        startScript(listOf("/bin/sh", script.path, pid.toString(), launcher.path, to, log.path), reopen = true)
    }

    /** Deletes a prepared `.deb` that won't be installed, and its record. */
    fun discardDeb(deb: File) {
        deleteInstallFile(deb)

        if (readRecord()?.prepared == deb.path) record.delete()
    }

    /**
     * Completes an install, early in a start. A new jar at [place] deletes the old one, which tells the script that it
     * runs; the jar from before, back after a failed install, deletes what the install left. A new `.deb`, from the
     * launcher at [place], deletes the downloaded package. Either way, what came of it is kept for [takeOutcome]. A
     * `.deb` that isn't installed yet, and another Leaf, leave it as it is.
     */
    fun finishAtStart(version: String, place: File?) {
        val install = readRecord() ?: return
        val isNew = version == install.to && place?.path == install.target

        when {
            isNew -> {
                if (install.kind == LinuxInstallKind.DEB) deleteInstallFile(File(install.prepared))
                install.old?.let { deleteInstallFile(File(it)) }
                install.failed?.let { deleteInstallFile(File(it)) }
                writeInstallOutcome(updatesFolder(), InstallOutcome(install.from, install.to, isUpdated = true))
                printLog(TAG, "Updated from Leaf ${install.from} to ${install.to}")
            }

            install.kind == LinuxInstallKind.JAR && version == install.from -> {
                deleteInstallFile(File(install.prepared))
                install.failed?.let { deleteInstallFile(File(it)) }
                val reason = failureInInstallLog(updatesFolder()) ?: "Leaf ${install.to} wasn't installed."
                writeInstallOutcome(updatesFolder(), InstallOutcome(install.from, install.to, isUpdated = false, reason = reason))
                printError(TAG, "Updating to Leaf ${install.to} failed: $reason")
            }

            else -> return
        }

        record.delete()
    }

    /** What the last install came to, once: the next call has none. */
    fun takeOutcome(): InstallOutcome? = takeInstallOutcome(updatesFolder())

    private fun startScript(command: List<String>, reopen: Boolean) {
        ProcessBuilder(command)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log))
            .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
            .also {
                val environment = it.environment()
                environment["LEAF_UPDATE_REOPEN"] = if (reopen) "1" else "0"
                environment["LEAF_UPDATE_WAIT_QUIT"] = waits.forQuit.toString()
                environment["LEAF_UPDATE_WAIT_START"] = waits.forStart.toString()
                environment["LEAF_UPDATE_WAIT_SLOW_START"] = waits.forSlowStart.toString()
            }
            .start()
    }

    private fun writeRecord(install: LinuxInstallRecord) {
        record.writeText(installJson.encodeToString(LinuxInstallRecord.serializer(), install))
    }

    private fun readRecord(): LinuxInstallRecord? = try {
        record.takeIf { it.isFile }?.let { installJson.decodeFromString(LinuxInstallRecord.serializer(), it.readText()) }
    } catch (e: SerializationException) {
        printError(TAG, "Can't read ${record.path}: $e")
        record.delete()
        null
    } catch (e: IllegalArgumentException) {
        printError(TAG, "Can't read ${record.path}: $e")
        record.delete()
        null
    }

    private fun refused(reason: String): LinuxPrepared.Refused {
        printError(TAG, reason)

        return LinuxPrepared.Refused(reason)
    }

    companion object {
        const val INSTALL_JAR_SCRIPT = "install-jar.sh"
        const val RESTART_SCRIPT = "restart-after-apt.sh"
    }
}

/** The `Key: value` lines that `dpkg-deb --field` prints. */
internal fun debFields(output: String): Map<String, String> = output.lines()
    .mapNotNull { line -> line.split(":", limit = 2).takeIf { it.size == 2 } }
    .associate { (key, value) -> key.trim() to value.trim() }

/** Whether a package's version is [version]: jpackage writes it as it is (`1.12.0`), and a release number (`1.12.0-1`) counts too. */
internal fun isDebVersionOf(packageVersion: String, version: String): Boolean =
    packageVersion == version || Regex(Regex.escape(version) + "-[0-9]+").matches(packageVersion)

/** What failed in [result], for the user: pkexec's message when pkexec failed, else apt-get's last error line. */
private fun aptFailure(result: CommandResult): String {
    val lines = result.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val error = when (result.exitCode) {
        PKEXEC_NOT_AUTHORIZED -> lines.firstOrNull()
        else -> lines.lastOrNull { it.startsWith("E: ") }?.removePrefix("E: ")
    }

    return error ?: "apt-get stopped with exit code ${result.exitCode}."
}

/** [path] as a shell reads it: `~/` for the home folder where nothing needs quoting, else in single quotes if needed. */
internal fun shownPath(path: String, home: String?): String {
    val isPlain = path.all { it.isLetterOrDigit() || it in "/._-+@%:,=" }

    return when {
        isPlain && home != null && home != "/" && path.startsWith("$home/") -> "~/" + path.removePrefix("$home/")
        isPlain -> path
        else -> "'" + path.replace("'", "'\\''") + "'"
    }
}

/** Gives [copy] the POSIX permissions of [jar], so that a jar marked executable stays so. */
private fun keepPermissionsOf(jar: File, copy: File) {
    try {
        Files.setPosixFilePermissions(copy.toPath(), Files.getPosixFilePermissions(jar.toPath()))
    } catch (e: UnsupportedOperationException) {
        // A file system without POSIX permissions keeps the copy's
    }
}

/**
 * The script that installs a prepared jar once Leaf has quit. Its arguments: Leaf's process, the jar, the prepared
 * copy, where the jar goes aside, where a new jar that didn't start goes, both versions, and its log; then the command
 * that starts a jar without the jar: Leaf's java and its options. A line `failed: <reason>` in the log is what the next
 * start tells the user.
 */
private val JAR_INSTALL_SCRIPT = """
    #!/bin/sh
    # Leaf's update of its Linux jar (docs/fork/auto-update.md, section 17), written by Leaf into its updates folder
    pid=${'$'}1; jar=${'$'}2; prepared=${'$'}3; old=${'$'}4; failed=${'$'}5; from=${'$'}6; to=${'$'}7; log=${'$'}8
    shift 8

    say() { echo "${'$'}(date '+%H:%M:%S') ${'$'}*" >> "${'$'}log"; }
    # Starts the jar with Leaf's java and options ("${'$'}@"), out of this script's way, and notes its process
    start_jar() { started=${'$'}(sh -c '"${'$'}@" -jar "${'$'}0" > /dev/null 2>&1 < /dev/null & echo ${'$'}!' "${'$'}jar" "${'$'}@"); }
    # A process that ended but whose parent hasn't reaped it yet (a zombie) counts as ended
    alive() { kill -0 "${'$'}1" 2> /dev/null && [ "${'$'}(ps -o stat= -p "${'$'}1" 2> /dev/null | cut -c 1)" != Z ]; }
    running() { [ -n "${'$'}{started:-}" ] && alive "${'$'}started"; }
    reopens() { [ "${'$'}{LEAF_UPDATE_REOPEN:-1}" = 1 ]; }

    # 1. Leaf quits
    waited=0
    while alive "${'$'}pid"; do
        if [ "${'$'}waited" -ge "${'$'}((LEAF_UPDATE_WAIT_QUIT * 5))" ]; then say "failed: Leaf ${'$'}from didn't quit."; exit 1; fi
        sleep 0.2; waited=${'$'}((waited + 1))
    done
    say "Leaf ${'$'}from quit"

    # 2. The swap: renames in one folder, which are all or nothing
    if ! mv -f "${'$'}jar" "${'$'}old" >> "${'$'}log" 2>&1; then
        say "failed: Leaf couldn't move ${'$'}jar aside."
        if reopens; then start_jar "${'$'}@"; fi; exit 1
    fi
    if ! mv -f "${'$'}prepared" "${'$'}jar" >> "${'$'}log" 2>&1; then
        mv -f "${'$'}old" "${'$'}jar" >> "${'$'}log" 2>&1
        say "failed: Leaf couldn't move Leaf ${'$'}to into place."
        if reopens; then start_jar "${'$'}@"; fi; exit 1
    fi
    say "Leaf ${'$'}to is in place"
    if ! reopens; then say "Leaf ${'$'}to deletes Leaf ${'$'}from when it first starts"; exit 0; fi
    start_jar "${'$'}@"

    # 3. The new Leaf deletes the old jar once it runs. One that's still starting is waited for, not undone
    waited=0
    while [ -e "${'$'}old" ]; do
        if [ "${'$'}waited" -ge "${'$'}((LEAF_UPDATE_WAIT_START * 5))" ]; then
            if running && [ "${'$'}waited" -lt "${'$'}(((LEAF_UPDATE_WAIT_START + LEAF_UPDATE_WAIT_SLOW_START) * 5))" ]; then
                :
            elif running; then
                say "Leaf ${'$'}to runs, and hasn't deleted Leaf ${'$'}from yet"; exit 0
            else
                mv -f "${'$'}jar" "${'$'}failed" >> "${'$'}log" 2>&1
                mv -f "${'$'}old" "${'$'}jar" >> "${'$'}log" 2>&1
                say "failed: Leaf ${'$'}to didn't start."
                start_jar "${'$'}@"; exit 1
            fi
        fi
        sleep 0.2; waited=${'$'}((waited + 1))
    done
    say "updated to Leaf ${'$'}to"
""".trimIndent() + "\n"

/** The script that starts Leaf's launcher once Leaf has quit, after apt installed the new version. */
private val RESTART_AFTER_APT_SCRIPT = """
    #!/bin/sh
    # Starts Leaf again after apt updated it (docs/fork/auto-update.md, section 17), written by Leaf into its updates folder
    pid=${'$'}1; launcher=${'$'}2; to=${'$'}3; log=${'$'}4

    say() { echo "${'$'}(date '+%H:%M:%S') ${'$'}*" >> "${'$'}log"; }
    # A process that ended but whose parent hasn't reaped it yet (a zombie) counts as ended
    alive() { kill -0 "${'$'}1" 2> /dev/null && [ "${'$'}(ps -o stat= -p "${'$'}1" 2> /dev/null | cut -c 1)" != Z ]; }

    waited=0
    while alive "${'$'}pid"; do
        if [ "${'$'}waited" -ge "${'$'}((LEAF_UPDATE_WAIT_QUIT * 5))" ]; then say "Leaf didn't quit, so it isn't started again"; exit 1; fi
        sleep 0.2; waited=${'$'}((waited + 1))
    done
    "${'$'}launcher" > /dev/null 2>&1 < /dev/null &
    say "started Leaf ${'$'}to"
""".trimIndent() + "\n"
