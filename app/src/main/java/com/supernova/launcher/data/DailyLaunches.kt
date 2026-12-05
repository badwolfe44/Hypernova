package com.supernova.launcher.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences

// How many times each app was opened from the launcher today (#123), for the
// pause before opening's "You've opened <app> N times today". The launcher's
// own count of its own launches: no usage-stats permission, and launches made
// from other apps or notifications aren't seen. Kept in the usage store
// beside the launch counts and written in the same edit, for one day only:
// the first launch on a new day starts the list again. Device-only, like the
// rest of that store: never in the launcher's backup file.
internal object DailyLaunches {

    // Today's opens of the app `key` ("userSerial/pkg/cls"); 0 when the list
    // is for another day, or there is none (a store from before it).
    fun count(values: Preferences, key: String, today: Long): Int {
        if (values[UsageKeys.launchesTodayDay] != today) return 0
        return values[UsageKeys.launchesToday].orEmpty()
            .firstOrNull { it.substringBeforeLast('=') == key }
            ?.substringAfterLast('=')?.toIntOrNull() ?: 0
    }

    // One more open of `key` today; a list kept for another day is dropped.
    fun record(values: MutablePreferences, key: String, today: Long) {
        val current = if (values[UsageKeys.launchesTodayDay] == today) {
            values[UsageKeys.launchesToday].orEmpty()
        } else {
            emptySet()
        }
        val existing = current.firstOrNull { it.substringBeforeLast('=') == key }
        val count = existing?.substringAfterLast('=')?.toIntOrNull() ?: 0
        values[UsageKeys.launchesToday] = (current - setOfNotNull(existing)) + "$key=${count + 1}"
        values[UsageKeys.launchesTodayDay] = today
    }

    // Cleared with the launch counts (Data and privacy).
    fun clear(values: MutablePreferences) {
        values.remove(UsageKeys.launchesToday)
        values.remove(UsageKeys.launchesTodayDay)
    }
}
