package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Move page left / right as seen on screen, in both layout directions (#66).
class PageMovesTest {

    @Test
    fun `left to right, left is the page before and right the page after`() {
        assertEquals(0, PageMoves.target(1, 3, toLeft = true, rtl = false))
        assertEquals(2, PageMoves.target(1, 3, toLeft = false, rtl = false))
    }

    @Test
    fun `right to left, left is the page after and right the page before`() {
        assertEquals(2, PageMoves.target(1, 3, toLeft = true, rtl = true))
        assertEquals(0, PageMoves.target(1, 3, toLeft = false, rtl = true))
    }

    @Test
    fun `no move past either end`() {
        assertNull(PageMoves.target(0, 3, toLeft = true, rtl = false))
        assertNull(PageMoves.target(2, 3, toLeft = false, rtl = false))
        assertNull(PageMoves.target(2, 3, toLeft = true, rtl = true))
        assertNull(PageMoves.target(0, 3, toLeft = false, rtl = true))
    }

    @Test
    fun `a single page, or one outside the pages, has no move`() {
        assertNull(PageMoves.target(0, 1, toLeft = true, rtl = false))
        assertNull(PageMoves.target(0, 1, toLeft = false, rtl = false))
        assertNull(PageMoves.target(3, 3, toLeft = true, rtl = false))
        assertNull(PageMoves.target(-1, 3, toLeft = false, rtl = false))
    }
}
