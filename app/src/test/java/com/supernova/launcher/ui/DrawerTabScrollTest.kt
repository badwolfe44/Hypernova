package com.supernova.launcher.ui

import com.supernova.launcher.data.DrawerGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrawerTabScrollTest {

    private val games = DrawerGroup("Games", emptySet(), id = "g1")
    private val tools = DrawerGroup("Tools", emptySet(), id = "t1")

    @Test
    fun `each tab keeps its own place`() {
        val scroll = DrawerTabScroll()
        scroll.save(null, DrawerTabScroll.Spot(item = 12, offset = -30, page = 0))
        scroll.save(games, DrawerTabScroll.Spot(item = 4, offset = 8, page = 2))
        assertEquals(DrawerTabScroll.Spot(12, -30, 0), scroll.spotFor(null))
        assertEquals(DrawerTabScroll.Spot(4, 8, 2), scroll.spotFor(games))
        assertNull(scroll.spotFor(tools))
    }

    @Test
    fun `a group tab rebuilt from the store is the same tab by its id`() {
        val scroll = DrawerTabScroll()
        scroll.save(games, DrawerTabScroll.Spot(3, 0, 1))
        assertEquals(DrawerTabScroll.Spot(3, 0, 1), scroll.spotFor(games.copy(name = "Play")))
    }

    @Test
    fun `a later save replaces the place and clear forgets every tab`() {
        val scroll = DrawerTabScroll()
        scroll.save(games, DrawerTabScroll.Spot(3, 0, 1))
        scroll.save(games, DrawerTabScroll.Spot(9, 5, 0))
        assertEquals(DrawerTabScroll.Spot(9, 5, 0), scroll.spotFor(games))
        scroll.save(null, DrawerTabScroll.Spot(1, 0, 0))
        scroll.clear()
        assertNull(scroll.spotFor(games))
        assertNull(scroll.spotFor(null))
    }

    @Test
    fun `items are counted without the header row`() {
        assertEquals(5, DrawerTabScroll.itemOf(6, hasHeader = true))
        assertEquals(-1, DrawerTabScroll.itemOf(0, hasHeader = true))
        assertEquals(6, DrawerTabScroll.itemOf(6, hasHeader = false))
    }

    @Test
    fun `an item goes back to its row, inside the list it is in now`() {
        assertEquals(6, DrawerTabScroll.positionOf(5, hasHeader = true, count = 40))
        assertEquals(5, DrawerTabScroll.positionOf(5, hasHeader = false, count = 40))
        // The header row itself.
        assertEquals(0, DrawerTabScroll.positionOf(-1, hasHeader = true, count = 40))
        // The tab lost apps since: its last row.
        assertEquals(9, DrawerTabScroll.positionOf(30, hasHeader = false, count = 10))
        assertEquals(0, DrawerTabScroll.positionOf(3, hasHeader = false, count = 0))
    }

    @Test
    fun `the swipe preview takes a spot from the list's own top`() {
        val app = DrawerTabScroll.Spot(item = 5, offset = -40, page = 0)
        // The header as 300px of the preview's padding.
        assertEquals(-340, DrawerTabScroll.peekOffsetOf(app, headerRow = false, headerRoom = 300, paddingShift = -300))
        // The header as a row, the preview padded as the list is.
        assertEquals(-40, DrawerTabScroll.peekOffsetOf(app, headerRow = true, headerRoom = 0, paddingShift = 0))
    }

    @Test
    fun `a spot on a partly scrolled header shows in the swipe preview`() {
        val header = DrawerTabScroll.Spot(item = -1, offset = -120, page = 0)
        // The header row in the preview: the same spot on it.
        assertEquals(-120, DrawerTabScroll.peekOffsetOf(header, headerRow = true, headerRoom = 0, paddingShift = 0))
        // The header as padding: the first app, below the header's room,
        // up by as much as the header had gone.
        val offset = DrawerTabScroll.peekOffsetOf(header, headerRow = false, headerRoom = 300, paddingShift = -300)
        assertEquals(-120, offset)
        assertEquals(0, DrawerTabScroll.positionOf(header.item, hasHeader = false, count = 40))
        // No header and no room for one: from the top.
        assertNull(DrawerTabScroll.peekOffsetOf(header, headerRow = false, headerRoom = 0, paddingShift = 0))
    }

    @Test
    fun `a pager position gives its page, wrapping or not`() {
        assertEquals(2, DrawerTabScroll.pageOf(2, pages = 4, infinite = false))
        // Wrap-around starts deep inside the repeated pages.
        assertEquals(1, DrawerTabScroll.pageOf(4 * 100 + 1, pages = 4, infinite = true))
        assertEquals(0, DrawerTabScroll.pageOf(5, pages = 1, infinite = true))
        assertEquals(0, DrawerTabScroll.pageOf(3, pages = 0, infinite = false))
    }

    @Test
    fun `a page goes back to the pager from its first page`() {
        assertEquals(402, DrawerTabScroll.pagerItemFor(2, pages = 4, first = 400))
        assertEquals(2, DrawerTabScroll.pagerItemFor(2, pages = 4, first = 0))
        // A page the tab no longer has: its last one.
        assertEquals(1, DrawerTabScroll.pagerItemFor(5, pages = 2, first = 0))
    }
}
