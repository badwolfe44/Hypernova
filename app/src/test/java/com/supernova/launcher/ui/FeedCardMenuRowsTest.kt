package com.supernova.launcher.ui

import com.supernova.launcher.ui.FeedCardRoutes.MenuRow
import org.junit.Assert.assertEquals
import org.junit.Test

// The custom card menu's rows: Widget settings only on a widget card whose
// widget reopens its settings screen once placed.
class FeedCardMenuRowsTest {

    @Test
    fun shortcutsCardHasNoWidgetRows() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(widget = false, fillPage = false, canResize = true, widgetSettings = true)
        )
    }

    @Test
    fun reconfigurableWidgetCardOffersItsSettings() {
        assertEquals(
            listOf(
                MenuRow.ADD, MenuRow.EDIT, MenuRow.RESIZE, MenuRow.FULLSCREEN,
                MenuRow.WIDGET_SETTINGS, MenuRow.REMOVE
            ),
            FeedCardRoutes.menuRows(widget = true, fillPage = false, canResize = true, widgetSettings = true)
        )
    }

    @Test
    fun widgetWithoutReconfigureKeepsTheOldMenu() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.RESIZE, MenuRow.FULLSCREEN, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(widget = true, fillPage = false, canResize = true, widgetSettings = false)
        )
    }

    @Test
    fun fullscreenCardOutsideTheFeedStillOffersSettings() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.FULLSCREEN_OFF, MenuRow.WIDGET_SETTINGS, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(widget = true, fillPage = true, canResize = false, widgetSettings = true)
        )
    }
}
