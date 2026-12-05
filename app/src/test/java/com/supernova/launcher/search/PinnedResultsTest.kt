package com.supernova.launcher.search

import com.supernova.launcher.data.SearchPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Pinned search results (#119): which results can be pinned, by what, and
// the rows a pin makes again without asking the phone.
class PinnedResultsTest {

    @Test
    fun `a contact is pinned by its lookup key`() {
        val pin = PinnedResults.pinOf(SearchResult.Contact(4L, "0r1-ABC", "Alice", photo = null))
        assertEquals(SearchPin("CONTACT", "0r1-ABC", label = "Alice", contactId = 4L), pin)
        assertNull(PinnedResults.pinOf(SearchResult.Contact(4L, "", "Alice", photo = null)))
    }

    @Test
    fun `a shortcut is pinned by its app, profile and id`() {
        val pin = PinnedResults.pinOf(SearchResult.Shortcut("com.chat", "chat-7", "Bob", 10L, icon = null))
        assertEquals(
            SearchPin("SHORTCUT", "chat-7", label = "Bob", packageName = "com.chat", userSerial = 10L),
            pin
        )
    }

    @Test
    fun `a calculation, an address and a typed text's row are pinned by their text`() {
        assertEquals(
            SearchPin("CALCULATION", "12*7"),
            PinnedResults.pinOf(SearchResult.Calculation("12*7", "84"))
        )
        assertEquals(SearchPin("LINK", "https://example.com"), PinnedResults.pinOf(SearchResult.Link("https://example.com")))
        val timer = TypedActions.parse("timer 10 min")!!
        assertEquals(
            SearchPin("ACTION", "timer 10 min", action = "TIMER"),
            PinnedResults.pinOf(SearchResult.Action(TypedActions.Kind.TIMER, timer, "timer 10 min"))
        )
        // A row made without its text can't be read again.
        assertNull(PinnedResults.pinOf(SearchResult.Action(TypedActions.Kind.TIMER, timer)))
    }

    @Test
    fun `apps, events and web rows aren't pinned`() {
        assertNull(PinnedResults.pinOf(SearchResult.Event(1L, "Dentist", 0L, false)))
        assertNull(PinnedResults.pinOf(SearchResult.Web("cats", WebEngine(WebProvider.GOOGLE))))
        assertNull(PinnedResults.pinOf(SearchResult.ProviderChips("cats")))
    }

    @Test
    fun `a pinned calculation is worked out again`() {
        val row = PinnedResults.offline(SearchPin("CALCULATION", "12*7")) as SearchResult.Calculation
        assertEquals("12*7", row.expression)
        assertEquals(Calculator.evaluate("12*7")!!.display, row.display)
        assertNull(PinnedResults.offline(SearchPin("CALCULATION", "not a sum")))
    }

    @Test
    fun `a pinned address and typed text come back as their rows`() {
        assertEquals(SearchResult.Link("https://example.com"), PinnedResults.offline(SearchPin("LINK", "https://example.com")))
        val call = PinnedResults.offline(SearchPin("ACTION", "555-123-4567", action = "MESSAGE")) as SearchResult.Action
        assertEquals(TypedActions.Kind.MESSAGE, call.kind)
        assertEquals("555-123-4567", call.text)
        // A row the text no longer offers.
        assertNull(PinnedResults.offline(SearchPin("ACTION", "555-123-4567", action = "TIMER")))
    }

    @Test
    fun `contacts, shortcuts and unknown kinds need more than the pin`() {
        assertNull(PinnedResults.offline(SearchPin("CONTACT", "0r1-ABC")))
        assertNull(PinnedResults.offline(SearchPin("SHORTCUT", "chat-7", packageName = "com.chat")))
        assertNull(PinnedResults.offline(SearchPin("SETTING", "grid")))
    }

    @Test
    fun `a result pinned and read back is the same pin`() {
        val results = listOf(
            SearchResult.Calculation("2+2", "4"),
            SearchResult.Link("https://example.com"),
            SearchResult.Action(TypedActions.Kind.CALL, TypedActions.parse("555-123-4567")!!, "555-123-4567")
        )
        results.forEach { result ->
            val pin = PinnedResults.pinOf(result)!!
            val again = PinnedResults.pinOf(PinnedResults.offline(pin)!!)!!
            assertTrue(pin.sameAs(again))
        }
    }
}
