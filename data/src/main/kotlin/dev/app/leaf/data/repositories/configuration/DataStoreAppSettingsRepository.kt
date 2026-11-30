package dev.app.leaf.data.repositories.configuration

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import dev.app.leaf.common.OS
import dev.app.leaf.common.currentOs
import dev.app.leaf.common.storage.AppStorage
import dev.app.leaf.common.systemSeparator
import dev.app.leaf.data.UserSettingsDataStore
import dev.app.leaf.data.repositories.configuration.mappers.AvatarProviderMapper
import dev.app.leaf.data.repositories.configuration.mappers.LinesHeightMapper
import dev.app.leaf.data.repositories.configuration.mappers.TextDiffViewTypeMapper
import dev.app.leaf.data.repositories.configuration.mappers.ThemeMapper
import dev.app.leaf.domain.commitmessage.ConventionalCommitsMode
import dev.app.leaf.domain.editor.RepositoryEditorsCodec
import dev.app.leaf.domain.models.AppConfig
import dev.app.leaf.domain.models.CenterSplitSizes
import dev.app.leaf.domain.models.CommitChangesSectionSizes
import dev.app.leaf.domain.models.ConflictOpener
import dev.app.leaf.domain.models.ConflictResolverLayout
import dev.app.leaf.domain.models.DiffWhitespaceMode
import dev.app.leaf.domain.styles.CodeColours
import dev.app.leaf.domain.models.LogColumnsCodec
import dev.app.leaf.domain.models.WorktreeLabelRulesCodec
import dev.app.leaf.domain.models.StatusSectionFolds
import dev.app.leaf.domain.models.StatusSectionSizes
import dev.app.leaf.domain.models.ui.InterfaceFont
import dev.app.leaf.domain.models.ui.codeFontName
import dev.app.leaf.domain.repositories.AppSettingsRepository
import dev.app.leaf.domain.sorting.SortSettingsCodec
import dev.app.leaf.domain.window.SavedWindow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import java.util.prefs.Preferences as LegacyPreferences

private const val PREF_LATEST_REPOSITORIES_TABS_OPENED = "latestRepositoriesTabsOpened"
private const val PREF_LATEST_REPOSITORY_TAB_SELECTED = "latestRepositoryTabSelected"
private const val PREF_LATEST_REPOSITORIES_TABS_LOOKS = "latestRepositoriesTabsLooks"
private const val PREF_LAST_OPENED_REPOSITORIES_PATH = "lastOpenedRepositoriesList"
private const val PREF_FIRST_PANE_WIDTH = "firstPaneWidth"
private const val PREF_THIRD_PANE_WIDTH = "thirdPaneWidth"
private const val PREF_STATUS_STAGED_SHARE = "statusStagedShare"
private const val PREF_CENTER_LOG_SHARE = "centerLogShare"
private const val PREF_BRANCHES_PANE_FOLDED = "branchesPaneFolded"
private const val PREF_CHANGES_PANE_FOLDED = "changesPaneFolded"
private const val PREF_STATUS_COMMIT_FIELD_HEIGHT = "statusCommitFieldHeight"
private const val PREF_STATUS_STAGED_FOLDED = "statusStagedFolded"
private const val PREF_STATUS_UNSTAGED_FOLDED = "statusUnstagedFolded"
private const val PREF_STATUS_COMMIT_MESSAGE_FOLDED = "statusCommitMessageFolded"
private const val PREF_COMMIT_MESSAGE_HEIGHT = "commitMessageHeight"
private const val DEFAULT_FIRST_PANE_WIDTH = 220f
private const val DEFAULT_THIRD_PANE_WIDTH = 330f

private val textSizePreference get() = intPreferencesKey("text_size")
private val linuxTitleBarPreference get() = booleanPreferencesKey("linux_title_bar")
private val toolbarLabelsPreference get() = booleanPreferencesKey("toolbar_labels")
private val downloadUpdatesInBackgroundPreference get() = booleanPreferencesKey("download_updates_in_background")
private val interfaceFontPreference get() = stringPreferencesKey("interface_font")
private val codeFontPreference get() = stringPreferencesKey("code_font")
private val codeLigaturesPreference get() = booleanPreferencesKey("code_ligatures")
private val themePreference get() = stringPreferencesKey("theme")
private val accentStylePreference get() = stringPreferencesKey("accent_style")
private val codeColoursPreference get() = stringPreferencesKey("code_colours")
private val linesHeightPreference get() = stringPreferencesKey("lines_height")
private val swapStatusPanesPreference get() = booleanPreferencesKey("swap_status_panes")
private val confirmHunkAndLineDiscardsPreference get() = booleanPreferencesKey("confirm_hunk_and_line_discards")
private val diffDisplayFullFilePreference get() = booleanPreferencesKey("diff_display_full_file")
private val diffTextViewTypePreference get() = stringPreferencesKey("diff_text_view")
private val showChangesAsTreePreference get() = booleanPreferencesKey("show_changes_as_tree")
private val refPanelSettingsPreference get() = stringPreferencesKey("side_panel_sort")
private val filesChangedViewPreference get() = stringPreferencesKey("files_changed_view")
private val logColumnsPreference get() = stringPreferencesKey("log_columns")

private val dateFormatUseDefaultPreference get() = booleanPreferencesKey("date_format_use_default")
private val dateFormatCustomFormatPreference get() = stringPreferencesKey("date_format_custom_format")
private val dateFormatIs24hPreference get() = booleanPreferencesKey("date_format_is_24h")
private val dateFormatUseRelativePreference get() = booleanPreferencesKey("date_format_use_relative")

private val avatarProviderPreference get() = stringPreferencesKey("avatar_provider")

private val fastForwardMergePreference get() = booleanPreferencesKey("fast_forward_merge")
private val autoStashOnMergePreference get() = booleanPreferencesKey("auto_stash_on_merge")
private val pullWithRebasePreference get() = booleanPreferencesKey("pull_with_rebase")
private val pushWithLeasePreference get() = booleanPreferencesKey("push_with_lease")
private val cloneDefaultDirectoryPreference get() = stringPreferencesKey("clone_default_directory")
private val gitExecutablePathPreference get() = stringPreferencesKey("git_executable_path")
private val remoteOperationsWithGitPreference get() = booleanPreferencesKey("remote_operations_with_git")
private val worktreesRefreshIntervalPreference get() = intPreferencesKey("worktrees_refresh_interval")
private val worktreeLabelsPreference get() = stringPreferencesKey("worktree_labels")
private val worktreesUntouchedDaysPreference get() = intPreferencesKey("worktrees_untouched_days")
private val conflictOpenerPreference get() = stringPreferencesKey("conflict_opener")
private val conflictResolverLayoutPreference get() = stringPreferencesKey("conflict_resolver_layout")
private val conflictResolverWrapLinesPreference get() = booleanPreferencesKey("conflict_resolver_wrap_lines")
private val diffWrapLinesPreference get() = booleanPreferencesKey("diff_wrap_lines")
private val diffKeepsLogPreference get() = booleanPreferencesKey("diff_keeps_log")
private val commitSubjectLengthHintPreference get() = booleanPreferencesKey("commit_subject_length_hint")
private val conventionalCommitsSuggestionsPreference get() = stringPreferencesKey("conventional_commits_suggestions")
private val commitMessageRulerPreference get() = intPreferencesKey("commit_message_ruler")

private val diffWhitespacePreference get() = stringPreferencesKey("diff_whitespace")
private val diffShowWhitespacePreference get() = booleanPreferencesKey("diff_show_whitespace")

private val cacheCredentialsPreference get() = booleanPreferencesKey("cache_credentials_in_memory")
private val terminalPathPreference get() = stringPreferencesKey("terminal_path")

// Fork-only: Settings › Editor
private val editorPreference get() = stringPreferencesKey("editor")
private val editorCommandPreference get() = stringPreferencesKey("editor_command")
private val editorLinkedWorktreePreference get() = stringPreferencesKey("editor_linked_worktree")
private val repositoryEditorsPreference get() = stringPreferencesKey("repository_editors")

operator fun <T> Flow<Preferences>.get(key: Preferences.Key<T>): Flow<T?> {
    return this.map { it[key] }
}

suspend fun <T> DataStore<Preferences>.setValue(key: Preferences.Key<T>, value: T?) {
    this.updateData {
        it.toMutablePreferences().also { preferences ->
            if (value == null) {
                preferences.remove(key)
            } else {
                preferences[key] = value
            }
        }
    }
}

class DataStoreAppSettingsRepository @Inject constructor(
    private val userSettingsDataStore: UserSettingsDataStore,
    private val themeMapper: ThemeMapper,
    private val linesHeightMapper: LinesHeightMapper,
    private val avatarProviderMapper: AvatarProviderMapper,
    private val textDiffViewTypeMapper: TextDiffViewTypeMapper,
) : AppSettingsRepository {
    private val preferences = userSettingsDataStore.preferences

    // UI
    /** Fork-only since 2026-11-08: on top of the screen's own scale (`relative_scale`; `AbsoluteScaleMigration`). */
    override val scaleUi = preferences.data[relativeScalePreference]

    /** Fork-only: the size of the main text in points. */
    override val textSize get() = preferences.data[textSizePreference]

    /** Fork-only: whether Leaf draws the window's frame on Linux. */
    override val linuxTitleBar get() = preferences.data[linuxTitleBarPreference]
    override val toolbarLabels get() = preferences.data[toolbarLabelsPreference]
    override val downloadUpdatesInBackground get() = preferences.data[downloadUpdatesInBackgroundPreference]

    /** Fork-only: the fonts. A value that this version doesn't know reads as no choice. */
    override val interfaceFont get() = preferences.data[interfaceFontPreference].map(InterfaceFont::fromKey)
    override val codeFont get() = preferences.data[codeFontPreference]
    override val codeLigatures get() = preferences.data[codeLigaturesPreference]

    override val theme = preferences.data[themePreference].map { themeMapper.toDomain(it) }

    /** Fork-only: the selected style's id, under the key that held the look's name before styles could be made. */
    override val styleId get() = preferences.data[accentStylePreference]

    /** Fork-only: a value this version doesn't know reads as no choice, so a choice added later can't stop Leaf. */
    override val codeColours get() = preferences.data[codeColoursPreference].map(CodeColours::fromKey)

    override val linesHeightType =
        preferences.data[linesHeightPreference].map { linesHeightMapper.toDomain(it) }

    override val dateFormatUseDefault get() = preferences.data[dateFormatUseDefaultPreference]
    override val dateFormatCustomFormat get() = preferences.data[dateFormatCustomFormatPreference]
    override val dateFormatIs24h get() = preferences.data[dateFormatIs24hPreference]
    override val dateFormatUseRelative get() = preferences.data[dateFormatUseRelativePreference]

    override val avatarProvider get() = preferences.data[avatarProviderPreference].map { avatarProviderMapper.toDomain(it) }
    override val swapStatusPanes get() = preferences.data[swapStatusPanesPreference]
    override val confirmHunkAndLineDiscards get() = preferences.data[confirmHunkAndLineDiscardsPreference]
    override val showChangesAsTree get() = preferences.data[showChangesAsTreePreference]
    override val diffDisplayFullFile get() = preferences.data[diffDisplayFullFilePreference]
    override val diffTextViewType get() = preferences.data[diffTextViewTypePreference].map { textDiffViewTypeMapper.toDomain(it) }
    override val refPanelSettings get() = preferences.data[refPanelSettingsPreference]
        .map { it?.let(SortSettingsCodec::decodeRefPanelSettings) }
    override val filesChangedView get() = preferences.data[filesChangedViewPreference]
        .map { it?.let(SortSettingsCodec::decodeFilesViewState) }
    override val logColumns get() = preferences.data[logColumnsPreference]
        .map { it?.let(LogColumnsCodec::decode) }

    // Git
    override val pullWithRebase get() = preferences.data[pullWithRebasePreference]
    override val pushWithLease get() = preferences.data[pushWithLeasePreference]
    override val fastForwardMerge get() = preferences.data[fastForwardMergePreference]
    override val autoStashOnMerge get() = preferences.data[autoStashOnMergePreference]
    override val cloneDefaultDirectory get() = preferences.data[cloneDefaultDirectoryPreference]
    override val gitExecutablePath get() = preferences.data[gitExecutablePathPreference]
    override val remoteOperationsWithGit get() = preferences.data[remoteOperationsWithGitPreference]
    override val worktreesRefreshInterval get() = preferences.data[worktreesRefreshIntervalPreference]
    override val worktreesUntouchedDays get() = preferences.data[worktreesUntouchedDaysPreference]
    override val worktreeLabels
        get() = preferences.data[worktreeLabelsPreference].map { it?.let(WorktreeLabelRulesCodec::decode) }

    /** Stored as the value's name in lower case. A name that this version doesn't know reads as unset. */
    override val conflictOpener
        get() = preferences.data[conflictOpenerPreference].map { stored ->
            ConflictOpener.entries.firstOrNull { it.name.lowercase() == stored }
        }

    /** Stored as the value's name in lower case, as [conflictOpener] is. */
    override val conflictResolverLayout
        get() = preferences.data[conflictResolverLayoutPreference].map { stored ->
            ConflictResolverLayout.entries.firstOrNull { it.name.lowercase() == stored }
        }
    override val conflictResolverWrapLines get() = preferences.data[conflictResolverWrapLinesPreference]
    override val diffWrapLines get() = preferences.data[diffWrapLinesPreference]
    override val diffKeepsLog get() = preferences.data[diffKeepsLogPreference]
    override val commitSubjectLengthHint get() = preferences.data[commitSubjectLengthHintPreference]
    override val commitMessageRuler get() = preferences.data[commitMessageRulerPreference]

    /** Stored as the value's name in lower case, as [conflictOpener] is. An unknown value reads as no choice. */
    override val conventionalCommitsSuggestions
        get() = preferences.data[conventionalCommitsSuggestionsPreference].map { stored ->
            ConventionalCommitsMode.entries.firstOrNull { it.name.lowercase() == stored }
        }

    /** Stored as the mode's name in lower case. A name that this version doesn't know reads as the default. */
    override val diffWhitespace
        get() = preferences.data[diffWhitespacePreference].map { stored ->
            stored?.let(DiffWhitespaceMode::fromStored)
        }
    override val diffShowWhitespace get() = preferences.data[diffShowWhitespacePreference]


    // Network
    override val cacheCredentialsInMemory get() = preferences.data[cacheCredentialsPreference]

    // Tools
    override val terminalPath get() = preferences.data[terminalPathPreference]

    override val editor get() = preferences.data[editorPreference]
    override val editorCommand get() = preferences.data[editorCommandPreference]
    override val editorLinkedWorktree get() = preferences.data[editorLinkedWorktreePreference]
    override val repositoryEditors
        get() = preferences.data[repositoryEditorsPreference].map { it?.let(RepositoryEditorsCodec::decode) }

    override suspend fun setConfiguration(appConfig: AppConfig) {
        preferences.apply {
            when (appConfig) {
                is AppConfig.AutoStashOnMerge -> setValue(autoStashOnMergePreference, appConfig.value)
                is AppConfig.CloneDefaultDirectory -> setValue(cloneDefaultDirectoryPreference, appConfig.value)
                is AppConfig.GitExecutablePath -> setValue(gitExecutablePathPreference, appConfig.value)
                is AppConfig.RemoteOperationsWithGit -> setValue(remoteOperationsWithGitPreference, appConfig.value)
                is AppConfig.WorktreesRefreshInterval ->
                    setValue(worktreesRefreshIntervalPreference, appConfig.seconds)
                is AppConfig.WorktreesUntouchedDays ->
                    setValue(worktreesUntouchedDaysPreference, appConfig.days)
                is AppConfig.WorktreeLabels ->
                    setValue(worktreeLabelsPreference, WorktreeLabelRulesCodec.encode(appConfig.rules))
                is AppConfig.ConflictOpener -> setValue(conflictOpenerPreference, appConfig.value.name.lowercase())
                is AppConfig.ConflictResolverLayout ->
                    setValue(conflictResolverLayoutPreference, appConfig.value.name.lowercase())
                is AppConfig.ConflictResolverWrapLines -> setValue(conflictResolverWrapLinesPreference, appConfig.value)
                is AppConfig.DiffWrapLines -> setValue(diffWrapLinesPreference, appConfig.value)
                is AppConfig.DiffKeepsLog -> setValue(diffKeepsLogPreference, appConfig.value)
                is AppConfig.CommitSubjectLengthHint -> setValue(commitSubjectLengthHintPreference, appConfig.value)
                is AppConfig.CommitMessageRuler -> setValue(commitMessageRulerPreference, appConfig.column)
                is AppConfig.ConventionalCommitsSuggestions ->
                    setValue(conventionalCommitsSuggestionsPreference, appConfig.value.name.lowercase())
                is AppConfig.DiffWhitespace -> setValue(diffWhitespacePreference, appConfig.value.name.lowercase())
                is AppConfig.DiffShowWhitespace -> setValue(diffShowWhitespacePreference, appConfig.value)
                is AppConfig.DateFormatCustomFormat -> setValue(dateFormatCustomFormatPreference, appConfig.value)
                is AppConfig.DateFormatIs24h -> setValue(dateFormatIs24hPreference, appConfig.value)
                is AppConfig.DateFormatUseDefault -> setValue(dateFormatUseDefaultPreference, appConfig.value)
                is AppConfig.DateFormatUseRelative -> setValue(dateFormatUseRelativePreference, appConfig.value)
                is AppConfig.FastForwardMerge -> setValue(fastForwardMergePreference, appConfig.value)
                is AppConfig.LinesHeight -> setValue(linesHeightPreference, linesHeightMapper.toData(appConfig.value))
                is AppConfig.PullWithRebase -> setValue(pullWithRebasePreference, appConfig.value)
                is AppConfig.PushWithLease -> setValue(pushWithLeasePreference, appConfig.value)
                is AppConfig.ScaleUi -> setValue(relativeScalePreference, appConfig.value)
                is AppConfig.TextSize -> setValue(textSizePreference, appConfig.value)
                is AppConfig.LinuxTitleBar -> setValue(linuxTitleBarPreference, appConfig.value)
                is AppConfig.ToolbarLabels -> setValue(toolbarLabelsPreference, appConfig.value)
                is AppConfig.DownloadUpdatesInBackground -> setValue(downloadUpdatesInBackgroundPreference, appConfig.value)
                is AppConfig.InterfaceFont -> setValue(interfaceFontPreference, appConfig.value.key)
                // The bundled font is no key, so that a later default applies
                is AppConfig.CodeFont -> setValue(codeFontPreference, codeFontName(appConfig.value))
                is AppConfig.CodeLigatures -> setValue(codeLigaturesPreference, appConfig.value)
                is AppConfig.CacheCredentialsInMemory -> setValue(cacheCredentialsPreference, appConfig.value)
                is AppConfig.AvatarProvider -> setValue(
                    avatarProviderPreference,
                    avatarProviderMapper.toData(appConfig.value)
                )

                is AppConfig.Theme -> setValue(themePreference, themeMapper.toData(appConfig.value))
                is AppConfig.Style -> setValue(accentStylePreference, appConfig.id)
                is AppConfig.CodeColours -> setValue(codeColoursPreference, appConfig.value.key)
                is AppConfig.SwapStatusPanes -> setValue(swapStatusPanesPreference, appConfig.value)
                is AppConfig.ConfirmHunkAndLineDiscards ->
                    setValue(confirmHunkAndLineDiscardsPreference, appConfig.value)
                is AppConfig.DiffDisplayFullFile -> setValue(diffDisplayFullFilePreference, appConfig.value)
                is AppConfig.DiffTextViewType -> setValue(diffTextViewTypePreference, textDiffViewTypeMapper.toData(appConfig.value))
                is AppConfig.TerminalPath -> setValue(terminalPathPreference, appConfig.value)
                // No editor chosen is no key
                is AppConfig.Editor -> setValue(editorPreference, appConfig.id?.takeIf { it.isNotBlank() })
                is AppConfig.EditorCommand -> setValue(editorCommandPreference, appConfig.command)
                is AppConfig.EditorLinkedWorktree ->
                    setValue(editorLinkedWorktreePreference, appConfig.value.storedName)
                is AppConfig.RepositoryEditors ->
                    setValue(repositoryEditorsPreference, RepositoryEditorsCodec.encode(appConfig.editors))
                is AppConfig.RefPanel -> setValue(
                    refPanelSettingsPreference,
                    SortSettingsCodec.encodeRefPanelSettings(appConfig.value)
                )

                is AppConfig.FilesChangedView -> setValue(
                    filesChangedViewPreference,
                    SortSettingsCodec.encodeFilesViewState(appConfig.value)
                )

                is AppConfig.LogColumns -> setValue(logColumnsPreference, LogColumnsCodec.encode(appConfig.value))
            }
        }
    }

    private val preferencesLegacy: LegacyPreferences =
        LegacyPreferences.userRoot().node(AppStorage.current.preferencesNode)

    override var latestTabsOpened: String
        get() = preferencesLegacy.get(PREF_LATEST_REPOSITORIES_TABS_OPENED, "")
        set(value) {
            preferencesLegacy.put(PREF_LATEST_REPOSITORIES_TABS_OPENED, value)
        }

    override var latestTabsLooks: String
        get() = preferencesLegacy.get(PREF_LATEST_REPOSITORIES_TABS_LOOKS, "")
        set(value) {
            preferencesLegacy.put(PREF_LATEST_REPOSITORIES_TABS_LOOKS, value)
        }

    override var latestRepositoryTabSelected: Int
        get() = preferencesLegacy.getInt(PREF_LATEST_REPOSITORY_TAB_SELECTED, -1)
        set(value) {
            preferencesLegacy.putInt(PREF_LATEST_REPOSITORY_TAB_SELECTED, value)
        }

    override var latestOpenedRepositoriesPath: String
        get() = preferencesLegacy.get(PREF_LAST_OPENED_REPOSITORIES_PATH, "")
        set(value) {
            preferencesLegacy.put(PREF_LAST_OPENED_REPOSITORIES_PATH, value)
        }

    override var firstPaneWidth: Float
        get() {
            return preferencesLegacy.getFloat(PREF_FIRST_PANE_WIDTH, DEFAULT_FIRST_PANE_WIDTH)
        }
        set(value) {
            preferencesLegacy.putFloat(PREF_FIRST_PANE_WIDTH, value)
        }

    override var thirdPaneWidth: Float
        get() {
            return preferencesLegacy.getFloat(PREF_THIRD_PANE_WIDTH, DEFAULT_THIRD_PANE_WIDTH)
        }
        set(value) {
            preferencesLegacy.putFloat(PREF_THIRD_PANE_WIDTH, value)
        }

    override var statusSectionSizes: StatusSectionSizes
        get() {
            val defaults = StatusSectionSizes()

            return StatusSectionSizes(
                stagedShare = preferencesLegacy.getFloat(PREF_STATUS_STAGED_SHARE, defaults.stagedShare),
                commitFieldHeight = preferencesLegacy.getFloat(PREF_STATUS_COMMIT_FIELD_HEIGHT, defaults.commitFieldHeight),
                // Fork-only
                folds = StatusSectionFolds(
                    staged = preferencesLegacy.getBoolean(PREF_STATUS_STAGED_FOLDED, false),
                    unstaged = preferencesLegacy.getBoolean(PREF_STATUS_UNSTAGED_FOLDED, false),
                    commitMessage = preferencesLegacy.getBoolean(PREF_STATUS_COMMIT_MESSAGE_FOLDED, false),
                ),
            ).orDefaults()
        }
        set(value) {
            preferencesLegacy.putFloat(PREF_STATUS_STAGED_SHARE, value.stagedShare)
            preferencesLegacy.putFloat(PREF_STATUS_COMMIT_FIELD_HEIGHT, value.commitFieldHeight)
            preferencesLegacy.putBoolean(PREF_STATUS_STAGED_FOLDED, value.folds.staged)
            preferencesLegacy.putBoolean(PREF_STATUS_UNSTAGED_FOLDED, value.folds.unstaged)
            preferencesLegacy.putBoolean(PREF_STATUS_COMMIT_MESSAGE_FOLDED, value.folds.commitMessage)
        }

    override var centerSplitSizes: CenterSplitSizes
        get() = CenterSplitSizes(
            logShare = preferencesLegacy.getFloat(PREF_CENTER_LOG_SHARE, CenterSplitSizes().logShare),
        ).orDefaults()
        set(value) {
            preferencesLegacy.putFloat(PREF_CENTER_LOG_SHARE, value.logShare)
        }

    override var branchesPaneFolded: Boolean
        get() = preferencesLegacy.getBoolean(PREF_BRANCHES_PANE_FOLDED, false)
        set(value) {
            preferencesLegacy.putBoolean(PREF_BRANCHES_PANE_FOLDED, value)
        }

    override var changesPaneFolded: Boolean
        get() = preferencesLegacy.getBoolean(PREF_CHANGES_PANE_FOLDED, false)
        set(value) {
            preferencesLegacy.putBoolean(PREF_CHANGES_PANE_FOLDED, value)
        }

    override var commitChangesSectionSizes: CommitChangesSectionSizes
        get() {
            val defaults = CommitChangesSectionSizes()

            return CommitChangesSectionSizes(
                messageHeight = preferencesLegacy.getFloat(PREF_COMMIT_MESSAGE_HEIGHT, defaults.messageHeight),
            ).orDefaults()
        }
        set(value) {
            preferencesLegacy.putFloat(PREF_COMMIT_MESSAGE_HEIGHT, value.messageHeight)
        }

    // Fork-only
    override var savedWindow: SavedWindow?
        get() = preferencesLegacy.readSavedWindow()
        set(value) {
            preferencesLegacy.writeSavedWindow(value)
        }
}

fun initPreferencesPath() {
    if (currentOs == OS.LINUX) {
        val xdgConfigHome: String? = System.getenv("XDG_CONFIG_HOME")

        val settingsPath = if (xdgConfigHome.isNullOrBlank()) {
            val home = System.getProperty("user.home").orEmpty()
            "$home/.config/${AppStorage.current.directoryName}"
        } else {
            "$xdgConfigHome/${AppStorage.current.directoryName}"
        }

        System.setProperty("java.util.prefs.userRoot", settingsPath)
    }
}

/** The settings file, stored as JSON by [JsonPreferencesSerializer]. */
fun getPreferencesPath(): String = getSettingsDirectory() + systemSeparator + "user_prefs.json"

/** DataStore's protobuf settings file from before the JSON format. [ProtobufPreferencesMigration] moves it over. */
fun getProtobufPreferencesPath(): String = getSettingsDirectory() + systemSeparator + "user_prefs.preferences_pb"

// TODO verify this after refactor. Are the paths for mac and windows correct?
private fun getSettingsDirectory(): String {
    val home = System.getProperty("user.home").orEmpty()

    return when (currentOs) {
        OS.LINUX -> {
            val xdgConfigHome: String? = System.getenv("XDG_CONFIG_HOME")

            val settingsPath = if (xdgConfigHome.isNullOrBlank()) {
                "$home/.config/${AppStorage.current.directoryName}"
            } else {
                "$xdgConfigHome/${AppStorage.current.directoryName}"
            }

            settingsPath
        }

        OS.MAC -> {
            "$home/Library/Application Support/${AppStorage.current.directoryName}"
        }

        else -> {
            System.getProperty("java.util.prefs.userRoot") ?: "$home$systemSeparator${AppStorage.current.directoryName}"
        }
    }
}