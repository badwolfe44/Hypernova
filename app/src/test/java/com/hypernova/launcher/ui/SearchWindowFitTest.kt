package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The floating search window wraps its list, capped above the keyboard.
class SearchWindowFitTest {

    // A 2400px-tall phone at density 3 with a 72px (24dp) status bar.
    private val screen = 2400
    private val bar = 72
    private val density = 3f

    @Test
    fun theTopMarginAlreadyClearsTheStatusBar() {
        assertEquals(0, SearchWindowFit.topPadding(bar, density))
        // A tall cutout reaching past the 48dp margin pads by the rest.
        assertEquals(30, SearchWindowFit.topPadding(174, density))
    }

    @Test
    fun withNoKeyboardTheListStopsAtTheBottomGap() {
        // 2400 - 144 top - 0 padding - 180 pill - 480 bottom gap.
        assertEquals(1596, SearchWindowFit.listCap(screen, bar, imePx = 0, density = density))
        // A keyboard lower than the gap changes nothing.
        assertEquals(1596, SearchWindowFit.listCap(screen, bar, imePx = 300, density = density))
    }

    @Test
    fun theKeyboardPushesTheCapUp() {
        // 2400 - 144 - 180 - (900 keyboard + 24 gap).
        assertEquals(1152, SearchWindowFit.listCap(screen, bar, imePx = 900, density = density))
    }

    @Test
    fun noRoomIsNoListNotANegativeOne() {
        assertEquals(0, SearchWindowFit.listCap(600, bar, imePx = 500, density = density))
    }

    // Develop's pinned results, recents, shortcuts and recent apps show in
    // both; only the full-screen sheet goes on to the folders and all apps.
    @Test
    fun onlyTheFullScreenSheetListsTheDrawer() {
        assertFalse(SearchWindowFit.listsDrawerApps(windowMode = true))
        assertTrue(SearchWindowFit.listsDrawerApps(windowMode = false))
    }
}
