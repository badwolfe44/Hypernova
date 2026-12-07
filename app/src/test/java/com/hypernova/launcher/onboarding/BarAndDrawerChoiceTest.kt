package com.hypernova.launcher.onboarding

import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.ui.DesktopSearchBarConfig
import com.hypernova.launcher.ui.DrawerSearchBarConfig
import com.hypernova.launcher.ui.DrawerStyle
import com.hypernova.launcher.ui.SearchBarConfig
import com.hypernova.launcher.ui.SearchBarPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BarAndDrawerChoiceTest {

    private fun placed(prefs: LauncherPrefs, placement: SearchBarPlacement): LauncherPrefs {
        val write = OnboardingChoices.barPlacementWrites(prefs, placement).single()
        assertEquals(Pref.searchBarConfig, write.spec)
        return prefs.copy(searchBarConfig = write.value as String)
    }

    // Widget needs a widget picked on the home screen, so the step leaves it
    // to Settings; every other placement has a tile.
    @Test
    fun everyPlacementButWidgetHasATile() {
        assertFalse(SearchBarPlacement.WIDGET in OnboardingChoices.BAR_PLACEMENTS)
        assertEquals(SearchBarPlacement.entries.size - 1, OnboardingChoices.BAR_PLACEMENTS.size)
    }

    // A placement moves the home bar and nothing else: its look, the
    // drawer's field and the feed bar stay.
    @Test
    fun aPlacementKeepsTheRestOfTheBars() {
        val bars = SearchBarConfig(
            desktop = DesktopSearchBarConfig.FRESH.copy(glass = "FROSTED", radius = 10),
            drawer = DrawerSearchBarConfig(placement = "BOTTOM", glass = "CLEAR")
        )
        val prefs = LauncherPrefs(searchBarConfig = bars.encode())
        val after = SearchBarConfig.decode(placed(prefs, SearchBarPlacement.TOP).searchBarConfig)
        assertEquals(bars.copy(desktop = bars.desktop.copy(placement = SearchBarPlacement.TOP.name)), after)
    }

    // The chosen tile is what the settings already say, so a skipped step or
    // a re-run changes nothing: a fresh install's bar sits under the dock.
    @Test
    fun theChosenPlacementFollowsTheSettings() {
        val fresh = LauncherPrefs(searchBarConfig = SearchBarConfig(desktop = DesktopSearchBarConfig.FRESH).encode())
        assertEquals(SearchBarPlacement.DOCK_BELOW, OnboardingChoices.barPlacementOf(fresh))
        for (placement in OnboardingChoices.BAR_PLACEMENTS) {
            assertEquals(placement, OnboardingChoices.barPlacementOf(placed(fresh, placement)))
        }
    }

    // A bar config saved before any of this (or none at all) still reads.
    @Test
    fun anOldOrEmptyConfigStillReads() {
        assertEquals(SearchBarPlacement.NONE, OnboardingChoices.barPlacementOf(LauncherPrefs(searchBarConfig = "")))
        val old = """{"desktop":{"placement":"DOCK_ABOVE"}}"""
        assertEquals(SearchBarPlacement.DOCK_ABOVE, OnboardingChoices.barPlacementOf(LauncherPrefs(searchBarConfig = old)))
    }

    // Each drawer tile writes its style to the existing setting; the default
    // is the vertical grid it always was.
    @Test
    fun eachDrawerStyleWritesTheSetting() {
        for (style in DrawerStyle.entries) {
            val write = OnboardingChoices.drawerStyleWrites(style).single()
            assertEquals(Pref.drawerStyle, write.spec)
            assertEquals(style, write.value)
        }
        assertEquals(DrawerStyle.VERTICAL_GRID, LauncherPrefs().drawerStyle)
    }
}
