package com.supernova.launcher.ui

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import com.supernova.launcher.R
import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.BackupPayload
import com.supernova.launcher.data.DailyLaunches
import com.supernova.launcher.data.DeviceProfile
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.LocalData
import com.supernova.launcher.data.Pref
import com.supernova.launcher.data.UsageData
import com.supernova.launcher.data.UsageKeys
import com.supernova.launcher.ui.settings.PageDefaults
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Pause before opening (#123): the apps picked, kept on their overrides; the
// pause length, kept in the style settings; the countdown; today's opens;
// and data written before any of it.
class LaunchPauseTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Overrides saved, and backups written, before the pause existed decode
    // with it off: no app pauses.
    @Test
    fun olderOverridesAndBackupsDecodeWithNoPause() {
        val model = json.decodeFromString<LauncherModel>(
            """{"version":6,"appOverrides":{"0/com.a/com.a.Main":{"customLabel":"A","searchKeywords":"bank"}}}"""
        )
        val override = model.appOverrides.getValue("0/com.a/com.a.Main")
        assertEquals(AppOverride(customLabel = "A", searchKeywords = "bank"), override)
        assertFalse(override.pauseBeforeOpening)

        val backup = json.decodeFromString<BackupPayload>(
            """{"version":1,"exportedAtEpochMs":1,
               "model":{"version":6,"appOverrides":{"0/p/c":{"iconShape":"CIRCLE"}}},
               "prefs":{}}"""
        )
        assertFalse(backup.model.appOverrides.getValue("0/p/c").pauseBeforeOpening)
    }

    @Test
    fun anOverrideWithOnlyThePauseIsKept() {
        assertTrue(AppOverride().isEmpty())
        assertFalse(AppOverride(pauseBeforeOpening = true).isEmpty())
    }

    // The pick rides along in a backup with the rest of the override.
    @Test
    fun thePickRoundTripsThroughABackup() {
        val payload = BackupPayload(
            exportedAtEpochMs = 1,
            model = LauncherModel(appOverrides = mapOf("0/p/c" to AppOverride(pauseBeforeOpening = true))),
            prefs = LauncherPrefs(styleConfig = LaunchPause.into("", 12))
        )
        val back = json.decodeFromString<BackupPayload>(json.encodeToString(BackupPayload.serializer(), payload))
        assertTrue(back.model.appOverrides.getValue("0/p/c").pauseBeforeOpening)
        assertEquals(12, LaunchPause.seconds(back.prefs))
    }

    // Style settings, stores and backups without the key read as 5 seconds.
    @Test
    fun settingsWithoutTheLengthReadAsFiveSeconds() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],"greyIcons":true}"""
        assertEquals(5, StyleConfig.decode(older).pauseSeconds)
        assertTrue(StyleConfig.decode(older).greyIcons)
        assertEquals(5, LaunchPause.seconds(LauncherPrefs(styleConfig = older)))
        assertEquals(5, LaunchPause.seconds(LauncherPrefs()))
        assertEquals(5, LaunchPause.seconds(LauncherPrefs(styleConfig = "not json")))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"infiniteScroll":true}""")
        assertEquals(5, LaunchPause.seconds(backup))

        val store = LauncherPreferences.decode(mutablePreferencesOf(Pref.styleConfig.key to older))
        assertEquals(5, LaunchPause.seconds(store))
    }

    @Test
    fun theLengthIsKeptBesideTheStyleSettingsAndClamped() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = LaunchPause.into(older, 10)
        assertEquals(10, LaunchPause.seconds(stored))
        assertEquals(0.5f, StyleConfig.decode(stored).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), StyleConfig.decode(stored).pinnedColors)
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(LaunchPause.into(stored, 5)))

        // Back at the default, nothing is written.
        assertEquals("", LaunchPause.into(LaunchPause.into("", 20), 5))
        assertEquals(LaunchPause.MAX_SECONDS, LaunchPause.seconds(LaunchPause.into("", 999)))
        assertEquals(LaunchPause.MIN_SECONDS, LaunchPause.seconds(LaunchPause.into("", 0)))
        // A hand-edited value outside the range reads clamped.
        assertEquals(LaunchPause.MIN_SECONDS, LaunchPause.seconds("""{"pauseSeconds":-4}"""))
    }

    // The length draws nothing, so changing it rebinds no home page.
    @Test
    fun theLengthIsNotPartOfWhatIsDrawn() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(LaunchPause.into(styled, 9)))
        assertEquals("", StyleConfig.drawnKey(LaunchPause.into("", 9)))
    }

    @Test
    fun theCountdownShowsWholeSecondsLeft() {
        assertEquals(5, LaunchPause.remaining(5, 0))
        assertEquals(5, LaunchPause.remaining(5, 1))
        assertEquals(5, LaunchPause.remaining(5, 999))
        assertEquals(4, LaunchPause.remaining(5, 1000))
        assertEquals(1, LaunchPause.remaining(5, 4999))
        assertEquals(0, LaunchPause.remaining(5, 5000))
        assertEquals(0, LaunchPause.remaining(5, 60_000))
        assertEquals(5, LaunchPause.remaining(5, -20))

        assertEquals(1000, LaunchPause.untilNextTickMs(5, 0))
        assertEquals(1, LaunchPause.untilNextTickMs(5, 999))
        assertEquals(750, LaunchPause.untilNextTickMs(5, 1250))
        assertEquals(0, LaunchPause.untilNextTickMs(5, 5000))
    }

    // A gesture's or swipe's app arrives with no label: the pause names it
    // from the catalogue, and a rename still wins.
    @Test
    fun theTitleFallsBackToTheCatalogueLabel() {
        assertEquals("Camera", LaunchPause.title(null, "", { "Camera" }))
        assertEquals("Camera", LaunchPause.title(null, "  ", { "Camera" }))
        assertEquals("Cam", LaunchPause.title(null, "Cam", { error("not asked") }))
        assertEquals("Photos", LaunchPause.title("Photos", "", { "Camera" }))
    }

    // Today's opens: counted per app, started again on a new day, and none
    // in a store from before them.
    @Test
    fun todaysOpensAreCountedAndStartAgainEachDay() {
        assertEquals(0, DailyLaunches.count(preferencesOf(), "0/a/A", 100))
        val older = preferencesOf(UsageKeys.launchCounts to setOf("0/a/A=40"))
        assertEquals(0, DailyLaunches.count(older, "0/a/A", 100))

        val values = mutablePreferencesOf()
        DailyLaunches.record(values, "0/a/A", 100)
        DailyLaunches.record(values, "0/a/A", 100)
        DailyLaunches.record(values, "0/b/B", 100)
        assertEquals(2, DailyLaunches.count(values, "0/a/A", 100))
        assertEquals(1, DailyLaunches.count(values, "0/b/B", 100))
        assertEquals(0, DailyLaunches.count(values, "0/c/C", 100))
        // Read the next day, yesterday's don't count; the first open then
        // starts the list again.
        assertEquals(0, DailyLaunches.count(values, "0/a/A", 101))
        DailyLaunches.record(values, "0/b/B", 101)
        assertEquals(setOf("0/b/B=1"), values[UsageKeys.launchesToday])
        assertEquals(101L, values[UsageKeys.launchesTodayDay])
    }

    // They go with the launch counts, and with an app's history.
    @Test
    fun todaysOpensAreClearedWithTheLaunchCounts() {
        val values = mutablePreferencesOf(UsageKeys.launchCounts to setOf("0/a/A=3", "0/b/B=1"))
        DailyLaunches.record(values, "0/a/A", 7)
        DailyLaunches.record(values, "0/b/B", 7)

        UsageData.forget(values) { it == "0/a/A" }
        assertEquals(0, DailyLaunches.count(values, "0/a/A", 7))
        assertEquals(1, DailyLaunches.count(values, "0/b/B", 7))

        UsageData.clear(values, LocalData.RECENT_APPS)
        assertEquals(1, DailyLaunches.count(values, "0/b/B", 7))
        UsageData.clear(values, LocalData.LAUNCH_COUNTS)
        assertNull(values[UsageKeys.launchesToday])
        assertNull(values[UsageKeys.launchesTodayDay])
    }

    // The App drawer page's reset puts the length back, its Undo brings it
    // back, and the apps picked are the user's own and stay.
    @Test
    fun theDrawerPageResetPutsTheLengthBack() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val changed = defaults.copy(
            styleConfig = LaunchPause.into(StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode(), 15)
        )
        val page = assertNotNull(PageDefaults.of(R.string.settings_section_drawer))
        val afterReset = PageDefaults.applied(changed, page, defaults)
        assertEquals(5, LaunchPause.seconds(afterReset))
        assertEquals(0.5f, StyleConfig.decode(afterReset.styleConfig).styleFor(SurfaceId.DOCK).alpha)
        assertEquals(changed, PageDefaults.applied(afterReset, page, changed))
    }
}
