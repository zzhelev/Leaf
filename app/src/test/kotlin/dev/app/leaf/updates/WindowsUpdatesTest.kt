// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Installing an update on Windows (docs/fork/auto-update.md, section 18): where Leaf is, the installer and the portable
 * ZIP made ready, the records that the next start reads, and the PowerShell helper that installs once Leaf has quit.
 *
 * The helper's own tests need Windows PowerShell, so they run on Windows only (the "Windows updates" workflow), with a
 * stand-in Leaf.exe that Windows PowerShell compiles, a stand-in installer (a `.cmd` file) and a stand-in that notes
 * where the helper starts Leaf; the test plays the new Leaf. Elsewhere, a shell stands in for PowerShell.
 */
class WindowsUpdatesTest {
    @TempDir
    lateinit var dir: File

    private val updates get() = File(dir, "updates")
    private val apps get() = File(dir, "apps").apply { mkdirs() }
    private val leafFolder get() = File(apps, "Leaf")
    private val started get() = File(dir, "started.log")
    private val processes = mutableListOf<Process>()

    @AfterEach
    fun tearDown() {
        // The helper outlives a test that ended early; on Windows, what it runs holds the test's folder
        for (process in processes) {
            process.descendants().forEach { it.destroyForcibly() }
            process.destroyForcibly()
            process.waitFor(10, TimeUnit.SECONDS)
        }
    }

    // Where Leaf is

    @Test
    fun `the folder comes from jpackage's launcher, and a run without it has none`() {
        assertEquals(File("/apps/Leaf").absoluteFile, windowsFolderOf("/apps/Leaf/Leaf.exe"))
        assertNull(windowsFolderOf(null))
        assertNull(windowsFolderOf(""))
    }

    @Test
    fun `the kind follows the release file that the copy takes`() {
        assertEquals(WindowsInstallKind.SETUP, windowsInstallKindOf(dev.app.leaf.releasemanifest.ReleaseFileKind.WINDOWS_X64_SETUP))
        assertEquals(WindowsInstallKind.PORTABLE, windowsInstallKindOf(dev.app.leaf.releasemanifest.ReleaseFileKind.WINDOWS_X64_PORTABLE))
        assertNull(windowsInstallKindOf(dev.app.leaf.releasemanifest.ReleaseFileKind.MACOS_ARM64))
        assertNull(windowsInstallKindOf(null))
    }

    @Test
    fun `the version comes from jpackage's configuration file`() {
        fakeLeafFolder(leafFolder, "1.11.4")

        assertEquals("1.11.4", windowsLeafVersion(leafFolder))
        assertNull(windowsLeafVersion(File(dir, "nothing")))
    }

    @Test
    fun `the installer needs to know the folder only, and the portable copy needs it and its parent to be written`() {
        val folder = File("/apps/Leaf")
        val parent = folder.parentFile

        assertEquals(
            WindowsInstallPlace.Updatable(WindowsInstallKind.SETUP, folder),
            windowsInstallPlace(WindowsInstallKind.SETUP, folder) { false },
        )
        assertEquals(
            WindowsInstallPlace.Updatable(WindowsInstallKind.PORTABLE, folder),
            windowsInstallPlace(WindowsInstallKind.PORTABLE, folder) { true },
        )

        val parentNotWritable = assertInstanceOf(
            WindowsInstallPlace.ByHand::class.java,
            windowsInstallPlace(WindowsInstallKind.PORTABLE, folder) { it != parent },
        )
        assertTrue(parentNotWritable.reason.contains(parent.path), parentNotWritable.reason)

        val folderNotWritable = assertInstanceOf(
            WindowsInstallPlace.ByHand::class.java,
            windowsInstallPlace(WindowsInstallKind.PORTABLE, folder) { it != folder },
        )
        assertTrue(folderNotWritable.reason.contains(folder.path), folderNotWritable.reason)

        assertInstanceOf(WindowsInstallPlace.ByHand::class.java, windowsInstallPlace(WindowsInstallKind.SETUP, null) { true })
        assertInstanceOf(WindowsInstallPlace.ByHand::class.java, windowsInstallPlace(null, folder) { true })
        assertInstanceOf(WindowsInstallPlace.ByHand::class.java, windowsInstallPlace(WindowsInstallKind.PORTABLE, File("/")) { true })
    }

    @Test
    fun `a folder counts as writable when a file can be made in it, and the try leaves nothing`() {
        val folder = File(dir, "writable").apply { mkdirs() }

        assertTrue(canCreateFileIn(folder))
        assertEquals(emptyList<String>(), folder.list()!!.toList())
        assertFalse(canCreateFileIn(File(dir, "missing")))
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    fun `a folder that can't be written doesn't count`() {
        val folder = File(dir, "read-only").apply { mkdirs() }
        folder.setWritable(false)

        try {
            assertFalse(canCreateFileIn(folder))
        } finally {
            folder.setWritable(true)
        }
    }

    @Test
    fun `an installer that knows no kind or folder is installed by hand, and prepares nothing`(): Unit = runBlocking {
        val installer = WindowsInstaller(windowsUpdates(), kind = null, folder = { leafFolder })

        assertTrue(installer.whyByHand()!!.contains("wasn't installed from a release"))
        assertInstanceOf(InstallPreparation.Failed::class.java, installer.prepare(File(dir, "x.zip"), "1.11.5"))
        assertTrue(WindowsInstaller(windowsUpdates(), WindowsInstallKind.SETUP, folder = { null }).whyByHand()!!.contains("can't tell"))
        assertNull(WindowsInstaller(windowsUpdates(), WindowsInstallKind.SETUP, folder = { leafFolder }).whyByHand())
    }

    @Test
    fun `the installer installs after Windows' permission, and the portable copy as macOS does`() {
        val prepared = PreparedInstall(leafFolder, File(updates, "setup.exe"))

        assertEquals(
            InstallWay.AtRestartAfterPermission,
            WindowsInstaller(windowsUpdates(), WindowsInstallKind.SETUP, folder = { leafFolder }).wayOf(prepared),
        )
        assertEquals(
            InstallWay.AtRestart,
            WindowsInstaller(windowsUpdates(), WindowsInstallKind.PORTABLE, folder = { leafFolder }).wayOf(prepared),
        )
    }

    // The ZIP's entries

    @Test
    fun `ZIP entries take either slash, and one that would leave the folder is refused`() {
        assertEquals("app/Leaf.cfg", zipEntryPath("app/Leaf.cfg"))
        assertEquals("app/Leaf.cfg", zipEntryPath("app\\Leaf.cfg"))
        assertEquals("app/Leaf.cfg", zipEntryPath("./app//Leaf.cfg"))
        assertEquals("app", zipEntryPath("app\\"))
        assertEquals("", zipEntryPath("./"))
        assertNull(zipEntryPath("../Leaf.exe"))
        assertNull(zipEntryPath("app\\..\\..\\Leaf.exe"))
        assertNull(zipEntryPath("/etc/passwd"))
        assertNull(zipEntryPath("\\Windows\\win.ini"))
        assertNull(zipEntryPath("C:\\Windows\\win.ini"))
        assertNull(zipEntryPath("C:Leaf.exe"))
    }

    // Preparing

    @Test
    fun `the portable ZIP is unpacked next to Leaf's folder, checked, and the ZIP deleted`(): Unit = runBlocking {
        fakeLeafFolder(leafFolder, "1.11.4")
        val zip = releaseZip("1.11.5")

        val prepared = assertInstanceOf(
            InstallPreparation.Ready::class.java,
            windowsUpdates().prepare(WindowsInstallKind.PORTABLE, zip, leafFolder, "1.11.5"),
        ).prepared

        assertEquals(leafFolder, prepared.target)
        assertEquals(File(apps, "Leaf.update-1.11.5"), prepared.copy)
        assertEquals("1.11.5", windowsLeafVersion(prepared.copy))
        assertTrue(File(prepared.copy, "Leaf.exe").isFile)
        assertTrue(File(prepared.copy, "runtime/bin/java.dll").isFile)
        assertFalse(zip.exists())
        assertEquals("1.11.4", windowsLeafVersion(leafFolder))
    }

    @Test
    fun `a ZIP whose entries use backslashes, as Windows PowerShell writes them, unpacks into folders`(): Unit = runBlocking {
        fakeLeafFolder(leafFolder, "1.11.4")
        val zip = releaseZip("1.11.5", separator = "\\")

        val prepared = assertInstanceOf(
            InstallPreparation.Ready::class.java,
            windowsUpdates().prepare(WindowsInstallKind.PORTABLE, zip, leafFolder, "1.11.5"),
        ).prepared

        assertTrue(File(prepared.copy, "app/Leaf.cfg").isFile)
        assertTrue(File(prepared.copy, "runtime/bin/java.dll").isFile)
    }

    @Test
    fun `a ZIP of another version, without Leaf, with a file that leaves its folder, or not a ZIP, is refused and keeps nothing`(): Unit =
        runBlocking {
            fakeLeafFolder(leafFolder, "1.11.4")
            val unpacked = File(apps, "Leaf.update-1.11.5")

            val wrongVersion = windowsUpdates().prepare(WindowsInstallKind.PORTABLE, releaseZip("1.11.6"), leafFolder, "1.11.5")
            assertTrue(assertInstanceOf(InstallPreparation.Refused::class.java, wrongVersion).reason.contains("1.11.6"))
            assertFalse(unpacked.exists())

            val withoutLeaf = zipOf(File(dir, "no-leaf.zip"), mapOf("app/Leaf.cfg" to cfgOf("1.11.5")))
            assertInstanceOf(
                InstallPreparation.Refused::class.java,
                windowsUpdates().prepare(WindowsInstallKind.PORTABLE, withoutLeaf, leafFolder, "1.11.5"),
            )
            assertFalse(unpacked.exists())

            val leaving = zipOf(File(dir, "leaving.zip"), mapOf("Leaf.exe" to "MZ", "..\\Leaf\\evil.dll" to "x"))
            assertTrue(
                assertInstanceOf(
                    InstallPreparation.Refused::class.java,
                    windowsUpdates().prepare(WindowsInstallKind.PORTABLE, leaving, leafFolder, "1.11.5"),
                ).reason.contains("outside"),
            )
            assertFalse(unpacked.exists())
            assertFalse(File(leafFolder, "evil.dll").exists())

            val notZip = File(dir, "not.zip").apply { writeText("not a zip") }
            assertInstanceOf(
                InstallPreparation.Refused::class.java,
                windowsUpdates().prepare(WindowsInstallKind.PORTABLE, notZip, leafFolder, "1.11.5"),
            )
            assertFalse(unpacked.exists())
            assertEquals("1.11.4", windowsLeafVersion(leafFolder))
        }

    @Test
    fun `what an earlier prepare left is replaced`(): Unit = runBlocking {
        fakeLeafFolder(leafFolder, "1.11.4")
        val leftover = File(apps, "Leaf.update-1.11.5").apply { mkdirs() }
        File(leftover, "stale.txt").writeText("stale")

        val prepared = assertInstanceOf(
            InstallPreparation.Ready::class.java,
            windowsUpdates().prepare(WindowsInstallKind.PORTABLE, releaseZip("1.11.5"), leafFolder, "1.11.5"),
        ).prepared

        assertFalse(File(prepared.copy, "stale.txt").exists())
    }

    @Test
    fun `the installer stays where it was downloaded, and a file that isn't a program is refused`(): Unit = runBlocking {
        val setup = File(updates.apply { mkdirs() }, "Leaf-1.11.5-windows-x64-setup.exe").apply { writeBytes("MZ fake".toByteArray()) }

        val prepared = assertInstanceOf(
            InstallPreparation.Ready::class.java,
            windowsUpdates().prepare(WindowsInstallKind.SETUP, setup, leafFolder, "1.11.5"),
        ).prepared
        assertEquals(PreparedInstall(leafFolder, setup), prepared)

        val notProgram = File(updates, "other.exe").apply { writeText("text") }
        assertInstanceOf(
            InstallPreparation.Refused::class.java,
            windowsUpdates().prepare(WindowsInstallKind.SETUP, notProgram, leafFolder, "1.11.5"),
        )
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    fun `a PowerShell that can't run the helper sends the update to the release page before anything is downloaded`() {
        val runs = File(dir, "runs.log")
        val refusing = WindowsUpdates(
            updatesFolder = { updates },
            powershell = listOf(
                "/bin/sh", "-c", "echo run >> '${runs.path}'; echo 'cannot be loaded because running scripts is disabled'; exit 1", "sh",
            ),
        )
        val installer = WindowsInstaller(refusing, WindowsInstallKind.SETUP, folder = { leafFolder })

        assertEquals("Windows PowerShell, which installs the update, can't run scripts on this computer.", installer.whyByHand())
        // Asked once per run
        assertEquals(installer.whyByHand(), installer.whyByHand())
        assertEquals(1, runs.readLines().size)

        val accepting = WindowsUpdates(updatesFolder = { updates }, powershell = listOf("/bin/sh", "-c", "echo ok", "sh"))
        assertNull(WindowsInstaller(accepting, WindowsInstallKind.SETUP, folder = { leafFolder }).whyByHand())

        val missing = WindowsUpdates(updatesFolder = { updates }, powershell = listOf(File(dir, "no-powershell").path))
        assertEquals(
            "Leaf couldn't start Windows PowerShell, which installs the update.",
            WindowsInstaller(missing, WindowsInstallKind.SETUP, folder = { leafFolder }).whyByHand(),
        )
        // A copy that can't update anyway doesn't ask PowerShell
        assertTrue(WindowsInstaller(refusing, WindowsInstallKind.PORTABLE, folder = { null }).whyByHand()!!.contains("can't tell"))
    }

    @Test
    fun `the helper is plain ASCII, as Windows PowerShell reads it in the system's code page`() {
        val bytes = WindowsUpdates::class.java.getResourceAsStream("/updates/install-windows.ps1")!!.readBytes()

        val outside = bytes.withIndex().filter { it.value < 0 }.map { it.index }
        assertEquals(emptyList<Int>(), outside)
    }

    // Starting the install, as far as Leaf goes

    @Test
    @DisabledOnOs(OS.WINDOWS)
    fun `the helper gets what to do in its environment`() {
        val environment = File(dir, "helper.env")
        val noting = WindowsUpdates(
            updatesFolder = { updates },
            powershell = listOf("/bin/sh", "-c", "env > '${environment.path}'", "sh"),
            waits = WindowsInstallWaits(forQuit = 7, forUnlock = 8, forStart = 9, forSlowStart = 10),
        )
        fakeLeafFolder(leafFolder, "1.11.4")
        val setup = File(updates.apply { mkdirs() }, "setup.exe").apply { writeBytes("MZ setup".toByteArray()) }

        noting.startInstall(WindowsInstallKind.SETUP, leafFolder, setup, "1.11.4", "1.11.5", pid = 4242, reopen = false)
            .waitFor(30, TimeUnit.SECONDS)
        val setupVariables = variablesIn(environment)

        assertEquals("setup", setupVariables["LEAF_UPDATE_KIND"])
        assertEquals("4242", setupVariables["LEAF_UPDATE_PID"])
        assertEquals(leafFolder.path, setupVariables["LEAF_UPDATE_FOLDER"])
        assertEquals("1.11.4", setupVariables["LEAF_UPDATE_FROM"])
        assertEquals("1.11.5", setupVariables["LEAF_UPDATE_TO"])
        assertEquals("0", setupVariables["LEAF_UPDATE_REOPEN"])
        assertEquals(setup.path, setupVariables["LEAF_UPDATE_SETUP"])
        assertEquals(sha256Hex(setup), setupVariables["LEAF_UPDATE_SHA256"])
        assertEquals(File(updates, "install.log").path, setupVariables["LEAF_UPDATE_LOG"])
        assertEquals(listOf("7", "8", "9", "10"), listOf("QUIT", "UNLOCK", "START", "SLOW_START").map { setupVariables["LEAF_UPDATE_WAIT_$it"] })
        assertTrue(File(updates, "install-windows.ps1").isFile)

        val unpacked = File(apps, "Leaf.update-1.11.5").apply { mkdirs() }
        // Left by an earlier install, they would stop the renames
        File(apps, "Leaf.old-1.11.4").mkdirs()
        File(apps, "Leaf.failed-1.11.5").mkdirs()

        noting.startInstall(WindowsInstallKind.PORTABLE, leafFolder, unpacked, "1.11.4", "1.11.5", pid = 4242)
            .waitFor(30, TimeUnit.SECONDS)
        val portableVariables = variablesIn(environment)

        assertEquals("portable", portableVariables["LEAF_UPDATE_KIND"])
        assertEquals("1", portableVariables["LEAF_UPDATE_REOPEN"])
        assertEquals(unpacked.path, portableVariables["LEAF_UPDATE_PREPARED"])
        assertEquals(File(apps, "Leaf.old-1.11.4").path, portableVariables["LEAF_UPDATE_OLD"])
        assertEquals(File(apps, "Leaf.failed-1.11.5").path, portableVariables["LEAF_UPDATE_FAILED"])
        assertFalse(File(apps, "Leaf.old-1.11.4").exists())
        assertFalse(File(apps, "Leaf.failed-1.11.5").exists())
    }

    // The next start

    @Test
    fun `the new Leaf from the installer deletes it, and says it was updated`() {
        val setup = File(updates.apply { mkdirs() }, "setup.exe").apply { writeText("MZ") }
        record(WindowsInstallRecord("setup", "1.11.4", "1.11.5", leafFolder.path, setup.path))

        val windowsUpdates = windowsUpdates()
        windowsUpdates.finishAtStart("1.11.5", leafFolder)

        assertFalse(setup.exists())
        assertEquals(InstallOutcome("1.11.4", "1.11.5", isUpdated = true), windowsUpdates.takeOutcome())
        assertNull(windowsUpdates.takeOutcome())
        assertFalse(File(updates, "install.json").exists())
    }

    @Test
    fun `the old Leaf back after the installer failed says why, and keeps the installer for Try again`() {
        val setup = File(updates.apply { mkdirs() }, "setup.exe").apply { writeText("MZ") }
        record(WindowsInstallRecord("setup", "1.11.4", "1.11.5", leafFolder.path, setup.path))
        File(updates, "install.log").writeText(
            "10:00:00 Leaf 1.11.4 quit\r\n10:00:05 failed: Windows wasn't given permission to install Leaf 1.11.5.\r\n",
        )

        val windowsUpdates = windowsUpdates()
        windowsUpdates.finishAtStart("1.11.4", leafFolder)

        assertTrue(setup.exists())
        assertEquals(
            InstallOutcome("1.11.4", "1.11.5", isUpdated = false, reason = "Windows wasn't given permission to install Leaf 1.11.5."),
            windowsUpdates.takeOutcome(),
        )
    }

    @Test
    fun `the new portable Leaf deletes the old folder, and the old one back deletes the new`() {
        val old = File(apps, "Leaf.old-1.11.4").apply { mkdirs() }
        val failed = File(apps, "Leaf.failed-1.11.5").apply { mkdirs() }
        val unpacked = File(apps, "Leaf.update-1.11.5")
        val install = WindowsInstallRecord("portable", "1.11.4", "1.11.5", leafFolder.path, unpacked.path, old.path, failed.path)
        record(install)

        windowsUpdates().finishAtStart("1.11.5", leafFolder)

        assertFalse(old.exists())
        assertFalse(failed.exists())

        unpacked.mkdirs()
        failed.mkdirs()
        old.mkdirs()
        record(install)
        File(updates, "install.log").writeText("10:00:00 failed: Leaf 1.11.5 didn't start.\r\n")
        val windowsUpdates = windowsUpdates()
        windowsUpdates.finishAtStart("1.11.4", leafFolder)

        assertFalse(unpacked.exists())
        assertFalse(failed.exists())
        // Never deleted by the Leaf that failed: the helper puts it back, and when it couldn't, it holds that Leaf
        assertTrue(old.exists())
        assertEquals("Leaf 1.11.5 didn't start.", windowsUpdates.takeOutcome()!!.reason)
    }

    @Test
    fun `another copy or version leaves the install as it is, and a record that can't be read goes`() {
        val setup = File(updates.apply { mkdirs() }, "setup.exe").apply { writeText("MZ") }
        record(WindowsInstallRecord("setup", "1.11.4", "1.11.5", leafFolder.path, setup.path))

        windowsUpdates().finishAtStart("1.11.5", File(apps, "Other"))
        windowsUpdates().finishAtStart("1.10.0", leafFolder)
        windowsUpdates().finishAtStart("1.11.5", null)

        assertTrue(File(updates, "install.json").exists())
        assertTrue(setup.exists())
        assertNull(windowsUpdates().takeOutcome())

        File(updates, "install.json").writeText("{ not json")
        windowsUpdates().finishAtStart("1.11.5", leafFolder)

        assertFalse(File(updates, "install.json").exists())
    }

    // The helper, with Windows PowerShell

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `portable - once Leaf quits, the new folder takes its place, starts, and the new Leaf deletes the old`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        val unpacked = fakeLeafFolder(File(apps, "Leaf.update-1.11.5"), "1.11.5", withExe = true)
        val leaf = startFakeLeaf(leafFolder, seconds = 2)
        val windowsUpdates = windowsUpdates(helper = true)

        val helper = windowsUpdates.startInstall(WindowsInstallKind.PORTABLE, leafFolder, unpacked, "1.11.4", "1.11.5", pid = leaf.pid())
            .also { processes += it }

        awaitLog("Leaf 1.11.5 is in place")
        assertEquals("1.11.5", windowsLeafVersion(leafFolder))
        assertEquals("1.11.4", windowsLeafVersion(File(apps, "Leaf.old-1.11.4")))
        awaitStarted(File(leafFolder, "Leaf.exe"))

        // The new Leaf starts
        windowsUpdates.finishAtStart("1.11.5", leafFolder)

        assertTrue(helper.waitFor(60, TimeUnit.SECONDS), log())
        assertEquals(0, helper.exitValue(), log())
        assertTrue(log().contains("updated to Leaf 1.11.5"), log())
        assertFalse(File(apps, "Leaf.old-1.11.4").exists())
        assertEquals(true, windowsUpdates.takeOutcome()?.isUpdated)
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `portable - when Leaf quits for good, the folders swap and nothing starts`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        val unpacked = fakeLeafFolder(File(apps, "Leaf.update-1.11.5"), "1.11.5", withExe = true)
        val leaf = startFakeLeaf(leafFolder, seconds = 2)
        val windowsUpdates = windowsUpdates(helper = true)

        val helper = windowsUpdates.startInstall(
            WindowsInstallKind.PORTABLE, leafFolder, unpacked, "1.11.4", "1.11.5", pid = leaf.pid(), reopen = false,
        ).also { processes += it }

        assertTrue(helper.waitFor(60, TimeUnit.SECONDS), log())
        assertEquals(0, helper.exitValue(), log())
        assertEquals("1.11.5", windowsLeafVersion(leafFolder))
        assertFalse(started.exists())

        windowsUpdates.finishAtStart("1.11.5", leafFolder)
        assertFalse(File(apps, "Leaf.old-1.11.4").exists())
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `portable - a new Leaf that doesn't start is put aside, and the old one comes back and starts`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        val unpacked = fakeLeafFolder(File(apps, "Leaf.update-1.11.5"), "1.11.5", withExe = true)
        val leaf = startFakeLeaf(leafFolder, seconds = 1)
        val windowsUpdates = windowsUpdates(helper = true, waits = WindowsInstallWaits(forQuit = 60, forUnlock = 10, forStart = 2, forSlowStart = 2))

        val helper = windowsUpdates.startInstall(WindowsInstallKind.PORTABLE, leafFolder, unpacked, "1.11.4", "1.11.5", pid = leaf.pid())
            .also { processes += it }

        assertTrue(helper.waitFor(90, TimeUnit.SECONDS), log())
        assertEquals(1, helper.exitValue(), log())
        assertTrue(log().contains("failed: Leaf 1.11.5 didn't start."), log())
        assertEquals("1.11.4", windowsLeafVersion(leafFolder))
        assertEquals("1.11.5", windowsLeafVersion(File(apps, "Leaf.failed-1.11.5")))
        assertEquals(2, startedExes().size, log())

        windowsUpdates.finishAtStart("1.11.4", leafFolder)
        assertFalse(File(apps, "Leaf.failed-1.11.5").exists())
        assertEquals("Leaf 1.11.5 didn't start.", windowsUpdates.takeOutcome()?.reason)
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `portable - a file held open is waited for, and once the wait is over the old folder stays and starts`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        val unpacked = fakeLeafFolder(File(apps, "Leaf.update-1.11.5"), "1.11.5", withExe = true)
        val cfg = File(leafFolder, "app/Leaf.cfg")

        // Released after 3 seconds, within the wait: the swap goes on
        val heldBriefly = FileInputStream(cfg)
        val waiting = windowsUpdates(helper = true, waits = WindowsInstallWaits(forQuit = 60, forUnlock = 30, forStart = 30, forSlowStart = 30))
        val helper = waiting.startInstall(WindowsInstallKind.PORTABLE, leafFolder, unpacked, "1.11.4", "1.11.5", pid = NO_PROCESS, reopen = false)
            .also { processes += it }
        Thread.sleep(3_000)
        assertEquals("1.11.4", windowsLeafVersion(leafFolder))
        heldBriefly.close()

        assertTrue(helper.waitFor(60, TimeUnit.SECONDS), log())
        assertEquals(0, helper.exitValue(), log())
        assertEquals("1.11.5", windowsLeafVersion(leafFolder))

        // Held past the wait: nothing moves, and the Leaf that was there starts again
        val other = File(apps, "Other").also { fakeLeafFolder(it, "1.11.4", withExe = true) }
        val otherUnpacked = fakeLeafFolder(File(apps, "Other.update-1.11.5"), "1.11.5", withExe = true)
        FileInputStream(File(other, "app/Leaf.cfg")).use {
            val giving = windowsUpdates(helper = true, waits = WindowsInstallWaits(forQuit = 60, forUnlock = 2, forStart = 30, forSlowStart = 30))
            val second = giving.startInstall(WindowsInstallKind.PORTABLE, other, otherUnpacked, "1.11.4", "1.11.5", pid = NO_PROCESS)
                .also { processes += it }

            assertTrue(second.waitFor(60, TimeUnit.SECONDS), log())
            assertEquals(1, second.exitValue(), log())
        }
        assertTrue(log().contains("failed: Leaf couldn't move ${other.path} aside, as a file in it is in use."), log())
        assertEquals("1.11.4", windowsLeafVersion(other))
        assertEquals(listOf(File(other, "Leaf.exe").path), startedExes())
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `a Leaf that doesn't quit is left as it is`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        val unpacked = fakeLeafFolder(File(apps, "Leaf.update-1.11.5"), "1.11.5", withExe = true)
        val leaf = startFakeLeaf(leafFolder, seconds = 120)
        val windowsUpdates = windowsUpdates(helper = true, waits = WindowsInstallWaits(forQuit = 2))

        val helper = windowsUpdates.startInstall(WindowsInstallKind.PORTABLE, leafFolder, unpacked, "1.11.4", "1.11.5", pid = leaf.pid())
            .also { processes += it }

        assertTrue(helper.waitFor(60, TimeUnit.SECONDS), log())
        assertEquals(1, helper.exitValue(), log())
        assertTrue(log().contains("failed: Leaf 1.11.4 didn't quit."), log())
        assertEquals("1.11.4", windowsLeafVersion(leafFolder))
        assertTrue(unpacked.exists())
        assertFalse(started.exists())
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `setup - once Leaf quits, the installer runs silently, and Leaf starts on the version it installed`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        val setup = standInSetup(exitCode = 0, installs = "1.11.5")
        val leaf = startFakeLeaf(leafFolder, seconds = 2)
        val windowsUpdates = windowsUpdates(helper = true)

        val helper = windowsUpdates.startInstall(WindowsInstallKind.SETUP, leafFolder, setup, "1.11.4", "1.11.5", pid = leaf.pid())
            .also { processes += it }

        assertTrue(helper.waitFor(60, TimeUnit.SECONDS), log())
        assertEquals(0, helper.exitValue(), log())
        assertEquals("1.11.5", windowsLeafVersion(leafFolder))
        assertEquals(listOf(File(leafFolder, "Leaf.exe").path), startedExes())

        val arguments = File(setup.parentFile, "setup-arguments.txt").readText()
        for (argument in listOf("/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/NOCLOSEAPPLICATIONS", "/LOG=")) {
            assertTrue(arguments.contains(argument), arguments)
        }

        windowsUpdates.finishAtStart("1.11.5", leafFolder)
        assertFalse(setup.exists())
        assertEquals(true, windowsUpdates.takeOutcome()?.isUpdated)
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `setup - a declined administrator prompt brings the old Leaf back, which says so and keeps the installer`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        // Inno Setup's exit code when the prompt is declined
        val setup = standInSetup(exitCode = 2, installs = null)
        val leaf = startFakeLeaf(leafFolder, seconds = 1)
        val windowsUpdates = windowsUpdates(helper = true)

        val helper = windowsUpdates.startInstall(WindowsInstallKind.SETUP, leafFolder, setup, "1.11.4", "1.11.5", pid = leaf.pid())
            .also { processes += it }

        assertTrue(helper.waitFor(60, TimeUnit.SECONDS), log())
        assertEquals(1, helper.exitValue(), log())
        assertEquals(listOf(File(leafFolder, "Leaf.exe").path), startedExes())

        windowsUpdates.finishAtStart("1.11.4", leafFolder)
        assertTrue(setup.exists())
        assertEquals("Windows wasn't given permission to install Leaf 1.11.5.", windowsUpdates.takeOutcome()?.reason)
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `setup - an installer that fails, or ends without installing the version, says so`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)

        val failing = windowsUpdates(helper = true)
        failing.startInstall(WindowsInstallKind.SETUP, leafFolder, standInSetup(exitCode = 4, installs = null), "1.11.4", "1.11.5", pid = NO_PROCESS)
            .also { processes += it }
            .waitFor(60, TimeUnit.SECONDS)
        assertTrue(log().contains("failed: The installer of Leaf 1.11.5 stopped with exit code 4."), log())

        val notInstalling = windowsUpdates(helper = true)
        notInstalling.startInstall(WindowsInstallKind.SETUP, leafFolder, standInSetup(exitCode = 0, installs = "1.11.3"), "1.11.4", "1.11.5", pid = NO_PROCESS)
            .also { processes += it }
            .waitFor(60, TimeUnit.SECONDS)
        assertTrue(log().contains("failed: The installer ended, but ${leafFolder.path} has Leaf 1.11.3, not 1.11.5."), log())
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `setup - an installer that changed after Leaf checked it doesn't run`() {
        fakeLeafFolder(leafFolder, "1.11.4", withExe = true)
        val setup = standInSetup(exitCode = 0, installs = "1.11.5")
        val leaf = startFakeLeaf(leafFolder, seconds = 3)
        val windowsUpdates = windowsUpdates(helper = true)

        val helper = windowsUpdates.startInstall(WindowsInstallKind.SETUP, leafFolder, setup, "1.11.4", "1.11.5", pid = leaf.pid())
            .also { processes += it }
        // While the helper waits for Leaf to quit
        setup.appendText("rem changed\r\n")

        assertTrue(helper.waitFor(60, TimeUnit.SECONDS), log())
        assertTrue(log().contains("failed: The installer of Leaf 1.11.5 changed after Leaf checked it."), log())
        assertFalse(File(setup.parentFile, "setup-arguments.txt").exists())
        assertEquals("1.11.4", windowsLeafVersion(leafFolder))
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `the real Windows PowerShell runs the helper's check`() {
        assertNull(windowsUpdates(helper = true).whyHelperCantRun())
    }

    // Helpers

    /**
     * With [helper], the real Windows PowerShell and the stand-in that notes where Leaf starts; otherwise a shell that
     * passes the helper's check, as PowerShell would.
     */
    private fun windowsUpdates(helper: Boolean = false, waits: WindowsInstallWaits = WindowsInstallWaits()): WindowsUpdates =
        if (helper) {
            WindowsUpdates(
                updatesFolder = { updates },
                powershell = listOf(windowsPowerShell()),
                environment = mapOf("LEAF_UPDATE_START" to startStandIn().path),
                waits = waits,
            )
        } else {
            WindowsUpdates(
                updatesFolder = { updates },
                powershell = if (isWindows) listOf(windowsPowerShell()) else listOf("/bin/sh", "-c", "echo ok", "sh"),
            )
        }

    private val isWindows = System.getProperty("os.name").startsWith("Windows")

    private fun record(install: WindowsInstallRecord) {
        updates.mkdirs()
        File(updates, "install.json").writeText(kotlinx.serialization.json.Json.encodeToString(WindowsInstallRecord.serializer(), install))
    }

    private fun log(): String = File(updates, "install.log").takeIf { it.isFile }?.readText().orEmpty() +
        File(updates, "install-windows.out").takeIf { it.isFile }?.readText().orEmpty()

    private fun awaitLog(line: String) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)

        while (!log().contains(line)) {
            check(System.nanoTime() < until) { "No \"$line\" in the log:\n${log()}" }
            Thread.sleep(100)
        }
    }

    private fun awaitStarted(exe: File) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)

        while (exe.path !in startedExes()) {
            check(System.nanoTime() < until) { "$exe didn't start:\n${log()}" }
            Thread.sleep(100)
        }
    }

    private fun startedExes(): List<String> = started.takeIf { it.isFile }?.readLines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    /** A stand-in for starting Leaf, which notes the path that it was given. */
    private fun startStandIn(): File = File(dir, "start-leaf.cmd").apply {
        if (!exists()) writeText("@echo off\r\n>> \"${started.path}\" echo %~1\r\n")
    }

    /**
     * A stand-in for the release's installer, in the updates folder: it notes its arguments, writes Leaf's configuration
     * file with [installs] (when not null), and ends with [exitCode].
     */
    private fun standInSetup(exitCode: Int, installs: String?): File {
        val folder = File(updates, "setup-${System.nanoTime()}").apply { mkdirs() }
        val cfg = File(leafFolder, "app\\Leaf.cfg")
        val install = installs?.let { "> \"${cfg.path}\" echo java-options=-Djpackage.app-version=$it\r\n" }.orEmpty()

        return File(folder, "setup.cmd").apply {
            writeText("@echo off\r\n> \"%~dp0setup-arguments.txt\" echo %*\r\n${install}exit /b $exitCode\r\n")
        }
    }

    private fun fakeLeafFolder(folder: File, version: String, withExe: Boolean = false): File {
        File(folder, "app").mkdirs()
        File(folder, "app/Leaf.cfg").writeText(cfgOf(version))

        if (withExe) {
            fakeLeafExe.copyTo(File(folder, "Leaf.exe"), overwrite = true)
        } else {
            File(folder, "Leaf.exe").writeText("MZ")
        }

        return folder
    }

    /** Leaf.exe from [folder], which sleeps for [seconds], so that the helper waits for it as for Leaf. */
    private fun startFakeLeaf(folder: File, seconds: Int): Process =
        ProcessBuilder(File(folder, "Leaf.exe").path, seconds.toString()).start().also { processes += it }

    private fun releaseZip(version: String, separator: String = "/"): File = zipOf(
        File(dir, "Leaf-$version-windows-x64-portable.zip"),
        mapOf(
            "Leaf.exe" to "MZ",
            "app${separator}Leaf.cfg" to cfgOf(version),
            "runtime${separator}bin${separator}java.dll" to "MZ",
        ),
    )

    private fun zipOf(zip: File, entries: Map<String, String>): File {
        ZipOutputStream(zip.outputStream()).use { out ->
            for ((name, content) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(content.toByteArray())
                out.closeEntry()
            }
        }

        return zip
    }

    private fun variablesIn(file: File): Map<String, String> = file.readLines()
        .filter { '=' in it }
        .associate { it.substringBefore('=') to it.substringAfter('=') }

    private fun sha256Hex(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    companion object {
        /** No process has it: Windows' process IDs are multiples of 4. */
        private const val NO_PROCESS = 999_999_999L

        private fun cfgOf(version: String) =
            "[Application]\r\napp.mainclass=dev.app.leaf.MainKt\r\n\r\n[JavaOptions]\r\njava-options=-Djpackage.app-version=$version\r\n"

        /** A Leaf.exe that sleeps for as many seconds as its argument says, compiled by Windows PowerShell once. */
        private val fakeLeafExe: File by lazy {
            val folder = kotlin.io.path.createTempDirectory("fake-leaf").toFile().apply { deleteOnExit() }
            val exe = File(folder, "Leaf.exe")
            val script = File(folder, "compile.ps1")
            script.writeText(
                """
                param([string] ${'$'}out)
                Add-Type -OutputType ConsoleApplication -OutputAssembly ${'$'}out -TypeDefinition @'
                public static class FakeLeaf {
                    public static void Main(string[] args) {
                        int seconds = args.Length > 0 ? int.Parse(args[0]) : 600;
                        System.Threading.Thread.Sleep(seconds * 1000);
                    }
                }
                '@
                """.trimIndent() + "\r\n",
            )
            val process = ProcessBuilder(windowsPowerShell(), "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.path, "-out", exe.path)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.readAllBytes().toString(Charsets.UTF_8)
            check(process.waitFor(120, TimeUnit.SECONDS) && exe.isFile) { "Compiling a stand-in Leaf.exe failed: $output" }
            exe
        }
    }
}
