package com.supernova.launcher.feed

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import com.supernova.launcher.runLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Upcoming-events card: CalendarContract.Instances from now as many days
// ahead as Days ahead says (a week until changed), the soonest Events shown
// of them (five until changed), and - Hide declined invitations on - none
// the user said no to (#87). Only ever read; the card writes nothing. Behind
// the READ_CALENDAR runtime permission; without it the card renders an
// in-card grant state (NeedsPermission) instead of silently vanishing. A
// ContentObserver refreshes the list while shown; everything unregisters on
// hidden.
class CalendarCardSource(
    private val context: Context,
    private val scope: CoroutineScope,
    // The card's settings, read on each query.
    private val options: () -> Options = { Options() }
) : CardSource<CalendarCardSource.CalendarState> {

    // Days ahead, Events shown and Hide declined invitations; the defaults
    // are what the card always did.
    data class Options(val days: Int = 7, val events: Int = 5, val hideDeclined: Boolean = false)

    sealed class CalendarState {
        object NeedsPermission : CalendarState()
        data class Events(val events: List<Event>) : CalendarState()
    }

    // beginMs is for showing (an all-day event's date as a local day);
    // instanceBegin and instanceEnd are the occurrence as the calendar
    // stores it, which opening it asks for, so a repeating event opens on
    // the day shown rather than its first.
    data class Event(
        val eventId: Long,
        val title: String,
        val beginMs: Long,
        val allDay: Boolean,
        val instanceBegin: Long = 0L,
        val instanceEnd: Long = 0L
    )

    override val state = MutableStateFlow<CalendarState?>(null)

    private var shown = false
    private var observerRegistered = false
    private var queryJob: Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = requery()
    }

    private fun granted(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    override fun onShown() {
        if (shown) return
        shown = true
        if (!granted()) {
            state.value = CalendarState.NeedsPermission
            return
        }
        runLogged("watch calendar") {
            context.contentResolver.registerContentObserver(
                CalendarContract.Instances.CONTENT_URI, true, observer
            )
            observerRegistered = true
        }
        requery()
    }

    override fun onHidden() {
        if (!shown) return
        shown = false
        queryJob?.cancel()
        queryJob = null
        if (observerRegistered) {
            observerRegistered = false
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
        state.value = null
    }

    // Re-check after an in-card grant: the permission result arrives while
    // the feed is still open, so shown-state must be able to upgrade itself.
    fun refresh() {
        if (!shown) return
        if (!granted()) {
            state.value = CalendarState.NeedsPermission
            return
        }
        if (!observerRegistered) {
            runLogged("watch calendar") {
                context.contentResolver.registerContentObserver(
                    CalendarContract.Instances.CONTENT_URI, true, observer
                )
                observerRegistered = true
            }
        }
        requery()
    }

    private fun requery() {
        if (!shown) return
        queryJob?.cancel()
        queryJob = scope.launch {
            val events = withContext(Dispatchers.IO) { queryUpcoming() }
            if (shown) state.value = CalendarState.Events(events)
        }
    }

    private fun queryUpcoming(): List<Event> {
        val now = System.currentTimeMillis()
        val opts = options()
        val end = CalendarCardPick.windowEnd(now, opts.days)
        return runLogged("read calendar events") {
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.END,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS
            )
            // A day wider than the window at each side: an all-day event is
            // stored as its UTC day, which west of UTC ends while the local
            // day still has hours to go, and east of UTC begins after the
            // local day has. Each instance is then kept by when it ends and
            // begins here, so an all-day event a day past the window (whose
            // UTC midnight is inside it, west of UTC) stays off the card.
            CalendarContract.Instances.query(context.contentResolver, projection, now - DAY_MS, end + DAY_MS)
                ?.use { cursor ->
                    val instances = ArrayList<CalendarCardPick.Instance>()
                    while (cursor.moveToNext()) {
                        val allDay = cursor.getInt(3) != 0
                        val begin = cursor.getLong(2)
                        val finish = cursor.getLong(4)
                        val localBegin = if (allDay) utcDayToLocal(begin) else begin
                        val localEnd = if (allDay) utcDayToLocal(finish) else finish
                        if (localEnd <= now) continue
                        instances.add(
                            CalendarCardPick.Instance(
                                Event(
                                    eventId = cursor.getLong(0),
                                    title = cursor.getString(1).orEmpty(),
                                    beginMs = localBegin,
                                    allDay = allDay,
                                    instanceBegin = begin,
                                    instanceEnd = finish
                                ),
                                localEnd = localEnd,
                                // Null (no guests) reads as 0, no answer.
                                selfStatus = cursor.getInt(5)
                            )
                        )
                    }
                    CalendarCardPick.pick(instances, now, opts.events, opts.hideDeclined, until = end)
                }
        }.getOrNull().orEmpty()
    }

    // An all-day event's times are midnight UTC of its dates; the same date's
    // midnight here is what "Today" and the weekday are read from. Labelled
    // from the UTC time, west of UTC today's all-day event read as
    // yesterday's weekday and was gone by the evening, tomorrow's then
    // showing as today.
    private fun utcDayToLocal(utcMs: Long): Long =
        java.time.Instant.ofEpochMilli(utcMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
