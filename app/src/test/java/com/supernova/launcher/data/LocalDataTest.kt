package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

// Settings > Data and privacy: each kind is measured and cleared on its own,
// and a clear never reaches the layout, the settings or another kind.
class LocalDataTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var noBackupDir: File
    private lateinit var prefsDir: File

    private fun phone(): LocalDataFiles {
        filesDir = temp.newFolder("files")
        cacheDir = temp.newFolder("cache")
        noBackupDir = temp.newFolder("no_backup")
        prefsDir = temp.newFolder("shared_prefs")
        return LocalDataFiles(filesDir, cacheDir, noBackupDir, prefsDir)
    }

    private fun File.write(path: String, text: String): File =
        File(this, path).apply { parentFile?.mkdirs(); writeText(text) }

    @Test
    fun `a kind's files are counted through its folders and their bytes added up`() {
        val files = phone()
        filesDir.write("auto_backups/layout-1000.json", "12345")
        filesDir.write("auto_backups/layout-2000.json", "123")

        assertEquals(LocalDataAmount(2, 8), files.amount(LocalData.AUTO_BACKUPS))
        val icons = cacheDir.write("icons/abc/def", "1234")
        assertEquals(LocalDataAmount(1, icons.length()), files.amount(LocalData.ICON_CACHE))
    }

    @Test
    fun `the icon cache takes the icon pack's probe cache with it, and nothing else in shared prefs`() {
        val files = phone()
        val probes = prefsDir.write("${IconPackRepository.PROBE_CACHE}.xml", "<map/>")
        val other = prefsDir.write("something_else.xml", "<map/>")

        assertEquals(LocalDataAmount(1, probes.length()), files.amount(LocalData.ICON_CACHE))
        assertTrue(files.clear(LocalData.ICON_CACHE))
        assertFalse(probes.exists())
        assertTrue(other.exists())
    }

    @Test
    fun `the icon picker's recent icons are listed and cleared on their own`() {
        val files = phone()
        val picks = prefsDir.write("${com.supernova.launcher.ui.IconPickerMemory.FILE}.xml", "<map/>")
        val probes = prefsDir.write("${IconPackRepository.PROBE_CACHE}.xml", "<map/>")

        assertEquals(LocalDataAmount(1, picks.length()), files.amount(LocalData.ICON_PICKS))
        assertTrue(files.clear(LocalData.ICON_PICKS))
        assertFalse(picks.exists())
        assertTrue(probes.exists())
    }

    @Test
    fun `an import cut short leaves staging folders that are listed and cleared, and only those`() {
        val files = phone()
        val first = cacheDir.write("${com.supernova.launcher.data.imports.BackupFiles.STAGING_PREFIX}100/layout-0.db", "db")
        val second = cacheDir.write("${com.supernova.launcher.data.imports.BackupFiles.STAGING_PREFIX}200/layout-1.db", "dbdb")
        val shared = cacheDir.write("share/backup-1.json", "{}")
        val icon = cacheDir.write("icons/abc/def", "png")

        assertEquals(
            LocalDataAmount(2, first.length() + second.length()),
            files.amount(LocalData.IMPORT_LEFTOVERS)
        )
        assertTrue(files.clear(LocalData.IMPORT_LEFTOVERS))
        assertFalse(first.parentFile!!.exists())
        assertFalse(second.parentFile!!.exists())
        assertTrue(shared.exists())
        assertTrue(icon.exists())
        assertEquals(LocalDataAmount(0, 0), files.amount(LocalData.IMPORT_LEFTOVERS))
    }

    @Test
    fun `nothing on disk measures as empty`() {
        val files = phone()

        LocalData.entries.filterNot { it.inUsageStore }.forEach { kind ->
            val amount = files.amount(kind)
            assertEquals(kind.name, LocalDataAmount(0, 0), amount)
            assertTrue(kind.name, amount!!.isEmpty)
        }
    }

    @Test
    fun `usage kinds are not files`() {
        val files = phone()

        LocalData.entries.filter { it.inUsageStore }.forEach { kind ->
            assertTrue(files.places(kind).isEmpty())
            assertNull(files.amount(kind))
        }
    }

    @Test
    fun `clearing one kind leaves the layout, the settings and the other kinds`() {
        val files = phone()
        val settings = filesDir.write("datastore/supernova_store.preferences_pb", "layout and settings")
        val usage = filesDir.write("datastore/supernova_usage.preferences_pb", "usage")
        val crashLog = filesDir.write("supernova_crash.log", "=== crash")
        val backup = filesDir.write("auto_backups/layout-1000.json", "{}")
        val unreadableStore = filesDir.write("datastore/supernova_store.unreadable", "?")
        val unreadableModel = filesDir.write("unreadable_model.json", "?")
        val shared = cacheDir.write("share/backup-1.json", "{}")
        val icon = cacheDir.write("icons/abc/def", "png")
        val appList = noBackupDir.write("app_list.json", "[]")

        assertTrue(files.clear(LocalData.RECOVERY_COPIES))
        assertFalse(unreadableStore.exists())
        assertFalse(unreadableModel.exists())
        assertTrue(settings.exists())
        assertTrue(usage.exists())

        assertTrue(files.clear(LocalData.AUTO_BACKUPS))
        assertFalse(backup.exists())
        assertTrue(crashLog.exists())

        assertTrue(files.clear(LocalData.CRASH_LOG))
        assertFalse(crashLog.exists())
        assertTrue(shared.exists())
        assertTrue(icon.exists())
        assertTrue(appList.exists())

        assertTrue(files.clear(LocalData.SHARED_FILES))
        assertTrue(files.clear(LocalData.ICON_CACHE))
        assertTrue(files.clear(LocalData.APP_LIST))
        assertFalse(shared.exists())
        assertFalse(icon.exists())
        assertFalse(appList.exists())

        assertTrue(settings.exists())
        assertTrue(usage.exists())
    }

    @Test
    fun `clearing what is already gone counts as cleared`() {
        val files = phone()

        LocalData.entries.forEach { assertTrue(it.name, files.clear(it)) }
    }

    @Test
    fun `usage amounts count entries, and blank searches are not counted`() {
        val values = preferencesOf(
            UsageKeys.launchCounts to setOf("0/a/A=3", "0/b/B=1"),
            UsageKeys.recentLaunches to setOf("0/a/A=100"),
            UsageKeys.searchRecents to "maps\n\nweather"
        )

        assertEquals(LocalDataAmount(2), UsageData.amount(values, LocalData.LAUNCH_COUNTS))
        assertEquals(LocalDataAmount(1), UsageData.amount(values, LocalData.RECENT_APPS))
        assertEquals(LocalDataAmount(2), UsageData.amount(values, LocalData.RECENT_SEARCHES))
        assertNull(UsageData.amount(values, LocalData.CRASH_LOG))
        assertTrue(UsageData.amount(preferencesOf(), LocalData.RECENT_SEARCHES)!!.isEmpty)
    }

    @Test
    fun `clearing one usage kind leaves the others and the dock page`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/a/A=3"),
            UsageKeys.recentLaunches to setOf("0/a/A=100"),
            UsageKeys.searchRecents to "maps",
            UsageKeys.dockPageState to 2
        )

        UsageData.clear(values, LocalData.LAUNCH_COUNTS)
        assertNull(values[UsageKeys.launchCounts])
        assertEquals(setOf("0/a/A=100"), values[UsageKeys.recentLaunches])
        assertEquals("maps", values[UsageKeys.searchRecents])

        UsageData.clear(values, LocalData.RECENT_APPS)
        UsageData.clear(values, LocalData.RECENT_SEARCHES)
        UsageData.clear(values, LocalData.ICON_CACHE)
        assertNull(values[UsageKeys.recentLaunches])
        assertNull(values[UsageKeys.searchRecents])
        assertEquals(2, values[UsageKeys.dockPageState])
    }
}
