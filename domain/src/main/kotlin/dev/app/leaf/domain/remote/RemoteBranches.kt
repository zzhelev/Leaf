// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.domain.remote

import dev.app.leaf.domain.models.Branch
import dev.app.leaf.domain.models.Remote
import dev.app.leaf.domain.models.RemoteInfo

/**
 * Each of [remotes] with its remote-tracking branches, in the order of [remotes] (fork-only). A branch is a remote's
 * when its name starts with `refs/remotes/<remote>/`, and the remote with the longest such name has it when several do
 * (remotes `team` and `team/fork`), so no branch is listed twice. A branch of no remote is left out.
 *
 * Upstream matched `refs/remotes/<remote>` without the slash, so a remote `origin` also listed the branches of a remote
 * `origin-fork`. The log then had each of those twice on its commit, whose chips crashed Leaf with a key used twice,
 * and deleting `origin` deleted `origin-fork`'s remote-tracking branches too.
 */
fun remoteInfosOf(remotes: List<Remote>, remoteBranches: List<Branch>): List<RemoteInfo> {
    val byRemote = remoteBranches.groupBy { branch ->
        remotes
            .filter { remote -> branch.name.startsWith("refs/remotes/${remote.name}/") }
            .maxByOrNull { remote -> remote.name.length }
            ?.name
    }

    return remotes.map { remote -> RemoteInfo(remote, byRemote[remote.name].orEmpty()) }
}
