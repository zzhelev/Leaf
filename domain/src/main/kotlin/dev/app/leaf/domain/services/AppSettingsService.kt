package dev.app.leaf.domain.services

import dev.app.leaf.common.flows.defaultIfNull
import dev.app.leaf.domain.commitmessage.CommitMessageHints
import dev.app.leaf.domain.commitmessage.CommitMessageRuler
import dev.app.leaf.domain.commitmessage.ConventionalCommitsMode
import dev.app.leaf.domain.editor.EditorSettings
import dev.app.leaf.domain.editor.LinkedWorktreeOpening
import dev.app.leaf.domain.models.AppConfig
import dev.app.leaf.domain.models.AvatarProviderType
import dev.app.leaf.domain.models.DiffTextViewType
import dev.app.leaf.domain.models.DiffWhitespaceMode
import dev.app.leaf.domain.models.LogColumnsSettings
import dev.app.leaf.domain.models.ConflictOpener
import dev.app.leaf.domain.models.ConflictResolverLayout
import dev.app.leaf.domain.models.WorktreeLabelRule
import dev.app.leaf.domain.models.WorktreesRefreshIntervals
import dev.app.leaf.domain.models.WorktreesUntouchedDays
import dev.app.leaf.domain.models.ui.FontSettings
import dev.app.leaf.domain.models.ui.InterfaceFont
import dev.app.leaf.domain.models.ui.LinesHeightType
import dev.app.leaf.domain.models.ui.TextSize
import dev.app.leaf.domain.models.ui.UiScale
import dev.app.leaf.domain.models.ui.codeFontName
import dev.app.leaf.domain.models.ui.Theme
import dev.app.leaf.domain.repositories.AppSettingsRepository
import dev.app.leaf.domain.sorting.FilesViewState
import dev.app.leaf.domain.sorting.RefPanelSettings
import dev.app.leaf.domain.sorting.SortSettingsCodec
import dev.app.leaf.domain.styles.BuiltInStyles
import dev.app.leaf.domain.styles.CodeColours
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AppSettingsService @Inject constructor(
    private val appSettingsRepository: AppSettingsRepository,
) {
    suspend fun setConfiguration(appConfig: AppConfig) {
        appSettingsRepository.setConfiguration(appConfig)
    }

    /** Fork-only: on top of the screen's own scale since 2026-11-08, 1 by default. See [UiScale]. */
    val scaleUi: Flow<Float> get() = appSettingsRepository.scaleUi.map(UiScale::of)

    /** Fork-only: the size of the main text in points, one of [TextSize.CHOICES]. */
    val textSize: Flow<Int> get() = appSettingsRepository.textSize.map(TextSize::of)

    /** Fork-only: whether Leaf draws the window's frame on Linux, off by default. See [AppConfig.LinuxTitleBar]. */
    val linuxTitleBar: Flow<Boolean> get() = appSettingsRepository.linuxTitleBar.defaultIfNull { false }

    /** Fork-only: whether the toolbar's buttons show their names, on by default. See [AppConfig.ToolbarLabels]. */
    val toolbarLabels: Flow<Boolean> get() = appSettingsRepository.toolbarLabels.defaultIfNull { true }

    /** Fork-only: whether Leaf downloads a new release once it finds one, off by default. It installs nothing alone. */
    val downloadUpdatesInBackground: Flow<Boolean>
        get() = appSettingsRepository.downloadUpdatesInBackground.defaultIfNull { false }

    /** Fork-only: the interface font, the code font and its ligatures, as one setting. See [FontSettings]. */
    val fonts: Flow<FontSettings>
        get() = combine(
            appSettingsRepository.interfaceFont,
            appSettingsRepository.codeFont,
            appSettingsRepository.codeLigatures,
        ) { interfaceFont, codeFont, codeLigatures ->
            FontSettings(
                interfaceFont = interfaceFont ?: InterfaceFont.DEFAULT,
                codeFont = codeFontName(codeFont),
                codeLigatures = codeLigatures ?: false,
            )
        }
    val theme: Flow<Theme> get() = appSettingsRepository.theme.defaultIfNull { DEFAULT_THEME }

    /** Fork-only: the id of the style that draws Leaf, Tonal's when none was chosen. See `StylesService`. */
    val styleId: Flow<String> get() = appSettingsRepository.styleId.defaultIfNull { BuiltInStyles.DEFAULT_ID }

    /** Fork-only: whose colours code is drawn in, each style's own when none was chosen. */
    val codeColours: Flow<CodeColours> get() = appSettingsRepository.codeColours.defaultIfNull { CodeColours.DEFAULT }

    val linesHeightType: Flow<LinesHeightType> get() = appSettingsRepository.linesHeightType.defaultIfNull { DEFAULT_LINES_HEIGHT }
    val dateFormatUseDefault: Flow<Boolean> get() = appSettingsRepository.dateFormatUseDefault.defaultIfNull { DEFAULT_DATE_USE_DEFAULT }
    val dateFormatCustomFormat: Flow<String> get() = appSettingsRepository.dateFormatCustomFormat.defaultIfNull { DEFAULT_DATE_CUSTOM_FORMAT }
    val dateFormatIs24h: Flow<Boolean> get() = appSettingsRepository.dateFormatIs24h.defaultIfNull { DEFAULT_DATE_IS_24H }
    val dateFormatUseRelative: Flow<Boolean> get() = appSettingsRepository.dateFormatUseRelative.defaultIfNull { DEFAULT_DATE_USE_RELATIVE }
    val avatarProvider: Flow<AvatarProviderType> get() = appSettingsRepository.avatarProvider.defaultIfNull { DEFAULT_AVATAR_PROVIDER }
    val swapStatusPanes: Flow<Boolean> get() = appSettingsRepository.swapStatusPanes.defaultIfNull { DEFAULT_SWAP_STATUS_PANES }
    /** Whether discarding a hunk or a line in the diff asks first. Discarding files always asks. */
    val confirmHunkAndLineDiscards: Flow<Boolean>
        get() = appSettingsRepository.confirmHunkAndLineDiscards.defaultIfNull {
            DEFAULT_CONFIRM_HUNK_AND_LINE_DISCARDS
        }
    val diffDisplayFullFile: Flow<Boolean> get() = appSettingsRepository.diffDisplayFullFile.defaultIfNull { DEFAULT_DIFF_DISPLAY_FULL_FILE }
    val diffTextViewType: Flow<DiffTextViewType> get() = appSettingsRepository.diffTextViewType.defaultIfNull { DEFAULT_DIFF_TEXT_VIEW_TYPE }
    val refPanelSettings: Flow<RefPanelSettings> get() = appSettingsRepository.refPanelSettings.defaultIfNull { RefPanelSettings() }
    val filesChangedView: Flow<FilesViewState>
        get() = combine(
            appSettingsRepository.filesChangedView,
            appSettingsRepository.showChangesAsTree,
            SortSettingsCodec::filesViewStateOrLegacy,
        )
    val logColumns: Flow<LogColumnsSettings> get() = appSettingsRepository.logColumns.defaultIfNull { LogColumnsSettings() }
    val pullWithRebase: Flow<Boolean> get() = appSettingsRepository.pullWithRebase.defaultIfNull { DEFAULT_PULL_WITH_REBASE }
    val pushWithLease: Flow<Boolean> get() = appSettingsRepository.pushWithLease.defaultIfNull { DEFAULT_PUSH_WITH_LEASE }
    val fastForwardMerge: Flow<Boolean> get() = appSettingsRepository.fastForwardMerge.defaultIfNull { DEFAULT_FAST_FORWARD_MERGE }
    val autoStashOnMerge: Flow<Boolean> get() = appSettingsRepository.autoStashOnMerge.defaultIfNull { DEFAULT_AUTO_STASH_ON_MERGE }
    val cloneDefaultDirectory: Flow<String?> get() = appSettingsRepository.cloneDefaultDirectory
    val gitExecutablePath: Flow<String?> get() = appSettingsRepository.gitExecutablePath

    /** Whether push, fetch and pull run the git CLI, or JGit, Leaf's built-in implementation. */
    val remoteOperationsWithGit: Flow<Boolean>
        get() = appSettingsRepository.remoteOperationsWithGit.defaultIfNull { DEFAULT_REMOTE_OPERATIONS_WITH_GIT }

    /** Seconds between two refreshes of the worktree list while it's shown, 0 for none. */
    val worktreesRefreshInterval: Flow<Int>
        get() = appSettingsRepository.worktreesRefreshInterval.defaultIfNull {
            WorktreesRefreshIntervals.DEFAULT_SECONDS
        }

    /** Days without a change after which a worktree shows as idle, 0 for never. */
    val worktreesUntouchedDays: Flow<Int>
        get() = appSettingsRepository.worktreesUntouchedDays.defaultIfNull { WorktreesUntouchedDays.DEFAULT_DAYS }

    /** The user's rules for labelling worktrees, see [AppConfig.WorktreeLabels]. */
    val worktreeLabels: Flow<List<WorktreeLabelRule>>
        get() = appSettingsRepository.worktreeLabels.defaultIfNull { emptyList() }

    /** What double-clicking a conflicted file and the banner's Resolve conflicts open. */
    val conflictOpener: Flow<ConflictOpener>
        get() = appSettingsRepository.conflictOpener.defaultIfNull { ConflictOpener.DEFAULT }

    /** How the built-in resolver lays out the sides and the result. */
    val conflictResolverLayout: Flow<ConflictResolverLayout>
        get() = appSettingsRepository.conflictResolverLayout.defaultIfNull { ConflictResolverLayout.DEFAULT }

    /** Whether the built-in resolver wraps long lines. */
    val conflictResolverWrapLines: Flow<Boolean>
        get() = appSettingsRepository.conflictResolverWrapLines.defaultIfNull { true }

    /** Whether the diff pane wraps long lines. */
    val diffWrapLines: Flow<Boolean>
        get() = appSettingsRepository.diffWrapLines.defaultIfNull { true }

    /** Whether the log stays above an open diff. Off gives the diff the whole centre pane, as it had before. */
    val diffKeepsLog: Flow<Boolean>
        get() = appSettingsRepository.diffKeepsLog.defaultIfNull { true }

    /** Whether the commit field counts a long subject and tints what goes past 72 characters. */
    val commitSubjectLengthHint: Flow<Boolean>
        get() = appSettingsRepository.commitSubjectLengthHint.defaultIfNull { true }

    /** The column of the commit field's ruler, 0 for none. */
    val commitMessageRuler: Flow<Int>
        get() = appSettingsRepository.commitMessageRuler.defaultIfNull { CommitMessageRuler.DEFAULT_COLUMN }

    /** When the commit field suggests Conventional Commits types and scopes. */
    val conventionalCommitsSuggestions: Flow<ConventionalCommitsMode>
        get() = appSettingsRepository.conventionalCommitsSuggestions.defaultIfNull { ConventionalCommitsMode.DEFAULT }

    /** The commit field's helpers, as the settings above turn them on. */
    val commitMessageHints: Flow<CommitMessageHints>
        get() = combine(
            commitSubjectLengthHint,
            commitMessageRuler,
            conventionalCommitsSuggestions,
        ) { subjectLength, rulerColumn, conventionalCommits ->
            CommitMessageHints(subjectLength, rulerColumn, conventionalCommits)
        }

    /** How the diffs treat whitespace when they compare two versions of a file. */
    val diffWhitespace: Flow<DiffWhitespaceMode>
        get() = appSettingsRepository.diffWhitespace.defaultIfNull { DiffWhitespaceMode.DEFAULT }

    /** Whether the diffs mark spaces, tabs and line endings. */
    val diffShowWhitespace: Flow<Boolean>
        get() = appSettingsRepository.diffShowWhitespace.defaultIfNull { false }
    val cacheCredentialsInMemory: Flow<Boolean> get() = appSettingsRepository.cacheCredentialsInMemory.defaultIfNull { DEFAULT_CACHE_CREDENTIALS_IN_MEMORY }
    val terminalPath: Flow<String?> get() = appSettingsRepository.terminalPath

    /** Fork-only: Settings › Editor, as one setting. See [EditorSettings]. */
    val editorSettings: Flow<EditorSettings>
        get() = combine(
            appSettingsRepository.editor,
            appSettingsRepository.editorCommand,
            appSettingsRepository.editorLinkedWorktree,
            appSettingsRepository.repositoryEditors,
        ) { editor, command, linkedWorktree, repositoryEditors ->
            EditorSettings(
                editor = editor?.takeIf { it.isNotBlank() },
                customCommand = command.orEmpty(),
                linkedWorktree = LinkedWorktreeOpening.of(linkedWorktree),
                repositoryEditors = repositoryEditors.orEmpty(),
            )
        }

    companion object {
        val DEFAULT_THEME = Theme.Dark
        val DEFAULT_LINES_HEIGHT = LinesHeightType.SPACED
        const val DEFAULT_DATE_USE_DEFAULT = true
        const val DEFAULT_DATE_IS_24H = true
        const val DEFAULT_DATE_USE_RELATIVE = true
        const val DEFAULT_DATE_CUSTOM_FORMAT = "dd MMM yyyy"
        val DEFAULT_AVATAR_PROVIDER = AvatarProviderType.Gravatar
        const val DEFAULT_SWAP_STATUS_PANES = false
        const val DEFAULT_CONFIRM_HUNK_AND_LINE_DISCARDS = true
        const val DEFAULT_DIFF_DISPLAY_FULL_FILE = false
        val DEFAULT_DIFF_TEXT_VIEW_TYPE = DiffTextViewType.Unified
        const val DEFAULT_PULL_WITH_REBASE = false
        const val DEFAULT_PUSH_WITH_LEASE = true
        const val DEFAULT_REMOTE_OPERATIONS_WITH_GIT = true
        const val DEFAULT_FAST_FORWARD_MERGE = true
        const val DEFAULT_AUTO_STASH_ON_MERGE = true
        const val DEFAULT_CACHE_CREDENTIALS_IN_MEMORY = true
    }
}