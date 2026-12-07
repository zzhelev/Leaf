// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.ui.dialogs

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import dev.app.leaf.AppConstants
import dev.app.leaf.domain.models.ui.Theme
import dev.app.leaf.theme.AppTheme
import dev.app.leaf.updates.InstallOutcome
import dev.app.leaf.updates.Update
import dev.app.leaf.updates.UpdateCheck
import dev.app.leaf.updates.UpdateProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File

private const val SIZE = 182_000_000L

private val RELEASE = Update(appVersion = "1.11.0", appCode = 12, downloadUrl = "https://example.com/leaf-1.11.0")

/** The update dialog's states, rendered, and what its buttons do (docs/fork/auto-update.md, step 4, option A). */
class UpdateDialogTest {
    private val available = "Leaf 1.11.0 is available. You have ${AppConstants.APP_VERSION}."

    @Test
    fun `an offered update says what's new and its size, and Update downloads it`(): Unit = runBlocking(Dispatchers.Swing) {
        DialogScene(updating(UpdateProgress.Offered(RELEASE, SIZE))).use { dialog ->
            assertEquals(
                listOf("Update Leaf", available, "What's new", "· 182 MB download", "Later", "Update"),
                dialog.texts(),
            )

            dialog.click("What's new")
            dialog.click("Update")
            dialog.click("Later")

            assertEquals(listOf("open ${RELEASE.downloadUrl}", "download", "dismiss"), dialog.calls)
        }
    }

    @Test
    fun `while the release is checked, Update waits`(): Unit = runBlocking(Dispatchers.Swing) {
        DialogScene(updating(UpdateProgress.Checking(RELEASE))).use { dialog ->
            assertFalse(dialog.texts().any { "MB" in it })
            assertTrue("Update" in dialog.texts())
            assertFalse(dialog.isClickable("Update"))
        }
    }

    @Test
    fun `a download shows its progress, and runs in the background or is cancelled`(): Unit =
        runBlocking(Dispatchers.Swing) {
            DialogScene(updating(UpdateProgress.Downloading(RELEASE, 64_900_000, SIZE))).use { dialog ->
                assertEquals(
                    listOf("Update Leaf", "Downloading Leaf 1.11.0…", "64 of 182 MB", "Cancel download", "Run in background"),
                    dialog.texts(),
                )

                dialog.click("Cancel download")
                dialog.click("Run in background")

                assertEquals(listOf("cancel download", "dismiss"), dialog.calls)
            }
        }

    @Test
    fun `while the file is prepared, nothing cancels it`(): Unit = runBlocking(Dispatchers.Swing) {
        DialogScene(updating(UpdateProgress.Preparing(RELEASE))).use { dialog ->
            assertEquals(listOf("Update Leaf", "Checking Leaf 1.11.0…", "Run in background"), dialog.texts())
        }
    }

    @Test
    fun `a ready update restarts now or installs when Leaf quits`(): Unit = runBlocking(Dispatchers.Swing) {
        DialogScene(updating(UpdateProgress.Ready(RELEASE))).use { dialog ->
            assertEquals(
                listOf(
                    "Update Leaf",
                    "Leaf 1.11.0 is ready.",
                    "Leaf closes and opens again on 1.11.0, with the same tabs.",
                    "When Leaf quits",
                    "Restart now",
                ),
                dialog.texts(),
            )

            dialog.click("When Leaf quits")
            dialog.click("Restart now")

            assertEquals(listOf("install at quit", "restart now"), dialog.calls)
        }
    }

    @Test
    fun `a ready update's notes are on one line, a longer version's too`(): Unit = runBlocking(Dispatchers.Swing) {
        for (version in listOf("1.11.0", "1.12.10")) {
            val release = RELEASE.copy(appVersion = version)

            DialogScene(updating(UpdateProgress.Ready(release))).use { dialog ->
                val note = "Leaf closes and opens again on $version, with the same tabs."
                assertEquals(1, dialog.lineCount(note), note)
            }

            DialogScene(updating(UpdateProgress.Ready(release, atQuit = true))).use { dialog ->
                val note = "Leaf $version installs when Leaf quits."
                assertEquals(1, dialog.lineCount(note), note)
            }
        }
    }

    @Test
    fun `an update after Windows' permission says that Windows asks, now or once Leaf's window has closed`(): Unit =
        runBlocking(Dispatchers.Swing) {
            DialogScene(updating(UpdateProgress.Ready(RELEASE, asksPermission = true))).use { dialog ->
                assertEquals(
                    listOf(
                        "Update Leaf",
                        "Leaf 1.11.0 is ready.",
                        "Leaf closes, Windows asks you to allow the installer, and Leaf opens again on 1.11.0, with the same tabs.",
                        "When Leaf quits",
                        "Restart now",
                    ),
                    dialog.texts(),
                )
            }

            DialogScene(updating(UpdateProgress.Ready(RELEASE, atQuit = true, asksPermission = true))).use { dialog ->
                assertEquals(
                    listOf(
                        "Update Leaf",
                        "Leaf 1.11.0 is ready.",
                        "Leaf 1.11.0 installs when Leaf quits. Windows asks you to allow the installer once Leaf's window has closed.",
                        "Close",
                        "Restart now",
                    ),
                    dialog.texts(),
                )
            }
        }

    @Test
    fun `an update that installs when Leaf quits says so, and can still restart now`(): Unit =
        runBlocking(Dispatchers.Swing) {
            DialogScene(updating(UpdateProgress.Ready(RELEASE, atQuit = true))).use { dialog ->
                assertEquals(
                    listOf("Update Leaf", "Leaf 1.11.0 is ready.", "Leaf 1.11.0 installs when Leaf quits.", "Close", "Restart now"),
                    dialog.texts(),
                )

                dialog.click("Close")
                dialog.click("Restart now")

                assertEquals(listOf("dismiss", "restart now"), dialog.calls)
            }
        }

    @Test
    fun `an update by hand says why, and opens the release page`(): Unit = runBlocking(Dispatchers.Swing) {
        val reason = "Leaf can't write to /Applications."

        DialogScene(updating(UpdateProgress.ByHand(RELEASE, reason))).use { dialog ->
            assertEquals(
                listOf("Update Leaf", available, "What's new", reason, "Later", "Open the release page"),
                dialog.texts(),
            )

            dialog.click("Open the release page")

            assertEquals(listOf("open ${RELEASE.downloadUrl}"), dialog.calls)
        }
    }

    @Test
    fun `a refused update says why in red, and opens the release page`(): Unit = runBlocking(Dispatchers.Swing) {
        val reason = "No key that Leaf trusts signed it."

        DialogScene(updating(UpdateProgress.Refused(RELEASE, reason))).use { dialog ->
            assertEquals(
                listOf("Update Leaf", "Leaf didn't install 1.11.0.", reason, "Close", "Open the release page"),
                dialog.texts(),
            )
        }
    }

    @Test
    fun `a failed check or download says which, and tries again`(): Unit = runBlocking(Dispatchers.Swing) {
        val reason = "Couldn't reach github.com"

        DialogScene(updating(UpdateProgress.Failed(RELEASE, reason, whileDownloading = false))).use { dialog ->
            assertEquals(listOf("Update Leaf", "Leaf couldn't check 1.11.0.", reason, "Close", "Try again"), dialog.texts())
        }

        DialogScene(updating(UpdateProgress.Failed(RELEASE, reason, whileDownloading = true))).use { dialog ->
            assertEquals(listOf("Update Leaf", "Leaf couldn't download 1.11.0.", reason, "Close", "Try again"), dialog.texts())

            dialog.click("Try again")

            assertEquals(listOf("try again"), dialog.calls)
        }
    }

    @Test
    fun `a failure's details open under it, and Copy puts them on the clipboard`(): Unit = runBlocking(Dispatchers.Swing) {
        val reason = "github.com stopped answering for 30 seconds. Check your connection, then try again."
        val failed = UpdateProgress.Failed(RELEASE, reason, whileDownloading = true, details = DETAILS)

        DialogScene(updating(failed)).use { dialog ->
            assertEquals(
                listOf("Update Leaf", "Leaf couldn't download 1.11.0.", reason, "Show details", "Close", "Try again"),
                dialog.texts(),
            )

            dialog.click("Show details")

            assertEquals(
                listOf("Update Leaf", "Leaf couldn't download 1.11.0.", reason, "Hide details", "Copy", DETAILS, "Close", "Try again"),
                dialog.texts(),
            )

            dialog.click("Copy")
            dialog.awaitText("Copied")

            assertEquals(DETAILS, dialog.clipboard.text)

            dialog.click("Hide details")

            assertTrue("Show details" in dialog.texts())
            assertFalse(DETAILS in dialog.texts())
            assertEquals(emptyList<String>(), dialog.calls)
        }

        DialogScene(UpdateDialogState.CheckFailed("Couldn't find the address of github.com.", DETAILS)).use { dialog ->
            dialog.click("Show details")

            assertTrue(DETAILS in dialog.texts())
        }
    }

    // The Linux .deb, which installs while Leaf runs (docs/fork/auto-update.md, section 17)

    @Test
    fun `an update that installs while Leaf runs asks for the password at Install and restart, and has no When Leaf quits`(): Unit =
        runBlocking(Dispatchers.Swing) {
            DialogScene(updating(UpdateProgress.Ready(RELEASE, installsNow = true))).use { dialog ->
                assertEquals(
                    listOf(
                        "Update Leaf",
                        "Leaf 1.11.0 is ready.",
                        "Leaf asks for your password to install it, then opens again on 1.11.0, with the same tabs.",
                        "Later",
                        "Install and restart",
                    ),
                    dialog.texts(),
                )

                dialog.click("Install and restart")
                dialog.click("Later")

                assertEquals(listOf("restart now", "dismiss"), dialog.calls)
            }
        }

    @Test
    fun `while it installs, nothing cancels it, and once it's installed it restarts`(): Unit = runBlocking(Dispatchers.Swing) {
        DialogScene(updating(UpdateProgress.Installing(RELEASE))).use { dialog ->
            assertEquals(
                listOf(
                    "Update Leaf",
                    "Installing Leaf 1.11.0…",
                    "Enter your password when your system asks for it.",
                    "Run in background",
                ),
                dialog.texts(),
            )

            dialog.click("Run in background")
        }

        DialogScene(updating(UpdateProgress.Installed(RELEASE))).use { dialog ->
            assertEquals(
                listOf("Update Leaf", "Leaf 1.11.0 is installed.", "Leaf 1.11.0 runs once Leaf restarts.", "Later", "Restart now"),
                dialog.texts(),
            )

            dialog.click("Restart now")

            assertEquals(listOf("restart now"), dialog.calls)
        }
    }

    @Test
    fun `where Leaf can't ask for the password, it shows the command, and Copy command puts it on the clipboard`(): Unit =
        runBlocking(Dispatchers.Swing) {
            val command = "sudo apt install ~/.config/leaf/updates/Leaf-1.11.0-linux-amd64.deb"

            DialogScene(updating(UpdateProgress.ByCommand(RELEASE, command))).use { dialog ->
                assertEquals(
                    listOf(
                        "Update Leaf",
                        "Leaf 1.11.0 is ready.",
                        "Leaf can't ask for your password on this system. Install it from a terminal, then restart Leaf:",
                        command,
                        "Close",
                        "Copy command",
                    ),
                    dialog.texts(),
                )

                dialog.click("Copy command")
                dialog.awaitText("Copied")

                assertEquals(command, dialog.clipboard.text)

                dialog.click("Close")

                assertEquals(listOf("dismiss"), dialog.calls)
            }
        }

    @Test
    fun `a failed install says so, with apt's details, and tries again`(): Unit = runBlocking(Dispatchers.Swing) {
        val reason = "Could not get lock /var/lib/dpkg/lock-frontend."
        val failed = UpdateProgress.Failed(RELEASE, reason, whileDownloading = false, details = "E: $reason", whileInstalling = true)

        DialogScene(updating(failed)).use { dialog ->
            assertEquals(
                listOf("Update Leaf", "Leaf couldn't install 1.11.0.", reason, "Show details", "Close", "Try again"),
                dialog.texts(),
            )

            dialog.click("Try again")

            assertEquals(listOf("try again"), dialog.calls)
        }
    }

    @Test
    fun `an install that failed says why, and tries again`(): Unit = runBlocking(Dispatchers.Swing) {
        val outcome = InstallOutcome("1.10.0", "1.11.0", isUpdated = false, reason = "Leaf 1.11.0 didn't start.")

        DialogScene(UpdateDialogState.InstallFailed(outcome)).use { dialog ->
            assertEquals(
                listOf(
                    "Update Leaf",
                    "Leaf 1.11.0 wasn't installed, so Leaf 1.10.0 is back.",
                    "Leaf 1.11.0 didn't start.",
                    "Close",
                    "Try again",
                ),
                dialog.texts(),
            )

            dialog.click("Try again")
            dialog.click("Close")

            assertEquals(listOf("try install again", "dismiss"), dialog.calls)
        }
    }

    @Test
    fun `checking for updates is as before`(): Unit = runBlocking(Dispatchers.Swing) {
        DialogScene(UpdateDialogState.CheckingForUpdates).use { dialog ->
            assertEquals(listOf("Check for updates", "Checking for updates…", "Close"), dialog.texts())
        }

        DialogScene(UpdateDialogState.UpToDate).use { dialog ->
            assertEquals(
                listOf("Check for updates", "Leaf ${AppConstants.APP_VERSION} is up to date.", "Close"),
                dialog.texts(),
            )
        }

        DialogScene(UpdateDialogState.CheckFailed("Couldn't find the address of github.com")).use { dialog ->
            assertEquals(
                listOf("Check for updates", "Couldn't check for updates.", "Couldn't find the address of github.com", "Close", "Try again"),
                dialog.texts(),
            )

            dialog.click("Try again")

            assertEquals(listOf("check again"), dialog.calls)
        }
    }

    @Test
    fun `a failed install comes first, then the update under way, then what the check found`() {
        val failed = InstallOutcome("1.10.0", "1.11.0", isUpdated = false, reason = "x")
        val updated = InstallOutcome("1.10.0", "1.11.0", isUpdated = true)
        val ready = UpdateProgress.Ready(RELEASE)

        assertEquals(UpdateDialogState.InstallFailed(failed), updateDialogStateOf(UpdateCheck.UpToDate, ready, failed))
        assertEquals(UpdateDialogState.Updating(ready), updateDialogStateOf(UpdateCheck.UpToDate, ready, updated))
        assertEquals(UpdateDialogState.CheckingForUpdates, updateDialogStateOf(null, null, updated))
        assertEquals(UpdateDialogState.UpToDate, updateDialogStateOf(UpdateCheck.UpToDate, null, null))
        assertEquals(UpdateDialogState.CheckFailed("x"), updateDialogStateOf(UpdateCheck.Failed("x"), null, null))
        assertEquals(
            UpdateDialogState.Updating(UpdateProgress.Checking(RELEASE)),
            updateDialogStateOf(UpdateCheck.Available(RELEASE), null, null),
        )
    }

    @Test
    fun `sizes are in megabytes as the release page shows them`() {
        assertEquals("182 MB", megabytes(SIZE))
        assertEquals("147 MB", megabytes(146_600_000))
        assertEquals("1 MB", megabytes(12_000))
        assertEquals("64", wholeMegabytes(64_999_999))
    }

    /** PNGs of the dialog's states in both themes, with LEAF_RENDER_DIR set, for a look by eye. */
    @Test
    fun `renders the states`(): Unit = runBlocking(Dispatchers.Swing) {
        val folder = System.getenv("LEAF_RENDER_DIR")?.let(::File) ?: return@runBlocking
        folder.mkdirs()
        val states = mapOf(
            "offered" to updating(UpdateProgress.Offered(RELEASE, SIZE)),
            "downloading" to updating(UpdateProgress.Downloading(RELEASE, 64_900_000, SIZE)),
            "preparing" to updating(UpdateProgress.Preparing(RELEASE)),
            "ready" to updating(UpdateProgress.Ready(RELEASE)),
            "ready-at-quit" to updating(UpdateProgress.Ready(RELEASE, atQuit = true)),
            "ready-installs-now" to updating(UpdateProgress.Ready(RELEASE, installsNow = true)),
            "ready-asks-permission" to updating(UpdateProgress.Ready(RELEASE, asksPermission = true)),
            "ready-at-quit-asks-permission" to updating(UpdateProgress.Ready(RELEASE, atQuit = true, asksPermission = true)),
            "installing" to updating(UpdateProgress.Installing(RELEASE)),
            "installed" to updating(UpdateProgress.Installed(RELEASE)),
            "by-command" to updating(
                UpdateProgress.ByCommand(RELEASE, "sudo apt install ~/.config/leaf/updates/Leaf-1.11.0-linux-amd64.deb"),
            ),
            "by-hand" to updating(UpdateProgress.ByHand(RELEASE, "Leaf can't write to /Applications.")),
            "refused" to updating(UpdateProgress.Refused(RELEASE, "No key that Leaf trusts signed it.")),
            "download-failed-details" to updating(
                UpdateProgress.Failed(
                    RELEASE,
                    "github.com stopped answering for 30 seconds. Check your connection, then try again.",
                    whileDownloading = true,
                    details = DETAILS,
                ),
            ),
            "install-failed" to UpdateDialogState.InstallFailed(
                InstallOutcome("1.10.0", "1.11.0", isUpdated = false, reason = "Leaf 1.11.0 didn't start."),
            ),
        )

        for ((name, state) in states) {
            for (theme in listOf(Theme.Light, Theme.Dark)) {
                DialogScene(state, theme, density = 2f).use { dialog ->
                    if (dialog.texts().contains("Show details")) dialog.click("Show details")
                    File(folder, "update-dialog-$name-${theme.name.lowercase()}.png").writeBytes(dialog.png())
                }
            }
        }
    }

    private fun updating(progress: UpdateProgress) = UpdateDialogState.Updating(progress)

    private class DialogScene(state: UpdateDialogState, theme: Theme = Theme.Light, density: Float = 1f) : AutoCloseable {
        val calls = mutableListOf<String>()
        val clipboard = RecordingClipboard()

        private val scene = ImageComposeScene(width = (640 * density).toInt(), height = (560 * density).toInt(), density = Density(density)) {
            AppTheme(selectedTheme = theme) {
                CompositionLocalProvider(LocalClipboard provides clipboard) {
                    UpdateDialogContent(
                        state = state,
                        actions = UpdateDialogActions(
                            dismiss = { calls += "dismiss" },
                            checkAgain = { calls += "check again" },
                            download = { calls += "download" },
                            cancelDownload = { calls += "cancel download" },
                            installAtQuit = { calls += "install at quit" },
                            restartNow = { calls += "restart now" },
                            tryAgain = { calls += "try again" },
                            tryInstallAgain = { calls += "try install again" },
                            openPage = { calls += "open $it" },
                        ),
                    )
                }
            }
        }

        init {
            scene.render()
        }

        fun texts(): List<String> = nodes().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        }

        /** How many lines the text [text] takes. */
        fun lineCount(text: String): Int {
            val node = nodes().single { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }
            val layouts = mutableListOf<TextLayoutResult>()
            checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action).invoke(layouts)

            return layouts.single().lineCount
        }

        /** Whether the element with the text [text] takes a click: a disabled button doesn't. */
        fun isClickable(text: String): Boolean = nodes().any { node ->
            node.config.getOrNull(SemanticsActions.OnClick) != null &&
                node.config.getOrNull(SemanticsProperties.Disabled) == null &&
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }

        fun click(text: String) {
            val node = nodes().single { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null &&
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
            }

            checkNotNull(node.config[SemanticsActions.OnClick].action).invoke()
            scene.render()
        }

        /** Renders until [text] shows, as Copy writes to the clipboard in a coroutine. */
        suspend fun awaitText(text: String) {
            repeat(100) {
                scene.render()
                if (text in texts()) return
                delay(10)
            }

            error("No \"$text\" in ${texts()}")
        }

        /** After the frames of the dialog's appearing, as a still render shows its first frame. */
        fun png(): ByteArray {
            repeat(12) {
                scene.render(System.nanoTime())
                Thread.sleep(25)
            }

            return scene.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }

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

/** What a failed download's details look like (`requestFailureDetails`). */
private val DETAILS = """
    Leaf 1.11.1 on Mac OS X 26.2 (aarch64), Java 25.0.4.1 from JetBrains s.r.o.
    Downloading https://github.com/zzhelev/Leaf/releases/download/leaf-1.11.1/Leaf-1.11.1-macos-arm64.dmg
    Stopped after 15.0 s, at 41.2 of 183.3 MB
    io.ktor.client.plugins.HttpRequestTimeoutException: Request timeout has expired [url=https://release-assets.githubusercontent.com/github-production-release-asset/1401737684/485e8d18-8790-4dff-85d7-2c38fc256d52, request_timeout=unknown ms]
""".trimIndent()

/** A clipboard that keeps the text put on it, as the system's isn't there in a test. */
@OptIn(ExperimentalComposeUiApi::class)
private class RecordingClipboard : Clipboard {
    @Volatile
    var text: String? = null

    override val nativeClipboard: NativeClipboard get() = error("Not used")

    override suspend fun getClipEntry(): ClipEntry? = null

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        text = (clipEntry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
    }
}
