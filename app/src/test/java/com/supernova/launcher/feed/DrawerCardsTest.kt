package com.supernova.launcher.feed

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DrawerCardsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun hm(hour: Int, minute: Int = 0) = hour * 60 + minute

    private val monday = 1
    private val friday = 5
    private val saturday = 6
    private val sunday = 7

    @Test
    fun aDaytimeWindowHoldsBetweenItsTimesOnItsDays() {
        val weekdayMornings = DrawerSchedule(days = listOf(1, 2, 3, 4, 5), startMinute = hm(8), endMinute = hm(10))
        assertTrue(DrawerCards.holds(weekdayMornings, monday, hm(8)))
        assertTrue(DrawerCards.holds(weekdayMornings, friday, hm(9, 59)))
        // The end is not in the window.
        assertFalse(DrawerCards.holds(weekdayMornings, friday, hm(10)))
        assertFalse(DrawerCards.holds(weekdayMornings, monday, hm(7, 59)))
        assertFalse(DrawerCards.holds(weekdayMornings, saturday, hm(9)))
    }

    @Test
    fun noDaysIsEveryDayAndSameTimesIsAllDay() {
        val always = DrawerSchedule()
        for (day in 1..7) {
            assertTrue(DrawerCards.holds(always, day, 0))
            assertTrue(DrawerCards.holds(always, day, hm(23, 59)))
        }
        val sundays = DrawerSchedule(days = listOf(7), startMinute = hm(6), endMinute = hm(6))
        assertTrue(DrawerCards.holds(sundays, sunday, hm(1)))
        assertFalse(DrawerCards.holds(sundays, saturday, hm(12)))
    }

    // A night runs past midnight and belongs to the day it began on.
    @Test
    fun aNightBelongsToTheDayItBegan() {
        val fridayNight = DrawerSchedule(days = listOf(5), startMinute = hm(22), endMinute = hm(2))
        assertTrue(DrawerCards.holds(fridayNight, friday, hm(23)))
        assertTrue(DrawerCards.holds(fridayNight, saturday, hm(1)))
        // Friday's small hours are Thursday night's, not Friday's.
        assertFalse(DrawerCards.holds(fridayNight, friday, hm(1)))
        assertFalse(DrawerCards.holds(fridayNight, saturday, hm(23)))
        assertFalse(DrawerCards.holds(fridayNight, saturday, hm(12)))
        // Sunday night runs into Monday.
        val sundayNight = DrawerSchedule(days = listOf(7), startMinute = hm(21), endMinute = hm(1))
        assertTrue(DrawerCards.holds(sundayNight, monday, hm(0, 30)))
    }

    @Test
    fun onlySwitchedOnScheduledCardsShowInTheStoredOrder() {
        val cards = listOf(
            FeedCard(id = "feed-only"),
            FeedCard(id = "b", drawerSchedule = DrawerSchedule()),
            FeedCard(id = "off", enabled = false, drawerSchedule = DrawerSchedule()),
            FeedCard(id = "later", drawerSchedule = DrawerSchedule(startMinute = hm(18), endMinute = hm(20))),
            FeedCard(id = "a", drawerSchedule = DrawerSchedule(days = listOf(monday)))
        )
        assertEquals(listOf("b", "a"), DrawerCards.shownNow(cards, monday, hm(9)).map { it.id })
        assertEquals(listOf("b", "later", "a"), DrawerCards.shownNow(cards, monday, hm(19)).map { it.id })
        assertEquals(listOf("b"), DrawerCards.shownNow(cards, saturday, hm(9)).map { it.id })
    }

    // Out-of-range times from a hand-edited backup are pulled into the day,
    // and unknown day numbers are ignored, rather than breaking the drawer.
    @Test
    fun junkValuesStayHarmless() {
        val odd = DrawerSchedule(days = listOf(0, 9), startMinute = -50, endMinute = 99_999)
        // Only junk days left: every day. Start 0, end 23:59.
        assertTrue(DrawerCards.holds(odd, monday, hm(12)))
        assertFalse(DrawerCards.holds(odd, monday, hm(23, 59)))
    }

    @Test
    fun theNextBoundaryIsTheNearestStartEndOrMidnight() {
        val cards = listOf(
            FeedCard(id = "a", drawerSchedule = DrawerSchedule(startMinute = hm(8), endMinute = hm(10))),
            FeedCard(id = "off", enabled = false, drawerSchedule = DrawerSchedule(startMinute = hm(7), endMinute = hm(7, 30)))
        )
        assertEquals(60, DrawerCards.minutesToNextBoundary(cards, hm(7)))
        assertEquals(30, DrawerCards.minutesToNextBoundary(cards, hm(9, 30)))
        // After the last boundary of the day, midnight comes first.
        assertEquals(hm(1), DrawerCards.minutesToNextBoundary(cards, hm(23)))
        // On a boundary, the next one, not this one.
        assertEquals(hm(2), DrawerCards.minutesToNextBoundary(cards, hm(8)))
        assertNull(DrawerCards.minutesToNextBoundary(listOf(FeedCard(id = "x")), hm(8)))
    }

    @Test
    fun theClockReadsIsoDaysAndMinutes() {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
            set(Calendar.HOUR_OF_DAY, 13)
            set(Calendar.MINUTE, 5)
        }
        assertEquals(sunday to hm(13, 5), DrawerCards.now(calendar))
        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        assertEquals(monday, DrawerCards.now(calendar).first)
    }

    // Older stores and backups have no schedule: the card stays the feed's.
    // A schedule round-trips, and the retired drawer keys stay ignored.
    @Test
    fun theScheduleIsAnOptionalFieldOfTheCard() {
        val old = json.decodeFromString<FeedCard>(
            """{"id":"c","name":"Old","activationEnabled":true,"conditions":[{"kind":"DAY_TIME"}]}"""
        )
        assertNull(old.drawerSchedule)
        val card = FeedCard(id = "c", drawerSchedule = DrawerSchedule(days = listOf(2, 4), startMinute = 480, endMinute = 600))
        assertEquals(card, json.decodeFromString<FeedCard>(json.encodeToString(card)))
    }
}
