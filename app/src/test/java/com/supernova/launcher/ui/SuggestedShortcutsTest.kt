package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// How many pills the feed asks for: the strip's lines and the card's slots.
class SuggestedShortcutsTest {

    @Test
    fun stripAsksForMorePillsWithEachLine() {
        assertEquals(4, SuggestedShortcuts.stripPills(1))
        assertEquals(8, SuggestedShortcuts.stripPills(2))
        assertEquals(12, SuggestedShortcuts.stripPills(3))
    }

    @Test
    fun stripLinesOutsideTheSettingsRangeAreClamped() {
        assertEquals(SuggestedShortcuts.stripPills(1), SuggestedShortcuts.stripPills(0))
        assertEquals(SuggestedShortcuts.stripPills(3), SuggestedShortcuts.stripPills(9))
    }

    @Test
    fun oneLookupCoversTheLargerOfStripAndCard() {
        assertEquals(5, SuggestedShortcuts.feedLookupSize(strip = true, rows = 1, card = true, cardSlots = 5))
        assertEquals(12, SuggestedShortcuts.feedLookupSize(strip = true, rows = 3, card = true, cardSlots = 5))
        assertEquals(8, SuggestedShortcuts.feedLookupSize(strip = true, rows = 2, card = false, cardSlots = 5))
        assertEquals(5, SuggestedShortcuts.feedLookupSize(strip = false, rows = 3, card = true, cardSlots = 5))
    }

    @Test
    fun noLookupWhenStripAndCardAreOff() {
        assertEquals(0, SuggestedShortcuts.feedLookupSize(strip = false, rows = 3, card = false, cardSlots = 5))
    }
}
