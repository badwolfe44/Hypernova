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

    class Calendar(val id: Long, val key: String, val name: String, val account: String)

    // A calendar's stored name: its account and its name together.
    fun key(accountType: String?, accountName: String?, displayName: String?): String =
        "${accountType.orEmpty()}|${accountName.orEmpty()}|${displayName.orEmpty()}"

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
    // out anyway), by account then name.
    fun read(resolver: ContentResolver): List<Calendar> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME
        )
        val found = ArrayList<Calendar>()
        runLogged("read calendars") {
            resolver.query(
                CalendarContract.Calendars.CONTENT_URI, projection,
                "${CalendarContract.Calendars.VISIBLE} = 1", null,
                "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val account = cursor.getString(2).orEmpty()
                    val name = cursor.getString(3)?.takeIf { it.isNotBlank() } ?: account
                    found += Calendar(
                        id = cursor.getLong(0),
                        key = key(cursor.getString(1), cursor.getString(2), cursor.getString(3)),
                        name = name,
                        account = account
                    )
                }
            }
        }
        return found
    }
}
