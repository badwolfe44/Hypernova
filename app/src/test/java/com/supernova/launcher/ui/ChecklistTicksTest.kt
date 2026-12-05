package com.supernova.launcher.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistTicksTest {

    @Test
    fun selectAllTicksOnlyTheRowsInView() {
        // Rows 0 and 2 shown (a search left the others out), with a divider.
        val checked = booleanArrayOf(false, false, false, true)
        ChecklistTicks.setAll(checked, listOf(0, -1, 2), tick = true)
        assertArrayEquals(booleanArrayOf(true, false, true, true), checked)
    }

    @Test
    fun clearAllKeepsTicksFilteredOutOfView() {
        val checked = booleanArrayOf(true, true, true)
        ChecklistTicks.setAll(checked, listOf(1), tick = false)
        assertArrayEquals(booleanArrayOf(true, false, true), checked)
    }

    @Test
    fun theButtonsKnowWhenThereIsNothingToDo() {
        val checked = booleanArrayOf(true, false, true)
        assertTrue(ChecklistTicks.allTicked(checked, listOf(0, -1, 2)))
        assertFalse(ChecklistTicks.allTicked(checked, listOf(0, 1)))
        assertTrue(ChecklistTicks.noneTicked(checked, listOf(1, -1)))
        assertFalse(ChecklistTicks.noneTicked(checked, listOf(1, 2)))
        // An empty search result: neither has work.
        assertTrue(ChecklistTicks.allTicked(checked, emptyList()))
        assertTrue(ChecklistTicks.noneTicked(checked, emptyList()))
    }

    @Test
    fun theCountTakesEveryTickShownOrNot() {
        assertEquals(2, ChecklistTicks.count(booleanArrayOf(true, false, true)))
        assertEquals(0, ChecklistTicks.count(BooleanArray(0)))
    }
}
