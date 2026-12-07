package com.hypernova.launcher.ui

import android.graphics.RectF
import android.view.View
import androidx.viewpager2.widget.ViewPager2

// Zoom out while dragging: with the drop targets showing, the home page
// shrinks into the room between the target bar and the dock for as long as
// a drag lasts, so the top row is no longer under the targets. The pager
// scales about its top centre and slides down, as edit mode's zoom does, so
// one hands over to the other without a jump. The drag's hit tests, hover
// and drop already measure the page through any scale (screenScale).
internal class DragZoom(private val pager: ViewPager2, private val bar: View) {

    var zoomed = false
        private set

    // The pager's transform at one moment. A drop takes it as it lets go,
    // so its settle can aim where the target will be once the page is back
    // at full size; the page grows back as the picture flies.
    class Snapshot(
        private val originX: Float,
        private val originY: Float,
        private val pivotX: Float,
        private val pivotY: Float,
        private val translationX: Float,
        private val translationY: Float,
        private val scaleX: Float,
        private val scaleY: Float
    ) {
        fun atRest(rect: RectF): RectF = RectF(
            restX(rect.left), restY(rect.top), restX(rect.right), restY(rect.bottom)
        )

        fun restX(x: Float) = atRest(x, originX, pivotX, translationX, scaleX)

        fun restY(y: Float) = atRest(y, originY, pivotY, translationY, scaleY)
    }

    fun snapshot(): Snapshot {
        val origin = restOrigin()
        return Snapshot(
            origin[0].toFloat(), origin[1].toFloat(), pager.pivotX, pager.pivotY,
            pager.translationX, pager.translationY, pager.scaleX, pager.scaleY
        )
    }

    // Where the pager's top-left corner is with no transform: its parent is
    // never scaled, so that is the parent's corner plus the pager's offset.
    private fun restOrigin(): IntArray {
        val location = IntArray(2)
        (pager.parent as? View)?.getLocationOnScreen(location)
        location[0] += pager.left
        location[1] += pager.top
        return location
    }

    // The page's canvas as it sits at full size, on screen: a drag over
    // the margins the zoom opens still lands on the page's nearest cells.
    fun restCanvasRect(): RectF? {
        val canvas = pager.currentWorkspaceCanvas() ?: return null
        return snapshot().atRest(RectF(canvas.screenRect()))
    }

    fun zoomOut(gapPx: Int, durationMs: Long) {
        val grid = restCanvasRect() ?: return
        if (grid.height() <= 0f) return
        val barRect = bar.screenRect()
        val fit = fit(
            pagerTop = restOrigin()[1].toFloat(),
            gridTop = grid.top,
            gridBottom = grid.bottom,
            clearTop = (barRect.bottom + gapPx).toFloat()
        )
        zoomed = true
        pager.animate().cancel()
        pager.pivotX = pager.width / 2f
        pager.pivotY = 0f
        animateTo(fit.scale, fit.translationY, durationMs)
    }

    // Back to full size, if the page was zoomed for this drag.
    fun release(durationMs: Long) {
        if (!zoomed) return
        zoomed = false
        animateTo(1f, 0f, durationMs)
    }

    private fun animateTo(scale: Float, translationY: Float, durationMs: Long) {
        if (durationMs <= 0L) {
            pager.animate().cancel()
            pager.scaleX = scale
            pager.scaleY = scale
            pager.translationY = translationY
        } else {
            pager.animate().scaleX(scale).scaleY(scale).translationY(translationY).setDuration(durationMs).start()
        }
    }

    data class Fit(val scale: Float, val translationY: Float)

    companion object {
        // The page at four fifths of its size, smaller only where the room
        // under the bar asks for it, never below MIN_SCALE.
        const val PREFERRED_SCALE = 0.8f
        const val MIN_SCALE = 0.6f

        // All in screen pixels with the page at full size: the pager's top,
        // the grid's top and bottom, and the lowest the bar reaches plus a
        // gap. The grid is scaled about the pager's top centre and centred
        // in the room between that line and its own bottom.
        fun fit(pagerTop: Float, gridTop: Float, gridBottom: Float, clearTop: Float): Fit {
            val height = gridBottom - gridTop
            if (height <= 0f) return Fit(1f, 0f)
            val room = gridBottom - clearTop
            val scale = minOf(PREFERRED_SCALE, room / height).coerceAtLeast(MIN_SCALE)
            val top = clearTop + ((room - height * scale) / 2f).coerceAtLeast(0f)
            // The grid's top under the transform: pagerTop + ty + (gridTop - pagerTop) * scale.
            return Fit(scale, top - pagerTop - (gridTop - pagerTop) * scale)
        }

        // A coordinate on screen under a view's transform, taken back to
        // where it is with the transform gone: origin and pivot as laid out,
        // translation and scale as they are.
        fun atRest(value: Float, origin: Float, pivot: Float, translation: Float, scale: Float): Float {
            val s = scale.takeIf { it > 0f } ?: 1f
            return origin + pivot + (value - origin - pivot - translation) / s
        }
    }
}
