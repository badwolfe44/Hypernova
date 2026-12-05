package com.supernova.launcher.ui.theme

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.supernova.launcher.data.BackupPayload
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.FeedTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Pure black: off unless switched on, and only while the theme is dark.
class PureBlackTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a store from before the switch reads as off`() {
        val prefs = LauncherPreferences.decode(
            mutablePreferencesOf(stringPreferencesKey("theme_mode") to "DARK")
        )
        assertFalse(prefs.pureBlack)
        assertFalse(LauncherPrefs().pureBlack)
    }

    @Test
    fun `a backup without the key decodes and reads as off`() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"themeMode":"DARK"}}
        """.trimIndent()
        val prefs = json.decodeFromString<BackupPayload>(raw).prefs
        assertEquals(ThemeMode.DARK, prefs.themeMode)
        assertFalse(prefs.pureBlack)
    }

    @Test
    fun `the switch is stored under its own key`() {
        assertEquals("pure_black", Pref.pureBlack.key.name)
        val prefs = LauncherPreferences.decode(
            mutablePreferencesOf(booleanPreferencesKey("pure_black") to true)
        )
        assertTrue(prefs.pureBlack)
    }

    @Test
    fun `it applies only when on and dark`() {
        assertTrue(PureBlack.applies(enabled = true, night = true))
        assertFalse(PureBlack.applies(enabled = true, night = false))
        assertFalse(PureBlack.applies(enabled = false, night = true))
        assertFalse(PureBlack.applies(enabled = false, night = false))
    }

    @Test
    fun `a theme shade turns black only while it applies`() {
        val grey = 0xFF1A2230.toInt()
        assertEquals(grey, PureBlack.shade(grey, active = false))
        assertEquals(PureBlack.BLACK, PureBlack.shade(grey, active = true))
    }

    @Test
    fun `a shade's own alpha is kept`() {
        val translucent = 0x801E2735.toInt()
        assertEquals(0x80000000.toInt(), PureBlack.shade(translucent, active = true))
    }

    @Test
    fun `the switch is offered wherever something can be dark`() {
        assertTrue(PureBlack.reachable(LauncherPrefs(themeMode = ThemeMode.DARK)))
        assertTrue(PureBlack.reachable(LauncherPrefs(themeMode = ThemeMode.SYSTEM)))
        assertFalse(PureBlack.reachable(LauncherPrefs(themeMode = ThemeMode.LIGHT)))
        // A Light launcher with the feed held Dark: the feed's cards and bar
        // still turn black, so the switch must stay in reach.
        assertTrue(
            PureBlack.reachable(LauncherPrefs(themeMode = ThemeMode.LIGHT, feedTheme = FeedTheme.DARK))
        )
        assertFalse(
            PureBlack.reachable(
                LauncherPrefs(themeMode = ThemeMode.LIGHT, feedTheme = FeedTheme.DARK, feedEnabled = false)
            )
        )
        assertFalse(
            PureBlack.reachable(LauncherPrefs(themeMode = ThemeMode.LIGHT, feedTheme = FeedTheme.FOLLOW))
        )
    }
}
