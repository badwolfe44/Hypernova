package com.hypernova.launcher.ui

import com.hypernova.launcher.data.WorkspaceGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterruptedAddTest {

    @Test
    fun `a held add with nothing out to answer it was cut short`() {
        assertTrue(InterruptedAdd.cutShort(held = true, answerOut = false, placing = false, prompting = false))
    }

    @Test
    fun `no prompt with nothing held, an answer still out, the item being placed or the prompt up`() {
        assertFalse(InterruptedAdd.cutShort(held = false, answerOut = false, placing = false, prompting = false))
        assertFalse(InterruptedAdd.cutShort(held = true, answerOut = true, placing = false, prompting = false))
        assertFalse(InterruptedAdd.cutShort(held = true, answerOut = false, placing = true, prompting = false))
        assertFalse(InterruptedAdd.cutShort(held = true, answerOut = false, placing = false, prompting = true))
    }

    @Test
    fun `the prompt closing drops the add only on the user's word, not with a recreate`() {
        assertTrue(InterruptedAdd.discardsOnClose(chosen = false, screenGoing = false))
        assertFalse(InterruptedAdd.discardsOnClose(chosen = false, screenGoing = true))
        assertFalse(InterruptedAdd.discardsOnClose(chosen = true, screenGoing = false))
        assertFalse(InterruptedAdd.discardsOnClose(chosen = true, screenGoing = true))
    }

    @Test
    fun `finishing a bound widget opens its setup or places it, an unbound one starts over`() {
        assertEquals(InterruptedAdd.Step.SETUP_OR_PLACE, InterruptedAdd.step(bound = true, providerInstalled = false))
        assertEquals(InterruptedAdd.Step.START_OVER, InterruptedAdd.step(bound = false, providerInstalled = true))
        assertEquals(InterruptedAdd.Step.GONE, InterruptedAdd.step(bound = false, providerInstalled = false))
    }

    @Test
    fun `a dropped shortcut's cell comes back whole`() {
        val pending = PendingShortcut.decode(
            creator = "com.example.contacts",
            cell = intArrayOf(3, 1, 2),
            at = floatArrayOf(1.5f, 2.25f),
            ids = arrayOf("a", "b"),
            dx = intArrayOf(1, 0),
            dy = intArrayOf(0, -1),
            snap = booleanArrayOf(true, false)
        )
        assertEquals(
            PendingShortcut(
                "com.example.contacts",
                ShortcutPlacer.DropCell(
                    3, 1, 2, 1.5f, 2.25f,
                    listOf(
                        WorkspaceGeometry.ReorderMove("a", 1, 0, true),
                        WorkspaceGeometry.ReorderMove("b", 0, -1, false)
                    )
                )
            ),
            pending
        )
    }

    @Test
    fun `a tapped shortcut keeps its app and no cell`() {
        val pending = PendingShortcut.decode("com.example.contacts", null, null, null, null, null, null)
        assertEquals(PendingShortcut("com.example.contacts", null), pending)
    }

    @Test
    fun `saved state without the shortcut key holds nothing`() {
        // An older version's saved state, or one saved with nothing pending.
        assertNull(PendingShortcut.decode(null, null, null, null, null, null, null))
        assertNull(PendingShortcut.decode("", intArrayOf(0, 0, 0), null, null, null, null, null))
    }

    @Test
    fun `a cell without its free-form spot or moves still decodes`() {
        val pending = PendingShortcut.decode(
            "com.example.contacts", intArrayOf(0, 2, 4), floatArrayOf(Float.NaN, Float.NaN),
            ids = arrayOf("a"), dx = null, dy = null, snap = null
        )
        assertEquals(ShortcutPlacer.DropCell(0, 2, 4), pending?.cell)
    }

    @Test
    fun `a malformed cell is read as a tap`() {
        val pending = PendingShortcut.decode("com.example.contacts", intArrayOf(1, 2), null, null, null, null, null)
        assertEquals(PendingShortcut("com.example.contacts", null), pending)
    }
}
