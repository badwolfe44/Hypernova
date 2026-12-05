package com.supernova.launcher.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

// Settings > Backup > Scheduled export: a full backup written into a folder
// the user picked (a sync app's folder, say) once a day or once a week,
// keeping the newest few the launcher wrote there.
//
// Device-local like the onboarding gate, never a LauncherPrefs field and so
// never in the launcher's own backup file: the folder is a grant this install
// holds, which means nothing on another phone, and restoring an older backup
// must not switch the schedule off. Android's own backup and phone-to-phone
// transfer carry the whole store, these keys too; on a phone without the
// grant the first try finds it missing and the row says the folder is no
// longer available, as for a grant taken back here. Every key is optional;
// a store without them reads as Off, today's behaviour.
enum class ExportFrequency(val intervalMs: Long) {
    OFF(0L),
    DAILY(DAY_MS),
    WEEKLY(DAY_MS * 7)
}

// How the last scheduled export went. NONE until one has run.
enum class ExportOutcome { NONE, OK, FOLDER_GONE, FAILED }

// One file in the export folder: its name and the provider's id for it.
data class ExportedFile(val name: String, val id: String)

data class ScheduledExport(
    // The folder's tree URI as the picker gave it, empty for none.
    val folder: String = "",
    // What the folder is called, as the picker's provider named it then.
    val folderName: String = "",
    val frequency: ExportFrequency = ExportFrequency.OFF,
    val keep: Int = DEFAULT_KEEP,
    // When the last export into the folder succeeded, 0 for never.
    val lastSuccessAt: Long = 0L,
    // When the last try ran, whatever came of it, 0 for never.
    val lastAttemptAt: Long = 0L,
    val outcome: ExportOutcome = ExportOutcome.NONE,
    // What went wrong, for FAILED.
    val error: String = ""
) {
    val active: Boolean get() = frequency != ExportFrequency.OFF && folder.isNotEmpty()

    // Whether an export is owed at `now`. A launcher is opened at all hours,
    // so a little early counts (yesterday's 9:00 export is due again at
    // 8:00), or each export would land later than the one before. A failed
    // try waits an hour before the next, so a folder that has gone isn't
    // asked after on every return to the home screen. A clock set back
    // (a last time in the future) counts as due.
    fun isDue(now: Long): Boolean {
        if (!active) return false
        if (lastAttemptAt in (now - RETRY_MS + 1)..now && outcome != ExportOutcome.OK) return false
        if (lastSuccessAt == 0L || lastSuccessAt > now) return true
        return now - lastSuccessAt >= frequency.intervalMs - EARLY_MS
    }

    companion object {
        const val DEFAULT_KEEP = 5
        const val KEEP_MIN = 1
        const val KEEP_MAX = 30
        // The counts the Files to keep row offers.
        val KEEP_CHOICES = listOf(1, 2, 3, 5, 7, 10, 14, 30)
        const val EARLY_MS = 60 * 60 * 1000L
        const val RETRY_MS = 60 * 60 * 1000L

        // Supernova_scheduled_2026-12-05_09-00-00.json: only names of this
        // shape are counted as the launcher's own, so a file the user put
        // in the folder is never deleted to keep the count.
        private const val PREFIX = "Supernova_scheduled_"
        private const val SUFFIX = ".json"
        private val OWN_NAME = Regex("""Supernova_scheduled_\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2}\.json""")

        fun fileName(now: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
            val format = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT)
            format.timeZone = zone
            return PREFIX + format.format(java.util.Date(now)) + SUFFIX
        }

        fun isOwnFile(name: String): Boolean = OWN_NAME.matches(name)

        // The launcher's own files past the newest `keep`, by name (which
        // sorts by time), never the one just written: a clock set back
        // names it older than the rest.
        fun toRemove(files: List<ExportedFile>, keep: Int, writtenId: String): List<ExportedFile> =
            files.filter { isOwnFile(it.name) && it.id != writtenId }
                .sortedByDescending { it.name }
                .drop((keep.coerceIn(KEEP_MIN, KEEP_MAX) - 1).coerceAtLeast(0))

        // What the store holds, on the defaults above: a missing or unknown
        // value keeps its default.
        fun read(values: Preferences): ScheduledExport = ScheduledExport(
            folder = values[Keys.folder].orEmpty(),
            folderName = values[Keys.folderName].orEmpty(),
            frequency = values[Keys.frequency]
                ?.let { name -> ExportFrequency.entries.firstOrNull { it.name == name } }
                ?: ExportFrequency.OFF,
            keep = (values[Keys.keep] ?: DEFAULT_KEEP).coerceIn(KEEP_MIN, KEEP_MAX),
            lastSuccessAt = values[Keys.lastSuccessAt] ?: 0L,
            lastAttemptAt = values[Keys.lastAttemptAt] ?: 0L,
            outcome = values[Keys.outcome]
                ?.let { name -> ExportOutcome.entries.firstOrNull { it.name == name } }
                ?: ExportOutcome.NONE,
            error = values[Keys.error].orEmpty()
        )

        fun writeFolder(target: MutablePreferences, uri: String, name: String) {
            target[Keys.folder] = uri
            target[Keys.folderName] = name
            // A new folder starts afresh: its first export is owed now.
            target.remove(Keys.lastSuccessAt)
            target.remove(Keys.lastAttemptAt)
            target.remove(Keys.outcome)
            target.remove(Keys.error)
        }

        fun writeFrequency(target: MutablePreferences, value: ExportFrequency) {
            target[Keys.frequency] = value.name
        }

        fun writeKeep(target: MutablePreferences, value: Int) {
            target[Keys.keep] = value.coerceIn(KEEP_MIN, KEEP_MAX)
        }

        fun writeOutcome(target: MutablePreferences, at: Long, outcome: ExportOutcome, error: String = "") {
            target[Keys.lastAttemptAt] = at
            target[Keys.outcome] = outcome.name
            target[Keys.error] = error
            if (outcome == ExportOutcome.OK) target[Keys.lastSuccessAt] = at
        }
    }

    // The store keys. Device-local state like StoreKeys: never written by
    // LauncherPreferences.writeAll, so a restore or a reset leaves them be.
    internal object Keys {
        val folder: Preferences.Key<String> = stringPreferencesKey("scheduled_export_folder")
        val folderName: Preferences.Key<String> = stringPreferencesKey("scheduled_export_folder_name")
        val frequency: Preferences.Key<String> = stringPreferencesKey("scheduled_export_frequency")
        val keep: Preferences.Key<Int> = intPreferencesKey("scheduled_export_keep")
        val lastSuccessAt: Preferences.Key<Long> = longPreferencesKey("scheduled_export_last_success")
        val lastAttemptAt: Preferences.Key<Long> = longPreferencesKey("scheduled_export_last_attempt")
        val outcome: Preferences.Key<String> = stringPreferencesKey("scheduled_export_outcome")
        val error: Preferences.Key<String> = stringPreferencesKey("scheduled_export_error")
    }
}

private const val DAY_MS = 24 * 60 * 60 * 1000L
