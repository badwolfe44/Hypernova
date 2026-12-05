package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Include usage data (#111): an export can carry the launch counts and the
// recent apps and searches in an optional block, which a restore merges
// into this phone's when the settings come back.
class UsageBackupTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val usage = BackupUsage(
        launchCounts = mapOf("0/com.a/com.a.Main" to 5, "0/com.b/com.b.Main" to 2),
        recentApps = mapOf("0/com.a/com.a.Main" to 2_000L),
        recentSearches = listOf("weather", "bus times")
    )

    private fun payload(usage: BackupUsage? = null) = BackupPayload(
        exportedAtEpochMs = 1_000,
        model = LauncherModel(version = CURRENT_MODEL_VERSION),
        prefs = LauncherPrefs(),
        usage = usage
    )

    @Test
    fun `a backup from before the block decodes with no usage`() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"gridRows":5}}
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayload>(raw)
        assertNull(decoded.usage)
        assertEquals(5, decoded.prefs.gridRows)
        assertFalse(BackupPreview.of(raw).usage)
        assertNull(UsageBackup.restored(decoded.usage, RestoreParts.BOTH, ownSerial = 0L))
    }

    @Test
    fun `an export without usage writes no usage key`() {
        val raw = json.encodeToString(payload())
        assertFalse("usage" in json.parseToJsonElement(raw).jsonObject)
        assertEquals(payload(), json.decodeFromString<BackupPayload>(raw))
    }

    @Test
    fun `an export with usage round-trips it`() {
        val raw = json.encodeToString(payload(usage))
        assertTrue("usage" in json.parseToJsonElement(raw).jsonObject)
        assertEquals(usage, json.decodeFromString<BackupPayload>(raw).usage)
        assertTrue(BackupPreview.of(raw).usage)
    }

    @Test
    fun `a usage block with fields missing decodes to empty ones`() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{},
             "usage":{"launchCounts":{"0/p/c":3}}}
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayload>(raw).usage!!
        assertEquals(mapOf("0/p/c" to 3), decoded.launchCounts)
        assertEquals(emptyMap<String, Long>(), decoded.recentApps)
        assertEquals(emptyList<String>(), decoded.recentSearches)
    }

    @Test
    fun `usage comes back with the settings only`() {
        assertEquals(usage, UsageBackup.restored(usage, RestoreParts.BOTH, ownSerial = 0L))
        assertEquals(usage, UsageBackup.restored(usage, RestoreParts.SETTINGS, ownSerial = 0L))
        assertNull(UsageBackup.restored(usage, RestoreParts.LAYOUT, ownSerial = 0L))
        assertNull(UsageBackup.restored(BackupUsage(), RestoreParts.BOTH, ownSerial = 0L))
    }

    @Test
    fun `the main user's entries move to this phone's main user`() {
        val moved = UsageBackup.onOwnUser(
            usage.copy(launchCounts = usage.launchCounts + ("10/com.w/com.w.Main" to 1)),
            ownSerial = 7L
        )
        assertEquals(
            mapOf("7/com.a/com.a.Main" to 5, "7/com.b/com.b.Main" to 2, "10/com.w/com.w.Main" to 1),
            moved.launchCounts
        )
        assertEquals(mapOf("7/com.a/com.a.Main" to 2_000L), moved.recentApps)
        assertEquals(usage.recentSearches, moved.recentSearches)
    }

    @Test
    fun `the store's usage is read as the backup carries it`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/com.a/com.a.Main=5", "broken"),
            UsageKeys.recentLaunches to setOf("0/com.a/com.a.Main=2000"),
            UsageKeys.searchRecents to "weather\nbus times"
        )
        assertEquals(
            BackupUsage(
                launchCounts = mapOf("0/com.a/com.a.Main" to 5),
                recentApps = mapOf("0/com.a/com.a.Main" to 2_000L),
                recentSearches = listOf("weather", "bus times")
            ),
            UsageBackup.read(values)
        )
        assertTrue(UsageBackup.read(mutablePreferencesOf()).isEmpty)
    }

    @Test
    fun `a restore merges into what the phone has, and twice changes nothing more`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/com.a/com.a.Main=9", "0/com.c/com.c.Main=1"),
            UsageKeys.recentLaunches to setOf("0/com.a/com.a.Main=5000"),
            UsageKeys.searchRecents to "Weather"
        )
        UsageBackup.merge(values, usage, searches = true) { false }
        val merged = UsageBackup.read(values)
        assertEquals(
            mapOf("0/com.a/com.a.Main" to 9, "0/com.b/com.b.Main" to 2, "0/com.c/com.c.Main" to 1),
            merged.launchCounts
        )
        assertEquals(mapOf("0/com.a/com.a.Main" to 5_000L), merged.recentApps)
        assertEquals(listOf("Weather", "bus times"), merged.recentSearches)

        UsageBackup.merge(values, usage, searches = true) { false }
        assertEquals(merged, UsageBackup.read(values))
    }

    @Test
    fun `a fresh phone takes the backup's usage`() {
        val values = mutablePreferencesOf()
        UsageBackup.merge(values, usage, searches = true) { false }
        assertEquals(usage, UsageBackup.read(values))
        // The keep-hidden-out switch and the dock page are left alone.
        assertNull(values[UsageKeys.keepHiddenOut])
        assertNull(values[UsageKeys.dockPageState])
    }

    @Test
    fun `hidden and private entries stay out, and searches when no history is kept`() {
        val values = mutablePreferencesOf()
        val hidden = setOf("0/com.b/com.b.Main")
        val withPrivate = usage.copy(launchCounts = usage.launchCounts + ("12/com.p/com.p.Main" to 4))
        UsageBackup.merge(values, withPrivate, searches = false) {
            UsagePrivacy.forgets(it, privateSerial = 12L, hiddenApps = hidden, keepHiddenOut = true)
        }
        val merged = UsageBackup.read(values)
        assertEquals(mapOf("0/com.a/com.a.Main" to 5), merged.launchCounts)
        assertEquals(mapOf("0/com.a/com.a.Main" to 2_000L), merged.recentApps)
        assertEquals(emptyList<String>(), merged.recentSearches)

        // With the switch off, a hidden app's history comes back.
        val off = mutablePreferencesOf()
        UsageBackup.merge(off, usage, searches = true) {
            UsagePrivacy.forgets(it, privateSerial = null, hiddenApps = hidden, keepHiddenOut = false)
        }
        assertEquals(usage.launchCounts, UsageBackup.read(off).launchCounts)
    }

    @Test
    fun `nonsense in a file is left out and the limits hold`() {
        val values = mutablePreferencesOf()
        val many = BackupUsage(
            launchCounts = mapOf("" to 3, "0/p/c" to 0, "0/q/c" to -2, "0/r/c" to 1),
            recentApps = (1..150).associate { "0/p$it/c" to it.toLong() } + ("0/z/c" to -1L),
            recentSearches = listOf(" ", "a\nb") + (1..20).map { "q$it" }
        )
        UsageBackup.merge(values, many, searches = true) { false }
        val merged = UsageBackup.read(values)
        assertEquals(mapOf("0/r/c" to 1), merged.launchCounts)
        assertEquals(LauncherPreferences.RECENT_LAUNCHES_MAX, merged.recentApps.size)
        assertTrue("0/p150/c" in merged.recentApps)
        assertFalse("0/p1/c" in merged.recentApps)
        assertEquals((1..LauncherPreferences.MAX_RECENT_SEARCHES).map { "q$it" }, merged.recentSearches)
    }

    @Test
    fun `a usage store without the export tick reads as off, as before the tick`() {
        assertFalse(BackupOptions.includeUsage(mutablePreferencesOf()))
        // A store written before the tick: history and dock page only.
        assertFalse(
            BackupOptions.includeUsage(
                mutablePreferencesOf(
                    UsageKeys.launchCounts to setOf("0/com.a/Main=3"),
                    UsageKeys.recentLaunches to setOf("0/com.a/Main=200"),
                    UsageKeys.searchRecents to "maps",
                    UsageKeys.dockPageState to 1,
                    UsageKeys.keepHiddenOut to true
                )
            )
        )
        assertTrue(BackupOptions.includeUsage(mutablePreferencesOf(UsageKeys.includeUsage to true)))
        assertFalse(BackupOptions.includeUsage(mutablePreferencesOf(UsageKeys.includeUsage to false)))
    }

    @Test
    fun `the tick keeps the key name its first file used, so that file's value moves across`() {
        assertEquals(BackupOptions.KEY_INCLUDE_USAGE, UsageKeys.includeUsage.name)
        assertFalse(UsageKeys.includeUsage in UsageKeys.all)
    }

    @Test
    fun `clearing usage history leaves the tick on, and a backup never carries it`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/com.a/Main=7"),
            UsageKeys.includeUsage to true
        )

        UsageData.forget(values) { true }
        UsageData.clearAll(values)

        assertTrue(BackupOptions.includeUsage(values))
        assertTrue(UsageBackup.read(values).isEmpty)
    }
}
