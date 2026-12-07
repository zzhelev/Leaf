// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.app.leaf.AppConstants
import dev.app.leaf.app.generated.resources.*
import dev.app.leaf.extensions.handMouseClickable
import dev.app.leaf.extensions.setClipboardText
import dev.app.leaf.theme.inCodeFont
import dev.app.leaf.theme.onBackgroundSecondary
import dev.app.leaf.theme.secondarySurface
import dev.app.leaf.ui.dialogs.base.IconBasedDialog
import dev.app.leaf.updates.Update
import dev.app.leaf.updates.UpdateProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.roundToLong

/** Wide enough for the notes to keep their last word on their line: 360 dp left "tabs." alone on one. */
private val CONTENT_WIDTH = 380.dp

/** How long "Copied" shows after Copy command. */
private const val COPIED_SHOWN_MS = 2_000L

/** What the update dialog's buttons and links do. */
class UpdateDialogActions(
    val dismiss: () -> Unit = {},
    val checkAgain: () -> Unit = {},
    val download: () -> Unit = {},
    val cancelDownload: () -> Unit = {},
    val installAtQuit: () -> Unit = {},
    val restartNow: () -> Unit = {},
    val tryAgain: () -> Unit = {},
    val tryInstallAgain: () -> Unit = {},
    val openPage: (String) -> Unit = {},
)

/**
 * Checks for updates, and updates Leaf (fork-only, docs/fork/auto-update.md, step 4, option A of the Design artifact
 * "Leaf updates from Leaf"): what's new and the size, the download with its progress, and once it's ready, a restart
 * or the next quit. Closing the dialog stops nothing: the bottom bar goes on showing where the update is.
 */
@Composable
fun CheckForUpdatesDialog(
    viewModel: CheckForUpdatesViewModel,
    onDismiss: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val close = {
        viewModel.closed()
        onDismiss()
    }

    UpdateDialogContent(
        state = state,
        actions = UpdateDialogActions(
            dismiss = close,
            checkAgain = viewModel::check,
            download = viewModel::download,
            cancelDownload = viewModel::cancelDownload,
            installAtQuit = {
                viewModel.installAtQuit()
                close()
            },
            restartNow = viewModel::restartNow,
            tryAgain = viewModel::tryAgain,
            tryInstallAgain = viewModel::tryInstallAgain,
            openPage = viewModel::openPage,
        ),
    )
}

/** The buttons and text of one state of the dialog. */
private class DialogParts(
    val title: String,
    val subtitle: String,
    val primary: String,
    val onPrimary: () -> Unit,
    val isPrimaryEnabled: Boolean = true,
    // Null: no button of its own beside the primary one. A cancel button only closes the dialog, as Esc does
    val cancel: String? = null,
    val secondary: String? = null,
    val onSecondary: () -> Unit = {},
    val content: @Composable ColumnScope.() -> Unit = {},
)

@Composable
fun UpdateDialogContent(state: UpdateDialogState, actions: UpdateDialogActions) {
    val parts = dialogParts(state, actions)

    IconBasedDialog(
        icon = painterResource(Res.drawable.update),
        title = parts.title,
        subtitle = parts.subtitle,
        primaryActionText = parts.primary,
        isPrimaryActionEnabled = parts.isPrimaryEnabled,
        showCancelAction = parts.cancel != null,
        cancelActionText = parts.cancel.orEmpty(),
        secondaryActionText = parts.secondary,
        onSecondaryActionClicked = parts.onSecondary,
        beforeActionsFocusRequester = null,
        actionsFocusRequester = null,
        afterActionsFocusRequester = null,
        onDismiss = actions.dismiss,
        onPrimaryActionClicked = parts.onPrimary,
    ) {
        // The dialog is as wide as its content, so this keeps long messages on fewer lines
        Column(
            modifier = Modifier.width(CONTENT_WIDTH),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            parts.content(this)
        }
    }
}

@Composable
private fun dialogParts(state: UpdateDialogState, actions: UpdateDialogActions): DialogParts {
    val checkTitle = stringResource(Res.string.check_for_updates_dialog_title)
    val updateTitle = stringResource(Res.string.update_dialog_title)
    val close = stringResource(Res.string.check_for_updates_dialog_close)
    val tryAgain = stringResource(Res.string.check_for_updates_dialog_try_again)
    val releasePageText = stringResource(Res.string.update_dialog_open_release_page)

    return when (state) {
        UpdateDialogState.CheckingForUpdates -> DialogParts(
            title = checkTitle,
            subtitle = stringResource(Res.string.check_for_updates_dialog_checking),
            primary = close,
            onPrimary = actions.dismiss,
        )

        UpdateDialogState.UpToDate -> DialogParts(
            title = checkTitle,
            subtitle = stringResource(Res.string.check_for_updates_dialog_up_to_date, AppConstants.APP_VERSION),
            primary = close,
            onPrimary = actions.dismiss,
        )

        is UpdateDialogState.CheckFailed -> DialogParts(
            title = checkTitle,
            subtitle = stringResource(Res.string.check_for_updates_dialog_failed),
            primary = tryAgain,
            onPrimary = actions.checkAgain,
            cancel = close,
            content = {
                DialogWarning(state.reason)
                state.details?.let { ErrorDetails(it) }
            },
        )

        is UpdateDialogState.InstallFailed -> DialogParts(
            title = updateTitle,
            subtitle = stringResource(Res.string.update_dialog_install_failed, state.outcome.to, state.outcome.from),
            primary = tryAgain,
            onPrimary = actions.tryInstallAgain,
            cancel = close,
            content = { state.outcome.reason?.let { DialogWarning(it) } },
        )

        is UpdateDialogState.Updating -> updatingParts(state.progress, actions, updateTitle, close, tryAgain, releasePageText)
    }
}

@Composable
private fun updatingParts(
    progress: UpdateProgress,
    actions: UpdateDialogActions,
    title: String,
    close: String,
    tryAgain: String,
    releasePageText: String,
): DialogParts {
    val update = progress.update
    val version = update.appVersion
    val available = stringResource(Res.string.check_for_updates_dialog_available, version, AppConstants.APP_VERSION)
    val later = stringResource(Res.string.update_dialog_later)
    val openReleasePage = { actions.openPage(update.downloadUrl) }

    return when (progress) {
        is UpdateProgress.Checking -> DialogParts(
            title = title,
            subtitle = available,
            primary = stringResource(Res.string.update_dialog_update),
            onPrimary = {},
            isPrimaryEnabled = false,
            cancel = later,
            content = { WhatsNew(update, size = null, actions) },
        )

        is UpdateProgress.Offered -> DialogParts(
            title = title,
            subtitle = available,
            primary = stringResource(Res.string.update_dialog_update),
            onPrimary = actions.download,
            cancel = later,
            content = { WhatsNew(update, size = progress.size, actions) },
        )

        is UpdateProgress.Downloading -> DialogParts(
            title = title,
            subtitle = stringResource(Res.string.update_dialog_downloading, version),
            primary = stringResource(Res.string.update_dialog_run_in_background),
            onPrimary = actions.dismiss,
            secondary = stringResource(Res.string.update_dialog_cancel_download),
            onSecondary = actions.cancelDownload,
            content = { DownloadProgress(progress.downloaded, progress.size) },
        )

        // Copying Leaf out of the DMG can't be stopped halfway, so nothing here cancels
        is UpdateProgress.Preparing -> DialogParts(
            title = title,
            subtitle = stringResource(Res.string.update_dialog_preparing, version),
            primary = stringResource(Res.string.update_dialog_run_in_background),
            onPrimary = actions.dismiss,
            content = { DownloadProgress(downloaded = null, size = null) },
        )

        // The .deb installs while Leaf runs, after the user's password, so it has no "When Leaf quits"
        is UpdateProgress.Ready -> if (progress.installsNow) {
            DialogParts(
                title = title,
                subtitle = stringResource(Res.string.update_dialog_ready, version),
                primary = stringResource(Res.string.update_dialog_install_and_restart),
                onPrimary = actions.restartNow,
                cancel = later,
                content = { Note(stringResource(Res.string.update_dialog_installs_with_password, version)) },
            )
        } else if (progress.atQuit) {
            DialogParts(
                title = title,
                subtitle = stringResource(Res.string.update_dialog_ready, version),
                primary = stringResource(Res.string.update_dialog_restart_now),
                onPrimary = actions.restartNow,
                cancel = close,
                content = {
                    val note = if (progress.asksPermission) {
                        Res.string.update_dialog_installs_at_quit_with_permission
                    } else {
                        Res.string.update_dialog_installs_at_quit
                    }
                    Note(stringResource(note, version))
                },
            )
        } else {
            DialogParts(
                title = title,
                subtitle = stringResource(Res.string.update_dialog_ready, version),
                primary = stringResource(Res.string.update_dialog_restart_now),
                onPrimary = actions.restartNow,
                secondary = stringResource(Res.string.update_dialog_when_leaf_quits),
                onSecondary = actions.installAtQuit,
                content = {
                    val note = if (progress.asksPermission) {
                        Res.string.update_dialog_ready_note_with_permission
                    } else {
                        Res.string.update_dialog_ready_note
                    }
                    Note(stringResource(note, version))
                },
            )
        }

        // apt can't be stopped once it runs, so nothing here cancels
        is UpdateProgress.Installing -> DialogParts(
            title = title,
            subtitle = stringResource(Res.string.update_dialog_installing, version),
            primary = stringResource(Res.string.update_dialog_run_in_background),
            onPrimary = actions.dismiss,
            content = {
                DownloadProgress(downloaded = null, size = null)
                Note(stringResource(Res.string.update_dialog_installing_note))
            },
        )

        is UpdateProgress.Installed -> DialogParts(
            title = title,
            subtitle = stringResource(Res.string.update_dialog_installed, version),
            primary = stringResource(Res.string.update_dialog_restart_now),
            onPrimary = actions.restartNow,
            cancel = later,
            content = { Note(stringResource(Res.string.update_dialog_installed_note, version)) },
        )

        is UpdateProgress.ByCommand -> byCommandParts(progress.command, title, version, close)

        is UpdateProgress.ByHand -> DialogParts(
            title = title,
            subtitle = available,
            primary = releasePageText,
            onPrimary = openReleasePage,
            cancel = later,
            content = {
                WhatsNew(update, size = null, actions)
                Note(progress.reason)
            },
        )

        is UpdateProgress.Refused -> DialogParts(
            title = title,
            subtitle = stringResource(Res.string.update_dialog_refused, version),
            primary = releasePageText,
            onPrimary = openReleasePage,
            cancel = close,
            content = { DialogWarning(progress.reason) },
        )

        is UpdateProgress.Failed -> DialogParts(
            title = title,
            subtitle = stringResource(
                when {
                    progress.whileInstalling -> Res.string.update_dialog_couldnt_install
                    progress.whileDownloading -> Res.string.update_dialog_download_failed
                    else -> Res.string.update_dialog_check_failed
                },
                version,
            ),
            primary = tryAgain,
            onPrimary = actions.tryAgain,
            cancel = close,
            content = {
                DialogWarning(progress.reason)
                progress.details?.let { ErrorDetails(it) }
            },
        )
    }
}

/** Where Leaf can't ask for the user's password: the command that installs the update, and Copy command. */
@Composable
private fun byCommandParts(command: String, title: String, version: String, close: String): DialogParts {
    var copied by remember(command) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    return DialogParts(
        title = title,
        subtitle = stringResource(Res.string.update_dialog_ready, version),
        primary = stringResource(if (copied) Res.string.update_dialog_command_copied else Res.string.update_dialog_copy_command),
        onPrimary = {
            scope.launch {
                clipboard.setClipboardText(command)
                copied = true
                delay(COPIED_SHOWN_MS)
                copied = false
            }
        },
        cancel = close,
        content = {
            Note(stringResource(Res.string.update_dialog_by_command_note))
            CommandBox(command)
        },
    )
}

/** A command to run in a terminal, in the code font, which can be selected. */
@Composable
private fun CommandBox(command: String) {
    SelectionContainer {
        Text(
            text = command,
            color = MaterialTheme.colors.onBackground,
            style = MaterialTheme.typography.body2.inCodeFont().copy(fontSize = 12.sp, lineHeight = 17.sp),
            textAlign = TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colors.secondarySurface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

/** "What's new", which opens the release page, and the download's size once the release checks out. */
@Composable
private fun WhatsNew(update: Update, size: Long?, actions: UpdateDialogActions) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.update_dialog_whats_new),
            color = MaterialTheme.colors.primaryVariant,
            style = MaterialTheme.typography.body2,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.handMouseClickable { actions.openPage(update.downloadUrl) },
        )

        if (size != null) {
            Text(
                text = "· " + stringResource(Res.string.update_dialog_size, megabytes(size)),
                color = MaterialTheme.colors.onBackgroundSecondary,
                style = MaterialTheme.typography.body2,
            )
        }
    }
}

/** A bar of the bytes downloaded, or one that moves while the size isn't known. */
@Composable
private fun DownloadProgress(downloaded: Long?, size: Long?) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (downloaded != null && size != null && size > 0) {
            LinearProgressIndicator(
                progress = (downloaded.toFloat() / size).coerceIn(0f, 1f),
                color = MaterialTheme.colors.primary,
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )

            Text(
                text = stringResource(Res.string.update_dialog_downloaded, wholeMegabytes(downloaded), megabytes(size)),
                color = MaterialTheme.colors.onBackgroundSecondary,
                style = MaterialTheme.typography.body2,
            )
        } else {
            LinearProgressIndicator(
                color = MaterialTheme.colors.primary,
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colors.onBackgroundSecondary,
        style = MaterialTheme.typography.body2,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

/** A size in megabytes, as the release page and Finder show them: "182 MB". */
internal fun megabytes(bytes: Long): String = "${max(1, (bytes / 1_000_000.0).roundToLong())} MB"

/** Megabytes downloaded so far, rounded down, so that a download shows its size only when it's done. */
internal fun wholeMegabytes(bytes: Long): String = "${bytes / 1_000_000}"
