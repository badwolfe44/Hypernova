package com.hypernova.launcher.ui

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.data.DrawerGroup
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerTopRowsTest {

    private val games = DrawerGroup("Games", emptySet(), id = "g1")
    private val work = DrawerGroup("Work", emptySet(), id = "w1")

    @Test
    fun `the All tab always shows the top rows`() {
        assertTrue(DrawerTopRows.shownOn(null, standIn = null, enabled = false))
        assertTrue(DrawerTopRows.shownOn(null, standIn = games, enabled = true))
    }

    @Test
    fun `with the option off a hidden All takes the rows with it`() {
        val standIn = DrawerTopRows.standIn(allHidden = true, defaultTab = games)
        assertFalse(DrawerTopRows.shownOn(games, standIn, enabled = false))
    }

    @Test
    fun `with the option on the default tab shows them and no other tab does`() {
        val standIn = DrawerTopRows.standIn(allHidden = true, defaultTab = games)
        assertTrue(DrawerTopRows.shownOn(games, standIn, enabled = true))
        // The tab rebuilt from the store: the same group by its id.
        assertTrue(DrawerTopRows.shownOn(games.copy(name = "Play"), standIn, enabled = true))
        assertFalse(DrawerTopRows.shownOn(work, standIn, enabled = true))
    }

    @Test
    fun `with All showing no other tab stands in for it`() {
        val standIn = DrawerTopRows.standIn(allHidden = false, defaultTab = games)
        assertNull(standIn)
        assertFalse(DrawerTopRows.shownOn(games, standIn, enabled = true))
    }

    @Test
    fun `the option is off by default and old data without it still loads`() {
        assertFalse(LauncherPrefs().drawerTopRowsOnDefaultTab)
        // A store written before the setting existed.
        val stored = mutablePreferencesOf(Pref.drawerHideAllTab.key to true)
        val read = LauncherPreferences.decode(stored)
        assertTrue(read.drawerHideAllTab)
        assertFalse(read.drawerTopRowsOnDefaultTab)
        // A backup from before it.
        val json = Json { ignoreUnknownKeys = true }
        val restored = json.decodeFromString(LauncherPrefs.serializer(), """{"drawerHideAllTab":true}""")
        assertTrue(restored.drawerHideAllTab)
        assertFalse(restored.drawerTopRowsOnDefaultTab)
        assertEquals(LauncherPrefs(drawerHideAllTab = true), restored)
    }
}
