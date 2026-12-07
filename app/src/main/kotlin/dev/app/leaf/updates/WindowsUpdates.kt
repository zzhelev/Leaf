// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.common.printError
import dev.app.leaf.common.printLog
import dev.app.leaf.domain.AppFilesManager
import dev.app.leaf.releasemanifest.ReleaseFileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.eclipse.jgit.util.FileUtils
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipException
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "WindowsUpdates"

private const val LEAF_EXE = "Leaf.exe"

/** jpackage's configuration file, which every Leaf for Windows has, with its version as a Java option. */
private const val LEAF_CFG = "app/Leaf.cfg"
private const val VERSION_OPTION = "-Djpackage.app-version="

/** The classpath resource of the helper that installs an update once Leaf has quit. */
private const val HELPER_RESOURCE = "/updates/install-windows.ps1"

/** How a Leaf for Windows takes an update: from the release's installer, or by swapping the portable ZIP's folder. */
enum class WindowsInstallKind(val key: String) {
    SETUP("setup"),
    PORTABLE("portable"),
}

fun windowsInstallKindOf(kind: ReleaseFileKind?): WindowsInstallKind? = when (kind) {
    ReleaseFileKind.WINDOWS_X64_SETUP -> WindowsInstallKind.SETUP
    ReleaseFileKind.WINDOWS_X64_PORTABLE -> WindowsInstallKind.PORTABLE
    else -> null
}

/** The folder that holds `Leaf.exe`, from jpackage's launcher (`jpackage.app-path`), such as `C:\Program Files\Leaf`. */
fun windowsFolderOf(launcher: String?): File? =
    launcher?.takeIf { it.isNotBlank() }?.let { File(it).absoluteFile.parentFile }

/** The version of the Leaf for Windows in [folder], from jpackage's configuration file, or null. */
fun windowsLeafVersion(folder: File): String? {
    val cfg = File(folder, LEAF_CFG)

    if (!cfg.isFile) return null

    return cfg.readLines().firstNotNullOfOrNull { line ->
        line.indexOf(VERSION_OPTION).takeIf { it >= 0 }?.let { line.substring(it + VERSION_OPTION.length).trim() }
    }
}

/** Whether a file can be made in [folder], tried, as Windows' rules (UAC, Controlled folder access) aren't all in its ACL. */
fun canCreateFileIn(folder: File): Boolean = try {
    Files.deleteIfExists(Files.createTempFile(folder.toPath(), ".leaf-write-check-", ".tmp"))
    true
} catch (e: IOException) {
    false
} catch (e: SecurityException) {
    false
}

/** Whether Leaf can install an update over the folder that it runs from, or the user installs it by hand. */
sealed interface WindowsInstallPlace {
    data class Updatable(val kind: WindowsInstallKind, val folder: File) : WindowsInstallPlace

    /** [reason] says why, for the user, who downloads the release from its page. */
    data class ByHand(val reason: String) : WindowsInstallPlace
}

/**
 * Where an update of [kind] goes: the installer installs into its own folder, as administrator, so it only needs to
 * know it; the portable ZIP's folder is swapped for the new one next to it, which needs both to be written.
 */
fun windowsInstallPlace(
    kind: WindowsInstallKind?,
    folder: File?,
    canWrite: (File) -> Boolean = ::canCreateFileIn,
): WindowsInstallPlace {
    val parent = folder?.parentFile

    return when {
        kind == null -> WindowsInstallPlace.ByHand("This copy of Leaf wasn't installed from a release, so it can't update itself.")
        folder == null -> WindowsInstallPlace.ByHand("Leaf can't tell where it's installed.")
        kind == WindowsInstallKind.SETUP -> WindowsInstallPlace.Updatable(kind, folder)
        parent == null -> WindowsInstallPlace.ByHand("Leaf can't update a copy at the top of ${folder.path}.")
        !canWrite(parent) -> WindowsInstallPlace.ByHand("Leaf can't write to ${parent.path}.")
        !canWrite(folder) -> WindowsInstallPlace.ByHand("Leaf can't write to ${folder.path}.")
        else -> WindowsInstallPlace.Updatable(kind, folder)
    }
}

/** An update that the helper installs once Leaf has quit, kept in `install.json` for the next start. */
@Serializable
data class WindowsInstallRecord(
    /** [WindowsInstallKind.key]. */
    val kind: String,
    val from: String,
    val to: String,
    /** The folder that Leaf runs from, which the update replaces. */
    val folder: String,
    /** The installer, or the portable ZIP unpacked next to [folder]. */
    val prepared: String,
    /** Portable: where the helper moves [folder], which the new Leaf deletes once it runs. */
    val old: String? = null,
    /** Portable: where the helper moves a new Leaf that didn't start, putting [old] back. */
    val failed: String? = null,
)

/** How the helper waits, in seconds: tests make them short. */
data class WindowsInstallWaits(
    val forQuit: Int = 120,
    /** For a folder whose file something holds open (another program, a virus scan) to be moved. */
    val forUnlock: Int = 30,
    val forStart: Int = 30,
    val forSlowStart: Int = 120,
)

/**
 * Installs a release over the Leaf for Windows that runs (fork-only, docs/fork/auto-update.md, section 18):
 * [prepare] makes the downloaded file ready (the installer as it is, the portable ZIP unpacked next to Leaf's folder),
 * [startInstall] starts the PowerShell helper that installs it once Leaf has quit, and [finishAtStart], early in the
 * next start, completes it.
 */
@Singleton
class WindowsUpdates(
    private val updatesFolder: () -> File,
    /** Windows PowerShell; tests on other systems give a stand-in. */
    private val powershell: List<String> = listOf(windowsPowerShell()),
    /** Added to the helper's environment: tests give stand-ins. */
    private val environment: Map<String, String> = emptyMap(),
    private val waits: WindowsInstallWaits = WindowsInstallWaits(),
) {
    @Inject
    constructor(appFilesManager: AppFilesManager) : this(
        updatesFolder = { File(appFilesManager.getAppFolder(), ReleaseUpdates.UPDATES_FOLDER_NAME) },
    )

    // An installer's SHA-256 when it was prepared, right after its download checked it, for the helper to check again
    private val setupHashes = ConcurrentHashMap<String, String>()

    private val record get() = File(updatesFolder(), INSTALL_RECORD)
    private val outcome get() = File(updatesFolder(), INSTALL_OUTCOME)
    private val log get() = File(updatesFolder(), INSTALL_LOG)

    /**
     * Makes [file] ready to install over [folder] as [version]: the installer stays where it was downloaded; the
     * portable ZIP is unpacked next to [folder], as `<folder>.update-<version>`, checked, and deleted.
     */
    suspend fun prepare(kind: WindowsInstallKind, file: File, folder: File, version: String): InstallPreparation =
        withContext(Dispatchers.IO) {
            when (kind) {
                WindowsInstallKind.SETUP -> prepareSetup(file, folder)
                WindowsInstallKind.PORTABLE -> preparePortable(file, folder, version)
            }
        }

    private fun prepareSetup(file: File, folder: File): InstallPreparation {
        val head = try {
            file.inputStream().use { it.readNBytes(2) }
        } catch (e: IOException) {
            return InstallPreparation.Failed("Leaf couldn't read ${file.name}: ${e.message}")
        }

        if (!head.contentEquals("MZ".toByteArray())) {
            return refused("${file.name} isn't a Windows program.")
        }

        setupHashes[file.path] = sha256Of(file)
        printLog(TAG, "Prepared $file")

        return InstallPreparation.Ready(PreparedInstall(folder, file))
    }

    private fun preparePortable(zip: File, folder: File, version: String): InstallPreparation {
        val parent = folder.absoluteFile.parentFile ?: return InstallPreparation.Failed("Leaf can't tell where it's installed.")
        val unpacked = File(parent, "${folder.name}.update-$version")
        var isReady = false

        try {
            delete(unpacked)

            try {
                unpackZip(zip, unpacked)
            } catch (e: UnsafeZipEntryException) {
                return refused("${zip.name} has a file that goes outside its folder: ${e.entry}")
            } catch (e: ZipException) {
                return refused("${zip.name} isn't a ZIP file that Leaf can read.")
            } catch (e: IOException) {
                printError(TAG, "Unpacking $zip into $unpacked failed: $e")
                return InstallPreparation.Failed("Leaf couldn't unpack ${zip.name} into ${parent.path}: ${e.message}")
            }

            if (!File(unpacked, LEAF_EXE).isFile) {
                return refused("${zip.name} has no $LEAF_EXE.")
            }

            val unpackedVersion = windowsLeafVersion(unpacked)

            if (unpackedVersion != version) {
                return refused("The Leaf in ${zip.name} is version ${unpackedVersion ?: "unknown"}, not $version.")
            }

            isReady = true
            zip.delete()
            printLog(TAG, "Prepared $unpacked")

            return InstallPreparation.Ready(PreparedInstall(folder, unpacked))
        } finally {
            if (!isReady) delete(unpacked)
        }
    }

    /**
     * Null when Windows PowerShell runs the helper here, else why not, for the user, who then installs the update by
     * hand: nothing else would install it once Leaf has quit. A policy can stop PowerShell from running scripts. Asked
     * once per run, when Leaf first checks a release, before anything is downloaded.
     */
    fun whyHelperCantRun(): String? = synchronized(this) {
        val known = helperProblem

        if (known != null) return known.reason

        return checkHelper().also { helperProblem = HelperCheck(it) }
    }

    private class HelperCheck(val reason: String?)

    private var helperProblem: HelperCheck? = null

    private fun checkHelper(): String? {
        val folder = updatesFolder().apply { mkdirs() }
        val script = writeHelper(folder)
        // A file rather than a pipe, so that a PowerShell that doesn't end can't keep Leaf waiting
        val outputFile = File(folder, HELPER_CHECK_OUTPUT)

        return try {
            val process = ProcessBuilder(helperCommand(script))
                .directory(folder)
                .redirectErrorStream(true)
                .redirectOutput(outputFile)
                .also { it.environment()["LEAF_UPDATE_CHECK"] = "1" }
                .start()
            process.outputStream.close()

            if (!process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return "Windows PowerShell, which installs the update, didn't answer."
            }

            val output = outputFile.readText()
            outputFile.delete()

            when {
                process.exitValue() == 0 && output.lines().any { it.trim() == "ok" } -> null
                else -> {
                    printError(TAG, "Windows PowerShell didn't run $script: $output")
                    "Windows PowerShell, which installs the update, can't run scripts on this computer."
                }
            }
        } catch (e: IOException) {
            printError(TAG, "Couldn't start Windows PowerShell: $e")
            "Leaf couldn't start Windows PowerShell, which installs the update."
        }
    }

    /**
     * Starts the helper that installs [prepared] over [folder] once this Leaf (its process) has quit, and keeps what it
     * does in `install.json`, for the next start. The caller then quits Leaf. With [reopen], the helper starts the new
     * Leaf; without it (When Leaf quits), the new Leaf finishes the install the next time it starts. Returns the helper,
     * which outlives Leaf.
     */
    fun startInstall(
        kind: WindowsInstallKind,
        folder: File,
        prepared: File,
        from: String,
        to: String,
        pid: Long = ProcessHandle.current().pid(),
        reopen: Boolean = true,
    ): Process {
        val updates = updatesFolder().apply { mkdirs() }
        val parent = folder.absoluteFile.parentFile
        val install = when (kind) {
            WindowsInstallKind.SETUP -> WindowsInstallRecord(kind.key, from, to, folder.path, prepared.path)
            WindowsInstallKind.PORTABLE -> WindowsInstallRecord(
                kind = kind.key,
                from = from,
                to = to,
                folder = folder.path,
                prepared = prepared.path,
                old = File(parent, "${folder.name}.old-$from").path,
                failed = File(parent, "${folder.name}.failed-$to").path,
            )
        }

        // What an earlier install left would stop the renames
        install.old?.let { delete(File(it)) }
        install.failed?.let { delete(File(it)) }

        record.writeText(json.encodeToString(WindowsInstallRecord.serializer(), install))
        outcome.delete()
        val script = writeHelper(updates)
        log.writeText("")

        val variables = mutableMapOf(
            "LEAF_UPDATE_KIND" to kind.key,
            "LEAF_UPDATE_PID" to pid.toString(),
            "LEAF_UPDATE_FOLDER" to install.folder,
            "LEAF_UPDATE_FROM" to from,
            "LEAF_UPDATE_TO" to to,
            "LEAF_UPDATE_LOG" to log.path,
            "LEAF_UPDATE_REOPEN" to if (reopen) "1" else "0",
            "LEAF_UPDATE_WAIT_QUIT" to waits.forQuit.toString(),
            "LEAF_UPDATE_WAIT_UNLOCK" to waits.forUnlock.toString(),
            "LEAF_UPDATE_WAIT_START" to waits.forStart.toString(),
            "LEAF_UPDATE_WAIT_SLOW_START" to waits.forSlowStart.toString(),
        )

        when (kind) {
            WindowsInstallKind.SETUP -> {
                variables["LEAF_UPDATE_SETUP"] = install.prepared
                variables["LEAF_UPDATE_SHA256"] = setupHashes[prepared.path] ?: sha256Of(prepared)
                variables["LEAF_UPDATE_SETUP_LOG"] = File(updates, SETUP_LOG).path
            }

            WindowsInstallKind.PORTABLE -> {
                variables["LEAF_UPDATE_PREPARED"] = install.prepared
                variables["LEAF_UPDATE_OLD"] = install.old.orEmpty()
                variables["LEAF_UPDATE_FAILED"] = install.failed.orEmpty()
            }
        }

        printLog(TAG, "Installing Leaf $to over $folder once Leaf quits" + if (reopen) ", then starting it" else "")

        val process = ProcessBuilder(helperCommand(script))
            // Never Leaf's folder, which the helper renames
            .directory(updates)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(File(updates, HELPER_OUTPUT)))
            .also {
                it.environment().putAll(variables)
                it.environment().putAll(environment)
            }
            .start()
        process.outputStream.close()

        return process
    }

    /**
     * Completes an install that the helper did, early in a start of the Leaf in [folder]: the new Leaf deletes what the
     * update replaced (the installer, the old folder), which tells the helper that it runs; the Leaf that was there
     * before, back after a failed install, deletes what the install left, but keeps the installer, so that Try again
     * doesn't download it again. Either way, what came of it is kept for [takeOutcome]. Another copy of Leaf leaves it.
     */
    fun finishAtStart(version: String, folder: File?) {
        val install = readRecord() ?: return

        if (folder == null || !folder.path.equals(install.folder, ignoreCase = true)) return

        when (version) {
            install.to -> {
                when (install.kind) {
                    WindowsInstallKind.SETUP.key -> delete(File(install.prepared))
                    else -> {
                        install.old?.let { delete(File(it)) }
                        install.failed?.let { delete(File(it)) }
                    }
                }
                writeOutcome(InstallOutcome(install.from, install.to, isUpdated = true))
                printLog(TAG, "Updated from Leaf ${install.from} to ${install.to}")
            }

            install.from -> {
                if (install.kind == WindowsInstallKind.PORTABLE.key) {
                    delete(File(install.prepared))
                    install.failed?.let { delete(File(it)) }
                }
                val reason = log.takeIf { it.isFile }?.readLines()
                    ?.lastOrNull { it.contains("failed: ") }?.substringAfter("failed: ")
                    ?: "Leaf ${install.to} wasn't installed."
                writeOutcome(InstallOutcome(install.from, install.to, isUpdated = false, reason = reason))
                printError(TAG, "Updating to Leaf ${install.to} failed: $reason")
            }

            else -> return
        }

        record.delete()
    }

    /** What the last install came to, once: the next call has none. */
    fun takeOutcome(): InstallOutcome? {
        val file = outcome
        val read = try {
            if (file.isFile) json.decodeFromString(InstallOutcome.serializer(), file.readText()) else null
        } catch (e: SerializationException) {
            null
        }

        file.delete()

        return read
    }

    /** Deletes a prepared update that won't be installed: the installer, or the unpacked folder. */
    fun discard(prepared: PreparedInstall) {
        setupHashes.remove(prepared.copy.path)
        delete(prepared.copy)
    }

    private fun helperCommand(script: File): List<String> = powershell + listOf(
        "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden",
        "-File", script.path,
    )

    private fun writeHelper(folder: File): File {
        val bytes = WindowsUpdates::class.java.getResourceAsStream(HELPER_RESOURCE)?.use { it.readBytes() }
            ?: throw IllegalStateException("Leaf has no $HELPER_RESOURCE")

        return File(folder, HELPER_SCRIPT).apply { writeBytes(bytes) }
    }

    private fun readRecord(): WindowsInstallRecord? = try {
        record.takeIf { it.isFile }?.let { json.decodeFromString(WindowsInstallRecord.serializer(), it.readText()) }
    } catch (e: SerializationException) {
        printError(TAG, "Can't read ${record.path}: $e")
        record.delete()
        null
    }

    private fun writeOutcome(value: InstallOutcome) {
        outcome.writeText(json.encodeToString(InstallOutcome.serializer(), value))
    }

    private fun refused(reason: String): InstallPreparation.Refused {
        printError(TAG, reason)

        return InstallPreparation.Refused(reason)
    }

    companion object {
        const val INSTALL_RECORD = "install.json"
        const val INSTALL_OUTCOME = "install-outcome.json"
        const val INSTALL_LOG = "install.log"
        const val HELPER_SCRIPT = "install-windows.ps1"

        /** What PowerShell itself prints, such as a script it refuses to run. */
        const val HELPER_OUTPUT = "install-windows.out"
        const val HELPER_CHECK_OUTPUT = "install-windows-check.out"

        /** The installer's own log (`/LOG=`). */
        const val SETUP_LOG = "setup.log"
    }
}

/** A ZIP entry whose path would put it outside the folder that it's unpacked into. */
class UnsafeZipEntryException(val entry: String) : IOException("Unsafe ZIP entry: $entry")

/**
 * Unpacks [zip] into [into]. Entries may use `\` between folders, as Windows PowerShell's `Compress-Archive` writes
 * them; one that would land outside [into] (an absolute path, a drive, `..`) stops it with [UnsafeZipEntryException].
 */
fun unpackZip(zip: File, into: File) {
    val root = into.toPath().toAbsolutePath().normalize()
    Files.createDirectories(root)

    ZipFile(zip).use { file ->
        for (entry in file.entries()) {
            val path = zipEntryPath(entry.name) ?: throw UnsafeZipEntryException(entry.name)

            if (path.isEmpty()) continue

            val target = root.resolve(path).normalize()

            if (!target.startsWith(root) || target == root) throw UnsafeZipEntryException(entry.name)

            if (entry.isDirectory || entry.name.endsWith('\\')) {
                Files.createDirectories(target)
            } else {
                Files.createDirectories(target.parent)
                file.getInputStream(entry).use { Files.copy(it, target, StandardCopyOption.REPLACE_EXISTING) }
            }
        }
    }
}

/** [name] with `/` between its folders, or null when it would leave the folder: an absolute path, a drive, or `..`. */
fun zipEntryPath(name: String): String? {
    val slashes = name.replace('\\', '/')
    val parts = slashes.split('/').filter { it.isNotEmpty() && it != "." }

    return when {
        slashes.startsWith("/") || ':' in slashes || parts.any { it == ".." } -> null
        else -> parts.joinToString("/")
    }
}

/** Windows PowerShell 5.1, which every Windows 10 and 11 has, from the system's folder rather than the PATH. */
internal fun windowsPowerShell(): String {
    val system = System.getenv("SystemRoot")?.takeIf { it.isNotBlank() } ?: "C:\\Windows"
    val powershell = File(system, "System32\\WindowsPowerShell\\v1.0\\powershell.exe")

    return if (powershell.isFile) powershell.path else "powershell.exe"
}

private val json = Json { ignoreUnknownKeys = true }

private fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")

    file.inputStream().use { input ->
        val buffer = ByteArray(1 shl 16)

        while (true) {
            val read = input.read(buffer)

            if (read < 0) break

            digest.update(buffer, 0, read)
        }
    }

    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Deletes [file], a folder with what's in it, without following links. */
private fun delete(file: File) {
    if (file.exists() || Files.isSymbolicLink(file.toPath())) {
        FileUtils.delete(file, FileUtils.RECURSIVE or FileUtils.SKIP_MISSING or FileUtils.IGNORE_ERRORS)
    }
}
