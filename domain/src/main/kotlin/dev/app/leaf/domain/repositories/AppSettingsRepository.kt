package dev.app.leaf.domain.repositories

import dev.app.leaf.domain.commitmessage.ConventionalCommitsMode
import dev.app.leaf.domain.models.AppConfig
import dev.app.leaf.domain.models.AvatarProviderType
import dev.app.leaf.domain.models.DiffTextViewType
import dev.app.leaf.domain.models.DiffWhitespaceMode
import dev.app.leaf.domain.models.CommitChangesSectionSizes
import dev.app.leaf.domain.models.CenterSplitSizes
import dev.app.leaf.domain.models.LogColumnsSettings
import dev.app.leaf.domain.models.StatusSectionSizes
import dev.app.leaf.domain.models.ConflictOpener
import dev.app.leaf.domain.window.SavedWindow
import dev.app.leaf.domain.models.ConflictResolverLayout
import dev.app.leaf.domain.models.WorktreeLabelRule
import dev.app.leaf.domain.models.ui.InterfaceFont
import dev.app.leaf.domain.models.ui.LinesHeightType
import dev.app.leaf.domain.models.ui.Theme
import dev.app.leaf.domain.sorting.FilesViewState
import dev.app.leaf.domain.sorting.RefPanelSettings
import dev.app.leaf.domain.styles.CodeColours
import kotlinx.coroutines.flow.Flow

interface AppSettingsRepository {
    // UI
    val scaleUi: Flow<Float?>
    val textSize: Flow<Int?>
    val linuxTitleBar: Flow<Boolean?>
    val toolbarLabels: Flow<Boolean?>
    val downloadUpdatesInBackground: Flow<Boolean?>
    val interfaceFont: Flow<InterfaceFont?>
    val codeFont: Flow<String?>
    val codeLigatures: Flow<Boolean?>
    val theme: Flow<Theme?>
    val styleId: Flow<String?>
    val codeColours: Flow<CodeColours?>
    val linesHeightType: Flow<LinesHeightType?>
    val dateFormatUseDefault: Flow<Boolean?>
    val dateFormatCustomFormat: Flow<String?>
    val dateFormatIs24h: Flow<Boolean?>
    val dateFormatUseRelative: Flow<Boolean?>
    val avatarProvider: Flow<AvatarProviderType?>
    val swapStatusPanes: Flow<Boolean?>
    val confirmHunkAndLineDiscards: Flow<Boolean?>
    /** Read only: the list/tree toggle of Leaf 1.1.0 and older, the default for [filesChangedView] until it is saved. */
    val showChangesAsTree: Flow<Boolean?>
    val diffDisplayFullFile: Flow<Boolean?>
    val diffTextViewType: Flow<DiffTextViewType?>
    val refPanelSettings: Flow<RefPanelSettings?>
    val filesChangedView: Flow<FilesViewState?>
    val logColumns: Flow<LogColumnsSettings?>

    // Git
    val pullWithRebase: Flow<Boolean?>
    val pushWithLease: Flow<Boolean?>
    val fastForwardMerge: Flow<Boolean?>
    val autoStashOnMerge: Flow<Boolean?>
    val cloneDefaultDirectory: Flow<String?>
    val gitExecutablePath: Flow<String?>
    val remoteOperationsWithGit: Flow<Boolean?>
    val worktreesRefreshInterval: Flow<Int?>
    val worktreesUntouchedDays: Flow<Int?>
    val worktreeLabels: Flow<List<WorktreeLabelRule>?>
    val conflictOpener: Flow<ConflictOpener?>
    val conflictResolverLayout: Flow<ConflictResolverLayout?>
    val conflictResolverWrapLines: Flow<Boolean?>
    val diffWrapLines: Flow<Boolean?>
    val diffKeepsLog: Flow<Boolean?>
    val commitSubjectLengthHint: Flow<Boolean?>
    val commitMessageRuler: Flow<Int?>
    val conventionalCommitsSuggestions: Flow<ConventionalCommitsMode?>

    val diffWhitespace: Flow<DiffWhitespaceMode?>
    val diffShowWhitespace: Flow<Boolean?>

    // Network
    val cacheCredentialsInMemory: Flow<Boolean?>

    // Tools
    val terminalPath: Flow<String?>

    /** Fork-only: Settings › Editor, see [dev.app.leaf.domain.editor.EditorSettings]. */
    val editor: Flow<String?>
    val editorCommand: Flow<String?>
    val editorLinkedWorktree: Flow<String?>
    val repositoryEditors: Flow<Map<String, String>?>

    suspend fun setConfiguration(appConfig: AppConfig)

    var latestTabsOpened: String

    /** Fork-only: the names and colours of the saved tabs, next to [latestTabsOpened] (upstream issue 242). */
    var latestTabsLooks: String
    var latestRepositoryTabSelected: Int
    var latestOpenedRepositoriesPath: String
    var firstPaneWidth: Float
    var thirdPaneWidth: Float
    var statusSectionSizes: StatusSectionSizes
    var centerSplitSizes: CenterSplitSizes

    /** Whether the branches pane is folded away, for every tab (fork-only). */
    var branchesPaneFolded: Boolean

    /** Whether the changes pane (Files changed, or Staged, Unstaged and the commit box) is folded away, for every tab (fork-only). */
    var changesPaneFolded: Boolean
    var commitChangesSectionSizes: CommitChangesSectionSizes

    /** Fork-only: how the window was when Leaf last ran, and where it last floated, or null before the first run. */
    var savedWindow: SavedWindow?
}