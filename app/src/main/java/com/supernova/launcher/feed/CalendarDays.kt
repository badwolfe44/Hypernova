package com.supernova.launcher.feed

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Which day a calendar time falls on, by calendar date in the phone's zone.
// Subtracting 24 hours instead went wrong around a clock change, when a day
// is 23 or 25 hours long (B153).
object CalendarDays {

    // LATER: more than a week away, which a longer Days ahead (#87) can
    // reach; its weekday alone would read as this week's, so it shows its
    // date too. Up to a week away a weekday is never two days at once.
    enum class Day { TODAY, TOMORROW, OTHER, LATER }

    // An all-day event's time is midnight UTC of its date; the same date's
    // midnight in the phone's zone is when it starts and ends here.
    fun utcDayToLocal(utcMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(utcMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

    fun dayOf(timeMs: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Day {
        val day = Instant.ofEpochMilli(timeMs).atZone(zone).toLocalDate()
        return when (day) {
            today -> Day.TODAY
            today.plusDays(1) -> Day.TOMORROW
            else -> if (day.isAfter(today.plusDays(7))) Day.LATER else Day.OTHER
        }
    }
}
