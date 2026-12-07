package com.hypernova.launcher.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Widget overlap also frees a widget's resize: with it on, only the grid edge
// stops the frame, not the icons, folders or widgets around it.
class WidgetOverlapResizeTest {

    @Before
    fun setUp() {
        WorkspaceGeometry.allowWidgetOverlap = false
        WorkspaceGeometry.allowPlacementOverlap = false
    }

    @After
    fun tearDown() {
        WorkspaceGeometry.allowWidgetOverlap = false
        WorkspaceGeometry.allowPlacementOverlap = false
    }

    private val widget = LauncherItem(id = "w", itemType = ItemType.WIDGET, cellX = 0, cellY = 0, spanX = 2, spanY = 2)

    // An icon right of the widget, a folder below it, on a 4x4 grid.
    private val model = LauncherModel(
        items = listOf(
            widget,
            LauncherItem(id = "i", itemType = ItemType.APP, cellX = 2, cellY = 0),
            LauncherItem(id = "f", itemType = ItemType.FOLDER, cellX = 0, cellY = 2)
        ),
        pageCount = 1
    )

    private fun room(step: Float = 1f) = WorkspaceGeometry.resizeRoom(
        model, 0, "w", WorkspaceGeometry.CellRect(0f, 0f, 2f, 2f), step, 4, 4
    )

    @Test
    fun neighboursStopTheResizeByDefault() {
        assertFalse(WorkspaceGeometry.resizeOverItems())
        assertEquals(WorkspaceGeometry.ResizeRoom(left = 0, top = 0, right = 0, bottom = 0), room())
        assertEquals(WorkspaceGeometry.ResizeRoom(0, 0, 0, 0), WorkspaceGeometry.resizeRoom(model, widget, 4, 4))
    }

    @Test
    fun withWidgetOverlapOnlyTheGridEdgeStopsIt() {
        WorkspaceGeometry.allowWidgetOverlap = true
        assertTrue(WorkspaceGeometry.resizeOverItems())
        assertEquals(WorkspaceGeometry.ResizeRoom(left = 0, top = 0, right = 2, bottom = 2), room())
        assertEquals(WorkspaceGeometry.ResizeRoom(0, 0, 2, 2), WorkspaceGeometry.resizeRoom(model, widget, 4, 4))
    }

    // Half steps with the subgrid on count the same room twice over.
    @Test
    fun halfStepsReachTheGridEdgeToo() {
        WorkspaceGeometry.allowWidgetOverlap = true
        assertEquals(WorkspaceGeometry.ResizeRoom(left = 0, top = 0, right = 4, bottom = 4), room(step = 0.5f))
    }

    // Overlap when placing alone is about drops; the frame still stops at
    // neighbours, as before.
    @Test
    fun overlapWhenPlacingAloneLeavesTheFrameAsItWas() {
        WorkspaceGeometry.allowPlacementOverlap = true
        assertFalse(WorkspaceGeometry.resizeOverItems())
        assertEquals(WorkspaceGeometry.ResizeRoom(0, 0, 0, 0), room())
    }
}
