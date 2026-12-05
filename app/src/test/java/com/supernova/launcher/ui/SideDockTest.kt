package com.supernova.launcher.ui

import android.view.Gravity
import android.view.Surface
import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.supernova.launcher.data.BackupPayload
import com.supernova.launcher.data.LauncherPreferences
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Test

class SideDockTest {

    // The dots stand in the pages' order along the column: the main page,
    // in the middle of the row, lights the middle dot; the page on its
    // right, standing above it in the column, the dot above.
    @Test
    fun theLitDotFollowsThePageUpTheColumn() {
        assertEquals(0, SideDock.litDotFromTop(0, 1))
        // Two pages: main on the left (bottom), page 1 above it.
        assertEquals(1, SideDock.litDotFromTop(0, 2))
        assertEquals(0, SideDock.litDotFromTop(1, 2))
        // Three: page 2 at the bottom, main in the middle, page 1 on top.
        assertEquals(listOf(1, 0, 2), (0 until 3).map { SideDock.litDotFromTop(it, 3) })
    }

    @Test
    fun theDotsAreCentredAlongTheColumn() {
        assertEquals(listOf(90f, 100f, 110f), SideDock.dotCentres(3, 200, 10f))
        assertEquals(listOf(95f, 105f), SideDock.dotCentres(2, 200, 10f))
        assertEquals(emptyList<Float>(), SideDock.dotCentres(0, 200, 10f))
    }

    // On the side facing the page, in its padding, never cut by the edge.
    @Test
    fun theDotsStandOnTheColumnsInnerSide() {
        assertEquals(92f, SideDock.dotsAcross(100, Gravity.LEFT, 16, 2.5f), 0.001f)
        assertEquals(8f, SideDock.dotsAcross(100, Gravity.RIGHT, 16, 2.5f), 0.001f)
        assertEquals(97.5f, SideDock.dotsAcross(100, Gravity.LEFT, 0, 2.5f), 0.001f)
        assertEquals(2.5f, SideDock.dotsAcross(100, Gravity.RIGHT, 0, 2.5f), 0.001f)
    }

    // With the default padding of 0 the dots sat against the middle icon: a
    // paged column gets room for them, and the dots stand in its middle,
    // clear of the slot. Padding already that wide, or one page, adds none.
    @Test
    fun aPagedColumnHasRoomForItsDots() {
        assertEquals(10, SideDock.dotsRoom(pages = 3, innerPadding = 0, room = 10))
        assertEquals(4, SideDock.dotsRoom(pages = 2, innerPadding = 6, room = 10))
        assertEquals(0, SideDock.dotsRoom(pages = 3, innerPadding = 16, room = 10))
        assertEquals(0, SideDock.dotsRoom(pages = 1, innerPadding = 0, room = 10))
        // The dot, 5 across, ends 2.5 short of the room's inner edge.
        assertEquals(95f, SideDock.dotsAcross(100, Gravity.LEFT, 10, 2.5f), 0.001f)
    }

    private fun edge(
        landscape: Boolean = true,
        wide: Boolean = false,
        dockEnabled: Boolean = true,
        wanted: Boolean = true,
        rotation: Int = Surface.ROTATION_90,
        choice: SideDockEdge = SideDockEdge.NAV_BAR,
        largePortrait: Boolean = false
    ) = SideDock.edge(landscape, wide, dockEnabled, wanted, rotation, choice, largePortrait)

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

    // Pinned to an edge, the column stays there whichever way the phone is
    // turned, and even at a landscape rotation the configuration has not
    // caught up with.
    @Test
    fun aChosenEdgeIgnoresTheTurn() {
        listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_270).forEach { rotation ->
            assertEquals(Gravity.LEFT, edge(rotation = rotation, choice = SideDockEdge.LEFT))
            assertEquals(Gravity.RIGHT, edge(rotation = rotation, choice = SideDockEdge.RIGHT))
        }
    }

    // A chosen edge is no switch of its own: with the side dock off, on a
    // tablet in landscape or with the dock off it is still the row.
    @Test
    fun aChosenEdgeStillNeedsTheSideDock() {
        SideDockEdge.entries.forEach { choice ->
            assertEquals(0, edge(wanted = false, choice = choice))
            assertEquals(0, edge(wide = true, choice = choice))
            assertEquals(0, edge(dockEnabled = false, choice = choice))
        }
    }

    // A large screen held upright takes the column only when asked to, and
    // a phone held upright never does.
    @Test
    fun aLargeScreenUprightTakesTheColumnOnlyWhenAsked() {
        val upright = Surface.ROTATION_0
        assertEquals(0, edge(landscape = false, wide = true, rotation = upright))
        assertEquals(Gravity.RIGHT, edge(landscape = false, wide = true, rotation = upright, largePortrait = true))
        assertEquals(
            Gravity.LEFT,
            edge(landscape = false, wide = true, rotation = upright, largePortrait = true, choice = SideDockEdge.LEFT)
        )
        // Its own opt-in: the landscape switch is not needed for it.
        assertEquals(
            Gravity.RIGHT,
            edge(landscape = false, wide = true, wanted = false, rotation = upright, largePortrait = true)
        )
        // A tablet whose natural way up is landscape is upright at a quarter
        // turn: following the bar still means the right.
        assertEquals(
            Gravity.RIGHT,
            edge(landscape = false, wide = true, rotation = Surface.ROTATION_270, largePortrait = true)
        )
        assertEquals(0, edge(landscape = false, wide = false, rotation = upright, largePortrait = true))
        assertEquals(0, edge(landscape = false, wide = true, dockEnabled = false, largePortrait = true))
        // Upright only: a tablet in landscape keeps its row.
        assertEquals(0, edge(landscape = true, wide = true, largePortrait = true))
    }

    @Test
    fun theNewOptionsKeepTodaysDock() {
        assertEquals(SideDockEdge.NAV_BAR, LauncherPrefs().dockSideEdge)
        assertFalse(LauncherPrefs().dockSideLargePortrait)
    }

    // A store or backup from before the two options still loads, as the
    // side dock it had: following the navigation bar, a row upright.
    @Test
    fun dataWithoutTheNewKeysStillDecodes() {
        val stored = LauncherPreferences.decode(
            mutablePreferencesOf(booleanPreferencesKey("dock_side_landscape") to true)
        )
        assertEquals(true, stored.dockSideLandscape)
        assertEquals(SideDockEdge.NAV_BAR, stored.dockSideEdge)
        assertFalse(stored.dockSideLargePortrait)

        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"dockSideLandscape":true}}
        """.trimIndent()
        val restored = Json { ignoreUnknownKeys = true }.decodeFromString<BackupPayload>(raw).prefs
        assertEquals(true, restored.dockSideLandscape)
        assertEquals(SideDockEdge.NAV_BAR, restored.dockSideEdge)
        assertFalse(restored.dockSideLargePortrait)
    }

    @Test
    fun anUnknownStoredEdgeFollowsTheBar() {
        val prefs = LauncherPreferences.decode(
            mutablePreferencesOf(stringPreferencesKey("dock_side_edge") to "TOP")
        )
        assertEquals(SideDockEdge.NAV_BAR, prefs.dockSideEdge)
        val left = LauncherPreferences.decode(
            mutablePreferencesOf(stringPreferencesKey("dock_side_edge") to "LEFT")
        )
        assertEquals(SideDockEdge.LEFT, left.dockSideEdge)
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

    // Search bar beside the side dock: only with the option on, a side dock
    // up, and the bar that would have lain across the bottom.
    @Test
    fun thePillStandsOnlyForABottomBarBesideASideDock() {
        val bottom = BottomChrome.BarSlot.BOTTOM
        assertEquals(true, SideDock.pillShown(true, Gravity.LEFT, bottom, widget = false))
        assertEquals(true, SideDock.pillShown(true, Gravity.RIGHT, bottom, widget = false))
        assertFalse(SideDock.pillShown(false, Gravity.LEFT, bottom, widget = false))
        assertFalse(SideDock.pillShown(true, 0, bottom, widget = false))
        assertFalse(SideDock.pillShown(true, Gravity.LEFT, BottomChrome.BarSlot.TOP, widget = false))
        assertFalse(SideDock.pillShown(true, Gravity.LEFT, null, widget = false))
        // A search widget in the bar's place keeps the bottom.
        assertFalse(SideDock.pillShown(true, Gravity.LEFT, bottom, widget = true))
    }

    // Its start, where reading begins, at the bottom in either direction.
    @Test
    fun thePillsStartIsAtTheBottom() {
        assertEquals(-90f, SideDock.pillRotation(rtl = false))
        assertEquals(90f, SideDock.pillRotation(rtl = true))
    }

    // Lying down 300 long and 48 thick, turned about its centre: to stand
    // 60 in from the edge its centre is 84 in, so it lies from -66.
    @Test
    fun thePillIsPlacedByItsTurnedCentre() {
        assertEquals(-66, SideDock.pillMargin(offset = 60, thickness = 48, length = 300))
        assertEquals(60, SideDock.pillMargin(offset = 60, thickness = 48, length = 48))
    }

    @Test
    fun thePillIsAsLongAsTheColumnUpToItsCap() {
        assertEquals(300, SideDock.pillLength(300, 360))
        assertEquals(360, SideDock.pillLength(1200, 360))
        assertEquals(1, SideDock.pillLength(-5, 360))
    }

    @Test
    fun thePillIsOffByDefault() {
        assertFalse(LauncherPrefs().dockSideSearchPill)
    }

    // A store or backup from before the option loads with the bar at the
    // bottom, as it was.
    @Test
    fun dataWithoutThePillKeyStillDecodes() {
        val stored = LauncherPreferences.decode(
            mutablePreferencesOf(booleanPreferencesKey("dock_side_landscape") to true)
        )
        assertFalse(stored.dockSideSearchPill)
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"dockSideLandscape":true,"dockSideEdge":"LEFT"}}
        """.trimIndent()
        val restored = Json { ignoreUnknownKeys = true }.decodeFromString<BackupPayload>(raw).prefs
        assertEquals(SideDockEdge.LEFT, restored.dockSideEdge)
        assertFalse(restored.dockSideSearchPill)
        val on = LauncherPreferences.decode(
            mutablePreferencesOf(booleanPreferencesKey("dock_side_search_pill") to true)
        )
        assertEquals(true, on.dockSideSearchPill)
    }
}
