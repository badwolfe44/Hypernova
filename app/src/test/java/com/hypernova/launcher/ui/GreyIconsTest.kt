package com.hypernova.launcher.ui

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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Greyscale icons (#121): what is stored, what reads back, when icons are
// grey, when that is next looked at, and the Icons page's reset.
class GreyIconsTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Kept in the style settings, as LauncherPrefs has no room for another
    // field. Style settings, stores and backups written before it have none
    // of its keys, which reads as off: icons in colour, as before.
    @Test
    fun settingsAndBackupsWithoutTheKeysReadAsOff() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],""" +
            """"nightLocation":"1,2","followSystemAnimations":true,"loadAllPages":true}"""
        val config = StyleConfig.decode(older)
        assertFalse(config.greyIcons)
        assertTrue(config.loadAllPages)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(GreyIcons.Setting(), GreyIcons.setting(older))
        assertEquals(GreyIcons.Setting(), GreyIcons.setting(LauncherPrefs()))
        assertEquals(GreyIcons.Setting(), GreyIcons.setting("not json"))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"themeMode":"AUTO"}""")
        assertEquals(GreyIcons.Setting(), GreyIcons.setting(backup))

        val store = LauncherPreferences.decode(
            androidx.datastore.preferences.core.mutablePreferencesOf(Pref.styleConfig.key to older)
        )
        assertEquals(GreyIcons.Setting(), GreyIcons.setting(store))

        // Off reads as colour at every minute, and nothing to wait for.
        assertFalse((0 until 1440).any { GreyIcons.Setting().activeAt(it) })
        assertNull(GreyIcons.Setting().untilChangeMs(0, 0))
    }

    @Test
    fun theSettingIsKeptBesideTheStyleSettingsAndInABackup() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = GreyIcons.hoursInto(GreyIcons.timedInto(GreyIcons.into(older, true), true), 22 * 60, 6 * 60 + 30)
        assertEquals(GreyIcons.Setting(on = true, timed = true, start = 22 * 60, end = 6 * 60 + 30), GreyIcons.setting(stored))
        val config = StyleConfig.decode(stored)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), config.pinnedColors)

        val prefs = LauncherPrefs(styleConfig = stored)
        val back = json.decodeFromString(LauncherPrefs.serializer(), json.encodeToString(LauncherPrefs.serializer(), prefs))
        assertEquals(GreyIcons.setting(stored), GreyIcons.setting(back))

        // The switch alone is still written; turned off again, nothing is.
        val alone = GreyIcons.into("", true)
        assertTrue(GreyIcons.setting(alone).on)
        assertEquals("", GreyIcons.into(alone, false))
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(GreyIcons.into(GreyIcons.into(older, true), false)))
    }

    // Hours edited into a backup by hand stay inside the day.
    @Test
    fun hoursOutsideTheDayAreHeldInsideIt() {
        val setting = GreyIcons.setting("""{"greyIcons":true,"greyIconsTimed":true,"greyIconsStart":-5,"greyIconsEnd":5000}""")
        assertEquals(0, setting.start)
        assertEquals(1439, setting.end)
        assertEquals(1439, GreyIcons.setting(GreyIcons.hoursInto("", 9999, 0)).start)
    }

    @Test
    fun onWithoutHoursIsGreyAllDayAndNeverRechecked() {
        val setting = GreyIcons.Setting(on = true)
        assertTrue((0 until 1440).all { setting.activeAt(it) })
        assertNull(setting.untilChangeMs(12 * 60, 0))
        // Hours set but not asked for change nothing.
        assertTrue(GreyIcons.Setting(on = true, start = 60, end = 120).activeAt(12 * 60))
    }

    @Test
    fun setHoursAreGreyOnlyInsideThemAndWrapPastMidnight() {
        val night = GreyIcons.Setting(on = true, timed = true, start = 21 * 60, end = 7 * 60)
        assertTrue(night.activeAt(21 * 60))
        assertTrue(night.activeAt(23 * 60 + 59))
        assertTrue(night.activeAt(3 * 60))
        assertFalse(night.activeAt(7 * 60))
        assertFalse(night.activeAt(12 * 60))
        // Hours set while the switch is off grey nothing.
        assertFalse(night.copy(on = false).activeAt(23 * 60))
    }

    // The flip lands just past the boundary, whichever comes next.
    @Test
    fun theNextLookIsJustPastTheNextBoundary() {
        val night = GreyIcons.Setting(on = true, timed = true, start = 21 * 60, end = 7 * 60)
        assertEquals(30_000L + 2_000L, night.untilChangeMs(20 * 60 + 59, 30))
        assertEquals(10 * 60 * 60_000L + 2_000L, night.untilChangeMs(21 * 60, 0))
        assertEquals(60_000L + 2_000L, night.untilChangeMs(6 * 60 + 59, 0))
        assertNull(night.copy(on = false).untilChangeMs(20 * 60, 0))
    }

    // The setting draws nothing of a surface's, so turning it rebinds no
    // home page on that account; the icons are bound again on their own.
    @Test
    fun theSettingIsNotPartOfWhatIsDrawn() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val grey = GreyIcons.hoursInto(GreyIcons.timedInto(GreyIcons.into(styled, true), true), 60, 120)
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(grey))
        assertEquals("", StyleConfig.drawnKey(GreyIcons.into("", true)))
    }

    @Test
    fun noIconStaysNone() {
        assertNull(GreyIcons.of(null))
        assertNull(GreyIcons.of(null, paused = false))
        assertNull(GreyIcons.of(null, paused = true))
    }

    // The setting is on the Icons page: its reset turns it off and puts the
    // hours back, keeping the rest of the style settings, its Undo brings
    // it back, and the Style tab's reset leaves it.
    @Test
    fun theIconsPagesResetTurnsItOffAndItsUndoBringsItBack() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val styled = StyleConfig(pinnedColors = listOf("#112233"), nightLocation = "1,2")
            .with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val grey = defaults.copy(
            styleConfig = GreyIcons.hoursInto(GreyIcons.timedInto(GreyIcons.into(styled, true), true), 60, 120)
        )

        val icons = assertNotNull(PageDefaults.of(R.string.settings_section_icons))
        val afterReset = PageDefaults.applied(grey, icons, defaults)
        assertEquals(GreyIcons.Setting(), GreyIcons.setting(afterReset))
        assertEquals(StyleConfig.decode(styled), StyleConfig.decode(afterReset.styleConfig))
        assertEquals(grey, PageDefaults.applied(afterReset, icons, grey))
        assertTrue(PageDefaults.atDefaults(defaults, icons, defaults))
        assertFalse(PageDefaults.atDefaults(grey, icons, defaults))

        val style = assertNotNull(PageDefaults.of(R.string.style_tab))
        assertTrue(GreyIcons.setting(PageDefaults.applied(grey, style, defaults)).on)
    }
}
