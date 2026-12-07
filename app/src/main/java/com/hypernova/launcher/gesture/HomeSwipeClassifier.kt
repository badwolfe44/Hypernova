package com.hypernova.launcher.gesture

import kotlin.math.abs

// Which home-screen swipe a finger's travel amounts to, decided purely on the
// distance between the press and the lift - no velocity anywhere, so a slow
// drag counts exactly like a flick. The
// detector used to ride GestureDetector.onFling, which meant a drag that
// paused before the lift was no swipe at all.
//
// Kept free of MotionEvent so the rules can be unit-tested directly.
object HomeSwipeClassifier {

    // dx/dy are lift-minus-press, in pixels, screen axes (dy < 0 is upward).
    // canScroll answers whether the workspace pager can still scroll that way
    // (+1 = towards the next page): horizontal swipes belong to the pager
    // until it runs out of pages.
    fun classify(
        dx: Float,
        dy: Float,
        minDistance: Float,
        bias: Float,
        canScroll: (direction: Int) -> Boolean
    ): Gesture? {
        // Vertical swipes take priority, mirroring the original detector.
        if (abs(dy) >= minDistance && abs(dy) >= abs(dx) * bias) {
            return if (dy < 0) Gesture.SWIPE_UP else Gesture.SWIPE_DOWN
        }
        // Horizontal edge swipes: only when the pager is already at the edge
        // in that direction (a left swipe would scroll forward).
        if (abs(dx) >= minDistance && abs(dx) > abs(dy) * bias) {
            val direction = if (dx < 0) 1 else -1
            if (!canScroll(direction)) {
                return if (dx < 0) Gesture.SWIPE_LEFT else Gesture.SWIPE_RIGHT
            }
        }
        return null
    }

    // A three-finger swipe (#97), dx/dy being how far the fingers' midpoint
    // moved before the first of them lifted. Only up or down, and only when
    // clearly more up or down than sideways: a sideways three-finger drag
    // is nothing.
    // claimedUp/claimedDown: a finger landed on an icon that binds its own
    // swipe that way; the icon runs it mid-move, and the home binding as
    // well was two actions from one gesture.
    fun threeFingerSwipe(
        dx: Float,
        dy: Float,
        minDistance: Float,
        bias: Float,
        claimedUp: Boolean = false,
        claimedDown: Boolean = false
    ): Gesture? =
        if (abs(dy) >= minDistance && abs(dy) >= abs(dx) * bias && !(if (dy < 0) claimedUp else claimedDown)) {
            if (dy < 0) Gesture.THREE_FINGER_SWIPE_UP else Gesture.THREE_FINGER_SWIPE_DOWN
        } else {
            null
        }

    // A pinch is two fingers. Three fingers swiping up or down spread or
    // close a little as the hand moves, and that ran Pinch out or in instead
    // of the three-finger swipe.
    fun pinchCounts(pointerCount: Int): Boolean = pointerCount == 2

    // Whether a swipe the pager scrolled under (ui/PageSwipeGuard) was the
    // page's, dx as above. With a page there to move to, it was: a swipe up
    // or down must not fire on the same lift, as the shade came down over a
    // page that had just turned (#82). With nowhere to go the page only
    // strained at its edge, and the swipe is still a swipe.
    fun pageOwnsSwipe(dx: Float, canScroll: (direction: Int) -> Boolean): Boolean =
        canScroll(if (dx < 0) 1 else -1)
}
