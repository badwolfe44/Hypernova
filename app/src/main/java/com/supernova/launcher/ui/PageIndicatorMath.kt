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
