package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The search bar's widget save: a stale clear can't wipe a newer widget, and
// the id given back to the host is never the one the bar holds.
class SearchBarWidgetSaveTest {

    @Test
    fun aPlainSaveAlwaysWrites() {
        assertTrue(SearchBarWidgetSave.writes(current = 7, expectedId = null, newId = 9))
    }

    @Test
    fun anExpectedIdWritesOnlyWhileTheStoreHoldsIt() {
        assertTrue(SearchBarWidgetSave.writes(current = 7, expectedId = 7, newId = 0))
        // A widget picked meanwhile: Restore built-in bar from the older
        // state leaves it.
        assertFalse(SearchBarWidgetSave.writes(current = 9, expectedId = 7, newId = 0))
        // Already cleared: writing 0 again changes nothing.
        assertTrue(SearchBarWidgetSave.writes(current = 0, expectedId = 7, newId = 0))
    }

    @Test
    fun aSavedWidgetFreesTheOneItReplaced() {
        assertEquals(7, SearchBarWidgetSave.unusedId(9, Result.success(7), shown = 7))
        assertEquals(7, SearchBarWidgetSave.unusedId(0, Result.success(7), shown = 7))
        assertNull(SearchBarWidgetSave.unusedId(9, Result.success(0), shown = 0))
        assertNull(SearchBarWidgetSave.unusedId(9, Result.success(9), shown = 9))
    }

    @Test
    fun aFailedSaveFreesTheNewWidgetAndKeepsTheOldOne() {
        assertEquals(9, SearchBarWidgetSave.unusedId(9, Result.failure(IllegalStateException()), shown = 7))
        assertNull(SearchBarWidgetSave.unusedId(0, Result.failure(IllegalStateException()), shown = 7))
        // Never the id the bar shows.
        assertNull(SearchBarWidgetSave.unusedId(9, Result.failure(IllegalStateException()), shown = 9))
    }

    @Test
    fun aSkippedSaveFreesNothingTheBarHolds() {
        assertNull(SearchBarWidgetSave.unusedId(0, Result.success(null), shown = 7))
        assertEquals(9, SearchBarWidgetSave.unusedId(9, Result.success(null), shown = 7))
    }
}
