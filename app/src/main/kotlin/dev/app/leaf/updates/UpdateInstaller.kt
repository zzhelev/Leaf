// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.common.printError
import org.eclipse.jgit.util.FileUtils
import java.io.File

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

/** How this Leaf installs an update over itself, one per kind of install. */
interface UpdateInstaller {
    /** Null when this Leaf can install an update itself, else why not, for the user, who installs it by hand. */
    fun whyByHand(): String?

    suspend fun prepare(file: File, version: String): InstallPreparation

    /** Starts what installs [prepared] once Leaf has quit, which the caller then does. [reopen] starts the new Leaf. */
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
