package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class IconSwipeNudgeTest {
    @Test
    fun swipeUpNudgesTheIconUp() {
        assertEquals(-21f, IconSwipeNudge.offsetPx(density = 2.625f, up = true), 0.001f)
    }

    @Test
    fun swipeDownNudgesTheIconDown() {
        assertEquals(21f, IconSwipeNudge.offsetPx(density = 2.625f, up = false), 0.001f)
    }

    @Test
    fun theNudgeIsEightDp() {
        assertEquals(8f, IconSwipeNudge.offsetPx(density = 1f, up = false), 0.001f)
    }

    @Test
    fun theSwipeActionRunsOnlyOnce() {
        var runs = 0
        val once = IconSwipeNudge.Once { runs++ }
        // The out leg's end, the nudge's end and a next swipe's cut.
        once.run()
        once.run()
        once.run()
        assertEquals(1, runs)
    }
}
