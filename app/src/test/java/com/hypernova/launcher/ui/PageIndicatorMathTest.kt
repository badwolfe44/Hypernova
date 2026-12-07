package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageIndicatorMathTest {

    private val delta = 0.0001f

    @Test
    fun theDotSettlesNearAPageAndSpansTwoInBetween() {
        assertEquals(1f, PageIndicatorMath.dotTarget(1.05f, 4), delta)
        assertEquals(1.5f, PageIndicatorMath.dotTarget(1.2f, 4), delta)
        assertEquals(1.5f, PageIndicatorMath.dotTarget(1.8f, 4), delta)
        assertEquals(2f, PageIndicatorMath.dotTarget(1.95f, 4), delta)
        assertEquals(3f, PageIndicatorMath.dotTarget(3f, 4), delta)
    }

    @Test
    fun aWrapFromTheLastPageSwitchesEndsHalfWay() {
        assertEquals(2f, PageIndicatorMath.dotTarget(2.3f, 3), delta)
        assertEquals(0f, PageIndicatorMath.dotTarget(2.7f, 3), delta)
    }

    @Test
    fun theDotWalksHalfAPageAtATime() {
        assertEquals(0.5f, PageIndicatorMath.nextDotStop(0f, 1f), delta)
        assertEquals(1f, PageIndicatorMath.nextDotStop(0.5f, 1f), delta)
        assertEquals(1.5f, PageIndicatorMath.nextDotStop(2f, 1f), delta)
        // Off the half-page grid it still lands on the target, never past it.
        assertEquals(1f, PageIndicatorMath.nextDotStop(0.63f, 1f), delta)
        // The wrap between the ends goes straight across.
        assertEquals(0f, PageIndicatorMath.nextDotStop(4f, 0f), delta)
    }

    @Test
    fun theDotStretchesOntoTheNextPageThenLetsGo() {
        val out = FloatArray(2)
        // On page 1: a plain dot around its centre, 12 along.
        PageIndicatorMath.dotSpan(1f, 4f, 12f, out)
        assertEquals(8f, out[0], delta)
        assertEquals(16f, out[1], delta)
        // Half way: from page 1's left edge to page 2's right edge.
        PageIndicatorMath.dotSpan(1.5f, 4f, 12f, out)
        assertEquals(8f, out[0], delta)
        assertEquals(28f, out[1], delta)
        // Three quarters: the left edge half way across.
        PageIndicatorMath.dotSpan(1.75f, 4f, 12f, out)
        assertEquals(14f, out[0], delta)
        assertEquals(28f, out[1], delta)
    }

    @Test
    fun theGlidingMarksComeInFromTheOtherEndOnAWrap() {
        assertEquals(2.4f, PageIndicatorMath.wrapped(2.4f, 3), delta)
        assertEquals(-0.4f, PageIndicatorMath.wrapped(2.6f, 3), delta)
    }

    @Test
    fun theLineRunsFromEndToEnd() {
        assertEquals(0f, PageIndicatorMath.lineLeft(0f, 3, 900f), delta)
        assertEquals(300f, PageIndicatorMath.lineLeft(1f, 3, 900f), delta)
        assertEquals(600f, PageIndicatorMath.lineLeft(2f, 3, 900f), delta)
        assertEquals(0f, PageIndicatorMath.lineLeft(0f, 1, 900f), delta)
    }
    @Test
    fun aPagedFolderCountsAPagePerViewportWidth() {
        // Three pages 300 wide: the last starts at 600, the range is 900.
        assertEquals(3, PageIndicatorMath.folderPageCount(900, 300))
        assertEquals(1, PageIndicatorMath.folderPageCount(300, 300))
        // Not laid out yet: one page, so no dots.
        assertEquals(1, PageIndicatorMath.folderPageCount(0, 0))
        assertEquals(1, PageIndicatorMath.folderPageCount(0, 300))
    }

    @Test
    fun aPagedFolderKnowsItsPagesBeforeLayout() {
        // 7 rows of apps, 3 a page: two full pages and one more row.
        assertEquals(3, PageIndicatorMath.folderPagesFor(7, 3))
        assertEquals(2, PageIndicatorMath.folderPagesFor(6, 3))
        // Every row fits: one page, so no dots.
        assertEquals(1, PageIndicatorMath.folderPagesFor(3, 3))
        assertEquals(1, PageIndicatorMath.folderPagesFor(1, 0))
    }

    @Test
    fun aPagedFolderIsWhereItsOffsetSaysLeftToRight() {
        assertEquals(0f, PageIndicatorMath.folderScroll(0, 900, 300, rtl = false), delta)
        assertEquals(1.5f, PageIndicatorMath.folderScroll(450, 900, 300, rtl = false), delta)
        assertEquals(2f, PageIndicatorMath.folderScroll(600, 900, 300, rtl = false), delta)
    }

    @Test
    fun rightToLeftAPagedFolderCountsBackFromTheFarEnd() {
        // The first page is the rightmost, at the end of the on-screen range.
        assertEquals(0f, PageIndicatorMath.folderScroll(600, 900, 300, rtl = true), delta)
        assertEquals(0.5f, PageIndicatorMath.folderScroll(450, 900, 300, rtl = true), delta)
        assertEquals(2f, PageIndicatorMath.folderScroll(0, 900, 300, rtl = true), delta)
    }

    @Test
    fun dotsThatFitKeepTheirSize() {
        // Five 8dp dots 12dp apart are 56dp: well inside 360dp.
        assertEquals(1f, PageIndicatorMath.dotScale(5, 360f, 4f, 12f, 16f), delta)
        assertEquals(1f, PageIndicatorMath.dotScale(1, 10f, 4f, 12f, 16f), delta)
    }

    @Test
    fun manyDotsShrinkToTheWidth() {
        // 40 dots need 39 * 12 + 8 = 476dp; 360dp less the margins leaves 328.
        val scale = PageIndicatorMath.dotScale(40, 360f, 4f, 12f, 16f)
        assertEquals(328f / 476f, scale, delta)
        assertTrue(scale >= PageIndicatorMath.MIN_DOT_SCALE)
    }

    @Test
    fun dotsTooSmallToTellApartFallBelowTheLineThreshold() {
        // A narrow strip with many pages: the view draws the line instead.
        assertTrue(PageIndicatorMath.dotScale(40, 150f, 4f, 12f, 16f) < PageIndicatorMath.MIN_DOT_SCALE)
        assertEquals(0f, PageIndicatorMath.dotScale(40, 20f, 4f, 12f, 16f), delta)
    }

    @Test
    fun aTouchPicksTheNearestDot() {
        // Five dots 12 apart centred in 120: centres at 36, 48, 60, 72, 84.
        assertEquals(0, PageIndicatorMath.pageAt(36f, 120f, 5, 12f, rtl = false))
        assertEquals(1, PageIndicatorMath.pageAt(53f, 120f, 5, 12f, rtl = false))
        assertEquals(2, PageIndicatorMath.pageAt(55f, 120f, 5, 12f, rtl = false))
        assertEquals(4, PageIndicatorMath.pageAt(84f, 120f, 5, 12f, rtl = false))
        // Off either end of the row is the page at that end.
        assertEquals(0, PageIndicatorMath.pageAt(-10f, 120f, 5, 12f, rtl = false))
        assertEquals(4, PageIndicatorMath.pageAt(200f, 120f, 5, 12f, rtl = false))
    }

    @Test
    fun rightToLeftTheFirstDotIsAtTheRightEnd() {
        assertEquals(0, PageIndicatorMath.pageAt(84f, 120f, 5, 12f, rtl = true))
        assertEquals(4, PageIndicatorMath.pageAt(36f, 120f, 5, 12f, rtl = true))
        // The line too: the first page's share is the right-hand quarter.
        assertEquals(0, PageIndicatorMath.pageAt(90f, 100f, 4, 0f, rtl = true))
        assertEquals(3, PageIndicatorMath.pageAt(10f, 100f, 4, 0f, rtl = true))
    }

    @Test
    fun alongTheLineEachPageHasItsShare() {
        // Four pages over 100: a quarter each, as the line covers them.
        assertEquals(0, PageIndicatorMath.pageAt(0f, 100f, 4, 0f, rtl = false))
        assertEquals(0, PageIndicatorMath.pageAt(24.9f, 100f, 4, 0f, rtl = false))
        assertEquals(1, PageIndicatorMath.pageAt(25f, 100f, 4, 0f, rtl = false))
        assertEquals(3, PageIndicatorMath.pageAt(99.9f, 100f, 4, 0f, rtl = false))
        assertEquals(3, PageIndicatorMath.pageAt(150f, 100f, 4, 0f, rtl = false))
        // The compact indicator for many pages is drawn, and touched, as it.
        assertEquals(39, PageIndicatorMath.pageAt(359f, 360f, 40, 0f, rtl = false))
        assertEquals(20, PageIndicatorMath.pageAt(180f, 360f, 40, 0f, rtl = false))
        // One page: nothing to pick.
        assertEquals(0, PageIndicatorMath.pageAt(80f, 100f, 1, 12f, rtl = false))
    }

    @Test
    fun aShortRowOfDotsStillTakesAFingerWideSpan() {
        val out = FloatArray(2)
        // Two dots 12 apart want 24: widened to 48 about the centre.
        PageIndicatorMath.touchSpan(360f, 2, 12f, 48f, out)
        assertEquals(156f, out[0], delta)
        assertEquals(204f, out[1], delta)
        // Ten dots: the row and half a gap beyond each end.
        PageIndicatorMath.touchSpan(360f, 10, 12f, 48f, out)
        assertEquals(120f, out[0], delta)
        assertEquals(240f, out[1], delta)
        // Never past the strip's own edges.
        PageIndicatorMath.touchSpan(40f, 10, 12f, 48f, out)
        assertEquals(0f, out[0], delta)
        assertEquals(40f, out[1], delta)
        // The line: the whole width.
        PageIndicatorMath.touchSpan(360f, 10, 0f, 48f, out)
        assertEquals(0f, out[0], delta)
        assertEquals(360f, out[1], delta)
    }

    @Test
    fun onlyTheMarksRowsAreAlwaysTheIndicatorsToPress() {
        // A 48 tall strip, marks 6 above and below its middle (24).
        assertTrue(PageIndicatorMath.onMarkRows(24f, 48f, 6f))
        assertTrue(PageIndicatorMath.onMarkRows(18f, 48f, 6f))
        assertTrue(PageIndicatorMath.onMarkRows(30f, 48f, 6f))
        // The extra height over the grid's bottom row and the dock's top.
        assertFalse(PageIndicatorMath.onMarkRows(17f, 48f, 6f))
        assertFalse(PageIndicatorMath.onMarkRows(31f, 48f, 6f))
        assertFalse(PageIndicatorMath.onMarkRows(2f, 48f, 6f))
        assertFalse(PageIndicatorMath.onMarkRows(46f, 48f, 6f))
    }

    @Test
    fun aTapWithInfiniteScrollGoesTheShortWayRound() {
        assertEquals(-4, PageIndicatorMath.pageStep(4, 0, 5, shortWay = false))
        assertEquals(1, PageIndicatorMath.pageStep(4, 0, 5, shortWay = true))
        assertEquals(-1, PageIndicatorMath.pageStep(0, 4, 5, shortWay = true))
        assertEquals(2, PageIndicatorMath.pageStep(1, 3, 5, shortWay = true))
        // A tie goes the direct way.
        assertEquals(2, PageIndicatorMath.pageStep(0, 2, 4, shortWay = true))
        assertEquals(0, PageIndicatorMath.pageStep(3, 3, 5, shortWay = true))
        // Two pages: the other one either way.
        assertEquals(-1, PageIndicatorMath.pageStep(1, 0, 2, shortWay = true))
    }

    @Test
    fun aPagedFolderPositionStaysOnItsPages() {
        // An overscrolled or stale offset never puts the dot off either end.
        assertEquals(2f, PageIndicatorMath.folderScroll(700, 900, 300, rtl = false), delta)
        assertEquals(0f, PageIndicatorMath.folderScroll(-20, 900, 300, rtl = false), delta)
        assertEquals(0f, PageIndicatorMath.folderScroll(0, 0, 0, rtl = false), delta)
    }
}
