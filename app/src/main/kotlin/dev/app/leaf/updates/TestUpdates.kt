// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.releasemanifest.TrustedKey
import dev.app.leaf.releasemanifest.parseTrustedKeys
import dev.app.leaf.releasemanifest.releaseTag

/**
 * A test build's updates (fork-only, docs/fork/auto-update.md, D9). Built with `-PleafTestUpdates=<address>` and
 * `-PleafTestReleaseKey=<a key's .pub file>`, Leaf reads `latest.json` and the releases' files from that address, laid
 * out as GitHub's (`<address>/releases/download/leaf-<version>/<file>`), and trusts that key alone, under the name
 * `test`. The build refuses both on GitHub Actions, where releases are built, and Leaf logs it at start.
 */
data class TestUpdates(val address: String, val key: TrustedKey) {
    val latestJsonUrl: String get() = "$address/latest.json"

    fun fileUrl(version: String, fileName: String): String = "$address/releases/download/${releaseTag(version)}/$fileName"

    companion object {
        /** Next to this class, written by the build's `writeTestUpdates` task. */
        const val RESOURCE = "test-updates.properties"

        /** This build's, or null in every build but a test build. */
        val current: TestUpdates? by lazy {
            TestUpdates::class.java.getResourceAsStream(RESOURCE)?.use { parse(it.readBytes().toString(Charsets.UTF_8)) }
        }

        /** The resource's `address=` and `key=<name> <public key>` lines, or null without both. */
        fun parse(text: String): TestUpdates? {
            val values = text.lines()
                .mapNotNull { line -> line.split("=", limit = 2).takeIf { it.size == 2 } }
                .associate { (name, value) -> name.trim() to value.trim() }
            val address = values["address"]?.trimEnd('/')?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            val key = values["key"]?.let(::parseTrustedKeys)?.singleOrNull()

            return if (address != null && key != null) TestUpdates(address, key) else null
        }
    }
}
