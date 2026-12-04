package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// Where a dragged drawer tab lands, in both bar directions (B54: a
// right-to-left bar crashed, and its order ran backwards).
class TabReorderTargetTest {

    // Three 100px tabs. Left to right: index 0 at 0..100, 1 at 100..200, 2 at 200..300.
    private val ltr = listOf(50f, 150f, 250f)
    // Right to left: index 0 at 200..300, 1 at 100..200, 2 at 0..100.
    private val rtl = listOf(250f, 150f, 50f)

    @Test
    fun `left to right, dragging the first tab right past the next middle moves it on`() {
        assertEquals(1, TabReorder.targetFor(0, 60f, 160f, ltr, rtl = false))
        assertEquals(0, TabReorder.targetFor(0, 40f, 140f, ltr, rtl = false))
        assertEquals(2, TabReorder.targetFor(0, 200f, 300f, ltr, rtl = false))
    }

    @Test
    fun `right to left, dragging the first tab left past the next middle moves it on`() {
        assertEquals(1, TabReorder.targetFor(0, 140f, 240f, rtl, rtl = true))
        assertEquals(0, TabReorder.targetFor(0, 160f, 260f, rtl, rtl = true))
        assertEquals(2, TabReorder.targetFor(0, 0f, 100f, rtl, rtl = true))
    }

    @Test
    fun `right to left, dragging the last tab right brings it forward`() {
        assertEquals(1, TabReorder.targetFor(2, 60f, 160f, rtl, rtl = true))
        assertEquals(0, TabReorder.targetFor(2, 200f, 300f, rtl, rtl = true))
    }
}
