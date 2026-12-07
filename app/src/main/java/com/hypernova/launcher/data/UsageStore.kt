package com.hypernova.launcher.data

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

// Usage data in a file of its own. Launch counts and recents are written on
// every app launch, the dock page on every dock swipe, and a store write
// rewrites its whole file: kept in the main store, each of those rewrote the
// home screen layout and its inline icons, and re-emitted every setting.
//
// Device-local, like the gate flags left in the main store: not part of
// LauncherPrefs, never in the launcher's backup file, untouched by a reset.
// Android's own backup and device transfer do take it, as a file.
//
// An unreadable file starts again empty rather than throwing on every read,
// which crashed the launcher at each start: these are only counters and
// recents, so losing them is the right recovery.
val Context.hypernovaUsageStore by preferencesDataStore(
    name = "hypernova_usage",
    corruptionHandler = ReplaceFileCorruptionHandler { failure ->
        com.hypernova.launcher.Diagnostics.caught("read the usage store; starting it again empty", failure)
        emptyPreferences()
    },
    produceMigrations = { context ->
        listOf(
            UsageMigration { context.hypernovaStore },
            // Keep hidden apps out of history, from its first home (#105).
            SharedPreferencesMigration(
                context, UsagePrivacy.LEGACY_FILE, setOf(UsagePrivacy.KEY_KEEP_HIDDEN_OUT)
            ),
            // Backup's Include usage data, from its first home (#111).
            SharedPreferencesMigration(
                context, BackupOptions.LEGACY_FILE, setOf(BackupOptions.KEY_INCLUDE_USAGE)
            )
        )
    }
)

object UsageKeys {
    // "userSerial/pkg/cls=count" entries, for most-used sort.
    val launchCounts: Preferences.Key<Set<String>> = stringSetPreferencesKey("launch_counts")

    // "key=epochMillis" for the most recently opened apps (the drawer's
    // recents row).
    val recentLaunches: Preferences.Key<Set<String>> = stringSetPreferencesKey("recent_launches")

    // The last shown dock page for dockRememberPosition. Positional state,
    // not configuration.
    val dockPageState: Preferences.Key<Int> = intPreferencesKey("dock_page_state")

    // Recent search queries, newest first, '\n'-joined (a string set would
    // lose recency order).
    val searchRecents: Preferences.Key<String> = stringPreferencesKey("search_recents")

    // Data and privacy's Keep hidden apps out of history (#105), beside the
    // history it governs. Not a usage kind, so no Clear takes it; never in
    // the main store, so not in `all`.
    val keepHiddenOut: Preferences.Key<Boolean> = booleanPreferencesKey(UsagePrivacy.KEY_KEEP_HIDDEN_OUT)

    // Backup's Include usage data (#111), beside the history an export
    // carries. Not a usage kind, so no Clear takes it; never in the main
    // store, so not in `all`.
    val includeUsage: Preferences.Key<Boolean> = booleanPreferencesKey(BackupOptions.KEY_INCLUDE_USAGE)

    // App drawer's Require unlock to show hidden apps (#117), beside Keep
    // hidden apps out of history. Not a usage kind, so no Clear takes it;
    // never in the main store, so not in `all`.
    val hiddenAppsLock: Preferences.Key<Boolean> = booleanPreferencesKey(HiddenAppsLock.KEY_REQUIRE_UNLOCK)

    // Pinned search results (#119), as SearchPins encodes them. The user's
    // own choice, not history: not a usage kind, so no Clear takes it; never
    // in the main store, so not in `all`.
    val searchPins: Preferences.Key<String> = stringPreferencesKey("search_pins")

    // Today's launches (#123, DailyLaunches), for the pause before opening's
    // "opened N times today": "key=count" entries, and the day they are for
    // (days since 1970, the phone's own time zone). History like the launch
    // counts, cleared with them; never in the main store, so not in `all`.
    val launchesToday: Preferences.Key<Set<String>> = stringSetPreferencesKey("launches_today")
    val launchesTodayDay: Preferences.Key<Long> = longPreferencesKey("launches_today_day")

    // Opens per app per day for the last 14 days (#131, LaunchHistory), for
    // the feed's Your week card and the Recently used order's sections:
    // "key=day:count,day:count" entries. History like the launch counts,
    // cleared with them; never in the main store, so not in `all`.
    val launchDays: Preferences.Key<Set<String>> = stringSetPreferencesKey("launch_days")

    val all: List<Preferences.Key<*>> = listOf(launchCounts, recentLaunches, dockPageState, searchRecents)
}

// An install from before the split holds these keys in the main store: they
// move across on the first read, and leave the main store once they have
// landed. A key this store already holds is the newer one and is kept.
internal class UsageMigration(
    private val mainStore: () -> DataStore<Preferences>
) : DataMigration<Preferences> {

    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val main = mainStore().data.first()
        return UsageKeys.all.any { it in main }
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val main = mainStore().data.first()
        val moved = currentData.toMutablePreferences()
        UsageKeys.all.forEach { moved.takeFrom(main, it) }
        return moved
    }

    override suspend fun cleanUp() {
        mainStore().edit { main -> UsageKeys.all.forEach { main.remove(it) } }
    }

    private fun <T> MutablePreferences.takeFrom(source: Preferences, key: Preferences.Key<T>) {
        val value = source[key] ?: return
        if (key !in this) this[key] = value
    }
}
