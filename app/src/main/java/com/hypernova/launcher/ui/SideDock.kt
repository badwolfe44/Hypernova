package com.hypernova.launcher.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.Surface
import android.view.View
import com.hypernova.launcher.data.SettingEnumSerializer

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

    // Page dots for a paged side dock, one per page, standing along the
    // column in the order the pages sit: the row's leftmost page at the
    // bottom (DockPages.position), as the row's first slot is. The dot that
    // is lit, counted from the top.
    fun litDotFromTop(page: Int, pages: Int): Int =
        if (pages <= 1) 0 else pages - 1 - DockPages.position(page, pages)

    // Where the dots' centres fall along the column, top first: `gap` apart
    // and centred on its length.
    fun dotCentres(count: Int, length: Int, gap: Float): List<Float> {
        if (count <= 0) return emptyList()
        val first = length / 2f - gap * (count - 1) / 2f
        return (0 until count).map { first + it * gap }
    }

    // How far across the column the dots stand: in the middle of the padding
    // on the side that faces the page (the column's right on the left edge,
    // its left on the right edge), and never so near the edge that a dot is
    // cut by it.
    @SuppressLint("RtlHardcoded")
    fun dotsAcross(width: Int, edge: Int, innerPadding: Int, radius: Float): Float {
        val inset = maxOf(innerPadding / 2f, radius)
        return if (edge == Gravity.LEFT) width - inset else inset
    }

    // What a paged column adds to its padding on the side facing the page,
    // so the dots stand clear of the icons: with the default padding of 0
    // they sat against the middle slot's icon. Nothing when the padding is
    // already wide enough, or there is only one page and so no dots.
    // room: the padding the dots need (DOTS_ROOM_DP).
    fun dotsRoom(pages: Int, innerPadding: Int, room: Int): Int =
        if (pages <= 1) 0 else (room - innerPadding).coerceAtLeast(0)

    // A 5dp dot with 2.5dp clear on each side of it.
    const val DOTS_ROOM_DP = 10
}

// The side dock's page dots, drawn in the column's overlay so they neither
// take a slot nor slide with a page turn. Shown only while the column has
// more than one page; the bottom row has none.
internal class SideDockDots(private val bar: View) : Drawable() {
    private val density = bar.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pages = 0
    private var lit = 0
    private var edge = 0
    private var color = 0

    // pages: 0 or 1 hides them.
    fun show(pages: Int, page: Int, edge: Int, color: Int) {
        val shown = if (edge == 0 || pages <= 1) 0 else pages
        val lit = SideDock.litDotFromTop(page, shown)
        if (shown == this.pages && lit == this.lit && edge == this.edge && color == this.color) return
        this.pages = shown
        this.lit = lit
        this.edge = edge
        this.color = color
        setBounds(0, 0, bar.width, bar.height)
        invalidateSelf()
        bar.invalidate()
    }

    @SuppressLint("RtlHardcoded")
    override fun draw(canvas: Canvas) {
        if (pages <= 1 || bar.width == 0) return
        val radius = DOT_DP * density / 2f
        val inner = if (edge == Gravity.LEFT) bar.paddingRight else bar.paddingLeft
        val x = SideDock.dotsAcross(bar.width, edge, inner, radius)
        SideDock.dotCentres(pages, bar.height, GAP_DP * density).forEachIndexed { i, y ->
            paint.color = color
            paint.alpha = android.graphics.Color.alpha(color) * (if (i == lit) LIT_ALPHA else DIM_ALPHA) / 255
            canvas.drawCircle(x, y, radius, paint)
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val DOT_DP = 5f
        const val GAP_DP = 10f
        const val LIT_ALPHA = 255
        const val DIM_ALPHA = 90
    }
}
