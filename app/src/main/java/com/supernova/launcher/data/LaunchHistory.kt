package com.supernova.launcher.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences

// How many times each app was opened from the launcher on each of the last
// 14 days (#131), for the feed's Your week card and the Recently used
// drawer order's Today / This week / Earlier sections. The launcher's own
// count of its own launches: no usage-stats permission, and launches made
// from other apps or notifications aren't seen.
//
// Kept in the usage store beside the launch counts and written in the same
// edit, one entry per app: "userSerial/pkg/cls=day:count,day:count", days
// since 1970 in the phone's own time zone. A day older than the window
// drops out on the next launch. Today's count for the pause before opening
// (#123, DailyLaunches) stays where it was: that key holds one day only and
// older stores already have it.
//
// Device-only, like the rest of that store: cleared with the launch counts,
// forgotten for an app the way they are (Keep hidden apps out of history,
// the private space, Clean up leftovers), and in the launcher's backup file
// only inside Include usage data's optional block (#111).
internal object LaunchHistory {

    // The days kept: this week and the one before it.
    const val DAYS = 14

    // The oldest day still kept on `today`.
    fun firstDay(today: Long): Long = today - (DAYS - 1)

    // App key to day to opens, within the window ending `today`. A store
    // without the key (one from before it) reads as none; an entry that
    // doesn't read is skipped.
    fun read(values: Preferences, today: Long): Map<String, Map<Long, Int>> =
        decode(values[UsageKeys.launchDays].orEmpty(), today)

    fun decode(entries: Set<String>, today: Long): Map<String, Map<Long, Int>> {
        val first = firstDay(today)
        val result = HashMap<String, Map<Long, Int>>()
        entries.forEach { entry ->
            val key = entry.substringBeforeLast('=', "")
            if (key.isEmpty()) return@forEach
            val days = decodeDays(entry.substringAfterLast('='), first, today)
            if (days.isNotEmpty()) result[key] = days
        }
        return result
    }

    private fun decodeDays(text: String, first: Long, today: Long): Map<Long, Int> {
        val days = HashMap<Long, Int>()
        text.split(',').forEach { part ->
            val day = part.substringBefore(':', "").toLongOrNull() ?: return@forEach
            val count = part.substringAfter(':', "").toIntOrNull() ?: return@forEach
            if (day in first..today && count > 0) days[day] = (days[day] ?: 0) + count
        }
        return days
    }

    fun encode(history: Map<String, Map<Long, Int>>): Set<String> =
        history.filterValues { days -> days.any { it.value > 0 } }
            .map { (key, days) ->
                key + "=" + days.filterValues { it > 0 }.toSortedMap()
                    .entries.joinToString(",") { "${it.key}:${it.value}" }
            }
            .toSet()

    // One more open of `key` on `today`; days gone out of the window drop
    // out, for every app.
    fun record(values: MutablePreferences, key: String, today: Long) {
        val history = read(values, today).toMutableMap()
        val days = history[key].orEmpty().toMutableMap()
        days[today] = (days[today] ?: 0) + 1
        history[key] = days
        values[UsageKeys.launchDays] = encode(history)
    }

    // A history merged into the one held: each app's day keeps the larger
    // count, so the same file restored twice changes nothing more. Keys
    // `drop` picks stay out.
    fun merged(
        held: Map<String, Map<Long, Int>>,
        incoming: Map<String, Map<Long, Int>>,
        today: Long,
        drop: (String) -> Boolean
    ): Map<String, Map<Long, Int>> {
        val first = firstDay(today)
        val result = held.mapValues { it.value.toMutableMap() }.toMutableMap()
        incoming.forEach { (key, days) ->
            if (key.isBlank() || key.contains('\n') || key.contains('=') || drop(key)) return@forEach
            days.forEach { (day, count) ->
                if (day in first..today && count > 0) {
                    val kept = result.getOrPut(key) { HashMap() }
                    kept[day] = maxOf(kept[day] ?: 0, count)
                }
            }
        }
        return result.filterValues { it.isNotEmpty() }
    }

    // The day each app was last opened on, within the window: what the
    // Recently used order's sections go by.
    fun lastDays(history: Map<String, Map<Long, Int>>): Map<String, Long> =
        history.mapNotNull { (key, days) -> days.keys.maxOrNull()?.let { key to it } }.toMap()

    // The day (days since 1970 in `zone`) each recent app was last opened
    // on, from the recent apps' "key=epochMillis" entries: an app opened
    // before this history was kept, or since Clear launch counts took it,
    // has its day here. An entry that doesn't read is skipped.
    fun recentDays(entries: Set<String>, zone: java.time.ZoneId): Map<String, Long> {
        val result = HashMap<String, Long>()
        entries.forEach { entry ->
            val key = entry.substringBeforeLast('=', "")
            val at = entry.substringAfterLast('=', "").toLongOrNull()
            if (key.isEmpty() || at == null || at <= 0L) return@forEach
            val day = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toEpochDay()
            result[key] = maxOf(result[key] ?: day, day)
        }
        return result
    }

    // Cleared with the launch counts (Data and privacy).
    fun clear(values: MutablePreferences) {
        values.remove(UsageKeys.launchDays)
    }
}
