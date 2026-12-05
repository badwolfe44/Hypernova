package com.supernova.launcher.gesture

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

// Recognizes the home-screen gesture set (single/two/three-finger swipes,
// double tap, double-tap swipes, pinch, two-finger rotate) and reports which
// Gesture fired; binding to actions is the caller's job.
//
// Contract: this detector observes the dispatchTouchEvent stream and consumes
// nothing - drags, page swipes and icon taps keep working underneath - with
// one exception: a swipe up or down it runs as the finger moves, which
// takeSwipedMidStream() reports once, for the caller to take the rest of the
// stream.
class HomeGestureDetector(
    context: Context,
    private val onGesture: (Gesture) -> Boolean,
    // Whether the workspace pager can still scroll in a direction (+1 = to
    // the next page, -1 = to the previous). Horizontal edge swipes fire only
    // when it can't, so they never collide with a normal page swipe.
    private val canScroll: (direction: Int) -> Boolean = { true },
    // Whether a press at this screen point lands on an item of its own - an
    // icon, folder or widget - rather than on empty home screen.
    private val pressOnItem: (rawX: Float, rawY: Float) -> Boolean = { _, _ -> false },
    // Whether the pager scrolled under the current stream's finger: that
    // stream is a page swipe, not a swipe up or down as well.
    private val pageTookSwipe: () -> Boolean = { false }
) {

    // How far a finger travels before a press reads as a swipe.
    val minSwipeDistance = ViewConfiguration.get(context).scaledTouchSlop * SWIPE_SLOP_FACTOR

    private var twoFingerStartY = 0f
    private var twoFingerTracking = false
    private var pinchHandled = false

    // Three-finger swipe state (#97): where the three fingers' midpoint was
    // when the third landed. A fourth finger ends it, as a third ends the
    // two-finger swipe.
    private var threeFingerTracking = false
    private var threeFingerStartX = 0f
    private var threeFingerStartY = 0f

    // Single-finger swipe state. Tracking starts at a down THIS detector saw:
    // the activity's dispatch can hand us a lift whose down went elsewhere (a
    // modal item menu swallows the press; the drawer, search, edit-mode and
    // feed gates can open mid-gesture), and measuring that lift against a
    // stale press is how a swipe fires out of nowhere.
    private var swipeTracking = false
    private var swipeDownX = 0f
    private var swipeDownY = 0f
    // Set by an icon that binds its own swipe in that direction; it runs its
    // action on the same lift, and both firing would be two actions from one
    // gesture. Per-direction, so an icon bound only upward leaves the home
    // swipe-down alone. Cleared on every down.
    private var suppressUp = false
    private var suppressDown = false
    private var suppressSideways = false
    // True between the second tap of a double-tap and its lift, which the
    // double-tap path owns.
    private var doubleTapActive = false
    // Where the last two presses landed, for a double tap's two taps.
    private var previousPressOnItem = false
    private var pressOnItemNow = false

    // The stream is the second press of a double tap, which DOUBLE_TAP and
    // DOUBLE_TAP_SWIPE_* own.
    val inDoubleTap: Boolean get() = doubleTapActive

    // Two-finger rotate state: pointer-to-pointer angle and distance at the
    // moment the second finger lands.
    private var rotateStartAngle = 0f
    private var rotateStartDistance = 0f
    private var rotateHandled = false

    // Second-tap-of-a-double-tap state, driven by onDoubleTapEvent.
    private var doubleTapStartX = 0f
    private var doubleTapStartY = 0f
    private var doubleTapSwiped = false

    private val tapDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        // DOUBLE_TAP dispatch is deferred to the second tap's UP so the same
        // touch can instead become DOUBLE_TAP_SWIPE_UP/DOWN; the events of
        // that second tap arrive via onDoubleTapEvent.
        //
        // Only on empty home screen. Two quick taps in a widget's list, or a
        // tap that opened an app followed by one more as it opened, ran the
        // double-tap action - locking the screen, say - besides.
        override fun onDoubleTap(e: MotionEvent): Boolean {
            doubleTapSwiped = false
            doubleTapActive = !previousPressOnItem && !pressOnItemNow
            return false
        }

        override fun onDoubleTapEvent(e: MotionEvent): Boolean {
            if (!doubleTapActive) return false
            when (e.actionMasked) {
                // onDoubleTap is handed the first tap's press; a swipe is
                // measured from the second's.
                MotionEvent.ACTION_DOWN -> {
                    doubleTapStartX = e.x
                    doubleTapStartY = e.y
                }
                MotionEvent.ACTION_MOVE -> if (!doubleTapSwiped) {
                    val dy = e.y - doubleTapStartY
                    val dx = abs(e.x - doubleTapStartX)
                    if (abs(dy) >= minSwipeDistance && abs(dy) > dx * DIRECTION_BIAS) {
                        doubleTapSwiped = true
                        // A paged side dock's column claims the swipes along
                        // it (suppressSwipe): its lift turns the dock's page,
                        // and running this as well was two actions from one
                        // gesture. No double tap on the lift either.
                        if (!(if (dy < 0) suppressUp else suppressDown)) {
                            onGesture(
                                if (dy < 0) Gesture.DOUBLE_TAP_SWIPE_UP else Gesture.DOUBLE_TAP_SWIPE_DOWN
                            )
                        }
                    } else if (dx >= minSwipeDistance) {
                        // The second press became a sideways page swipe: no
                        // double-tap on the lift (B118).
                        doubleTapSwiped = true
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!doubleTapSwiped) onGesture(Gesture.DOUBLE_TAP)
                    doubleTapActive = false
                }
                MotionEvent.ACTION_CANCEL -> doubleTapActive = false
            }
            return false
        }

        // A press that stayed put long enough to be a long-press is not a
        // swipe, however far the finger travels afterwards. onFling used to
        // get this for free (GestureDetector suppresses the fling itself);
        // deciding at the lift means saying so by hand. The moving case - a
        // drag whose long-press timer fires mid-swipe - is cancelled at the
        // source instead, by the view that owns the press.
        override fun onLongPress(e: MotionEvent) {
            swipeTracking = false
            // A second press held into a long-press is not a double-tap.
            if (doubleTapActive) doubleTapSwiped = true
        }
    })

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            if (pinchHandled || rotateHandled) return false
            // Not consumed, so the span keeps measuring from the start of
            // this pointer set: a later two-finger pinch starts fresh.
            if (!HomeSwipeClassifier.pinchCounts(pointersDown)) return false
            val factor = detector.scaleFactor
            return when {
                factor < PINCH_IN_THRESHOLD -> {
                    pinchHandled = true
                    onGesture(Gesture.PINCH_IN)
                }
                factor > PINCH_OUT_THRESHOLD -> {
                    pinchHandled = true
                    onGesture(Gesture.PINCH_OUT)
                }
                else -> false
            }
        }
    }).apply {
        // The platform's "quick scale" reads a double tap held and dragged as
        // a one-finger zoom, which is exactly a double-tap swipe: swiping down
        // scaled up past the pinch-out threshold, so that binding ran too.
        // A pinch here is two fingers. The stylus-button drag is the same
        // kind of one-pointer zoom.
        isQuickScaleEnabled = false
        isStylusScaleEnabled = false
    }

    // Fingers down in the event the scale detector is handling.
    private var pointersDown = 0

    fun onTouchEvent(event: MotionEvent): Boolean {
        pointersDown = event.pointerCount
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeTracking = true
                swipeDownX = event.x
                swipeDownY = event.y
                suppressUp = false
                suppressDown = false
                suppressSideways = false
                // Belt and braces: the double-tap's own lift clears this, but
                // a stream that ends without one must not arm the next.
                doubleTapActive = false
                // The same for the two-finger state: a pinch that opened the
                // desktop previews ends in a lift this detector never sees
                // (the previews take the stream), and left pinchHandled set -
                // the next pinch, and two-finger swipe, did nothing.
                pinchHandled = false
                rotateHandled = false
                twoFingerTracking = false
                threeFingerTracking = false
                previousPressOnItem = pressOnItemNow
                pressOnItemNow = pressOnItem(event.rawX, event.rawY)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // A second finger: whatever this becomes, it is not a
                // single-finger swipe.
                swipeTracking = false
                // A third finger: not a two-finger swipe any more (B120).
                if (event.pointerCount > 2) twoFingerTracking = false
                // A third finger starts a three-finger swipe, unless the two
                // already down pinched or rotated; a fourth ends it.
                threeFingerTracking = event.pointerCount == 3 && !pinchHandled && !rotateHandled
                if (threeFingerTracking) {
                    threeFingerStartX = centroidX(event)
                    threeFingerStartY = centroidY(event)
                }
                if (event.pointerCount == 2) {
                    twoFingerStartY = midpointY(event)
                    twoFingerTracking = true
                    rotateStartAngle = pointerAngle(event)
                    rotateStartDistance = pointerDistance(event)
                    rotateHandled = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (fireVerticalSwipeOnMove(event)) swipedMidStream = true
                if (twoFingerTracking && event.pointerCount == 2 && !rotateHandled && !pinchHandled) {
                    val delta = normalizedDegrees(pointerAngle(event) - rotateStartAngle)
                    val distance = pointerDistance(event)
                    val ratio = if (rotateStartDistance > 0f) distance / rotateStartDistance else 1f
                    // A real rotation keeps the pinch distance roughly stable,
                    // so it can't collide with PINCH_IN/OUT.
                    if (abs(delta) > ROTATE_THRESHOLD_DEGREES &&
                        ratio in ROTATE_MIN_DISTANCE_RATIO..ROTATE_MAX_DISTANCE_RATIO
                    ) {
                        rotateHandled = true
                        // Screen Y grows downward, so a growing atan2 angle is
                        // a clockwise rotation on screen.
                        onGesture(
                            if (delta > 0) Gesture.TWO_FINGER_ROTATE_CW else Gesture.TWO_FINGER_ROTATE_CCW
                        )
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                // The scale detector has already ended the pinch on this very
                // lift, so isInProgress alone can't tell a pinch from a swipe:
                // pinchHandled does.
                // Decided on the first of the two fingers lifting, never on a
                // cancelled stream (B120).
                if (twoFingerTracking && event.actionMasked == MotionEvent.ACTION_POINTER_UP &&
                    event.pointerCount == 2 &&
                    !scaleDetector.isInProgress && !rotateHandled && !pinchHandled
                ) {
                    val dy = midpointY(event) - twoFingerStartY
                    twoFingerTracking = false
                    if (abs(dy) >= minSwipeDistance) {
                        val gesture = if (dy < 0) Gesture.TWO_FINGER_SWIPE_UP else Gesture.TWO_FINGER_SWIPE_DOWN
                        if (onGesture(gesture)) return true
                    }
                }
                // The same for three: decided on the first of the three
                // lifting, never on a cancel - a phone maker's three-finger
                // screenshot swipe the system takes over runs nothing here.
                if (threeFingerTracking && event.actionMasked == MotionEvent.ACTION_POINTER_UP &&
                    event.pointerCount == 3 && !rotateHandled && !pinchHandled
                ) {
                    threeFingerTracking = false
                    val gesture = HomeSwipeClassifier.threeFingerSwipe(
                        dx = centroidX(event) - threeFingerStartX,
                        dy = centroidY(event) - threeFingerStartY,
                        minDistance = minSwipeDistance.toFloat(),
                        bias = DIRECTION_BIAS,
                        // An icon under one of the fingers that binds its
                        // own swipe that way has run it (claimHomeSwipe).
                        claimedUp = suppressUp,
                        claimedDown = suppressDown
                    )
                    if (gesture != null && onGesture(gesture)) return true
                }
                // The single-finger swipe is decided here, on the distance the
                // finger covered rather than on how fast it was still moving.
                if (event.actionMasked == MotionEvent.ACTION_UP) fireSwipeIfAny(event)
                if (event.actionMasked != MotionEvent.ACTION_POINTER_UP) {
                    swipeTracking = false
                    twoFingerTracking = false
                    threeFingerTracking = false
                    pinchHandled = false
                    rotateHandled = false
                }
            }
        }

        // Single-finger gestures only; multitouch is handled above.
        return if (event.pointerCount == 1) tapDetector.onTouchEvent(event) else false
    }

    // An icon with its own swipe action in this direction claims the lift.
    // Called from the icon's touch listener as the press lands, which is after
    // this detector has seen the same down and cleared the flags.
    // A paged dock claims the sideways lift the same way, for its own pages;
    // a paged side dock's column claims up and down, the double tap's swipes
    // included (a press on an icon is never a double tap).
    fun suppressSwipe(up: Boolean, down: Boolean, sideways: Boolean = false) {
        if (up) suppressUp = true
        if (down) suppressDown = true
        if (sideways) suppressSideways = true
    }

    private var swipedMidStream = false

    // Off for a press in the system's gesture strip: the system takes that
    // swipe a moment later, and running it mid-move would beat it there.
    // Its lift still decides as before. Set by the caller before each down.
    var moveSwipesAllowed = true

    // True once after a swipe up or down ran mid-stream: the caller cancels
    // the views under it and keeps the rest of the stream from them.
    fun takeSwipedMidStream(): Boolean = swipedMidStream.also { swipedMidStream = false }

    // A swipe up or down runs as the finger crosses the swipe distance, not
    // on the lift: the shade then follows the finger's motion at once, and the
    // views under it are cancelled, so a widget or icon the swipe ended on
    // isn't tapped as well. True when it ran.
    private fun fireVerticalSwipeOnMove(event: MotionEvent): Boolean {
        val dx = event.x - swipeDownX
        val dy = event.y - swipeDownY
        val up = dy < 0
        val swiped = moveSwipesAllowed && swipeTracking && event.pointerCount == 1 && !doubleTapActive &&
            abs(dy) >= minSwipeDistance && abs(dy) > abs(dx) * DIRECTION_BIAS &&
            !(if (up) suppressUp else suppressDown) && !pageOwnsLift(dx)
        if (!swiped) return false
        swipeTracking = false
        return onGesture(if (up) Gesture.SWIPE_UP else Gesture.SWIPE_DOWN)
    }

    private fun fireSwipeIfAny(event: MotionEvent) {
        if (!swipeTracking || event.pointerCount != 1) return
        // The second tap of a double-tap lifts here too; that stream belongs
        // to DOUBLE_TAP / DOUBLE_TAP_SWIPE_*, which fire from the tap detector.
        if (doubleTapActive) return
        val dx = event.x - swipeDownX
        val gesture = HomeSwipeClassifier.classify(
            dx = dx,
            dy = event.y - swipeDownY,
            minDistance = minSwipeDistance.toFloat(),
            bias = DIRECTION_BIAS,
            canScroll = canScroll
        ) ?: return
        val claimed = when (gesture) {
            Gesture.SWIPE_UP -> suppressUp || pageOwnsLift(dx)
            Gesture.SWIPE_DOWN -> suppressDown || pageOwnsLift(dx)
            else -> suppressSideways
        }
        if (!claimed) onGesture(gesture)
    }

    // The pager scrolled under this finger and had a page to move to: the
    // lift is a page swipe, not a swipe up or down as well (#82).
    private fun pageOwnsLift(dx: Float): Boolean =
        pageTookSwipe() && HomeSwipeClassifier.pageOwnsSwipe(dx, canScroll)

    private fun midpointY(event: MotionEvent): Float =
        (event.getY(0) + event.getY(1)) / 2f

    // The midpoint of the first three fingers.
    private fun centroidX(event: MotionEvent): Float =
        (event.getX(0) + event.getX(1) + event.getX(2)) / 3f

    private fun centroidY(event: MotionEvent): Float =
        (event.getY(0) + event.getY(1) + event.getY(2)) / 3f

    private fun pointerAngle(event: MotionEvent): Float =
        Math.toDegrees(
            atan2(
                (event.getY(1) - event.getY(0)).toDouble(),
                (event.getX(1) - event.getX(0)).toDouble()
            )
        ).toFloat()

    private fun pointerDistance(event: MotionEvent): Float =
        hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0))

    // Wraps an angle delta into -180..180 so crossing the atan2 seam doesn't
    // read as a full-circle spin.
    private fun normalizedDegrees(delta: Float): Float {
        var d = delta
        while (d > 180f) d -= 360f
        while (d < -180f) d += 360f
        return d
    }

    companion object {
        private const val SWIPE_SLOP_FACTOR = 3
        private const val DIRECTION_BIAS = 1.2f
        private const val PINCH_IN_THRESHOLD = 0.82f
        private const val PINCH_OUT_THRESHOLD = 1.22f
        private const val ROTATE_THRESHOLD_DEGREES = 25f
        private const val ROTATE_MIN_DISTANCE_RATIO = 0.8f
        private const val ROTATE_MAX_DISTANCE_RATIO = 1.25f
    }
}
