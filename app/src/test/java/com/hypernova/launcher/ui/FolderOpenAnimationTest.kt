package com.hypernova.launcher.ui

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.R
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.ui.settings.EnumLabels
import com.hypernova.launcher.ui.settings.PageDefaults
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import kotlin.math.hypot
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The Folder open animation (#39): kept in the style settings, and read as
// DEFAULT (the card growing out of its icon, as folders always opened) from
// settings and backups written before it.
class FolderOpenAnimationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun settingsWithoutTheKeyReadAsDefault() {
        val older = """{"surfaces":{"FOLDER":{"alpha":0.5}},"pinnedColors":["#112233"],"pauseSeconds":9}"""
        assertEquals(FolderOpenAnimation.DEFAULT, StyleConfig.decode(older).folderOpenAnimation)
        assertEquals(9, StyleConfig.decode(older).pauseSeconds)
        assertEquals(FolderOpenAnimation.DEFAULT, FolderOpenAnimation.of(LauncherPrefs(styleConfig = older)))
        assertEquals(FolderOpenAnimation.DEFAULT, FolderOpenAnimation.of(LauncherPrefs()))
        assertEquals(FolderOpenAnimation.DEFAULT, FolderOpenAnimation.of(LauncherPrefs(styleConfig = "not json")))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"folderMode":"IMMERSIVE"}""")
        assertEquals(FolderOpenAnimation.DEFAULT, FolderOpenAnimation.of(backup))

        val store = LauncherPreferences.decode(mutablePreferencesOf(Pref.styleConfig.key to older))
        assertEquals(FolderOpenAnimation.DEFAULT, FolderOpenAnimation.of(store))
    }

    // A name a later version might add reads as DEFAULT, and the rest of
    // the style settings still load.
    @Test
    fun anUnknownNameReadsAsDefaultAndKeepsTheRest() {
        val later = """{"surfaces":{"DOCK":{"alpha":0.5}},"folderOpenAnimation":"SPIRAL"}"""
        assertEquals(FolderOpenAnimation.DEFAULT, FolderOpenAnimation.of(later))
        assertEquals(0.5f, StyleConfig.decode(later).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(FolderOpenAnimation.CIRCLE, FolderOpenAnimation.of("""{"folderOpenAnimation":"circle"}"""))
    }

    @Test
    fun theChoiceIsKeptBesideTheStyleSettings() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        for (choice in FolderOpenAnimation.entries) {
            val stored = FolderOpenAnimation.into(older, choice)
            assertEquals(choice, FolderOpenAnimation.of(stored))
            assertEquals(0.5f, StyleConfig.decode(stored).styleFor(SurfaceId.DOCK).alpha)
            assertEquals(listOf("#112233"), StyleConfig.decode(stored).pinnedColors)
        }
        val stored = FolderOpenAnimation.into(older, FolderOpenAnimation.NONE)
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(FolderOpenAnimation.into(stored, FolderOpenAnimation.DEFAULT)))
        // Back at the default, nothing is written.
        assertEquals("", FolderOpenAnimation.into(FolderOpenAnimation.into("", FolderOpenAnimation.FADE), FolderOpenAnimation.DEFAULT))
    }

    // The choice travels in a backup with the rest of the style settings.
    @Test
    fun theChoiceRoundTripsThroughABackup() {
        val prefs = LauncherPrefs(styleConfig = FolderOpenAnimation.into("", FolderOpenAnimation.ZOOM))
        val text = json.encodeToString(LauncherPrefs.serializer(), prefs)
        val back = json.decodeFromString(LauncherPrefs.serializer(), text)
        assertEquals(FolderOpenAnimation.ZOOM, FolderOpenAnimation.of(back))
    }

    // The choice draws nothing on a home page, so changing it rebinds none.
    @Test
    fun theChoiceIsNotPartOfWhatIsDrawn() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        assertEquals(
            StyleConfig.drawnKey(styled),
            StyleConfig.drawnKey(FolderOpenAnimation.into(styled, FolderOpenAnimation.CIRCLE))
        )
        assertEquals("", StyleConfig.drawnKey(FolderOpenAnimation.into("", FolderOpenAnimation.NONE)))
    }

    // The Folders page's reset puts the choice back, keeps the other style
    // settings, and its Undo brings the choice back.
    @Test
    fun theFoldersPageResetPutsTheChoiceBack() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val changed = defaults.copy(
            styleConfig = FolderOpenAnimation.into(
                StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode(), FolderOpenAnimation.CIRCLE
            )
        )
        val page = assertNotNull(PageDefaults.of(R.string.settings_section_folders))
        assertTrue(!PageDefaults.atDefaults(changed, page, defaults))
        val afterReset = PageDefaults.applied(changed, page, defaults)
        assertEquals(FolderOpenAnimation.DEFAULT, FolderOpenAnimation.of(afterReset))
        assertEquals(0.5f, StyleConfig.decode(afterReset.styleConfig).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(changed, PageDefaults.applied(afterReset, page, changed))
    }

    // The circle reaches the card's farthest corner, from inside it or
    // from an icon beside it.
    @Test
    fun theRevealCoversTheWholeCard() {
        assertEquals(hypot(50f, 100f), FolderOpenAnimation.revealRadius(50f, 100f, 100, 200), 0.001f)
        assertEquals(hypot(100f, 200f), FolderOpenAnimation.revealRadius(0f, 0f, 100, 200), 0.001f)
        assertEquals(hypot(100f, 200f), FolderOpenAnimation.revealRadius(100f, 200f, 100, 200), 0.001f)
        // An icon 30px left of and 40px under the card.
        assertEquals(hypot(130f, 240f), FolderOpenAnimation.revealRadius(-30f, 240f, 100, 200), 0.001f)
    }

    @Test
    fun aCloseMidOpenStartsFromHowFarTheOpenGot() {
        assertEquals(0f, FolderOpenAnimation.progress(0L, 240L), 0.001f)
        assertEquals(0.5f, FolderOpenAnimation.progress(120L, 240L), 0.001f)
        assertEquals(1f, FolderOpenAnimation.progress(500L, 240L), 0.001f)
        assertEquals(0f, FolderOpenAnimation.progress(-5L, 240L), 0.001f)
        // A zero-length open has already finished.
        assertEquals(1f, FolderOpenAnimation.progress(0L, 0L), 0.001f)
    }

    @Test
    fun everyChoiceHasItsOwnName() {
        val names = FolderOpenAnimation.entries.map { EnumLabels.of(it) }
        assertEquals(names.size, names.toSet().size)
        assertEquals(R.string.folder_open_animation_default, EnumLabels.of(FolderOpenAnimation.DEFAULT))
    }
}
