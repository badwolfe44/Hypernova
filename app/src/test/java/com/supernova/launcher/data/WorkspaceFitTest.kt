package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

// A grid change keeps stored spots and fits what no longer lines up, for
// showing and for placement checks (WorkspaceGeometry.fitted).
class WorkspaceFitTest {

    // A free-positioned icon on its cell, as a drop on a cols x rows grid
    // stores it.
    private fun icon(id: String, cellX: Int, cellY: Int, cols: Int, rows: Int) = LauncherItem(
        id = id, itemType = ItemType.APP, cellX = cellX, cellY = cellY, label = id,
        workspaceX = (cellX + 0.5f) / cols, workspaceY = (cellY + 0.5f) / rows
    )

    private fun widget(id: String, cellX: Int, cellY: Int, spanX: Int, spanY: Int) = LauncherItem(
        id = id, itemType = ItemType.WIDGET, cellX = cellX, cellY = cellY, spanX = spanX, spanY = spanY
    )

    private fun model(vararg items: LauncherItem) =
        LauncherModel(version = CURRENT_MODEL_VERSION, items = items.toList())

    private fun cellOf(model: LauncherModel, id: String) =
        model.items.first { it.id == id }.let { it.cellX to it.cellY }

    @Test
    fun aLayoutOnItsOwnGridIsLeftAlone() {
        val m = model(icon("a", 0, 0, 5, 6), icon("b", 4, 5, 5, 6), widget("w", 1, 1, 3, 2))
        assertSame(m, WorkspaceGeometry.fitted(m, 5, 6))
    }

    @Test
    fun anIconOffASmallerGridTakesTheNearestFreeCell() {
        // Column 10 of 12 is past a 5-column grid; its old cell is gone.
        val m = model(icon("a", 0, 0, 12, 12), icon("far", 10, 3, 12, 12))
        val fitted = WorkspaceGeometry.fitted(m, 5, 6)
        val (x, y) = cellOf(fitted, "far")
        assertEquals(4, x)
        assertEquals(1, y)
        // Stored spots stay as they were.
        assertEquals(10 to 3, cellOf(m, "far"))
    }

    @Test
    fun anIconThatStillFitsKeepsItsCell() {
        // Set on 6 columns, cell 2 is still a cell on 5: kept there, not
        // left between two cells.
        val m = model(icon("a", 2, 1, 6, 6))
        val fitted = WorkspaceGeometry.fitted(m, 5, 6)
        assertEquals(2 to 1, cellOf(fitted, "a"))
        assertEquals(2.5f / 5, fitted.items.first().workspaceX!!, 0.0001f)
    }

    @Test
    fun aTakenCellSendsTheIconToAFreeOne() {
        val m = model(icon("a", 2, 1, 5, 6), icon("b", 2, 1, 6, 6))
        val fitted = WorkspaceGeometry.fitted(m, 5, 6)
        assertEquals(2 to 1, cellOf(fitted, "a"))
        assertFalse(cellOf(fitted, "b") == (2 to 1))
    }

    @Test
    fun aWidgetHangingOverTheEdgeIsPulledInside() {
        val m = model(widget("w", 3, 0, 3, 2))
        val fitted = WorkspaceGeometry.fitted(m, 5, 6)
        assertEquals(2 to 0, cellOf(fitted, "w"))
    }

    @Test
    fun placementChecksSeeTheFittedSpot() {
        val m = model(icon("far", 10, 0, 12, 12))
        // Shown at the top right cell of a 5x6 grid, so that cell is taken.
        assertFalse(WorkspaceGeometry.isAreaFree(m, 0, WorkspaceGeometry.cellRect(4, 0, 1, 1), 5, 6))
    }

    // B23: a page too full for the smaller grid sends what doesn't fit to
    // the next page with room, adding one at the end if needed.
    @Test
    fun aFullPageOverflowsToANewPage() {
        val items = (0 until 30).map { i -> icon("i$i", i % 5, i / 5, 5, 6) }
        val m = LauncherModel(version = CURRENT_MODEL_VERSION, items = items, pageCount = 1)
        val fitted = WorkspaceGeometry.fitted(m, 4, 5)
        assertEquals(2, fitted.pageCount)
        val onFirst = fitted.items.filter { it.page == 0 }
        val onSecond = fitted.items.filter { it.page == 1 }
        assertEquals(20, onFirst.size)
        assertEquals(10, onSecond.size)
        // Every icon on its own cell, inside the grid.
        fitted.items.groupBy { it.page }.forEach { (_, onPage) ->
            assertEquals(onPage.size, onPage.map { it.cellX to it.cellY }.toSet().size)
            onPage.forEach { assertFalse(it.cellX !in 0 until 4 || it.cellY !in 0 until 5) }
        }
    }

    @Test
    fun anOverflowUsesRoomOnAnExistingNextPage() {
        val full = (0 until 30).map { i -> icon("i$i", i % 5, i / 5, 5, 6) }
        val second = icon("s", 0, 0, 4, 5).copy(page = 1)
        val m = LauncherModel(version = CURRENT_MODEL_VERSION, items = full + second, pageCount = 2)
        val fitted = WorkspaceGeometry.fitted(m, 4, 5)
        assertEquals(2, fitted.pageCount)
        val onSecond = fitted.items.filter { it.page == 1 }
        assertEquals(11, onSecond.size)
        assertEquals(onSecond.size, onSecond.map { it.cellX to it.cellY }.toSet().size)
    }

    // B30: doubling the columns put a first-column icon between two cells.
    @Test
    fun aDoubledGridPutsTheFirstColumnOnItsCell() {
        val m = model(icon("a", 0, 0, 4, 5))
        val fitted = WorkspaceGeometry.fitted(m, 8, 10, subgrid = false)
        assertEquals(0 to 0, cellOf(fitted, "a"))
        assertEquals(0.5f / 8, fitted.items.first().workspaceX!!, 0.0001f)
    }
}
