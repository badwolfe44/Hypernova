package com.hypernova.launcher.feed

import android.provider.CalendarContract
import java.time.Instant
import java.time.ZoneId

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

    // Where the card's look-ahead ends, for Days ahead (a week until
    // changed): the same clock time that many calendar days on in the
    // phone's zone, so a clock change in between neither shortens nor
    // stretches it past the last day.
    fun windowEnd(now: Long, days: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone)
            .plusDays(days.coerceIn(1, com.hypernova.launcher.data.Pref.FEED_CALENDAR_DAYS_MAX).toLong())
            .toInstant().toEpochMilli()

    // Kept are instances that begin, as shown here, before the window's end
    // (until). The provider matches an all-day event by its UTC day, so
    // west of UTC it hands over one whose local date is a day past the
    // window, and east of UTC it needs a wider query to give the last day's.
    fun pick(
        instances: List<Instance>,
        now: Long,
        maxEvents: Int,
        hideDeclined: Boolean,
        until: Long = Long.MAX_VALUE
    ): List<CalendarCardSource.Event> =
        instances.asSequence()
            .filter { it.localEnd > now }
            .filter { it.event.beginMs < until }
            .filterNot { hideDeclined && it.selfStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED }
            .map { it.event }
            .sortedBy { it.beginMs }
            .take(maxEvents.coerceIn(1, com.hypernova.launcher.data.Pref.FEED_CALENDAR_EVENTS_MAX))
            .toList()
}
