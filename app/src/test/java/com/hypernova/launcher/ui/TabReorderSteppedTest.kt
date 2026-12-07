package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// A drawer tab's Move left and Move right (#71): one place along the bar,
// left and right meant on screen, and nothing past either end.
class TabReorderSteppedTest {

    private val ids = listOf("a", "b", "c")

    @Test
    fun `left to right, move left takes the tab earlier and move right later`() {
        assertEquals(listOf("b", "a", "c"), TabReorder.stepped(ids, "b", toLeft = true, rtl = false))
        assertEquals(listOf("a", "c", "b"), TabReorder.stepped(ids, "b", toLeft = false, rtl = false))
    }

    @Test
    fun `right to left, move left takes the tab later and move right earlier`() {
        assertEquals(listOf("a", "c", "b"), TabReorder.stepped(ids, "b", toLeft = true, rtl = true))
        assertEquals(listOf("b", "a", "c"), TabReorder.stepped(ids, "b", toLeft = false, rtl = true))
    }

    @Test
    fun `a tab at the screen's end of the bar has no move that way`() {
        assertNull(TabReorder.stepped(ids, "a", toLeft = true, rtl = false))
        assertNull(TabReorder.stepped(ids, "c", toLeft = false, rtl = false))
        // Right to left, the first tab is the rightmost and the last the leftmost.
        assertNull(TabReorder.stepped(ids, "a", toLeft = false, rtl = true))
        assertNull(TabReorder.stepped(ids, "c", toLeft = true, rtl = true))
    }

    @Test
    fun `the end tabs still move inward`() {
        assertEquals(listOf("b", "a", "c"), TabReorder.stepped(ids, "a", toLeft = false, rtl = false))
        assertEquals(listOf("a", "c", "b"), TabReorder.stepped(ids, "c", toLeft = false, rtl = true))
    }

    @Test
    fun `a lone tab or one not on the bar has no moves`() {
        assertNull(TabReorder.stepped(listOf("a"), "a", toLeft = true, rtl = false))
        assertNull(TabReorder.stepped(listOf("a"), "a", toLeft = false, rtl = false))
        assertNull(TabReorder.stepped(ids, "x", toLeft = true, rtl = false))
        assertNull(TabReorder.stepped(ids, "x", toLeft = false, rtl = true))
    }
}
