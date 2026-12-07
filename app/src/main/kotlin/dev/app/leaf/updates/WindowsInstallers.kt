// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import java.io.File

/**
 * Windows: runs the release's installer, or swaps the portable ZIP's folder, once Leaf has quit ([WindowsUpdates]).
 * [kind] says which, from `unins000.exe` next to `Leaf.exe` ([releaseFileKindOf]).
 */
class WindowsInstaller(
    private val updates: WindowsUpdates,
    private val kind: WindowsInstallKind?,
    private val folder: () -> File?,
    private val canWrite: (File) -> Boolean = ::canCreateFileIn,
) : UpdateInstaller {
    override fun whyByHand(): String? = when (val place = windowsInstallPlace(kind, folder(), canWrite)) {
        is WindowsInstallPlace.Updatable -> updates.whyHelperCantRun()
        is WindowsInstallPlace.ByHand -> place.reason
    }

    override suspend fun prepare(file: File, version: String): InstallPreparation =
        when (val place = windowsInstallPlace(kind, folder(), canWrite)) {
            is WindowsInstallPlace.ByHand -> InstallPreparation.Failed(place.reason)
            is WindowsInstallPlace.Updatable -> updates.prepare(place.kind, file, place.folder, version)
        }

    /** The installer writes to Program Files, so Windows asks for permission; the portable folder is Leaf's own. */
    override fun wayOf(prepared: PreparedInstall): InstallWay = when (kind) {
        WindowsInstallKind.SETUP -> InstallWay.AtRestartAfterPermission
        else -> InstallWay.AtRestart
    }

    override fun startInstall(prepared: PreparedInstall, from: String, to: String, reopen: Boolean) {
        val kind = kind ?: return
        updates.startInstall(kind, prepared.target, prepared.copy, from, to, reopen = reopen)
    }

    override fun discard(prepared: PreparedInstall) = updates.discard(prepared)

    override fun finishAtStart(version: String) = updates.finishAtStart(version, folder())

    override fun takeOutcome(): InstallOutcome? = updates.takeOutcome()
}
