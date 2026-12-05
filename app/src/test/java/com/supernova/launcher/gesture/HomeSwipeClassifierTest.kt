package com.supernova.launcher.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSwipeClassifierTest {

    private val min = 60f
    private val bias = 1.2f

    private fun classify(
        dx: Float,
        dy: Float,
        canScroll: (Int) -> Boolean = { true }
    ): Gesture? = HomeSwipeClassifier.classify(dx, dy, min, bias, canScroll)

    @Test
    fun aDragPastTheThresholdIsASwipeWhateverItsSpeed() {
        // The whole point of the change: distance alone decides, so a drag
        // that paused before the lift counts like a flick.
        assertEquals(Gesture.SWIPE_DOWN, classify(dx = 0f, dy = 200f))
        assertEquals(Gesture.SWIPE_UP, classify(dx = 0f, dy = -200f))
    }

    @Test
    fun travelShorterThanTheThresholdIsNoSwipe() {
        assertNull(classify(dx = 0f, dy = 59f))
        assertNull(classify(dx = 59f, dy = 0f, canScroll = { false }))
    }

    @Test
    fun exactlyTheThresholdCounts() {
        assertEquals(Gesture.SWIPE_DOWN, classify(dx = 0f, dy = min))
    }

    @Test
    fun aDiagonalGoesToWhicheverAxisClearsTheBias() {
        assertEquals(Gesture.SWIPE_DOWN, classify(dx = 100f, dy = 140f))
        assertEquals(Gesture.SWIPE_RIGHT, classify(dx = 140f, dy = 100f, canScroll = { false }))
        // Neither axis clears the other by the bias: no swipe. A diagonal
        // sitting exactly ON the boundary is left untested on purpose - the
        // comparison is float arithmetic there (100f * 1.2f is 120.000002),
        // so which side it falls is rounding, not intent.
        assertNull(classify(dx = 100f, dy = 100f, canScroll = { false }))
    }

    @Test
    fun horizontalSwipesWaitForThePagerToRunOutOfPages() {
        // Swiping left asks for the next page (+1), right for the previous.
        assertNull(classify(dx = -200f, dy = 0f, canScroll = { it == 1 }))
        assertEquals(Gesture.SWIPE_LEFT, classify(dx = -200f, dy = 0f, canScroll = { it != 1 }))
        assertNull(classify(dx = 200f, dy = 0f, canScroll = { it == -1 }))
        assertEquals(Gesture.SWIPE_RIGHT, classify(dx = 200f, dy = 0f, canScroll = { it != -1 }))
    }

    @Test
    fun verticalSwipesIgnoreThePager() {
        assertEquals(Gesture.SWIPE_UP, classify(dx = 0f, dy = -200f, canScroll = { true }))
    }

    @Test
    fun aSwipeThePagerTookIsThePagesWhenItCanMove() {
        // #82: the page turned and the shade came down from one swipe.
        assertTrue(HomeSwipeClassifier.pageOwnsSwipe(dx = 120f) { true })
        assertTrue(HomeSwipeClassifier.pageOwnsSwipe(dx = -120f) { true })
        // Finger left: the next page (+1); finger right: the previous one.
        assertTrue(HomeSwipeClassifier.pageOwnsSwipe(dx = -120f) { it == 1 })
        assertTrue(HomeSwipeClassifier.pageOwnsSwipe(dx = 120f) { it == -1 })
    }

    @Test
    fun aPageWithNowhereToGoLeavesTheSwipeAlone() {
        // One page, or the first page dragged towards a previous one: the
        // page only strained at its edge, so the swipe is still a swipe.
        assertFalse(HomeSwipeClassifier.pageOwnsSwipe(dx = 120f) { false })
        assertFalse(HomeSwipeClassifier.pageOwnsSwipe(dx = 120f) { it == 1 })
        assertFalse(HomeSwipeClassifier.pageOwnsSwipe(dx = -120f) { it == -1 })
    }

    @Test
    fun aStationaryLiftIsNoSwipe() {
        assertNull(classify(dx = 0f, dy = 0f, canScroll = { false }))
    }

    // Three fingers (#97): up or down past the swipe distance, measured on
    // the fingers' midpoint, and only when clearly more up or down than
    // sideways.
    @Test
    fun threeFingersUpOrDownAreTheirOwnSwipes() {
        assertEquals(Gesture.THREE_FINGER_SWIPE_UP, HomeSwipeClassifier.threeFingerSwipe(0f, -200f, min, bias))
        assertEquals(Gesture.THREE_FINGER_SWIPE_DOWN, HomeSwipeClassifier.threeFingerSwipe(10f, 200f, min, bias))
        assertEquals(Gesture.THREE_FINGER_SWIPE_DOWN, HomeSwipeClassifier.threeFingerSwipe(0f, min, min, bias))
    }

    @Test
    fun aShortOrSidewaysThreeFingerDragIsNothing() {
        assertNull(HomeSwipeClassifier.threeFingerSwipe(0f, 59f, min, bias))
        assertNull(HomeSwipeClassifier.threeFingerSwipe(0f, 0f, min, bias))
        assertNull(HomeSwipeClassifier.threeFingerSwipe(200f, 20f, min, bias))
        // A diagonal that doesn't clear the bias towards up or down.
        assertNull(HomeSwipeClassifier.threeFingerSwipe(100f, -110f, min, bias))
    }

    // An icon under one of the fingers that binds its own swipe that way
    // runs it; the three-finger binding doesn't run as well. The other
    // direction is untouched.
    @Test
    fun anIconsClaimedDirectionIsNoThreeFingerSwipe() {
        assertNull(HomeSwipeClassifier.threeFingerSwipe(0f, -200f, min, bias, claimedUp = true))
        assertNull(HomeSwipeClassifier.threeFingerSwipe(0f, 200f, min, bias, claimedDown = true))
        assertEquals(
            Gesture.THREE_FINGER_SWIPE_DOWN,
            HomeSwipeClassifier.threeFingerSwipe(0f, 200f, min, bias, claimedUp = true)
        )
        assertEquals(
            Gesture.THREE_FINGER_SWIPE_UP,
            HomeSwipeClassifier.threeFingerSwipe(0f, -200f, min, bias, claimedDown = true)
        )
    }

    // Only two fingers pinch: three spreading on a swipe are not Pinch out.
    @Test
    fun onlyTwoFingersPinch() {
        assertTrue(HomeSwipeClassifier.pinchCounts(2))
        assertFalse(HomeSwipeClassifier.pinchCounts(1))
        assertFalse(HomeSwipeClassifier.pinchCounts(3))
        assertFalse(HomeSwipeClassifier.pinchCounts(4))
    }
}
