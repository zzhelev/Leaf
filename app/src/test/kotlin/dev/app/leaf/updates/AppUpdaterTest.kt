// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.releasemanifest.ReleaseFile
import dev.app.leaf.releasemanifest.ReleaseFileKind
import dev.app.leaf.releasemanifest.ReleaseManifest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.util.Collections
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val SIZE = 182_000_000L

private val RELEASE = Update(appVersion = "1.11.0", appCode = 12, downloadUrl = "https://example.com/leaf-1.11.0")
private val NEWER_RELEASE = Update(appVersion = "1.12.0", appCode = 13, downloadUrl = "https://example.com/leaf-1.12.0")

/** The updater's steps (docs/fork/auto-update.md, step 4), with stand-ins for the release's server and the install. */
class AppUpdaterTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val releases = FakeReleases()
    private val installer = FakeInstaller()

    @AfterEach
    fun tearDown() {
        releases.finishDownloads()
        scope.cancel()
    }

    @Test
    fun `an offered release is checked, says its size, and downloads nothing`(): Unit = runBlocking {
        val updater = updater()

        updater.offer(RELEASE)

        assertEquals(UpdateProgress.Offered(RELEASE, SIZE), awaitProgress(updater) { it is UpdateProgress.Offered })
        assertEquals(listOf(RELEASE), releases.verified)
        assertTrue(releases.downloads.isEmpty())
    }

    @Test
    fun `a release that checks out, where Leaf can't install it, is by hand with the installer's reason`(): Unit =
        runBlocking {
            installer.whyByHand = "Leaf can't write to /Applications."
            val updater = updater()

            updater.offer(RELEASE)

            assertEquals(
                UpdateProgress.ByHand(RELEASE, "Leaf can't write to /Applications."),
                awaitProgress(updater) { it !is UpdateProgress.Checking },
            )
        }

    @Test
    fun `what the check finds is said, and a failed check is tried again`(): Unit = runBlocking {
        releases.verification = ReleaseVerification.ByHand(ByHandReason.NO_MANIFEST)
        var updater = updater()
        updater.offer(RELEASE)
        assertEquals(
            UpdateProgress.ByHand(RELEASE, "Leaf 1.11.0 isn't signed, so Leaf can't check it."),
            awaitProgress(updater) { it !is UpdateProgress.Checking },
        )

        releases.verification = ReleaseVerification.Refused("No key that Leaf trusts signed it.")
        updater = updater()
        updater.offer(RELEASE)
        assertEquals(
            UpdateProgress.Refused(RELEASE, "No key that Leaf trusts signed it."),
            awaitProgress(updater) { it !is UpdateProgress.Checking },
        )

        releases.verification = ReleaseVerification.Failed("Couldn't reach github.com")
        updater = updater()
        updater.offer(RELEASE)
        assertEquals(
            UpdateProgress.Failed(RELEASE, "Couldn't reach github.com", whileDownloading = false),
            awaitProgress(updater) { it !is UpdateProgress.Checking },
        )

        releases.verification = verified()
        updater.tryAgain()
        assertEquals(UpdateProgress.Offered(RELEASE, SIZE), awaitProgress(updater) { it is UpdateProgress.Offered })
        assertTrue(releases.downloads.isEmpty(), "a check tried again downloads nothing")
    }

    @Test
    fun `a release whose check failed is checked again when it's offered again, as the dialog does`(): Unit = runBlocking {
        releases.verification = ReleaseVerification.Failed("Couldn't reach github.com")
        val updater = updater()
        updater.offer(RELEASE)
        awaitProgress(updater) { it is UpdateProgress.Failed }

        releases.verification = verified()
        updater.offer(RELEASE)

        assertEquals(UpdateProgress.Offered(RELEASE, SIZE), awaitProgress(updater) { it is UpdateProgress.Offered })
    }

    @Test
    fun `macOS's installer says why it can't install, and prepares nothing then`(): Unit = runBlocking {
        val updates = MacUpdates(updatesFolder = { File("unused") })

        assertEquals("Leaf can't tell where it's installed.", MacInstaller(updates, bundle = { null }).whyByHand())
        val readOnly = MacInstaller(updates, bundle = { File("/Applications/Leaf.app") }, canWrite = { false })
        assertEquals("Leaf can't write to /Applications.", readOnly.whyByHand())
        assertEquals(
            InstallPreparation.Failed("Leaf can't write to /Applications."),
            readOnly.prepare(File("Leaf-1.11.0-macos-arm64.dmg"), "1.11.0"),
        )
        assertNull(MacInstaller(updates, bundle = { File("/Applications/Leaf.app") }, canWrite = { true }).whyByHand())
        assertEquals("Leaf can't install an update itself on Windows yet.", ByHandInstaller("Windows").whyByHand())
    }

    @Test
    fun `a prepared copy that won't be installed is deleted, with what is in it`(@org.junit.jupiter.api.io.TempDir dir: File) {
        val copy = File(dir, ".Leaf-1.11.0.app").apply { File(this, "Contents/MacOS").mkdirs(); File(this, "Contents/MacOS/Leaf").writeText("") }
        val installer = MacInstaller(MacUpdates(updatesFolder = { dir }), bundle = { File(dir, "Leaf.app") })

        installer.discard(PreparedInstall(File(dir, "Leaf.app"), copy))

        assertFalse(copy.exists())
    }

    @Test
    fun `a download shows its progress, then the file is prepared, and the update is ready`(): Unit = runBlocking {
        releases.holdDownloads = true
        val updater = offered()

        updater.download()
        releases.awaitDownloadStarted()
        releases.report(SIZE / 4)
        assertEquals(
            UpdateProgress.Downloading(RELEASE, SIZE / 4, SIZE),
            awaitProgress(updater) { it is UpdateProgress.Downloading && it.downloaded > 0 },
        )

        releases.finishDownloads()

        assertEquals(UpdateProgress.Ready(RELEASE), awaitProgress(updater) { it is UpdateProgress.Ready })
        assertEquals(listOf(releases.file to "1.11.0"), installer.prepared)
    }

    @Test
    fun `a download reports a step about every half percent, and its end, not every buffer`() {
        var reported = 0L
        // 1,000 buffers of 0.1 %, and the last one
        val steps = (1..1000).map { SIZE * it / 1000 }.count { downloaded ->
            isProgressStep(downloaded, reported, SIZE).also { if (it) reported = downloaded }
        }

        assertEquals(200, steps)
        assertTrue(isProgressStep(SIZE, SIZE - 1, SIZE), "the end")
        assertFalse(isProgressStep(SIZE / 2 + 1, SIZE / 2, SIZE))
    }

    @Test
    fun `a cancelled download goes back to offered, and what it reports later changes nothing`(): Unit = runBlocking {
        releases.holdDownloads = true
        val updater = offered()
        updater.download()
        releases.awaitDownloadStarted()

        updater.cancelDownload()
        releases.report(SIZE / 2)

        assertEquals(UpdateProgress.Offered(RELEASE, SIZE), updater.progress.value)
        delay(200.milliseconds)
        assertEquals(UpdateProgress.Offered(RELEASE, SIZE), updater.progress.value)
        assertTrue(installer.prepared.isEmpty())
    }

    @Test
    fun `a download or a preparation that doesn't check out is refused, and one that fails is tried again`(): Unit =
        runBlocking {
            releases.download = UpdateDownload.Refused("The file isn't the manifest's: its SHA-256 differs.")
            var updater = offered()
            updater.download()
            assertEquals(
                UpdateProgress.Refused(RELEASE, "The file isn't the manifest's: its SHA-256 differs."),
                awaitProgress(updater) { it is UpdateProgress.Refused },
            )

            releases.download = UpdateDownload.Ready(releases.file)
            installer.preparation = InstallPreparation.Refused("The DMG's app isn't Leaf.")
            updater = offered()
            updater.download()
            assertEquals(
                UpdateProgress.Refused(RELEASE, "The DMG's app isn't Leaf."),
                awaitProgress(updater) { it is UpdateProgress.Refused },
            )

            releases.download = UpdateDownload.Failed("Couldn't reach github.com")
            updater = offered()
            updater.download()
            assertEquals(
                UpdateProgress.Failed(RELEASE, "Couldn't reach github.com", whileDownloading = true),
                awaitProgress(updater) { it is UpdateProgress.Failed },
            )

            releases.download = UpdateDownload.Ready(releases.file)
            installer.preparation = null
            val checks = releases.verified.size
            val downloads = releases.downloads.size
            updater.tryAgain()

            assertEquals(UpdateProgress.Ready(RELEASE), awaitProgress(updater) { it is UpdateProgress.Ready })
            assertEquals(checks + 1, releases.verified.size, "trying again checks the release again")
            assertEquals(downloads + 1, releases.downloads.size, "then downloads it")
        }

    @Test
    fun `nothing installs at exit unless the user asked for a restart or the next quit`(): Unit = runBlocking {
        val updater = ready()

        assertFalse(updater.installAtExit())
        assertTrue(installer.started.isEmpty())

        updater.installAtQuit()
        assertEquals(UpdateProgress.Ready(RELEASE, atQuit = true), updater.progress.value)
        assertTrue(updater.installAtExit())

        assertEquals(listOf(Started(installer.preparedInstall, "1.10.0", "1.11.0", reopen = false)), installer.started)
    }

    @Test
    fun `Restart now asks the app to quit, which installs and starts the new Leaf, unless the user stayed`(): Unit =
        runBlocking {
            val updater = ready()
            val request = scope.async { withTimeoutOrNull(5.seconds) { updater.restartRequests.first() } }
            delay(100.milliseconds)

            updater.restartNow()

            assertEquals(Unit, request.await())

            updater.restartCancelled()
            assertFalse(updater.installAtExit(), "the user stayed")

            updater.restartNow()
            assertTrue(updater.installAtExit())
            assertEquals(listOf(Started(installer.preparedInstall, "1.10.0", "1.11.0", reopen = true)), installer.started)
        }

    @Test
    fun `an update that is under way or ready isn't checked again, and a newer release starts over`(): Unit = runBlocking {
        val updater = ready()

        updater.offer(RELEASE)
        delay(200.milliseconds)
        assertEquals(UpdateProgress.Ready(RELEASE), updater.progress.value)
        assertEquals(1, releases.verified.size)

        updater.offer(NEWER_RELEASE)

        assertEquals(UpdateProgress.Offered(NEWER_RELEASE, SIZE), awaitProgress(updater) { it.update == NEWER_RELEASE && it is UpdateProgress.Offered })
        assertEquals(listOf(installer.preparedInstall), installer.discarded, "the older one's prepared copy goes")
        assertFalse(updater.installAtExit())
    }

    @Test
    fun `with the setting, a release that is found is downloaded and prepared, and still installs only when asked`(): Unit =
        runBlocking {
            val latest = MutableStateFlow<Update?>(null)
            val updater = updater(latest = latest, inBackground = true)
            updater.start()

            latest.value = RELEASE

            assertEquals(UpdateProgress.Ready(RELEASE), awaitProgress(updater) { it is UpdateProgress.Ready })
            assertFalse(updater.installAtExit())
        }

    @Test
    fun `without the setting, a release that is found isn't even checked`(): Unit = runBlocking {
        val updater = updater(latest = MutableStateFlow(RELEASE), inBackground = false)
        updater.start()
        delay(300.milliseconds)

        assertNull(updater.progress.value)
        assertTrue(releases.verified.isEmpty())
    }

    @Test
    fun `a start finishes the last run's install and keeps what it came to until it's dismissed`(): Unit = runBlocking {
        val outcome = InstallOutcome("1.10.0", "1.11.0", isUpdated = false, reason = "Leaf 1.11.0 didn't start.")
        installer.outcome = outcome
        val updater = updater()

        updater.start()

        assertEquals(listOf("1.10.0"), installer.finished)
        assertEquals(outcome, updater.outcome.value)
        updater.dismissOutcome()
        assertNull(updater.outcome.value)
    }

    @Test
    fun `the reasons for installing by hand name the release`() {
        assertEquals(
            listOf(
                "This copy of Leaf wasn't installed from a release, so it can't update itself.",
                "This Leaf trusts no signing key, so it can't check an update.",
                "Leaf 1.11.0 isn't signed, so Leaf can't check it.",
                "Leaf 1.11.0 is signed in a way that this Leaf can't read.",
                "Leaf 1.11.0 has no update for this system.",
            ),
            ByHandReason.entries.map { byHandReason(it, RELEASE) },
        )
    }

    // Helpers

    private fun updater(latest: MutableStateFlow<Update?> = MutableStateFlow(null), inBackground: Boolean = false) =
        AppUpdater(
            releases = releases,
            installer = installer,
            latest = latest,
            downloadsInBackground = flowOf(inBackground),
            currentVersion = "1.10.0",
            scope = scope,
        )

    private suspend fun offered(): AppUpdater = updater().also {
        it.offer(RELEASE)
        awaitProgress(it) { progress -> progress is UpdateProgress.Offered }
    }

    private suspend fun ready(): AppUpdater = offered().also {
        it.download()
        awaitProgress(it) { progress -> progress is UpdateProgress.Ready }
    }

    private suspend fun awaitProgress(updater: AppUpdater, until: (UpdateProgress) -> Boolean): UpdateProgress =
        withTimeout(5.seconds) { updater.progress.first { it != null && until(it) }!! }

    private fun verified() = ReleaseVerification.Verified(
        manifest = ReleaseManifest(format = 1, appVersion = "1.11.0", appCode = 12, releasePage = RELEASE.downloadUrl, files = emptyMap()),
        kind = ReleaseFileKind.MACOS_ARM64,
        file = ReleaseFile(name = "Leaf-1.11.0-macos-arm64.dmg", size = SIZE, sha256 = "0".repeat(64)),
        url = "https://example.com/Leaf-1.11.0-macos-arm64.dmg",
    )

    private inner class FakeReleases : UpdateReleases {
        val file = File("Leaf-1.11.0-macos-arm64.dmg")
        val verified: MutableList<Update> = Collections.synchronizedList(mutableListOf())
        val downloads: MutableList<ReleaseVerification.Verified> = Collections.synchronizedList(mutableListOf())

        @Volatile
        var verification: ReleaseVerification = verified()

        @Volatile
        var download: UpdateDownload = UpdateDownload.Ready(file)

        /** Downloads wait for [finishDownloads] while this is set, and report what [report] says meanwhile. */
        @Volatile
        var holdDownloads = false

        private val started = CompletableDeferred<(Long, Long) -> Unit>()
        private val finished = CompletableDeferred<Unit>()

        override suspend fun verify(update: Update): ReleaseVerification {
            verified += update
            return verification
        }

        override suspend fun download(
            verified: ReleaseVerification.Verified,
            onProgress: (downloaded: Long, total: Long) -> Unit,
        ): UpdateDownload {
            downloads += verified

            if (holdDownloads) {
                started.complete(onProgress)
                finished.await()
            }

            return download
        }

        suspend fun awaitDownloadStarted() = withTimeout(5.seconds) { started.await() }

        fun report(downloaded: Long) {
            started.getCompleted()(downloaded, SIZE)
        }

        fun finishDownloads() = finished.complete(Unit)
    }

    private data class Started(val prepared: PreparedInstall, val from: String, val to: String, val reopen: Boolean)

    private inner class FakeInstaller : UpdateInstaller {
        val preparedInstall = PreparedInstall(File("/Applications/Leaf.app"), File("/Applications/.Leaf-1.11.0.app"))
        val prepared: MutableList<Pair<File, String>> = Collections.synchronizedList(mutableListOf())
        val started: MutableList<Started> = Collections.synchronizedList(mutableListOf())
        val discarded: MutableList<PreparedInstall> = Collections.synchronizedList(mutableListOf())
        val finished: MutableList<String> = Collections.synchronizedList(mutableListOf())

        @Volatile
        var whyByHand: String? = null

        /** Null: ready. */
        @Volatile
        var preparation: InstallPreparation? = null

        var outcome: InstallOutcome? = null

        override fun whyByHand(): String? = whyByHand

        override suspend fun prepare(file: File, version: String): InstallPreparation {
            prepared += file to version
            return preparation ?: InstallPreparation.Ready(preparedInstall)
        }

        override fun startInstall(prepared: PreparedInstall, from: String, to: String, reopen: Boolean) {
            started += Started(prepared, from, to, reopen)
        }

        override fun discard(prepared: PreparedInstall) {
            discarded += prepared
        }

        override fun finishAtStart(version: String) {
            finished += version
        }

        override fun takeOutcome(): InstallOutcome? = outcome.also { outcome = null }
    }
}
