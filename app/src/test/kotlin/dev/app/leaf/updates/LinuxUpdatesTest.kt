// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.common.storage.PACKAGED_JAR_ATTRIBUTE
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.TimeUnit
import java.util.jar.Attributes
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.zip.ZipEntry

/**
 * Installing an update on Linux (docs/fork/auto-update.md, section 17): the jar copied next to the running one, checked,
 * and swapped in by a script once Leaf has quit; the `.deb` checked with dpkg-deb and installed with pkexec and apt-get.
 * java, pkexec, apt-get, dpkg-deb and dpkg-query are stand-ins that note their arguments; the test plays the new Leaf.
 */
@DisabledOnOs(OS.WINDOWS)
class LinuxUpdatesTest {
    @TempDir
    lateinit var dir: File

    private val updates get() = File(dir, "updates")
    private val apps get() = File(dir, "apps").apply { mkdirs() }
    private val started get() = File(dir, "started.log")
    private val leafProcesses = mutableListOf<Process>()

    @AfterEach
    fun tearDown() {
        leafProcesses.forEach { it.destroyForcibly() }
        // An install script, and the Leafs it started, outlive a test that ended early
        ProcessBuilder("pkill", "-f", dir.path).start().waitFor()
        apps.setWritable(true)
    }

    // Where Leaf is

    @Test
    fun `the jar is the packaged jar that Leaf's classes come from, a link followed to its file`() {
        val jar = leafJar(File(apps, "Leaf-1.10.0-linux-x86_64.jar"), "1.10.0")
        val link = File(dir, "leaf.jar").also { Files.createSymbolicLink(it.toPath(), jar.toPath()) }

        assertEquals(jar.canonicalFile, linuxJarOf(jar))
        assertEquals(jar.canonicalFile, linuxJarOf(link), "a link is followed, so that it goes on pointing at Leaf")
        assertNull(linuxJarOf(File(dir, "classes")), "a dev run's classes")
        assertNull(linuxJarOf(File(dir, "other.jar").apply { writeText("not a jar") }))
        assertNull(linuxJarOf(null))
    }

    @Test
    fun `a jar whose folder can't be written is installed by hand`() {
        val jar = File("/opt/apps/Leaf.jar")

        assertEquals(LinuxJarPlace.Updatable(jar), linuxJarPlace(jar) { true })
        val notWritable = assertInstanceOf(LinuxJarPlace.ByHand::class.java, linuxJarPlace(jar) { false })
        assertEquals("Leaf can't write to /opt/apps.", notWritable.reason)
        assertEquals(LinuxJarPlace.ByHand("Leaf can't tell which jar runs it."), linuxJarPlace(null))
    }

    // Preparing the jar

    @Test
    fun `the release's jar is copied next to the running one with its permissions, checked, and the download deleted`(): Unit =
        runBlocking {
            val jar = leafJar(File(apps, "Leaf-1.10.0-linux-x86_64.jar"), "1.10.0")
            Files.setPosixFilePermissions(jar.toPath(), PosixFilePermissions.fromString("rwxr-x---"))
            val download = leafJar(File(updates, "Leaf-1.11.0-linux-x86_64.jar"), "1.11.0")

            val prepared = assertInstanceOf(LinuxPrepared.Ready::class.java, linuxUpdates().prepareJar(download, jar, "1.11.0"))

            assertEquals(File(apps, ".Leaf-1.11.0.jar"), prepared.file)
            assertEquals("1.11.0", versionOf(prepared.file))
            assertEquals("rwxr-x---", PosixFilePermissions.toString(Files.getPosixFilePermissions(prepared.file.toPath())))
            assertFalse(download.exists())
            assertEquals("1.10.0", versionOf(jar), "the running jar isn't touched")
        }

    @Test
    fun `a jar that isn't Leaf's, or isn't the version, or a file that isn't a jar, is refused, and nothing is kept`(): Unit =
        runBlocking {
            val jar = leafJar(File(apps, "Leaf.jar"), "1.10.0")

            for ((download, says) in listOf(
                leafJar(File(updates, "a/Leaf-1.11.0-linux-x86_64.jar"), "1.12.0") to "is version 1.12.0, not 1.11.0",
                leafJar(File(updates, "b/Leaf-1.11.0-linux-x86_64.jar"), "1.11.0", packaged = false) to "isn't Leaf's jar",
                leafJar(File(updates, "c/Leaf-1.11.0-linux-x86_64.jar"), "1.11.0", mainClass = "com.example.Main") to
                    "isn't Leaf's jar",
                File(updates, "d/Leaf-1.11.0-linux-x86_64.jar").apply { parentFile.mkdirs(); writeText("not a jar") } to
                    "isn't a jar",
            )) {
                val refused = assertInstanceOf(LinuxPrepared.Refused::class.java, linuxUpdates().prepareJar(download, jar, "1.11.0"))

                assertTrue(refused.reason.contains(says), refused.reason)
                assertEquals(listOf("Leaf.jar"), apps.list()!!.toList())
                assertTrue(download.exists())
            }
        }

    // Installing the jar

    @Test
    fun `once Leaf quits, the new jar takes its place, starts with the same java and options, and deletes the old`() {
        val (jar, copy) = installedAndPrepared()
        val leaf = leafProcess()
        val linuxUpdates = linuxUpdates()

        linuxUpdates.startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), leaf.pid())
        Thread.sleep(500)
        assertEquals("1.10.0", jar.readText(), "nothing moves while Leaf runs")
        assertFalse(started.exists())

        leaf.destroy()
        awaitStarted(1)
        // The new Leaf starts
        linuxUpdates.finishAtStart("1.11.0", jar)
        awaitLog("updated to Leaf 1.11.0")

        assertEquals("1.11.0", jar.readText())
        assertEquals(listOf("1.11.0 -Xmx2g --enable-native-access=ALL-UNNAMED -jar ${jar.path}"), started.readLines())
        assertEquals(listOf(jar.name), apps.list()!!.toList())
        assertEquals(InstallOutcome("1.10.0", "1.11.0", isUpdated = true), linuxUpdates.takeOutcome())
        assertNull(linuxUpdates.takeOutcome(), "told once")
    }

    @Test
    fun `when Leaf quits for good, the new jar takes its place unstarted, and finishes at its first start`() {
        val (jar, copy) = installedAndPrepared()
        val leaf = leafProcess()
        val linuxUpdates = linuxUpdates()

        linuxUpdates.startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), leaf.pid(), reopen = false)
        leaf.destroy()
        awaitLog("Leaf 1.11.0 deletes Leaf 1.10.0 when it first starts")

        assertEquals("1.11.0", jar.readText())
        assertTrue(File(apps, ".Leaf-1.10.0-old.jar").isFile, "the old jar waits for the new one's start")
        // Time for the script to have put the old one back, which it mustn't
        Thread.sleep(1500)
        assertEquals("1.11.0", jar.readText())
        assertFalse(started.exists(), "nothing is started")

        // The user starts Leaf later
        linuxUpdates.finishAtStart("1.11.0", jar)

        assertEquals(listOf(jar.name), apps.list()!!.toList())
        assertEquals(InstallOutcome("1.10.0", "1.11.0", isUpdated = true), linuxUpdates.takeOutcome())
    }

    @Test
    fun `a new jar that doesn't start is put aside, and the old one comes back, starts, and says why`() {
        val (jar, copy) = installedAndPrepared()
        val leaf = leafProcess()
        val linuxUpdates = linuxUpdates()
        File(dir, "java-mode").writeText("exits")

        linuxUpdates.startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), leaf.pid())
        leaf.destroy()
        awaitLog("failed: Leaf 1.11.0 didn't start.")
        awaitStarted(2)

        assertEquals("1.10.0", jar.readText())
        assertEquals(listOf("1.11.0", "1.10.0"), started.readLines().map { it.substringBefore(" ") })
        assertTrue(File(apps, ".Leaf-1.11.0-failed.jar").isFile)

        // The old Leaf starts
        linuxUpdates.finishAtStart("1.10.0", jar)

        assertEquals(listOf(jar.name), apps.list()!!.toList())
        assertEquals(
            InstallOutcome("1.10.0", "1.11.0", isUpdated = false, reason = "Leaf 1.11.0 didn't start."),
            linuxUpdates.takeOutcome(),
        )
    }

    @Test
    fun `a new Leaf that starts slowly is waited for, not undone`() {
        val (jar, copy) = installedAndPrepared()
        val leaf = leafProcess()
        val linuxUpdates = linuxUpdates()

        linuxUpdates.startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), leaf.pid())
        leaf.destroy()
        awaitStarted(1)
        // Past the script's first wait (1 s), while the new Leaf runs
        Thread.sleep(2500)
        linuxUpdates.finishAtStart("1.11.0", jar)
        awaitLog("updated to Leaf 1.11.0")

        assertEquals("1.11.0", jar.readText())
        assertEquals(1, started.readLines().size)
        assertEquals(InstallOutcome("1.10.0", "1.11.0", isUpdated = true), linuxUpdates.takeOutcome())
    }

    @Test
    fun `a jar that can't be moved stays, and the old Leaf starts again and says why`() {
        val (jar, copy) = installedAndPrepared()
        val leaf = leafProcess()
        val linuxUpdates = linuxUpdates()
        apps.setWritable(false)

        linuxUpdates.startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), leaf.pid())
        leaf.destroy()
        awaitLog("failed: Leaf couldn't move ${jar.path} aside.")
        awaitStarted(1)
        apps.setWritable(true)

        assertEquals("1.10.0", jar.readText())
        assertEquals("1.10.0", started.readLines().single().substringBefore(" "))
        linuxUpdates.finishAtStart("1.10.0", jar)
        assertEquals(
            InstallOutcome("1.10.0", "1.11.0", isUpdated = false, reason = "Leaf couldn't move ${jar.path} aside."),
            linuxUpdates.takeOutcome(),
        )
        assertEquals(listOf(jar.name), apps.list()!!.toList(), "the prepared jar goes")
    }

    @Test
    fun `a Leaf that has ended counts as quit though nothing has reaped its process yet`() {
        val (jar, copy) = installedAndPrepared()
        val zombie = zombieLeaf()

        linuxUpdates().startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), zombie)
        awaitStarted(1)

        assertEquals("1.11.0", jar.readText())
    }

    @Test
    fun `a Leaf that doesn't quit has nothing moved`() {
        val (jar, copy) = installedAndPrepared()
        val leaf = leafProcess()

        linuxUpdates().startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), leaf.pid())
        awaitLog("failed: Leaf 1.10.0 didn't quit.")

        assertEquals("1.10.0", jar.readText())
        assertTrue(copy.isFile)
        assertFalse(started.exists())
    }

    @Test
    fun `another Leaf, or another jar of the new version, leaves the install as it is`() {
        val (jar, copy) = installedAndPrepared()
        val linuxUpdates = linuxUpdates()
        linuxUpdates.startJarInstall(jar, copy, "1.10.0", "1.11.0", javaCommand(), pid = Long.MAX_VALUE, reopen = false)
        val record = File(updates, InstallFiles.RECORD)
        awaitLog("Leaf 1.11.0 deletes Leaf 1.10.0 when it first starts")

        linuxUpdates.finishAtStart("1.12.0-dev", jar)
        linuxUpdates.finishAtStart("1.11.0", File(dir, "elsewhere/Leaf.jar"))

        assertTrue(record.isFile)
        assertNull(linuxUpdates.takeOutcome())

        record.writeText("{ not json")
        linuxUpdates.finishAtStart("1.11.0", jar)
        assertFalse(record.exists())
        assertNull(linuxUpdates.takeOutcome())
    }

    // Preparing the .deb

    @Test
    fun `the release's deb is checked with dpkg-deb and stays where apt installs it from`(): Unit = runBlocking {
        val deb = deb("leaf", "1.11.0-1", "amd64")

        assertEquals(LinuxPrepared.Ready(deb), linuxUpdates().prepareDeb(deb, "1.11.0", "amd64"))
        assertTrue(deb.isFile)
        assertEquals(listOf("--field ${deb.path} Package Version Architecture"), File(dir, "dpkg-deb.log").readLines())
    }

    @Test
    fun `a deb of another package, version or CPU, or a file that isn't a package, is refused`(): Unit = runBlocking {
        for ((deb, says) in listOf(
            deb("other", "1.11.0-1", "amd64") to "is the package other, not Leaf's",
            deb("leaf", "1.11.1-1", "amd64") to "is version 1.11.1-1, not 1.11.0",
            deb("leaf", "1.11.0-1", "arm64") to "is for arm64, not amd64",
            File(updates, "Leaf-1.11.0-linux-amd64.deb").apply { parentFile.mkdirs(); writeText("not a package") } to
                "isn't a package that apt can install",
        )) {
            val refused = assertInstanceOf(LinuxPrepared.Refused::class.java, linuxUpdates().prepareDeb(deb, "1.11.0", "amd64"))

            assertTrue(refused.reason.contains(says), refused.reason)
        }

        val noDpkg = LinuxUpdates({ updates }, programs().copy(dpkgDeb = File(dir, "missing").path))
        assertInstanceOf(LinuxPrepared.Failed::class.java, noDpkg.prepareDeb(deb("leaf", "1.11.0-1", "amd64"), "1.11.0", "amd64"))
    }

    @Test
    fun `a deb's version is the release's, with jpackage's release number or without`() {
        assertTrue(isDebVersionOf("1.11.0-1", "1.11.0"))
        assertTrue(isDebVersionOf("1.11.0", "1.11.0"))
        assertTrue(isDebVersionOf("1.11.0-12", "1.11.0"))
        assertFalse(isDebVersionOf("1.11.0-rc1", "1.11.0"))
        assertFalse(isDebVersionOf("1.11.01-1", "1.11.0"))
        assertFalse(isDebVersionOf("1x11.0-1", "1.11.0"))
        assertEquals(
            mapOf("Package" to "leaf", "Version" to "1.11.0-1", "Architecture" to "amd64"),
            debFields("Package: leaf\nVersion: 1.11.0-1\nArchitecture: amd64\n"),
        )
    }

    // Installing the .deb

    @Test
    fun `pkexec runs apt-get on the deb, and the package must then be the new version`(): Unit = runBlocking {
        val deb = deb("leaf", "1.11.0-1", "amd64")
        val programs = programs()

        assertEquals(DebInstall.Installed, LinuxUpdates({ updates }, programs).installDeb(deb, "1.11.0"))

        assertEquals(
            listOf("${programs.aptGet} install -y -o DPkg::Lock::Timeout=120 ${deb.absolutePath}"),
            File(dir, "pkexec.log").readLines(),
        )
        assertEquals(listOf("install -y -o DPkg::Lock::Timeout=120 ${deb.absolutePath}"), File(dir, "apt-get.log").readLines())

        // apt-get says it went well, but the package isn't the release's
        File(dir, "apt-installs").writeText("1.10.0-1")
        val wrong = assertInstanceOf(DebInstall.Failed::class.java, LinuxUpdates({ updates }, programs).installDeb(deb, "1.11.0"))
        assertEquals("apt-get ran, but Leaf's package is at version 1.10.0-1, not 1.11.0.", wrong.reason)
    }

    @Test
    fun `a closed password prompt changes nothing, and a missing prompt goes to the terminal`(): Unit = runBlocking {
        val deb = deb("leaf", "1.11.0-1", "amd64")
        val linuxUpdates = linuxUpdates()

        pkexecAnswers(126, "Error executing command as another user: Request dismissed")
        assertEquals(DebInstall.Dismissed, linuxUpdates.installDeb(deb, "1.11.0"))

        pkexecAnswers(127, "Error executing command as another user: No authentication agent found.")
        assertEquals(DebInstall.NoPasswordPrompt, linuxUpdates.installDeb(deb, "1.11.0"))

        // Ubuntu 24.04's pkexec, started without a terminal, as a desktop starts Leaf
        pkexecAnswers(
            127,
            "Error creating textual authentication agent: Error opening current controlling terminal for the process " +
                "(`/dev/tty'): No such device or address",
        )
        assertEquals(DebInstall.NoPasswordPrompt, linuxUpdates.installDeb(deb, "1.11.0"))

        assertFalse(File(dir, "apt-get.log").exists(), "apt-get never ran")

        val noPkexec = LinuxUpdates({ updates }, programs().copy(pkexec = null))
        assertEquals(DebInstall.NoPasswordPrompt, noPkexec.installDeb(deb, "1.11.0"))
    }

    @Test
    fun `a refused password or a failing apt-get says why, with what they printed`(): Unit = runBlocking {
        val deb = deb("leaf", "1.11.0-1", "amd64")
        val linuxUpdates = linuxUpdates()

        pkexecAnswers(127, "Error executing command as another user: Not authorized\n\nThis incident has been reported.")
        val notAuthorized = assertInstanceOf(DebInstall.Failed::class.java, linuxUpdates.installDeb(deb, "1.11.0"))
        assertEquals("Error executing command as another user: Not authorized", notAuthorized.reason)

        File(dir, "pkexec-answer").delete()
        File(dir, "apt-fails").writeText(
            "Reading package lists...\nE: Could not get lock /var/lib/dpkg/lock-frontend. It is held by process 4242 (unattended-upgr)\n",
        )
        val locked = assertInstanceOf(DebInstall.Failed::class.java, linuxUpdates.installDeb(deb, "1.11.0"))
        assertEquals("Could not get lock /var/lib/dpkg/lock-frontend. It is held by process 4242 (unattended-upgr)", locked.reason)
        assertTrue(locked.details!!.startsWith("Reading package lists..."), locked.details)

        File(dir, "apt-fails").writeText("")
        val quiet = assertInstanceOf(DebInstall.Failed::class.java, linuxUpdates.installDeb(deb, "1.11.0"))
        assertEquals("apt-get stopped with exit code 100.", quiet.reason)
        assertNull(quiet.details)
    }

    @Test
    fun `the terminal's command names the deb from the home folder, and quotes what a shell would split`() {
        val linuxUpdates = linuxUpdates()

        assertEquals(
            "sudo apt install ~/.config/leaf/updates/Leaf-1.11.0-linux-amd64.deb",
            linuxUpdates.aptInstallCommand(File("/home/ana/.config/leaf/updates/Leaf-1.11.0-linux-amd64.deb"), "/home/ana"),
        )
        assertEquals(
            "sudo apt install /data/leaf/updates/Leaf-1.11.0-linux-amd64.deb",
            linuxUpdates.aptInstallCommand(File("/data/leaf/updates/Leaf-1.11.0-linux-amd64.deb"), "/home/ana"),
        )
        assertEquals(
            "sudo apt install '/home/ana/My Config/leaf/updates/Leaf-1.11.0-linux-amd64.deb'",
            linuxUpdates.aptInstallCommand(File("/home/ana/My Config/leaf/updates/Leaf-1.11.0-linux-amd64.deb"), "/home/ana"),
        )
        assertEquals("'/tmp/it'\\''s/a.deb'", shownPath("/tmp/it's/a.deb", "/home/ana"))
        assertEquals("/home/ana2/a.deb", shownPath("/home/ana2/a.deb", "/home/ana"), "not under the home folder")
    }

    @Test
    fun `once Leaf quits after apt, its launcher starts again`() {
        val launcher = File(dir, "bin/Leaf").apply {
            parentFile.mkdirs()
            writeText("#!/bin/sh\necho launched >> '${started.path}'\n")
            setExecutable(true)
        }
        val leaf = leafProcess()

        linuxUpdates().startRestart(launcher, "1.11.0", leaf.pid())
        Thread.sleep(500)
        assertFalse(started.exists(), "not while Leaf runs")

        leaf.destroy()
        awaitStarted(1)
        awaitLog("started Leaf 1.11.0")
    }

    @Test
    fun `the deb's next start of the new version says Leaf was updated and deletes the package, and earlier ones wait`() {
        val deb = deb("leaf", "1.11.0-1", "amd64")
        val launcher = File("/opt/leaf/bin/Leaf")
        val linuxUpdates = linuxUpdates()
        linuxUpdates.recordDeb(deb, launcher, from = "1.10.0", to = "1.11.0")

        // The user hasn't installed it yet, or another Leaf runs
        linuxUpdates.finishAtStart("1.10.0", launcher)
        linuxUpdates.finishAtStart("1.11.0", File(dir, "Leaf"))
        assertNull(linuxUpdates.takeOutcome())
        assertTrue(deb.isFile)

        linuxUpdates.finishAtStart("1.11.0", launcher)

        assertFalse(deb.exists())
        assertFalse(File(updates, InstallFiles.RECORD).exists())
        assertEquals(InstallOutcome("1.10.0", "1.11.0", isUpdated = true), linuxUpdates.takeOutcome())
    }

    @Test
    fun `a deb that won't be installed is deleted with its record`() {
        val deb = deb("leaf", "1.11.0-1", "amd64")
        val linuxUpdates = linuxUpdates()
        linuxUpdates.recordDeb(deb, File("/opt/leaf/bin/Leaf"), from = "1.10.0", to = "1.11.0")

        linuxUpdates.discardDeb(deb)

        assertFalse(deb.exists())
        assertFalse(File(updates, InstallFiles.RECORD).exists())
    }

    @Test
    fun `programs are found on the PATH, then in the system's folders`() {
        val bin = File(dir, "bin").apply { mkdirs() }
        val tool = File(bin, "leaf-tool").apply { writeText("#!/bin/sh\n"); setExecutable(true) }
        File(bin, "not-executable").writeText("")

        assertEquals(tool.path, linuxProgram("leaf-tool", "relative:${bin.path}"))
        assertNull(linuxProgram("not-executable", bin.path))
        // /usr/bin comes first: Ubuntu has sh there and in /bin, which links to it; macOS only in /bin
        val systemSh = listOf("/usr/bin/sh", "/bin/sh").first { File(it).isFile }
        assertEquals(systemSh, linuxProgram("sh", null))
        assertNull(linuxProgram("leaf-tool-that-isnt-there", bin.path))
    }

    // Helpers

    private fun linuxUpdates() = LinuxUpdates(
        updatesFolder = { updates },
        programs = programs(),
        waits = InstallWaits(forQuit = 2, forStart = 1, forSlowStart = 10),
    )

    /** Stand-ins for pkexec, apt-get, dpkg-deb and dpkg-query, each noting its arguments in `<name>.log`. */
    private fun programs(): LinuxPrograms = LinuxPrograms(
        // Answers as pkexec-answer says (its code on the first line, then what to print), else runs the command
        pkexec = script(
            "pkexec",
            """
            if [ -f '$dir/pkexec-answer' ]; then code=${'$'}(head -n 1 '$dir/pkexec-answer'); tail -n +2 '$dir/pkexec-answer'; exit "${'$'}code"; fi
            exec "${'$'}@"
            """,
        ),
        // Fails as apt-fails says; else installs the package's version, or the one in apt-installs
        aptGet = script(
            "apt-get",
            """
            if [ -f '$dir/apt-fails' ]; then cat '$dir/apt-fails'; exit 100; fi
            for last; do :; done
            echo "Reading package lists..."
            if [ -f '$dir/apt-installs' ]; then cat '$dir/apt-installs' > '$dir/installed'; else sed -n 's/^Version: //p' "${'$'}last" > '$dir/installed'; fi
            """,
        ),
        // A "package" here is the text that dpkg-deb --field prints for it
        dpkgDeb = script(
            "dpkg-deb",
            """
            case "${'$'}(head -c 8 "${'$'}2")" in Package:) cat "${'$'}2" ;; *) echo "dpkg-deb: error: '${'$'}2' is not a Debian format archive" >&2; exit 2 ;; esac
            """,
        ),
        dpkgQuery = script("dpkg-query", "cat '$dir/installed' 2> /dev/null"),
    )

    private fun script(name: String, body: String): String = File(dir, "bin/$name").apply {
        parentFile.mkdirs()
        writeText("#!/bin/sh\necho \"${'$'}*\" >> '${dir.path}/$name.log'\n" + body.trimIndent() + "\n")
        setExecutable(true)
    }.path

    private fun pkexecAnswers(code: Int, message: String) = File(dir, "pkexec-answer").writeText("$code\n$message\n")

    /** A "package", which the stand-in dpkg-deb reads. */
    private fun deb(packageName: String, version: String, architecture: String): File =
        File(updates, "$packageName-$version-$architecture/Leaf-1.11.0-linux-amd64.deb").apply {
            parentFile.mkdirs()
            writeText("Package: $packageName\nVersion: $version\nArchitecture: $architecture\n")
        }

    /**
     * Stands in for Leaf's java, with two options: notes which Leaf it started (what the jar says) and its options, then
     * runs as java-mode says: `exits`, as a Leaf that doesn't start, or else for a while, as a Leaf that runs.
     */
    private fun javaCommand(): List<String> {
        val java = File(dir, "bin/java").apply {
            parentFile.mkdirs()
            writeText(
                """
                #!/bin/sh
                options=
                while [ ${'$'}# -gt 0 ]; do
                    case "${'$'}1" in -jar) jar=${'$'}2; shift 2 ;; *) options="${'$'}options ${'$'}1"; shift ;; esac
                done
                echo "${'$'}(cat "${'$'}jar")${'$'}options -jar ${'$'}jar" >> '${started.path}'
                if [ "${'$'}(cat '$dir/java-mode' 2> /dev/null)" = exits ]; then exit 1; fi
                sleep 8
                """.trimIndent() + "\n",
            )
        }

        return listOf("/bin/sh", java.path, "-Xmx2g", "--enable-native-access=ALL-UNNAMED")
    }

    /** The running Leaf 1.10.0's jar and the prepared 1.11.0 next to it, as files that say which they are. */
    private fun installedAndPrepared(): Pair<File, File> =
        File(apps, "Leaf-1.10.0-linux-x86_64.jar").apply { writeText("1.10.0") } to
            File(apps, ".Leaf-1.11.0.jar").apply { writeText("1.11.0") }

    /** A jar as `fatJarLinux` makes Leaf's, as far as the checks go. */
    private fun leafJar(
        file: File,
        version: String,
        packaged: Boolean = true,
        mainClass: String = "dev.app.leaf.MainKt",
    ): File {
        file.parentFile.mkdirs()
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            mainAttributes[Attributes.Name.MAIN_CLASS] = mainClass
            mainAttributes[Attributes.Name.IMPLEMENTATION_VERSION] = version
            if (packaged) mainAttributes[Attributes.Name(PACKAGED_JAR_ATTRIBUTE)] = "true"
        }

        JarOutputStream(file.outputStream(), manifest).use { jar ->
            jar.putNextEntry(ZipEntry("dev/app/leaf/version.txt"))
            jar.write(version.toByteArray())
            jar.closeEntry()
        }

        return file
    }

    private fun versionOf(jar: File): String? =
        java.util.jar.JarFile(jar).use { it.manifest.mainAttributes.getValue(Attributes.Name.IMPLEMENTATION_VERSION) }

    /**
     * A Leaf that has ended, but whose parent never reaps it, as when nothing waits for Leaf's process: a shell starts
     * it, then becomes sleep, which waits for no child, before Leaf ends. Its process number, which stays taken, is the zombie's.
     */
    private fun zombieLeaf(): Long {
        val parent = ProcessBuilder("sh", "-c", "sh -c 'sleep 0.5' & echo ${'$'}!; exec sleep 60").start().also { leafProcesses += it }
        val pid = parent.inputStream.bufferedReader().readLine().trim().toLong()
        await("the zombie") { ProcessBuilder("ps", "-o", "stat=", "-p", pid.toString()).start().inputStream.readAllBytes().toString(Charsets.UTF_8).trim().startsWith("Z") }

        return pid
    }

    /** Stands in for the running Leaf: a process that runs until it's ended. */
    private fun leafProcess(): Process = ProcessBuilder("sleep", "60").start().also { leafProcesses += it }

    private fun awaitStarted(count: Int) = await("$count Leafs started") { started.isFile && started.readLines().size >= count }

    private fun awaitLog(line: String) = await("the log saying $line") {
        File(updates, InstallFiles.LOG).let { it.isFile && it.readText().contains(line) }
    }

    private fun await(what: String, until: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)

        while (!until()) {
            check(System.nanoTime() < end) {
                "No $what. The log: " + File(updates, InstallFiles.LOG).takeIf { it.isFile }?.readText()
            }
            Thread.sleep(50)
        }
    }
}
