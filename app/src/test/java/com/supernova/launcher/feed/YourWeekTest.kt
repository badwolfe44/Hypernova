package com.supernova.launcher.feed

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The feed's Your week card (#131): this week's opens against last week's,
// the busiest day and the apps opened most, from the launch history.
class YourWeekTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val today = 20_000L
    private val maps = "0/com.maps/com.maps.Main"
    private val bank = "0/com.bank/com.bank.Main"
    private val chat = "0/com.chat/com.chat.Main"

    @Test
    fun `a card of the new kind, and one saved without it reads as before`() {
        assertTrue(YourWeek.isWeek(FeedCard.newWeekCard("w")))
        assertFalse(YourWeek.isWeek(FeedCard(id = "a")))
        val card = json.decodeFromString<FeedCard>("""{"id":"w","featuredType":"WEEK"}""")
        assertTrue(YourWeek.isWeek(card))
        // Nothing to list: the editor's apply leaves it as it is.
        assertEquals(card, CardItems.apply(card, emptyList(), largeTile = true))
    }

    @Test
    fun `no history is an empty week`() {
        val week = YourWeek.summary(emptyMap(), today)
        assertTrue(week.isEmpty)
        assertNull(week.busiestDay)
        assertNull(week.change)
        assertTrue(week.top.isEmpty())
    }

    @Test
    fun `this week is today and the 6 days before it, last week the 7 before those`() {
        val history = mapOf(
            maps to mapOf(today to 3, today - 6 to 2, today - 7 to 5, today - 13 to 1, today - 14 to 50),
            bank to mapOf(today - 2 to 4)
        )
        val week = YourWeek.summary(history, today)
        assertEquals(9, week.thisWeek)
        assertEquals(6, week.lastWeek)
        assertEquals(50, week.change)
    }

    @Test
    fun `the change rounds, goes down, and stays level`() {
        fun change(now: Int, before: Int) = YourWeek.summary(
            mapOf(maps to mapOf(today to now, today - 7 to before).filterValues { it > 0 }), today
        ).change
        assertEquals(-25, change(3, 4))
        assertEquals(33, change(4, 3))
        assertEquals(0, change(5, 5))
        assertEquals(-100, change(0, 2))
        assertNull(change(5, 0))
    }

    @Test
    fun `the apps opened most come first, level ones by key, up to the limit`() {
        val history = mapOf(
            maps to mapOf(today to 2, today - 1 to 2),
            bank to mapOf(today to 4, today - 9 to 30),
            chat to mapOf(today - 3 to 1)
        )
        val week = YourWeek.summary(history, today, limit = 2)
        assertEquals(listOf(bank to 4, maps to 4), week.top)
    }

    @Test
    fun `an app the drawer doesn't show is counted, never listed`() {
        val history = mapOf(maps to mapOf(today to 2), bank to mapOf(today to 5))
        val week = YourWeek.summary(history, today, listed = { it != bank })
        assertEquals(listOf(maps to 2), week.top)
        assertEquals(7, week.thisWeek)
    }

    @Test
    fun `the busiest day, the later of two level ones`() {
        val history = mapOf(
            maps to mapOf(today - 4 to 3, today - 1 to 1),
            bank to mapOf(today - 1 to 2, today - 5 to 1)
        )
        val week = YourWeek.summary(history, today)
        assertEquals(today - 1, week.busiestDay)
        assertEquals(3, week.busiestCount)
    }

    @Test
    fun `an app key becomes a card's launch target`() {
        assertEquals("com.maps/com.maps.Main@0", YourWeek.targetOf(maps))
        assertEquals("com.work/com.work.Main@10", YourWeek.targetOf("10/com.work/com.work.Main"))
        assertNull(YourWeek.targetOf("broken"))
        assertNull(YourWeek.targetOf("x/com.a/com.a.Main"))
        assertNull(YourWeek.targetOf("0/com.a"))
    }
}
