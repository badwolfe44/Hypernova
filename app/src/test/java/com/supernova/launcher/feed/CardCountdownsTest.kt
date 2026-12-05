package com.supernova.launcher.feed

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CardCountdownsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val today = LocalDate.of(2026, 12, 5)

    @Test
    fun aOneOffDateIsItsOwnDay() {
        val trip = CardCountdown("Trip", "2026-12-17")
        assertEquals(LocalDate.of(2026, 12, 17), CardCountdowns.nextDate(trip, today))
        // Past, it stays past: the card leaves it out.
        assertEquals(LocalDate.of(2026, 1, 1), CardCountdowns.nextDate(CardCountdown("New year", "2026-01-01"), today))
    }

    @Test
    fun aYearlyDateComesRoundAgain() {
        // This year's day still to come.
        assertEquals(
            LocalDate.of(2026, 12, 25),
            CardCountdowns.nextDate(CardCountdown("Christmas", "1990-12-25", yearly = true), today)
        )
        // This year's day gone: next year's.
        assertEquals(
            LocalDate.of(2027, 3, 1),
            CardCountdowns.nextDate(CardCountdown("Mum", "1960-03-01", yearly = true), today)
        )
        // Today is today, not next year.
        assertEquals(today, CardCountdowns.nextDate(CardCountdown("Me", "1990-12-05", yearly = true), today))
        // Before its first time, that first time.
        assertEquals(
            LocalDate.of(2027, 6, 1),
            CardCountdowns.nextDate(CardCountdown("Wedding", "2027-06-01", yearly = true), today)
        )
    }

    @Test
    fun the29thOfFebruaryFallsOnThe28thInOtherYears() {
        val leap = CardCountdown("Leap", "2024-02-29", yearly = true)
        assertEquals(LocalDate.of(2027, 2, 28), CardCountdowns.nextDate(leap, today))
        assertEquals(LocalDate.of(2028, 2, 29), CardCountdowns.nextDate(leap, LocalDate.of(2027, 3, 1)))
    }

    @Test
    fun anUnreadableDateIsNoDate() {
        assertNull(CardCountdowns.nextDate(CardCountdown("Bad", "soon"), today))
        assertNull(CardCountdowns.nextDate(CardCountdown("Empty"), today))
        assertNull(CardCountdowns.minute(CardCountdown(minute = 24 * 60)))
        assertNull(CardCountdowns.minute(CardCountdown(minute = -1)))
        assertEquals(18 * 60, CardCountdowns.minute(CardCountdown(minute = 18 * 60)))
    }

    @Test
    fun upcomingIsSoonestFirstWithPastOneOffsLeftOut() {
        val trip = CardCountdown("Trip", "2026-12-17")
        val gone = CardCountdown("Gone", "2026-12-04")
        val party = CardCountdown("Party", "2026-12-05", minute = 20 * 60)
        val lunch = CardCountdown("Lunch", "2026-12-05", minute = 12 * 60)
        val allDay = CardCountdown("Holiday", "2026-12-05")
        val birthday = CardCountdown("Birthday", "1990-12-06", yearly = true)
        val bad = CardCountdown("Bad", "x")
        val shown = CardCountdowns.upcoming(listOf(trip, gone, party, lunch, allDay, birthday, bad), today)
        assertEquals(listOf(allDay, lunch, party, birthday, trip), shown.map { it.countdown })
        assertEquals(listOf(0L, 0L, 0L, 1L, 12L), shown.map { it.days })
        assertEquals(LocalDate.of(2026, 12, 6), shown[3].date)
    }

    @Test
    fun cleanedTrimsDropsUnreadableDaysAndKeepsMax() {
        val typed = listOf(
            CardCountdown("  Trip ", " 2026-12-17 ", minute = 9 * 60),
            CardCountdown("Bad", "2026-13-01"),
            CardCountdown("Odd time", "2026-12-20", minute = 5000)
        ) + List(10) { CardCountdown("n$it", "2027-01-0${(it % 9) + 1}") }
        val kept = CardCountdowns.cleaned(typed)
        assertEquals(CardCountdowns.MAX, kept.size)
        assertEquals(CardCountdown("Trip", "2026-12-17", 9 * 60), kept[0])
        assertEquals(CardCountdown("Odd time", "2026-12-20", null), kept[1])
    }

    @Test
    fun addedAndReplacedFromTheCard() {
        val a = CardCountdown("A", "2026-12-10")
        val b = CardCountdown("B", "2026-12-11")
        val card = FeedCard.newCountdownsCard("c").copy(countdowns = listOf(a))
        assertEquals(listOf(a, b), CardCountdowns.added(card, b, today)?.countdowns)
        val full = card.copy(countdowns = List(CardCountdowns.MAX) { a })
        assertNull(CardCountdowns.added(full, b, today))
        assertEquals(listOf(b), CardCountdowns.replaced(card, a, b).countdowns)
        assertTrue(CardCountdowns.replaced(card, a, null).countdowns.isEmpty())
        // No longer on the card: nothing changes.
        assertSame(card, CardCountdowns.replaced(card, b, null))
    }

    @Test
    fun datesWhoseDayIsOverHoldNoPlaceOnTheCard() {
        val gone = CardCountdown("Trip", "2026-11-01")
        val todays = CardCountdown("Lunch", "2026-12-05")
        val birthday = CardCountdown("Mum", "1960-03-01", yearly = true)
        val bad = CardCountdown("Bad", "soon")
        assertTrue(CardCountdowns.isOver(gone, today))
        assertFalse(CardCountdowns.isOver(todays, today))
        assertFalse(CardCountdowns.isOver(birthday, today))
        assertFalse(CardCountdowns.isOver(bad, today))
        assertEquals(listOf(todays, birthday, bad), CardCountdowns.current(listOf(gone, todays, birthday, bad), today))
        // A card full of past one-off dates shows none, so Add countdown
        // drops them and saves the new one instead of saying it is full.
        val next = CardCountdown("Party", "2026-12-20")
        val stale = FeedCard.newCountdownsCard("c").copy(countdowns = List(CardCountdowns.MAX) { gone })
        assertEquals(listOf(next), CardCountdowns.added(stale, next, today)?.countdowns)
        val mixed = stale.copy(countdowns = listOf(gone, todays))
        assertEquals(listOf(todays, next), CardCountdowns.added(mixed, next, today)?.countdowns)
        // Full of dates still to come: still full.
        val full = stale.copy(countdowns = List(CardCountdowns.MAX) { todays })
        assertNull(CardCountdowns.added(full, next, today))
    }

    @Test
    fun midnightIsAskedForOnlyWithACountdownsCardOn() {
        val countdowns = FeedCard.newCountdownsCard("c")
        val apps = FeedCard(id = "a")
        assertNull(CardCountdowns.minutesToNextDay(listOf(apps), 600))
        assertNull(CardCountdowns.minutesToNextDay(listOf(countdowns.copy(enabled = false)), 600))
        assertEquals(24 * 60 - 600, CardCountdowns.minutesToNextDay(listOf(apps, countdowns), 600))
        assertEquals(1, CardCountdowns.minutesToNextDay(listOf(countdowns), 24 * 60 - 1))
    }

    @Test
    fun theCardKindAndTheAppsList() {
        val card = FeedCard.newCountdownsCard("c")
        assertTrue(CardCountdowns.isCountdowns(card))
        assertFalse(CardPlaces.isPlaces(card))
        assertFalse(CardCountdowns.isCountdowns(FeedCard(id = "a")))
        assertFalse(CardCountdowns.isCountdowns(FeedCard.newPlacesCard("p")))
        assertTrue(CardItems.of(card).isEmpty())
        // The apps list leaves a countdowns card as it is.
        val withDates = card.copy(countdowns = listOf(CardCountdown("Trip", "2026-12-17")))
        assertEquals(withDates, CardItems.apply(withDates, emptyList(), largeTile = true))
    }

    // Older stores and backups have no countdowns key: every card there
    // decodes with none, and as the kind it was.
    @Test
    fun countdownsAreAnOptionalFieldOfTheCard() {
        val old = json.decodeFromString<FeedCard>(
            """{"id":"c","name":"Old","featuredType":"PLACES","places":[{"name":"Gym"}]}"""
        )
        assertTrue(old.countdowns.isEmpty())
        assertFalse(CardCountdowns.isCountdowns(old))
        assertTrue(CardPlaces.isPlaces(old))
        val card = FeedCard.newCountdownsCard("d").copy(
            name = "Dates",
            countdowns = listOf(
                CardCountdown("Trip", "2026-12-17", 9 * 60),
                CardCountdown("Mum", "1960-03-01", yearly = true)
            )
        )
        assertEquals(card, json.decodeFromString<FeedCard>(json.encodeToString(card)))
        // A countdown missing some of its keys takes their defaults.
        val partial = json.decodeFromString<FeedCard>(
            """{"id":"d","featuredType":"COUNTDOWNS","countdowns":[{"title":"Trip","date":"2026-12-17"},{}]}"""
        )
        assertEquals(listOf(CardCountdown("Trip", "2026-12-17"), CardCountdown()), partial.countdowns)
    }
}
