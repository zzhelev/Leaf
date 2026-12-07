// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

/** What the bottom bar's update button says, which opens the update dialog (docs/fork/auto-update.md, step 4). */
sealed interface UpdateButton {
    val version: String

    data class Available(override val version: String) : UpdateButton

    data class Downloading(override val version: String, val percent: Int) : UpdateButton

    data class Preparing(override val version: String) : UpdateButton

    /** apt installs it while Leaf runs. */
    data class Installing(override val version: String) : UpdateButton

    /** "Restart to update", in the main action's colours. */
    data class Ready(override val version: String) : UpdateButton
}

/** The button for [progress], or for the [latest] release while no update is under way; none without either. */
fun updateButtonOf(latest: Update?, progress: UpdateProgress?): UpdateButton? = when (progress) {
    is UpdateProgress.Downloading -> UpdateButton.Downloading(
        progress.update.appVersion,
        percent = if (progress.size > 0) (progress.downloaded * 100 / progress.size).toInt().coerceIn(0, 100) else 0,
    )

    is UpdateProgress.Preparing -> UpdateButton.Preparing(progress.update.appVersion)
    is UpdateProgress.Installing -> UpdateButton.Installing(progress.update.appVersion)
    is UpdateProgress.Ready, is UpdateProgress.Installed -> UpdateButton.Ready(progress.update.appVersion)
    else -> (progress?.update ?: latest)?.let { UpdateButton.Available(it.appVersion) }
}
