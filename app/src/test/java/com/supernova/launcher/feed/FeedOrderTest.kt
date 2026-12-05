package com.supernova.launcher.feed

import com.supernova.launcher.feed.FeedOrder.CALENDAR
import com.supernova.launcher.feed.FeedOrder.CONTACTS
import com.supernova.launcher.feed.FeedOrder.GAMES
import com.supernova.launcher.feed.FeedOrder.MEDIA
import com.supernova.launcher.feed.FeedOrder.PHOTOS
import com.supernova.launcher.feed.FeedOrder.SCREENSHOTS
import com.supernova.launcher.feed.FeedOrder.SHORTCUTS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedOrderTest {

    // The cards added after the first three. An order saved before them does
    // not name them, so they come first; they stay hidden until turned on.
    private val newer = listOf(PHOTOS, SCREENSHOTS, GAMES, SHORTCUTS)

    @Test
    fun emptyOrderKeepsBuiltInsFirstThenCardsInStoredOrder() {
        assertEquals(
            listOf(MEDIA, CALENDAR, CONTACTS, PHOTOS, SCREENSHOTS, GAMES, SHORTCUTS, "a", "b"),
            FeedOrder.resolve(emptyList(), listOf("a", "b"))
        )
    }

    @Test
    fun resolveDropsGoneKeysAndAddsNewCardsLast() {
        val stored = listOf("b", CONTACTS, "gone", MEDIA, "a", CALENDAR, "b")
        assertEquals(
            newer + listOf("b", CONTACTS, MEDIA, "a", CALENDAR, "c"),
            FeedOrder.resolve(stored, listOf("a", "b", "c"))
        )
    }

    @Test
    fun resolvePutsAMissingBuiltInAtTheFront() {
        assertEquals(
            listOf(CONTACTS) + newer + listOf("a", MEDIA, CALENDAR),
            FeedOrder.resolve(listOf("a", MEDIA, CALENDAR), listOf("a"))
        )
    }

    @Test
    fun moveBeforeAndAfter() {
        val order = listOf("a", "b", "c", "d")
        assertEquals(listOf("a", "d", "b", "c"), FeedOrder.move(order, "d", "b", after = false))
        assertEquals(listOf("b", "c", "a", "d"), FeedOrder.move(order, "a", "c", after = true))
        assertEquals(listOf("a", "b", "c", "d"), FeedOrder.move(order, "a", "a", after = true))
        assertEquals(order, FeedOrder.move(order, "x", "a", after = true))
    }

    @Test
    fun stepsHideWhatDoesNotApply() {
        val movable = listOf("a", MEDIA, "b")
        assertEquals(listOf(FeedOrder.Step.DOWN), FeedOrder.steps(movable, "a"))
        assertEquals(
            listOf(FeedOrder.Step.UP, FeedOrder.Step.DOWN, FeedOrder.Step.TOP),
            FeedOrder.steps(movable, MEDIA)
        )
        assertEquals(listOf(FeedOrder.Step.UP, FeedOrder.Step.TOP), FeedOrder.steps(movable, "b"))
        assertEquals(emptyList<FeedOrder.Step>(), FeedOrder.steps(listOf("a"), "a"))
        assertEquals(emptyList<FeedOrder.Step>(), FeedOrder.steps(movable, "gone"))
    }

    @Test
    fun stepTargetsPlaceTheCardNextToItsNeighbourOrFirst() {
        val movable = listOf("a", "b", "c")
        assertEquals("a" to false, FeedOrder.stepTarget(movable, "b", FeedOrder.Step.UP))
        assertEquals("c" to true, FeedOrder.stepTarget(movable, "b", FeedOrder.Step.DOWN))
        assertEquals("a" to false, FeedOrder.stepTarget(movable, "c", FeedOrder.Step.TOP))
        assertNull(FeedOrder.stepTarget(movable, "a", FeedOrder.Step.UP))
        assertNull(FeedOrder.stepTarget(movable, "a", FeedOrder.Step.TOP))
        assertNull(FeedOrder.stepTarget(movable, "c", FeedOrder.Step.DOWN))
    }

    @Test
    fun moveToTopKeepsHiddenCardsInTheirPlaces() {
        // The full order holds a hidden built-in (CALENDAR) ahead of the
        // cards shown; Move to top puts "c" before the first card shown.
        val order = listOf(CALENDAR, "a", "b", "c")
        val (target, after) = FeedOrder.stepTarget(listOf("a", "b", "c"), "c", FeedOrder.Step.TOP)!!
        assertEquals(listOf(CALENDAR, "c", "a", "b"), FeedOrder.move(order, "c", target, after))
    }

    @Test
    fun layoutKeepsTheStoredOrderWithBuiltInsAmongIt() {
        val plain = FeedCard(id = "plain")
        val other = FeedCard(id = "other")
        val off = FeedCard(id = "off", enabled = false)
        val order = listOf("plain", CALENDAR, "other", MEDIA, "off", CONTACTS)
        val entries = FeedOrder.layout(
            order, listOf(plain, other, off), shownBuiltIns = setOf(MEDIA, CONTACTS)
        )
        assertEquals(listOf("plain", "other", MEDIA, CONTACTS), entries.map { it.key })
        assertNull(entries.first { it.key == MEDIA }.card)
    }

    // A fullscreen card is the feed's last page, wherever it stands in
    // the stored order.
    @Test
    fun layoutPutsAFullscreenCardLast() {
        val full = FeedCard(id = "full", fillPage = true)
        val plain = FeedCard(id = "plain")
        val other = FeedCard(id = "other")
        val entries = FeedOrder.layout(
            listOf("full", "plain", MEDIA, "other"),
            listOf(full, plain, other),
            shownBuiltIns = setOf(MEDIA)
        )
        assertEquals(listOf("plain", MEDIA, "other", "full"), entries.map { it.key })
    }

    @Test
    fun frameDefaultsOnForOldCards() {
        assertEquals(true, FeedCard(id = "old").showFrame)
    }
}
