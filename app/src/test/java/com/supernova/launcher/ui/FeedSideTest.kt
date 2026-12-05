package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The feed parks before the first page: on the left, and on the right in a
// right-to-left layout, where the pager puts page 1 to the left of page 0.
class FeedSideTest {

    private val width = 1080f

    @Test
    fun `left to right keeps the feed on the left`() {
        assertEquals(FeedSide.LEFT, FeedSide.of(rtl = false))
        assertEquals(-width, FeedSide.LEFT.parkedX(width))
        // A rightward finger brings it in.
        assertEquals(1f, FeedSide.LEFT.opening)
    }

    @Test
    fun `right to left parks the feed on the right`() {
        assertEquals(FeedSide.RIGHT, FeedSide.of(rtl = true))
        assertEquals(width, FeedSide.RIGHT.parkedX(width))
        // A leftward finger brings it in; a rightward one is the page-1 swipe.
        assertEquals(-1f, FeedSide.RIGHT.opening)
    }

    @Test
    fun `a drag is held between parked and open on either side`() {
        assertEquals(-width, FeedSide.LEFT.clamp(-2 * width, width))
        assertEquals(0f, FeedSide.LEFT.clamp(50f, width))
        assertEquals(-300f, FeedSide.LEFT.clamp(-300f, width))
        assertEquals(width, FeedSide.RIGHT.clamp(2 * width, width))
        assertEquals(0f, FeedSide.RIGHT.clamp(-50f, width))
        assertEquals(300f, FeedSide.RIGHT.clamp(300f, width))
    }

    @Test
    fun `how far in reads the same from either side`() {
        for (side in FeedSide.entries) {
            assertEquals(0f, side.shown(side.parkedX(width), width), 0.0001f)
            assertEquals(1f, side.shown(0f, width), 0.0001f)
            assertEquals(0.25f, side.shown(side.parkedX(width) * 0.75f, width), 0.0001f)
        }
        assertEquals(0f, FeedSide.RIGHT.shown(10f, 0f))
    }

    @Test
    fun `the edge gutter is on the feed's side`() {
        val gutter = 63f
        assertTrue(FeedSide.LEFT.inEdgeGutter(10f, width, gutter))
        assertFalse(FeedSide.LEFT.inEdgeGutter(width - 10f, width, gutter))
        assertTrue(FeedSide.RIGHT.inEdgeGutter(width - 10f, width, gutter))
        assertFalse(FeedSide.RIGHT.inEdgeGutter(10f, width, gutter))
    }

    // On Page the desktop leaves away from the feed: rightward in a
    // left-to-right layout, leftward in a right-to-left one, its edge kept
    // against the pane's at every step.
    @Test
    fun `page pushes the desktop away from the feed's side`() {
        assertEquals(width, FeedTransition.PAGE.homeShiftX(1f, FeedSide.LEFT.parkedX(width)))
        assertEquals(-width, FeedTransition.PAGE.homeShiftX(1f, FeedSide.RIGHT.parkedX(width)))
        for (step in 0..10) {
            val shown = step / 10f
            val parked = FeedSide.RIGHT.parkedX(width)
            // The pane's left edge, coming in from the right.
            val paneLeft = parked * (1f - shown)
            val desktopRight = FeedTransition.PAGE.homeShiftX(shown, parked) + width
            assertEquals(paneLeft, desktopRight, 0.001f)
        }
    }
}
