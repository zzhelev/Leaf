// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.ui.dialogs

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import dev.app.leaf.keybindings.KeybindingOption
import dev.app.leaf.keybindings.keyBinding
import dev.app.leaf.theme.AppTheme
import dev.app.leaf.ui.getParts
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The Actions list's "Fetch all remotes", the toolbar's Fetch (fork-only). */
@OptIn(ExperimentalComposeUiApi::class)
class QuickActionsFetchTest {
    private var scene: ImageComposeScene? = null
    private val actions = mutableListOf<QuickActionType>()

    @AfterEach
    fun closeScene() {
        scene?.close()
    }

    @Test
    fun `it fetches, and carries the shortcut that does the same`() {
        val action = fetchAllAction("Fetch all remotes")

        assertEquals("Fetch all remotes", action.title)
        assertEquals(QuickActionType.FETCH_ALL, action.type)
        assertEquals(KeybindingOption.FETCH.keyBinding, action.keybinding)
    }

    @Test
    fun `the row shows the shortcut, and a click runs it`() {
        val hint = getParts(checkNotNull(KeybindingOption.FETCH.keyBinding)).joinToString("+")

        render(fetchAllAction("Fetch all remotes"))

        val texts = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { text -> text.text } }
        assertEquals(1, texts.count { it == hint }, texts.toString())

        val row = nodes().first { node ->
            node.config.getOrNull(SemanticsActions.OnClick) != null &&
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Fetch all remotes" }
        }
        checkNotNull(row.config[SemanticsActions.OnClick].action).invoke()

        assertEquals(listOf(QuickActionType.FETCH_ALL), actions)
    }

    private fun render(vararg items: QuickAction) {
        scene = ImageComposeScene(width = 900, height = 600, density = Density(1f)) {
            AppTheme {
                QuickActionView(
                    onDismiss = {},
                    selectedIndex = 0,
                    filteredItems = items.toList(),
                    onAction = { actions += it },
                    searchFilter = "",
                    textFieldFocusRequester = FocusRequester(),
                    onChangeSelectedIndex = {},
                    onChangeSearchFilter = {},
                )
            }
        }
        scene!!.render()
        scene!!.render()
    }

    private fun nodes(): List<SemanticsNode> {
        val nodes = mutableListOf<SemanticsNode>()

        fun visit(node: SemanticsNode) {
            nodes += node
            node.children.forEach(::visit)
        }

        scene!!.semanticsOwners.forEach { visit(it.rootSemanticsNode) }

        return nodes
    }
}
