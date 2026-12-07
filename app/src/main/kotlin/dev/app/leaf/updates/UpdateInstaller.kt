// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.common.printError
import dev.app.leaf.releasemanifest.ReleaseFileKind
import org.eclipse.jgit.util.FileUtils
import java.io.File
import java.lang.management.ManagementFactory

private const val TAG = "UpdateInstaller"

/** A release file made ready to install over [target], as [copy] (docs/fork/auto-update.md, step 3). */
data class PreparedInstall(val target: File, val copy: File)

/** What making a downloaded release file ready to install came to. */
sealed interface InstallPreparation {
    data class Ready(val prepared: PreparedInstall) : InstallPreparation

    /** The file isn't a Leaf that may replace this one. [reason] says why, for the user. */
    data class Refused(val reason: String) : InstallPreparation

    /** Something on this computer failed. [reason] says why, for the user. */
    data class Failed(val reason: String) : InstallPreparation
}

/** How a prepared update installs. */
sealed interface InstallWay {
    /** Once Leaf has quit, at a restart or the next quit: macOS, the Linux jar and Windows' portable ZIP. */
    data object AtRestart : InstallWay

    /**
     * As [AtRestart], after Windows' administrator prompt, which at the next quit comes once Leaf's window has closed:
     * Windows' installer.
     */
    data object AtRestartAfterPermission : InstallWay

    /** At once, while Leaf runs, after the user's password, then Leaf restarts: the Linux `.deb`. */
    data object Now : InstallWay

    /** By the user, with [command] in a terminal, as nothing on this system can ask for their password. */
    data class ByCommand(val command: String) : InstallWay
}

/** What installing an update while Leaf runs came to ([InstallWay.Now]). */
sealed interface InstallNow {
    data object Installed : InstallNow

    /** The user closed the password prompt: nothing changed. */
    data object Dismissed : InstallNow

    /** Nothing could ask for the user's password, so they run [command] in a terminal. */
    data class ByCommand(val command: String) : InstallNow

    /** [reason] says why, for the user, and [details] what the installer printed. */
    data class Failed(val reason: String, val details: String? = null) : InstallNow
}

/** How this Leaf installs an update over itself, one per kind of install. */
interface UpdateInstaller {
    /** Null when this Leaf can install an update itself, else why not, for the user, who installs it by hand. */
    fun whyByHand(): String?

    suspend fun prepare(file: File, version: String): InstallPreparation

    /** How [prepared] installs. */
    fun wayOf(prepared: PreparedInstall): InstallWay = InstallWay.AtRestart

    /** Installs [prepared], of version [to], while Leaf runs, for [InstallWay.Now]. */
    suspend fun installNow(prepared: PreparedInstall, to: String): InstallNow =
        InstallNow.Failed("This Leaf installs an update when it restarts.")

    /**
     * Starts what installs [prepared] once Leaf has quit, which the caller then does. [reopen] starts the new Leaf. For
     * [InstallWay.Now], once it's installed, only starts Leaf again.
     */
    fun startInstall(prepared: PreparedInstall, from: String, to: String, reopen: Boolean)

    /** Deletes a prepared update that won't be installed, as a newer release replaced it. */
    fun discard(prepared: PreparedInstall)

    /** Completes, early in a start, an install that the last run started. */
    fun finishAtStart(version: String)

    /** What the last install came to, once. */
    fun takeOutcome(): InstallOutcome?
}

/** macOS: swaps the bundle that runs Leaf for the DMG's Leaf.app ([MacUpdates]). */
class MacInstaller(
    private val updates: MacUpdates,
    private val bundle: () -> File?,
    private val canWrite: (File) -> Boolean = { java.nio.file.Files.isWritable(it.toPath()) },
) : UpdateInstaller {
    override fun whyByHand(): String? = when (val place = macInstallPlace(bundle(), canWrite)) {
        is MacInstallPlace.Updatable -> null
        is MacInstallPlace.ByHand -> place.reason
    }

    override suspend fun prepare(file: File, version: String): InstallPreparation =
        when (val place = macInstallPlace(bundle(), canWrite)) {
            is MacInstallPlace.ByHand -> InstallPreparation.Failed(place.reason)
            is MacInstallPlace.Updatable -> when (val prepared = updates.prepare(file, place.bundle, version)) {
                is MacPrepared.Ready -> InstallPreparation.Ready(PreparedInstall(place.bundle, prepared.copy))
                is MacPrepared.Refused -> InstallPreparation.Refused(prepared.reason)
                is MacPrepared.Failed -> InstallPreparation.Failed(prepared.reason)
            }
        }

    override fun startInstall(prepared: PreparedInstall, from: String, to: String, reopen: Boolean) =
        updates.startInstall(prepared.target, prepared.copy, from, to, reopen = reopen)

    override fun discard(prepared: PreparedInstall) {
        try {
            FileUtils.delete(prepared.copy, FileUtils.RECURSIVE or FileUtils.SKIP_MISSING)
        } catch (e: Exception) {
            printError(TAG, "Couldn't delete ${prepared.copy}: $e")
        }
    }

    override fun finishAtStart(version: String) = updates.finishAtStart(version, bundle())

    override fun takeOutcome(): InstallOutcome? = updates.takeOutcome()
}

/**
 * The Linux jar: renames the release's jar over the one that runs Leaf once Leaf has quit, and starts it with the same
 * java and options ([LinuxUpdates]).
 */
class LinuxJarInstaller(
    private val updates: LinuxUpdates,
    private val jar: () -> File?,
    private val javaCommand: () -> List<String> = ::javaCommandOfThisLeaf,
    private val canWrite: (File) -> Boolean = { java.nio.file.Files.isWritable(it.toPath()) },
) : UpdateInstaller {
    override fun whyByHand(): String? = when (val place = linuxJarPlace(jar(), canWrite)) {
        is LinuxJarPlace.Updatable -> null
        is LinuxJarPlace.ByHand -> place.reason
    }

    override suspend fun prepare(file: File, version: String): InstallPreparation =
        when (val place = linuxJarPlace(jar(), canWrite)) {
            is LinuxJarPlace.ByHand -> InstallPreparation.Failed(place.reason)
            is LinuxJarPlace.Updatable -> updates.prepareJar(file, place.jar, version).toPreparation(place.jar)
        }

    override fun startInstall(prepared: PreparedInstall, from: String, to: String, reopen: Boolean) =
        updates.startJarInstall(prepared.target, prepared.copy, from, to, javaCommand(), reopen = reopen)

    override fun discard(prepared: PreparedInstall) = deleteInstallFile(prepared.copy)

    override fun finishAtStart(version: String) = updates.finishAtStart(version, jar())

    override fun takeOutcome(): InstallOutcome? = updates.takeOutcome()
}

/**
 * The Linux `.deb`: apt installs it while Leaf runs, after the desktop's password prompt (`pkexec`), and Leaf then starts
 * its launcher again; where nothing can ask for the password, the user installs it from a terminal ([LinuxUpdates]).
 */
class LinuxDebInstaller(
    private val updates: LinuxUpdates,
    private val launcher: () -> File?,
    private val architecture: String,
    private val currentVersion: String,
) : UpdateInstaller {
    override fun whyByHand(): String? = when {
        launcher() == null -> "Leaf can't tell where it's installed."
        updates.programs.aptGet == null -> "Leaf can't find apt-get, which installs its package."
        else -> null
    }

    override suspend fun prepare(file: File, version: String): InstallPreparation {
        val launcher = launcher() ?: return InstallPreparation.Failed("Leaf can't tell where it's installed.")
        val preparation = updates.prepareDeb(file, version, architecture).toPreparation(launcher)

        if (preparation is InstallPreparation.Ready) {
            updates.recordDeb(file, launcher, from = currentVersion, to = version)
        }

        return preparation
    }

    override fun wayOf(prepared: PreparedInstall): InstallWay = when (updates.programs.pkexec) {
        null -> InstallWay.ByCommand(updates.aptInstallCommand(prepared.copy))
        else -> InstallWay.Now
    }

    override suspend fun installNow(prepared: PreparedInstall, to: String): InstallNow =
        when (val install = updates.installDeb(prepared.copy, to)) {
            DebInstall.Installed -> InstallNow.Installed
            DebInstall.Dismissed -> InstallNow.Dismissed
            DebInstall.NoPasswordPrompt -> InstallNow.ByCommand(updates.aptInstallCommand(prepared.copy))
            is DebInstall.Failed -> InstallNow.Failed(install.reason, install.details)
        }

    override fun startInstall(prepared: PreparedInstall, from: String, to: String, reopen: Boolean) {
        if (reopen) updates.startRestart(prepared.target, to)
    }

    override fun discard(prepared: PreparedInstall) = updates.discardDeb(prepared.copy)

    override fun finishAtStart(version: String) = updates.finishAtStart(version, launcher())

    override fun takeOutcome(): InstallOutcome? = updates.takeOutcome()
}

/** The `.deb`'s architecture for [kind], as dpkg names it. */
fun debArchitectureOf(kind: ReleaseFileKind?): String = when (kind) {
    ReleaseFileKind.LINUX_ARM64_DEB -> "arm64"
    else -> "amd64"
}

/** The command that starts a jar with this Leaf's java and options, without the jar: `java <options>`. */
fun javaCommandOfThisLeaf(): List<String> =
    listOf(File(System.getProperty("java.home"), "bin/java").path) + ManagementFactory.getRuntimeMXBean().inputArguments

private fun LinuxPrepared.toPreparation(target: File): InstallPreparation = when (this) {
    is LinuxPrepared.Ready -> InstallPreparation.Ready(PreparedInstall(target, file))
    is LinuxPrepared.Refused -> InstallPreparation.Refused(reason)
    is LinuxPrepared.Failed -> InstallPreparation.Failed(reason)
}

/** A system whose installs Leaf can't update yet: the user installs the release by hand, as before. */
class ByHandInstaller(private val system: String) : UpdateInstaller {
    override fun whyByHand(): String = "Leaf can't install an update itself on $system yet."

    override suspend fun prepare(file: File, version: String): InstallPreparation =
        InstallPreparation.Failed(whyByHand())

    override fun startInstall(prepared: PreparedInstall, from: String, to: String, reopen: Boolean) = Unit

    override fun discard(prepared: PreparedInstall) = Unit

    override fun finishAtStart(version: String) = Unit

    override fun takeOutcome(): InstallOutcome? = null
}
