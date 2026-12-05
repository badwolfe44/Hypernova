package com.supernova.launcher.search

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.search.TypedActions.Kind
import com.supernova.launcher.search.TypedActions.Match
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Search that acts on what you type (#118).
class TypedActionsTest {

    private fun parse(q: String) = TypedActions.parse(q)

    @Test
    fun `phone numbers in the usual shapes`() {
        listOf(
            "555-123-4567", "(555) 123-4567", "+44 20 7946 0958", "5551234567", "555 1234",
            "+1 (555) 123 4567", "  0612345678  "
        ).forEach { assertEquals(it, Match.Phone(it.trim()), parse(it)) }
    }

    @Test
    fun `not phone numbers`() {
        listOf(
            "12345", "555", "1234567890123456", "3.14159265", "192.168.1.1", "12/05/2026",
            "2026-12-05", "05-12-2026", "555-", "(555 1234567", "555) 1234567", "()5551234",
            "5+5551234", "call 5551234", "555-123-4567 x"
        ).forEach { q -> assertFalse(q, parse(q) is Match.Phone) }
    }

    // Sums, year ranges, round amounts and codes are not numbers to call.
    @Test
    fun `numbers typed for something else are not phone numbers`() {
        listOf(
            "15000 - 2500", "100 - 50 - 25 - 12", "5551234 -1", "555- 1234", "2020-2024", "1999-2001",
            "978-3-16-148410-0", "555-123-4-567", "2500000", "1000000", "15000000"
        ).forEach { q -> assertNull(q, parse(q)) }
        // Still numbers: a leading country code, a dashed local number.
        listOf("1-800-555-1234", "+1 555 123 4567", "3020-4567", "555-2000", "(555) 123-4567",
            "+44 (0) 20 7946 0958")
            .forEach { assertEquals(it, Match.Phone(it), parse(it)) }
    }

    @Test
    fun `email addresses`() {
        assertEquals(Match.Email("me@example.org"), parse("me@example.org"))
        assertEquals(Match.Email("first.last+tag@mail.example.co.uk"), parse(" first.last+tag@mail.example.co.uk "))
        listOf("me@", "@example.org", "me@example", "me@example.c", "me @example.org", ".me@example.org",
            "me..you@example.org", "me@-example.org", "me@example.org/x")
            .forEach { q -> assertNull(q, parse(q)) }
    }

    @Test
    fun `timers in the usual phrasings`() {
        mapOf(
            "timer 10 min" to 600,
            "timer 90s" to 90,
            "10 minute timer" to 600,
            "10-minute timer" to 600,
            "Set a timer for 5 minutes" to 300,
            "set timer 1h 30m" to 5400,
            "timer 1h30m" to 5400,
            "timer for 1 hour and 15 minutes" to 4500,
            "timer 2 hours, 5 sec" to 7205,
            "a 45 second timer" to 45,
            "TIMER 24 hours" to 86400
        ).forEach { (q, seconds) -> assertEquals(q, Match.Timer(seconds), parse(q)) }
    }

    @Test
    fun `not timers`() {
        listOf(
            "timer", "timer app", "timer 10", "timer 0 min", "timer 25 hours", "timer 10 min 5 min",
            "timer 10 months", "10 min", "timers 10 min", "timer 10 min please", "egg timer"
        ).forEach { q -> assertNull(q, parse(q)) }
    }

    @Test
    fun `alarms in 12 and 24 hour form`() {
        mapOf(
            "alarm 7:30" to (7 to 30),
            "alarm 7:30 pm" to (19 to 30),
            "alarm 7:30pm" to (19 to 30),
            "Alarm 7.30 a.m." to (7 to 30),
            "alarm 19:45" to (19 to 45),
            "alarm 0:05" to (0 to 5),
            "alarm 12 am" to (0 to 0),
            "alarm 12 pm" to (12 to 0),
            "set an alarm for 6:15 am" to (6 to 15),
            "alarm at 7" to (7 to 0),
            "wake me at 6" to (6 to 0),
            "wake me up at 6:45 p.m." to (18 to 45),
            "7:30 alarm" to (7 to 30)
        ).forEach { (q, time) -> assertEquals(q, Match.Alarm(time.first, time.second), parse(q)) }
    }

    @Test
    fun `not alarms`() {
        listOf(
            "alarm", "alarm clock", "alarm 24:00", "alarm 7:60", "alarm 13 pm", "alarm 0 am",
            "alarm 7:3", "wake me", "wake me at noon", "alarm 7:30 tomorrow"
        ).forEach { q -> assertNull(q, parse(q)) }
    }

    @Test
    fun `ordinary typing matches nothing`() {
        listOf("", "  ", "maps", "example.org", "5*8+2", "12 km to mi", "set alarm", "whatsapp", "1234")
            .forEach { q -> assertNull(q, parse(q)) }
    }

    @Test
    fun `each match offers its rows`() {
        assertEquals(listOf(Kind.CALL, Kind.MESSAGE, Kind.SAVE_CONTACT), TypedActions.kinds(Match.Phone("5551234")))
        assertEquals(listOf(Kind.EMAIL), TypedActions.kinds(Match.Email("a@b.org")))
        assertEquals(listOf(Kind.TIMER), TypedActions.kinds(Match.Timer(60)))
        assertEquals(listOf(Kind.ALARM), TypedActions.kinds(Match.Alarm(7, 0)))
    }

    @Test
    fun `the provider turns a match into rows`() {
        val provider = ActionSearchProvider()
        val number = Match.Phone("555-123-4567")
        assertEquals(
            listOf(
                SearchResult.Action(Kind.CALL, number, "555-123-4567"),
                SearchResult.Action(Kind.MESSAGE, number, "555-123-4567"),
                SearchResult.Action(Kind.SAVE_CONTACT, number, "555-123-4567")
            ),
            provider.search("555-123-4567")
        )
        // Each row keeps the text typed, trimmed, for a pin (#119).
        assertEquals(
            listOf(SearchResult.Action(Kind.TIMER, Match.Timer(600), "timer 10 min")),
            provider.search(" timer 10 min ")
        )
        assertTrue(provider.search("maps").isEmpty())
    }

    // No switch of its own: the source always runs.
    @Test
    fun `the source always runs`() {
        assertTrue(SearchSources.enabled(ActionSearchProvider.ID, LauncherPrefs(), hasCards = false))
        assertTrue(
            SearchSources.enabled(
                ActionSearchProvider.ID, LauncherPrefs(searchAddresses = false, searchCalculator = false), false
            )
        )
    }

    // Enter still opens what it did: an action row is never run by it.
    @Test
    fun `enter does not run an action`() {
        val rows = ActionSearchProvider().search("5551234")
        assertNull(SearchResult.firstOpenable(rows))
    }
}
