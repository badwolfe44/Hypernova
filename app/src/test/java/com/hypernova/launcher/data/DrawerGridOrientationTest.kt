package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerGridOrientationTest {

    private val portrait = LauncherPrefs(drawerColumns = 5, drawerRows = 6)

    @Test
    fun landscapeFollowsPortraitByDefault() {
        assertTrue(DrawerGridOrientation.followsPortrait(portrait))
        assertNull(DrawerGridOrientation.landscapeColumns(portrait))
        assertNull(DrawerGridOrientation.landscapeRows(portrait))
        assertEquals(5, DrawerGridOrientation.columns(portrait, landscape = true))
        assertEquals(6, DrawerGridOrientation.rows(portrait, landscape = true))
    }

    @Test
    fun landscapeTakesItsOwnCounts() {
        val prefs = portrait.copy(drawerColumnsLandscape = 8, drawerRowsLandscape = 3)
        assertFalse(DrawerGridOrientation.followsPortrait(prefs))
        assertEquals(8, DrawerGridOrientation.columns(prefs, landscape = true))
        assertEquals(3, DrawerGridOrientation.rows(prefs, landscape = true))
        // Portrait keeps the Drawer grid setting.
        assertEquals(5, DrawerGridOrientation.columns(prefs, landscape = false))
        assertEquals(6, DrawerGridOrientation.rows(prefs, landscape = false))
    }

    // Auto (0) is a landscape count of its own, not a follow.
    @Test
    fun landscapeAutoIsNotFollow() {
        val prefs = portrait.copy(drawerColumnsLandscape = 0, drawerRowsLandscape = 0)
        assertFalse(DrawerGridOrientation.followsPortrait(prefs))
        assertEquals(0, DrawerGridOrientation.landscapeColumns(prefs))
        assertEquals(0, DrawerGridOrientation.columns(prefs, landscape = true))
        assertEquals(0, DrawerGridOrientation.rows(prefs, landscape = true))
    }

    // Each count follows on its own: only columns set leaves rows to portrait.
    @Test
    fun oneCountSetLeavesTheOtherFollowing() {
        val prefs = portrait.copy(drawerColumnsLandscape = 9)
        assertFalse(DrawerGridOrientation.followsPortrait(prefs))
        assertEquals(9, DrawerGridOrientation.columns(prefs, landscape = true))
        assertEquals(6, DrawerGridOrientation.rows(prefs, landscape = true))
    }

    @Test
    fun storedValuesClampToFollowAndTheBigLimits() {
        assertEquals(DrawerGridOrientation.FOLLOW, Pref.drawerColumnsLandscape.clamped(-5))
        assertEquals(GridLimits.DRAWER_COLUMNS_BIG, Pref.drawerColumnsLandscape.clamped(99))
        assertEquals(DrawerGridOrientation.FOLLOW, Pref.drawerRowsLandscape.clamped(-2))
        assertEquals(GridLimits.DRAWER_ROWS_BIG, Pref.drawerRowsLandscape.clamped(99))
    }

    // A following landscape grid keeps the portrait cell: 5 portrait columns
    // over 1080px are 216px cells, eleven of them across 2400px.
    @Test
    fun followedColumnsKeepThePortraitCell() {
        assertEquals(11, DrawerGridOrientation.followedColumns(5, 1080, 2400, 12))
        // Capped at the most, but never below the portrait count.
        assertEquals(12, DrawerGridOrientation.followedColumns(8, 1080, 2400, 12))
        assertEquals(14, DrawerGridOrientation.followedColumns(14, 1080, 2400, 12))
        assertEquals(5, DrawerGridOrientation.followedColumns(5, 1080, 900, 12))
        // Auto stays Auto.
        assertEquals(0, DrawerGridOrientation.followedColumns(0, 1080, 2400, 12))
    }

    // The landscape picker reaches past the portrait one without Labs, as
    // far as the stored landscape value goes.
    @Test
    fun landscapePickerReachesTheStoredLimit() {
        assertTrue(DrawerGridOrientation.LANDSCAPE_COLUMNS > GridLimits.DRAWER_COLUMNS)
        assertEquals(DrawerGridOrientation.LANDSCAPE_COLUMNS, Pref.drawerColumnsLandscape.clamped(99))
    }
}
