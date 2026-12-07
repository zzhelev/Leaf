// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.releasemanifest.TrustedKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

private const val KEY = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIIWjrrHxW8JO6PpbSxM0x49h/WRrL3dyrsvu47cyrGE8"

/** A test build's updates (docs/fork/auto-update.md, D9), as the build's `writeTestUpdates` task writes them. */
class TestUpdatesTest {
    @Test
    fun `a test build reads latest json and the releases' files from its address, and trusts its key`() {
        val updates = TestUpdates.parse("address=http://127.0.0.1:8765/\nkey=test $KEY leaf-release test\n")!!

        assertEquals(TestUpdates("http://127.0.0.1:8765", TrustedKey("test", KEY)), updates)
        assertEquals("http://127.0.0.1:8765/latest.json", updates.latestJsonUrl)
        assertEquals(
            "http://127.0.0.1:8765/releases/download/leaf-1.12.0/leaf-update.json",
            updates.fileUrl("1.12.0", "leaf-update.json"),
        )
    }

    @Test
    fun `without an address and a key, it isn't a test build`() {
        assertNull(TestUpdates.parse("address=http://127.0.0.1:8765\n"))
        assertNull(TestUpdates.parse("key=test $KEY\n"))
        assertNull(TestUpdates.parse("address=file:///tmp/releases\nkey=test $KEY\n"))
        assertNull(TestUpdates.parse("address=http://127.0.0.1:8765\nkey=test not-a-key\n"))
    }

    @Test
    fun `a build without the Gradle properties isn't a test build`() {
        assertNull(TestUpdates.current)
    }
}
