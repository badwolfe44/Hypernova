package com.hypernova.launcher.ui

// "Move page left" and "Move page right" (#66), for a screen reader or a
// switch that can't drag a page. Left and right are meant on screen: pages
// run right to left in a right-to-left language, so there moving a page left
// moves it later in the order, and right earlier.
object PageMoves {

    // Where `page` goes moved one place toward the screen's left (or right),
    // or null when it is already the page at that end.
    fun target(page: Int, count: Int, toLeft: Boolean, rtl: Boolean): Int? {
        if (page !in 0 until count) return null
        val to = if (toLeft != rtl) page - 1 else page + 1
        return to.takeIf { it in 0 until count }
    }
}
