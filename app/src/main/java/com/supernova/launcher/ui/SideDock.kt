package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.view.Gravity
import android.view.Surface
import com.supernova.launcher.data.SettingEnumSerializer

// Which edge a side dock stands on. NAV_BAR, what a store or backup without
// the key reads as, is the edge the phone's bottom (and so its navigation
// bar) went to, as the side dock always stood. LEFT and RIGHT pin it to that
// edge of the screen whichever way the phone is turned.
@kotlinx.serialization.Serializable(with = SideDockEdge.Names::class)
enum class SideDockEdge {
    NAV_BAR,
    LEFT,
    RIGHT;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<SideDockEdge>("SideDockEdge", entries, NAV_BAR)
}

// Side dock in landscape: a phone turned on its side stands its dock up as a
// column along the edge that was the bottom of the phone, the way Nova does,
// instead of a short row under a short page. The first slot sits at the
// bottom of the column, the last at the top. Tablets keep their row in
// landscape: their landscape page has the height for it. Upright, a large
// screen (smallest width 600dp and up) may take the column too, on its own
// opt-in.
internal object SideDock {

    // The screen edge the column stands on (Gravity.LEFT or Gravity.RIGHT),
    // or 0 for the usual row. Following the navigation bar, a quarter turn
    // anticlockwise (90) puts the phone's bottom on the right; a quarter
    // clockwise (270), on the left. Upright there is no side the bar is on,
    // so a column following it stands on the right.
    // Physical edges on purpose: the column stands where the phone's bottom
    // went, which START/END would mirror in a right-to-left language.
    @SuppressLint("RtlHardcoded")
    fun edge(
        landscape: Boolean,
        wide: Boolean,
        dockEnabled: Boolean,
        wanted: Boolean,
        rotation: Int,
        choice: SideDockEdge = SideDockEdge.NAV_BAR,
        largePortrait: Boolean = false
    ): Int {
        if (!dockEnabled) return 0
        // A phone on its side, or (opted in) a large screen held upright.
        val on = if (landscape) wanted && !wide else largePortrait && wide
        if (!on) return 0
        return when (choice) {
            SideDockEdge.LEFT -> Gravity.LEFT
            SideDockEdge.RIGHT -> Gravity.RIGHT
            SideDockEdge.NAV_BAR -> when {
                !landscape -> Gravity.RIGHT
                rotation == Surface.ROTATION_90 -> Gravity.RIGHT
                rotation == Surface.ROTATION_270 -> Gravity.LEFT
                // Landscape at a natural rotation: not a phone on its side,
                // or a turn the configuration has not caught up with yet.
                else -> 0
            }
        }
    }

    // The ranks of one dock page, top of the column first: the first slot
    // at the bottom.
    fun ranksTopDown(rankBase: Int, count: Int): List<Int> = (count - 1 downTo 0).map { rankBase + it }

    // How much of the column's length each slot may have for its icon box,
    // label and padding.
    fun slotLength(columnLength: Int, count: Int): Int = columnLength / count.coerceAtLeast(1)

    // Search bar beside the side dock: the desktop bar stands up as a pill
    // next to the column instead of across the bottom. Only the bar that
    // would have taken the bottom: one pinned at the top stays there, and a
    // search widget in the bar's place keeps the bottom (a hosted widget
    // turned on its side would not read).
    fun pillShown(wanted: Boolean, edge: Int, slot: BottomChrome.BarSlot?, widget: Boolean): Boolean =
        wanted && edge != 0 && !widget && slot == BottomChrome.BarSlot.BOTTOM

    // The pill's turn: its start (the magnifier, where reading begins) at
    // the bottom, near the thumb, on either edge. Left to right that is a
    // quarter turn anticlockwise and the hint reads upwards; right to left,
    // where the start is the bar's right end, a quarter turn clockwise.
    fun pillRotation(rtl: Boolean): Float = if (rtl) 90f else -90f

    // The pill is laid out lying down, length long and thickness thick, and
    // turned about its centre. The margin from the column's screen edge that
    // stands it with its near side offset from that edge: negative when the
    // lying bar is longer than the room in front of it.
    fun pillMargin(offset: Int, thickness: Int, length: Int): Int = offset + thickness / 2 - length / 2

    // How long the standing pill is: the column's length, but no longer than
    // max, so a tall screen does not get a pole.
    fun pillLength(columnLength: Int, max: Int): Int = minOf(columnLength, max).coerceAtLeast(1)
}
