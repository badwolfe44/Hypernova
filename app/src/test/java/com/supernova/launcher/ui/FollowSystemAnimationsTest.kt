package com.supernova.launcher.ui

import com.supernova.launcher.R
import com.supernova.launcher.data.DeviceProfile
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.settings.PageDefaults
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Follow the system's animation setting (#114): what is stored, what reads
// back, the scale the process runs at, and the Home page's reset.
class FollowSystemAnimationsTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Kept in the style settings, as LauncherPrefs has no room for another
    // field. Style settings, stores and backups written before it have no
    // such key, which reads as off: today's behaviour.
    @Test
    fun settingsAndBackupsWithoutTheKeyReadAsOff() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],"nightLocation":"1,2"}"""
        val config = StyleConfig.decode(older)
        assertFalse(config.followSystemAnimations)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertFalse(Animations.followsSystem(LauncherPrefs(styleConfig = older)))
        assertFalse(Animations.followsSystem(LauncherPrefs()))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"disableAnimations":false}""")
        assertFalse(Animations.followsSystem(backup))

        val store = LauncherPreferences.decode(
            androidx.datastore.preferences.core.mutablePreferencesOf(Pref.styleConfig.key to older)
        )
        assertFalse(Animations.followsSystem(store))
    }

    @Test
    fun theSwitchIsKeptBesideTheStyleSettingsAndInABackup() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = Animations.followSystemInto(older, true)
        val config = StyleConfig.decode(stored)
        assertTrue(config.followSystemAnimations)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), config.pinnedColors)
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(Animations.followSystemInto(stored, false)))

        // The switch alone is still written; turned off again, nothing is.
        val alone = Animations.followSystemInto("", true)
        assertTrue(Animations.followsSystem(LauncherPrefs(styleConfig = alone)))
        assertEquals("", Animations.followSystemInto(alone, false))

        val prefs = LauncherPrefs(styleConfig = stored)
        val back = json.decodeFromString(LauncherPrefs.serializer(), json.encodeToString(LauncherPrefs.serializer(), prefs))
        assertTrue(Animations.followsSystem(back))
    }

    // The switch draws nothing, so turning it rebinds no home page.
    @Test
    fun theSwitchIsNotPartOfWhatIsDrawn() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(Animations.followSystemInto(styled, true)))
        assertEquals("", StyleConfig.drawnKey(Animations.followSystemInto("", true)))
    }

    // Off (today): the launcher's animations run at 1 whatever the system
    // says, and at the system's scale once the launcher's own are off. On:
    // the system's scale always, Remove animations' 0 and a slowed 2 alike.
    @Test
    fun theProcessRunsAtTheSystemsScaleOnlyWhenItShould() {
        assertEquals(1f, processScale(launcherAnimations = true, followSystem = false, systemScale = 0f))
        assertEquals(1f, processScale(launcherAnimations = true, followSystem = false, systemScale = 2f))
        assertEquals(0f, processScale(launcherAnimations = false, followSystem = false, systemScale = 0f))
        assertEquals(0f, processScale(launcherAnimations = true, followSystem = true, systemScale = 0f))
        assertEquals(2f, processScale(launcherAnimations = true, followSystem = true, systemScale = 2f))
        assertEquals(0.5f, processScale(launcherAnimations = false, followSystem = true, systemScale = 0.5f))
    }

    // The switch is on the Home screen page: its reset turns it off, keeping
    // the rest of the style settings, its Undo brings it back, and the Style
    // tab's reset leaves it.
    @Test
    fun theHomePagesResetTurnsItOffAndItsUndoBringsItBack() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val styled = StyleConfig(pinnedColors = listOf("#112233"), nightLocation = "1,2")
            .with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val following = defaults.copy(styleConfig = Animations.followSystemInto(styled, true))

        val home = assertNotNull(PageDefaults.of(R.string.settings_section_home))
        val afterReset = PageDefaults.applied(following, home, defaults)
        assertFalse(Animations.followsSystem(afterReset))
        assertEquals(StyleConfig.decode(styled), StyleConfig.decode(afterReset.styleConfig))
        assertEquals(following, PageDefaults.applied(afterReset, home, following))
        assertTrue(PageDefaults.atDefaults(defaults, home, defaults))
        assertFalse(PageDefaults.atDefaults(following, home, defaults))

        val style = assertNotNull(PageDefaults.of(R.string.style_tab))
        assertTrue(Animations.followsSystem(PageDefaults.applied(following, style, defaults)))
    }
}
