package com.supernova.launcher.ui

import android.view.Gravity
import android.view.Surface
import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SideDockTest {

    private fun edge(
        landscape: Boolean = true,
        wide: Boolean = false,
        dockEnabled: Boolean = true,
        wanted: Boolean = true,
        rotation: Int = Surface.ROTATION_90
    ) = SideDock.edge(landscape, wide, dockEnabled, wanted, rotation)

    // The column stands where the bottom of the phone is: on the right
    // turned anticlockwise, on the left turned clockwise.
    @Test
    fun theColumnFollowsThePhonesBottomEdge() {
        assertEquals(Gravity.RIGHT, edge(rotation = Surface.ROTATION_90))
        assertEquals(Gravity.LEFT, edge(rotation = Surface.ROTATION_270))
    }

    // Upright, on a tablet, with the dock off or the setting off: the row.
    @Test
    fun otherwiseTheDockStaysARow() {
        assertEquals(0, edge(landscape = false, rotation = Surface.ROTATION_0))
        assertEquals(0, edge(wide = true))
        assertEquals(0, edge(dockEnabled = false))
        assertEquals(0, edge(wanted = false))
        // A landscape window at a natural rotation is no phone on its side.
        assertEquals(0, edge(rotation = Surface.ROTATION_0))
    }

    @Test
    fun theSettingIsOffByDefault() {
        assertFalse(LauncherPrefs().dockSideLandscape)
    }

    // The first slot at the bottom of the column, the last at the top, on
    // each dock page.
    @Test
    fun theFirstSlotIsAtTheBottom() {
        assertEquals(listOf(4, 3, 2, 1, 0), SideDock.ranksTopDown(0, 5))
        assertEquals(listOf(9, 8, 7, 6, 5), SideDock.ranksTopDown(5, 5))
    }

    @Test
    fun eachSlotGetsAnEvenShareOfTheColumn() {
        assertEquals(190, SideDock.slotLength(950, 5))
        assertEquals(950, SideDock.slotLength(950, 0))
    }
}
