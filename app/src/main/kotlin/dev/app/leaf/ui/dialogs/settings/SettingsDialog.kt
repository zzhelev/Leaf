package dev.app.leaf.ui.dialogs.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.app.leaf.app.generated.resources.*
import dev.app.leaf.common.OS
import dev.app.leaf.common.currentOs
import dev.app.leaf.common.printError
import dev.app.leaf.domain.errors.Either
import dev.app.leaf.domain.models.AppConfig
import dev.app.leaf.domain.models.AvatarProviderType
import dev.app.leaf.domain.models.ConflictOpener
import dev.app.leaf.domain.models.ConflictResolverLayout
import dev.app.leaf.domain.models.Error
import dev.app.leaf.domain.models.WorktreesRefreshIntervals
import dev.app.leaf.domain.models.WorktreesUntouchedDays
import dev.app.leaf.domain.commitmessage.CommitMessageRuler
import dev.app.leaf.domain.commitmessage.ConventionalCommitsMode
import dev.app.leaf.domain.styles.BuiltInStyles
import dev.app.leaf.domain.styles.StyleDefinition
import dev.app.leaf.domain.models.ui.LinesHeightType
import dev.app.leaf.domain.models.ui.TextSize
import dev.app.leaf.domain.styles.CodeColours
import dev.app.leaf.extensions.handMouseClickable
import dev.app.leaf.extensions.toSmartSystemString
import dev.app.leaf.theme.backgroundSelected
import dev.app.leaf.theme.onBackgroundSecondary
import dev.app.leaf.theme.outlinedTextFieldColors
import dev.app.leaf.theme.themeLists
import dev.app.leaf.ui.components.AdjustableOutlinedTextField
import dev.app.leaf.ui.components.AppSwitch
import dev.app.leaf.ui.components.PrimaryButton
import dev.app.leaf.ui.components.ScrollableColumn
import dev.app.leaf.ui.context_menu.ContextMenuElement
import dev.app.leaf.ui.context_menu.DropDownMenuText
import dev.app.leaf.AppConstants
import dev.app.leaf.Screen
import dev.app.leaf.ui.dialogs.ConfirmableAction
import dev.app.leaf.ui.dialogs.base.MaterialDialog
import dev.app.leaf.ui.dropdowns.DropDownOption
import dev.app.leaf.ui.getErrorText
import dev.app.leaf.ui.window.linux.LinuxFrame
import dev.app.leaf.ui.window.linux.LinuxTitleBarRow
import dev.app.leaf.viewmodels.SettingsAction
import dev.app.leaf.viewmodels.SettingsViewModel
import dev.app.leaf.viewmodels.SettingsViewState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import dev.app.leaf.theme.widenedForText

private const val TAG = "SettingsDialog"

sealed interface SettingsEntry {
    data class Section(val name: StringResource) : SettingsEntry

    data class Entry(
        val icon: DrawableResource,
        val name: StringResource,
        val content: @Composable (SettingsViewState, onAction: (SettingsAction) -> Unit) -> Unit,
    ) :
        SettingsEntry
}

val settings = listOf(
    SettingsEntry.Section(Res.string.settings_section_user_interface),
    SettingsEntry.Entry(
        Res.drawable.palette,
        Res.string.settings_entry_appearance
    ) { state, onAction ->
        Appearance(state, onAction)
    },
    SettingsEntry.Entry(Res.drawable.layout, Res.string.settings_entry_layout) { state, onAction ->
        Layout(state, onAction)
    },
    SettingsEntry.Entry(Res.drawable.schedule, Res.string.settings_entry_datetime) { state, onAction ->
        DateTime(
            state,
            onAction
        )
    },

    SettingsEntry.Section(Res.string.settings_section_git),
    SettingsEntry.Entry(Res.drawable.folder, Res.string.settings_entry_environment) { state, onAction ->
        Environment(
            state,
            onAction
        )
    },
    SettingsEntry.Entry(Res.drawable.branch, Res.string.settings_entry_branches) { state, onAction ->
        Branches(
            state,
            onAction
        )
    },
    SettingsEntry.Entry(Res.drawable.message, Res.string.settings_entry_commits) { state, onAction ->
        Commits(state, onAction)
    },
    SettingsEntry.Entry(
        Res.drawable.cloud,
        Res.string.settings_entry_remote_actions
    ) { state, onAction -> RemoteActions(state, onAction) },
    SettingsEntry.Entry(Res.drawable.folder_open, Res.string.settings_entry_worktrees) { state, onAction ->
        Worktrees(state, onAction)
    },
    SettingsEntry.Entry(Res.drawable.merge, Res.string.settings_entry_conflicts) { state, onAction ->
        Conflicts(state, onAction)
    },

    SettingsEntry.Section(Res.string.settings_section_network),
    SettingsEntry.Entry(
        Res.drawable.password,
        Res.string.settings_entry_auth
    ) { state, onAction -> Authentication(state, onAction) },

    // Fork-only: updating Leaf from Leaf (docs/fork/auto-update.md, step 4)
    SettingsEntry.Entry(Res.drawable.update, Res.string.settings_entry_updates) { state, onAction ->
        Updates(state, onAction)
    },

    SettingsEntry.Section(Res.string.settings_section_tools),
    SettingsEntry.Entry(Res.drawable.terminal, Res.string.settings_entry_terminal) { state, onAction ->
        Terminal(
            state,
            onAction
        )
    },
    // Fork-only: the editor that files open in
    SettingsEntry.Entry(Res.drawable.code, Res.string.settings_entry_editor) { state, onAction ->
        EditorSettingsPage(state.editor, onAction)
    },
    SettingsEntry.Entry(Res.drawable.info, Res.string.settings_entry_logs) { state, onAction -> Logs(state, onAction) },
)

// Fork-only: whose colours code is drawn in (docs/fork/syntax-highlighting.md, 4.5)
val codeColoursList = listOf(
    DropDownOption(CodeColours.LEAF, "Leaf"),
    DropDownOption(CodeColours.VS_CODE, "VS Code"),
    DropDownOption(CodeColours.INTELLIJ, "IntelliJ"),
)

val linesHeightTypesList = listOf(
    DropDownOption(LinesHeightType.SPACED, "Spaced"),
    DropDownOption(LinesHeightType.COMPACT, "Compact"),
    DropDownOption(LinesHeightType.DENSE, "Dense"),
)

/** Fork-only: the sizes of the main text, in points. */
internal val textSizeOptions = TextSize.CHOICES.map { size ->
    DropDownOption(size, if (size == TextSize.DEFAULT) "$size (default)" else "$size")
}

/** Fork-only: the shortcuts that change the text size, as this system names them. */
internal fun textSizeShortcuts() = if (currentOs == OS.MAC) {
    "⌘+ and ⌘− change it, ⌘0 goes back to the default"
} else {
    "Ctrl with + or − changes it, Ctrl+0 goes back to the default"
}

@Composable
fun SettingsDialog(
    settingsViewModel: SettingsViewModel,
    onDismiss: () -> Unit,
    // Fork-only: opens a dialog over Settings, such as the one that confirms deleting a style
    onNavigate: (Screen) -> Unit = {},
) {
    var selectedCategory by remember {
        mutableStateOf(
            settings.filterIsInstance<SettingsEntry.Entry>().first()
        )
    }

    val settingsViewState by settingsViewModel.settingsViewState.collectAsState()
    val exportTitle = stringResource(Res.string.settings_style_export_title)
    val styleGalleryHost = remember(settingsViewModel, onNavigate) {
        StyleGalleryHost(
            pickExportPath = { fileName -> settingsViewModel.pickExportPath(exportTitle, fileName) },
            pickImportPath = { settingsViewModel.pickImportPath() },
            confirmDelete = { style, onConfirm ->
                onNavigate(Screen.ConfirmAction(ConfirmableAction.DeleteStyle(style.name), onConfirm = onConfirm))
            },
            openEditor = { start -> onNavigate(Screen.StyleEditor(start)) },
        )
    }

    MaterialDialog(
        background = MaterialTheme.colors.surface,
        onCloseRequested = {
            onDismiss()
        },
        paddingHorizontal = 0.dp,
        paddingVertical = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .height(720.dp)
                .width(1000.dp)
        ) {
            Column(
                modifier = Modifier
                    // Fork-only: the sections' names keep their room at a bigger text size
                    .width(200.dp.widenedForText(textPart = 140.dp))
                    .fillMaxHeight()
                    .background(MaterialTheme.colors.background)
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.h3,
                    color = MaterialTheme.colors.onBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .dialogDragHandle()
                        .padding(16.dp),
                    fontWeight = FontWeight.Bold,
                )

                Row(modifier = Modifier.weight(1f)) {
                    ScrollableColumn(
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        settings.forEachIndexed { index, settingEntry ->
                            when (settingEntry) {
                                is SettingsEntry.Section -> {
                                    if (index != 0) {
                                        Spacer(Modifier.height(16.dp))
                                    }
                                    Section(stringResource(settingEntry.name))
                                }

                                is SettingsEntry.Entry -> Entry(
                                    icon = settingEntry.icon,
                                    name = stringResource(settingEntry.name),
                                    isSelected = settingEntry == selectedCategory,
                                    onClick = {
                                        selectedCategory = settingEntry
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Column {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, true)
                        .padding(start = 16.dp, top = 64.dp, end = 16.dp)
                ) {
                    CompositionLocalProvider(LocalStyleGalleryHost provides styleGalleryHost) {
                        selectedCategory.content(settingsViewState) { action ->
                            // Fork-only: a dialog over Settings, which only the dialog can open
                            if (action == SettingsAction.CheckForUpdates) {
                                onNavigate(Screen.CheckForUpdates)
                            } else {
                                settingsViewModel.onAction(action)
                            }
                        }
                    }
                }

                PrimaryButton(
                    text = "Accept",
                    modifier = Modifier
                        .padding(end = 16.dp, bottom = 16.dp)
                        .align(Alignment.End),
                    onClick = {
                        onDismiss()
                    },
                )
            }

        }
    }
}

@Composable
private fun Entry(icon: DrawableResource, name: String, isSelected: Boolean, onClick: () -> Unit) {
    val backgroundColor = if (isSelected)
        MaterialTheme.colors.backgroundSelected
    else
        MaterialTheme.colors.background

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(color = backgroundColor)
            .handMouseClickable(onClick = onClick)
            .fillMaxWidth(),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = name,
            tint = MaterialTheme.colors.onBackgroundSecondary,
            modifier = Modifier
                .padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 8.dp)
                .size(24.dp)
        )

        Text(
            text = name,
            style = MaterialTheme.typography.body1,
            color = MaterialTheme.colors.onBackground,
        )
    }
}

@Composable
private fun Section(name: String) {
    Text(
        text = name.uppercase(),
        color = MaterialTheme.colors.onBackgroundSecondary,
        style = MaterialTheme.typography.body2,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun RemoteActions(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val pullRebase = settingsViewState.pullWithRebase
    val pushWithLease = settingsViewState.pushWithLease

    SettingToggle(
        title = "Pull with rebase as default",
        subtitle = "Rebase changes instead of merging when pulling",
        value = pullRebase,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.PullWithRebase(value)))
        }
    )

    SettingToggle(
        title = "Force push with lease",
        subtitle = "Check if the local version remote branch is up to date to avoid accidentally overriding unintended commits",
        value = pushWithLease,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.PushWithLease(value)))
        }
    )

    SettingToggle(
        title = stringResource(Res.string.settings_remote_operations_with_git_title),
        subtitle = stringResource(Res.string.settings_remote_operations_with_git_subtitle),
        value = settingsViewState.remoteOperationsWithGit,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.RemoteOperationsWithGit(value)))
        }
    )
}


/** Fork-only: the commit field's helpers. */
@Composable
private fun Commits(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    SettingToggle(
        title = stringResource(Res.string.settings_commits_subject_length_title),
        subtitle = stringResource(Res.string.settings_commits_subject_length_subtitle),
        value = settingsViewState.commitMessageHints.subjectLength,
        onValueChanged = { value -> onAction(SettingsAction.SetConfig(AppConfig.CommitSubjectLengthHint(value))) },
    )

    val ruler = settingsViewState.commitMessageHints.rulerColumn

    SettingDropDown(
        title = stringResource(Res.string.settings_commits_ruler_title),
        subtitle = stringResource(Res.string.settings_commits_ruler_subtitle),
        // Also a value that only the settings file has
        dropDownOptions = (CommitMessageRuler.CHOICES + ruler).distinct().sorted().map { column ->
            DropDownOption(column, commitMessageRulerName(column))
        },
        onOptionSelected = { option -> onAction(SettingsAction.SetConfig(AppConfig.CommitMessageRuler(option.value))) },
        currentOption = ruler,
    )

    SettingDropDown(
        title = stringResource(Res.string.settings_commits_conventional_title),
        subtitle = stringResource(Res.string.settings_commits_conventional_subtitle),
        dropDownOptions = ConventionalCommitsMode.entries.map { mode ->
            DropDownOption(mode, conventionalCommitsModeName(mode))
        },
        onOptionSelected = { option ->
            onAction(SettingsAction.SetConfig(AppConfig.ConventionalCommitsSuggestions(option.value)))
        },
        currentOption = settingsViewState.commitMessageHints.conventionalCommits,
    )
}

@Composable
private fun conventionalCommitsModeName(mode: ConventionalCommitsMode): String = when (mode) {
    ConventionalCommitsMode.AUTOMATIC -> stringResource(Res.string.settings_commits_conventional_automatic)
    ConventionalCommitsMode.ALWAYS -> stringResource(Res.string.settings_commits_conventional_always)
    ConventionalCommitsMode.OFF -> stringResource(Res.string.settings_commits_conventional_off)
}

@Composable
private fun commitMessageRulerName(column: Int): String = when {
    column <= 0 -> stringResource(Res.string.settings_commits_ruler_off)
    else -> stringResource(Res.string.settings_commits_ruler_column, column)
}

@Composable
private fun Worktrees(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val current = settingsViewState.worktreesRefreshInterval
    // Also a value that only the settings file has
    val choices = (WorktreesRefreshIntervals.CHOICES + current).distinct().sorted()

    SettingDropDown(
        title = stringResource(Res.string.settings_worktrees_refresh_title),
        subtitle = stringResource(Res.string.settings_worktrees_refresh_subtitle),
        dropDownOptions = choices.map { seconds -> DropDownOption(seconds, worktreesRefreshIntervalName(seconds)) },
        onOptionSelected = { option ->
            onAction(SettingsAction.SetConfig(AppConfig.WorktreesRefreshInterval(option.value)))
        },
        currentOption = current,
    )

    val untouchedDays = settingsViewState.worktreesUntouchedDays

    SettingDropDown(
        title = stringResource(Res.string.settings_worktrees_untouched_title),
        subtitle = stringResource(Res.string.settings_worktrees_untouched_subtitle),
        // Also a value that only the settings file has
        dropDownOptions = (WorktreesUntouchedDays.CHOICES + untouchedDays).distinct().sorted().map { days ->
            DropDownOption(days, worktreesUntouchedDaysName(days))
        },
        onOptionSelected = { option ->
            onAction(SettingsAction.SetConfig(AppConfig.WorktreesUntouchedDays(option.value)))
        },
        currentOption = untouchedDays,
    )

    WorktreeLabelsSetting(
        rules = settingsViewState.worktreeLabels,
        onRulesChanged = { rules -> onAction(SettingsAction.SetConfig(AppConfig.WorktreeLabels(rules))) },
    )
}

@Composable
private fun worktreesRefreshIntervalName(seconds: Int): String = when {
    seconds <= 0 -> stringResource(Res.string.settings_worktrees_refresh_off)
    seconds == 60 -> stringResource(Res.string.settings_worktrees_refresh_minute)
    else -> stringResource(Res.string.settings_worktrees_refresh_seconds, seconds)
}

@Composable
private fun worktreesUntouchedDaysName(days: Int): String = when {
    days <= 0 -> stringResource(Res.string.settings_worktrees_untouched_never)
    else -> pluralStringResource(Res.plurals.settings_worktrees_untouched_days, days, days)
}

/** Fork-only: shared by the built-in resolver and the external merge tool (`docs/fork/conflict-resolver.md`, 4). */
@Composable
private fun Conflicts(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    SettingDropDown(
        title = stringResource(Res.string.settings_conflicts_opener_title),
        subtitle = stringResource(Res.string.settings_conflicts_opener_subtitle),
        dropDownOptions = listOf(
            DropDownOption(ConflictOpener.BUILT_IN, stringResource(Res.string.settings_conflicts_opener_built_in)),
            DropDownOption(ConflictOpener.EXTERNAL_TOOL, stringResource(Res.string.settings_conflicts_opener_external)),
        ),
        onOptionSelected = { option -> onAction(SettingsAction.SetConfig(AppConfig.ConflictOpener(option.value))) },
        currentOption = settingsViewState.conflictOpener,
    )

    SettingDropDown(
        title = stringResource(Res.string.settings_conflicts_layout_title),
        subtitle = stringResource(Res.string.settings_conflicts_layout_subtitle),
        dropDownOptions = listOf(
            DropDownOption(ConflictResolverLayout.COLUMNS, stringResource(Res.string.settings_conflicts_layout_columns)),
            DropDownOption(ConflictResolverLayout.STACKED, stringResource(Res.string.settings_conflicts_layout_stacked)),
        ),
        onOptionSelected = { option ->
            onAction(SettingsAction.SetConfig(AppConfig.ConflictResolverLayout(option.value)))
        },
        currentOption = settingsViewState.conflictResolverLayout,
    )

    SettingToggle(
        title = stringResource(Res.string.settings_conflicts_wrap_title),
        subtitle = stringResource(Res.string.settings_conflicts_wrap_subtitle),
        value = settingsViewState.conflictResolverWrapLines,
        onValueChanged = { value -> onAction(SettingsAction.SetConfig(AppConfig.ConflictResolverWrapLines(value))) },
    )
}

@Composable
internal fun Authentication(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val cacheCredentialsInMemory = settingsViewState.cacheCredentialsInMemory

    SettingToggle(
        title = "Cache credentials in memory",
        subtitle = "HTTPS credentials and SSH key passphrases are remembered until Leaf is closed",
        value = cacheCredentialsInMemory,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.CacheCredentialsInMemory(value)))
        }
    )
}

@Composable
fun Terminal(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val terminalPath = settingsViewState.terminalPath.orEmpty()

    SettingTextInput(
        title = "Custom terminal path",
        subtitle = "If empty, Leaf will try to open the default terminal emulator",
        value = terminalPath,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.TerminalPath(value)))
        },
    )
}

/** Fork-only: Settings › Updates (docs/fork/auto-update.md, step 4). */
@Composable
internal fun Updates(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    SettingToggle(
        title = stringResource(Res.string.settings_updates_in_background_title),
        subtitle = stringResource(Res.string.settings_updates_in_background_subtitle),
        value = settingsViewState.downloadUpdatesInBackground,
        onValueChanged = { onAction(SettingsAction.SetConfig(AppConfig.DownloadUpdatesInBackground(it))) },
    )

    SettingButton(
        title = stringResource(Res.string.settings_check_for_updates_title),
        subtitle = stringResource(Res.string.settings_check_for_updates_subtitle, AppConstants.APP_VERSION),
        buttonText = stringResource(Res.string.settings_check_for_updates_button),
        onClick = { onAction(SettingsAction.CheckForUpdates) },
    )
}

@Composable
fun Logs(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    SettingButton(
        title = "Logs",
        subtitle = "Open the logs folder",
        buttonText = "Open folder",
        onClick = {
            onAction(SettingsAction.OpenLogsFolder)
        }
    )
}


@Composable
private fun Environment(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    //var defaultCloneDir by remember { mutableStateOf(settingsViewModel.defaultCloneDir) }
    var defaultCloneDir = settingsViewState.cloneDefaultDirectory.orEmpty()

    SettingTextInput(
        title = stringResource(Res.string.settings_environment_default_clone_directory_title),
        subtitle = stringResource(Res.string.settings_environment_default_clone_directory_description),
        value = defaultCloneDir,
        onValueChanged = { value ->
            defaultCloneDir = value
            onAction(SettingsAction.SetConfig(AppConfig.CloneDefaultDirectory(value)))
        },
    )

    GitExecutableSetting(settingsViewState, onAction)
}

@Composable
private fun GitExecutableSetting(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val gitExecutable = settingsViewState.gitExecutable

    val status = when (gitExecutable) {
        null -> stringResource(Res.string.settings_environment_git_executable_detecting)
        is Either.Ok -> stringResource(
            Res.string.settings_environment_git_executable_detected,
            gitExecutable.value.version.toString(),
            gitExecutable.value.path,
        )

        is Either.Err -> gitExecutable.error.getErrorText()
    }

    SettingTextInput(
        title = stringResource(Res.string.settings_environment_git_executable_title),
        subtitle = stringResource(Res.string.settings_environment_git_executable_description) + "\n" + status,
        value = settingsViewState.gitExecutablePath.orEmpty(),
        isError = gitExecutable is Either.Err,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.GitExecutablePath(value)))
        },
    )
}

@Composable
private fun Branches(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val fastForwardMerge = settingsViewState.fastForwardMerge
    val mergeAutoStash = settingsViewState.autoStashOnMerge

    SettingToggle(
        title = "Fast-forward merge",
        subtitle = "Try to fast-forward merges when possible",
        value = fastForwardMerge,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.FastForwardMerge(value)))
        }
    )

    SettingToggle(
        title = "Automatically stash uncommitted changes before merge",
        subtitle = "To avoid losing work if the merge is aborted, the app can create a snapshot of the uncommitted changes",
        value = mergeAutoStash,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.AutoStashOnMerge(value)))
        }
    )
}

@Composable
private fun Layout(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val swapUncommittedChanges = settingsViewState.swapStatusPanes

    SettingToggle(
        title = "Swap position for staged/unstaged views",
        subtitle = "Show the list of unstaged changes above the list of staged changes",
        value = swapUncommittedChanges,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.SwapStatusPanes(value)))
        }
    )

    SettingToggle(
        title = stringResource(Res.string.settings_layout_confirm_hunk_and_line_discards_title),
        subtitle = stringResource(Res.string.settings_layout_confirm_hunk_and_line_discards_subtitle),
        value = settingsViewState.confirmHunkAndLineDiscards,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.ConfirmHunkAndLineDiscards(value)))
        }
    )

    SettingToggle(
        title = stringResource(Res.string.settings_layout_diff_wrap_title),
        subtitle = stringResource(Res.string.settings_layout_diff_wrap_subtitle),
        value = settingsViewState.diffWrapLines,
        onValueChanged = { value -> onAction(SettingsAction.SetConfig(AppConfig.DiffWrapLines(value))) },
    )
}

@Composable
private fun DateTime(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val useDefault = settingsViewState.dateFormatUseDefault
    var customFormat by remember(settingsViewState.dateFormatCustomFormat) {
        mutableStateOf(settingsViewState.dateFormatCustomFormat)
    }
    val is24h = settingsViewState.dateFormatIs24h
    val useRelative = settingsViewState.dateFormatUseRelative


    var isError by remember { mutableStateOf(false) }

    val currentInstant = remember { Instant.now() }

    val currentDateSystemDefault =
        currentInstant.toSmartSystemString(allowRelative = false, useSystemDefaultFormat = true)

    SettingToggle(
        title = "Use system's Date/Time format",
        subtitle = "If enabled, current date would be shown as \"$currentDateSystemDefault\"",
        value = useDefault,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.DateFormatUseDefault(value)))
        }
    )

    val customFormatSubtitle = if (isError) {
        "Invalid date/time format"
    } else {
        val currentDate = currentInstant.toSmartSystemString(allowRelative = false, useSystemDefaultFormat = false)
        "Current date would be shown as \"$currentDate\""
    }

    SettingTextInput(
        title = "Custom date format",
        subtitle = customFormatSubtitle,
        value = customFormat,
        isError = isError,
        onValueChanged = { value ->
            customFormat = value
            if (isValidDateFormat(value)) {
                onAction(SettingsAction.SetConfig(AppConfig.DateFormatCustomFormat(value)))
                isError = false
            } else {
                isError = true
            }
        },
        enabled = !useDefault,
    )

    val is24hSubtitle = if (is24h) { // TODO Fix this
        "17:30"
    } else {
        "05:30 PM"
    }

    SettingToggle(
        title = "Use 24h time",
        subtitle = is24hSubtitle,
        enabled = !useDefault,
        value = is24h,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.DateFormatIs24h(value)))
        }
    )

    SettingToggle(
        title = "Relative date",
        subtitle = "Use \"Today\" and \"Yesterday\" instead of the date",
        value = useRelative,
        onValueChanged = { value ->
            onAction(SettingsAction.SetConfig(AppConfig.DateFormatUseRelative(value)))
        }
    )
}

@Composable
private fun Appearance(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    // Fork-only: the style gallery can make the page taller than the dialog. The rows keep clear of the scrollbar
    ScrollableColumn(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(end = 14.dp)) {
            AppearanceRows(settingsViewState, onAction)
        }
    }
}

// Fork-only: internal for its test
@Composable
internal fun AppearanceRows(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val currentTheme = settingsViewState.theme
    val currentLinesHeightType = settingsViewState.linesHeightType
    val avatarProvider = settingsViewState.avatarProvider
    val (errorToDisplay, setErrorToDisplay) = remember { mutableStateOf<Error?>(null) }

    SettingDropDown(
        title = "Theme",
        subtitle = "Select the UI theme between light and dark mode. System follows your operating system and switches with it.",
        dropDownOptions = themeLists,
        currentOption = currentTheme,
        onOptionSelected = { themeDropDown ->
            onAction(SettingsAction.SetConfig(AppConfig.Theme(themeDropDown.value)))
        }
    )

    // Fork-only: the colours of the light and the dark theme
    StyleGallery(
        state = StyleGalleryState(
            styles = settingsViewState.styles,
            selectedId = settingsViewState.style.id,
            unreadable = settingsViewState.unreadableStyles,
            notice = settingsViewState.styleNotice,
        ),
        host = LocalStyleGalleryHost.current,
        onAction = { onAction(SettingsAction.Styles(it)) },
    )

    // Fork-only: VS Code's or IntelliJ's colours in place of every style's own
    SettingDropDown(
        title = "Code colours",
        subtitle = "How code is coloured in diffs, blame and the conflict resolver. " +
            "Leaf uses each style's own colours.",
        dropDownOptions = codeColoursList,
        currentOption = settingsViewState.codeColours,
        onOptionSelected = { dropDown ->
            onAction(SettingsAction.SetConfig(AppConfig.CodeColours(dropDown.value)))
        }
    )

    SettingDropDown(
        title = "Lists spacing",
        subtitle = "Row height in the log, the file lists and the branches pane",
        dropDownOptions = linesHeightTypesList,
        currentOption = currentLinesHeightType,
        onOptionSelected = { dropDown ->
            onAction(SettingsAction.SetConfig(AppConfig.LinesHeight(dropDown.value)))
        }
    )

    // Fork-only: on top of the screen's own scale, in ScaleRow.kt
    ScaleRow(settingsViewState.scaleUi, onAction)

    // Fork-only: the text alone, which the shortcuts change too
    SettingDropDown(
        title = "Text size",
        subtitle = "The size of the text only. ${textSizeShortcuts()}",
        dropDownOptions = textSizeOptions,
        currentOption = settingsViewState.textSize,
        onOptionSelected = { newValue ->
            onAction(SettingsAction.SetConfig(AppConfig.TextSize(newValue.value)))
        }
    )

    // Fork-only: the interface font, the code font and its ligatures
    FontRows(settingsViewState.fonts, onAction)

    // Fork-only: the toolbar's buttons as icons alone
    SettingToggle(
        title = stringResource(Res.string.settings_toolbar_labels_title),
        subtitle = stringResource(Res.string.settings_toolbar_labels_subtitle),
        value = settingsViewState.toolbarLabels,
        onValueChanged = { onAction(SettingsAction.SetConfig(AppConfig.ToolbarLabels(it))) },
    )

    // Fork-only: Leaf's own window frame, with the tabs in its title bar, on Linux (docs/fork/window-chrome.md)
    if (currentOs == OS.LINUX) {
        LinuxTitleBarRow(
            isOn = settingsViewState.linuxTitleBar,
            support = LinuxFrame.support,
            isDrawnNow = LinuxFrame.isDrawn,
            onChange = { onAction(SettingsAction.SetConfig(AppConfig.LinuxTitleBar(it))) },
        )
    }

    SettingDropDown(
        title = "Avatar provider",
        subtitle = "When using a provider, the e-mail addresses will be hashed using SHA256",
        currentOption = avatarProvider,
        dropDownOptions = listOf(
            DropDownOption(AvatarProviderType.None, "None"),
            DropDownOption(AvatarProviderType.Gravatar, "Gravatar"),
        ),
        onOptionSelected = {
            onAction(SettingsAction.SetConfig(AppConfig.AvatarProvider(it.value)))
        }
    )

    if (errorToDisplay != null) {
        /* TODO restore this
              ErrorDialog(
               errorToDisplay,
               onAccept = { setErrorToDisplay(null) }
           )*/
    }
}


/** Fork-only: the gallery's pickers and dialogs, which the dialog provides to the Appearance category. */
private val LocalStyleGalleryHost = staticCompositionLocalOf {
    StyleGalleryHost(pickExportPath = { null }, pickImportPath = { null }, confirmDelete = { _, _ -> }, openEditor = {})
}

/** A style's name: a built-in one's from the app's strings, the user's as they named it. */
@Composable
internal fun styleName(style: StyleDefinition): String = when (style.id) {
    BuiltInStyles.TONAL_ID -> stringResource(Res.string.settings_style_tonal)
    BuiltInStyles.CLASSIC_ID -> stringResource(Res.string.settings_style_classic)
    BuiltInStyles.QUIET_ID -> stringResource(Res.string.settings_style_quiet)
    else -> style.name
}

@Composable
fun <T> SettingDropDown(
    title: String,
    subtitle: String,
    dropDownOptions: List<DropDownOption<T>>,
    onOptionSelected: (DropDownOption<T>) -> Unit,
    currentOption: T,
    // Fork-only: false greys the row out and keeps the menu closed
    enabled: Boolean = true,
    // Fork-only: wider for names such as the fonts'
    width: Dp = 180.dp,
) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FieldTitles(title, subtitle, enabled, modifier = Modifier.weight(1f))

        Spacer(modifier = Modifier.width(16.dp))

        Box(modifier = Modifier.alpha(if (enabled) 1f else 0.6f)) {
            DropDownMenuText(
                enabled = enabled,
                showIcons = false,
                currentValue = dropDownOptions.first { it.value == currentOption }.optionName,
                width = width,
                items = {
                    dropDownOptions.map {
                        ContextMenuElement.ContextTextEntry(it.optionName, onClick = { onOptionSelected(it) })
                    }
                },
            )
        }
    }
}

@Composable
fun SettingButton(
    title: String,
    subtitle: String,
    buttonText: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FieldTitles(title, subtitle, modifier = Modifier.weight(1f))

        Spacer(modifier = Modifier.width(16.dp))

        PrimaryButton(
            text = buttonText,
            onClick = onClick,
        )
    }
}

@Composable
fun SettingToggle(
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    value: Boolean,
    onValueChanged: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FieldTitles(title, subtitle, enabled, modifier = Modifier.weight(1f))

        Spacer(modifier = Modifier.width(16.dp))

        AppSwitch(
            enabled = enabled,
            isChecked = value,
            onValueChanged = onValueChanged,
        )
    }
}

@Composable
fun SettingIntInput(
    title: String,
    subtitle: String,
    value: Int,
    enabled: Boolean = true,
    onValueChanged: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FieldTitles(title, subtitle, enabled, modifier = Modifier.weight(1f))

        Spacer(modifier = Modifier.width(16.dp))

        var text by remember {
            mutableStateOf(value.toString())
        }

        var isError by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        AdjustableOutlinedTextField(
            value = text,
            modifier = Modifier.width(136.dp),
            keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
            isError = isError,
            enabled = enabled,
            onValueChange = {
                val textFiltered = it.filter { c -> c.isDigit() }
                if (textFiltered.isEmpty() || isValidInt(textFiltered)) {
                    isError = false

                    val newValue = textFiltered.toIntOrNull() ?: 0
                    text = newValue.toString()
                    onValueChanged(newValue)
                } else {
                    scope.launch {
                        isError = true
                        delay(500) // Show an error
                        isError = false
                    }
                }
            },
            colors = outlinedTextFieldColors(),
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End),
        )
    }
}

@Composable
fun SettingTextInput(
    title: String,
    subtitle: String,
    value: String,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    onValueChanged: (String) -> Unit,
    isError: Boolean = false,
    fieldHeight: Dp? = null,
    singleLine: Boolean = true,
) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        FieldTitles(title, subtitle, enabled, modifier = Modifier.weight(1f))

        Spacer(modifier = Modifier.width(16.dp))

        var text by remember {
            mutableStateOf(value)
        }

        AdjustableOutlinedTextField(
            value = text,
            modifier = Modifier
                .width(240.dp)
                .run {
                    if (fieldHeight != null) {
                        this.height(fieldHeight)
                    } else {
                        this
                    }
                },
            isError = isError,
            enabled = enabled,
            onValueChange = {
                text = it
                onValueChanged(it)
            },
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            colors = outlinedTextFieldColors(),
            singleLine = singleLine,
        )
    }
}

/** A setting's title and subtitle. Rows give it what their control leaves, so a long subtitle wraps instead. */
@Composable
internal fun FieldTitles(
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            color = MaterialTheme.colors.onBackground.copy(alpha = if (enabled) 1F else 0.6F),
            style = MaterialTheme.typography.body1,
            fontWeight = FontWeight.Medium,
        )

        Text(
            text = subtitle,
            // Fork-only: the secondary text colour, so that the title stands out. 4.5 : 1 in every built-in style
            color = MaterialTheme.colors.onBackgroundSecondary.copy(alpha = if (enabled) 1F else 0.6F),
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.body2,
        )
    }
}

private fun isValidInt(value: String): Boolean {
    return try {
        value.toInt()
        true
    } catch (ex: Exception) {
        false
    }
}

private fun isValidFloat(value: String): Boolean {
    return try {
        value.toFloat()
        true
    } catch (ex: Exception) {
        false
    }
}

fun isValidDateFormat(value: String): Boolean {
    return try {
        val zoneId = ZoneId.systemDefault()
        val sdf = DateTimeFormatter.ofPattern(value)
        sdf.format(Instant.now().atZone(zoneId).toLocalDate())
        true
    } catch (ex: Exception) {
        printError(TAG, "Is valid format date: ${ex.message}", ex)
        false
    }
}