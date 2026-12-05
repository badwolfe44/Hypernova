package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// How many pills the feed asks for: the strip's lines and the card's slots.
class SuggestedShortcutsTest {

    private val phone = 360
    private val tablet = 1280

    @Test
    fun stripAsksForMorePillsWithEachLine() {
        assertEquals(4, SuggestedShortcuts.stripPills(1, phone))
        assertEquals(8, SuggestedShortcuts.stripPills(2, phone))
        assertEquals(12, SuggestedShortcuts.stripPills(3, phone))
    }

    @Test
    fun aWideScreenAsksForEnoughPillsToFillEveryLine() {
        // 1280dp fits up to 16 of the narrowest pills on a line: 3 rows ask
        // for 3 such lines, so the strip's lines, not the lookup, cap it.
        assertEquals(16, SuggestedShortcuts.pillsPerLine(tablet))
        assertEquals(48, SuggestedShortcuts.stripPills(3, tablet))
        assertTrue(SuggestedShortcuts.stripPills(2, tablet) > SuggestedShortcuts.pillsPerLine(tablet))
    }

    @Test
    fun stripLinesOutsideTheSettingsRangeAreClamped() {
        assertEquals(SuggestedShortcuts.stripPills(1, phone), SuggestedShortcuts.stripPills(0, phone))
        assertEquals(SuggestedShortcuts.stripPills(3, phone), SuggestedShortcuts.stripPills(9, phone))
    }

    @Test
    fun oneLookupCoversTheLargerOfStripAndCard() {
        assertEquals(5, SuggestedShortcuts.feedLookupSize(strip = true, rows = 1, widthDp = phone, card = true, cardSlots = 5))
        assertEquals(12, SuggestedShortcuts.feedLookupSize(strip = true, rows = 3, widthDp = phone, card = true, cardSlots = 5))
        assertEquals(8, SuggestedShortcuts.feedLookupSize(strip = true, rows = 2, widthDp = phone, card = false, cardSlots = 5))
        assertEquals(5, SuggestedShortcuts.feedLookupSize(strip = false, rows = 3, widthDp = phone, card = true, cardSlots = 5))
    }

    @Test
    fun noLookupWhenStripAndCardAreOff() {
        assertEquals(0, SuggestedShortcuts.feedLookupSize(strip = false, rows = 3, widthDp = tablet, card = false, cardSlots = 5))
    }

    @Test
    fun `a shortcut told Don't suggest gives its place to the app's next one`() {
        val ids = listOf("compose", "inbox", "search")
        val hidden = setOf(SuggestedShortcuts.key("com.mail", "compose", 0L))
        assertEquals(listOf("inbox", "search"), SuggestedShortcuts.suggestable(ids, "com.mail", 0L, hidden) { it })
        // Nothing hidden: the first two, as before.
        assertEquals(listOf("compose", "inbox"), SuggestedShortcuts.suggestable(ids, "com.mail", 0L, emptySet()) { it })
    }

    @Test
    fun `Don't suggest is per app and per user`() {
        val ids = listOf("compose", "inbox")
        val hidden = setOf(SuggestedShortcuts.key("com.mail", "compose", 10L))
        assertEquals(ids, SuggestedShortcuts.suggestable(ids, "com.mail", 0L, hidden) { it })
        assertEquals(ids, SuggestedShortcuts.suggestable(ids, "com.other", 10L, hidden) { it })
        assertEquals(listOf("inbox"), SuggestedShortcuts.suggestable(ids, "com.mail", 10L, hidden) { it })
    }

    @Test
    fun `the hidden key is the pill's launch target`() {
        val pill = SuggestedShortcuts.Pill("Compose", null, "com.mail", "compose", 10L)
        assertEquals(SuggestedShortcuts.key("com.mail", "compose", 10L), pill.target)
        assertEquals("com.mail|compose@10", pill.target)
    }
}
