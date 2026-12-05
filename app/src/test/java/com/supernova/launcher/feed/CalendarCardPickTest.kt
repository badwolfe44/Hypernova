package com.supernova.launcher.feed

import com.supernova.launcher.data.Pref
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
        assertEquals(7L * 24 * hour, CalendarCardPick.windowMs(options.days))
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
        assertEquals(24 * hour, CalendarCardPick.windowMs(0))
        assertEquals(Pref.FEED_CALENDAR_DAYS_MAX * 24 * hour, CalendarCardPick.windowMs(365))
    }
}
