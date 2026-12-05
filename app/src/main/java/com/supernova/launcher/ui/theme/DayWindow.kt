package com.supernova.launcher.ui.theme

// A daily window in minutes since midnight, [start, end), as the theme
// schedule keeps it: an end before the start wraps past midnight, and a
// start equal to the end is the whole day.
object DayWindow {
    fun contains(minute: Int, start: Int, end: Int): Boolean = when {
        start == end -> true
        start < end -> minute in start until end
        else -> minute >= start || minute < end
    }

    // How long from now (minute, second) until the window next starts or
    // ends, two seconds past it so a check then lands on the far side. The
    // theme schedule's and Greyscale icons' (#121) re-checks wait this long.
    fun untilNextEdgeMs(minute: Int, second: Int, start: Int, end: Int): Long {
        fun minutesUntil(target: Int): Int = ((target - minute) % DAY + DAY) % DAY
        val until = listOf(minutesUntil(start), minutesUntil(end))
            .map { if (it == 0) DAY else it }
            .min()
        return until * MINUTE_MS - second * SECOND_MS + LATE_MS
    }

    private const val DAY = 1440
    private const val MINUTE_MS = 60_000L
    private const val SECOND_MS = 1000L
    private const val LATE_MS = 2_000L
}
