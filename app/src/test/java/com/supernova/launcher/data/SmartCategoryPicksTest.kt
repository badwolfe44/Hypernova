package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// An app's own smart-folder category (its Edit sheet) over the automatic one.
class SmartCategoryPicksTest {

    private val maps = "0/com.google.android.apps.maps/com.google.Maps"
    private val game = "10/com.example.game/com.example.Main"

    @Test
    fun aPickIsSetReplacedAndClearedByAutomatic() {
        val one = SmartCategoryPicks.with(emptySet(), maps, SmartCategory.TRAVEL)
        assertEquals(SmartCategory.TRAVEL, SmartCategoryPicks.pickOf(one, maps))

        val two = SmartCategoryPicks.with(one + "$game|GAMES", maps, SmartCategory.PRODUCTIVITY)
        assertEquals(setOf("$maps|PRODUCTIVITY", "$game|GAMES"), two)

        val back = SmartCategoryPicks.with(two, maps, null)
        assertEquals(setOf("$game|GAMES"), back)
        assertNull(SmartCategoryPicks.pickOf(back, maps))
    }

    // A pick wins, and the automatic category isn't even asked for (a
    // binder call); an app with no pick keeps the automatic one.
    @Test
    fun aPickWinsOverTheAutomaticCategory() {
        val picks = SmartCategoryPicks.decode(setOf("$maps|TRAVEL"))
        assertEquals(SmartCategory.TRAVEL, SmartCategoryPicks.resolve(picks, maps) { error("asked") })
        assertEquals(SmartCategory.GAMES, SmartCategoryPicks.resolve(picks, game) { SmartCategory.GAMES })
        assertNull(SmartCategoryPicks.resolve(picks, game) { null })
    }

    // A category a later version added, or a broken entry, is skipped: the
    // app keeps its automatic category.
    @Test
    fun anEntryThisVersionCannotReadIsSkipped() {
        val picks = SmartCategoryPicks.decode(setOf("$maps|SPORTS", "no-separator", "|GAMES", "$game|GAMES"))
        assertEquals(mapOf(game to SmartCategory.GAMES), picks)
    }

    // Saved settings and backups from before the pick existed hold no such
    // key: every app is Automatic, as before.
    @Test
    fun dataWithoutTheKeyDecodesAsAutomatic() {
        assertEquals(emptySet<String>(), LauncherPreferences.decode(mutablePreferencesOf()).smartCategoryApps)
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val prefs = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"smartFolders":true}""")
        assertEquals(emptySet<String>(), prefs.smartCategoryApps)
        assertNull(SmartCategoryPicks.pickOf(prefs.smartCategoryApps, maps))
    }

    @Test
    fun picksSurviveTheStore() {
        val target = mutablePreferencesOf()
        val picks = setOf("$maps|TRAVEL")
        LauncherPreferences.writeAll(target, LauncherPrefs(smartCategoryApps = picks))
        assertEquals(picks, target[Pref.smartCategoryApps.key])
        assertEquals(picks, LauncherPreferences.decode(target).smartCategoryApps)
    }
}
