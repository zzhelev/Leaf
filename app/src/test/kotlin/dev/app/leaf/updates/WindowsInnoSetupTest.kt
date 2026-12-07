// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.releasemanifest.ReleaseFileKind
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit
import dev.app.leaf.common.OS as LeafOS
import org.junit.jupiter.api.condition.OS as TestOS

/**
 * A silent upgrade with real Inno Setup installers (docs/fork/auto-update.md, section 18): the "Windows updates"
 * workflow builds two, 1.0.0 and 1.0.1, with `leaf.iss` as it is, from a stand-in Leaf, and names them in
 * `LEAF_TEST_INNO_SETUP_OLD` and `LEAF_TEST_INNO_SETUP_NEW`. GitHub's Windows runner has no administrator prompt to
 * answer, so the prompt itself is for a real Windows PC.
 */
@EnabledOnOs(TestOS.WINDOWS)
@EnabledIfEnvironmentVariable(named = "LEAF_TEST_INNO_SETUP_OLD", matches = ".+")
class WindowsInnoSetupTest {
    @TempDir
    lateinit var dir: File

    @Test
    fun `an installed Leaf takes the next release's installer silently, into the folder it was installed in`(): Unit = runBlocking {
        val oldSetup = File(System.getenv("LEAF_TEST_INNO_SETUP_OLD"))
        val newSetup = File(System.getenv("LEAF_TEST_INNO_SETUP_NEW"))
        // Not the default folder, and with a space: the upgrade must find it, as Leaf only knows where it runs from.
        // Outside the test's own folder, as the uninstaller isn't run: the runner is thrown away
        val folder = File("C:\\Leaf update test\\Leaf ${System.nanoTime()}")

        run(oldSetup.path, "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/DIR=${folder.path}")
        assertEquals("1.0.0", windowsLeafVersion(folder))
        val leafExe = File(folder, "Leaf.exe")
        assertEquals(
            ReleaseFileKind.WINDOWS_X64_SETUP,
            releaseFileKindOf(RunningLeaf(LeafOS.WINDOWS, "amd64", "1.0.0", leafExe.path, isPackagedJar = false)),
        )

        val updates = File(dir, "updates").apply { mkdirs() }
        val setup = newSetup.copyTo(File(updates, "Leaf-1.0.1-windows-x64-setup.exe"))
        val started = File(dir, "started.log")
        val start = File(dir, "start-leaf.cmd").apply { writeText("@echo off\r\n>> \"${started.path}\" echo %~1\r\n") }
        val windowsUpdates = WindowsUpdates(
            updatesFolder = { updates },
            powershell = listOf(windowsPowerShell()),
            environment = mapOf("LEAF_UPDATE_START" to start.path),
        )
        val installer = WindowsInstaller(windowsUpdates, WindowsInstallKind.SETUP, folder = { folder })

        assertNull(installer.whyByHand())
        val prepared = assertInstanceOf(InstallPreparation.Ready::class.java, installer.prepare(setup, "1.0.1")).prepared
        val leaf = ProcessBuilder(leafExe.path, "2").start()

        val helper = windowsUpdates.startInstall(WindowsInstallKind.SETUP, folder, prepared.copy, "1.0.0", "1.0.1", pid = leaf.pid())
        val log = { File(updates, "install.log").readText() + File(updates, "install-windows.out").readText() }

        try {
            assertTrue(helper.waitFor(5, TimeUnit.MINUTES), log())
        } finally {
            helper.descendants().forEach { it.destroyForcibly() }
            helper.destroyForcibly()
        }

        assertEquals(0, helper.exitValue(), log())
        assertEquals("1.0.1", windowsLeafVersion(folder))
        assertEquals(listOf(leafExe.path), started.readLines().map { it.trim() })
        assertTrue(File(updates, "setup.log").readText().contains("Installation process succeeded"), File(updates, "setup.log").readText())

        installer.finishAtStart("1.0.1")
        assertEquals(InstallOutcome("1.0.0", "1.0.1", isUpdated = true), installer.takeOutcome())
        assertTrue(!setup.exists())
    }

    private fun run(vararg command: String) {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.readAllBytes().toString(Charsets.UTF_8)

        assertTrue(process.waitFor(5, TimeUnit.MINUTES), output)
        assertEquals(0, process.exitValue(), output)
    }
}
