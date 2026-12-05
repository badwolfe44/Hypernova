package com.supernova.launcher.feed

import android.provider.CalendarContract

// Which of the calendar's instances the feed's card shows (#87): those not
// yet over, soonest first, as many as Events shown says, and - with Hide
// declined invitations on - none the user said no to. Kept apart from the
// provider query so it can be tested without a phone.
object CalendarCardPick {

    // One occurrence as read: the event to show, when it ends here, and the
    // user's own answer to its invitation (SELF_ATTENDEE_STATUS; 0, none,
    // for an event with no guests).
    data class Instance(
        val event: CalendarCardSource.Event,
        val localEnd: Long,
        val selfStatus: Int
    )

    private const val DAY_MS = 24L * 60 * 60 * 1000

    // How far ahead the query looks, for Days ahead; a week until changed.
    fun windowMs(days: Int): Long =
        days.coerceIn(1, com.supernova.launcher.data.Pref.FEED_CALENDAR_DAYS_MAX) * DAY_MS

    fun pick(instances: List<Instance>, now: Long, maxEvents: Int, hideDeclined: Boolean): List<CalendarCardSource.Event> =
        instances.asSequence()
            .filter { it.localEnd > now }
            .filterNot { hideDeclined && it.selfStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED }
            .map { it.event }
            .sortedBy { it.beginMs }
            .take(maxEvents.coerceIn(1, com.supernova.launcher.data.Pref.FEED_CALENDAR_EVENTS_MAX))
            .toList()
}
