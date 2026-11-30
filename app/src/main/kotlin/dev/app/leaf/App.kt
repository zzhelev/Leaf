@file:OptIn(ExperimentalComposeUiApi::class)

package dev.app.leaf

import dev.app.leaf.domain.commitmessage.MessageCleanup
import dev.app.leaf.domain.credentials.ForgetCredentialsWhenCachingStops
import dev.app.leaf.domain.rewrite.OntoBase
import dev.app.leaf.domain.rewrite.OntoBaseCheck
import dev.app.leaf.domain.rewrite.PlanCheck
import dev.app.leaf.domain.rewrite.RebasePlan
import dev.app.leaf.repositoryopen.PlanFile
import dev.app.leaf.ui.dialogs.DropCheck
import dev.app.leaf.domain.rewrite.RewriteRequest
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.LocalTextContextMenu
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.LocalWindowExceptionHandlerFactory
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.navigation3.runtime.NavKey
import dev.app.leaf.app.generated.resources.Res
import dev.app.leaf.app.generated.resources.app_menu_bigger_text
import dev.app.leaf.app.generated.resources.app_menu_check_for_updates
import dev.app.leaf.app.generated.resources.app_menu_default_text_size
import dev.app.leaf.app.generated.resources.app_menu_help
import dev.app.leaf.app.generated.resources.app_menu_smaller_text
import dev.app.leaf.app.generated.resources.app_menu_view
import dev.app.leaf.app.generated.resources.logo
import dev.app.leaf.avatarproviders.GravatarAvatarProvider
import dev.app.leaf.avatarproviders.NoneAvatarProvider
import dev.app.leaf.common.OS
import dev.app.leaf.common.currentOs
import dev.app.leaf.common.printLog
import dev.app.leaf.common.systemSeparator
import dev.app.leaf.updates.AppUpdater
import dev.app.leaf.data.git.signers.GpgProgramSigner
import dev.app.leaf.data.git.signers.SshProgramSigner
import dev.app.leaf.data.shell.LoginShellEnvironment
import dev.app.leaf.domain.branches.BranchesDeletionRequest
import dev.app.leaf.domain.TempFilesManager
import dev.app.leaf.domain.credentials.CredentialsRequest
import dev.app.leaf.domain.index.UnsupportedIndex
import dev.app.leaf.domain.ignore.IgnoreRequest
import dev.app.leaf.domain.models.*
import dev.app.leaf.domain.models.ui.TextSize
import dev.app.leaf.domain.models.ui.UiScale
import dev.app.leaf.domain.repositories.CompletedTask
import dev.app.leaf.domain.services.AppSettingsService
import dev.app.leaf.domain.sorting.DiscardedFiles
import dev.app.leaf.domain.styles.StylesService
import dev.app.leaf.keybindings.KeybindingOption
import dev.app.leaf.keybindings.matchesBinding
import dev.app.leaf.lfs.AppLfsFactory
import dev.app.leaf.domain.AppStateManager
import dev.app.leaf.theme.AppTheme
import dev.app.leaf.theme.dialogOverlay
import dev.app.leaf.theme.onBackgroundSecondary
import dev.app.leaf.ui.AppChrome
import dev.app.leaf.ui.AppTab
import dev.app.leaf.ui.AppViewModel
import dev.app.leaf.ui.LocalAppChrome
import dev.app.leaf.ui.LocalWindowMinimized
import dev.app.leaf.ui.TextSizeController
import dev.app.leaf.ui.TextSizeStep
import dev.app.leaf.ui.TextSizeStepSource
import dev.app.leaf.ui.textSizeStep
import dev.app.leaf.ui.components.TabsRow
import dev.app.leaf.ui.components.TabInformation
import dev.app.leaf.ui.context_menu.AppPopupMenu
import dev.app.leaf.domain.rebase.SkippedCommitsNotice
import dev.app.leaf.ui.dialogs.ConfirmableAction
import dev.app.leaf.ui.dialogs.FastForwardOffer
import dev.app.leaf.ui.dialogs.QuitDialog
import dev.app.leaf.ui.styles.StyleEditorStart
import dev.app.leaf.ui.window.KeepWindowPlacement
import dev.app.leaf.ui.window.TitleBar
import dev.app.leaf.ui.window.WindowTitleBar
import dev.app.leaf.ui.window.WindowPlacements
import dev.app.leaf.ui.window.linux.LinuxFrame
import dev.app.leaf.ui.window.linux.LinuxWindowFrame
import dev.app.leaf.ui.window.titleBarControl
import dev.app.leaf.ui.window.usableScreenAreas
import dev.app.leaf.ui.window.windowTitleBarOf
import dev.app.leaf.ui.window.windowStateOf
import dev.app.leaf.viewmodels.RepositoryTabViewModel
import kotlinx.coroutines.flow.first
import org.eclipse.jgit.lib.GpgConfig
import org.eclipse.jgit.lib.Signers
import org.eclipse.jgit.util.LfsFactory
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.Desktop
import java.io.File
import java.nio.file.Paths
import javax.inject.Inject
import javax.swing.SwingUtilities

private const val TAG = "App"
private const val MAX_CHARS_CURRENT_TAB_NAME = 250
private const val NEW_TAB_DEFAULT_NAME = "New tab"

sealed interface Screen : NavKey {
    data object Welcome : Screen
    data object RepositoryLoading : Screen
    data object RepositoryOpen : Screen
    data object Settings : Screen
    data object CloneRepository : Screen
    data class BranchRename(val ref: Branch) : Screen
    data class BranchChangeUpstream(val ref: Branch) : Screen
    data class BranchCreate(val targetCommit: Commit?) : Screen
    data class BranchDelete(val branch: Branch) : Screen

    /** "Delete N branches" and "Delete merged branches" (fork-only, upstream issue 116). */
    data class BranchesDelete(val request: BranchesDeletionRequest) : Screen

    data class TagCreate(val targetCommit: Commit) : Screen
    data class TagDelete(val tag: Tag) : Screen
    data class BranchReset(val targetCommit: Commit) : Screen
    data class AddEditRemote(val remote: Remote?) : Screen
    data class Error(val error: CompletedTask.Failure) : Screen
    /** git couldn't put back the changes that it set aside, which are in the stash list (fork-only). */
    data class ChangesInStash(val notice: AutostashNotice) : Screen
    /** The commits that Skip left out of a rebase that has ended (fork-only). */
    data class SkippedCommits(val notice: SkippedCommitsNotice) : Screen
    data object SubmoduleAdd : Screen
    data class HttpCredentials(val credentialsRequest: CredentialsRequest.HttpCredentialsRequest) : Screen
    data class SshCredentials(val credentialsRequest: CredentialsRequest.SshCredentialsRequest) : Screen
    data class SshHostKey(val request: CredentialsRequest.SshHostKeyRequest) : Screen
    data class AskpassPrompt(val request: CredentialsRequest.PromptRequest) : Screen
    data class AskpassConfirm(val request: CredentialsRequest.ConfirmRequest) : Screen
    data class LfsCredentials(val credentialsRequest: CredentialsRequest.LfsCredentialsRequest) : Screen
    data object QuickActions : Screen
    data object SignOffData : Screen
    data object Author : Screen
    data object StashWithMessage : Screen
    data object CheckForUpdates : Screen
    /** What Leaf is, its version and its links (fork-only: a dialog of its own, as the Welcome page drew it in place). */
    data object AppInfo : Screen
    /**
     * Asks for the identity to commit with (fork-only), as neither git nor JGit has one. [onAccept] or [onReject] answers
     * the commit that waits for it. The tab shows one at a time.
     */
    data class CommitIdentity(
        val authorInfo: AuthorInfo,
        val onAccept: (authorInfo: AuthorInfo, persist: Boolean) -> Unit,
        val onReject: () -> Unit,
    ) : Screen
    /** The discards that Leaf keeps for Undo, with Restore (fork-only, upstream issue 39). */
    data object RecentlyDiscarded : Screen
    /** The style editor (fork-only, docs/fork/custom-styles.md), over Settings. */
    data class StyleEditor(val start: StyleEditorStart) : Screen
    /**
     * Asks before [action], which [onConfirm] runs. With [onStopAsking], the dialog offers "Don't ask again", and
     * calls it before [onConfirm] when that's checked. Pass [onConfirm] in the parentheses: a trailing lambda would be
     * [onStopAsking].
     */
    data class ConfirmAction(
        val action: ConfirmableAction,
        val onConfirm: () -> Unit,
        val onStopAsking: (() -> Unit)? = null,
    ) : Screen
    /** Asks whether to fast-forward [offer]'s local branch, then [onCheckout] checks it out. */
    data class FastForwardOnCheckout(
        val offer: FastForwardOffer,
        val onCheckout: (fastForward: Boolean) -> Unit,
    ) : Screen
    data class DiscardFolderChanges(val folderPath: String, val discard: DiscardedFiles) : Screen
    /** Adds ignore rules for untracked files or a folder (fork-only). */
    data class Ignore(val request: IgnoreRequest) : Screen
    /** Removes [worktree] (fork-only), or with [discard] discards it: its changes and its branch go too. */
    data class WorktreeRemove(val worktree: Worktree, val discard: Boolean) : Screen
    data class WorktreeLock(val worktree: Worktree) : Screen
    /** Squash-merges or merges [worktree]'s branch into [target], the base's local branch (fork-only). */
    data class WorktreeMergeIntoBase(val worktree: Worktree, val kind: WorktreeMergeKind, val target: String) : Screen
    /** Cherry-picks the commits of [branch] that the current branch lacks (fork-only). */
    data class CherryPickBranch(val branch: Branch) : Screen
    /**
     * Asks the message of [request]'s squash or reword (fork-only), cleaned as [cleanup] says, then [onConfirm] rewrites
     * the commits with it.
     */
    data class RewriteCommits(
        val request: RewriteRequest,
        val cleanup: MessageCleanup,
        val checkOnto: (suspend () -> OntoBaseCheck?)? = null,
        val onConfirm: (message: String, onto: OntoBase?) -> Unit,
    ) : Screen
    /**
     * "Drop commit…" (fork-only, `docs/fork/commit-editor.md`): [plan] drops its first row, [check] checks it when the
     * dialog opens, and [onConfirm] runs it.
     */
    data class DropCommit(
        val plan: RebasePlan,
        val check: suspend () -> DropCheck,
        val filesOf: suspend () -> List<PlanFile>?,
        val onConfirm: (check: PlanCheck, autostash: Boolean) -> Unit,
    ) : Screen
    /** Rebases [worktree]'s branch onto [base], the base branch (fork-only). */
    data class WorktreeRebaseOntoBase(val worktree: Worktree, val base: String) : Screen
    /** Creates a worktree (fork-only) from [start]: the base branch, a branch or a commit. */
    data class WorktreeCreate(val start: NewWorktreeStart) : Screen
    data object WorktreesPrune : Screen
    data object WorktreesCleanUp : Screen
    /** Converts the worktree's [index] to the format JGit reads (fork-only), after showing the commands. */
    data class ConvertIndex(val index: UnsupportedIndex, val onConvert: () -> Unit) : Screen
}


class App @Inject constructor(
    private val appStateManager: AppStateManager,
    private val appSettings: AppSettingsService,
    private val stylesService: StylesService,
    private val appEnvInfo: AppEnvInfo,
    private val appViewModel: AppViewModel,
    private val tempFilesManager: TempFilesManager,
    private val logsRepository: LogsRepository,
    private val gpgSigner: GpgProgramSigner,
    private val sshSigner: SshProgramSigner,
    private val lfsFactory: AppLfsFactory,
    private val forgetCredentialsWhenCachingStops: ForgetCredentialsWhenCachingStops,
    private val loginShellEnvironment: LoginShellEnvironment,
    private val textSizes: TextSizeController,
    private val windowPlacements: WindowPlacements,
    private val appUpdater: AppUpdater,
) {
    @OptIn(ExperimentalFoundationApi::class)
    suspend fun start(args: Array<String>) {
        logsRepository.initLogging()
        logUncaughtErrors()
        // Fork-only: what this run is on, for bug reports that attach leaf.log
        printLog(TAG, runtimeDescription())
        // Fork-only: completes an update that the last run installed, and follows new releases (docs/fork/auto-update.md)
        appUpdater.start()
        // In the background, so that the shell has usually finished before the first hook needs its PATH
        loginShellEnvironment.prewarm()
        // Fork-only: turning "Cache credentials in memory" off forgets what was kept
        forgetCredentialsWhenCachingStops.start()

        Signers.set(GpgConfig.GpgFormat.OPENPGP, gpgSigner)
        Signers.set(GpgConfig.GpgFormat.SSH, sshSigner)

        val dirToOpen = getDirToOpen(args)

        appEnvInfo.isFlatpak = args.contains("--flatpak")
        appStateManager.loadRepositoriesTabs()

        appViewModel.loadPersistedTabs()
        LfsFactory.setInstance(lfsFactory)

        if (dirToOpen != null)
            addDirTab(dirToOpen)

        val themeInitial = appSettings.theme.first()
        val styleInitial = stylesService.selected.first()
        val codeColoursInitial = appSettings.codeColours.first()
        val fontsInitial = appSettings.fonts.first()
        val scaleInitial = appSettings.scaleUi.first()
        textSizes.start()
        val linesHeightTypeInitial = appSettings.linesHeightType.first()
        val avatarProviderTypeInitial = appSettings.avatarProvider.first()
        val dateFormatUseDefaultInitial = appSettings.dateFormatUseDefault.first()
        val dateFormatCustomFormatInitial = appSettings.dateFormatCustomFormat.first()
        val dateFormatIs24hInitial = appSettings.dateFormatIs24h.first()
        val dateFormatUseRelativeInitial = appSettings.dateFormatUseRelative.first()
        // Fork-only: on Linux, Leaf's own window frame when chosen in Settings, decided before the window exists
        val linuxFrame = LinuxFrame.atStart(appSettings.linuxTitleBar.first())

        application {
            val theme by appSettings.theme.collectAsState(themeInitial)
            val style by stylesService.selected.collectAsState(styleInitial)
            val codeColours by appSettings.codeColours.collectAsState(codeColoursInitial)
            val fonts by appSettings.fonts.collectAsState(fontsInitial)
            val scale = appSettings.scaleUi.collectAsState(scaleInitial).value
            val textSize by textSizes.size.collectAsState()
            val linesHeightType by appSettings.linesHeightType.collectAsState(linesHeightTypeInitial)
            val avatarProviderType by appSettings.avatarProvider.collectAsState(avatarProviderTypeInitial)
            val dateFormatUseDefault by appSettings.dateFormatUseDefault.collectAsState(dateFormatUseDefaultInitial)
            val dateFormatCustomFormat by appSettings.dateFormatCustomFormat.collectAsState(
                dateFormatCustomFormatInitial
            )
            val dateFormatIs24h by appSettings.dateFormatIs24h.collectAsState(dateFormatIs24hInitial)
            val dateFormatUseRelative by appSettings.dateFormatUseRelative.collectAsState(dateFormatUseRelativeInitial)

            val dateFormat by derivedStateOf {
                DateTimeFormat(
                    useSystemDefault = dateFormatUseDefault,
                    customFormat = dateFormatCustomFormat,
                    is24hours = dateFormatIs24h,
                    useRelativeDate = dateFormatUseRelative,
                )
            }

            // Fork-only: the window opens as it was when Leaf last closed (The window, in CLAUDE.md)
            val windowState = remember { windowStateOf(windowPlacements.opening(usableScreenAreas())) }

            val currentTab = appViewModel.currentTab.collectAsState().value
            val tabName = currentTab?.name?.collectAsState()?.value
            val worktreeName = currentTab?.worktreeName?.collectAsState()?.value
            val currentTabName = listOfNotNull(tabName ?: NEW_TAB_DEFAULT_NAME, worktreeName)
                .joinToString(" · ")
                .take(MAX_CHARS_CURRENT_TAB_NAME)

            LaunchedEffect(currentTab, tabName) {
                appViewModel.updatePersistedTabs()
            }

            // Fork-only: every way of quitting asks first while a conflict resolver has changes that aren't saved
            val quitNow: () -> Unit = {
                SwingUtilities.invokeLater {
                    // Fork-only: a prepared update installs once Leaf has quit, when the user asked for it
                    appUpdater.installAtExit()
                    tempFilesManager.clearAll()
                    this@application.exitApplication()
                }
            }

            // Fork-only: Restart now in the update dialog quits as any quit does, which may ask about unsaved work first
            LaunchedEffect(Unit) {
                appUpdater.restartRequests.collect {
                    appViewModel.quit(onQuit = quitNow, onCancelled = appUpdater::restartCancelled)
                }
            }

            // Fork-only: an install that failed says why in the update dialog of the tab that shows, once
            val installOutcome = appUpdater.outcome.collectAsState().value

            var isFailedInstallShown by remember { mutableStateOf(false) }

            LaunchedEffect(installOutcome, currentTab) {
                val backStack = currentTab?.data?.backStack

                if (!isFailedInstallShown && installOutcome?.isUpdated == false && backStack != null) {
                    isFailedInstallShown = true

                    if (Screen.CheckForUpdates !in backStack) {
                        backStack.add(Screen.CheckForUpdates)
                    }
                }
            }

            DisposableEffect(Unit) {
                // macOS: Cmd+Q, Quit in the app menu and the Dock, logging out. Without a handler, the JDK exits at once.
                val desktop = desktopSupporting(Desktop.Action.APP_QUIT_HANDLER)

                desktop?.setQuitHandler { _, response ->
                    appViewModel.quit(onQuit = quitNow, onCancelled = response::cancelQuit)
                }

                onDispose { desktop?.setQuitHandler(null) }
            }

            DisposableEffect(Unit) {
                // Fork-only, macOS: the app menu's Settings item, with ⌘,. Without a handler, the item is greyed out.
                val desktop = desktopSupporting(Desktop.Action.APP_PREFERENCES)

                desktop?.setPreferencesHandler {
                    SwingUtilities.invokeLater { appViewModel.currentTab.value?.data?.showSettings() }
                }

                onDispose { desktop?.setPreferencesHandler(null) }
            }

            val quitPrompt = appViewModel.quitPrompt.collectAsState().value

            // Fork-only: errors that Compose catches in the window go to Leaf's log with their stack traces
            val windowErrors = remember { LoggingWindowExceptionHandlerFactory() }

            CompositionLocalProvider(LocalWindowExceptionHandlerFactory provides windowErrors) {
                Window(
                    title = "${System.getenv("title") ?: AppConstants.APP_NAME} - $currentTabName",
                    onCloseRequest = { appViewModel.quit(onQuit = quitNow) },
                    state = windowState,
                    icon = painterResource(Res.drawable.logo),
                    undecorated = linuxFrame != null,
                    // Fork-only: the text size's shortcuts, wherever the focus is
                    onPreviewKeyEvent = { event ->
                        val step = event.textSizeStep()
                        step?.let { textSizes.step(it, TextSizeStepSource.KEY) }
                        step != null
                    },
                ) {
                    // Windows and Linux would show a Swing menu bar inside the window, which doesn't look like the rest of
                    // Leaf. macOS shows it in the system menu bar, where apps usually let you check for updates.
                    if (currentOs == OS.MAC) {
                        MenuBar {
                            // Fork-only: the text size, with its shortcuts
                            Menu(stringResource(Res.string.app_menu_view)) {
                                Item(
                                    text = stringResource(Res.string.app_menu_bigger_text),
                                    shortcut = KeyShortcut(Key.Equals, meta = true),
                                    enabled = TextSize.bigger(textSize) != textSize,
                                    onClick = { textSizes.step(TextSizeStep.BIGGER, TextSizeStepSource.MENU) },
                                )
                                Item(
                                    text = stringResource(Res.string.app_menu_smaller_text),
                                    shortcut = KeyShortcut(Key.Minus, meta = true),
                                    enabled = TextSize.smaller(textSize) != textSize,
                                    onClick = { textSizes.step(TextSizeStep.SMALLER, TextSizeStepSource.MENU) },
                                )
                                Item(
                                    text = stringResource(Res.string.app_menu_default_text_size),
                                    shortcut = KeyShortcut(Key.Zero, meta = true),
                                    enabled = textSize != TextSize.DEFAULT,
                                    onClick = { textSizes.step(TextSizeStep.DEFAULT, TextSizeStepSource.MENU) },
                                )
                            }

                            Menu(stringResource(Res.string.app_menu_help)) {
                                Item(
                                    text = stringResource(Res.string.app_menu_check_for_updates),
                                    onClick = {
                                        val backStack = currentTab?.data?.backStack

                                        if (backStack != null && Screen.CheckForUpdates !in backStack) {
                                            backStack.add(Screen.CheckForUpdates)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Fork-only: the tabs go in the window's title bar on macOS and Windows, and on Linux when Leaf draws its
                    // frame (docs/fork/window-chrome.md)
                    val titleBar = remember(window) { windowTitleBarOf(window) ?: linuxFrame?.titleBar(window) }

                    // Fork-only: keeps where the window is, for the next run
                    KeepWindowPlacement(window, windowState, windowPlacements)

                    val compositionValues: MutableList<ProvidedValue<*>> =
                        mutableListOf(LocalTextContextMenu provides AppPopupMenu())

                    // Fork-only: Scale is on top of the screen's own scale, which follows the window to another screen,
                    // and Text size changes the text alone, through Compose's font scale
                    val windowDensity = LocalDensity.current
                    compositionValues.add(
                        LocalDensity provides Density(
                            UiScale.densityOf(scale, windowDensity.density),
                            TextSize.scaleOf(textSize),
                        )
                    )

                    val avatarProvider = when (avatarProviderType) {
                        AvatarProviderType.Gravatar -> GravatarAvatarProvider()
                        AvatarProviderType.None -> NoneAvatarProvider()
                    }

                    compositionValues.add(LocalAvatarProvider provides avatarProvider)
                    compositionValues.add(LocalDateTimeFormat provides dateFormat)
                    compositionValues.add(LocalWindowMinimized provides windowState.isMinimized)

                    // A quit from the Dock or a logout can come while Leaf is minimized or in the background
                    LaunchedEffect(quitPrompt != null) {
                        if (quitPrompt != null) {
                            windowState.isMinimized = false
                            window.toFront()

                            desktopSupporting(Desktop.Action.APP_REQUEST_FOREGROUND)?.requestForeground(false)
                        }
                    }

                    CompositionLocalProvider(
                        values = compositionValues.toTypedArray()
                    ) {
                        AppTheme(
                            selectedTheme = theme,
                            style = style,
                            codeColours = codeColours,
                            linesHeightType = linesHeightType,
                            fonts = fonts,
                        ) {
                            LinuxWindowFrame(linuxFrame, window) {
                                Box(modifier = Modifier.background(MaterialTheme.colors.background)) {
                                    AppTabs(
                                        titleBar = titleBar,
                                        window = window,
                                        isFullscreen = windowState.placement == WindowPlacement.Fullscreen,
                                    )
                                }
                            }

                            if (quitPrompt != null) {
                                Dialog(
                                    onDismissRequest = { appViewModel.answerQuit(null) },
                                    properties = DialogProperties(
                                        scrimColor = MaterialTheme.colors.dialogOverlay,
                                        dismissOnClickOutside = false,
                                        usePlatformDefaultWidth = false,
                                    ),
                                ) {
                                    QuitDialog(quitPrompt, onAnswer = appViewModel::answerQuit)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun addDirTab(dirToOpen: File) {
        val absolutePath = dirToOpen.normalize().absolutePath
            .removeSuffix(systemSeparator)
            .removeSuffix("$systemSeparator.git")

        appViewModel.addNewTabFromPath(absolutePath, true)
    }


    @Composable
    fun AppTabs(titleBar: WindowTitleBar?, window: ComposeWindow, isFullscreen: Boolean) {
        val tabs by appViewModel.tabs.collectAsState()
        val currentTab = appViewModel.currentTab.collectAsState().value
        // Fork-only: the conflict resolver's Focus hides the tab bar
        val chrome = remember { AppChrome() }
        // Fork-only: the tab whose name is being edited, which takes the keys that would change or close tabs
        var renamingTab by remember { mutableStateOf<TabInformation<RepositoryTabViewModel>?>(null) }
        val isRenamingTab = renamingTab != null && renamingTab in tabs

        SideEffect { chrome.isTabBeingRenamed = isRenamingTab }

        if (currentTab != null) {
            Column(
                modifier = Modifier
                    .background(MaterialTheme.colors.background)
                    .onPreviewKeyEvent {
                        when {
                            isRenamingTab -> false

                            it.matchesBinding(KeybindingOption.OPEN_NEW_TAB) -> {
                                appViewModel.addNewEmptyTab()
                                true
                            }

                            it.matchesBinding(KeybindingOption.CLOSE_CURRENT_TAB) -> {
                                appViewModel.closeTab(currentTab)
                                true
                            }

                            it.matchesBinding(KeybindingOption.CHANGE_CURRENT_TAB_LEFT) -> {
                                val tabToSelect = tabs.getOrNull(tabs.indexOf(currentTab) - 1)
                                if (tabToSelect != null) {
                                    appViewModel.selectTab(tabToSelect)
                                }
                                true
                            }

                            it.matchesBinding(KeybindingOption.CHANGE_CURRENT_TAB_RIGHT) -> {
                                val tabToSelect = tabs.getOrNull(tabs.indexOf(currentTab) + 1)
                                if (tabToSelect != null) {
                                    appViewModel.selectTab(tabToSelect)
                                }
                                true
                            }

                            else -> false
                        }
                    }
            ) {
                @Composable
                fun TabsOfWindow(modifier: Modifier, titleBarWidth: Dp? = null) {
                    Tabs(
                        tabsInformationList = tabs,
                        currentTab = currentTab,
                        onAddedTab = {
                            appViewModel.addNewEmptyTab()
                        },
                        onCloseTab = { tab ->
                            appViewModel.closeTab(tab)
                        },
                        renamingTab = renamingTab,
                        onRenamingTabChange = { renamingTab = it },
                        modifier = modifier,
                        titleBarWidth = titleBarWidth,
                    )
                }

                if (titleBar != null) {
                    // Fork-only: the bar stays while Focus hides the tabs, as it holds the window's buttons
                    TitleBar(titleBar, window, isFullscreen) { controls ->
                        if (!chrome.tabBarHidden) {
                            BoxWithConstraints {
                                TabsOfWindow(Modifier.titleBarControl(controls), titleBarWidth = maxWidth)
                            }
                        }
                    }
                } else if (!chrome.tabBarHidden) {
                    TabsOfWindow(Modifier.fillMaxWidth())
                }

                CompositionLocalProvider(LocalTab provides currentTab.data, LocalAppChrome provides chrome) {
                    TabContent(currentTab.data)
                }
            }
        } else if (titleBar != null) {
            TitleBar(titleBar, window, isFullscreen) {}
        }
    }

    @Composable
    fun Tabs(
        tabsInformationList: List<TabInformation<RepositoryTabViewModel>>,
        currentTab: TabInformation<RepositoryTabViewModel>?,
        onAddedTab: () -> Unit,
        onCloseTab: (TabInformation<RepositoryTabViewModel>) -> Unit,
        renamingTab: TabInformation<RepositoryTabViewModel>?,
        onRenamingTabChange: (TabInformation<RepositoryTabViewModel>?) -> Unit,
        modifier: Modifier,
        titleBarWidth: Dp?,
    ) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabsRow(
                tabs = tabsInformationList,
                defaultTabName = NEW_TAB_DEFAULT_NAME,
                currentTab = currentTab,
                onTabSelected = { selectedTab ->
                    appViewModel.selectTab(selectedTab)
                },
                onTabClosed = onCloseTab,
                onAddNewTab = onAddedTab,
                onMoveTab = { fromIndex, toIndex ->
                    appViewModel.onMoveTab(fromIndex, toIndex)
                },
                renamingTab = renamingTab,
                onRenamingTabChange = onRenamingTabChange,
                // The tab's shortcuts need something in the tab to have the focus, which the field had
                onRenamedFromKeyboard = { currentTab?.data?.requestContentFocus() },
                titleBarWidth = titleBarWidth,
            )
        }
    }

    private fun getDirToOpen(args: Array<String>): File? {
        if (args.isNotEmpty()) {
            val repoToOpen = args.first()
            val path = Paths.get(repoToOpen)

            val repoDir = if (!path.isAbsolute)
                File(System.getProperty("user.dir"), repoToOpen)
            else
                path.toFile()

            return if (repoDir.isDirectory)
                repoDir
            else
                null
        }

        return null
    }
}

/** The desktop, when it supports [action] (fork-only). Without desktop support, [Desktop.getDesktop] throws. */
private fun desktopSupporting(action: Desktop.Action): Desktop? =
    if (Desktop.isDesktopSupported()) Desktop.getDesktop().takeIf { it.isSupported(action) } else null

@Composable
private fun TabContent(viewModel: RepositoryTabViewModel) {
    Box(
        modifier = Modifier
            .background(MaterialTheme.colors.background)
            .fillMaxSize(),
    ) {
        AppTab(viewModel)
    }
}

@Composable
fun LoadingRepository(repoPath: String) {
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Opening repository", fontSize = 36.sp, color = MaterialTheme.colors.onBackground)
            Text(repoPath, fontSize = 24.sp, color = MaterialTheme.colors.onBackgroundSecondary)
        }
    }
}
