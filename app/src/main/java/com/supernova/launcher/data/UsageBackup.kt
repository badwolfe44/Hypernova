package com.supernova.launcher.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import kotlinx.serialization.Serializable

// Settings > Backup > Include usage data (#111): the launch counts and the
// recent apps and searches, carried in an exported backup so Most used and
// the frequent rows survive a move to a new phone. An optional block of the
// file (BackupPayload.usage): absent unless the tick was on, and absent from
// every older backup and every automatic backup, which then restore as they
// always did.
//
// App keys are "userSerial/pkg/cls", as the usage store holds them.
@Serializable
data class BackupUsage(
    // App key to how many times it was opened.
    val launchCounts: Map<String, Int> = emptyMap(),
    // App key to when it was last opened, in epoch milliseconds.
    val recentApps: Map<String, Long> = emptyMap(),
    // Search queries, newest first.
    val recentSearches: List<String> = emptyList(),
    // Pinned search results (#119), carried beside the recent searches. Left
    // out of the file when there are none; a block from before them decodes
    // with none.
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val pinnedSearches: List<SearchPin> = emptyList()
) {
    val isEmpty: Boolean
        get() = launchCounts.isEmpty() && recentApps.isEmpty() && recentSearches.isEmpty() && pinnedSearches.isEmpty()
}

internal object UsageBackup {

    // What the usage store holds, as the backup carries it.
    fun read(values: Preferences): BackupUsage = BackupUsage(
        launchCounts = values[UsageKeys.launchCounts].orEmpty().mapNotNull { entry ->
            val count = entry.substringAfterLast('=', "").toIntOrNull() ?: return@mapNotNull null
            entry.substringBeforeLast('=') to count
        }.toMap(),
        recentApps = values[UsageKeys.recentLaunches].orEmpty().mapNotNull { entry ->
            val at = entry.substringAfterLast('=', "").toLongOrNull() ?: return@mapNotNull null
            entry.substringBeforeLast('=') to at
        }.toMap(),
        recentSearches = values[UsageKeys.searchRecents].orEmpty().split('\n').filter { it.isNotBlank() },
        pinnedSearches = SearchPins.decode(values[UsageKeys.searchPins])
    )

    // What of a restored file's usage comes back: it goes with the settings,
    // so none for Home screen layout only, and none from a file without it.
    fun restored(usage: BackupUsage?, parts: RestoreParts, ownSerial: Long): BackupUsage? =
        usage?.takeIf { parts.settings && !it.isEmpty }?.let { onOwnUser(it, ownSerial) }

    // A backup's usage on this phone's own user: the layout's items take it
    // the same way (LauncherRepository.onOwnUser), so a count still matches
    // its app when the two phones number their main user differently.
    fun onOwnUser(usage: BackupUsage, ownSerial: Long): BackupUsage {
        if (ownSerial == 0L) return usage
        fun moved(key: String) = if (key.startsWith("0/")) "$ownSerial/${key.removePrefix("0/")}" else key
        return usage.copy(
            launchCounts = usage.launchCounts.entries.groupBy({ moved(it.key) }, { it.value })
                .mapValues { (_, counts) -> counts.max() },
            recentApps = usage.recentApps.entries.groupBy({ moved(it.key) }, { it.value })
                .mapValues { (_, times) -> times.max() },
            pinnedSearches = SearchPins.onOwnUser(usage.pinnedSearches, ownSerial)
        )
    }

    // The backup's usage merged into the store's, never replacing it: a
    // count is the larger of the two, an app's last opening the later, and
    // the searches this phone already has stay first. Restoring the same
    // file twice changes nothing more. Entries `drop` picks (the private
    // space's, and the hidden apps' while Keep hidden apps out of history is
    // on, #105) are left out, as are the searches when `searches` is off
    // (the restored settings keep no search history).
    fun merge(
        values: MutablePreferences,
        usage: BackupUsage,
        searches: Boolean,
        drop: (String) -> Boolean
    ) {
        fun valid(key: String) = key.isNotBlank() && !key.contains('\n') && !drop(key)
        val held = read(values)

        val counts = held.launchCounts.toMutableMap()
        usage.launchCounts.forEach { (key, count) ->
            if (count > 0 && valid(key)) counts[key] = maxOf(counts[key] ?: 0, count)
        }
        if (counts.isNotEmpty()) values[UsageKeys.launchCounts] = counts.map { (key, count) -> "$key=$count" }.toSet()

        val recents = held.recentApps.toMutableMap()
        usage.recentApps.forEach { (key, at) ->
            if (at > 0 && valid(key)) recents[key] = maxOf(recents[key] ?: 0L, at)
        }
        if (recents.isNotEmpty()) {
            values[UsageKeys.recentLaunches] = recents.entries
                .sortedByDescending { it.value }
                .take(LauncherPreferences.RECENT_LAUNCHES_MAX)
                .map { "${it.key}=${it.value}" }
                .toSet()
        }

        if (searches) {
            val merged = (held.recentSearches + usage.recentSearches.map { it.trim() })
                .filter { it.isNotEmpty() && !it.contains('\n') }
                .distinctBy { it.lowercase() }
                .take(LauncherPreferences.MAX_RECENT_SEARCHES)
            if (merged.isNotEmpty()) values[UsageKeys.searchRecents] = merged.joinToString("\n")
        }

        // Pinned results (#119) are the user's own choice, not history: they
        // come back whatever Search history says, after this phone's own. A
        // shortcut pin in a profile `drop` leaves out (the private space's)
        // stays out, as such a row is never pinned there either.
        val pins = SearchPins.merged(
            held.pinnedSearches,
            usage.pinnedSearches.filterNot {
                it.type == SearchPin.Kind.SHORTCUT && drop("${it.userSerial}/${it.packageName}/")
            }
        )
        if (pins != held.pinnedSearches) values[UsageKeys.searchPins] = SearchPins.encode(pins)
    }
}

// The export's Include usage data tick, off unless it was turned on. An
// export option of this phone's, not a setting: no backup file carries it.
//
// Kept in the usage store beside the history it exports
// (UsageKeys.includeUsage), so Android's cloud backup and device transfer
// take it along with that history, and it is read off the main thread, as
// DataStore reads. It is not a usage kind, so no Clear empties it.
// LauncherPrefs has no room left for a field (a JVM method takes at most
// 255 arguments). A store without the key reads as off, today's behaviour.
object BackupOptions {
    const val DEFAULT_INCLUDE_USAGE = false

    // Where the tick was first kept, a SharedPreferences file that no backup
    // took: moved into the usage store on its first read
    // (supernovaUsageStore's migrations), under the same key name.
    const val LEGACY_FILE = "supernova_backup_options"
    const val KEY_INCLUDE_USAGE = "include_usage"

    // The tick as the usage store holds it: missing reads as the default.
    fun includeUsage(values: Preferences): Boolean =
        values[UsageKeys.includeUsage] ?: DEFAULT_INCLUDE_USAGE
}
