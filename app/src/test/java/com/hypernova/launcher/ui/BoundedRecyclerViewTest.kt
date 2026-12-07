package com.hypernova.launcher.ui

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The height cap the folder grid and the floating search window measure with.
class BoundedRecyclerViewTest {

    private fun capped(mode: Int, size: Int, cap: Int) = BoundedRecyclerView.cappedHeight(mode, size, cap)

    @Test
    fun noCapLeavesTheSpecAlone() {
        assertNull(capped(View.MeasureSpec.AT_MOST, 900, BoundedRecyclerView.NO_CAP))
        assertNull(capped(View.MeasureSpec.UNSPECIFIED, 0, BoundedRecyclerView.NO_CAP))
    }

    @Test
    fun anExactHeightIsNeverCapped() {
        assertNull(capped(View.MeasureSpec.EXACTLY, 900, 300))
    }

    @Test
    fun theCapIsTheMostAListGrowsTo() {
        assertEquals(300, capped(View.MeasureSpec.AT_MOST, 900, 300))
        assertEquals(300, capped(View.MeasureSpec.UNSPECIFIED, 0, 300))
        // Less room than the cap: the room wins.
        assertEquals(200, capped(View.MeasureSpec.AT_MOST, 200, 300))
    }

    // A card with no room gets no list, where 0 used to mean "no cap".
    @Test
    fun zeroIsARealCap() {
        assertEquals(0, capped(View.MeasureSpec.AT_MOST, 900, 0))
    }
}
