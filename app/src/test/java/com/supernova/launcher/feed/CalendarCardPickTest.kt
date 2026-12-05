package com.supernova.launcher.feed

import com.supernova.launcher.data.Pref
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarCardPickTest {

    private val now = 1_000_000_000L
    private val hour = 60L * 60 * 1000

    // Status values as CalendarContract.Attendees has them.
    private val none = 0
    private val accepted = 1
    private val declined = 2

    private fun instance(id: Long, beginIn: Long, status: Int = none, endIn: Long = beginIn + hour) =
        CalendarCardPick.Instance(
            CalendarCardSource.Event(id, "Event $id", now + beginIn, allDay = false),
            localEnd = now + endIn,
            selfStatus = status
        )

    private fun ids(events: List<CalendarCardSource.Event>) = events.map { it.eventId }

    // The defaults are the card as it always was: a week ahead, five events,
    // declined invitations still shown.
    @Test
    fun defaultsAreAWeekAndFive() {
        val options = CalendarCardSource.Options()
        assertEquals(7, options.days)
        assertEquals(5, options.events)
        assertEquals(false, options.hideDeclined)
        assertEquals(now + 7L * 24 * hour, CalendarCardPick.windowEnd(now, options.days, ZoneOffset.UTC))
    }

    // Soonest first, cut to Events shown; one already over is left out.
    @Test
    fun soonestFirstUpToTheCount() {
        val instances = (1L..8L).map { instance(it, beginIn = (9 - it) * hour) } +
            instance(99, beginIn = -3 * hour, endIn = -hour)
        assertEquals(listOf(8L, 7L, 6L, 5L, 4L), ids(CalendarCardPick.pick(instances, now, 5, false)))
        assertEquals(listOf(8L, 7L), ids(CalendarCardPick.pick(instances, now, 2, false)))
        assertEquals(8, CalendarCardPick.pick(instances, now, 20, false).size)
    }

    // An event that began earlier and is still running stays.
    @Test
    fun aRunningEventStays() {
        val running = instance(1, beginIn = -hour, endIn = hour)
        assertEquals(listOf(1L), ids(CalendarCardPick.pick(listOf(running), now, 5, false)))
    }

    // Hide declined invitations leaves out only those the user said no to;
    // off, they show as they always did.
    @Test
    fun declinedInvitationsHideOnlyWhenAsked() {
        val instances = listOf(
            instance(1, beginIn = hour, status = declined),
            instance(2, beginIn = 2 * hour, status = accepted),
            instance(3, beginIn = 3 * hour, status = none)
        )
        assertEquals(listOf(1L, 2L, 3L), ids(CalendarCardPick.pick(instances, now, 5, false)))
        assertEquals(listOf(2L, 3L), ids(CalendarCardPick.pick(instances, now, 5, true)))
    }

    // A hidden declined event doesn't use up a place: the count is filled
    // from the ones after it.
    @Test
    fun hiddenEventsDontTakeAPlace() {
        val instances = listOf(
            instance(1, beginIn = hour, status = declined),
            instance(2, beginIn = 2 * hour),
            instance(3, beginIn = 3 * hour)
        )
        assertEquals(listOf(2L, 3L), ids(CalendarCardPick.pick(instances, now, 2, true)))
    }

    // Numbers outside the ranges (an edited store) are held to them.
    @Test
    fun outOfRangeNumbersAreHeld() {
        val instances = (1L..30L).map { instance(it, beginIn = it * hour) }
        assertEquals(1, CalendarCardPick.pick(instances, now, 0, false).size)
        assertEquals(Pref.FEED_CALENDAR_EVENTS_MAX, CalendarCardPick.pick(instances, now, 99, false).size)
        assertEquals(now + 24 * hour, CalendarCardPick.windowEnd(now, 0, ZoneOffset.UTC))
        assertEquals(now + Pref.FEED_CALENDAR_DAYS_MAX * 24 * hour, CalendarCardPick.windowEnd(now, 365, ZoneOffset.UTC))
    }

    private val eastern = ZoneId.of("America/New_York")

    private fun local(dateTime: String, zone: ZoneId = eastern): Long =
        LocalDateTime.parse(dateTime).atZone(zone).toInstant().toEpochMilli()

    // An all-day event as the card reads it: its date's midnight here.
    private fun allDay(id: Long, date: String, zone: ZoneId = eastern): CalendarCardPick.Instance {
        val begin = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.parse(date).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return CalendarCardPick.Instance(
            CalendarCardSource.Event(id, "Event $id", begin, allDay = true),
            localEnd = end,
            selfStatus = none
        )
    }

    // Review of #87: at 20:00 on Tue 8 Dec in New York it is already the 9th
    // in UTC, so the provider hands over Wed 16 Dec's all-day event, whose
    // UTC midnight is inside the week. Its date here is eight days on, past
    // the week, and it stays off the card; Tue 15 Dec's is kept.
    @Test
    fun anAllDayEventPastTheWindowWestOfUtcIsLeftOut() {
        val at = local("2026-12-08T20:00")
        val end = CalendarCardPick.windowEnd(at, 7, eastern)
        assertEquals(local("2026-12-15T20:00"), end)
        val instances = listOf(allDay(1, "2026-12-15"), allDay(2, "2026-12-16"))
        val picked = CalendarCardPick.pick(instances, at, 5, false, until = end)
        assertEquals(listOf(1L), ids(picked))
        // Nothing kept is past a week away, so no date label at the default.
        val today = LocalDate.parse("2026-12-08")
        picked.forEach {
            assertEquals(CalendarDays.Day.OTHER, CalendarDays.dayOf(it.beginMs, today, eastern))
        }
    }

    // East of UTC, the window's last day's all-day event is kept: it begins
    // here before the window ends (the query is a day wider to fetch it).
    @Test
    fun theLastDaysAllDayEventEastOfUtcIsKept() {
        val sydney = ZoneId.of("Australia/Sydney")
        val at = local("2026-12-08T08:00", sydney)
        val end = CalendarCardPick.windowEnd(at, 7, sydney)
        val instances = listOf(allDay(1, "2026-12-15", sydney), allDay(2, "2026-12-16", sydney))
        assertEquals(listOf(1L), ids(CalendarCardPick.pick(instances, at, 5, false, until = end)))
    }

    // A clock change inside the window (New York, 8 March 2026) leaves its
    // end at the same time of day, a week on: a timed event just after
    // midnight eight days away isn't caught by the shorter day.
    @Test
    fun aClockChangeDoesNotStretchTheWindow() {
        val at = local("2026-03-04T23:30")
        val end = CalendarCardPick.windowEnd(at, 7, eastern)
        assertEquals(local("2026-03-11T23:30"), end)
        val late = CalendarCardPick.Instance(
            CalendarCardSource.Event(1, "Late", local("2026-03-12T00:15"), allDay = false),
            localEnd = local("2026-03-12T01:00"),
            selfStatus = none
        )
        assertEquals(emptyList<Long>(), ids(CalendarCardPick.pick(listOf(late), at, 5, false, until = end)))
    }
}
