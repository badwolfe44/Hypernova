package com.hypernova.launcher.data

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

// Settings > Backup > Scheduled export: what the store holds, when an export
// is owed, and which of the folder's files go to keep the count.
class ScheduledExportTest {

    private val hour = 60 * 60 * 1000L
    private val day = 24 * hour
    private val folder = "content://com.android.externalstorage.documents/tree/primary%3ABackups"

    private fun on(frequency: ExportFrequency = ExportFrequency.DAILY) =
        ScheduledExport(folder = folder, frequency = frequency)

    @Test
    fun `a store from before scheduled export reads as off, as it behaved then`() {
        val older = mutablePreferencesOf(stringPreferencesKey("icon_pack") to "com.example.pack")
        assertEquals(ScheduledExport(), ScheduledExport.read(older))
        assertEquals(ScheduledExport(), ScheduledExport.read(emptyPreferences()))
        assertFalse(ScheduledExport.read(older).active)
        assertFalse(ScheduledExport.read(older).isDue(System.currentTimeMillis()))
        // And the settings decode as they did: nothing new in LauncherPrefs.
        assertEquals(LauncherPrefs(), LauncherPreferences.decode(emptyPreferences()))
    }

    @Test
    fun `what is written reads back, and an unknown value keeps its default`() {
        val values = mutablePreferencesOf()
        ScheduledExport.writeFolder(values, folder, "Backups")
        ScheduledExport.writeFrequency(values, ExportFrequency.WEEKLY)
        ScheduledExport.writeKeep(values, 99)
        ScheduledExport.writeOutcome(values, 1_000L, ExportOutcome.OK)
        val read = ScheduledExport.read(values)
        assertEquals(folder, read.folder)
        assertEquals("Backups", read.folderName)
        assertEquals(ExportFrequency.WEEKLY, read.frequency)
        assertEquals(ScheduledExport.KEEP_MAX, read.keep)
        assertEquals(1_000L, read.lastSuccessAt)
        assertEquals(ExportOutcome.OK, read.outcome)

        values[stringPreferencesKey("scheduled_export_frequency")] = "HOURLY"
        values[stringPreferencesKey("scheduled_export_outcome")] = "SOMETHING"
        assertEquals(ExportFrequency.OFF, ScheduledExport.read(values).frequency)
        assertEquals(ExportOutcome.NONE, ScheduledExport.read(values).outcome)
    }

    @Test
    fun `a failure keeps the last success, and a new folder starts afresh`() {
        val values = mutablePreferencesOf()
        ScheduledExport.writeFolder(values, folder, "Backups")
        ScheduledExport.writeOutcome(values, 1_000L, ExportOutcome.OK)
        ScheduledExport.writeOutcome(values, 2_000L, ExportOutcome.FAILED, "disk full")
        ScheduledExport.read(values).let {
            assertEquals(1_000L, it.lastSuccessAt)
            assertEquals(2_000L, it.lastAttemptAt)
            assertEquals("disk full", it.error)
        }
        ScheduledExport.writeFolder(values, "$folder-2", "Other")
        ScheduledExport.read(values).let {
            assertEquals(0L, it.lastSuccessAt)
            assertEquals(ExportOutcome.NONE, it.outcome)
        }
    }

    @Test
    fun `off or without a folder, nothing is ever due`() {
        assertFalse(ScheduledExport(frequency = ExportFrequency.DAILY).isDue(10 * day))
        assertFalse(ScheduledExport(folder = folder).isDue(10 * day))
    }

    @Test
    fun `never exported is due at once, then again a day or a week on, a little early allowed`() {
        val now = 100 * day
        assertTrue(on().isDue(now))
        val daily = on().copy(lastSuccessAt = now, lastAttemptAt = now, outcome = ExportOutcome.OK)
        assertFalse(daily.isDue(now + 12 * hour))
        assertFalse(daily.isDue(now + day - 2 * hour))
        assertTrue(daily.isDue(now + day - hour))
        val weekly = daily.copy(frequency = ExportFrequency.WEEKLY)
        assertFalse(weekly.isDue(now + 3 * day))
        assertTrue(weekly.isDue(now + 7 * day))
    }

    @Test
    fun `a failed try waits an hour before the next, and a clock set back is due`() {
        val now = 100 * day
        val failed = on().copy(lastAttemptAt = now, outcome = ExportOutcome.FOLDER_GONE)
        assertFalse(failed.isDue(now + 10 * 60 * 1000L))
        assertTrue(failed.isDue(now + hour))
        val future = on().copy(lastSuccessAt = now + day, lastAttemptAt = now + day, outcome = ExportOutcome.OK)
        assertTrue(future.isDue(now))
    }

    @Test
    fun `file names sort by time and only those are the launcher's own`() {
        val name = ScheduledExport.fileName(0L, TimeZone.getTimeZone("UTC"))
        assertEquals("Hypernova_scheduled_1970-01-01_00-00-00.json", name)
        assertTrue(ScheduledExport.isOwnFile(name))
        assertFalse(ScheduledExport.isOwnFile("Hypernova_scheduled_1970-01-01_00-00-00 (1).json"))
        assertFalse(ScheduledExport.isOwnFile("Hypernova_v0.2.5_2026-11-20_19-05-42.json"))
        assertFalse(ScheduledExport.isOwnFile("notes.txt"))
    }

    @Test
    fun `the newest are kept, never the one just written, and other files are left alone`() {
        val own = (1..6).map { ExportedFile("Hypernova_scheduled_2026-12-0${it}_09-00-00.json", "id$it") }
        val others = listOf(ExportedFile("notes.txt", "n"), ExportedFile("Hypernova_v1_2026-01-01_00-00-00.json", "m"))
        val removed = ScheduledExport.toRemove(own + others, keep = 3, writtenId = "id6")
        assertEquals(listOf("id3", "id2", "id1"), removed.map { it.id })

        // A clock set back named the new file oldest: it stays all the same.
        val removedBack = ScheduledExport.toRemove(own, keep = 3, writtenId = "id1")
        assertEquals(listOf("id4", "id3", "id2"), removedBack.map { it.id })

        assertEquals(own.dropLast(1).map { it.id }.toSet(),
            ScheduledExport.toRemove(own, keep = 1, writtenId = "id6").map { it.id }.toSet())
    }
}
