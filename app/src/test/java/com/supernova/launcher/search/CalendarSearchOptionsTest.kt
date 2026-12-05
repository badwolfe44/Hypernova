package com.supernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarSearchOptionsTest {

    private fun calendar(id: Long, name: String) = CalendarSearchOptions.Calendar(
        id = id,
        key = CalendarSearchOptions.key("com.google", "me@example.com", name),
        name = name,
        account = "me@example.com"
    )

    // The month is the window search always had; the others are as named.
    @Test
    fun `the ranges look as far ahead as they say`() {
        val day = 24L * 60 * 60 * 1000
        assertEquals(7 * day, CalendarSearchRange.WEEK.windowMs)
        assertEquals(30 * day, CalendarSearchRange.MONTH.windowMs)
        assertEquals(90 * day, CalendarSearchRange.THREE_MONTHS.windowMs)
        assertEquals(365 * day, CalendarSearchRange.YEAR.windowMs)
    }

    // A name this build doesn't know (a newer backup) reads as the month.
    @Test
    fun `an unknown range name reads as a month`() {
        assertEquals(CalendarSearchRange.MONTH, CalendarSearchRange.Names.parse("DECADE"))
        assertEquals(CalendarSearchRange.YEAR, CalendarSearchRange.Names.parse("year"))
    }

    @Test
    fun `a calendar is kept by its account and name`() {
        assertEquals("com.google|me@example.com|Work", CalendarSearchOptions.key("com.google", "me@example.com", "Work"))
        assertEquals("||", CalendarSearchOptions.key(null, null, null))
    }

    @Test
    fun `nothing left out adds no condition`() {
        val calendars = listOf(calendar(1, "Work"), calendar(2, "Home"))
        assertEquals(emptySet<Long>(), CalendarSearchOptions.excludedIds(calendars, emptySet()))
        assertNull(CalendarSearchOptions.exclusionClause(emptySet()))
    }

    // Left out by key, to this phone's ids; a key with no calendar here
    // (from another phone's backup) leaves nothing out.
    @Test
    fun `left out calendars become their ids here`() {
        val calendars = listOf(calendar(4, "Work"), calendar(9, "Home"), calendar(2, "Holidays"))
        val excluded = setOf(calendars[1].key, calendars[2].key, "com.other|x|Gone")
        assertEquals(setOf(9L, 2L), CalendarSearchOptions.excludedIds(calendars, excluded))
        assertEquals("calendar_id NOT IN (2,9)", CalendarSearchOptions.exclusionClause(setOf(9L, 2L)))
    }

    // The checklist sets the calendars it listed; one it didn't list stays
    // left out, and ticking every listed one leaves only that.
    @Test
    fun `the checklist keeps calendars it did not list`() {
        val listed = listOf("a|me|Work", "a|me|Home")
        val stored = setOf("a|me|Home", "b|old|Gone")
        assertEquals(
            setOf("b|old|Gone", "a|me|Work"),
            CalendarSearchOptions.excludedAfter(stored, listed, ticked = setOf("a|me|Home"))
        )
        assertEquals(
            setOf("b|old|Gone"),
            CalendarSearchOptions.excludedAfter(stored, listed, ticked = listed.toSet())
        )
        assertEquals(emptySet<String>(), CalendarSearchOptions.excludedAfter(emptySet(), listed, listed.toSet()))
    }
}
