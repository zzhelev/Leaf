// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.keybindings

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import dev.app.leaf.common.OS
import dev.app.leaf.common.currentOs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The toolbar's Fetch (fork-only): Ctrl+Shift+U, Cmd+Shift+U on a Mac. It is Pull's key with Shift, as Pop is Stash's.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FetchKeybindingTest {
    private val isMac = currentOs == OS.MAC

    /** The command key of this system: Cmd on a Mac, Ctrl elsewhere. */
    private fun press(
        key: Key,
        shift: Boolean = true,
        command: Boolean = true,
        alt: Boolean = false,
        type: KeyEventType = KeyEventType.KeyDown,
    ) = KeyEvent(
        key,
        type,
        isShiftPressed = shift,
        isAltPressed = alt,
        isCtrlPressed = command && !isMac,
        isMetaPressed = command && isMac,
    )

    @Test
    fun `the command key with Shift and U fetches`() {
        assertTrue(press(Key.U).matchesBinding(KeybindingOption.FETCH))
    }

    @Test
    fun `it is Pull's key with Shift, as Pop is Stash's`() {
        val pull = checkNotNull(KeybindingOption.PULL.keyBinding)
        val fetch = checkNotNull(KeybindingOption.FETCH.keyBinding)
        val stash = checkNotNull(KeybindingOption.STASH.keyBinding)
        val pop = checkNotNull(KeybindingOption.STASH_POP.keyBinding)

        assertEquals(pull.copy(shift = true), fetch)
        assertEquals(stash.copy(shift = true), pop)
    }

    @Test
    fun `Fetch's key doesn't pull, and Pull's doesn't fetch`() {
        assertFalse(press(Key.U).matchesBinding(KeybindingOption.PULL))
        assertFalse(press(Key.U, shift = false).matchesBinding(KeybindingOption.FETCH))
        assertTrue(press(Key.U, shift = false).matchesBinding(KeybindingOption.PULL))
    }

    @Test
    fun `other keys and modifiers do not match`() {
        assertFalse(press(Key.U, command = false).matchesBinding(KeybindingOption.FETCH))
        assertFalse(press(Key.U, alt = true).matchesBinding(KeybindingOption.FETCH))
        assertFalse(press(Key.F).matchesBinding(KeybindingOption.FETCH))
    }

    @Test
    fun `it fires on the key going down only`() {
        assertFalse(press(Key.U, type = KeyEventType.KeyUp).matchesBinding(KeybindingOption.FETCH))
    }

    @Test
    fun `on every system it is the only option on that key`() {
        for (os in OS.entries) {
            val keys = keybindingsOf(os)
            val fetch = keys.getValue(KeybindingOption.FETCH).single()
            val others = keys.filterKeys { it != KeybindingOption.FETCH }.filterValues { fetch in it }

            assertEquals(os == OS.MAC, fetch.meta, "$os")
            assertEquals(os != OS.MAC, fetch.control, "$os")
            assertTrue(fetch.shift, "$os")
            assertEquals(emptyMap<KeybindingOption, List<Keybinding>>(), others, "$os")
        }
    }
}
