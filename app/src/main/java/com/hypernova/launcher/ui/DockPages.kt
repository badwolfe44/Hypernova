package com.hypernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Picture
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.Interpolator
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import androidx.core.view.isEmpty
import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.LauncherItem

// Where each dock page sits. Page 0, the dock a one-page dock has and the one
// Home brings back, is drawn in the middle; the pages added after it go right,
// then left, then right again. Stored ranks stay page * dockCount + slot, so
// only the order on screen depends on this.
object DockPages {
    // The page's place on screen, 0 = leftmost.
    fun position(page: Int, pages: Int): Int {
        val middle = (pages - 1) / 2
        return when {
            page <= 0 -> middle
            page % 2 == 1 -> middle + (page + 1) / 2
            else -> middle - page / 2
        }
    }

    // The page drawn at a place on screen.
    fun pageAt(position: Int, pages: Int): Int =
        (0 until pages).firstOrNull { position(it, pages) == position } ?: 0

    // The page a flick lands on. toRight: the page to the right of this one
    // comes in (the finger moved left). wrap: infinite scroll.
    fun step(page: Int, pages: Int, toRight: Boolean, wrap: Boolean): Int {
        if (pages <= 1) return 0
        val next = position(page, pages) + if (toRight) 1 else -1
        val landed = if (wrap) next.mod(pages) else next.coerceIn(0, pages - 1)
        return pageAt(landed, pages)
    }

    // Whether a quick flick over a paged dock turns it, and which way: 1 for
    // the page to the right (in a side dock's column, the page above), -1
    // for the other, 0 for no turn. A row turns on a sideways flick, the
    // finger going left bringing in the page on the right. A side dock's
    // column, the row stood up with its first slot at the bottom, turns on
    // a flick along it instead of across its narrow width: the finger going
    // down brings in the page above, as the page follows the finger.
    // distance: how far the finger must go along the dock; slack: how far
    // it may stray across it.
    fun flick(dx: Float, dy: Float, vertical: Boolean, distance: Float, slack: Float): Int {
        val along = if (vertical) dy else -dx
        val across = if (vertical) dx else dy
        if (kotlin.math.abs(along) <= distance || kotlin.math.abs(across) >= slack) return 0
        return if (along > 0) 1 else -1
    }

    // Which side `to` comes in from when the dock turns from `from`: 1 from
    // the right, -1 from the left, 0 when it is the same page.
    fun direction(from: Int, to: Int, pages: Int): Int =
        position(to, pages).compareTo(position(from, pages))

    // The rank an app added from a menu (Add to Dock) takes: the first free
    // slot, the main page's from left to right and then each added page's in
    // turn. Null when every slot of every page is taken, or there is no dock.
    fun firstFreeRank(items: List<LauncherItem>, dockCount: Int, pages: Int): Int? {
        if (dockCount <= 0) return null
        val taken = items.filter { it.container == ContainerType.DOCK }.map { it.rank }.toSet()
        return (0 until dockCount * pages.coerceAtLeast(1)).firstOrNull { it !in taken }
    }
}

// The dock's page turn: the page that was showing slides out one way while the
// new page's slots slide in from the other. The old page is recorded as a
// Picture before the slots are rebuilt (its icon views are reused by the new
// page) and drawn in the bar's overlay; both stay inside the bar's padding.
class DockSlide(private val bar: ViewGroup) {
    private var running: ValueAnimator? = null

    // What the bar's slots draw now, or null when there is nothing to move.
    fun capture(): Picture? {
        if (!bar.isLaidOut || bar.width == 0 || bar.isEmpty()) return null
        val picture = Picture()
        val canvas = picture.beginRecording(bar.width, bar.height)
        for (i in 0 until bar.childCount) {
            val child = bar.getChildAt(i)
            if (child.visibility != View.VISIBLE) continue
            canvas.withTranslation(child.left + child.translationX, child.top + child.translationY) {
                child.draw(this)
            }
        }
        picture.endRecording()
        return picture
    }

    // direction 1: the new page comes in from the right; -1 from the left.
    // vertical: a side dock's column, where the page on the right stands
    // above, so 1 comes in from the top and -1 from the bottom.
    fun play(old: Picture, direction: Int, durationMs: Long, vertical: Boolean = false) {
        cancel()
        if (direction == 0 || durationMs <= 0L) return
        val travel = if (vertical) {
            (bar.height - bar.paddingTop - bar.paddingBottom).toFloat()
        } else {
            (bar.width - bar.paddingLeft - bar.paddingRight).toFloat()
        }
        // Down the screen is the column's way back to the left.
        val sign = if (vertical) -1 else 1
        val leaving = LeavingPage(old, bar, vertical)
        leaving.setBounds(0, 0, bar.width, bar.height)
        bar.overlay.add(leaving)
        fun place(progress: Float) {
            leaving.offset = -sign * direction * travel * progress
            leaving.invalidateSelf()
            val incoming = sign * direction * travel * (1f - progress)
            for (i in 0 until bar.childCount) {
                val child = bar.getChildAt(i)
                if (vertical) child.translationY = incoming else child.translationX = incoming
            }
        }
        place(0f)
        running = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = SCROLL
            addUpdateListener { place(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    bar.overlay.remove(leaving)
                    for (i in 0 until bar.childCount) {
                        bar.getChildAt(i).translationX = 0f
                        bar.getChildAt(i).translationY = 0f
                    }
                    if (running === animation) running = null
                }
            })
            start()
        }
    }

    // Lands a turn still in flight, so the slots it moves are back in place.
    fun cancel() {
        running?.end()
        running = null
    }

    private class LeavingPage(
        private val picture: Picture,
        private val bar: View,
        private val vertical: Boolean
    ) : Drawable() {
        var offset = 0f

        override fun draw(canvas: Canvas) {
            if (vertical) {
                canvas.withClip(0, bar.paddingTop, bar.width, bar.height - bar.paddingBottom) {
                    translate(0f, offset)
                    drawPicture(picture)
                }
            } else {
                canvas.withClip(bar.paddingLeft, 0, bar.width - bar.paddingRight, bar.height) {
                    translate(offset, 0f)
                    drawPicture(picture)
                }
            }
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private companion object {
        // Launcher3's page scroll curve (quintic ease-out), the one its paged
        // views settle with.
        val SCROLL = Interpolator { t ->
            val u = t - 1f
            u * u * u * u * u + 1f
        }
    }
}
