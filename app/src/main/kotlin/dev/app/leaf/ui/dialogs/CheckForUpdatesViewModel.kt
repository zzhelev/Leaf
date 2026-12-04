// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.ui.dialogs

import dev.app.leaf.TabViewModel
import dev.app.leaf.system.OpenUrlInBrowserUseCase
import dev.app.leaf.updates.AppUpdater
import dev.app.leaf.updates.InstallOutcome
import dev.app.leaf.updates.UpdateCheck
import dev.app.leaf.updates.UpdateProgress
import dev.app.leaf.updates.UpdatesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the update dialog shows (fork-only, docs/fork/auto-update.md, step 4). */
sealed interface UpdateDialogState {
    data object CheckingForUpdates : UpdateDialogState
    data object UpToDate : UpdateDialogState
    data class CheckFailed(val reason: String, val details: String? = null) : UpdateDialogState

    /** The last run's install failed, and the Leaf from before it is back. */
    data class InstallFailed(val outcome: InstallOutcome) : UpdateDialogState

    data class Updating(val progress: UpdateProgress) : UpdateDialogState
}

/** A failed install comes first, then an update under way, then what the check found. */
fun updateDialogStateOf(check: UpdateCheck?, progress: UpdateProgress?, outcome: InstallOutcome?): UpdateDialogState =
    when {
        outcome != null && !outcome.isUpdated -> UpdateDialogState.InstallFailed(outcome)
        progress != null -> UpdateDialogState.Updating(progress)
        check == null -> UpdateDialogState.CheckingForUpdates
        check is UpdateCheck.UpToDate -> UpdateDialogState.UpToDate
        check is UpdateCheck.Failed -> UpdateDialogState.CheckFailed(check.reason, check.details)
        // Shown until the updater has it
        check is UpdateCheck.Available -> UpdateDialogState.Updating(UpdateProgress.Checking(check.update))
        else -> UpdateDialogState.CheckingForUpdates
    }

/**
 * The update dialog's: checks for updates when it opens, unless an update is known or under way, and hands an update
 * that it finds to the app's [AppUpdater], whose steps it then shows.
 */
class CheckForUpdatesViewModel @Inject constructor(
    private val updatesRepository: UpdatesRepository,
    private val appUpdater: AppUpdater,
    private val openUrlInBrowserUseCase: OpenUrlInBrowserUseCase,
) : TabViewModel() {
    /** What the last check found, or null while a check runs. */
    val result: StateFlow<UpdateCheck?>
        field = MutableStateFlow<UpdateCheck?>(null)

    val state: StateFlow<UpdateDialogState> = combine(result, appUpdater.progress, appUpdater.outcome) { check, progress, outcome ->
        updateDialogStateOf(check, progress, outcome)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        updateDialogStateOf(null, appUpdater.progress.value, appUpdater.outcome.value),
    )

    private var checking: Job? = null

    init {
        val known = updatesRepository.update.value

        when {
            appUpdater.outcome.value?.isUpdated == false -> Unit
            appUpdater.progress.value != null -> Unit
            known != null -> {
                result.value = UpdateCheck.Available(known)
                appUpdater.offer(known)
            }

            else -> check()
        }
    }

    fun check() {
        if (checking?.isActive == true) {
            return
        }

        result.value = null
        checking = viewModelScope.launch {
            val check = updatesRepository.checkNow()
            result.value = check

            if (check is UpdateCheck.Available) {
                appUpdater.offer(check.update)
            }
        }
    }

    fun download() = appUpdater.download()

    fun cancelDownload() = appUpdater.cancelDownload()

    fun installAtQuit() = appUpdater.installAtQuit()

    fun restartNow() = appUpdater.restartNow()

    fun tryAgain() = appUpdater.tryAgain()

    /** After a failed install: checks again, which offers the release again. */
    fun tryInstallAgain() {
        appUpdater.dismissOutcome()
        check()
    }

    /** A failed install is said once. */
    fun closed() {
        if (appUpdater.outcome.value?.isUpdated == false) {
            appUpdater.dismissOutcome()
        }
    }

    fun openPage(url: String) = openUrlInBrowserUseCase(url)
}
