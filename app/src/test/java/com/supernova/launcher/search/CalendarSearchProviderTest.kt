package com.supernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarSearchProviderTest {

    // A title holding the query, matched anywhere in it.
    @Test
    fun aTitleHoldingTheQueryIsMatched() {
        assertEquals("%dentist%", CalendarSearchProvider.likePattern("dentist"))
        assertEquals("%team sync%", CalendarSearchProvider.likePattern("  team sync "))
    }

    // Too little to look for: one letter would list half the calendar.
    @Test
    fun tooShortASearchLooksForNothing() {
        assertNull(CalendarSearchProvider.likePattern(""))
        assertNull(CalendarSearchProvider.likePattern("a"))
        assertNull(CalendarSearchProvider.likePattern("   "))
        assertEquals("%ab%", CalendarSearchProvider.likePattern("ab"))
    }

    // % and _ are LIKE's own wildcards: typed, they are dropped so they cannot
    // match everything.
    @Test
    fun likeWildcardsAreDropped() {
        assertNull(CalendarSearchProvider.likePattern("%%"))
        assertNull(CalendarSearchProvider.likePattern("_"))
        assertEquals("%ab%", CalendarSearchProvider.likePattern("a%b"))
        assertEquals("%dentist%", CalendarSearchProvider.likePattern("den_tist"))
    }

    // The window shows two rows under the apps; three events fit with them.
    @Test
    fun theCapIsThree() {
        assertEquals(3, CalendarSearchProvider.MAX_RESULTS)
    }
}
