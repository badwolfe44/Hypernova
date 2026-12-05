package com.supernova.launcher.ui

import com.supernova.launcher.feed.FeedOrder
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
    fun notesCardOpensItsNoteAndClearsTickedOnlyWithSome() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.EDIT_NOTE, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(
                widget = false, notes = true, fillPage = false, canResize = true, widgetSettings = false
            )
        )
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.EDIT_NOTE, MenuRow.CLEAR_TICKED, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(
                widget = false, notes = true, notesTicked = true, fillPage = false, canResize = true, widgetSettings = false
            )
        )
    }

    @Test
    fun countdownsCardAddsADateUnderEdit() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.ADD_COUNTDOWN, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(
                widget = false, countdowns = true, fillPage = false, canResize = true, widgetSettings = false
            )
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
    fun feedMovesComeJustBeforeRemove() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.MOVE_UP, MenuRow.MOVE_DOWN, MenuRow.MOVE_TOP, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(
                widget = false, fillPage = false, canResize = true, widgetSettings = false,
                steps = listOf(FeedOrder.Step.UP, FeedOrder.Step.DOWN, FeedOrder.Step.TOP)
            )
        )
        // The first card: only Move down.
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.MOVE_DOWN, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(
                widget = false, fillPage = false, canResize = true, widgetSettings = false,
                steps = listOf(FeedOrder.Step.DOWN)
            )
        )
    }

    @Test
    fun fullscreenCardOutsideTheFeedStillOffersSettings() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.FULLSCREEN_OFF, MenuRow.WIDGET_SETTINGS, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(widget = true, fillPage = true, canResize = false, widgetSettings = true)
        )
    }

    @Test
    fun moveToComesAfterTheStepsBeforeRemove() {
        assertEquals(
            listOf(MenuRow.ADD, MenuRow.EDIT, MenuRow.MOVE_DOWN, MenuRow.MOVE_TO, MenuRow.REMOVE),
            FeedCardRoutes.menuRows(
                widget = false, fillPage = false, canResize = true, widgetSettings = false,
                steps = listOf(FeedOrder.Step.DOWN), moveTo = true
            )
        )
    }
}
