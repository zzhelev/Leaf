// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.ui.toolbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.app.leaf.domain.models.PullType
import dev.app.leaf.domain.models.ui.TextSize
import dev.app.leaf.domain.models.ui.Theme
import dev.app.leaf.domain.styles.BuiltInStyles
import dev.app.leaf.domain.styles.StyleDefinition
import dev.app.leaf.keybindings.KeybindingOption
import dev.app.leaf.keybindings.keyBinding
import dev.app.leaf.theme.AppTheme
import dev.app.leaf.theme.textGrowth
import dev.app.leaf.ui.context_menu.ContextMenuElement
import dev.app.leaf.ui.context_menu.pullContextMenuItems
import dev.app.leaf.ui.getParts
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** The toolbar (docs/fork/window-chrome.md, step 3), rendered offscreen at the widths of a laptop and a desktop. */
class ToolbarTest {
    private val calls = mutableListOf<String>()
    private var scene: ImageComposeScene? = null

    @AfterEach
    fun closeScene() {
        scene?.close()
    }

    @Test
    fun `labels go as the window narrows, Branch and Stash first, then Fetch, Pull and Push`() {
        assertEquals(ToolbarLabels(true, true), toolbarLabelsFor(1440.dp))
        assertEquals(ToolbarLabels(false, true), toolbarLabelsFor(1100.dp))
        assertEquals(ToolbarLabels(false, false), toolbarLabelsFor(950.dp))
        assertEquals(ToolbarLabels(false, false), toolbarLabelsFor(800.dp))
    }

    @Test
    fun `with Toolbar labels off, no button has a label at any width, and Actions keeps its shortcut`() {
        for (width in listOf(1600, 1440, 1100, 800)) {
            assertEquals(ToolbarLabels(false, false, showsActionsLabel = false), toolbarLabelsFor(width.dp, showsLabels = false))
        }

        val shortcut = getParts(checkNotNull(KeybindingOption.QUICK_ACTIONS.keyBinding)).joinToString("+")
        val withLabels = run {
            render(width = 1440)
            boundsOf("Actions").width
        }

        scene?.close()
        render(width = 1440, showsLabels = false)

        val texts = texts()
        assertTrue(texts.none { it in listOf("Fetch", "Pull", "Push", "Branch", "Stash", "Pop", "Actions") }, texts.toString())
        assertTrue(shortcut in texts, texts.toString())
        // The switcher keeps where you are
        assertTrue("repo" in texts.joinToString(" "), texts.toString())
        assertTrue(boundsOf("Actions").width < withLabels - 30f, "${boundsOf("Actions").width} against $withLabels")
        assertFits(1440)
    }

    @Test
    fun `with Toolbar labels off, each button still does what it says`() {
        render(width = 1440, showsLabels = false)

        for (label in listOf("Fetch", "Pull", "Push", "Create a new branch", "Stash", "Pop", "Actions", "Terminal", "Settings")) {
            click(label)
        }

        assertEquals(listOf("fetch", "pull DEFAULT", "push", "branch", "stash", "pop", "actions", "terminal", "settings"), calls)
    }

    @Test
    fun `at a bigger text size the controls grow by a line, and everything fits at every width with the same labels`() {
        val growth = textGrowth(TextSize.scaleOf(20)).value

        for (width in 800..1600 step 25) {
            scene?.close()
            render(width = width, textSize = 20)

            assertFits(width)
            for (control in listOf("Actions", "Create a new branch", "Repository repo, main. Switch worktree or repository")) {
                assertEquals(32f + growth, boundsOf(control).height, 0.5f, "$control at $width")
                // In the middle of the row, which grows by the same line: 8 dp above, as at the default size
                assertEquals(8f, boundsOf(control).top, 0.5f, "$control at $width")
            }
        }
    }

    @Test
    fun `at 1440 every button has its label`() {
        render(width = 1440)

        assertTrue(texts().containsAll(listOf("Fetch", "Pull", "Push", "Branch", "Stash", "Pop", "Actions")), texts().toString())
        assertFits(1440)
    }

    @Test
    fun `at 1100 Branch, Stash and Pop are icons, and everything fits`() {
        render(width = 1100)

        val texts = texts()
        assertTrue(texts.containsAll(listOf("Fetch", "Pull", "Push", "Actions")), texts.toString())
        assertTrue(texts.none { it in listOf("Branch", "Stash", "Pop") }, texts.toString())
        assertFits(1100)
    }

    @Test
    fun `at 800 every group is icons, and everything fits`() {
        render(width = 800)

        val texts = texts()
        assertTrue(texts.none { it in listOf("Fetch", "Pull", "Push", "Branch", "Stash", "Pop") }, texts.toString())
        assertFits(800)
    }

    @Test
    fun `Actions is a button with its label and shortcut, as wide as they are at any width`() {
        val shortcut = getParts(checkNotNull(KeybindingOption.QUICK_ACTIONS.keyBinding)).joinToString("+")
        val widths = listOf(1440, 800).map { width ->
            scene?.close()
            render(width = width)
            val actions = boundsOf("Actions")
            val inside = nodes()
                .filter { actions.contains(it.boundsInWindow.center) }
                .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

            assertEquals(listOf("Actions", shortcut), inside, "at $width")
            actions.width
        }

        assertEquals(widths.first(), widths.last())
        // Narrower than the field it replaced was at its narrowest
        assertTrue(widths.first() < 160f, "${widths.first()}")
    }

    @Test
    fun `each button does what it says, and Stash does nothing without changes`() {
        render(width = 1440, canStash = false)

        for (label in listOf("Fetch", "Pull", "Push", "Create a new branch", "Stash", "Pop", "Actions", "Terminal", "Settings")) {
            click(label)
        }

        assertEquals(listOf("fetch", "pull DEFAULT", "push", "branch", "pop", "actions", "terminal", "settings"), calls)
    }

    @Test
    fun `Fetch is the remote group's first segment, before Pull, at every width`() {
        for (width in listOf(1440, 1100, 800)) {
            scene?.close()
            render(width = width)

            val fetch = boundsOf("Fetch")
            val pull = boundsOf("Pull")

            assertTrue(fetch.right <= pull.left + 0.5f, "Fetch ends at ${fetch.right}, Pull starts at ${pull.left} at $width")
            // In the same group: only the group's divider between them
            assertTrue(pull.left - fetch.right < 4f, "a gap of ${pull.left - fetch.right} at $width")
            assertEquals(fetch.top, pull.top, 0.5f)
            assertEquals(fetch.height, pull.height, 0.5f)
        }
    }

    @Test
    fun `Pull's menu keeps only the other way to pull, as Fetch has a button of its own`() {
        val items = pullContextMenuItems(onPullWith = { calls += "pull other way" }, isPullWithRebaseDefault = false)

        assertEquals(1, items.size)
        assertTrue(items.single() is ContextMenuElement.ContextTextEntry)
        items.single().onClick()
        assertEquals(listOf("pull other way"), calls)
    }

    @Test
    fun `hovering a button shows its tooltip without moving the buttons after it`() {
        render(width = 1440)

        // A tooltip's popup takes a place in the row it's in, which a row's spacing used to give a gap of its own
        for (hovered in listOf("Create a new branch", "Actions", "Terminal")) {
            val before = listOf("Stash", "Pop", "Terminal", "Settings").associateWith { boundsOf(it).left }

            hover(hovered)

            assertEquals(before, before.keys.associateWith { boundsOf(it).left }, "hovering $hovered")
            hover(null)
        }
    }

    @Test
    fun `without a remote, Fetch, Pull and Push do nothing`() {
        render(width = 1440, hasRemotes = false)

        click("Fetch")
        click("Pull")
        click("Push")

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `renders the toolbar in five styles at 1440 and 900, to look at`() {
        val folder = System.getenv("LEAF_RENDER_DIR")?.let(::File) ?: return
        folder.mkdirs()

        for (style in listOf(BuiltInStyles.TONAL, BuiltInStyles.CLASSIC, BuiltInStyles.SOLARIZED, BuiltInStyles.TEAL, BuiltInStyles.LEAF)) {
            for (theme in listOf(Theme.Light, Theme.Dark)) {
                for (width in listOf(1440, 900)) {
                    render(width = width, theme = theme, style = style, density = 2f)
                    val image = scene!!.render(System.nanoTime())
                    File(folder, "toolbar-${style.id}-${theme.name.lowercase()}-$width.png")
                        .writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                    scene!!.close()
                }
            }
        }
        scene = null
    }

    /** The left group ends before the right one starts, and Settings ends inside the toolbar's padding. */
    private fun assertFits(width: Int) {
        val stashGroupEnd = boundsOf("Pop").right
        val actionsStart = boundsOf("Actions").left
        val settingsEnd = boundsOf("Settings").right

        assertTrue(stashGroupEnd < actionsStart, "Pop ends at $stashGroupEnd, Actions starts at $actionsStart")
        assertTrue(settingsEnd <= width - 12f + 0.5f, "Settings ends at $settingsEnd in $width")
        assertTrue(boundsOf("Repository repo, main. Switch worktree or repository").width >= 100f, "the switcher keeps room")
    }

    private fun render(
        width: Int,
        canStash: Boolean = true,
        hasRemotes: Boolean = true,
        theme: Theme = Theme.Light,
        style: StyleDefinition = BuiltInStyles.TONAL,
        density: Float = 1f,
        textSize: Int = TextSize.DEFAULT,
        showsLabels: Boolean = true,
    ) {
        scene = ImageComposeScene(
            width = (width * density).toInt(),
            height = (80 * density).toInt(),
            density = Density(density, TextSize.scaleOf(textSize)),
        ) {
            AppTheme(theme, style = style) {
                Column(Modifier.background(MaterialTheme.colors.background).fillMaxSize()) {
                    ToolbarRow(
                        state = ToolbarState(
                            switcher = SwitcherState(
                                repositoryName = "repo",
                                worktreeName = null,
                                branchLabel = "main",
                                worktrees = null,
                                recentRepositories = emptyList(),
                            ),
                            hasRemotes = hasRemotes,
                            isPullWithRebaseDefault = false,
                            canStash = canStash,
                            canPopStash = true,
                        ),
                        showSwitcher = false,
                        onShowSwitcherChange = {},
                        actions = ToolbarActions(
                            onPull = { calls += "pull $it" },
                            onFetchAll = { calls += "fetch" },
                            onPush = { calls += if (it) "push tags" else "push" },
                            onForcePush = { calls += "force push" },
                            onCreateBranch = { calls += "branch" },
                            onStash = { calls += "stash" },
                            onStashWithMessage = { calls += "stash with message" },
                            onPopStash = { calls += "pop" },
                            onQuickActions = { calls += "actions" },
                            onTerminal = { calls += "terminal" },
                            onSettings = { calls += "settings" },
                            switcher = SwitcherActions({}, {}, {}, {}),
                        ),
                        showsLabels = showsLabels,
                    )
                }
            }
        }.also { it.render() }
    }

    private fun nodes(): List<SemanticsNode> = scene!!.semanticsOwners.flatMap { it.getAllSemanticsNodes(false) }

    private fun texts(): List<String> = nodes().flatMap { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    }

    private fun boundsOf(description: String): Rect = nodes()
        .first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true }
        .boundsInWindow

    /** Moves the pointer to the middle of [description], or out of the toolbar for null. */
    private fun hover(description: String?) {
        val scene = scene!!
        val position = description?.let { boundsOf(it).center.let { center -> Offset(center.x, center.y) } }
            ?: Offset(5f, 55f)

        scene.sendPointerEvent(PointerEventType.Move, position)
        scene.render()
        scene.render()
    }

    private fun click(description: String) {
        val scene = scene!!
        val position = boundsOf(description).center.let { Offset(it.x, it.y) }

        scene.sendPointerEvent(PointerEventType.Move, position)
        scene.sendPointerEvent(
            PointerEventType.Press,
            position,
            buttons = PointerButtons(isPrimaryPressed = true),
            button = PointerButton.Primary,
        )
        scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
        scene.render()
    }
}
