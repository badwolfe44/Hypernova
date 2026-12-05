package com.supernova.launcher.search

import com.supernova.launcher.search.ContactNumbers.Phone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactNumbersTest {

    private val home = Phone("555 0100", type = 1)
    private val mobile = Phone("555 0101", type = 2)
    private val work = Phone("555 0102", type = 3)

    @Test
    fun withNoDefaultTheFirstAddedIsUsed() {
        assertEquals(home, ContactNumbers.default(listOf(home, mobile, work)))
        assertEquals(listOf(home, mobile, work), ContactNumbers.ordered(listOf(home, mobile, work)))
    }

    @Test
    fun theDefaultNumberLeadsWhereverItWasAdded() {
        val chosen = work.copy(primary = true, superPrimary = true)
        assertEquals(chosen, ContactNumbers.default(listOf(home, mobile, chosen)))
        assertEquals(listOf(chosen, home, mobile), ContactNumbers.ordered(listOf(home, mobile, chosen)))
    }

    @Test
    fun aPrimaryNumberLeadsWhenNoneIsTheDefault() {
        val primary = mobile.copy(primary = true)
        assertEquals(primary, ContactNumbers.default(listOf(home, primary, work)))
    }

    @Test
    fun theDefaultBeatsAnotherAccountsPrimary() {
        val primary = home.copy(primary = true)
        val chosen = work.copy(primary = true, superPrimary = true)
        assertEquals(listOf(chosen, primary, mobile), ContactNumbers.ordered(listOf(primary, mobile, chosen)))
    }

    @Test
    fun theSameNumberSavedTwiceIsListedOnce() {
        val again = Phone("5550101", type = 7, superPrimary = true, primary = true)
        assertEquals(listOf(again, home), ContactNumbers.ordered(listOf(home, mobile, again)))
    }

    @Test
    fun blankNumbersAreDropped() {
        assertNull(ContactNumbers.default(listOf(Phone(" "))))
        assertNull(ContactNumbers.default(emptyList()))
    }

    @Test
    fun onlySeparatorsAreIgnoredWhenMatchingNumbers() {
        assertEquals("+15550100", ContactNumbers.key("+1 (555) 0100"))
        assertEquals("15550100", ContactNumbers.key("1-555-0100"))
        assertEquals("*86", ContactNumbers.key("*86"))
        assertEquals("#31#", ContactNumbers.key(" #31# "))
    }

    @Test
    fun aContactWithoutNumbersStillBuilds() {
        val contact = SearchResult.Contact(1L, "key", "Name", null)
        assertNull(contact.phoneNumber)
        assertEquals(emptyList<Phone>(), contact.phoneNumbers)
    }
}
