package com.supernova.launcher.search

import android.content.ContentResolver
import android.provider.CalendarContract
import com.supernova.launcher.data.SettingEnumSerializer
import com.supernova.launcher.runLogged

// How far ahead calendar search looks. A month is the window it always had.
@kotlinx.serialization.Serializable(with = CalendarSearchRange.Names::class)
enum class CalendarSearchRange(val days: Int) {
    WEEK(7),
    MONTH(30),
    THREE_MONTHS(90),
    YEAR(365);

    val windowMs: Long get() = days * CalendarSearchOptions.DAY_MS

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<CalendarSearchRange>("CalendarSearchRange", entries, MONTH)
}

// The phone's calendars as calendar search lists them, and which of them it
// leaves out. A calendar is kept by its account and name rather than its row
// id: ids are the phone's own, so a backup restored on another phone would
// leave out whatever calendars happened to get the same numbers there. Only
// ever read from the calendar provider, never written.
object CalendarSearchOptions {

    const val DAY_MS = 24L * 60 * 60 * 1000

    // nth: 1, or 2 and up for a later calendar with the same account and
    // name as one before it (see numbered).
    class Calendar(val id: Long, val key: String, val name: String, val account: String, val nth: Int = 1)

    // A calendar's stored name: its account and its name together.
    fun key(accountType: String?, accountName: String?, displayName: String?): String =
        "${accountType.orEmpty()}|${accountName.orEmpty()}|${displayName.orEmpty()}"

    // The keys for calendars in the order they were read, with each one's
    // number: two calendars with the same account and name (two subscribed
    // ones both called "Family") would share a key, and one tick would
    // leave out both. The first keeps the plain key; a second gets "#2" on
    // the end, a third "#3", so each can be left out on its own.
    fun numbered(keys: List<String>): List<Pair<String, Int>> {
        val seen = HashMap<String, Int>()
        return keys.map { base ->
            val nth = (seen[base] ?: 0) + 1
            seen[base] = nth
            (if (nth == 1) base else "$base#$nth") to nth
        }
    }

    // One line of the settings checklist. missing: a key the settings leave
    // out that matches no calendar on the phone now (its account signed out,
    // the calendar renamed, or a backup from another phone), listed so the
    // user can see it and tick it to let it go.
    class Entry(val key: String, val name: String, val account: String, val nth: Int, val missing: Boolean)

    // The checklist: the phone's calendars, then the stored keys none of them
    // match, named from the key itself.
    fun checklist(calendars: List<Calendar>, excluded: Set<String>): List<Entry> {
        val present = calendars.map { Entry(it.key, it.name, it.account, it.nth, missing = false) }
        val keys = calendars.map { it.key }.toSet()
        val missing = excluded.filterNot { it in keys }.sorted().map { key ->
            val parts = key.split('|', limit = 3)
            val account = parts.getOrElse(1) { "" }
            val name = parts.getOrElse(2) { "" }.takeIf { it.isNotBlank() } ?: account
            Entry(key, name, account, nth = 1, missing = true)
        }
        return present + missing
    }

    // The ids of the calendars left out, for the search's query.
    fun excludedIds(calendars: List<Calendar>, excluded: Set<String>): Set<Long> =
        if (excluded.isEmpty()) emptySet() else calendars.filter { it.key in excluded }.map { it.id }.toSet()

    // The search's extra condition keeping those calendars out, or null when
    // none are. Ids are numbers from the provider, so they go in as they are.
    fun exclusionClause(ids: Collection<Long>): String? =
        if (ids.isEmpty()) {
            null
        } else {
            "${CalendarContract.Instances.CALENDAR_ID} NOT IN (${ids.sorted().joinToString(",")})"
        }

    // The set to store after the checklist: the calendars it listed go in or
    // out by their ticks, and ones it didn't list (an account signed out for
    // now) stay as they were.
    fun excludedAfter(stored: Set<String>, listed: List<String>, ticked: Set<String>): Set<String> =
        (stored - listed.toSet()) + listed.filterNot { it in ticked }

    // The calendars shown in the calendar app (search leaves the hidden ones
    // out anyway), by account then name, and by row id among calendars that
    // share both, so their numbers stay put from one read to the next.
    fun read(resolver: ContentResolver): List<Calendar> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME
        )
        val found = ArrayList<Calendar>()
        val bases = ArrayList<String>()
        runLogged("read calendars") {
            resolver.query(
                CalendarContract.Calendars.CONTENT_URI, projection,
                "${CalendarContract.Calendars.VISIBLE} = 1", null,
                "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC, " +
                    "${CalendarContract.Calendars._ID} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val account = cursor.getString(2).orEmpty()
                    val name = cursor.getString(3)?.takeIf { it.isNotBlank() } ?: account
                    found += Calendar(id = cursor.getLong(0), key = "", name = name, account = account)
                    bases += key(cursor.getString(1), cursor.getString(2), cursor.getString(3))
                }
            }
        }
        return found.zip(numbered(bases)) { calendar, (key, nth) ->
            Calendar(calendar.id, key, calendar.name, calendar.account, nth)
        }
    }
}
