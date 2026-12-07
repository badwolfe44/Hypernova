package com.hypernova.launcher.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowValueFitTest {
    // Every letter 10px wide, as a stand-in for the view's paint.
    private val tenEach: (CharSequence) -> Float = { it.length * 10f }

    @Test
    fun aShortValueThatFitsGoesBeside() {
        assertTrue(RowValueFit.beside("On", 160, tenEach))
        assertTrue(RowValueFit.beside("1234567890123456", 160, tenEach))
    }

    // As short in letters, but wider than the view: under the title, where
    // it would otherwise be cut off.
    @Test
    fun aValueTooWideForItsViewGoesUnder() {
        assertFalse(RowValueFit.beside("12345678901234567", 160, tenEach))
        assertFalse(RowValueFit.beside("Wide", 160) { 161f })
    }

    @Test
    fun aLongOrTwoLineValueGoesUnderWhateverItMeasures() {
        assertFalse(RowValueFit.beside("a".repeat(RowValueFit.MAX_LETTERS + 1), 10_000) { 0f })
        assertFalse(RowValueFit.beside("One\nTwo", 10_000) { 0f })
    }

    @Test
    fun aViewWithNoWidthLimitIsNotMeasured() {
        assertTrue(RowValueFit.beside("On", -1) { error("measured") })
    }
}
