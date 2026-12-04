package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.view.Gravity
import android.view.Surface

// Side dock in landscape: a phone turned on its side stands its dock up as a
// column along the edge that was the bottom of the phone, the way Nova does,
// instead of a short row under a short page. The first slot sits at the
// bottom of the column, the last at the top. Tablets keep their row: their
// landscape page has the height for it.
internal object SideDock {

    // The screen edge the column stands on (Gravity.LEFT or Gravity.RIGHT),
    // or 0 for the usual row. Turned a quarter anticlockwise (90) the phone's
    // bottom is on the right; a quarter clockwise (270), on the left.
    // Physical edges on purpose: the column stands where the phone's bottom
    // went, which START/END would mirror in a right-to-left language.
    @SuppressLint("RtlHardcoded")
    fun edge(landscape: Boolean, wide: Boolean, dockEnabled: Boolean, wanted: Boolean, rotation: Int): Int = when {
        !wanted || !landscape || wide || !dockEnabled -> 0
        rotation == Surface.ROTATION_90 -> Gravity.RIGHT
        rotation == Surface.ROTATION_270 -> Gravity.LEFT
        // Landscape at a natural rotation: not a phone on its side, or a
        // turn the configuration has not caught up with yet.
        else -> 0
    }

    // The ranks of one dock page, top of the column first: the first slot
    // at the bottom.
    fun ranksTopDown(rankBase: Int, count: Int): List<Int> = (count - 1 downTo 0).map { rankBase + it }

    // How much of the column's length each slot may have for its icon box,
    // label and padding.
    fun slotLength(columnLength: Int, count: Int): Int = columnLength / count.coerceAtLeast(1)
}
