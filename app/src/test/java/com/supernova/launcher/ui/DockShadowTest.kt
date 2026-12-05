package com.supernova.launcher.ui

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.supernova.launcher.data.BackupPayload
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.PrefWrite
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The dock's shade has its own switch; one set before it existed keeps
// following the status bar's, as the one switch did.
class DockShadowTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a store from before the switch keeps both shades together`() {
        listOf(true, false).forEach { on ->
            val prefs = LauncherPreferences.decode(
                mutablePreferencesOf(booleanPreferencesKey("show_scrims") to on)
            )
            assertEquals(DockShadow.FOLLOW, prefs.dockShadow)
            assertEquals(on, DockShadow.shown(prefs))
        }
    }

    @Test
    fun `a backup without the key decodes and follows the status bar shade`() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"showScrims":true}}
        """.trimIndent()
        val prefs = json.decodeFromString<BackupPayload>(raw).prefs
        assertEquals(DockShadow.FOLLOW, prefs.dockShadow)
        assertTrue(DockShadow.shown(prefs))
    }

    @Test
    fun `an unknown stored name reads as following`() {
        val prefs = LauncherPreferences.decode(
            mutablePreferencesOf(
                booleanPreferencesKey("show_scrims") to true,
                stringPreferencesKey("dock_shadow") to "SOMETHING_NEWER"
            )
        )
        assertEquals(DockShadow.FOLLOW, prefs.dockShadow)
        assertTrue(DockShadow.shown(prefs))
    }

    @Test
    fun `the dock switch answers for itself`() {
        assertTrue(DockShadow.shown(LauncherPrefs(showScrims = false, dockShadow = DockShadow.ON)))
        assertFalse(DockShadow.shown(LauncherPrefs(showScrims = true, dockShadow = DockShadow.OFF)))
        assertEquals(DockShadow.ON, DockShadow.write(true).value)
        assertEquals(DockShadow.OFF, DockShadow.write(false).value)
    }

    @Test
    fun `turning the status bar shade off leaves the dock's on`() {
        val before = LauncherPrefs(showScrims = true)
        val after = apply(before, DockShadow.statusBarWrites(false, before))
        assertFalse(after.showScrims)
        assertTrue(DockShadow.shown(after))
    }

    @Test
    fun `turning the status bar shade on leaves the dock's off`() {
        val before = LauncherPrefs(showScrims = false)
        val after = apply(before, DockShadow.statusBarWrites(true, before))
        assertTrue(after.showScrims)
        assertFalse(DockShadow.shown(after))
    }

    @Test
    fun `the status bar switch keeps a dock answer already given`() {
        val before = LauncherPrefs(showScrims = false, dockShadow = DockShadow.ON)
        val after = apply(before, DockShadow.statusBarWrites(true, before))
        assertTrue(after.showScrims)
        assertEquals(DockShadow.ON, after.dockShadow)
    }

    private fun apply(prefs: LauncherPrefs, writes: List<PrefWrite<*>>): LauncherPrefs {
        val store = mutablePreferencesOf().also { LauncherPreferences.writeAll(it, prefs) }
        writes.forEach { it.into(store) }
        return LauncherPreferences.decode(store)
    }
}
