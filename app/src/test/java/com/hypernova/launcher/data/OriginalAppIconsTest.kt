package com.hypernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.R
import com.hypernova.launcher.ui.settings.PageDefaults
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Apps' original icons (#41): the app's own icon resource in place of the
// system's while the switch is on and it reads, the system's otherwise;
// kept in the style settings, and read as off from settings and backups
// written before it.
class OriginalAppIconsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun offKeepsTheSystemIconAndReadsNothing() {
        var asked = false
        val shown = OriginalAppIcons.pick(enabled = false, id = 7, system = "system") {
            asked = true
            "original"
        }
        assertEquals("system", shown)
        assertFalse(asked)
    }

    @Test
    fun onShowsTheAppsOwnIcon() {
        val shown = OriginalAppIcons.pick(enabled = true, id = 7, system = "system") { id -> "original $id" }
        assertEquals("original 7", shown)
    }

    @Test
    fun anyFailureKeepsTheSystemIcon() {
        // No icon resource: nothing is read.
        var asked = false
        assertEquals("system", OriginalAppIcons.pick(true, 0, "system") { asked = true; "original" })
        assertFalse(asked)
        // A load that gives nothing, or throws (a package gone, a missing
        // resource).
        assertEquals("system", OriginalAppIcons.pick(true, 7, "system") { null })
        assertEquals("system", OriginalAppIcons.pick<String>(true, 7, "system") { error("not found") })
    }

    @Test
    fun settingsWithoutTheKeyReadAsOff() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],"greyIcons":true}"""
        assertFalse(StyleConfig.decode(older).originalIcons)
        assertTrue(StyleConfig.decode(older).greyIcons)
        assertFalse(OriginalAppIcons.enabled(LauncherPrefs(styleConfig = older)))
        assertFalse(OriginalAppIcons.enabled(LauncherPrefs()))
        assertFalse(OriginalAppIcons.enabled(LauncherPrefs(styleConfig = "not json")))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"legacyIcons":true}""")
        assertFalse(OriginalAppIcons.enabled(backup))

        val store = LauncherPreferences.decode(mutablePreferencesOf(Pref.styleConfig.key to older))
        assertFalse(OriginalAppIcons.enabled(store))
    }

    @Test
    fun theSwitchIsKeptBesideTheStyleSettings() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = OriginalAppIcons.into(older, true)
        assertTrue(OriginalAppIcons.enabled(stored))
        assertEquals(0.5f, StyleConfig.decode(stored).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), StyleConfig.decode(stored).pinnedColors)
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(OriginalAppIcons.into(stored, false)))
        // Back off, nothing is written.
        assertEquals("", OriginalAppIcons.into(OriginalAppIcons.into("", true), false))
    }

    // The switch travels in a backup with the rest of the style settings.
    @Test
    fun theSwitchRoundTripsThroughABackup() {
        val prefs = LauncherPrefs(styleConfig = OriginalAppIcons.into("", true))
        val text = json.encodeToString(LauncherPrefs.serializer(), prefs)
        val back = json.decodeFromString(LauncherPrefs.serializer(), text)
        assertTrue(OriginalAppIcons.enabled(back))
    }

    // The icons redraw on their own as it changes (the icon generation), so
    // it rebinds no home page through the style settings.
    @Test
    fun theSwitchIsNotPartOfTheStyleBindKey() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(OriginalAppIcons.into(styled, true)))
        assertEquals("", StyleConfig.drawnKey(OriginalAppIcons.into("", true)))
    }

    // The Icons page's reset turns it off, keeps the other style settings,
    // and its Undo turns it back on.
    @Test
    fun theIconsPageResetTurnsItOff() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val changed = defaults.copy(
            styleConfig = OriginalAppIcons.into(
                StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode(), true
            )
        )
        val page = assertNotNull(PageDefaults.of(R.string.settings_section_icons))
        assertFalse(PageDefaults.atDefaults(changed, page, defaults))
        val afterReset = PageDefaults.applied(changed, page, defaults)
        assertFalse(OriginalAppIcons.enabled(afterReset))
        assertEquals(0.5f, StyleConfig.decode(afterReset.styleConfig).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(changed, PageDefaults.applied(afterReset, page, changed))
    }
}
