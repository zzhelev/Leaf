package dev.app.leaf.domain.models

import dev.app.leaf.domain.models.ui.LinesHeightType
import dev.app.leaf.domain.sorting.FilesViewState
import dev.app.leaf.domain.sorting.RefPanelSettings

sealed interface AppConfig {
    /** Fork-only since 2026-11-08: on top of the screen's own scale. See [dev.app.leaf.domain.models.ui.UiScale]. */
    data class ScaleUi(val value: Float?) : AppConfig

    /**
     * The size of the main text in points, which every text follows (fork-only). See
     * [dev.app.leaf.domain.models.ui.TextSize].
     */
    data class TextSize(val value: Int) : AppConfig

    /**
     * Whether Leaf draws the window's frame on Linux, with the tabs in its title bar, as on macOS and Windows (fork-only,
     * `docs/fork/window-chrome.md`). Read when Leaf starts.
     */
    data class LinuxTitleBar(val value: Boolean) : AppConfig

    /** Whether the toolbar's buttons show their names next to their icons, on by default (fork-only). */
    data class ToolbarLabels(val value: Boolean) : AppConfig

    /** Fork-only: whether Leaf downloads a new release once it finds one (docs/fork/auto-update.md, D3). */
    data class DownloadUpdatesInBackground(val value: Boolean) : AppConfig

    /** The font of everything but code, Inter by default (fork-only). See [dev.app.leaf.domain.models.ui.FontSettings]. */
    data class InterfaceFont(val value: dev.app.leaf.domain.models.ui.InterfaceFont) : AppConfig

    /** An installed font's family name for code, or null for the bundled Noto Sans Mono (fork-only). */
    data class CodeFont(val value: String?) : AppConfig

    /** Whether a code font may join `!=`, `->` and the like into one sign, off by default (fork-only). */
    data class CodeLigatures(val value: Boolean) : AppConfig
    data class LinesHeight(val value: LinesHeightType?) : AppConfig
    data class PullWithRebase(val value: Boolean) : AppConfig
    data class PushWithLease(val value: Boolean) : AppConfig
    data class FastForwardMerge(val value: Boolean) : AppConfig
    data class AutoStashOnMerge(val value: Boolean) : AppConfig
    data class DateFormatUseDefault(val value: Boolean) : AppConfig
    data class DateFormatCustomFormat(val value: String) : AppConfig
    data class DateFormatIs24h(val value: Boolean) : AppConfig
    data class DateFormatUseRelative(val value: Boolean) : AppConfig
    data class CloneDefaultDirectory(val value: String) : AppConfig
    data class CacheCredentialsInMemory(val value: Boolean) : AppConfig
    data class AvatarProvider(val value: AvatarProviderType) : AppConfig
    data class Theme(val value: dev.app.leaf.domain.models.ui.Theme) : AppConfig

    /**
     * The style that draws Leaf (fork-only, `docs/fork/custom-styles.md`): a built-in style's id or the name of a style's
     * file, stored as `accent_style`, where Leaf kept its look's name before styles could be made.
     */
    data class Style(val id: String) : AppConfig

    /** Whose colours code is drawn in, as `code_colours` (fork-only, `docs/fork/syntax-highlighting.md`, 4.5). */
    data class CodeColours(val value: dev.app.leaf.domain.styles.CodeColours) : AppConfig

    data class SwapStatusPanes(val value: Boolean) : AppConfig

    /** Whether discarding a hunk or a line in the diff asks first. Discarding files always asks. */
    data class ConfirmHunkAndLineDiscards(val value: Boolean) : AppConfig

    data class DiffDisplayFullFile(val value: Boolean) : AppConfig
    data class DiffTextViewType(val value: dev.app.leaf.domain.models.DiffTextViewType) : AppConfig
    data class TerminalPath(val value: String) : AppConfig

    /** The editor that opens files, see [dev.app.leaf.domain.editor.EditorSettings.editor] (fork-only). */
    data class Editor(val id: String?) : AppConfig

    /** The command of the user's own editor, see [dev.app.leaf.domain.editor.customEditorCommand] (fork-only). */
    data class EditorCommand(val command: String) : AppConfig

    /** How a file in a linked worktree opens (fork-only). */
    data class EditorLinkedWorktree(val value: dev.app.leaf.domain.editor.LinkedWorktreeOpening) : AppConfig

    /** The editors chosen for one repository, by its common git dir's real path (fork-only). */
    data class RepositoryEditors(val editors: Map<String, String>) : AppConfig
    data class GitExecutablePath(val value: String) : AppConfig
    data class RemoteOperationsWithGit(val value: Boolean) : AppConfig
    data class RefPanel(val value: RefPanelSettings) : AppConfig
    data class FilesChangedView(val value: FilesViewState) : AppConfig
    data class LogColumns(val value: LogColumnsSettings) : AppConfig

    /** Seconds between two refreshes of the worktree list while it's shown, 0 for none. See [WorktreesRefreshIntervals]. */
    data class WorktreesRefreshInterval(val seconds: Int) : AppConfig

    /** Days without a change after which a worktree shows as idle, 0 for never. See [WorktreesUntouchedDays]. */
    data class WorktreesUntouchedDays(val days: Int) : AppConfig

    /** The user's rules for labelling worktrees, tried in this order before the built-in ones. */
    data class WorktreeLabels(val rules: List<WorktreeLabelRule>) : AppConfig

    /** What double-clicking a conflicted file and the banner's Resolve conflicts open (fork-only). */
    data class ConflictOpener(val value: dev.app.leaf.domain.models.ConflictOpener) : AppConfig

    /** How the built-in resolver lays out the sides and the result (fork-only). */
    data class ConflictResolverLayout(val value: dev.app.leaf.domain.models.ConflictResolverLayout) : AppConfig

    /** Whether the built-in resolver wraps long lines, or keeps each on one row and scrolls sideways (fork-only). */
    data class ConflictResolverWrapLines(val value: Boolean) : AppConfig

    /** Whether the diff pane wraps long lines, or keeps each on one row and scrolls sideways (fork-only). */
    data class DiffWrapLines(val value: Boolean) : AppConfig

    /** Whether the log stays above an open diff, or the diff takes the whole centre pane (fork-only). */
    data class DiffKeepsLog(val value: Boolean) : AppConfig

    /** Whether the commit field counts a long subject and tints what goes past 72 characters (fork-only). */
    data class CommitSubjectLengthHint(val value: Boolean) : AppConfig

    /** When the commit field suggests Conventional Commits types and scopes (fork-only). */
    data class ConventionalCommitsSuggestions(
        val value: dev.app.leaf.domain.commitmessage.ConventionalCommitsMode,
    ) : AppConfig

    /** The column of the commit field's ruler, 0 for none (fork-only). See [dev.app.leaf.domain.commitmessage.CommitMessageRuler]. */
    data class CommitMessageRuler(val column: Int) : AppConfig

    /** Whether the diffs ignore whitespace when they compare two versions of a file (fork-only). */
    data class DiffWhitespace(val value: DiffWhitespaceMode) : AppConfig

    /** Whether the diffs mark spaces, tabs and line endings (fork-only). */
    data class DiffShowWhitespace(val value: Boolean) : AppConfig
}