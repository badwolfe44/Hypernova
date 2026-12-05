package com.supernova.launcher.feed

import com.supernova.launcher.feed.StarredContactActions.Action
import com.supernova.launcher.search.ContactNumbers.Phone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StarredContactActionsTest {

    // A contact with no number has nothing to call or message.
    @Test
    fun noNumberOffersNothing() {
        assertEquals(emptyList<Action>(), StarredContactActions.of(emptyList()))
        assertEquals(emptyList<Action>(), StarredContactActions.of(listOf(Phone(" "))))
        assertNull(StarredContactActions.defaultNumber(emptyList()))
    }

    // One number: Call and Message on it, with nothing else to choose.
    @Test
    fun oneNumberOffersCallAndMessage() {
        assertEquals(listOf(Action.CALL, Action.MESSAGE), StarredContactActions.of(listOf(Phone("555 0101"))))
    }

    // The same number saved twice is one number (ContactNumbers).
    @Test
    fun aRepeatedNumberCountsOnce() {
        val numbers = listOf(Phone("555-123-4567"), Phone("(555) 1234567"))
        assertEquals(listOf(Action.CALL, Action.MESSAGE), StarredContactActions.of(numbers))
    }

    // More numbers: Call and Message on the default one, and a pick of them all.
    @Test
    fun moreNumbersAlsoOfferThePick() {
        val numbers = listOf(Phone("555 0101"), Phone("555 0202"))
        assertEquals(
            listOf(Action.CALL, Action.MESSAGE, Action.CALL_OTHER, Action.MESSAGE_OTHER),
            StarredContactActions.of(numbers)
        )
    }

    // Call and Message use the default number: the one set as default, else
    // the primary, else the first added - as contact search's card (#72).
    @Test
    fun callAndMessageUseTheDefaultNumber() {
        val first = Phone("555 0101")
        val primary = Phone("555 0202", primary = true)
        val default = Phone("555 0303", superPrimary = true, primary = true)
        assertEquals("555 0101", StarredContactActions.defaultNumber(listOf(first, Phone("555 0404"))))
        assertEquals("555 0202", StarredContactActions.defaultNumber(listOf(first, primary)))
        assertEquals("555 0303", StarredContactActions.defaultNumber(listOf(first, primary, default)))
    }
}
