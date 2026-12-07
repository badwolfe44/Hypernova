package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Restore only the layout or only the settings (#110): which settings each
// choice writes, the grid that holds the layout always going with it.
class RestorePartsTest {

    private val backup = LauncherPrefs(
        gridCols = 6, gridRows = 7, subgrid = true, dockCount = 4, dockPages = 2,
        iconScale = 1.25f, showLabels = false
    )
    private val current = LauncherPrefs(
        gridCols = 5, gridRows = 5, subgrid = false, dockCount = 5, dockPages = 1,
        iconScale = 0.9f, showLabels = true
    )

    @Test
    fun `both brings the backup's settings as they are`() {
        assertEquals(backup, RestoreParts.BOTH.prefs(backup, current))
        assertTrue(RestoreParts.BOTH.layout)
        assertTrue(RestoreParts.BOTH.settings)
    }

    @Test
    fun `layout only keeps the current settings with the backup's grid`() {
        val prefs = RestoreParts.LAYOUT.prefs(backup, current)
        assertEquals(6, prefs.gridCols)
        assertEquals(7, prefs.gridRows)
        assertTrue(prefs.subgrid)
        assertEquals(4, prefs.dockCount)
        assertEquals(2, prefs.dockPages)
        assertEquals(0.9f, prefs.iconScale)
        assertTrue(prefs.showLabels)
        assertTrue(RestoreParts.LAYOUT.layout)
        assertFalse(RestoreParts.LAYOUT.settings)
    }

    @Test
    fun `settings only keeps the current grid under the current layout`() {
        val prefs = RestoreParts.SETTINGS.prefs(backup, current)
        assertEquals(5, prefs.gridCols)
        assertEquals(5, prefs.gridRows)
        assertFalse(prefs.subgrid)
        assertEquals(5, prefs.dockCount)
        assertEquals(1, prefs.dockPages)
        assertEquals(1.25f, prefs.iconScale)
        assertFalse(prefs.showLabels)
        assertFalse(RestoreParts.SETTINGS.layout)
        assertTrue(RestoreParts.SETTINGS.settings)
    }

    @Test
    fun `only the grid differs from the side each choice keeps`() {
        // Settings only: the backup's settings, but for the current grid.
        assertEquals(backup, RestoreParts.withGrid(RestoreParts.SETTINGS.prefs(backup, current), backup))
        // Layout only: the current settings, but for the backup's grid.
        assertEquals(current, RestoreParts.withGrid(RestoreParts.LAYOUT.prefs(backup, current), current))
    }

    @Test
    fun `the grid keys are the settings withGrid carries`() {
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        fun encoded(prefs: LauncherPrefs) =
            json.encodeToJsonElement(LauncherPrefs.serializer(), prefs) as kotlinx.serialization.json.JsonObject
        val from = encoded(current)
        val to = encoded(RestoreParts.withGrid(current, backup))
        assertEquals(RestoreParts.GRID_KEYS, from.keys.filter { from[it] != to[it] }.toSet())
    }
}
