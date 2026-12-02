package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaSettingsTest {

    // Each key is read to the Supernova setting it names.
    @Test
    fun readsTheKeysItKnows() {
        val settings = NovaSettings.read(
            mapOf(
                "drawer_smart_folders" to "false",
                "drawer_show_keyboard_by_default" to "true",
                "drawer_predictive_apps" to "false",
                "drawer_predictive_shortcuts" to "true",
                "drawer_folders_before_apps" to "true",
                "drawer_work_tab" to "false",
                "home_button_action_default_page_only" to "false"
            )
        )
        assertEquals(false, settings.smartFolders)
        assertEquals(true, settings.drawerKeyboard)
        assertEquals(false, settings.frequentApps)
        assertEquals(true, settings.frequentShortcuts)
        assertEquals(true, settings.foldersFirst)
        assertEquals(false, settings.workTab)
        assertEquals(false, settings.homeButtonMainPageOnly)
    }

    // A key that is absent, empty or anything but true or false says nothing.
    @Test
    fun anythingElseSaysNothing() {
        val settings = NovaSettings.read(
            mapOf("drawer_smart_folders" to "", "drawer_work_tab" to "maybe", "drawer_predictive_apps" to "1")
        )
        assertEquals(ForeignSettings(), settings)
        assertNull(NovaSettings.read(emptyMap()).foldersFirst)
    }

    // Case and spaces around the value do not matter.
    @Test
    fun valuesAreReadLeniently() {
        assertEquals(true, NovaSettings.read(mapOf("drawer_work_tab" to " TRUE ")).workTab)
    }

    // A backup that states none leaves every setting as Supernova has it.
    @Test
    fun noSettingsChangeNothing() {
        val base = LauncherPrefs(drawerWorkTab = false, drawerFoldersFirst = true, homeButtonOnMainPage = false)
        val prefs = LayoutConverter.convert(ForeignLayout(emptyList(), ForeignGrid()), base).prefs
        assertEquals(base.drawerWorkTab, prefs.drawerWorkTab)
        assertEquals(base.drawerFoldersFirst, prefs.drawerFoldersFirst)
        assertEquals(base.homeButtonOnMainPage, prefs.homeButtonOnMainPage)
        assertEquals(base.drawerAutoKeyboard, prefs.drawerAutoKeyboard)
    }

    // The ones it states are applied, the rest kept.
    @Test
    fun statedSettingsAreApplied() {
        val base = LauncherPrefs(drawerAutoKeyboard = true, drawerFrequentRow = true, drawerWorkTab = true)
        val layout = ForeignLayout(
            emptyList(), ForeignGrid(),
            settings = ForeignSettings(
                drawerKeyboard = false, frequentShortcuts = true, workTab = false, homeButtonMainPageOnly = false
            )
        )
        val prefs = LayoutConverter.convert(layout, base).prefs
        assertFalse(prefs.drawerAutoKeyboard)
        assertTrue(prefs.drawerFrequentShortcuts)
        assertFalse(prefs.drawerWorkTab)
        assertFalse(prefs.homeButtonOnMainPage)
        // Not stated, so kept.
        assertTrue(prefs.drawerFrequentRow)
    }

    // Smart Folders turned on by the backup still go off when it brings its own drawer groups.
    @Test
    fun smartFoldersFollowTheBackupUnlessItHasGroups() {
        val base = LauncherPrefs(smartFolders = true)
        val off = ForeignLayout(emptyList(), ForeignGrid(), settings = ForeignSettings(smartFolders = false))
        assertFalse(LayoutConverter.convert(off, base).prefs.smartFolders)
        val onWithGroups = ForeignLayout(
            emptyList(), ForeignGrid(), groups = emptyList(), settings = ForeignSettings(smartFolders = true)
        )
        assertFalse(LayoutConverter.convert(onWithGroups, base).prefs.smartFolders)
    }
}
