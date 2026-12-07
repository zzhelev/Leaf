// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.app.leaf.AppConstants
import dev.app.leaf.domain.models.AppConfig
import dev.app.leaf.domain.models.ui.Theme
import dev.app.leaf.theme.AppTheme
import dev.app.leaf.theme.styleColors
import dev.app.leaf.ui.UpdatedStrip
import dev.app.leaf.ui.components.UpdateBarButton
import dev.app.leaf.ui.dialogs.settings.Updates
import dev.app.leaf.viewmodels.SettingsAction
import dev.app.leaf.viewmodels.emptySettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.math.abs

private val RELEASE = Update(appVersion = "1.11.0", appCode = 12, downloadUrl = "https://example.com/leaf-1.11.0")

/** The bottom bar's update button, the strip after an update and Settings › Updates (docs/fork/auto-update.md). */
class UpdateUiTest {
    @Test
    fun `the button follows the update under way, else the latest release`() {
        assertNull(updateButtonOf(null, null))
        assertEquals(UpdateButton.Available("1.11.0"), updateButtonOf(RELEASE, null))
        assertEquals(UpdateButton.Available("1.11.0"), updateButtonOf(null, UpdateProgress.Offered(RELEASE, 100)))
        assertEquals(
            UpdateButton.Available("1.11.0"),
            updateButtonOf(null, UpdateProgress.Failed(RELEASE, "x", whileDownloading = true)),
        )
        assertEquals(UpdateButton.Downloading("1.11.0", 35), updateButtonOf(RELEASE, UpdateProgress.Downloading(RELEASE, 35, 100)))
        assertEquals(UpdateButton.Downloading("1.11.0", 0), updateButtonOf(RELEASE, UpdateProgress.Downloading(RELEASE, 0, 0)))
        assertEquals(UpdateButton.Preparing("1.11.0"), updateButtonOf(RELEASE, UpdateProgress.Preparing(RELEASE)))
        assertEquals(UpdateButton.Ready("1.11.0"), updateButtonOf(RELEASE, UpdateProgress.Ready(RELEASE)))
        // The Linux .deb's
        assertEquals(UpdateButton.Ready("1.11.0"), updateButtonOf(RELEASE, UpdateProgress.Ready(RELEASE, installsNow = true)))
        assertEquals(UpdateButton.Installing("1.11.0"), updateButtonOf(RELEASE, UpdateProgress.Installing(RELEASE)))
        assertEquals(UpdateButton.Ready("1.11.0"), updateButtonOf(RELEASE, UpdateProgress.Installed(RELEASE)))
        assertEquals(UpdateButton.Available("1.11.0"), updateButtonOf(RELEASE, UpdateProgress.ByCommand(RELEASE, "sudo apt install a.deb")))
    }

    @Test
    fun `the button says where the update is, and is in the main action's colours once it's ready`(): Unit =
        runBlocking(Dispatchers.Swing) {
            val cases = mapOf(
                UpdateButton.Available("1.11.0") to listOf("Update 1.11.0 available"),
                UpdateButton.Downloading("1.11.0", 35) to listOf("Downloading 1.11.0", "35%"),
                UpdateButton.Preparing("1.11.0") to listOf("Preparing 1.11.0…"),
                UpdateButton.Installing("1.11.0") to listOf("Installing 1.11.0…"),
                UpdateButton.Ready("1.11.0") to listOf("Restart to update to 1.11.0"),
            )

            for ((button, texts) in cases) {
                var clicks = 0
                var fill = Color.Unspecified

                Scene {
                    val colors = if (button is UpdateButton.Ready) MaterialTheme.styleColors.mainAction else MaterialTheme.styleColors.action
                    fill = colors.background.compositeOver(MaterialTheme.colors.background)
                    UpdateBarButton(button, onClick = { clicks++ })
                }.use { scene ->
                    assertEquals(texts, scene.texts(), "$button")

                    val bounds = scene.clickable(texts.first())
                    val atLeft = scene.pixel(bounds.left.toInt() + 3, bounds.center.y.toInt())
                    assertTrue(isClose(fill, atLeft), "$button: fill $atLeft, expected $fill")

                    scene.click(texts.first())
                    assertEquals(1, clicks, "$button")
                }
            }
        }

    @Test
    fun `a download's button keeps its width while its percent changes`(): Unit = runBlocking(Dispatchers.Swing) {
        val widths = listOf(0, 1, 7, 10, 45, 88, 99, 100).associateWith { percent ->
            Scene { UpdateBarButton(UpdateButton.Downloading("1.11.0", percent), onClick = {}) }.use { scene ->
                assertEquals(listOf("Downloading 1.11.0", "$percent%"), scene.texts())
                scene.clickable("Downloading 1.11.0").width
            }
        }

        assertEquals(1, widths.values.toSet().size, "$widths")
    }

    @Test
    fun `the strip after an update says to which version, with what's new and a close button`(): Unit =
        runBlocking(Dispatchers.Swing) {
            val calls = mutableListOf<String>()

            Scene {
                UpdatedStrip(version = "1.11.0", onWhatsNew = { calls += "what's new" }, onDismiss = { calls += "close" })
            }.use { scene ->
                assertEquals(listOf("Leaf was updated to 1.11.0.", "What's new"), scene.texts())

                scene.click("What's new")
                scene.clickDescribed("Close")

                assertEquals(listOf("what's new", "close"), calls)
            }
        }

    @Test
    fun `Settings › Updates turns background downloads on, and checks now`(): Unit = runBlocking(Dispatchers.Swing) {
        val actions = mutableListOf<SettingsAction>()

        Scene {
            Column(Modifier.width(560.dp)) {
                Updates(emptySettingsState().copy(downloadUpdatesInBackground = false)) { actions += it }
            }
        }.use { scene ->
            assertEquals(
                listOf(
                    "Download updates in the background",
                    "Leaf downloads a new release once it finds one, and installs it only when you say so",
                    "Check for updates",
                    "You have Leaf ${AppConstants.APP_VERSION}",
                    "Check now",
                ),
                scene.texts(),
            )

            scene.clickToggle()
            scene.click("Check now")

            assertEquals(
                listOf(SettingsAction.SetConfig(AppConfig.DownloadUpdatesInBackground(true)), SettingsAction.CheckForUpdates),
                actions,
            )
        }
    }

    /** PNGs of the button's states and the strip in both themes, with LEAF_RENDER_DIR set, for a look by eye. */
    @Test
    fun `renders the button and the strip`(): Unit = runBlocking(Dispatchers.Swing) {
        val folder = System.getenv("LEAF_RENDER_DIR")?.let(::File) ?: return@runBlocking
        folder.mkdirs()

        for (theme in listOf(Theme.Light, Theme.Dark)) {
            val name = theme.name.lowercase()

            Scene(theme, density = 2f) {
                Column {
                    UpdateBarButton(UpdateButton.Available("1.11.0"), onClick = {})
                    UpdateBarButton(UpdateButton.Downloading("1.11.0", 35), onClick = {})
                    UpdateBarButton(UpdateButton.Preparing("1.11.0"), onClick = {})
                    UpdateBarButton(UpdateButton.Ready("1.11.0"), onClick = {})
                }
            }.use { File(folder, "update-button-$name.png").writeBytes(it.png()) }

            Scene(theme, density = 2f) {
                UpdatedStrip(version = "1.11.0", onWhatsNew = {}, onDismiss = {})
            }.use { File(folder, "updated-strip-$name.png").writeBytes(it.png()) }
        }
    }

    private fun isClose(expected: Color, actual: Color): Boolean {
        val a = expected.toArgb()
        val b = actual.toArgb()

        return listOf(16, 8, 0).all { shift -> abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF)) <= 3 }
    }

    private class Scene(
        theme: Theme = Theme.Light,
        density: Float = 1f,
        content: @Composable () -> Unit,
    ) : AutoCloseable {
        private val scene = ImageComposeScene(width = (720 * density).toInt(), height = (200 * density).toInt(), density = Density(density)) {
            AppTheme(selectedTheme = theme) { content() }
        }

        private var bitmap: Bitmap = Bitmap.makeFromImage(scene.render())

        fun texts(): List<String> = nodes().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        }

        fun clickable(text: String): Rect = nodes().single { node ->
            node.config.getOrNull(SemanticsActions.OnClick) != null &&
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }.boundsInRoot

        fun pixel(x: Int, y: Int) = Color(bitmap.getColor(x, y))

        fun click(text: String) = clickNode { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }

        fun clickDescribed(description: String) = clickNode { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == description }
        }

        /** The switch: the one thing that takes a click and has no text. */
        fun clickToggle() = clickNode { node -> node.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() }

        private fun clickNode(matches: (SemanticsNode) -> Boolean) {
            val node = nodes().single { node -> node.config.getOrNull(SemanticsActions.OnClick) != null && matches(node) }

            checkNotNull(node.config[SemanticsActions.OnClick].action).invoke()
            bitmap = Bitmap.makeFromImage(scene.render())
        }

        fun png(): ByteArray = scene.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG)!!.bytes

        private fun nodes(): List<SemanticsNode> {
            val nodes = mutableListOf<SemanticsNode>()

            fun visit(node: SemanticsNode) {
                nodes += node
                node.children.forEach(::visit)
            }

            scene.semanticsOwners.forEach { visit(it.rootSemanticsNode) }

            return nodes
        }

        override fun close() = scene.close()
    }
}
