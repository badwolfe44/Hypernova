package com.supernova.launcher.feed

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Which day a calendar time falls on, by calendar date in the phone's zone.
// Subtracting 24 hours instead went wrong around a clock change, when a day
// is 23 or 25 hours long (B153).
object CalendarDays {

    enum class Day { TODAY, TOMORROW, OTHER }

    fun dayOf(timeMs: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Day {
        val day = Instant.ofEpochMilli(timeMs).atZone(zone).toLocalDate()
        return when (day) {
            today -> Day.TODAY
            today.plusDays(1) -> Day.TOMORROW
            else -> Day.OTHER
        }
    }
}
