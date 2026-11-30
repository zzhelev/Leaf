package dev.app.leaf.repositoryopen

import dev.app.leaf.domain.diff.anchorAt
import dev.app.leaf.domain.models.DiffResult
import dev.app.leaf.domain.models.DiffType
import dev.app.leaf.domain.models.StatusType
import dev.app.leaf.domain.models.RepositorySelectionState
import dev.app.leaf.domain.editor.ShowInFileManagerUseCase
import dev.app.leaf.domain.editor.OpenInEditorUseCase
import dev.app.leaf.domain.conflicts.EditorSyntax
import dev.app.leaf.domain.editing.EditHunkUseCase
import dev.app.leaf.domain.editing.ReadFileForEditUseCase
import dev.app.leaf.domain.editing.SaveFileEditUseCase
import dev.app.leaf.domain.highlighting.highlightedTextOf
import dev.app.leaf.domain.editor.IExternalEditors
import dev.app.leaf.domain.editor.EditorChoice
import dev.app.leaf.domain.discards.DiscardNotice
import dev.app.leaf.domain.discards.DiscardNotices
import dev.app.leaf.domain.discards.DiscardRecord
import dev.app.leaf.domain.discards.DiscardRestorePlan
import dev.app.leaf.domain.usecases.PlanDiscardRestoreUseCase
import dev.app.leaf.domain.usecases.RestoreDiscardUseCase
import androidx.compose.foundation.ScrollState
import dev.app.leaf.TabViewModel
import dev.app.leaf.app.generated.resources.Res
import dev.app.leaf.app.generated.resources.merge_automatic_stash_description
import dev.app.leaf.app.generated.resources.pull_with_merge_automatic_stash_description
import dev.app.leaf.app.generated.resources.pull_with_merge_from_specific_branch_automatic_stash_description
import dev.app.leaf.collectLatestInViewModel
import dev.app.leaf.common.flows.combine
import dev.app.leaf.common.flows.invert
import dev.app.leaf.domain.compare.CompareSide
import dev.app.leaf.domain.compare.compareSideOf
import dev.app.leaf.domain.diff.rowKeptAcross
import dev.app.leaf.common.printError
import dev.app.leaf.common.printLog
import dev.app.leaf.domain.AppStateManager
import dev.app.leaf.domain.TabCoroutineScope
import dev.app.leaf.domain.branches.BranchClick
import dev.app.leaf.domain.branches.BranchSelection
import dev.app.leaf.domain.conflicts.ConflictsToOpen
import dev.app.leaf.domain.conflicts.conflictsToOpen
import dev.app.leaf.domain.errors.BranchOperation
import dev.app.leaf.domain.errors.Either
import dev.app.leaf.domain.errors.UnsupportedIndexError
import dev.app.leaf.domain.errors.okOrNull
import dev.app.leaf.domain.extensions.lowercaseContains
import dev.app.leaf.domain.extensions.openFileInFolder
import dev.app.leaf.domain.extensions.toMutableSetAndAdd
import dev.app.leaf.domain.extensions.toMutableSetAndRemove
import dev.app.leaf.domain.log.LogBranchFilter
import dev.app.leaf.domain.log.chips
import dev.app.leaf.domain.log.LogMove
import dev.app.leaf.domain.log.MAX_SEARCH_DEPTH
import dev.app.leaf.domain.log.SearchStep
import dev.app.leaf.domain.log.logRefs
import dev.app.leaf.domain.log.movedLogSelection
import dev.app.leaf.domain.index.UnsupportedIndex
import dev.app.leaf.domain.index.conversionSteps
import dev.app.leaf.domain.lfs.GIT_LFS_URL
import dev.app.leaf.domain.lfs.GitLfsNotice
import dev.app.leaf.domain.cherrypick.BranchCherryPickItem
import dev.app.leaf.domain.cherrypick.BranchesAhead
import dev.app.leaf.domain.models.emptyIdentity
import dev.app.leaf.domain.models.*
import dev.app.leaf.domain.rewrite.BranchLine
import dev.app.leaf.domain.rewrite.BranchLines
import dev.app.leaf.domain.rewrite.BranchRewrite
import dev.app.leaf.domain.rewrite.BranchRewriteResult
import dev.app.leaf.domain.rewrite.PlanCheck
import dev.app.leaf.domain.rewrite.PlanPlace
import dev.app.leaf.domain.rewrite.PlanRebaseOutcome
import dev.app.leaf.domain.rewrite.PlanRecord
import dev.app.leaf.domain.rewrite.PlanStop
import dev.app.leaf.domain.rewrite.RebasePlan
import dev.app.leaf.domain.rewrite.RewriteKind
import dev.app.leaf.domain.rewrite.UnknownStopReason
import dev.app.leaf.domain.extensions.filePath
import dev.app.leaf.domain.rewrite.LineRange
import dev.app.leaf.domain.rewrite.OntoBase
import dev.app.leaf.domain.rewrite.OntoBaseCheck
import dev.app.leaf.domain.rewrite.RewriteRequest
import dev.app.leaf.domain.models.ui.SelectedItem
import dev.app.leaf.domain.refresh.WatchRegistrations
import dev.app.leaf.domain.refresh.WatchUsage
import dev.app.leaf.domain.refresh.WorktreesVisibility
import dev.app.leaf.domain.remote.StoppedWaitingCheck
import dev.app.leaf.domain.remote.StoppedWaitingState
import dev.app.leaf.domain.repositories.*
import dev.app.leaf.domain.services.AppSettingsService
import dev.app.leaf.domain.sorting.FilesViewState
import dev.app.leaf.domain.sorting.RefFolderExpansion
import dev.app.leaf.domain.sorting.RefPanelSettings
import dev.app.leaf.domain.sorting.RefSection
import dev.app.leaf.domain.sorting.RefSortState
import dev.app.leaf.domain.highlighting.HighlightedText
import dev.app.leaf.domain.highlighting.HighlightedVersions
import dev.app.leaf.domain.usecases.*
import dev.app.leaf.domain.worktrees.OpenTab
import dev.app.leaf.domain.worktrees.recentRepositoriesOtherThan
import dev.app.leaf.ui.components.TabInformation
import dev.app.leaf.domain.worktrees.tabsOfWorktrees
import dev.app.leaf.domain.worktrees.unlockWorktreeSteps
import dev.app.leaf.domain.models.WorktreeList
import dev.app.leaf.domain.worktrees.withIdle
import dev.app.leaf.domain.worktrees.withOrigins
import dev.app.leaf.domain.worktrees.worktreePickerRows
import dev.app.leaf.extensions.stateIn
import dev.app.leaf.system.OpenFilePickerUseCase
import dev.app.leaf.system.OpenUrlInBrowserUseCase
import dev.app.leaf.system.PickerType
import dev.app.leaf.terminal.OpenRepositoryInTerminalGitAction
import dev.app.leaf.ui.AppViewModel
import dev.app.leaf.ui.BranchWorktreesState
import dev.app.leaf.ui.BranchesPaneConfig
import dev.app.leaf.ui.CenterSplitConfig
import dev.app.leaf.ui.ChangesPaneConfig
import dev.app.leaf.ui.ChangesPaneNeeds
import dev.app.leaf.ui.ChangesPaneState
import dev.app.leaf.ui.changesPaneNeed
import dev.app.leaf.ui.isAmendingUncommittedChanges
import dev.app.leaf.ui.IVerticalSplitPaneConfig
import dev.app.leaf.ui.VerticalSplitPaneConfig
import dev.app.leaf.ui.WorktreePickerState
import dev.app.leaf.ui.dialogs.FastForwardOffer
import dev.app.leaf.ui.status.StatusAction
import dev.app.leaf.ui.status.isAmendedFileDiffStale
import dev.app.leaf.ui.status.operationInProgress
import dev.app.leaf.ui.UiDataState
import dev.app.leaf.ui.toUiDataState
import dev.app.leaf.updates.AppUpdater
import dev.app.leaf.updates.InstallOutcome
import dev.app.leaf.updates.UpdateButton
import dev.app.leaf.updates.updateButtonOf
import dev.app.leaf.updates.UpdatesRepository
import dev.app.leaf.viewmodels.ConflictResolverViewModel
import dev.app.leaf.viewmodels.DiffHighlightsLoader
import dev.app.leaf.viewmodels.HistoryViewModel
import dev.app.leaf.viewmodels.RepositoryTabViewModel
import dev.app.leaf.viewmodels.newLazyListState
import dev.app.leaf.viewmodels.sidepanel.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.eclipse.jgit.blame.BlameResult
import org.eclipse.jgit.diff.DiffEntry
import org.eclipse.jgit.lib.Constants
import org.jetbrains.compose.resources.getString
import java.io.File
import javax.inject.Inject
import javax.inject.Provider


private const val MIN_TIME_IN_MS_TO_SHOW_LOAD = 500L


private const val MIN_TIME_AFTER_GIT_OPERATION = 2000L
private const val INCREMENTAL_COMMITS_LOAD = 500

private const val TAG = "TabViewModel"

/** How long a rewrite's new commit is waited for in the log, to select it (fork-only). */
private const val REWRITE_SELECT_TIMEOUT = 10_000L

/**
 * Contains all the information related to a tab and its subcomponents (smaller composables like the log, branches,
 * commit changes, etc.). It holds a reference to every view model because this class lives as long as the tab is open (survives
 * across full app recompositions), therefore, tab's content can be recreated with these view models.
 */
class RepositoryOpenViewModel @Inject constructor(
    private val getWorktreeUseCase: GetWorktreeUseCase,
    private val historyViewModelProvider: Provider<HistoryViewModel>,
    private val conflictResolverViewModelProvider: Provider<ConflictResolverViewModel>,
    private val getMergeToolUseCase: GetMergeToolUseCase,
    val appStateManager: AppStateManager,
    private val openFilePickerUseCase: OpenFilePickerUseCase,
    private val openUrlInBrowserUseCase: OpenUrlInBrowserUseCase,
    private val appViewModel: AppViewModel,
    private val tabScope: TabCoroutineScope,
    private val verticalSplitPaneConfig: VerticalSplitPaneConfig,
    private val centerSplitConfig: CenterSplitConfig,
    private val branchesPaneConfig: BranchesPaneConfig,
    private val changesPaneConfig: ChangesPaneConfig,
    private val changesPaneNeeds: ChangesPaneNeeds,
    private val refreshDataUseCase: RefreshDataUseCase,
    private val increaseLogCountUseCase: IncreaseLogCountUseCase,
    private val loadLogUntilCommitUseCase: LoadLogUntilCommitUseCase,
    private val searchLogUseCase: SearchLogUseCase,
    private val setLogBranchFilterUseCase: SetLogBranchFilterUseCase,
    private val blameFileUseCase: BlameFileUseCase,
    private val resolveCommitUseCase: ResolveCommitUseCase,
    updatesRepository: UpdatesRepository,
    private val appUpdater: AppUpdater,
    watchRegistrations: WatchRegistrations,
    private val fetchRemotesUseCase: FetchRemotesUseCase,
    private val deleteRemoteInfoUseCase: DeleteRemoteInfoUseCase,
    private val checkoutCommitUseCase: CheckoutCommitUseCase,
    private val rebaseBranchUseCase: RebaseBranchUseCase,
    private val deleteRemoteBranchUseCase: DeleteRemoteBranchUseCase,
    private val deleteSubmoduleUseCase: DeleteSubmoduleUseCase,
    private val mergeBranchUseCase: MergeBranchUseCase,
    private val checkoutBranchUseCase: CheckoutBranchUseCase,
    private val switchWorktreeUseCase: SwitchWorktreeUseCase,
    private val getRemoteBranchCheckoutUseCase: GetRemoteBranchCheckoutUseCase,
    private val checkoutRemoteBranchUseCase: CheckoutRemoteBranchUseCase,
    private val updateSubmoduleUseCase: UpdateSubmoduleUseCase,
    private val syncSubmoduleUseCase: SyncSubmoduleUseCase,
    private val pushBranchUseCase: PushBranchUseCase,
    private val pullBranchUseCase: PullBranchUseCase,
    private val initializeSubmoduleUseCase: InitializeSubmoduleUseCase,
    private val applyStashUseCase: ApplyStashUseCase,
    private val popStashUseCase: PopStashUseCase,
    private val deleteStashUseCase: DeleteStashUseCase,
    private val cherryPickCommitUseCase: CherryPickCommitUseCase,
    private val revertCommitUseCase: RevertCommitUseCase,
    private val appSettings: AppSettingsService,
    private val addSelectedDiffUseCase: AddSelectedDiffUseCase,
    private val getSummaryFromStatusUseCase: GetSummaryFromStatusUseCase,
    private val stageHunkUseCase: StageHunkUseCase,
    private val unstageHunkUseCase: UnstageHunkUseCase,
    private val stageHunkLineUseCase: StageHunkLineUseCase,
    private val unstageHunkLineUseCase: UnstageHunkLineUseCase,
    private val resetHunkUseCase: ResetHunkUseCase,
    private val discardHunkLineUseCase: DiscardHunkLineUseCase,
    private val statusStageUseCase: StatusStageUseCase,
    private val statusUnstageUseCase: StatusUnstageUseCase,
    private val openFileInExternalAppUseCase: OpenFileInExternalAppUseCase,
    private val getDiffUseCase: GetDiffUseCase,
    private val repositoryStateRepository: RepositoryStateRepository,
    private val settings: AppSettingsService,
    private val repositoryDataRepository: RepositoryDataRepository,
    private val statusViewModelExtenderFactory: StatusViewModelExtender.Factory,
    private val commitChangesViewModelExtenderFactory: CommitChangesViewModelExtender.Factory,
    private val getCommitFromHashUseCase: GetCommitFromHashUseCase,
    private val fetchAllUseCase: FetchAllBranchUseCase,
    private val stashChangesUseCase: StashChangesUseCase,
    private val openRepositoryInTerminalGitAction: OpenRepositoryInTerminalGitAction,
    private val loadRefFolderExpansionUseCase: LoadRefFolderExpansionUseCase,
    private val saveRefFolderExpansionUseCase: SaveRefFolderExpansionUseCase,
    private val pollWorktreesUseCase: PollWorktreesUseCase,
    private val setWorktreeBaseBranchUseCase: SetWorktreeBaseBranchUseCase,
    private val runWorktreeStepsUseCase: RunWorktreeStepsUseCase,
    private val followRemovedWorktreeUseCase: FollowRemovedWorktreeUseCase,
    private val comparisonViewModelExtenderFactory: ComparisonViewModelExtender.Factory,
    private val rewriteBranchUseCase: RewriteBranchUseCase,
    private val undoBranchRewriteUseCase: UndoBranchRewriteUseCase,
    private val getOntoBaseCheckUseCase: GetOntoBaseCheckUseCase,
    private val checkRebasePlanUseCase: CheckRebasePlanUseCase,
    private val runRebasePlanUseCase: RunRebasePlanUseCase,
    private val startRebasePlanUseCase: StartRebasePlanUseCase,
    private val getPlanRecordUseCase: GetPlanRecordUseCase,
    private val backToRebasePlanUseCase: BackToRebasePlanUseCase,
    private val getPlanPlaceUseCase: GetPlanPlaceUseCase,
    private val getCommitDiffEntriesUseCase: GetCommitDiffEntriesUseCase,
    private val stoppedWaitingCheck: StoppedWaitingCheck,
    // Fork-only: the diff's and blame's syntax colours
    private val highlightTextUseCase: HighlightTextUseCase,
    // Fork-only: the strip that says git outside Leaf lacks git-lfs
    private val setUpGitLfsUseCase: SetUpGitLfsUseCase,
    private val dismissGitLfsNoticeUseCase: DismissGitLfsNoticeUseCase,
    // Fork-only: Undo of a discard (upstream issue 39)
    private val discardNotices: DiscardNotices,
    private val planDiscardRestoreUseCase: PlanDiscardRestoreUseCase,
    private val restoreDiscardUseCase: RestoreDiscardUseCase,
    // Fork-only: opening files in an editor, and showing them in the file manager
    private val openInEditorUseCase: OpenInEditorUseCase,
    private val showInFileManagerUseCase: ShowInFileManagerUseCase,
    externalEditors: IExternalEditors,
    // Fork-only: a hunk edited in place (docs/fork/inline-editing.md)
    private val editHunkUseCase: EditHunkUseCase,
    // Fork-only: the whole file's editor (docs/fork/inline-editing.md, B2)
    private val readFileForEditUseCase: ReadFileForEditUseCase,
    private val saveFileEditUseCase: SaveFileEditUseCase,
) : IVerticalSplitPaneConfig by verticalSplitPaneConfig,
    TabViewModel() {
    val completedTasks = repositoryStateRepository.completedTasks

    val isPullWithRebaseDefault = settings.pullWithRebase

    /** Fork-only: the recent repositories that the switcher lists, without the tab's own. */
    val recentRepositoriesElsewhere: StateFlow<List<String>> = combine(
        appStateManager.latestOpenedRepositoriesPaths,
        repositoryDataRepository.repositorySelectionState,
    ) { recent, selection ->
        when (selection) {
            is RepositorySelectionState.Open -> recentRepositoriesOtherThan(recent, selection.path)
            else -> recent
        }
    }
        .flowOn(Dispatchers.IO)
        .stateIn(emptyList())

    val repositoryState: StateFlow<RepositoryState> =
        repositoryDataRepository.repositoryState.toUiDataState()
            .map { it.data ?: RepositoryState.SAFE } // TODO: Instead of using safe as default, it should show some kind of feedback while data is null
            .stateIn(RepositoryState.SAFE)

    val rebaseInteractiveState = repositoryDataRepository
        .rebaseInteractiveState
        .map {
            if (it is DataState.Loaded) {
                it.data
            } else {
                RebaseInteractiveState.None
            }
        }
        .stateIn(RebaseInteractiveState.None)

    val filter: StateFlow<String>
        field = MutableStateFlow("")

    val selectedItem: StateFlow<SelectedItem>
        field = MutableStateFlow<SelectedItem>(SelectedItem.UncommittedChanges)

    val isExpandedBranches: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(true)

    val isExpandedRemotes: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(false)

    val isExpandedStashes: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(true)

    val isExpandedTags: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(false)

    val isExpandedSubmodules: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(true)

    val isExpandedWorktrees: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(true)

    val freeSearchFocusFlow: SharedFlow<Unit>
        field = MutableSharedFlow<Unit>()

    /** Ctrl+F (⌘F): the log's search field takes the focus (fork-only). */
    val logSearchFocusRequests: SharedFlow<Unit>
        field = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Remote branches being checked out whose local branch can be fast-forwarded first, if the user wants to. */
    val fastForwardOffers: SharedFlow<FastForwardOffer>
        field = MutableSharedFlow<FastForwardOffer>()

    val diffSelected: StateFlow<DiffSelected?>
        field = MutableStateFlow<DiffSelected?>(null)

    /** The files that the amend group listed last, which a diff may have been opened from (fork-only, upstream issue 260). */
    private var amendedEntries: List<DiffEntry> = emptyList()

    private val closeableViews = ArrayDeque<CloseableView>()
    private val closeableViewsMutex = Mutex()

    private val _closeView = MutableSharedFlow<CloseableView>()
    val closeViewFlow = _closeView.asSharedFlow()

    fun addCloseableView(view: CloseableView) {
        viewModelScope.launch {
            closeableViewsMutex.withLock {
                closeableViews.remove(view) // Remove any previous elements if present
                closeableViews.add(view)
            }
        }
    }

    fun removeCloseableView(view: CloseableView) {
        viewModelScope.launch {
            closeableViewsMutex.withLock {
                closeableViews.remove(view)
            }
        }
    }

    fun closeLastView() {
        viewModelScope.launch {
            closeableViewsMutex.withLock {
                val last = closeableViews.removeLastOrNull()

                if (last != null) {
                    _closeView.emit(last)
                }
            }
        }
    }

    private val branches = repositoryDataRepository.localBranches.toUiDataState()
    private val currentBranch = repositoryDataRepository
        .currentBranch
        .toUiDataState()

    private val remotes = repositoryDataRepository.remotes.toUiDataState()

    private val logBranchesByCommitHash =
        combine(branches, remotes, currentBranch) { branches, remotes, currentBranch ->
            val branches = branches.data.orEmpty()
            val remotes = remotes.data.orEmpty()
            val currentBranch = currentBranch.data

            (branches + remotes.flatMap { it.branchesList })
                .filter { branch ->
                    currentBranch?.name == "HEAD" || branch.simpleName != "HEAD"
                }
                .groupBy { branch -> branch.hash }
        }
            .distinctUntilChanged()

    private val tagsByCommitHash = repositoryDataRepository.tags.map {
        if (it is DataState.Loaded) {
            it.data.groupBy { tag -> tag.commitHash }
        } else {
            emptyMap()
        }
    }

    private val stashesHashes = repositoryDataRepository
        .stashes
        .toUiDataState()
        .map {
            it
                .data
                .orEmpty()
                .map { commit ->
                    commit.hash
                }
                .toHashSet()
        }

    val refPanelSettings: StateFlow<RefPanelSettings> = appSettings.refPanelSettings
        .stateIn(RefPanelSettings())

    private val refPanelSettingsMutex = Mutex()

    /** Shared by every tab, like the side panel's sort settings. */
    val logColumns: StateFlow<LogColumnsSettings> = appSettings.logColumns
        .stateIn(LogColumnsSettings())

    private val logColumnsMutex = Mutex()

    private val refFolderExpansion = MutableStateFlow(RefFolderExpansion())
    private val refFolderExpansionSaveMutex = Mutex()

    /** Folders closed during the current search. Cleared when a search starts or ends. */
    private val searchCollapsedFolders = MutableStateFlow<Set<String>>(emptySet())

    private val refRowsContext = combine(
        refPanelSettings,
        repositoryDataRepository.refDates.toUiDataState(),
        refFolderExpansion,
        searchCollapsedFolders,
    ) { settings, refDates, expansion, searchCollapsed ->
        RefRowsContext(settings, refDates.data ?: RefDates(), expansion, searchCollapsed)
    }
        .distinctUntilChanged()

    val branchesState =
        combineBranchesState(branches, currentBranch, isExpandedBranches, filter, refRowsContext)
            .stateIn(BranchesState(isLoading = true, emptyList(), isExpandedBranches.value, null))

    // Fork-only: the branches selected in the side panel for deleting several at once, local ones or one remote's
    // (upstream issue 116)
    private val branchSelectionController = BranchSelectionController(
        scope = viewModelScope,
        localBranches = branches.map { it.data.orEmpty() }.stateIn(emptyList()),
        remoteBranches = remotes.map { remotes -> remotes.data.orEmpty().flatMap { it.branchesList } }.stateIn(emptyList()),
        loggedBranch = { (selectedItem.value as? SelectedItem.BranchItem)?.branch?.name },
        addCloseableView = ::addCloseableView,
        removeCloseableView = ::removeCloseableView,
    )

    val branchSelection: StateFlow<BranchSelection> = branchSelectionController.selection

    /**
     * A click on the branch [branch], local or a remote's. A plain one selects its commit in the log, as it always did;
     * one with a modifier changes the selection for "Delete N branches" instead. [shown] are the branches of its group
     * that the list shows: the local ones, or its remote's.
     */
    fun onBranchClicked(branch: Branch, click: BranchClick, shown: () -> List<String>) {
        if (branchSelectionController.onClick(branch.name, click, shown)) {
            selectBranch(branch)
        }
    }

    /** "Select its branches" on a folder of the local branches, or of a remote's. */
    fun selectBranches(names: List<String>) = branchSelectionController.add(names)

    fun clearBranchSelection() = branchSelectionController.clear()

    fun selectedBranchesDeletionRequest() = branchSelectionController.deletionRequest()

    fun mergedBranchesDeletionRequest() = branchSelectionController.mergedDeletionRequest()

    fun mergedRemoteBranchesDeletionRequest(remote: String) = branchSelectionController.mergedDeletionRequest(remote)

    private val remotesContracted = MutableStateFlow<Set<Remote>>(emptySet())
    val remoteState: StateFlow<RemotesState> =
        combineRemotesState(
            remotes,
            isExpandedRemotes,
            filter,
            currentBranch,
            remotesContracted,
            refRowsContext,
        ).stateIn(RemotesState())

    val stashesState: StateFlow<StashesState> =
        combine(
            repositoryDataRepository.stashes.toUiDataState(),
            isExpandedStashes,
            filter
        ) { stashes, isExpanded, filter ->
            StashesState(
                stashes = stashes.data.orEmpty().filter { it.message.lowercaseContains(filter) },
                isExpanded,
            )
        }.stateIn(StashesState(emptyList(), isExpandedStashes.value))

    val tagsState: StateFlow<TagsState> =
        combine(
            repositoryDataRepository.tags.toUiDataState(),
            isExpandedTags,
            filter,
            refRowsContext,
        ) { tags, isExpanded, filter, rowsContext ->
            val tagsFiltered = tags.data.orEmpty().filter { tag -> tag.simpleName.lowercaseContains(filter) }

            TagsState(
                tagsFiltered,
                isExpanded,
                rows = tagRows(tagsFiltered, rowsContext, isSearching = filter.isNotBlank(), System.currentTimeMillis()),
                sortState = rowsContext.settings.sortOf(RefSection.Tags),
            )
        }.stateIn(TagsState(emptyList(), isExpandedTags.value))


    val submodulesState: StateFlow<SubmodulesState> =
        combine(
            repositoryDataRepository.submodules.toUiDataState(),
            isExpandedSubmodules,
            filter
        ) { submodules, isExpanded, filter ->
            SubmodulesState(
                isLoading = submodules.isLoading,
                submodules = submodules.data.orEmpty().filter { it.key.lowercaseContains(filter) }.toList(),
                isExpanded = isExpanded
            )
        }.stateIn(SubmodulesState(isLoading = true, emptyList(), isExpandedSubmodules.value))

    /**
     * The worktrees, each with who made it and whether it's idle (fork-only): the user's label rules and idle days apply
     * as soon as they change.
     */
    private val worktrees: StateFlow<UiDataState<WorktreeList>> = combine(
        repositoryDataRepository.worktrees.toUiDataState(),
        settings.worktreeLabels,
        settings.worktreesUntouchedDays,
    ) { worktrees, rules, untouchedDays ->
        val list = worktrees.data?.withOrigins(rules)?.withIdle(untouchedDays, System.currentTimeMillis())

        UiDataState(worktrees.isLoading, list, worktrees.error)
    }
        // Real paths read the file system
        .flowOn(Dispatchers.IO)
        .stateIn(UiDataState(isLoading = true, data = null, error = null))

    val worktreesState: StateFlow<WorktreesState> =
        combineWorktreesState(worktrees, isExpandedWorktrees, filter, branches).stateIn(WorktreesState())

    /** The tabs that show each worktree, by its folder (fork-only), for the "Go to tab" items in its menu. */
    val worktreeTabs: StateFlow<Map<String, List<OpenTab<TabInformation<RepositoryTabViewModel>>>>> = combine(
        worktrees.map { state -> state.data?.worktrees?.map { it.worktree.path }.orEmpty() }.distinctUntilChanged(),
        appViewModel.openTabs.distinctUntilChanged(),
    ) { paths, tabs -> tabsOfWorktrees(paths, tabs) }
        .flowOn(Dispatchers.IO)
        .stateIn(emptyMap())

    /** Whether the side panel shows the worktree list, which refreshes on an interval meanwhile. */
    private val worktreesVisibility = MutableStateFlow(WorktreesVisibility.Hidden)

    init {
        viewModelScope.launch { pollWorktreesUseCase(worktreesVisibility) }
        viewModelScope.launch { followRemovedWorktreeUseCase() }

        // Fork-only: the staged result of a merge into the base, its message and any conflicts, and the conflicts of a
        // rebase onto the base wait in the uncommitted changes, which a selected commit would hide
        viewModelScope.launch {
            worktreeResultsToShow(repositoryStateRepository.completedTasks).collect { selectUncommittedChanges() }
        }
    }

    /** The worktrees that use each local branch, for the branch list and the log. */
    /** Fork-only: how many commits each branch has that HEAD lacks, for the branch menus' cherry-pick item. */
    val branchesAhead: StateFlow<BranchesAhead> = repositoryDataRepository.branchesAhead
        .map { it.dataOrNull() ?: BranchesAhead() }
        .distinctUntilChanged()
        .stateIn(BranchesAhead())

    /** Fork-only: every local branch's own commits, for the menus that squash and reword them (A3). */
    val branchLines: StateFlow<BranchLines> = repositoryDataRepository.branchLines
        .map { it.dataOrNull() ?: BranchLines() }
        .distinctUntilChanged()
        .stateIn(BranchLines())

    /**
     * What a worktree is in the middle of with the local branch [branch], which stops rewriting it (fork-only): one that
     * rebases it or bisects from it, or the tab's own while it has the branch checked out in a merge, a rebase, a
     * cherry-pick or a revert. As the menus last read it; the rewrite checks again.
     */
    fun rewriteBusyWith(branch: String): BranchOperation? {
        val users = branchWorktrees.value.usersByBranch[branch]?.users.orEmpty()

        users.firstOrNull { it.use == WorktreeBranchUse.Rebasing }?.let { return BranchOperation.REBASE }
        users.firstOrNull { it.use == WorktreeBranchUse.Bisecting }?.let { return BranchOperation.BISECT }

        if (logState.value.currentBranch?.name != branch) return null

        val state = repositoryState.value

        return when {
            state.isMerging -> BranchOperation.MERGE
            state.isRebasing -> BranchOperation.REBASE
            state.isCherryPicking -> BranchOperation.CHERRY_PICK
            state.isReverting -> BranchOperation.REVERT
            state == RepositoryState.APPLY -> BranchOperation.APPLY_PATCHES
            state == RepositoryState.BISECTING -> BranchOperation.BISECT
            else -> null
        }
    }

    /** Fork-only: what the strip under the toolbar says after a rewrite, until it's closed or the next one. */
    val rewriteNotice: StateFlow<RewriteNotice?>
        field = MutableStateFlow<RewriteNotice?>(null)

    /** The dialog's rewrite of [request]'s commits with [message], on [onto] when its box is checked. */
    fun rewriteBranch(request: RewriteRequest, message: String, onto: OntoBase? = null) =
        startRewrite(request.rewrite(message, onto), request.range)

    /** What putting [line]'s branch on the latest base would do, for its dialog; null when there's nothing to offer. */
    suspend fun checkOntoBase(line: BranchLine): OntoBaseCheck? = (getOntoBaseCheckUseCase(line) as? Either.Ok)?.value

    /** "Fixup into parent", which runs at once: it keeps the parent's message. */
    fun fixupIntoParent(range: LineRange) = startRewrite(range.fixup(), range)

    private fun startRewrite(rewrite: BranchRewrite, range: LineRange) = viewModelScope.launch {
        rewriteNotice.value = null

        // A failure is the task's, which shows it
        val result = (rewriteBranchUseCase(rewrite).await() as? Either.Ok)?.value ?: return@launch

        rewriteNotice.value = RewriteNotice.of(result, range, logState.value.currentBranch?.name)
        selectOnceLogged(result.rewritten.firstOrNull()?.second ?: result.newTip)
    }

    /** The strip's Undo: the branch goes back to where the rewrite found it. */
    fun undoRewrite() = viewModelScope.launch {
        val notice = rewriteNotice.value?.takeIf { !it.isUndone } ?: return@launch

        if (undoBranchRewriteUseCase(notice.result).await() is Either.Ok) {
            rewriteNotice.value = notice.copy(isUndone = true)
            selectOnceLogged(notice.result.oldTip)
        }
    }

    fun dismissRewriteNotice() {
        rewriteNotice.value = null
    }

    /** Fork-only: the tab's latest discard, which the strip under the toolbar shows with Undo, until it's closed. */
    val discardNotice: StateFlow<DiscardNotice?> = discardNotices.latest

    /** How Undo would bring back each file of [record], or null when it can't tell, as when the record is gone. */
    suspend fun planDiscardRestore(record: DiscardRecord): DiscardRestorePlan? =
        planDiscardRestoreUseCase(record).okOrNull()

    /** Undo of [record]: a task, whose error dialog says which files changed since when none can come back. */
    fun restoreDiscard(record: DiscardRecord) {
        restoreDiscardUseCase(record)
    }

    fun dismissDiscardNotice() {
        discardNotices.dismiss()
    }

    /** Selects [hash] in the log once the refresh after a rewrite has it, as the commit to look at. */
    private suspend fun selectOnceLogged(hash: String) {
        val log = withTimeoutOrNull(REWRITE_SELECT_TIMEOUT) { logState.first { it.commitList[hash] != null } } ?: return
        val commit = log.commitList[hash]?.commit ?: return

        logSelectionController.clear()
        applyCommitSelection(commit, isStash = false, scrollToItem = true)
    }

    // Fork-only: the commit editor, a plan-first interactive rebase (docs/fork/commit-editor.md, B5)
    private val commitEditor = CommitEditorController(
        scope = viewModelScope,
        branchLines = branchLines,
        worktrees = worktrees.map { it.data }.stateIn(null),
        check = { plan ->
            (checkRebasePlanUseCase(plan) as? Either.Ok)?.value
                ?: PlanCheck(emptyList(), PlanStop.Unknown(UnknownStopReason.FAILED))
        },
        placeOf = { list, branch -> list?.let { getPlanPlaceUseCase(it, branch) } ?: PlanPlace() },
        ontoOf = ::checkOntoBase,
        filesOf = ::filesOfCommit,
        run = runRebasePlanUseCase::invoke,
        start = startRebasePlanUseCase::invoke,
        onRewritten = { result, plan, after ->
            rewriteNotice.value = RewriteNotice.ofPlan(result, plan, after, logState.value.currentBranch?.name)
            viewModelScope.launch { selectOnceLogged(result.newTip) }
        },
        onStarted = { plan -> startedPlan = plan },
        addCloseableView = ::addCloseableView,
        removeCloseableView = ::removeCloseableView,
    )

    val commitEditorState: StateFlow<CommitEditorState?> = commitEditor.state

    /** The files that [commit] changes, for the editor's panel and the Drop dialog; null when they couldn't be read. */
    suspend fun filesOfCommit(commit: Commit): List<PlanFile>? =
        (getCommitDiffEntriesUseCase(commit) as? Either.Ok)?.value?.map { PlanFile(it.filePath, it.changeType) }

    /** Opens the commit editor with [plan], or with the plan kept for its branch (decision 6). */
    fun openCommitEditor(plan: RebasePlan) {
        rewriteNotice.value = null
        commitEditor.open(plan)
    }

    fun onCommitEditorAction(action: CommitEditorAction) {
        when (action) {
            is CommitEditorAction.Select -> commitEditor.select(action.hash)
            is CommitEditorAction.SelectNext -> commitEditor.selectNext(action.newer)
            is CommitEditorAction.SetAction -> commitEditor.setAction(action.hash, action.action)
            is CommitEditorAction.MoveSelected -> commitEditor.moveSelected(action.newer)
            is CommitEditorAction.MoveShown -> commitEditor.moveShown(action.from, action.to)
            is CommitEditorAction.SetMessage -> commitEditor.setMessage(action.text)
            CommitEditorAction.ResetMessage -> commitEditor.resetMessage()
            is CommitEditorAction.SetMessageStart -> commitEditor.setMessageStart(action.start)
            is CommitEditorAction.SetOnto -> commitEditor.setOnto(action.ontoLatest)
            is CommitEditorAction.SetAutostash -> commitEditor.setAutostash(action.autostash)
            CommitEditorAction.PlaceFixups -> commitEditor.placeFixups()
            CommitEditorAction.Reset -> commitEditor.reset()
            CommitEditorAction.Cancel -> commitEditor.cancel()
            CommitEditorAction.Start -> commitEditor.start()
        }
    }

    /**
     * What "Drop commit…" does with [plan] (decision 4a): the same check as the editor's, and where it would replay if
     * it stops, for its dialog.
     */
    suspend fun checkDrop(plan: RebasePlan): Pair<PlanCheck, PlanPlace> {
        val check = (checkRebasePlanUseCase(plan) as? Either.Ok)?.value
            ?: PlanCheck(emptyList(), PlanStop.Unknown(UnknownStopReason.FAILED))
        val place = worktrees.value.data?.let { getPlanPlaceUseCase(it, plan.line.branch) } ?: PlanPlace()

        return check to place
    }

    /** The Drop dialog's Drop: rewrites the commits after it, or starts the rebase when it stops. */
    fun dropCommit(plan: RebasePlan, check: PlanCheck, autostash: Boolean) = viewModelScope.launch {
        rewriteNotice.value = null

        val after = plan.groups.size - check.groups.count { it.isLeftOut }

        if (!check.stops) {
            val result = (runRebasePlanUseCase(plan).await() as? Either.Ok)?.value ?: return@launch

            rewriteNotice.value = RewriteNotice.ofPlan(result, plan, after, logState.value.currentBranch?.name)
            selectOnceLogged(result.newTip)
        } else {
            when (val outcome = (startRebasePlanUseCase(plan, autostash).await() as? Either.Ok)?.value) {
                is PlanRebaseOutcome.Done -> {
                    rewriteNotice.value = RewriteNotice.ofPlan(outcome.result, plan, after, logState.value.currentBranch?.name)
                    selectOnceLogged(outcome.result.newTip)
                }

                is PlanRebaseOutcome.Stopped -> startedPlan = plan
                null -> Unit
            }
        }
    }

    /** The plan of the last rebase that the editor started and that stopped, for the strip when it ends. */
    @Volatile
    private var startedPlan: RebasePlan? = null

    /** The commit editor's plan that waits at a stop in the tab's worktree (B4), for "Back to the plan". */
    val planRecord: StateFlow<PlanRecord?>
        field = MutableStateFlow<PlanRecord?>(null)

    /** The git dir that [planRecord] was read in: its rebase ending there gives the strip. */
    @Volatile
    private var planRecordGitDir: String? = null

    init {
        // The commit editor's plan that waits at a stop, and the strip once its rebase ends. After the properties it
        // reads, which a coroutine started earlier could find not yet set
        viewModelScope.launch {
            repositoryState.map { it.isRebasing }.distinctUntilChanged().collectLatest { isRebasing ->
                val record = planRecord.value
                val gitDir = planRecordGitDir

                if (isRebasing) {
                    planRecordGitDir = repositoryDataRepository.repositoryPath
                    planRecord.value = (getPlanRecordUseCase() as? Either.Ok)?.value
                } else {
                    planRecord.value = null
                    planRecordGitDir = null

                    if (record != null && gitDir != null) noticeIfPlanEnded(record, gitDir)
                }
            }
        }
    }

    /**
     * "Back to the plan": aborts the rebase, which puts the branch back where the plan found it, and opens the editor
     * with the plan once the tab reads the branch there again.
     */
    fun backToPlan() = viewModelScope.launch {
        val record = planRecord.value ?: return@launch

        if (backToRebasePlanUseCase().await() !is Either.Ok) return@launch

        val lines = withTimeoutOrNull(REWRITE_SELECT_TIMEOUT) {
            branchLines.first { it.lines[record.branch]?.commits?.firstOrNull()?.hash == record.expectedTip }
        } ?: return@launch
        val plan = lines.lines[record.branch]?.let(record::planOn) ?: return@launch

        rewriteNotice.value = null
        commitEditor.open(plan, useKept = false)
    }

    /**
     * After a rebase of the editor's plan that stopped: when the tab's worktree stops rebasing, from Leaf or a terminal,
     * and the branch moved, the strip says what the plan did. An abort leaves the branch where it was, and says nothing.
     */
    private suspend fun noticeIfPlanEnded(record: PlanRecord, gitDir: String) {
        if (repositoryDataRepository.repositoryPath != gitDir) return

        val tip = withTimeoutOrNull(REWRITE_SELECT_TIMEOUT) {
            repositoryDataRepository.localBranches
                .mapNotNull { branches -> branches.dataOrNull()?.firstOrNull { it.name == record.branch }?.hash }
                .first { it != record.expectedTip }
        } ?: return
        val result = BranchRewriteResult(record.branch, RewriteKind.REBASE, record.expectedTip, tip, emptyList(), record.onto)
        val plan = startedPlan?.takeIf { it.line.branch == record.branch && it.expectedTip == record.expectedTip }

        startedPlan = null
        rewriteNotice.value = if (plan != null) {
            RewriteNotice.ofPlan(result, plan, RewriteNotice.ofRecord(result, record).after, logState.value.currentBranch?.name)
        } else {
            RewriteNotice.ofRecord(result, record)
        }
    }

    val branchWorktrees: StateFlow<BranchWorktreesState> = worktrees
        .map { worktrees ->
            val list = worktrees.data
            BranchWorktreesState(list?.usersByBranch().orEmpty(), list?.baseBranch, list?.baseChoice())
        }
        .distinctUntilChanged()
        .stateIn(BranchWorktreesState())

    /** The worktrees for the toolbar's picker, or null when the repository has only one (fork-only). */
    val worktreePickerState: StateFlow<WorktreePickerState?> = worktrees
        .map { worktrees ->
            val list = worktrees.data ?: return@map null

            worktreePickerRows(list, System.currentTimeMillis())?.let { WorktreePickerState(it, list.baseBranch) }
        }
        .stateIn(null)

    val hasUncommittedChanges = repositoryDataRepository
        .status
        .toUiDataState()
        .map { data ->
            val status = data.data ?: Status()

            status.staged.isNotEmpty() || status.unstaged.isNotEmpty()
        }
        .stateIn(false)

    private val log = repositoryDataRepository.log.toUiDataState()
    private val statusSummary = repositoryDataRepository
        .status
        .toUiDataState()
        .map {
            val status = it.data ?: Status()
            getSummaryFromStatusUseCase(status)
        }

    private val verticalListState = MutableStateFlow(newLazyListState())
    private val horizontalListState = MutableStateFlow(ScrollState(0))


    val logSearchFilterResults: StateFlow<LogSearch>
        field = MutableStateFlow<LogSearch>(LogSearch.NotSearching)

    // Fork-only: which branches the log shows (upstream issue 207)
    private val logBranchFilterController = LogBranchFilterController(
        scope = viewModelScope,
        logFilter = repositoryDataRepository.log.map { (it as? DataState.Loaded)?.data?.branchFilter }.filterNotNull(),
        apply = { filter ->
            setLogBranchFilterUseCase(filter)

            // The search's hits were of the log as it was
            if (logSearchFilterResults.value is LogSearch.SearchResults && savedSearchFilter.isNotBlank()) {
                logSearch.search(savedSearchFilter)
            }
        },
    )

    val logBranchFilter: StateFlow<LogBranchFilterState> = combine(
        logBranchFilterController.filter,
        branches,
        remotes,
        currentBranch,
    ) { filter, branches, remotes, currentBranch ->
        LogBranchFilterState.of(
            filter = filter,
            localBranches = branches.data.orEmpty(),
            remoteBranches = remotes.data.orEmpty().flatMap { it.branchesList },
            currentBranch = currentBranch.data,
        )
    }
        .stateIn(LogBranchFilterState())

    val logState: StateFlow<LogState> = combineLogState(
        log,
        hasUncommittedChanges,
        currentBranch,
        // Fork-only: a branch that the filter hides keeps no chip (upstream issue 207)
        branches = combine(
            logBranchesByCommitHash,
            logBranchFilterController.filter,
            currentBranch,
        ) { chips, filter, current ->
            filter.chips(chips, current.data)
        },
        tags = tagsByCommitHash,
        stashes = stashesHashes,
        statusSummary,
        logSearchFilterResults,
        verticalListState,
        horizontalListState,
    )
        .stateIn(LogState(true))


    // Fork-only: the log's search of the whole history, not only the commits that it has loaded (upstream issue 277)
    private val logSearch: LogSearchController = LogSearchController(
        scope = viewModelScope,
        results = logSearchFilterResults,
        loadedCommits = { logState.value.commitList },
        searchHistory = { term -> searchLogUseCase(term).okOrNull() },
        loadLogUntilCommit = { hash, depth ->
            loadLogUntilCommitUseCase(hash, maxCommits = MAX_SEARCH_DEPTH, expectedDepth = depth)
        },
        focus = { commit -> _focusCommit.emit(commit) },
    )


    /** Shows the branches of [filter] in the log, saved for every worktree of the repository. */
    fun setLogBranchFilter(filter: LogBranchFilter) = logBranchFilterController.set(filter)

    /** How Files changed, Staged and Unstaged sort and show files. They share one setting. */
    private val filesViewState = appSettings.filesChangedView.stateIn(FilesViewState())

    private val statusViewModelExtender = statusViewModelExtenderFactory.create(
        viewModelScope,
        filesViewState,
        diffSelected,
        rebaseInteractiveState,
        onOpenFileInFolder = ::openFileInFolder,
        onDiffSelected = {
            diffSelected.value = it
        },
        onRemoveEntriesFromSelection = { entries, entryType ->
            removeSelectedDiff(entries, entryType)
        },
        onViewStateChanged = ::setFilesChangedView,
        addCloseableView = ::addCloseableView,
        removeCloseableView = ::removeCloseableView,
    )
    private val commitChangesViewModelExtender = commitChangesViewModelExtenderFactory.create(
        viewModelScope,
        filesViewState,
        selectedItem,
        diffSelected,
        onDiffSelected = {
            diffSelected.value = it
            // Fork-only: a file opened from the commit's list is the one that the diff follows from commit to commit
            diffFollow.pin(it)
        },
        onViewStateChanged = ::setFilesChangedView,
        addCloseableView = ::addCloseableView,
        removeCloseableView = ::removeCloseableView,
    )

    val commitChangesState: StateFlow<CommitChangesState?> = commitChangesViewModelExtender.commitChangesState

    // Fork-only: the log stays above an open diff, and the diff follows the selected commit (upstream issues 343, 136, 128)
    val diffKeepsLog: StateFlow<Boolean> = settings.diffKeepsLog.stateIn(true)

    /** Settings' "Toolbar labels" (fork-only): false leaves the toolbar's buttons as icons. */
    val toolbarLabels: StateFlow<Boolean> = settings.toolbarLabels.stateIn(true)

    fun changeDiffKeepsLog(keeps: Boolean) = tabScope.launch {
        settings.setConfiguration(AppConfig.DiffKeepsLog(keeps))
    }

    private val diffFollow: DiffFollowController = DiffFollowController(
        scope = viewModelScope,
        selectedItem = selectedItem,
        commitChanges = commitChangesState,
        diffSelected = diffSelected,
        keepsLog = diffKeepsLog,
        select = { diffSelected.value = it },
    )

    /** The file whose diff was open, when the selected commit doesn't show it: the diff area stands in for the diff. */
    val missingFollowedFile: StateFlow<MissingFollowedFile?> = diffFollow.missing

    /** The diff was closed by the user: its file isn't followed any more. */
    fun forgetFollowedFile() = diffFollow.forget()

    // Fork-only: a range of commits selected in the log with Shift (docs/fork/squash-and-rebase.md, A2)
    private val logSelectionController = LogSelectionController(
        scope = viewModelScope,
        logRows = logState.map { it.commitList.commits.keys.toList() }.distinctUntilChanged().stateIn(emptyList()),
        selectedItem = selectedItem,
        selectAnchor = { hash ->
            val log = logState.value

            log.commitList[hash]?.commit?.let { applyCommitSelection(it, isStash = hash in log.stashes, scrollToItem = false) }
        },
        onRangeStarted = {
            // The commit's list, which its diff was opened from, gives way to the range
            clearComparisonDiff()
            diffFollow.forget()
        },
        addCloseableView = ::addCloseableView,
        removeCloseableView = ::removeCloseableView,
    )

    /** The commits selected in the log with Shift, newest first, or null while there's no range. */
    val selectedCommits: StateFlow<SelectedCommits?> = combine(logSelectionController.selection, logState) { selection, log ->
        selection.commitsIn(log.commitList.commits.keys.toList())
            .mapNotNull { log.commitList[it]?.commit }
            .takeIf { it.size >= 2 }
            ?.let(::SelectedCommits)
    }
        .distinctUntilChanged()
        .stateIn(null)

    fun clearLogSelection() = logSelectionController.clear()

    /**
     * Shift+↑ ([step] -1) or Shift+↓ (1) in the log: moves the range's lead. Returns the row to bring into view, counted
     * as [moveLogSelection] counts them, or null when nothing moved.
     */
    fun extendLogSelection(step: Int, hasUncommittedRow: Boolean): Int? =
        logSelectionController.step(step)?.plus(if (hasUncommittedRow) 1 else 0)

    val centerSplitSizes: StateFlow<CenterSplitSizes> = centerSplitConfig.sizes

    fun saveCenterSplitSizes(sizes: CenterSplitSizes) = centerSplitConfig.save(sizes)

    /** Whether the branches pane is folded away (fork-only), the same for every tab. */
    val branchesPaneFolded: StateFlow<Boolean> = branchesPaneConfig.isFolded

    fun toggleBranchesPane() = branchesPaneConfig.toggle()

    // Fork-only: the parents in the commit details, and the jump to one of them (upstream issue 270)
    private val commitParents = CommitParentsController(
        scope = viewModelScope,
        selectedCommit = selectedItem.map { (it as? SelectedItem.CommitBasedItem)?.commit },
        loadedCommits = logState
            .map { it.commitList }
            .distinctUntilChanged { old, new -> old === new }
            .stateIn(logState.value.commitList),
        stashes = logState.map { it.stashes },
        loadLogUntilCommit = { hash, onProgress -> loadLogUntilCommitUseCase(hash, onProgress = onProgress) },
        select = { commit -> selectCommit(commit, isStash = false, scrollToItem = true) },
    )

    val commitParentsState = commitParents.state

    // Fork-only: "Open in …", "Open in another editor…" and "Show in Finder" in the file menus, the diff and blame
    private val fileOpening = FileOpeningController(
        scope = viewModelScope,
        gitDir = repositoryDataRepository.repositorySelectionState.map { (it as? RepositorySelectionState.Open)?.path },
        editorSettings = appSettings.editorSettings,
        editors = externalEditors,
        openInEditor = { path, line, editorId -> openInEditorUseCase(path, line, editorId) },
        showInFileManager = { path -> showInFileManagerUseCase(path) },
        saveSetting = { config -> settings.setConfiguration(config) },
    )

    /** What "Open in …" opens the tab's files with. */
    val editorChoice: StateFlow<EditorChoice> = fileOpening.choice

    /** The picker of "Open in another editor…", or null while it's closed. */
    val editorPicker: StateFlow<EditorPickerState?> = fileOpening.picker

    fun openInEditor(path: String, line: Int?, isAtMenu: Boolean) = fileOpening.open(path, line, isAtMenu)

    fun chooseEditor(path: String, line: Int?, isAtMenu: Boolean) = fileOpening.chooseEditor(path, line, isAtMenu)

    fun pickEditor(editorId: String, remember: Boolean) = fileOpening.pick(editorId, remember)

    fun closeEditorPicker() = fileOpening.closePicker()

    fun showInFileManager(path: String) = fileOpening.show(path)

    fun onParentClicked(hash: String) = commitParents.onParentClicked(hash)

    fun toggleMoreParents() = commitParents.toggleExpanded()

    // Fork-only: a comparison of two commits or branches, and the review of a worktree's changes, in place of Files
    // changed (docs/fork/compare.md)
    private val comparisonViewModelExtender = comparisonViewModelExtenderFactory.create(
        viewModelScope,
        filesViewState,
        selectedItem,
        onSelectItem = { selectedItem.value = it },
        diffSelected = diffSelected,
        onDiffSelected = { diffSelected.value = it },
        clearDiff = ::clearComparisonDiff,
        onViewStateChanged = ::setFilesChangedView,
        addCloseableView = ::addCloseableView,
        removeCloseableView = ::removeCloseableView,
        selectionFor = { hash ->
            val log = logState.value

            log.commitList[hash]?.commit
                ?.let { SelectedItem.CommitItem(it, isStash = hash in log.stashes, scrollToItem = false) }
                ?: SelectedItem.UncommittedChanges
        },
    )

    val comparisonState = comparisonViewModelExtender.state

    val statusState = statusViewModelExtender.statusState

    /** Fork-only: the commit message is in the centre pane, in the log's place. */
    val isMessageExpanded = statusViewModelExtender.isMessageExpanded

    /**
     * The changes pane (fork-only): the user's fold, the same for every tab, and what holds the pane open anyway: a merge,
     * rebase, cherry-pick, revert or squash merge in progress, whose Merge, Continue and Commit are in the pane, a
     * comparison or a worktree review, which show only there, the commit editor, and amending the last commit while the
     * uncommitted changes are selected. The fold is kept while the pane is held.
     */
    val changesPane: StateFlow<ChangesPaneState> = combine(changesPaneConfig.isFolded, changesPaneNeeds.need, ::ChangesPaneState)
        .stateIn(ChangesPaneState(changesPaneConfig.isFolded.value, changesPaneNeeds.need.value))

    /** Folds the changes pane away or shows it again. While something holds it open, it does nothing. */
    fun toggleChangesPane() {
        changesPaneNeeds.toggleUnlessHeld(changesPaneConfig)
    }

    /** What ours and theirs are, while files have conflicts (fork-only). */
    val conflictSides = statusViewModelExtender.conflictSides

    /**
     * The worktree's index, while JGit can't read it (fork-only): status fails then. Kept while the status reloads, so
     * the strip doesn't flicker, and gone once a status loads, as after the index was converted.
     */
    val unsupportedIndex: StateFlow<UnsupportedIndex?> = repositoryDataRepository.status
        .filter { it !is DataState.Loading }
        .map { ((it as? DataState.Error)?.error as? UnsupportedIndexError)?.index }
        .distinctUntilChanged()
        .stateIn(null)

    /** What the server did with a push or a delete that the user stopped waiting for (fork-only), until dismissed. */
    val stoppedWaiting: StateFlow<StoppedWaitingState?> = stoppedWaitingCheck.state

    fun stopCheckingStoppedPush() = stoppedWaitingCheck.stopChecking()

    fun checkStoppedPushAgain() = stoppedWaitingCheck.tryAgain()

    fun dismissStoppedPush() = stoppedWaitingCheck.dismiss()

    /** Fetches, which shows what the server has, in place of the strip that couldn't tell. */
    fun fetchAfterStoppedPush() {
        stoppedWaitingCheck.dismiss()
        fetchAll()
    }

    /** Converts the worktree's index with the commands the strip's dialog showed (fork-only). */
    fun convertIndex(index: UnsupportedIndex) {
        runWorktreeStepsUseCase(TaskType.ConvertIndex, index.conversionSteps())
    }

    /**
     * What git outside Leaf lacks for the repository's LFS files (fork-only), for the strip. Kept while it's read again,
     * so the strip doesn't flicker, and none when it can't be read.
     */
    val gitLfsNotice: StateFlow<GitLfsNotice?> = repositoryDataRepository.gitLfsNotice
        .filter { it !is DataState.Loading }
        .map { it.dataOrNull() }
        .distinctUntilChanged()
        .stateIn(null)

    fun installGitLfs() = openUrlInBrowserUseCase(GIT_LFS_URL)

    fun setUpGitLfs() {
        setUpGitLfsUseCase()
    }

    fun dismissGitLfsNotice(notice: GitLfsNotice) = viewModelScope.launch {
        dismissGitLfsNoticeUseCase(notice)
    }

    init {
        // Fork-only: what holds the changes pane open, for this view model and for the Actions list
        viewModelScope.launch {
            combine(
                statusState.map { operationInProgress(it)?.operation }.distinctUntilChanged(),
                comparisonState.map { it != null }.distinctUntilChanged(),
                commitEditorState.map { it != null }.distinctUntilChanged(),
                combine(statusState, selectedItem) { status, selected ->
                    isAmendingUncommittedChanges(status.isAmend, selected)
                }.distinctUntilChanged(),
                ::changesPaneNeed,
            ).distinctUntilChanged().collect { changesPaneNeeds.set(it) }
        }

        closeViewFlow.collectLatestInViewModel {
            when (it) {
                CloseableView.SIDE_PANE_SEARCH -> {
                    newFilter("")
                    freeSearchFocusFlow.emit(Unit)
                }

                CloseableView.LOG_SEARCH -> {
                    logSearch.close()
                }

                CloseableView.STAGED_CHANGES_SEARCH -> {
                    statusViewModelExtender.searchFilterToggledStaged(false)
                }

                CloseableView.UNSTAGED_CHANGES_SEARCH -> {
                    statusViewModelExtender.searchFilterToggledUnstaged(false)
                }

                CloseableView.DIFF -> {
                }

                CloseableView.COMMIT_CHANGES_SEARCH -> commitChangesViewModelExtender.searchFilterToggled(false)

                CloseableView.COMPARISON -> comparisonViewModelExtender.end()
                CloseableView.COMPARISON_FULL_VIEW -> leaveComparisonFullView()
                CloseableView.COMPARISON_COMMIT -> comparisonViewModelExtender.showAllChanges()
                CloseableView.COMPARISON_SIDE_PICKER -> comparisonViewModelExtender.closeSidePicker()

                CloseableView.COMMIT_FIELD_SUGGESTIONS -> statusViewModelExtender.dismissCoAuthorSuggestions()

                CloseableView.BRANCH_SELECTION -> branchSelectionController.clear()
                CloseableView.LOG_SELECTION -> logSelectionController.clear()
                CloseableView.COMMIT_EDITOR -> commitEditor.cancel()
                CloseableView.COMMIT_MESSAGE_EDITOR -> statusViewModelExtender.expandMessage(false)
                CloseableView.HUNK_EDIT -> hunkEdits.escape()
                CloseableView.FILE_EDIT -> fileEdits.back()

            }
        }

        tabScope.run {
            launch {
                //watchRepositoryChanges(tabState.git)
            }
        }

        diffSelected.collectLatestInViewModel {
            if (it != null && it.entries.count() == 1) {
                minimizeBlame()
            }
        }

        logSearchFilterResults.collectLatestInViewModel {
            when (it) {
                LogSearch.NotSearching -> removeSearchFromCloseableView()
                is LogSearch.SearchResults -> addSearchToCloseableView()
            }
        }

        repositoryDataRepository.repositorySelectionState.collectLatestInViewModel { state ->
            if (state is RepositorySelectionState.Open) {
                loadRefFolderExpansionUseCase().okOrNull()?.let { refFolderExpansion.value = it }
            }
        }

        // Fork-only: a comparison that ends takes its file's diff with it, which would stay over the log
        comparisonState.map { it != null }.distinctUntilChanged().drop(1).filter { !it }.collectLatestInViewModel {
            clearComparisonDiff()
        }

        // Fork-only (upstream issue 260): a diff opened from the amend group goes with it: when Amend is turned off or the
        // commit is made, when the files of another commit replace its file, and when anything but the uncommitted changes
        // is selected, as the pane that held the group is gone
        combine(selectedItem, statusViewModelExtender.amendedFiles) { item, files -> item to files?.changes.orEmpty() }
            .collectLatestInViewModel { (item, listed) ->
                val shown = (diffSelected.value as? DiffSelected.CommitedChanges)?.items?.singleOrNull()?.diffEntry

                if (isAmendedFileDiffStale(shown, amendedEntries, listed, item == SelectedItem.UncommittedChanges)) {
                    diffSelected.value = null
                    removeCloseableView(CloseableView.DIFF)
                }

                amendedEntries = listed
            }

        // Fork-only: closes what showed the files of the worktree that the tab switched away from
        repositoryDataRepository.repositorySelectionState.worktreeSwitches().collectLatestInViewModel {
            if (diffSelected.value is DiffSelected.UncommittedChanges) {
                diffSelected.value = null
            }

            resetBlameState()
            closeHistory()
            comparisonViewModelExtender.end()
            // Its picks aren't saved: they were made in the other worktree's file
            conflictResolverViewModel?.closeNow()
            // Its Undo would be in the other worktree; "Recently discarded" there still has it
            discardNotices.dismiss()
        }
    }

    fun newFilter(newValue: String) {
        if (filter.value.isBlank() != newValue.isBlank()) {
            // Folders closed during a search open again for the next one, and the saved state comes back after it
            searchCollapsedFolders.value = emptySet()
        }

        filter.value = newValue
    }

    fun addSidePanelSearchToCloseables() = tabScope.launch {
        addCloseableView(CloseableView.SIDE_PANE_SEARCH)
    }

    fun removeSidePanelSearchFromCloseables() = tabScope.launch {
        removeCloseableView(CloseableView.SIDE_PANE_SEARCH)
    }

    fun onExpandBranches() {
        isExpandedBranches.invert()
    }

    fun onExpandRemotes() {
        isExpandedRemotes.invert()
    }

    fun onExpandSubmodules() {
        isExpandedSubmodules.invert()
    }

    fun onExpandStashes() {
        isExpandedStashes.invert()
    }

    fun onExpandTags() {
        isExpandedTags.invert()
    }

    fun onExpandWorktrees() {
        isExpandedWorktrees.invert()
    }

    fun onWorktreesVisibilityChanged(visibility: WorktreesVisibility) {
        worktreesVisibility.value = visibility
    }

    /**
     * Compares the worktrees to [branch] (`refs/heads/x`, `refs/remotes/origin/x`), or to the automatic base when
     * it's null.
     */
    fun chooseWorktreesBase(branch: String?) {
        tabScope.launch {
            val result = setWorktreeBaseBranchUseCase(branch)

            if (result is Either.Err) {
                printError(TAG, "Failed to choose $branch as the worktrees' base branch: ${result.error}")
            }
        }
    }


    fun onRefSortChanged(section: RefSection, sortState: RefSortState) = updateRefPanelSettings {
        it.withSort(section, sortState)
    }

    fun onKeepHeadOnTopToggled() = updateRefPanelSettings { it.copy(keepHeadOnTop = !it.keepHeadOnTop) }

    fun onGroupByPrefixToggled() = updateRefPanelSettings { it.copy(groupByPrefix = !it.groupByPrefix) }

    private fun updateRefPanelSettings(update: (RefPanelSettings) -> RefPanelSettings) = tabScope.launch {
        refPanelSettingsMutex.withLock {
            appSettings.setConfiguration(AppConfig.RefPanel(update(appSettings.refPanelSettings.first())))
        }
    }

    private fun updateLogColumns(update: (LogColumnsSettings) -> LogColumnsSettings) = tabScope.launch {
        logColumnsMutex.withLock {
            appSettings.setConfiguration(AppConfig.LogColumns(update(appSettings.logColumns.first())))
        }
    }

    fun onRefFolderToggled(key: String) {
        if (filter.value.isNotBlank()) {
            searchCollapsedFolders.update { if (key in it) it - key else it + key }
            return
        }

        val isDefaultExpanded = key == headFolderKey(branchesState.value.currentBranch)
        refFolderExpansion.update { it.toggled(key, isDefaultExpanded) }

        tabScope.launch {
            refFolderExpansionSaveMutex.withLock {
                val result = saveRefFolderExpansionUseCase(refFolderExpansion.value)

                if (result is Either.Err) {
                    printError(TAG, "Failed to save the side panel folders: ${result.error}")
                }
            }
        }
    }

    fun onRemoteClicked(remoteClicked: RemoteView) {
        remotesContracted.value = if (remotesContracted.value.contains(remoteClicked.remoteInfo.remote)) {
            remotesContracted.value.toMutableSetAndRemove(remoteClicked.remoteInfo.remote)
        } else {
            remotesContracted.value.toMutableSetAndAdd(remoteClicked.remoteInfo.remote)
        }
    }

    fun selectBranch(branch: Branch) = viewModelScope.launch {
        val commit = getCommitFromHashUseCase(branch.hash).okOrNull()

        if (commit != null) {
            selectedItem.value = SelectedItem.BranchItem(branch, commit)
        }
    }

    /** Selects the commit that [worktree] has checked out, as its branch's when it's on one. */
    fun selectWorktree(worktree: Worktree) {
        val branch = worktree.branch?.let { name -> branches.value.data?.firstOrNull { it.name == name } }
        val headSha = worktree.headSha

        when {
            branch != null -> selectBranch(branch)
            headSha != null -> viewModelScope.launch {
                val commit = getCommitFromHashUseCase(headSha).okOrNull()

                if (commit != null) {
                    // The log scrolls to it, as it does to a branch's commit
                    selectedItem.value = SelectedItem.CommitItem(commit, isStash = false, scrollToItem = true)
                }
            }
        }
    }

    // Fork-only: starting a comparison from the log and the menus (docs/fork/compare.md, 3.1 and 3.2)

    /** The side that a log row gives: its first branch, in the order of its chips, or else the commit. */
    private fun sideOfRow(commit: Commit): CompareSide {
        val log = logState.value
        val worktrees = branchWorktrees.value
        val refs = logRefs(
            branches = log.branches[commit.hash].orEmpty(),
            tags = log.tags[commit.hash].orEmpty(),
            currentBranch = log.currentBranch,
            isUsedByOtherWorktree = { worktrees.usersOf(it)?.other != null },
            mergeRemotes = false,
        )

        return compareSideOf(commit.hash, refs)
    }

    /** The side of what is selected: a branch picked in the side panel is the branch, a tag its commit. */
    private fun selectedSide(): PickedSide? = when (val selected = selectedItem.value) {
        is SelectedItem.BranchItem -> PickedSide(CompareSide.Branch(selected.branch.name, selected.commit.hash), selected.commit.date)
        is SelectedItem.TagItem -> PickedSide(CompareSide.Commit(selected.commit.hash, tag = selected.tag.name), selected.commit.date)
        is SelectedItem.CommitItem -> PickedSide(sideOfRow(selected.commit), selected.commit.date)
        SelectedItem.None, SelectedItem.UncommittedChanges -> null
    }

    /**
     * ⌘-click on a log row (Ctrl-click elsewhere): compares it with what is selected. While comparing, the row replaces
     * B, or drops the side it is. With nothing to compare it with, it selects the row, as a click does.
     */
    private fun pickCommit(commit: Commit, isStash: Boolean) {
        val picked = PickedSide(sideOfRow(commit), commit.date)

        if (comparisonState.value != null) {
            comparisonViewModelExtender.pick(picked)
            return
        }

        // Fork-only: the row and the working tree, with the uncommitted changes selected (7.2)
        if (selectedItem.value == SelectedItem.UncommittedChanges) {
            compareWithWorkingTree(picked.side)
            return
        }

        val selected = selectedSide()

        if (selected == null || selected.side.commit == commit.hash) {
            selectCommit(commit, isStash)
        } else {
            comparisonViewModelExtender.comparePicked(selected, picked)
        }
    }

    private fun compareWithSelected(commit: Commit) {
        val selected = selectedSide() ?: return

        comparisonViewModelExtender.comparePicked(selected, PickedSide(sideOfRow(commit), commit.date))
    }

    /** Compares [other] with the tab's current branch, or its detached HEAD, from a menu. */
    private fun compareWithCurrent(other: CompareSide) {
        val currentSide = currentSide() ?: return

        comparisonViewModelExtender.compareWithCurrent(currentSide, other)
    }

    /** The working tree as a comparison's side (7.2): on the current branch, or a detached HEAD's commit. */
    private fun workingTreeSide(): CompareSide.WorkingTree? {
        val current = logState.value.currentBranch ?: return null

        return CompareSide.WorkingTree(current.hash, branch = current.name.takeIf { it != Constants.HEAD })
    }

    /** Compares [side] with the working tree, from a menu or ⌘-click (`docs/fork/compare.md`, 7.2). */
    private fun compareWithWorkingTree(side: CompareSide) {
        val workingTree = workingTreeSide() ?: return

        comparisonViewModelExtender.compareWithWorkingTree(side, workingTree)
    }

    /**
     * ⌘-click on the uncommitted changes' row: compares the working tree with what is selected, or, while comparing, makes
     * it B or drops it. With nothing to compare it with, it selects the row, as a click does.
     */
    private fun pickUncommittedChanges() {
        val workingTree = workingTreeSide()
        val selected = selectedSide()

        when {
            workingTree == null -> selectUncommittedChanges()
            comparisonState.value != null -> comparisonViewModelExtender.pickWorkingTree(workingTree)
            selected != null -> comparisonViewModelExtender.compareWithWorkingTree(selected.side, workingTree)
            else -> selectUncommittedChanges()
        }
    }

    /** A branch's "Compare with working tree". */
    fun compareBranchWithWorkingTree(branch: Branch) = compareWithWorkingTree(CompareSide.Branch(branch.name, branch.hash))

    /** A tag's "Compare with working tree": the tagged commit, named by the tag. */
    fun compareTagWithWorkingTree(tag: Tag) = compareWithWorkingTree(CompareSide.Commit(tag.commitHash, tag = tag.name))

    /** The tab's current branch as a comparison's side, or its detached HEAD's commit. */
    private fun currentSide(): CompareSide? {
        val current = logState.value.currentBranch ?: return null

        return if (current.name == Constants.HEAD) {
            CompareSide.Commit(current.hash)
        } else {
            CompareSide.Branch(current.name, current.hash)
        }
    }

    /** A branch's "Compare with…" (fork-only, `docs/fork/compare.md`, 7.1): the branch as A, and B's list open. */
    fun compareBranchWith(branch: Branch) = comparisonViewModelExtender.compareWith(CompareSide.Branch(branch.name, branch.hash))

    /** A tag's "Compare with…": the tagged commit, named by the tag, as A. */
    fun compareTagWith(tag: Tag) = comparisonViewModelExtender.compareWith(CompareSide.Commit(tag.commitHash, tag = tag.name))

    /** The Actions list's "Compare…": the current branch, or a detached HEAD, as A, and B's list open. */
    fun compareCurrentWithAny() {
        currentSide()?.let { comparisonViewModelExtender.compareWith(it) }
    }

    /** A branch's "Compare with main (current)", in the side panel and on a log chip. */
    fun compareBranchWithCurrent(branch: Branch) = compareWithCurrent(CompareSide.Branch(branch.name, branch.hash))

    /** A tag's "Compare with main (current)": the tagged commit, named by the tag. */
    fun compareTagWithCurrent(tag: Tag) = compareWithCurrent(CompareSide.Commit(tag.commitHash, tag = tag.name))

    /** The short name of the selected commit, which a row's "Compare with selected" names (fork-only). */
    val selectedForComparison: StateFlow<String?> = selectedItem
        .map { selected ->
            when (selected) {
                is SelectedItem.BranchItem -> selected.branch.simpleName
                is SelectedItem.TagItem -> selected.tag.simpleName
                is SelectedItem.CommitItem -> selected.commit.shortHash
                SelectedItem.None, SelectedItem.UncommittedChanges -> null
            }
        }
        .stateIn(null)

    /** Goes back from a comparison's full view to the log, without the diff that the full view showed (fork-only). */
    private fun leaveComparisonFullView() {
        comparisonViewModelExtender.leaveFullView()
        clearComparisonDiff()
    }

    /** Closes a comparison's diff, and its place among the views that Esc closes, which an extra Esc would close. */
    private fun clearComparisonDiff() {
        if (diffSelected.value is DiffSelected.CommitedChanges) {
            diffSelected.value = null
            removeCloseableView(CloseableView.DIFF)
        }
    }

    /** Shows what [worktree]'s branch would bring into the base, in place of Files changed (fork-only). */
    fun reviewWorktree(worktree: Worktree) {
        comparisonViewModelExtender.openReview(worktree, worktreesState.value.baseBranch)
    }

    fun onAction(action: ComparisonAction) {
        if (action == ComparisonAction.LeaveFullView) {
            leaveComparisonFullView()
            return
        }

        val review = comparisonState.value?.review

        // Another worktree's uncommitted changes show once the tab has switched to it
        if (action == ComparisonAction.ShowUncommittedChanges && review != null && !review.isTabWorktree) {
            if (!review.canSwitchTo) return

            switchWorktreeUseCase(review.path)
        }

        comparisonViewModelExtender.onAction(action)
    }

    /**
     * Switches the tab to [worktree] (fork-only). Nothing happens when the tab can't switch to it
     * ([Worktree.canSwitchTo]): the tab already shows it, or it has no folder to open.
     */
    fun switchToWorktree(worktree: Worktree) {
        if (worktree.canSwitchTo) {
            whenConflictResolverLeft { switchWorktreeUseCase(worktree.path) }
        }
    }

    /**
     * Opens [worktree] in a new tab (fork-only), when the tab can switch to it, even when another tab shows it: tabs have
     * names of their own, so two tabs of one worktree can be told apart.
     */
    fun openWorktreeInNewTab(worktree: Worktree) {
        if (worktree.canSwitchTo) {
            appViewModel.openNewTab(worktree.path)
        }
    }

    /** Selects the tab at [index] of those that show [worktree] (fork-only), as a "Go to tab" in its menu. */
    fun goToWorktreeTab(worktree: Worktree, index: Int) {
        val tab = worktreeTabs.value[worktree.path]?.getOrNull(index)?.tab ?: return

        appViewModel.selectTabIfOpen(tab)
    }

    /** Unlocks [worktree] (fork-only). It loses nothing, so it doesn't ask first. */
    fun unlockWorktree(worktree: Worktree) = viewModelScope.launch {
        val mainWorktree = repositoryDataRepository.worktrees
            .first { it !is DataState.Loading }
            .dataOrNull()
            ?.mainWorktree
            ?: return@launch

        runWorktreeStepsUseCase(
            TaskType.UnlockWorktree,
            unlockWorktreeSteps(worktree, mainWorktree),
            arrayOf(DataToRefresh.WORKTREES),
        )
    }

    fun deleteRemote(remoteInfo: RemoteInfo) = deleteRemoteInfoUseCase(remoteInfo)

    fun onFetchRemoteBranches(remote: RemoteView) = fetchRemotesUseCase(remote.remoteInfo.remote)

    fun checkoutTagCommit(tag: Tag) = checkoutCommitUseCase(tag.commitHash)

    fun selectTag(tag: Tag) = viewModelScope.launch {
        val commit = getCommitFromHashUseCase(tag.commitHash).okOrNull()

        if (commit != null) {
            selectedItem.value = SelectedItem.TagItem(tag, commit)
        }
    }

    fun onOpenSubmoduleInTab(path: String) = viewModelScope.launch {
        val repositoryPath = getWorktreeUseCase()

        if (repositoryPath is Either.Ok) {
            appViewModel.addNewTabFromPath("${repositoryPath.value}/$path", true)
        }
    }

    fun initializeSubmodule(path: String) = initializeSubmoduleUseCase(path)

    fun syncSubmodule(path: String) = syncSubmoduleUseCase(path)

    fun updateSubmodule(path: String) = updateSubmoduleUseCase(path)

    fun deleteSubmodule(path: String) = deleteSubmoduleUseCase(path)

    /**
     * Fork-only: a branch menu's cherry-pick item. The branch's only new commit, its tip, is picked at once, as a
     * commit row's item does; several commits open the dialog, which [onCherryPickCommits] does.
     */
    fun cherryPickFromBranch(branch: Branch, item: BranchCherryPickItem, onCherryPickCommits: (Branch) -> Unit) {
        when (item) {
            is BranchCherryPickItem.OneCommit -> cherryPickCommitUseCase(
                Commit(
                    hash = item.hash,
                    message = "",
                    committer = emptyIdentity(),
                    author = emptyIdentity(),
                    date = 0,
                    parentsHashes = emptyList(),
                )
            )

            is BranchCherryPickItem.Commits -> onCherryPickCommits(branch)
        }
    }

    fun mergeBranch(branch: Branch) {
        viewModelScope.launch {
            mergeBranchUseCase(
                branch,
                automaticStashDescription = getString(
                    Res.string.merge_automatic_stash_description,
                    branch.simpleNameWithRemote,
                    currentBranch.value.data?.simpleName.orEmpty(),
                ),
            )
        }
    }

    /**
     * Checks out [branch], or switches to the worktree that has it (fork-only), as a branch can be checked out in one
     * worktree at a time. When that worktree's folder is missing, the checkout's refusal says where it is.
     */
    fun checkoutBranch(branch: Branch) {
        val worktree = branchWorktrees.value.usersOf(branch)?.worktreeToSwitchTo

        if (worktree != null) {
            switchToWorktree(worktree)
        } else {
            checkoutBranchUseCase(branch)
        }
    }

    fun rebaseBranch(branch: Branch) = rebaseBranchUseCase(branch)

    fun deleteRemoteBranch(branch: Branch) = deleteRemoteBranchUseCase(branch)

    /**
     * Checks out the local branch of [remoteBranch], which is created if it doesn't exist. When it exists and is behind
     * [remoteBranch], an offer on [fastForwardOffers] lets the user choose whether to fast-forward it first.
     */
    fun checkoutRemoteBranch(remoteBranch: Branch) {
        viewModelScope.launch {
            // If this fails, the checkout fails too and reports why
            val checkout = getRemoteBranchCheckoutUseCase(remoteBranch).okOrNull()

            if (checkout is RemoteBranchCheckout.ChecksOutLocalBranch && checkout.canFastForward) {
                fastForwardOffers.emit(FastForwardOffer(remoteBranch, checkout))
            } else {
                checkoutRemoteBranchUseCase(remoteBranch, fastForward = false)
            }
        }
    }

    fun checkoutRemoteBranch(remoteBranch: Branch, fastForward: Boolean) =
        checkoutRemoteBranchUseCase(remoteBranch, fastForward)

    fun applyStash(stash: Commit) = applyStashUseCase(stash)
    fun popStash(stash: Commit) = popStashUseCase(stash)
    fun deleteStash(stash: Commit) = deleteStashUseCase(stash)

    fun pushToRemoteBranch(branch: Branch) = pushBranchUseCase(
        force = false,
        pushTags = false,
        targetRemoteBranch = branch
    )

    fun pull(pullType: PullType) = pullBranch(pullType)

    fun push(force: Boolean, pushTags: Boolean) = pushBranchUseCase(force, pushTags)

    fun fetchAll() = fetchAllUseCase()

    fun stash() = stashChangesUseCase(null)

    fun popStash() = popStashUseCase(null)

    fun openTerminal() {
        openRepositoryInTerminalGitAction()
    }

    fun pullFromRemoteBranch(branch: Branch) {
        pullBranch(PullType.DEFAULT, branch)
    }

    private fun pullBranch(pullType: PullType, remoteBranch: Branch? = null) {
        viewModelScope.launch {
            val currentBranch = currentBranch.value.data?.simpleName.orEmpty()

            val automaticStashDescription = if (remoteBranch != null) {
                getString(
                    Res.string.pull_with_merge_from_specific_branch_automatic_stash_description,
                    remoteBranch.simpleNameWithRemote,
                    currentBranch
                )
            } else {
                getString(Res.string.pull_with_merge_automatic_stash_description, currentBranch)
            }

            pullBranchUseCase(
                pullType,
                remoteBranch,
                automaticStashDescription = automaticStashDescription,
            )
        }
    }

    fun selectStash(stash: Commit) {
        selectCommit(stash, isStash = true, scrollToItem = true)
    }

    private val _blameState = MutableStateFlow<BlameState>(BlameState.None)
    val blameState: StateFlow<BlameState> = _blameState

    private val _showHistory = MutableStateFlow(false)
    val showHistory: StateFlow<Boolean> = _showHistory

    val authorInfoSimple = repositoryDataRepository
        .author
        .map {
            when (it) {
                is DataState.Loaded -> {
                    val identity = it.data.identityToUse()
                    DataState.Loaded(identity)
                }

                is DataState.Loading -> DataState.Loading
                is DataState.Error -> DataState.Error(it.error)
            }
        }
        .toUiDataState()

    var historyViewModel: HistoryViewModel? = null
        private set

    private var hasGitDirChanged = false


    override fun onClear() {
        // Fork-only: this override was left empty, so the view model's pipelines outlived its tab
        historyViewModel?.onClear()
        conflictResolverViewModel?.onClear()
        super.onClear()
    }

    /**
     * To make sure the tab opens the new repository with a clean state,
     * instead of opening the repo in the same ViewModel we simply create a new tab with a new TabViewModel
     * replacing the current tab
     */
    fun openAnotherRepository(directory: String, tab: RepositoryTabViewModel) {
        // Fork-only: the conflict resolver asks first when it has changes that aren't saved
        whenConflictResolverLeft { appViewModel.replaceTab(tab, directory) }
    }


    private fun refreshRepositoryInfo() {
        refreshDataUseCase(DataToRefresh.ALL)
    }

    fun openDirectoryPicker(): String? {
        val latestDirectoryOpened = appStateManager.latestOpenedRepositoryPath

        return openFilePickerUseCase(PickerType.DIRECTORIES, latestDirectoryOpened)
    }

    /** Fork-only: the bottom bar's update button, which follows an update under way (docs/fork/auto-update.md). */
    val updateButton: StateFlow<UpdateButton?> = combine(updatesRepository.update, appUpdater.progress, ::updateButtonOf)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Fork-only: the version that the last run's install updated Leaf to, for the strip, until it's closed. */
    val updatedTo: StateFlow<InstallOutcome?> = appUpdater.outcome
        .map { outcome -> outcome?.takeIf { it.isUpdated } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun dismissUpdatedStrip() = appUpdater.dismissOutcome()

    /** How many folders every tab's watcher holds, while that is near what macOS delivers events for (fork-only). */
    val watchWarning: StateFlow<WatchUsage?> = watchRegistrations.warning

    /** The blame being loaded or coloured (fork-only): another one stops it. */
    private var blameJob: Job? = null

    fun blameFile(filePath: String) {
        blameJob?.cancel()
        blameJob = viewModelScope.launch {
            _blameState.value = BlameState.Loading(filePath)

            when (val result = blameFileUseCase(filePath)) {
                is Either.Err -> {
                    resetBlameState()
                    // Fork-only: a blame that fails says why, as a file that a partial clone couldn't download
                    repositoryStateRepository.addCompletedTaskFailed(
                        TaskType.BlameFile,
                        result.error,
                        FailureSeverity.HIGH,
                    )
                }

                is Either.Ok -> {
                    val blame = result.value
                    _blameState.value = BlameState.Loaded(filePath, blame)

                    // Fork-only: the file's colours, once it's coloured, for the blame that is still shown
                    val highlighted = highlightTextUseCase(filePath, blame.resultContents) ?: return@launch
                    _blameState.update { state ->
                        if (state is BlameState.Loaded && state.blameResult === blame) state.copy(highlighted = highlighted) else state
                    }
                }
            }
        }
    }

    fun resetBlameState() {
        _blameState.value = BlameState.None
    }

    /**
     * Selects the commit that a blamed line comes from (fork-only), and scrolls the log to it, which shows when blame is
     * minimized. Blame names the commit by its id; one that the log hasn't loaded still shows its details.
     */
    fun selectBlamedCommit(hash: String) = viewModelScope.launch {
        val commit = resolveCommitUseCase(hash).okOrNull() ?: return@launch

        applyCommitSelection(commit, isStash = false, scrollToItem = true)
    }

    fun expandBlame() {
        val blameState = _blameState.value

        if (blameState is BlameState.Loaded && blameState.isMinimized) {
            _blameState.value = blameState.copy(isMinimized = false)
        }
    }

    fun minimizeBlame() {
        val blameState = _blameState.value

        if (blameState is BlameState.Loaded && !blameState.isMinimized) {
            _blameState.value = blameState.copy(isMinimized = true)
        }
    }

    fun fileHistory(filePath: String) {
        historyViewModel?.onClear()
        historyViewModel = historyViewModelProvider.get()
        historyViewModel?.fileHistory(filePath)
        _showHistory.value = true
    }

    fun closeHistory() {
        _showHistory.value = false
        historyViewModel?.onClear()
        historyViewModel = null
    }

    /**
     * Fork-only: Esc in file history. Two versions compared go back to one commit first (`docs/fork/compare.md`, 7.3);
     * otherwise file history closes. Whether it closed.
     */
    fun escapeHistory(): Boolean {
        val history = historyViewModel

        return if (history != null && history.versions.value != null) {
            history.endVersions()
            false
        } else {
            closeHistory()
            true
        }
    }

    /** Fork-only: the built-in conflict resolver, which takes the whole tab, as file history does. */
    val showConflictResolver: StateFlow<Boolean>
        field = MutableStateFlow(false)

    var conflictResolverViewModel: ConflictResolverViewModel? = null
        private set

    /** Opens [path], or the first conflicted file, in the resolver, or switches the open resolver to it. */
    fun openConflictResolver(path: String?) {
        val open = conflictResolverViewModel

        if (open != null) {
            path?.let { open.selectFile(it) }
            return
        }

        closeHistory()

        conflictResolverViewModel = conflictResolverViewModelProvider.get().also { viewModel ->
            viewModel.open(path, onClose = ::removeConflictResolver)
        }
        showConflictResolver.value = true
    }

    /** Closes the resolver, which asks first when the file has changes that aren't saved (Esc, "← Changes"). */
    fun closeConflictResolver() {
        conflictResolverViewModel?.close()
    }

    /**
     * Runs [then], which leaves the resolver's file: switching the tab to another worktree, opening another repository
     * in it, or closing it. When the resolver has changes that aren't saved, it asks first, in its own strip: Save,
     * Discard or Cancel.
     */
    fun whenConflictResolverLeft(then: () -> Unit) {
        // Fork-only: a hunk edited in place asks first too (docs/fork/inline-editing.md)
        hunkEdits.leaveThen {
            fileEdits.leaveThen {
                val resolver = conflictResolverViewModel

                if (resolver == null) then() else resolver.leaveThen(then)
            }
        }
    }

    /** Whether the resolver, or a hunk edited in place, has changes that aren't saved, which closing the tab would lose. */
    val conflictResolverHasUnsavedChanges: Boolean
        get() = conflictResolverViewModel?.hasUnsavedChanges == true || hunkEdits.hasUnsavedChanges ||
                fileEdits.hasUnsavedChanges

    /**
     * The resolver's file when it has changes that aren't saved, or else the file of a hunk edited in place with lines
     * typed, which quitting Leaf would lose (fork-only).
     */
    val conflictResolverUnsavedFile: String?
        get() = conflictResolverViewModel?.unsavedFile ?: hunkEdits.unsavedFile ?: fileEdits.unsavedFile

    /** Saves a hunk edited in place, then the resolver's file, before Leaf quits: see [ConflictResolverViewModel.saveBeforeQuit]. */
    fun saveConflictResolverBeforeQuit(onSaved: () -> Unit, onFailed: () -> Unit) {
        hunkEdits.saveBeforeQuit(
            onSaved = {
                fileEdits.saveBeforeQuit(
                    onSaved = {
                        val resolver = conflictResolverViewModel

                        if (resolver == null) onSaved() else resolver.saveBeforeQuit(onSaved, onFailed)
                    },
                    onFailed = onFailed,
                )
            },
            onFailed = onFailed,
        )
    }

    /** Esc in the resolver: finishes editing first, then leaves Focus, then closes it. */
    fun escapeConflictResolver() {
        conflictResolverViewModel?.escape()
    }

    /** The resolver's Save, for Cmd+S, which is Stash elsewhere: git can't stash while files have conflicts. */
    fun saveInConflictResolver() {
        conflictResolverViewModel?.save()
    }

    private fun removeConflictResolver() {
        showConflictResolver.value = false
        conflictResolverViewModel?.onClear()
        conflictResolverViewModel = null
    }

    /**
     * Double-click on a conflicted file and the banner's Resolve conflicts: the built-in resolver, or the external merge
     * tool when the settings pick it, it can take the file and git has one set (Settings → Conflicts).
     */
    private fun openConflict(entry: StatusEntry) {
        viewModelScope.launch {
            val external = appSettings.conflictOpener.first() == ConflictOpener.EXTERNAL_TOOL &&
                entry.canOpenInMergeTool &&
                getMergeToolUseCase() != null

            if (external) {
                statusViewModelExtender.onAction(StatusAction.OpenInExternalMergeTool(entry))
            } else {
                openConflictResolver(entry.filePath)
            }
        }
    }

    /**
     * The banner's Resolve conflicts: the built-in resolver on the first conflicted file, or with the external merge tool
     * picked, every file it can take, one after another (`conflictsToOpen`).
     */
    fun resolveConflicts() {
        val entries = statusState.value.unstaged

        viewModelScope.launch {
            val inMergeTool = appSettings.conflictOpener.first() == ConflictOpener.EXTERNAL_TOOL &&
                getMergeToolUseCase() != null

            when (val toOpen = conflictsToOpen(entries, inMergeTool)) {
                is ConflictsToOpen.InMergeTool ->
                    statusViewModelExtender.onAction(StatusAction.OpenInExternalMergeToolInTurn(toOpen.filePaths))

                is ConflictsToOpen.InResolver -> openConflictResolver(toOpen.filePath)
            }
        }
    }

    fun refreshAll() = tabScope.launch {
        val currentTask = repositoryStateRepository.currentTask
        printLog(TAG, "Manual refresh triggered. Current task: $currentTask")

        if (repositoryStateRepository.currentTask.value == null) {
            refreshRepositoryInfo()
        }
    }

    fun openUrlInBrowser(url: String) {
        openUrlInBrowserUseCase(url)
    }

    var savedSearchFilter: String = ""

    private var lastIndexUsedToLoadData = 0
    private val loadItemsMutex = Mutex()

    // TODO Restore functionality after refactoring
    private val scrollToItem: Flow<GraphCommit> = emptyFlow() /*tabState.taskEvent
        .filterIsInstance<TaskEvent.ScrollToGraphItem>()
        .map { it.selectedItem }
        .filterIsInstance<SelectedItem.CommitBasedItem>()
        .map { it.revCommit }
*/
    val scrollToUncommittedChanges: Flow<SelectedItem.UncommittedChanges> = emptyFlow() /*tabState.taskEvent
        .filterIsInstance<TaskEvent.ScrollToGraphItem>()
        .map { it.selectedItem }
        .filterIsInstance()*/

    private val _focusCommit = MutableSharedFlow<GraphCommit>()
    val focusCommit: Flow<GraphCommit> = merge(_focusCommit, scrollToItem)


    fun onAction(action: StatusAction) {
        when {
            // Fork-only: a conflicted file opens to be resolved, instead of being staged with its markers
            action is StatusAction.EntryAction && action.statusEntry.statusType == StatusType.CONFLICTING &&
                action.statusEntry.entryType == EntryType.UNSTAGED -> openConflict(action.statusEntry)

            action is StatusAction.OpenInResolver -> openConflictResolver(action.statusEntry.filePath)
            else -> statusViewModelExtender.onAction(action)
        }
    }

    fun onAction(action: CommitChangesAction) {
        commitChangesViewModelExtender.onAction(action)
    }

    fun onAction(action: LogAction) {
        when (action) {
            is LogAction.ApplyStash -> applyStash(action.commit)
            is LogAction.CheckoutCommit -> checkoutCommit(action.commit)
            is LogAction.CheckoutBranch -> checkoutBranch(action.branch)
            is LogAction.CheckoutRemoteBranch -> checkoutRemoteBranch(action.branch)
            is LogAction.CheckoutTag -> checkoutTag(action.tag)
            is LogAction.CherryPickCommit -> cherryPickCommit(action.commit)
            is LogAction.CommitSelected -> {
                // Fork-only: a plain click ends a range, also on its anchor, which stays the selected commit
                logSelectionController.clear()
                selectCommit(action.commit, action.isStash)
            }

            is LogAction.CommitRangeExtended -> {
                if (!logSelectionController.extendTo(action.commit.hash)) {
                    selectCommit(action.commit, action.isStash)
                }
            }

            LogAction.LogSelectionCleared -> logSelectionController.clear()
            is LogAction.CommitPicked -> pickCommit(action.commit, action.isStash)
            is LogAction.CompareWithSelected -> compareWithSelected(action.commit)
            is LogAction.CompareWithCurrent -> compareWithCurrent(sideOfRow(action.commit))
            is LogAction.CompareWith -> comparisonViewModelExtender.compareWith(sideOfRow(action.commit))
            is LogAction.DeleteRemoteBranch -> deleteRemoteBranch(action.branch)
            is LogAction.DeleteStash -> deleteStash(action.commit)
            is LogAction.Merge -> mergeBranch(action.branch)
            is LogAction.PopStash -> popStash(action.commit)
            is LogAction.PullFromRemoteBranch -> pullFromRemoteBranch(action.branch)
            is LogAction.PushToRemoteBranch -> pushToRemoteBranch(action.branch)
            is LogAction.Rebase -> rebaseBranch(action.branch)
            is LogAction.RevertCommit -> revertCommit(action.commit)
            LogAction.UncommittedChangesSelected -> selectUncommittedChanges()
            LogAction.UncommittedChangesPicked -> pickUncommittedChanges()
            is LogAction.CompareWithWorkingTree -> compareWithWorkingTree(sideOfRow(action.commit))
            LogAction.ShowStatusAmending -> selectUncommittedChanges(forceAmend = true)
            is LogAction.SearchValueChange -> onSearchValueChanged(action.filter)
            is LogAction.ToggleColumn -> updateLogColumns { it.toggled(action.column) }
            is LogAction.ResizeColumn -> updateLogColumns { it.resized(action.column, action.width) }
            is LogAction.SetDateShowsTime -> updateLogColumns { it.withDateShowingTime(action.showTime) }
            is LogAction.SetGraphMaxWidth -> updateLogColumns { it.withGraphMaxWidth(action.width) }
            LogAction.ResetColumns -> updateLogColumns { LogColumnsSettings() }
        }
    }

    private fun checkoutTag(tag: Tag) = checkoutCommitUseCase(tag.commitHash)
    private fun checkoutCommit(commit: Commit) = checkoutCommitUseCase(commit)
    private fun cherryPickCommit(commit: Commit) = cherryPickCommitUseCase(commit)
    private fun revertCommit(commit: Commit) = revertCommitUseCase(commit)

    fun selectUncommittedChanges(forceAmend: Boolean = false) = viewModelScope.launch {
        applyUncommittedChangesSelection()

        if (forceAmend) {
            statusViewModelExtender.amend(true)
        }
    }

    private fun applyUncommittedChangesSelection() {
        selectedItem.value = SelectedItem.UncommittedChanges
    }

    fun selectCommit(commit: Commit, isStash: Boolean, scrollToItem: Boolean = false) = viewModelScope.launch {
        applyCommitSelection(commit, isStash, scrollToItem)
    }

    private fun applyCommitSelection(commit: Commit, isStash: Boolean, scrollToItem: Boolean) {
        selectedItem.value = SelectedItem.CommitItem(commit, isStash = isStash, scrollToItem = scrollToItem)

        // A hit that is clicked moves the search's counter to it
        logSearch.commitSelected(commit.hash)
    }

    /**
     * Moves the log's selection with the keyboard (fork-only) and returns the row to bring into view, or null when
     * nothing moved. Rows are counted as in the list: the uncommitted changes' row first when the log shows one.
     *
     * It reads the selection and writes the new one right here, not in a launched coroutine: key repeat comes faster
     * than a recomposition, so a step computed from what the view last drew would repeat or skip rows, and launched
     * writes could land out of order. A step selects the row and scrolls to it, as a click does. The commit pane loads
     * only the last selection (`flatMapLatest`), so holding a key doesn't queue a load per row.
     */
    fun moveLogSelection(move: LogMove, pageSize: Int, hasUncommittedRow: Boolean): Int? {
        val log = logState.value
        val commits = log.commitList.values.toList()
        val offset = if (hasUncommittedRow) 1 else 0

        // Fork-only: while comparing, the keys move on from A, and the selection they make ends the comparison. After a
        // range selected with Shift, they move on from its lead, and the selection they make ends the range.
        val from = comparisonState.value?.aCommit ?: logSelectionController.lead
        val fromCommit = from?.let { hash -> commits.firstOrNull { it.hash == hash } }
        val selected = fromCommit?.let { SelectedItem.CommitItem(it.commit, isStash = false, scrollToItem = false) }
            ?: selectedItem.value

        val target = movedLogSelection(
            selected = selected,
            commitHashes = commits.map { it.hash },
            hasUncommittedRow = hasUncommittedRow,
            move = move,
            pageSize = pageSize,
        ) ?: return null

        logSelectionController.clear()

        if (target < offset) {
            applyUncommittedChangesSelection()
        } else {
            val commit = commits[target - offset]
            applyCommitSelection(commit.commit, isStash = log.stashes.contains(commit.hash), scrollToItem = false)
        }

        return target
    }

    fun onSearchValueChanged(searchTerm: String): Job {
        savedSearchFilter = searchTerm

        return logSearch.search(searchTerm)
    }

    suspend fun selectPreviousFilterCommit() = logSearch.step(SearchStep.PREVIOUS)

    suspend fun selectNextFilterCommit() = logSearch.step(SearchStep.NEXT)

    // Fork-only: also when the search field had the focus without a search, where Esc would first close nothing
    fun closeSearch() {
        logSearch.close()
        removeSearchFromCloseableView()
    }

    fun focusLogSearch() {
        logSearchFocusRequests.tryEmit(Unit)
    }

    fun addSearchToCloseableView() = tabScope.launch {
        addCloseableView(CloseableView.LOG_SEARCH)
    }

    private fun removeSearchFromCloseableView() = tabScope.launch {
        removeCloseableView(CloseableView.LOG_SEARCH)
    }


    fun loadMoreLogItems(firstVisibleItemIndex: Int) = viewModelScope.launch {
        val logState = this@RepositoryOpenViewModel.logState.value

        val numberOfCommitsDisplayed = logState
            .commitList
            .count()

        if (
            loadItemsMutex.isLocked ||
            lastIndexUsedToLoadData in firstVisibleItemIndex..numberOfCommitsDisplayed // TODO what happens if the number of commits has been somehow reduced?
        ) {
            return@launch
        }
        loadItemsMutex.withLock {
            lastIndexUsedToLoadData = firstVisibleItemIndex

            if (logState.isLoading)
                return@launch

            increaseLogCountUseCase(numberOfCommitsDisplayed + INCREMENTAL_COMMITS_LOAD)
        }
    }

    private fun setFilesChangedView(viewState: FilesViewState) = tabScope.launch {
        appSettings.setConfiguration(AppConfig.FilesChangedView(viewState))
    }

    private val refreshDiffFlow = repositoryStateRepository
        .completedTasks
        .map { tasks ->
            tasks.filter { task ->
                task is CompletedTask.Success && (
                        task.taskType is TaskType.StageFile ||
                                task.taskType is TaskType.DoCommit ||
                                task.taskType is TaskType.StageAllFiles ||
                                task.taskType is TaskType.StageHunk ||
                                task.taskType is TaskType.StageLine ||
                                task.taskType is TaskType.StageDir ||
                                task.taskType is TaskType.UnstageAllFiles ||
                                task.taskType is TaskType.UnstageFile ||
                                task.taskType is TaskType.UnstageHunk ||
                                task.taskType is TaskType.UnstageDir ||
                                task.taskType is TaskType.UnstageLine
                        )
            }
        }
        .distinctUntilChanged()

    val diffTypeFlow = settings.diffTextViewType
    val isDisplayFullFile = settings.diffDisplayFullFile

    /** "Try again" in a diff that couldn't be loaded (fork-only). */
    private val diffRetries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val diffRefreshTrigger = merge(
        repositoryStateRepository
            .refreshTriggered
            .filter { it.contains(DataToRefresh.ALL) || it.contains(DataToRefresh.STATUS) },
        diffRetries.map { emptyList() },
    )
        .onStart { emit(emptyList()) }

    /** Loads the diff again, after it couldn't be loaded (fork-only). */
    fun retryDiff() {
        diffRetries.tryEmit(Unit)
    }

    // Fork-only: the setting is read again whenever any setting is written, which would load the diff again
    val diffWhitespace: StateFlow<DiffWhitespaceMode> = settings.diffWhitespace.stateIn(DiffWhitespaceMode.DEFAULT)

    // Fork-only: the colours of the diff's versions, which each diff below is shown to before the pane gets it
    private val diffHighlightsLoader = DiffHighlightsLoader(viewModelScope, highlightTextUseCase)
    val diffHighlights: StateFlow<HighlightedVersions> = diffHighlightsLoader.versions

    val diffResult: StateFlow<ViewDiffResult?> = combine(
        diffSelected,
        refreshDiffFlow,
        diffTypeFlow.distinctUntilChanged(),
        isDisplayFullFile.distinctUntilChanged(),
        diffRefreshTrigger,
        settings.diffWhitespace.distinctUntilChanged(),
    ) { diffSelected, _, diffType, isDisplayFullFile, _, whitespace ->
        val result = if (diffSelected?.entries?.count() == 1) {
            val diff = loadDiff(diffSelected.entries.first(), diffType, isDisplayFullFile, whitespace)

            // Fork-only: Esc closes a diff that couldn't be loaded too
            if (diff is ViewDiffResult.Failed) {
                addToCloseables()
            }

            if (diff is ViewDiffResult.Loaded) {
                addToCloseables()

                // Another diff starts at its top, while a refresh of the same one, such as after staging a hunk,
                // keeps its scroll
                if (diff.diffType != lazyListStateDiffType) {
                    lazyListStateDiffType = diff.diffType
                    lazyListState.value = newLazyListState()
                } else if (whitespace != loadedWithWhitespace) {
                    // Fork-only: ignoring whitespace gives the list other rows, so the line at its top is kept, not its row
                    rowKeptAcross(lastLoadedDiff?.diffResult, lazyListState.value.firstVisibleItemIndex, diff.diffResult)
                        ?.let { row -> lazyListState.value = newLazyListState(row) }
                }

                lastLoadedDiff = diff
                loadedWithWhitespace = whitespace
            }

            diff
        } else {
            ViewDiffResult.DiffNotFound(null)
        }

        diffHighlightsLoader.show(result)
        result
    }.stateIn(initialValue = null as ViewDiffResult?)

    /**
     * Fork-only: a hunk of an Unstaged diff edited in place (`docs/fork/inline-editing.md`), which keeps the diff that it
     * started from on screen while it lasts. The field starts in the colours that the diff shows its lines in.
     */
    val hunkEdits = HunkEditController(
        scope = viewModelScope,
        diffResult = diffResult,
        write = { edit, typed -> editHunkUseCase(edit, typed) },
        syntaxOf = { hunk, edit ->
            val versions = diffHighlights.value
            EditorSyntax(
                text = edit.text,
                highlighted = highlightedTextOf(edit.lines.indices.map { versions.spansOf(hunk.newText, edit.start + it) }),
            )
        },
        onEditing = { editing ->
            if (editing) addCloseableView(CloseableView.HUNK_EDIT) else removeCloseableView(CloseableView.HUNK_EDIT)
        },
    )

    /** Fork-only: the working file edited whole, in the diff pane's place (`docs/fork/inline-editing.md`, B2). */
    val fileEdits = FileEditController(
        scope = viewModelScope,
        diffResult = diffResult,
        read = { path -> readFileForEditUseCase(path) },
        write = { edit, typed -> saveFileEditUseCase(edit, typed) },
        highlight = { path, text -> highlightTextUseCase(path, text) },
        onEditing = { editing ->
            if (editing) addCloseableView(CloseableView.FILE_EDIT) else removeCloseableView(CloseableView.FILE_EDIT)
        },
    )

    /**
     * Fork-only: opens the file of the diff shown whole, at [caretLine]. A hunk edited in place goes with it: the lines
     * typed are in the file, not saved yet, and the hunk's field closes once the file's editor shows.
     */
    fun editWholeFile(diffType: DiffType.UncommittedDiff, caretLine: Int? = null) {
        val hunk = hunkEdits.state.value?.takeIf { it.diff.diffType.filePath == diffType.filePath }

        if (hunk == null) {
            fileEdits.open(diffType, caretLine)
        } else {
            val caretInHunk = hunk.value.text.take(hunk.value.selection.end).count { it == '\n' }

            fileEdits.open(
                diffType = diffType,
                caretLine = hunk.edit.start + 1 + caretInHunk,
                carried = hunk.edit to hunk.value.text,
                onOpened = { hunkEdits.cancel() },
            )
        }
    }

    /** Fork-only: "Edit the whole file" of an Unstaged file's menu: selects it, as a click does, and opens it whole. */
    fun editWholeFile(path: String) {
        val entry = statusState.value.unstaged.firstOrNull { it.filePath == path } ?: return
        val diffType = DiffType.UncommittedDiff(entry, EntryType.UNSTAGED)

        statusViewModelExtender.selectEntry(entry)
        editWholeFile(diffType)
    }

    val isRepositoryInSafeState = repositoryState
        .map { it == RepositoryState.SAFE }

    private var diffJob: Job? = null

    /** The diff that is shown, and the whitespace mode that it was made with. */
    private var lastLoadedDiff: ViewDiffResult.Loaded? = null
    private var loadedWithWhitespace: DiffWhitespaceMode? = null

    // Fork-only: made through newLazyListState, as diffResult replaces it off the UI thread
    val lazyListState = MutableStateFlow(newLazyListState())

    /** The diff that [lazyListState] scrolls. */
    private var lazyListStateDiffType: DiffType? = null

    private suspend fun loadDiff(
        diffType: DiffType,
        diffTextType: DiffTextViewType,
        isDisplayFullFile: Boolean,
        whitespace: DiffWhitespaceMode,
    ): ViewDiffResult {
        return getDiffUseCase(diffType, diffTextType, isDisplayFullFile, whitespace)
    }

    fun stageHunk(diffEntry: DiffEntry, hunk: Hunk) = stageHunkUseCase(diffEntry, hunk)

    fun resetHunk(diffEntry: DiffEntry, hunk: Hunk) = resetHunkUseCase(diffEntry, hunk)

    fun unstageHunk(diffEntry: DiffEntry, hunk: Hunk) = unstageHunkUseCase(diffEntry, hunk)

    fun stageFile(statusEntry: StatusEntry) = statusStageUseCase(statusEntry)

    fun unstageFile(statusEntry: StatusEntry) = statusUnstageUseCase(statusEntry)

    fun cancelRunningJobs() {
        diffJob?.cancel()
    }

    fun changeTextDiffType(newDiffType: DiffTextViewType) = tabScope.launch {
        settings.setConfiguration(AppConfig.DiffTextViewType(newDiffType))
    }

    fun changeDisplayFullFile(isDisplayFullFile: Boolean) = tabScope.launch {
        settings.setConfiguration(AppConfig.DiffDisplayFullFile(isDisplayFullFile))
    }

    /** Whether the diff pane wraps long lines (fork-only). True until the setting is read, as before it existed. */
    val diffWrapLines: StateFlow<Boolean> = settings.diffWrapLines.stateIn(true)

    fun changeDiffWrapLines(wrap: Boolean) = tabScope.launch {
        settings.setConfiguration(AppConfig.DiffWrapLines(wrap))
    }

    /** Whether the diffs mark spaces, tabs and line endings (fork-only). */
    val diffShowWhitespace: StateFlow<Boolean> = settings.diffShowWhitespace.stateIn(false)

    fun changeDiffWhitespace(mode: DiffWhitespaceMode) = tabScope.launch {
        settings.setConfiguration(AppConfig.DiffWhitespace(mode))
    }

    fun changeDiffShowWhitespace(show: Boolean) = tabScope.launch {
        settings.setConfiguration(AppConfig.DiffShowWhitespace(show))
    }

    fun stageHunkLine(entry: DiffEntry, hunk: Hunk, line: Line) = stageHunkLineUseCase(entry, hunk, line)

    fun unstageHunkLine(entry: DiffEntry, hunk: Hunk, line: Line) = unstageHunkLineUseCase(entry, hunk, line)

    fun openFileWithExternalApp(path: String) {
        openFileInExternalAppUseCase(path)
    }

    /**
     * The file of the shown diff and the line to open it at (fork-only): the first line of the new version in view, for
     * an uncommitted diff, whose lines are the working tree's or the index's. A commit's lines may not be the file's
     * now, so it has none, and a deleted file is nothing to open.
     */
    fun shownDiffFile(): Pair<String, Int?>? {
        val loaded = diffResult.value as? ViewDiffResult.Loaded ?: return null
        val diffType = loaded.diffType

        if (diffType.statusType == StatusType.REMOVED) return null

        val line = if (diffType is DiffType.UncommittedDiff) {
            (loaded.diffResult as? DiffResult.TextDiff)
                ?.anchorAt(lazyListState.value.firstVisibleItemIndex)
                ?.let { it.newLine + 1 }
        } else {
            null
        }

        return diffType.filePath to line
    }

    /** ⌘E and the diff header's button: the shown diff's file, at the line in view (fork-only). */
    fun openShownDiffInEditor(isAtMenu: Boolean = false) {
        val (path, line) = shownDiffFile() ?: return

        openInEditor(path, line, isAtMenu)
    }

    fun discardHunkLine(entry: DiffEntry, hunk: Hunk, line: Line) = discardHunkLineUseCase(entry, hunk, line)

    /** Whether discarding a hunk or a line asks first. True until the setting is read, so nothing goes unasked. */
    val confirmHunkAndLineDiscards: StateFlow<Boolean> = settings.confirmHunkAndLineDiscards.stateIn(true)

    /** "Don't ask again" in the confirmation of a hunk or a line. Settings can turn it back on. */
    fun stopConfirmingHunkAndLineDiscards() = tabScope.launch {
        settings.setConfiguration(AppConfig.ConfirmHunkAndLineDiscards(false))
    }

    // Fork-only: from the working tree, as the side panel's "Open in new tab" does. The git dir gave /repo/.git/<path>
    fun openSubmodule(path: String) = onOpenSubmoduleInTab(path)

    fun addToCloseables() = tabScope.launch {
        addCloseableView(CloseableView.DIFF)
    }

    private fun removeFromCloseables() = tabScope.launch {
        removeCloseableView(CloseableView.DIFF)
    }

    fun reset() {
        cancelRunningJobs()
        removeFromCloseables()
    }

    fun clearDiff() {
        val diff = when (val state = diffResult.value) {
            is ViewDiffResult.DiffNotFound -> state.diffType
            is ViewDiffResult.Loaded -> state.diffType
            is ViewDiffResult.Loading -> state.diffType
            is ViewDiffResult.Failed -> state.diffType
            else -> null
        }

        if (diff != null) {
            when (diff) {
                is DiffType.CommitDiff -> removeSelectedDiff(setOf(diff))
                is DiffType.UncommittedDiff -> removeSelectedDiff(
                    setOf(diff),
                    diff.entryType,
                )
            }
        }
    }

    fun removeSelectedDiff(selectedToRemove: Set<DiffType.CommitDiff>) {
        val diffSelected = diffSelected.value

        if (diffSelected is DiffSelected.CommitedChanges) {
            val newDiffSelected = diffSelected.copy(items = diffSelected.items - selectedToRemove)
            this.diffSelected.value = newDiffSelected
        }
    }

    fun removeSelectedDiff(selectedToRemove: Set<DiffType.UncommittedDiff>, entryType: EntryType) {
        val diffSelected = diffSelected.value

        if (diffSelected is DiffSelected.UncommittedChanges && diffSelected.entryType == entryType) {
            val newDiffSelected = diffSelected.copy(items = diffSelected.items - selectedToRemove)
            this.diffSelected.value = newDiffSelected
        }
    }

    fun openFileInFolder(folderPath: String?) = viewModelScope.launch {
        if (folderPath != null) {
            val worktreeDir = getWorktreeUseCase().okOrNull() ?: return@launch
            val file = File(worktreeDir + File.separator + folderPath)
            file.openFileInFolder()
        }
    }
}


sealed interface BlameState {
    data class Loading(val filePath: String) : BlameState

    /** [highlighted]: the file's colours (fork-only), null while it's coloured or when nothing colours it. */
    data class Loaded(
        val filePath: String,
        val blameResult: BlameResult,
        val isMinimized: Boolean = false,
        val highlighted: HighlightedText? = null,
    ) : BlameState

    data object None : BlameState
}


fun <T> Flow<T>.mutableStateIn(scope: CoroutineScope, initialValue: T): MutableStateFlow<T> {
    val state = MutableStateFlow(initialValue)
    scope.launch {
        this@mutableStateIn.collect {
            state.value = it
        }
    }

    return state
}