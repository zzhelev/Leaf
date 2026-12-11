// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.data.tab

import dev.app.leaf.data.git.IsolatedSystemReader
import dev.app.leaf.data.git.TestGitCli
import dev.app.leaf.data.git.testGitCli
import dev.app.leaf.data.git.testJGit
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.util.SystemReader
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * A repository with remotes `origin` and `origin-fork`, both with a `develop` branch: each remote lists the branches
 * that git has under `refs/remotes/<remote>/`, and no branch is listed twice. `origin` also listed `origin-fork`'s, so
 * the log had them twice on their commits, and Leaf crashed opening such a repository ("Key … was already used").
 */
@DisabledOnOs(OS.WINDOWS)
class RemotesWithSharedPrefixTest {
    @TempDir
    lateinit var tempDir: File

    private val originalReader: SystemReader = SystemReader.getInstance()
    private val globalConfig by lazy { File(tempDir, "config/global.gitconfig") }
    private val git by lazy { TestGitCli(globalConfig) }
    private val tab by lazy {
        TestTab(
            testJGit(),
            testGitCli(shellVariables = mapOf("GIT_CONFIG_GLOBAL" to globalConfig.path, "GIT_CONFIG_NOSYSTEM" to "1")),
        )
    }

    private val work by lazy { File(tempDir, "work") }

    @BeforeEach
    fun createRepositories() {
        SystemReader.setInstance(IsolatedSystemReader(File(tempDir, "config"), originalReader))

        for (name in listOf("origin", "origin-fork")) {
            val source = git.initRepository(File(tempDir, "$name-source"))
            File(source, "$name.txt").writeText("$name\n")
            git.run(source, "add", ".")
            git.run(source, "commit", "-m", "Work on $name")
            git.run(source, "branch", "develop")
            git.run(source, "branch", "feature/$name")
        }

        git.initRepository(work)

        for (name in listOf("origin", "origin-fork")) {
            git.run(work, "remote", "add", name, File(tempDir, "$name-source").path)
            git.run(work, "fetch", name)
        }

        git.run(work, "remote", "set-head", "origin", "develop")
        git.run(work, "remote", "set-head", "origin-fork", "develop")
    }

    @AfterEach
    fun tearDown() {
        tab.close()
        SystemReader.setInstance(originalReader)
    }

    @Test
    fun `each remote lists only its own branches, as git has them`(): Unit = runBlocking {
        tab.openRepository(work.path)

        val remotes = tab.awaitLoaded(tab.repositoryData.remotes) { remotes -> remotes.size == 2 }

        assertEquals(
            mapOf("origin" to gitRemoteBranches("origin"), "origin-fork" to gitRemoteBranches("origin-fork")),
            remotes.associate { info -> info.remote.name to info.branchesList.map { it.name }.sorted() },
        )
        assertEquals(
            listOf(
                "refs/remotes/origin-fork/HEAD",
                "refs/remotes/origin-fork/develop",
                "refs/remotes/origin-fork/feature/origin-fork",
                "refs/remotes/origin-fork/main",
            ),
            gitRemoteBranches("origin-fork"),
        )
    }

    @Test
    fun `the branches that the log puts on its commits have each name once`(): Unit = runBlocking {
        tab.openRepository(work.path)

        val remotes = tab.awaitLoaded(tab.repositoryData.remotes) { remotes -> remotes.size == 2 }
        val names = remotes.flatMap { it.branchesList }.map { it.name }

        assertEquals(names.distinct(), names)
        assertEquals(gitRemoteBranches(null), names.sorted())
    }

    /** The remote-tracking branches that git has for [remote], or for every remote, by full name and sorted. */
    private fun gitRemoteBranches(remote: String?): List<String> {
        val pattern = if (remote == null) "refs/remotes/" else "refs/remotes/$remote/"

        return git.run(work, "for-each-ref", "--format=%(refname)", pattern)
            .lines()
            .filter { it.isNotBlank() }
            .sorted()
    }
}
