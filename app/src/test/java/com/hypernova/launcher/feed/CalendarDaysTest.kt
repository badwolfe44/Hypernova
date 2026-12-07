package com.hypernova.launcher.feed

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarDaysTest {

    private val london = ZoneId.of("Europe/London")

    private fun at(date: String, time: String = "00:00"): Long =
        LocalDateTime.parse("${date}T$time").atZone(london).toInstant().toEpochMilli()

    @Test
    fun todayAndTomorrowByDate() {
        val today = LocalDate.parse("2026-06-10")
        assertEquals(CalendarDays.Day.TODAY, CalendarDays.dayOf(at("2026-06-10", "23:59"), today, london))
        assertEquals(CalendarDays.Day.TOMORROW, CalendarDays.dayOf(at("2026-06-11"), today, london))
        assertEquals(CalendarDays.Day.OTHER, CalendarDays.dayOf(at("2026-06-12"), today, london))
    }

    // B153: the spring change (29 March 2026 in London) makes that day 23
    // hours long. An all-day event two days away is not "Tomorrow".
    @Test
    fun aShortDayDoesNotShiftTheLabels() {
        val today = LocalDate.parse("2026-03-28")
        assertEquals(CalendarDays.Day.OTHER, CalendarDays.dayOf(at("2026-03-30"), today, london))
        assertEquals(CalendarDays.Day.TOMORROW, CalendarDays.dayOf(at("2026-03-29", "23:30"), today, london))
    }

    // A longer Days ahead (#87): up to a week away a weekday is enough, past
    // it the label needs the date, as the weekday would repeat.
    @Test
    fun overAWeekAwayIsLater() {
        val today = LocalDate.parse("2026-06-10")
        assertEquals(CalendarDays.Day.OTHER, CalendarDays.dayOf(at("2026-06-16"), today, london))
        assertEquals(CalendarDays.Day.OTHER, CalendarDays.dayOf(at("2026-06-17", "23:59"), today, london))
        assertEquals(CalendarDays.Day.LATER, CalendarDays.dayOf(at("2026-06-18"), today, london))
        assertEquals(CalendarDays.Day.LATER, CalendarDays.dayOf(at("2026-07-09"), today, london))
    }
}
