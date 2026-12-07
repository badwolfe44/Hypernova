package com.hypernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// "Full page drops go to the next page": a drop on a page with no room
// lands where a tapped add would put it (WorkspaceGeometry.firstRoomFrom).
class DropToNextPageTest {

    private val cols = 2
    private val rows = 2

    // Every cell of these pages taken by an icon.
    private fun fullPages(vararg pages: Int) = pages.flatMap { page ->
        (0 until cols).flatMap { x ->
            (0 until rows).map { y ->
                LauncherItem(id = "p$page-$x-$y", itemType = ItemType.APP, page = page, cellX = x, cellY = y)
            }
        }
    }

    private fun model(pageCount: Int, items: List<LauncherItem>) =
        LauncherModel(version = CURRENT_MODEL_VERSION, items = items, pageCount = pageCount)

    private fun spot(model: LauncherModel, page: Int, spanX: Int = 1, spanY: Int = 1) =
        WorkspaceGeometry.firstRoomFrom(model, page, spanX, spanY, cols, rows)

    @Test
    fun aFullPagePassesTheDropToTheNextPageWithRoom() {
        val items = fullPages(0, 1) + LauncherItem(id = "x", itemType = ItemType.APP, page = 2, cellX = 0, cellY = 0)
        assertEquals(WorkspaceGeometry.Spot(2, 1, 0), spot(model(3, items), page = 0))
    }

    // Past the last page it wraps to the earlier ones before adding a page.
    @Test
    fun theLastPageFullTriesTheEarlierOnes() {
        val items = fullPages(1, 2)
        assertEquals(WorkspaceGeometry.Spot(0, 0, 0), spot(model(3, items), page = 2))
    }

    @Test
    fun everyPageFullAddsANewPage() {
        assertEquals(WorkspaceGeometry.Spot(2, 0, 0), spot(model(2, fullPages(0, 1)), page = 1))
    }

    @Test
    fun aWidgetNeedsItsWholeSpan() {
        // Page 1 has one free cell, not the 2x1 the widget takes.
        val items = fullPages(0) + LauncherItem(id = "y", itemType = ItemType.APP, page = 1, cellX = 0, cellY = 0)
        assertEquals(WorkspaceGeometry.Spot(1, 0, 1), spot(model(2, items), page = 0, spanX = 2))
        assertEquals(WorkspaceGeometry.Spot(2, 0, 0), spot(model(2, items), page = 0, spanX = 2, spanY = 2))
    }

    // At the page limit with every page full there is nowhere: the drop
    // flies back.
    @Test
    fun nothingAtThePageLimit() {
        val max = LauncherRepository.MAX_PAGES
        val all = model(max, fullPages(*IntArray(max) { it }))
        assertNull(spot(all, page = 3))
        // Nor for something bigger than the grid.
        assertNull(spot(model(1, emptyList()), page = 0, spanX = cols + 1))
    }

    // The page a toast names for a moved icon: its own page, left empty,
    // goes with removeEmptyPages, so a later page is one lower.
    @Test
    fun theSourcePageLeftEmptyShiftsThePageSaid() {
        val x = LauncherItem(id = "x", itemType = ItemType.APP, page = 1, cellX = 0, cellY = 0)
        val alone = model(4, fullPages(0, 2) + x)
        assertEquals(WorkspaceGeometry.Spot(3, 0, 0), spot(alone, page = 2))
        assertEquals(2, WorkspaceGeometry.pageOnceSourceGoes(alone, "x", 3))
        // Not when something else stays on its page, the page is earlier,
        // the source is the home page, or the item is a new one.
        val company = model(4, alone.items + LauncherItem(id = "y", itemType = ItemType.APP, page = 1, cellX = 1))
        assertEquals(3, WorkspaceGeometry.pageOnceSourceGoes(company, "x", 3))
        assertEquals(0, WorkspaceGeometry.pageOnceSourceGoes(alone, "x", 0))
        assertEquals(3, WorkspaceGeometry.pageOnceSourceGoes(alone.copy(defaultPage = 1), "x", 3))
        assertEquals(3, WorkspaceGeometry.pageOnceSourceGoes(alone, null, 3))
    }

    // Off by default; a store or backup from before the switch reads as off.
    @Test
    fun offByDefaultAndForAStoreWithoutTheKey() {
        assertEquals(false, LauncherPrefs().dropToNextPage)
        val store = mutablePreferencesOf(Pref.dragWiggle.key to false)
        assertEquals(false, LauncherPreferences.decode(store).dropToNextPage)
    }
}
