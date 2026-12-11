// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.domain.remote

import dev.app.leaf.domain.models.Branch
import dev.app.leaf.domain.models.Remote
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Which remote each remote-tracking branch belongs to, so that no branch is listed under two remotes. */
class RemoteBranchesTest {
    private fun remote(name: String) = Remote(name, fetchUri = "ssh://host/$name.git", pushUri = "ssh://host/$name.git")

    private fun branch(name: String) = Branch(hash = "a".repeat(40), name = name, isLocal = false)

    private fun namesByRemote(remotes: List<Remote>, branches: List<String>): Map<String, List<String>> =
        remoteInfosOf(remotes, branches.map(::branch)).associate { info ->
            info.remote.name to info.branchesList.map { it.name }
        }

    @Test
    fun `a remote whose name starts another remote's name has only its own branches`() {
        val branches = listOf(
            "refs/remotes/origin/HEAD",
            "refs/remotes/origin/develop",
            "refs/remotes/origin/main",
            "refs/remotes/origin-fork/HEAD",
            "refs/remotes/origin-fork/develop",
            "refs/remotes/origin-fork/feature/auth",
        )

        assertEquals(
            mapOf(
                "origin" to listOf("refs/remotes/origin/HEAD", "refs/remotes/origin/develop", "refs/remotes/origin/main"),
                "origin-fork" to listOf(
                    "refs/remotes/origin-fork/HEAD",
                    "refs/remotes/origin-fork/develop",
                    "refs/remotes/origin-fork/feature/auth",
                ),
            ),
            namesByRemote(listOf(remote("origin"), remote("origin-fork")), branches),
        )
    }

    @Test
    fun `whichever order the remotes come in, each branch is listed once`() {
        val branches = listOf("refs/remotes/origin-fork/develop", "refs/remotes/origin/develop")

        for (remotes in listOf(listOf("origin", "origin-fork"), listOf("origin-fork", "origin"))) {
            val infos = remoteInfosOf(remotes.map(::remote), branches.map(::branch))

            assertEquals(remotes, infos.map { it.remote.name })
            assertEquals(branches.sorted(), infos.flatMap { it.branchesList }.map { it.name }.sorted())
        }
    }

    @Test
    fun `a branch of a remote whose name has a slash goes to that remote, not to the one its name starts with`() {
        assertEquals(
            mapOf(
                "team" to listOf("refs/remotes/team/main"),
                "team/fork" to listOf("refs/remotes/team/fork/main", "refs/remotes/team/fork/feature/x"),
            ),
            namesByRemote(
                listOf(remote("team"), remote("team/fork")),
                listOf("refs/remotes/team/main", "refs/remotes/team/fork/main", "refs/remotes/team/fork/feature/x"),
            ),
        )
    }

    @Test
    fun `a branch of no remote is left out, and a remote without branches has none`() {
        assertEquals(
            mapOf("origin" to listOf("refs/remotes/origin/main"), "upstream" to emptyList()),
            namesByRemote(
                listOf(remote("origin"), remote("upstream")),
                listOf("refs/remotes/origin/main", "refs/remotes/gone/main", "refs/remotes/originals/main"),
            ),
        )
    }
}
