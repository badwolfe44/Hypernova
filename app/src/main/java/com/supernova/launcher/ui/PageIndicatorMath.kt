package com.supernova.launcher.ui

import kotlin.math.abs
import kotlin.math.floor

// The page indicator's arithmetic, kept apart from the view so it can be
// tested. Positions are in pages: 1.25 is a quarter of the way from page 1 to
// page 2. Past the last page is the infinite-scroll wrap round to the first.
internal object PageIndicatorMath {

    // Within this much of a page the stretching dot settles onto it
    // (Launcher3's SHIFT_THRESHOLD).
    const val SETTLE_ZONE = 0.1f

    // Where the DOTS style's dot is headed for a scroll position: onto a page
    // it is within SETTLE_ZONE of, stretched across both neighbours in
    // between. Wrapping round from the last page it stays on the last until
    // the move is half done, then heads for the first.
    fun dotTarget(scroll: Float, pageCount: Int): Float {
        val last = (pageCount - 1).toFloat()
        if (scroll > last) return if (scroll - last > 0.5f) 0f else last
        val left = floor(scroll)
        val fraction = scroll - left
        return when {
            fraction < SETTLE_ZONE -> left
            fraction > 1f - SETTLE_ZONE -> left + 1f
            else -> left + 0.5f
        }
    }

    // The next stop on the dot's way to its target. It moves half a page at a
    // time, so it first stretches over the next page and then lets go of the
    // one it left (Launcher3's animateToPosition), and goes straight there
    // from within half a page - or from over a page away, the wrap from one
    // end to the other, which would otherwise crawl across every page.
    fun nextDotStop(position: Float, target: Float): Float {
        val distance = abs(target - position)
        return when {
            distance <= 0.5f || distance > 1f -> target
            target > position -> position + 0.5f
            else -> position - 0.5f
        }
    }

    // The stretching dot's left and right edges, measured from the first
    // dot's centre, for a position between pages: over the first half page
    // its right edge runs on to cover the next dot, over the second its left
    // edge catches up.
    fun dotSpan(position: Float, radius: Float, spacing: Float, out: FloatArray) {
        val start = floor(position)
        val delta = position - start
        var left = start * spacing - radius
        var right = left + 2f * radius
        if (delta < 0.5f) {
            right += delta * spacing * 2f
        } else {
            right += spacing
            left += (delta - 0.5f) * spacing * 2f
        }
        out[0] = left
        out[1] = right
    }

    // Below this share of their size the dots are too small to tell apart:
    // the row is drawn as the LINE style instead.
    const val MIN_DOT_SCALE = 0.5f

    // How far the dot styles shrink to fit a row of pageCount dots, centres
    // spacing apart, within width less a margin at each end: 1 when they fit
    // as they are, less with many pages on a narrow screen, so the row stays
    // on screen rather than running off both ends.
    fun dotScale(pageCount: Int, width: Float, radius: Float, spacing: Float, margin: Float): Float {
        if (pageCount <= 1) return 1f
        val needed = (pageCount - 1) * spacing + 2f * radius
        val room = (width - 2f * margin).coerceAtLeast(0f)
        return (room / needed).coerceAtMost(1f)
    }

    // A scroll position as the gliding styles draw it. Once a wrap from the
    // last page is half done the mark comes in from before the first page, so
    // it slides off one end and on at the other rather than running back
    // across the whole row.
    fun wrapped(scroll: Float, pageCount: Int): Float {
        val last = (pageCount - 1).toFloat()
        return if (scroll > last + 0.5f) scroll - pageCount else scroll
    }

    // The LINE style's left edge: a 1/pageCount share of the width, gliding
    // from the left end on the first page to the right end on the last.
    fun lineLeft(scroll: Float, pageCount: Int, width: Float): Float {
        if (pageCount <= 1) return 0f
        val segment = width / pageCount
        return wrapped(scroll, pageCount) / (pageCount - 1) * (width - segment)
    }

    // The page a touch at x picks (#78), x measured from the indicator's
    // left edge. Dots: the nearest dot, the row centred with its dots
    // spacing apart. The line (spacing 0, and the dots drawn as the line once
    // there are too many): the 1/pageCount share of the width the line covers
    // on that page. Right to left the first page is at the right end. Past
    // either end is the page at that end, so a scrub can run off the strip.
    fun pageAt(x: Float, width: Float, pageCount: Int, spacing: Float, rtl: Boolean): Int {
        if (pageCount <= 1 || width <= 0f) return 0
        val along = if (rtl) width - x else x
        val page = if (spacing > 0f) {
            val firstX = (width - (pageCount - 1) * spacing) / 2f
            Math.round((along - firstX) / spacing)
        } else {
            floor(along / width * pageCount).toInt()
        }
        return page.coerceIn(0, pageCount - 1)
    }

    // Where across the indicator a press counts as one on it, into out as
    // left and right edges: the row of dots with half a gap beyond each end,
    // widened about its centre to minWidth (a short row is still easy to
    // hit), or the whole width for the line, which travels all of it.
    fun touchSpan(width: Float, pageCount: Int, spacing: Float, minWidth: Float, out: FloatArray) {
        if (spacing <= 0f) {
            out[0] = 0f
            out[1] = width
            return
        }
        val half = maxOf(pageCount * spacing, minWidth) / 2f
        out[0] = (width / 2f - half).coerceAtLeast(0f)
        out[1] = (width / 2f + half).coerceAtMost(width)
    }

    // Whether a press at y, measured from the top of an indicator height
    // tall, is on the rows its marks are drawn across: the marks centre in
    // it, the tallest markHalf above and below the middle. There a press is
    // always the indicator's; above and below them, in the strip's extra
    // height for a finger, only off what lies under it (#78).
    fun onMarkRows(y: Float, height: Float, markHalf: Float): Boolean = abs(y - height / 2f) <= markHalf

    // How many pager positions from page from to page to. With infinite
    // scroll a tap goes the short way round, so the first page from the last
    // is the next one along, as a swipe would take it; ties go the direct
    // way. Otherwise, and for a scrub that follows the finger, it is the
    // direct way.
    fun pageStep(from: Int, to: Int, pageCount: Int, shortWay: Boolean): Int {
        val direct = to - from
        if (!shortWay || pageCount <= 2) return direct
        val around = if (direct > 0) direct - pageCount else direct + pageCount
        return if (abs(around) < abs(direct)) around else direct
    }

    // A horizontally paged folder's page count, from its grid's scroll range
    // and one page's width (the extent): the range is every page but the
    // last's start plus a page, so whole pages divide it evenly.
    fun folderPageCount(range: Int, extent: Int): Int =
        if (extent <= 0) 1 else ((range + extent / 2) / extent).coerceAtLeast(1)

    // The same count before the grid has laid out, from the rows its apps
    // fill and the rows a page shows: the folder decides on its dots before
    // its card is first measured, so the card is placed at its full height.
    fun folderPagesFor(rowsNeeded: Int, visibleRows: Int): Int =
        if (visibleRows <= 0) 1 else ((rowsNeeded + visibleRows - 1) / visibleRows).coerceAtLeast(1)

    // Where a paged folder is, in pages from its first, for the scroll offset
    // the grid hands out. That offset is on screen: right to left the first
    // page is the rightmost, at the far end of the range, so it is counted
    // back from there.
    fun folderScroll(offset: Int, range: Int, extent: Int, rtl: Boolean): Float {
        if (extent <= 0) return 0f
        val max = (range - extent).coerceAtLeast(0)
        val along = (if (rtl) max - offset else offset).coerceIn(0, max)
        return along / extent.toFloat()
    }
}
