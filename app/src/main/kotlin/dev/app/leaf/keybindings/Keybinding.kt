@file:OptIn(ExperimentalComposeUiApi::class)

package dev.app.leaf.keybindings

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.*
import dev.app.leaf.common.OS
import dev.app.leaf.common.currentOs

data class Keybinding(
    val alt: Boolean = false,
    val control: Boolean = false,
    val meta: Boolean = false,
    val shift: Boolean = false,
    val key: Key,
)

enum class KeybindingOption {
    REFRESH,

    /**
     * Used mostly for dialogs with a single input field
     */
    SIMPLE_ACCEPT,

    /**
     * Used in the log search to go back one result, as SIMPLE_ACCEPT goes forward one
     */
    SEARCH_PREVIOUS_RESULT,

    /**
     * Used to accept multi-line text field like the commit message
     */
    TEXT_ACCEPT,

    /**
     * Used to close dialogs or components
     */
    EXIT,

    /**
     * Used to go up in lists
     */
    UP,

    /**
     * Used to go down in lists
     */
    DOWN,

    /**
     * Used to pull in current repository
     */
    PULL,

    /**
     * Used to push in current repository
     */
    PUSH,

    /**
     * Used to fetch every remote, as the toolbar's Fetch does (fork-only). Shift with Pull's key, as Pop is with Stash's.
     */
    FETCH,

    /**
     * Used to show branch creation dialog
     */
    BRANCH_CREATE,

    /**
     * Used to stash workspace changes
     */
    STASH,

    /**
     * Used to pop stash changes to workspace
     */
    STASH_POP,

    /**
     * Used to open a repository
     */
    OPEN_REPOSITORY,

    /**
     * Used to open a new tab
     */
    OPEN_NEW_TAB,

    /**
     * Used to close current tab
     */
    CLOSE_CURRENT_TAB,

    /**
     * Used to change current tab to the one in the left
     */
    CHANGE_CURRENT_TAB_LEFT,

    /**
     * Used to change current tab to the one in the right
     */
    CHANGE_CURRENT_TAB_RIGHT,

    /**
     * Used to open the settings screen
     */
    SETTINGS,

    /**
     * Used to fold the branches pane away, and to show it again (fork-only)
     */
    BRANCHES_PANE,

    /**
     * Used to fold the changes pane away, and to show it again (fork-only)
     */
    CHANGES_PANE,

    /**
     * Used to make the text bigger, smaller, and the default size again, in the whole window (fork-only)
     */
    TEXT_BIGGER,
    TEXT_SMALLER,
    TEXT_DEFAULT_SIZE,

    /**
     * Used to open the Actions list (fork-only, docs/fork/window-chrome.md)
     */
    QUICK_ACTIONS,

    /**
     * Used to find in the diff, file history or blame while one shows, and to put the focus in the log's search field
     * while the log has it, or nothing else can find (fork-only, upstream issues 275 and 312)
     */
    FIND,

    /**
     * Used to go to the next and the previous match of find (fork-only)
     */
    FIND_NEXT,
    FIND_PREVIOUS,

    /**
     * Used to go to a line of the diff or blame (fork-only)
     */
    GO_TO_LINE,

    /**
     * Used to select all the lines of the diff or blame, and to copy them (fork-only). Text fields handle their own.
     */
    SELECT_ALL,
    COPY,

    /**
     * Used to open the shown diff's file in the editor (fork-only), at the first line in view of an uncommitted diff
     */
    OPEN_IN_EDITOR,
}


@OptIn(ExperimentalComposeUiApi::class)
private fun baseKeybindings() = mapOf(
    KeybindingOption.REFRESH to listOf(
        Keybinding(key = Key.F5),
        Keybinding(control = true, key = Key.R),
    ),
    KeybindingOption.SIMPLE_ACCEPT to listOf(
        Keybinding(key = Key.Enter),
    ),
    KeybindingOption.SEARCH_PREVIOUS_RESULT to listOf(
        Keybinding(key = Key.Enter, shift = true),
    ),
    KeybindingOption.TEXT_ACCEPT to listOf(
        Keybinding(control = true, key = Key.Enter),
    ),
    KeybindingOption.EXIT to listOf(
        Keybinding(key = Key.Escape),
    ),
    KeybindingOption.UP to listOf(
        Keybinding(key = Key.DirectionUp),
    ),
    KeybindingOption.DOWN to listOf(
        Keybinding(key = Key.DirectionDown),
    ),
    KeybindingOption.PULL to listOf(
        Keybinding(key = Key.U, control = true),
    ),
    KeybindingOption.PUSH to listOf(
        Keybinding(key = Key.P, control = true),
    ),
    KeybindingOption.FETCH to listOf(
        Keybinding(key = Key.U, control = true, shift = true),
    ),
    KeybindingOption.BRANCH_CREATE to listOf(
        Keybinding(key = Key.B, control = true),
    ),
    KeybindingOption.STASH to listOf(
        Keybinding(key = Key.S, control = true),
    ),
    KeybindingOption.STASH_POP to listOf(
        Keybinding(key = Key.S, control = true, shift = true),
    ),
    KeybindingOption.OPEN_REPOSITORY to listOf(
        Keybinding(key = Key.O, control = true),
    ),
    KeybindingOption.OPEN_NEW_TAB to listOf(
        Keybinding(key = Key.T, control = true),
    ),
    KeybindingOption.CLOSE_CURRENT_TAB to listOf(
        Keybinding(key = Key.W, control = true),
    ),
    KeybindingOption.CHANGE_CURRENT_TAB_LEFT to listOf(
        Keybinding(key = Key.DirectionLeft, alt = true),
        Keybinding(key = Key.Tab, control = true, shift = true),
    ),
    KeybindingOption.CHANGE_CURRENT_TAB_RIGHT to listOf(
        Keybinding(key = Key.DirectionRight, alt = true),
        Keybinding(key = Key.Tab, control = true),
    ),
    // Fork-only: Ctrl+, (⌘, on macOS) opens Settings, as in most apps, and the app menu's Settings item has it on
    // macOS. It comes first, so that tooltips show it.
    KeybindingOption.SETTINGS to listOf(
        Keybinding(key = Key.Comma, control = true),
        Keybinding(key = Key.S, control = true, alt = true),
    ),
    KeybindingOption.BRANCHES_PANE to listOf(
        Keybinding(key = Key.B, control = true, shift = true),
    ),
    KeybindingOption.CHANGES_PANE to listOf(
        Keybinding(key = Key.C, control = true, shift = true),
    ),
    // `+` is Shift and `=` on many keyboards, a key of its own on others, and on the number pad
    KeybindingOption.TEXT_BIGGER to listOf(
        Keybinding(key = Key.Equals, control = true),
        Keybinding(key = Key.Equals, control = true, shift = true),
        Keybinding(key = Key.Plus, control = true),
        Keybinding(key = Key.Plus, control = true, shift = true),
        Keybinding(key = Key.NumPadAdd, control = true),
    ),
    KeybindingOption.TEXT_SMALLER to listOf(
        Keybinding(key = Key.Minus, control = true),
        Keybinding(key = Key.NumPadSubtract, control = true),
    ),
    KeybindingOption.TEXT_DEFAULT_SIZE to listOf(
        Keybinding(key = Key.Zero, control = true),
        Keybinding(key = Key.NumPad0, control = true),
    ),
    KeybindingOption.QUICK_ACTIONS to listOf(
        Keybinding(key = Key.K, control = true),
    ),
    KeybindingOption.FIND to listOf(
        Keybinding(key = Key.F, control = true),
    ),
    KeybindingOption.FIND_NEXT to listOf(
        Keybinding(key = Key.F3),
    ),
    KeybindingOption.FIND_PREVIOUS to listOf(
        Keybinding(key = Key.F3, shift = true),
    ),
    KeybindingOption.GO_TO_LINE to listOf(
        Keybinding(key = Key.G, control = true),
    ),
    KeybindingOption.SELECT_ALL to listOf(
        Keybinding(key = Key.A, control = true),
    ),
    KeybindingOption.COPY to listOf(
        Keybinding(key = Key.C, control = true),
        Keybinding(key = Key.Insert, control = true),
    ),
    KeybindingOption.OPEN_IN_EDITOR to listOf(
        Keybinding(key = Key.E, control = true),
    ),
)

private fun linuxKeybindings(): Map<KeybindingOption, List<Keybinding>> = baseKeybindings()
private fun windowsKeybindings(): Map<KeybindingOption, List<Keybinding>> = baseKeybindings()

private fun macKeybindings(): Map<KeybindingOption, List<Keybinding>> {
    val macBindings = baseKeybindings().toMutableMap()

    val keysToReplaceControlWithCommand = listOf(
        KeybindingOption.TEXT_ACCEPT,
        KeybindingOption.REFRESH,
        KeybindingOption.PULL,
        KeybindingOption.PUSH,
        KeybindingOption.FETCH,
        KeybindingOption.BRANCH_CREATE,
        KeybindingOption.STASH,
        KeybindingOption.STASH_POP,
        KeybindingOption.OPEN_REPOSITORY,
        KeybindingOption.OPEN_NEW_TAB,
        KeybindingOption.CLOSE_CURRENT_TAB,
        KeybindingOption.SETTINGS,
        KeybindingOption.BRANCHES_PANE,
        KeybindingOption.CHANGES_PANE,
        KeybindingOption.TEXT_BIGGER,
        KeybindingOption.TEXT_SMALLER,
        KeybindingOption.TEXT_DEFAULT_SIZE,
        KeybindingOption.QUICK_ACTIONS,
        KeybindingOption.FIND,
        KeybindingOption.SELECT_ALL,
        KeybindingOption.OPEN_IN_EDITOR,
    )

    for (key in keysToReplaceControlWithCommand) {
        val originalKeybindings = macBindings[key] ?: emptyList()
        val newKeybindings = originalKeybindings.map {
            it.copy(meta = it.control, control = false)
        }

        macBindings[key] = newKeybindings
    }

    val bindingsToReplace = listOf(
        KeybindingOption.CHANGE_CURRENT_TAB_LEFT to listOf(
            Keybinding(key = Key.Tab, control = true, shift = true),
        ),
        KeybindingOption.CHANGE_CURRENT_TAB_RIGHT to listOf(
            Keybinding(key = Key.Tab, control = true),
        ),
        // Fork-only: ⌘G and ⇧⌘G step through the matches in every Mac app, and F3 does elsewhere. Go to line stays ⌃G, as
        // in VS Code and Sublime Text: macOS can take ⌘L for itself (it opened the apps launcher on the user's Mac).
        KeybindingOption.FIND_NEXT to listOf(
            Keybinding(key = Key.G, meta = true),
            Keybinding(key = Key.F3),
        ),
        KeybindingOption.FIND_PREVIOUS to listOf(
            Keybinding(key = Key.G, meta = true, shift = true),
            Keybinding(key = Key.F3, shift = true),
        ),
        KeybindingOption.COPY to listOf(
            Keybinding(key = Key.C, meta = true),
        ),
    )

    for (key in bindingsToReplace) {
        macBindings[key.first] = key.second
    }

    return macBindings
}

val keybindings by lazy { keybindingsOf(currentOs) }

/** The keys of [os], which tests read for every system (fork-only). */
internal fun keybindingsOf(os: OS) = when (os) {
    OS.LINUX -> linuxKeybindings()
    OS.WINDOWS -> windowsKeybindings()
    OS.MAC -> macKeybindings()
    OS.UNKNOWN -> baseKeybindings()
}

fun KeyEvent.matchesBinding(keybindingOption: KeybindingOption): Boolean {
    val keybindings = keybindings

    val matchingKeybindingsList = keybindings[keybindingOption] ?: return false

    return matchingKeybindingsList.any { keybinding ->
        keybinding.alt == this.isAltPressed &&
                keybinding.control == this.isCtrlPressed &&
                keybinding.meta == this.isMetaPressed &&
                keybinding.shift == this.isShiftPressed &&
                keybinding.key == this.key
    } && this.type == KeyEventType.KeyDown
}

val KeybindingOption.keyBinding
    get() = keybindings[this]?.firstOrNull()