package com.supernova.launcher.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.supernova.launcher.runLogged

// Upcoming events whose title holds the query, for the async tier: the next
// month's instances from the calendar provider, soonest first. Runs only with
// READ_CALENDAR granted; the enable pref is enforced by the orchestrator's
// flag map. Nothing is cached or written anywhere.
class CalendarSearchProvider(private val context: Context) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val pattern = likePattern(query) ?: return emptyList()
        if (!granted()) return emptyList()
        val now = System.currentTimeMillis()
        // A day wider at the front, each instance then kept by when it ends
        // here, as the feed card does: an all-day event is stored as its UTC
        // day, which west of UTC is over while the local day still runs, so
        // today's dropped out after UTC midnight and yesterday's came in (B16).
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath((now - DAY_MS).toString())
            .appendPath((now + WINDOW_MS).toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.END
        )
        val found = ArrayList<SearchResult>()
        runLogged("search calendar") {
            context.contentResolver.query(
                // Only calendars shown in the calendar app: a hidden one's
                // events stayed out of the feed card but came up here (B17).
                uri, projection,
                "${CalendarContract.Instances.VISIBLE} = 1 AND ${CalendarContract.Instances.TITLE} LIKE ?",
                arrayOf(pattern),
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                // The soonest occurrence of each event only: a daily one
                // filled every slot with copies of itself (B68).
                val seen = HashSet<Long>()
                while (cursor.moveToNext() && found.size < MAX_RESULTS) {
                    val title = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val allDay = cursor.getInt(3) != 0
                    val end = cursor.getLong(4)
                    val localEnd = if (allDay) com.supernova.launcher.feed.CalendarDays.utcDayToLocal(end) else end
                    if (localEnd <= now) continue
                    if (!seen.add(cursor.getLong(0))) continue
                    found += SearchResult.Event(
                        eventId = cursor.getLong(0), title = title, beginMs = cursor.getLong(2),
                        allDay = cursor.getInt(3) != 0
                    )
                }
            }
        }
        return found
    }

    private fun granted(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ID = "calendar"

        // As many as the search window has room for under the apps.
        const val MAX_RESULTS = 3
        private const val MIN_QUERY = 2
        private const val WINDOW_MS = 30L * 24 * 60 * 60 * 1000
        private const val DAY_MS = 24L * 60 * 60 * 1000

        // A LIKE pattern for a title holding the query, or null when there is
        // nothing to look for: too short, or only the characters LIKE treats
        // as its own (% and _), which are dropped so they match as themselves
        // would not.
        fun likePattern(query: String): String? {
            val text = query.trim().replace("%", "").replace("_", "")
            return if (text.length < MIN_QUERY) null else "%$text%"
        }
    }
}
