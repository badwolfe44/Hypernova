package com.supernova.launcher.data

import com.supernova.launcher.widget.WidgetSizing
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

// Replace a dead widget in place: the picked widget takes the dead one's
// cells, grown to its minimum where there is room, and the dead one goes.
class WidgetReplaceTest {

    @Before
    fun setUp() = reset()

    @After
    fun tearDown() = reset()

    private fun reset() {
        WorkspaceGeometry.allowWidgetOverlap = false
        WorkspaceGeometry.allowPlacementOverlap = false
        WorkspaceGeometry.subgridPositions = false
    }

    private fun rect(left: Float, top: Float, right: Float, bottom: Float) =
        WorkspaceGeometry.CellRect(left, top, right, bottom)

    private val dead = LauncherItem(
        id = "dead", itemType = ItemType.WIDGET, page = 1, cellX = 1, cellY = 1, spanX = 2, spanY = 2,
        appWidgetId = 7, widgetProvider = "gone.app/.Widget", label = "Gone", widgetPadding = 4
    )

    private val picked = LauncherItem(
        id = "new", itemType = ItemType.WIDGET, appWidgetId = 9, widgetProvider = "new.app/.Widget", label = "New"
    )

    private fun model(vararg others: LauncherItem) =
        LauncherModel(items = listOf(dead) + others, pageCount = 2)

    private fun replaced(model: LauncherModel, minSpanX: Int, minSpanY: Int) =
        WidgetReplace.replaced(model, dead, picked, minSpanX, minSpanY, 4, 5)

    @Test
    fun oldCellsBigEnoughAreKeptAsTheyAre() {
        assertEquals(
            listOf(rect(1f, 1f, 3f, 3f)),
            WidgetReplace.candidates(rect(1f, 1f, 3f, 3f), 1, 2, 4, 5)
        )
    }

    @Test
    fun theNewWidgetTakesThePlaceSpanAndStackingOfTheOld() {
        val icon = LauncherItem(id = "icon", itemType = ItemType.APP, page = 1, cellX = 0, cellY = 0)
        val result = replaced(model(icon), 1, 1)
        assertEquals(listOf("new", "icon"), result.items.map { it.id })
        val placed = result.items.first()
        assertEquals(listOf(1, 1, 1, 2, 2), listOf(placed.page, placed.cellX, placed.cellY, placed.spanX, placed.spanY))
        assertEquals(9, placed.appWidgetId)
        assertEquals("new.app/.Widget", placed.widgetProvider)
        // Nothing of the dead item's own settings comes along.
        assertNull(placed.widgetPadding)
        assertFalse(placed.halfCells)
    }

    @Test
    fun smallCellsGrowToTheMinimumWhereFree() {
        val placed = replaced(model(), 3, 2).items.single()
        assertEquals(listOf(1, 1, 3, 2), listOf(placed.cellX, placed.cellY, placed.spanX, placed.spanY))
    }

    // Past the grid's right edge, the grown widget starts further left.
    @Test
    fun growthStaysInsideTheGrid() {
        val placed = replaced(model(), 4, 2).items.single()
        assertEquals(listOf(0, 1, 4, 2), listOf(placed.cellX, placed.cellY, placed.spanX, placed.spanY))
        assertEquals(
            rect(0f, 0f, 4f, 5f),
            WidgetReplace.candidates(rect(1f, 1f, 3f, 3f), 9, 9, 4, 5).first()
        )
    }

    // An icon right of the old cells: the widget grows to the left instead.
    @Test
    fun growthTakesAnotherCornerWhenTheFirstIsTaken() {
        val icon = LauncherItem(id = "icon", itemType = ItemType.APP, page = 1, cellX = 3, cellY = 1)
        val placed = replaced(model(icon), 3, 2).items.first { it.id == "new" }
        assertEquals(listOf(0, 1, 3, 2), listOf(placed.cellX, placed.cellY, placed.spanX, placed.spanY))
    }

    // No room to grow anywhere: the old cells, the nearest size there is.
    @Test
    fun noRoomToGrowKeepsTheOldCells() {
        val left = LauncherItem(id = "l", itemType = ItemType.APP, page = 1, cellX = 0, cellY = 1)
        val right = LauncherItem(id = "r", itemType = ItemType.APP, page = 1, cellX = 3, cellY = 1)
        val placed = replaced(model(left, right), 3, 2).items.first { it.id == "new" }
        assertEquals(listOf(1, 1, 2, 2), listOf(placed.cellX, placed.cellY, placed.spanX, placed.spanY))
    }

    // Other pages don't stop it.
    @Test
    fun itemsOnOtherPagesDontCount() {
        val elsewhere = LauncherItem(id = "e", itemType = ItemType.APP, page = 0, cellX = 3, cellY = 1)
        val placed = replaced(model(elsewhere), 3, 2).items.first { it.id == "new" }
        assertEquals(listOf(1, 1, 3, 2), listOf(placed.cellX, placed.cellY, placed.spanX, placed.spanY))
    }

    // A dead widget on half cells (subgrid): the new one keeps that spot.
    @Test
    fun halfCellsAreKept() {
        val half = dead.copy(cellX = 1, cellY = 2, spanX = 3, spanY = 4, halfCells = true)
        val result = WidgetReplace.replaced(LauncherModel(items = listOf(half), pageCount = 2), half, picked, 1, 1, 4, 5)
        val placed = result.items.single()
        assertEquals(listOf(1, 2, 3, 4), listOf(placed.cellX, placed.cellY, placed.spanX, placed.spanY))
        assertEquals(true, placed.halfCells)
    }

    @Test
    fun resizeMinimumCountsOnlyOnSidesThatResize() {
        assertEquals(100, WidgetSizing.minSide(minSize = 200, minResize = 100, resizable = true))
        assertEquals(200, WidgetSizing.minSide(minSize = 200, minResize = 100, resizable = false))
        assertEquals(200, WidgetSizing.minSide(minSize = 200, minResize = 0, resizable = true))
        assertEquals(200, WidgetSizing.minSide(minSize = 200, minResize = 300, resizable = true))
    }
}
