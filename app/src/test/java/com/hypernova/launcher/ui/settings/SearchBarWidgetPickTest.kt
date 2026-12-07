package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.SearchBarPlacement
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Placement > Widget leads on to the search widget picker only while no
// widget stands in the bar's place.
class SearchBarWidgetPickTest {

    @Test
    fun widgetWithNoneBoundAsksForAPick() {
        assertTrue(SearchBarPrefs.widgetPickNeeded(SearchBarPlacement.WIDGET, LauncherPrefs()))
    }

    @Test
    fun widgetWithOneBoundKeepsIt() {
        val prefs = LauncherPrefs(searchBarWidgetId = 42, searchBarWidgetProvider = "a/.B")
        assertFalse(SearchBarPrefs.widgetPickNeeded(SearchBarPlacement.WIDGET, prefs))
    }

    @Test
    fun otherPlacementsNeverAsk() {
        for (placement in SearchBarPlacement.entries - SearchBarPlacement.WIDGET) {
            assertFalse(SearchBarPrefs.widgetPickNeeded(placement, LauncherPrefs()))
        }
    }
}
