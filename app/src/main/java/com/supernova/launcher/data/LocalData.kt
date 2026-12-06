package com.supernova.launcher.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.supernova.launcher.data.imports.BackupFiles
import com.supernova.launcher.ui.IconPickerMemory
import java.io.File

// Settings > Data and privacy: what the launcher keeps on the phone besides
// the home layout and the settings. Each kind can be cleared on its own, and
// clearing one never reaches the layout or a setting.
enum class LocalData(val inUsageStore: Boolean = false) {
    LAUNCH_COUNTS(inUsageStore = true),
    RECENT_APPS(inUsageStore = true),
    RECENT_SEARCHES(inUsageStore = true),
    CRASH_LOG,
    ICON_CACHE,
    ICON_PICKS,
    AUTO_BACKUPS,
    SHARED_FILES,
    APP_LIST,
    RECOVERY_COPIES,
    IMPORT_LEFTOVERS
}

// How much of a kind is kept: entries (usage data) or files, and the bytes
// those files take; null bytes for data that lives inside a store.
data class LocalDataAmount(val count: Int, val bytes: Long? = null) {
    val isEmpty: Boolean get() = count == 0
}

// The usage kinds, read from and cleared in the usage store's values. The
// dock page the store also holds is positional state, not history: it stays.
internal object UsageData {
    private fun key(kind: LocalData): Preferences.Key<*>? = when (kind) {
        LocalData.LAUNCH_COUNTS -> UsageKeys.launchCounts
        LocalData.RECENT_APPS -> UsageKeys.recentLaunches
        LocalData.RECENT_SEARCHES -> UsageKeys.searchRecents
        else -> null
    }

    fun amount(values: Preferences, kind: LocalData): LocalDataAmount? = when (kind) {
        LocalData.LAUNCH_COUNTS -> LocalDataAmount(values[UsageKeys.launchCounts].orEmpty().size)
        LocalData.RECENT_APPS -> LocalDataAmount(values[UsageKeys.recentLaunches].orEmpty().size)
        LocalData.RECENT_SEARCHES ->
            LocalDataAmount(values[UsageKeys.searchRecents].orEmpty().split('\n').count { it.isNotBlank() })
        else -> null
    }

    // The launch counts take today's counts (#123) and the opens by day
    // (#131) with them.
    fun clear(values: MutablePreferences, kind: LocalData) {
        key(kind)?.let { values.remove(it) }
        if (kind == LocalData.LAUNCH_COUNTS) {
            DailyLaunches.clear(values)
            LaunchHistory.clear(values)
        }
    }

    // Clear usage history (#105): every usage kind at once.
    fun clearAll(values: MutablePreferences) {
        LocalData.entries.filter { it.inUsageStore }.forEach { clear(values, it) }
    }

    // The app keys ("userSerial/pkg/cls") the launch counts, recent apps
    // and opens by day (#131) hold entries for.
    fun appKeys(values: Preferences): Set<String> =
        listOf(UsageKeys.launchCounts, UsageKeys.recentLaunches, UsageKeys.launchDays)
            .flatMapTo(LinkedHashSet()) { key -> values[key].orEmpty().map { it.substringBeforeLast('=') } }

    // Drops the launch counts, today's counts, the opens by day (#131) and
    // recent apps kept for the app keys `drop` picks ("userSerial/pkg/cls");
    // every other entry stays as it is.
    fun forget(values: MutablePreferences, drop: (String) -> Boolean) {
        listOf(
            UsageKeys.launchCounts, UsageKeys.launchesToday, UsageKeys.launchDays, UsageKeys.recentLaunches
        ).forEach { key ->
            val kept = values[key] ?: return@forEach
            val left = kept.filterNot { drop(it.substringBeforeLast('=')) }.toSet()
            if (left.size != kept.size) values[key] = left
        }
    }
}

// The kinds kept as files, where each one lives. The names follow the code
// that writes them: SupernovaApp.crashLog, IconDiskCache, the repository's
// automatic backups and unreadable-layout copy, the activity's share folder,
// AppListCache, StoreRecovery, IconPackRepository's probe cache,
// IconPickerMemory and BackupFiles' import staging.
class LocalDataFiles(
    private val filesDir: File,
    private val cacheDir: File,
    private val noBackupDir: File,
    private val prefsDir: File
) {
    constructor(context: Context) : this(
        context.filesDir, context.cacheDir, context.noBackupFilesDir, File(context.dataDir, "shared_prefs")
    )

    fun places(kind: LocalData): List<File> = when (kind) {
        LocalData.CRASH_LOG -> listOf(File(filesDir, "supernova_crash.log"))
        // With what was worked out about the icon pack (its density, whether
        // it follows night), which the clear forgets as well (AppCatalog).
        LocalData.ICON_CACHE -> listOf(
            File(cacheDir, "icons"),
            File(prefsDir, "${IconPackRepository.PROBE_CACHE}.xml")
        )
        // The icon picker's Recent row and the source it opens on (#102).
        LocalData.ICON_PICKS -> listOf(File(prefsDir, "${IconPickerMemory.FILE}.xml"))
        LocalData.AUTO_BACKUPS -> listOf(File(filesDir, "auto_backups"))
        LocalData.SHARED_FILES -> listOf(File(cacheDir, "share"))
        LocalData.APP_LIST -> listOf(File(noBackupDir, "app_list.json"), File(noBackupDir, "app_list.json.part"))
        LocalData.RECOVERY_COPIES -> listOf(
            File(filesDir, "unreadable_model.json"),
            File(File(filesDir, "datastore"), "supernova_store.unreadable")
        )
        // Another launcher's layout, copied out of its archive by an import
        // the process died in (BackupFiles.archive): listed as found.
        LocalData.IMPORT_LEFTOVERS ->
            cacheDir.listFiles { file -> file.name.startsWith(BackupFiles.STAGING_PREFIX) }.orEmpty().sorted()
        LocalData.LAUNCH_COUNTS, LocalData.RECENT_APPS, LocalData.RECENT_SEARCHES -> emptyList()
    }

    // Blocking file work: callers run it off the main thread.
    fun amount(kind: LocalData): LocalDataAmount? =
        if (kind.inUsageStore) null else measure(places(kind))

    // Whether every place is gone afterwards.
    fun clear(kind: LocalData): Boolean =
        places(kind).map { it.deleteRecursively() || !it.exists() }.all { it }

    internal companion object {
        fun measure(places: List<File>): LocalDataAmount {
            var files = 0
            var bytes = 0L
            places.forEach { place ->
                place.walkTopDown().filter { it.isFile }.forEach {
                    files++
                    bytes += it.length()
                }
            }
            return LocalDataAmount(files, bytes)
        }
    }
}
