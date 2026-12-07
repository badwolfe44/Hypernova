package com.hypernova.launcher.ui

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.R
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.ui.settings.PageDefaults
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The popup menu's Notification lines (#32): kept in the style settings,
// clamped to 1-5, and read as 2 (the menu's old fixed count) from settings
// and backups written before it.
class PopupNotificationLinesTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun settingsWithoutTheKeyReadAsTwoLines() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],"pauseSeconds":9}"""
        assertEquals(2, StyleConfig.decode(older).popupNotificationLines)
        assertEquals(9, StyleConfig.decode(older).pauseSeconds)
        assertEquals(2, PopupNotificationLines.lines(LauncherPrefs(styleConfig = older)))
        assertEquals(2, PopupNotificationLines.lines(LauncherPrefs()))
        assertEquals(2, PopupNotificationLines.lines(LauncherPrefs(styleConfig = "not json")))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"popupNotifications":true}""")
        assertEquals(2, PopupNotificationLines.lines(backup))

        val store = LauncherPreferences.decode(mutablePreferencesOf(Pref.styleConfig.key to older))
        assertEquals(2, PopupNotificationLines.lines(store))
    }

    @Test
    fun theCountIsKeptBesideTheStyleSettingsAndClamped() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = PopupNotificationLines.into(older, 4)
        assertEquals(4, PopupNotificationLines.lines(stored))
        assertEquals(0.5f, StyleConfig.decode(stored).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), StyleConfig.decode(stored).pinnedColors)
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(PopupNotificationLines.into(stored, 2)))

        // Back at the default, nothing is written.
        assertEquals("", PopupNotificationLines.into(PopupNotificationLines.into("", 5), 2))
        assertEquals(PopupNotificationLines.MAX, PopupNotificationLines.lines(PopupNotificationLines.into("", 99)))
        assertEquals(PopupNotificationLines.MIN, PopupNotificationLines.lines(PopupNotificationLines.into("", 0)))
        // A hand-edited value outside the range reads clamped.
        assertEquals(PopupNotificationLines.MIN, PopupNotificationLines.lines("""{"popupNotificationLines":-3}"""))
        assertEquals(PopupNotificationLines.MAX, PopupNotificationLines.lines("""{"popupNotificationLines":40}"""))
    }

    // The count travels in a backup with the rest of the style settings.
    @Test
    fun theCountRoundTripsThroughABackup() {
        val prefs = LauncherPrefs(styleConfig = PopupNotificationLines.into("", 3))
        val text = json.encodeToString(LauncherPrefs.serializer(), prefs)
        val back = json.decodeFromString(LauncherPrefs.serializer(), text)
        assertEquals(3, PopupNotificationLines.lines(back))
    }

    // The count draws nothing on a home page, so changing it rebinds none.
    @Test
    fun theCountIsNotPartOfWhatIsDrawn() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(PopupNotificationLines.into(styled, 5)))
        assertEquals("", StyleConfig.drawnKey(PopupNotificationLines.into("", 1)))
    }

    // The Icons page's reset puts the count back, keeps the other style
    // settings, and its Undo brings the count back.
    @Test
    fun theIconsPageResetPutsTheCountBack() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val changed = defaults.copy(
            styleConfig = PopupNotificationLines.into(
                StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode(), 5
            )
        )
        val page = assertNotNull(PageDefaults.of(R.string.settings_section_icons))
        assertTrue(!PageDefaults.atDefaults(changed, page, defaults))
        val afterReset = PageDefaults.applied(changed, page, defaults)
        assertEquals(2, PopupNotificationLines.lines(afterReset))
        assertEquals(0.5f, StyleConfig.decode(afterReset.styleConfig).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(changed, PageDefaults.applied(afterReset, page, changed))
    }
}
