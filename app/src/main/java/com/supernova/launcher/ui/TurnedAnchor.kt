package com.supernova.launcher.ui

import android.graphics.Rect
import android.graphics.RectF
import android.view.View

// A menu opened from a view turned a quarter: the search pill standing
// beside a side dock, or a button on it. Such a view's location is its turned
// top-left corner and its height is still the lying bar's, so a menu placed
// from location plus height opened over the pill and the dock column. These
// menus open beside the turned view's real bounds instead.
internal object TurnedAnchor {

    // The anchor's bounds in its own window, with every turn on it and its
    // parents applied, when that adds up to a quarter turn; null for an
    // upright anchor, whose menu places itself as it always has.
    fun boundsInWindow(anchor: View): Rect? {
        var turn = 0f
        var view: View? = anchor
        while (view != null) {
            turn += view.rotation
            view = view.parent as? View
        }
        if (!isQuarterTurn(turn)) return null
        // The same walk View.getLocationInWindow makes for a point, made for
        // all four corners at once.
        val bounds = RectF(0f, 0f, anchor.width.toFloat(), anchor.height.toFloat())
        var current: View = anchor
        while (true) {
            if (!current.matrix.isIdentity) current.matrix.mapRect(bounds)
            bounds.offset(current.left.toFloat(), current.top.toFloat())
            val parent = current.parent as? View ?: break
            bounds.offset(-parent.scrollX.toFloat(), -parent.scrollY.toFloat())
            current = parent
        }
        return Rect().also(bounds::roundOut)
    }

    // A turn standing a view on its end: 90 or 270 degrees, either way round.
    fun isQuarterTurn(degrees: Float): Boolean {
        val half = ((degrees % HALF_TURN) + HALF_TURN) % HALF_TURN
        return kotlin.math.abs(half - QUARTER_TURN) < TOLERANCE
    }

    // The card's left beside a standing anchor: out from the side with room
    // for it (the page side, away from the dock column), else the roomier
    // side, kept inside the window.
    fun besideLeft(anchorLeft: Int, anchorRight: Int, cardWidth: Int, windowWidth: Int, edge: Int, gap: Int): Int {
        val roomRight = windowWidth - edge - anchorRight - gap
        val roomLeft = anchorLeft - gap - edge
        val right = anchorRight + gap
        val left = anchorLeft - gap - cardWidth
        val placed = when {
            roomRight >= cardWidth && roomRight >= roomLeft -> right
            roomLeft >= cardWidth -> left
            roomRight >= cardWidth -> right
            roomRight >= roomLeft -> right
            else -> left
        }
        return placed.coerceIn(edge, maxOf(edge, windowWidth - cardWidth - edge))
    }

    // The card's top beside a standing anchor: level with its middle, kept
    // inside the limits (the system bars).
    fun besideTop(anchorTop: Int, anchorBottom: Int, cardHeight: Int, topLimit: Int, bottomLimit: Int): Int =
        ((anchorTop + anchorBottom) / 2 - cardHeight / 2)
            .coerceAtMost(bottomLimit - cardHeight)
            .coerceAtLeast(topLimit)

    private const val HALF_TURN = 180f
    private const val QUARTER_TURN = 90f
    private const val TOLERANCE = 1f
}
