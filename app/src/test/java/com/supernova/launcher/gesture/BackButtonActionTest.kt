package com.supernova.launcher.gesture

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.supernova.launcher.data.BackupPayload
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Back on an idle home screen (#59): None unless bound, and never while
// something is still open for Back to close.
class BackButtonActionTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a store from before the setting reads as None`() {
        val prefs = LauncherPreferences.decode(
            mutablePreferencesOf(stringPreferencesKey("home_button_action") to "OPEN_SEARCH")
        )
        assertEquals("NONE", prefs.backButtonAction)
        assertEquals(GestureAction.NONE, BackButtonAction.effective(prefs.backButtonAction).action)
        assertEquals(GestureAction.NONE, BackButtonAction.effective(LauncherPrefs().backButtonAction).action)
    }

    @Test
    fun `a backup without the key decodes and reads as None`() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"homeButtonAction":"OPEN_SEARCH"}}
        """.trimIndent()
        val prefs = json.decodeFromString<BackupPayload>(raw).prefs
        assertEquals("OPEN_SEARCH", prefs.homeButtonAction)
        assertEquals("NONE", prefs.backButtonAction)
    }

    @Test
    fun `the action is stored under its own key`() {
        assertEquals("back_button_action", Pref.backButtonAction.key.name)
        val prefs = LauncherPreferences.decode(
            mutablePreferencesOf(stringPreferencesKey("back_button_action") to "OPEN_DRAWER")
        )
        assertEquals(GestureAction.OPEN_DRAWER, BackButtonAction.effective(prefs.backButtonAction).action)
    }

    @Test
    fun `a press runs the bound action only with nothing open`() {
        assertEquals(
            GestureBinding(GestureAction.OPEN_DRAWER),
            BackButtonAction.forPress("OPEN_DRAWER", somethingOpen = false)
        )
        assertNull(BackButtonAction.forPress("OPEN_DRAWER", somethingOpen = true))
    }

    @Test
    fun `None, an empty value or an unknown name runs nothing`() {
        assertNull(BackButtonAction.forPress("NONE", somethingOpen = false))
        assertNull(BackButtonAction.forPress("", somethingOpen = false))
        assertNull(BackButtonAction.forPress("NOT_AN_ACTION", somethingOpen = false))
    }

    @Test
    fun `an app binding keeps its target`() {
        val app = GestureBinding(GestureAction.LAUNCH_APP, payload = "com.example/.Main@0", label = "Example")
        val stored = GestureDefaults.encodeBinding(app)
        assertEquals(app, BackButtonAction.forPress(stored, somethingOpen = false))
        // An app binding that lost its target degrades to nothing.
        assertNull(BackButtonAction.forPress("LAUNCH_APP", somethingOpen = false))
    }
}
