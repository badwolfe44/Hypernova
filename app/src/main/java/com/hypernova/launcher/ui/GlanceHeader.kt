package com.hypernova.launcher.ui

import android.text.format.DateUtils
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.feed.CalendarCardSource
import com.hypernova.launcher.ui.theme.StyleConfig

// Home screen's At a glance header (#128): a band at the top of the home
// screen with the date, the next calendar event, the next alarm, the battery
// while charging and the song playing. Everything it shows is read on the
// phone; nothing is fetched and nothing is written.
//
// It takes a band of its own above the grid, as a search bar at the top
// does: the workspace's top edge moves down by the band's height, so every
// page keeps its rows and nothing is drawn under it. Overlaying it on the
// first row would hide whatever is placed there.
//
// The switch and the hours are kept in the style settings (StyleConfig), as
// LauncherPrefs has no room for another field (a JVM method takes at most
// 255 arguments); they go in backups with them.
object GlanceHeader {

    const val HOURS_MIN = 1
    const val HOURS_MAX = 24

    // The date's and the details' text sizes, in sp, and the band's padding.
    const val DATE_SP = 22f
    const val DETAIL_SP = 14f
    private const val LINE_SPACING = 1.35f
    private const val PAD_TOP_DP = 8
    private const val PAD_BOTTOM_DP = 6

    fun enabled(styleConfig: String): Boolean = StyleConfig.decode(styleConfig).glanceHeader

    fun enabled(prefs: LauncherPrefs): Boolean = enabled(prefs.styleConfig)

    fun hours(styleConfig: String): Int =
        StyleConfig.decode(styleConfig).glanceEventHours.coerceIn(HOURS_MIN, HOURS_MAX)

    fun hours(prefs: LauncherPrefs): Int = hours(prefs.styleConfig)

    // The switch set, the rest of the style settings kept.
    fun into(styleConfig: String, on: Boolean): String =
        StyleConfig.decode(styleConfig).copy(glanceHeader = on).encode()

    fun hoursInto(styleConfig: String, hours: Int): String =
        StyleConfig.decode(styleConfig).copy(glanceEventHours = hours.coerceIn(HOURS_MIN, HOURS_MAX)).encode()

    // The event the header shows: the first timed event that starts within
    // the next [hours], or one already under way (the one ending first)
    // until then. One under way gives way to the next only when that starts
    // before it ends: a long block (a working day, a trip) would otherwise
    // hide every meeting inside it. All-day events fill a day rather than
    // come up in it, so they are left to the calendar card.
    fun nextEvent(events: List<CalendarCardSource.Event>, now: Long, hours: Int): CalendarCardSource.Event? {
        val until = now + hours.coerceIn(HOURS_MIN, HOURS_MAX) * HOUR_MS
        val timed = events.filter { !it.allDay && (it.instanceEnd <= 0L || it.instanceEnd > now) }
        val upcoming = timed.filter { it.beginMs > now && it.beginMs < until }.minByOrNull { it.beginMs }
        val running = timed.filter { it.beginMs <= now }.minByOrNull(::endOf)
        return when {
            running == null -> upcoming
            upcoming == null -> running
            upcoming.beginMs < endOf(running) -> upcoming
            else -> running
        }
    }

    // An occurrence with no end read is taken as lasting.
    private fun endOf(event: CalendarCardSource.Event): Long =
        if (event.instanceEnd > 0L) event.instanceEnd else Long.MAX_VALUE

    // The battery's percentage while it is plugged in, else null, from the
    // sticky ACTION_BATTERY_CHANGED's level, scale and plugged extras.
    fun chargingPercent(level: Int, scale: Int, plugged: Int): Int? {
        if (plugged <= 0 || level < 0 || scale <= 0) return null
        return (level * 100 / scale).coerceIn(0, 100)
    }

    // What the song line says: the title and the artist, or whichever the
    // player gave; null when it gave neither or is not playing.
    fun songText(title: String, artist: String, playing: Boolean, separator: String = " · "): String? {
        if (!playing) return null
        val parts = listOf(title.trim(), artist.trim()).filter { it.isNotEmpty() }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(separator)
    }

    // The band's height: its two lines at the user's font scale, and its
    // padding. Worked out when the home screen's chrome is placed rather
    // than as the lines change, so the workspace is placed once.
    // [measuredLines] is what the two lines take in the label font, measured
    // with today's date (GlanceHeaderView.linesHeight): a taller font, or a
    // language whose script falls back to a taller one, gets the room it
    // needs rather than having the details line cut off.
    fun heightPx(density: Float, fontScale: Float, measuredLines: Int = 0): Int {
        val lines = maxOf((DATE_SP + DETAIL_SP) * LINE_SPACING * density * fontScale, measuredLines.toFloat())
        return (lines + (PAD_TOP_DP + PAD_BOTTOM_DP) * density).toInt()
    }

    // What the date line shows: the weekday and the date, without the year.
    const val DATE_FLAGS =
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_NO_YEAR

    // Where the band sits, and where the workspace then starts: under the
    // status bar, or under a search bar at the top (whose own gap to the
    // grid it keeps): [barPagerTop] is where that bar would start the grid,
    // null with no bar at the top.
    class Place(val top: Int, val pagerTop: Int)

    fun place(statusInset: Int, barPagerTop: Int?, height: Int): Place {
        val top = barPagerTop ?: statusInset
        return Place(top, top + height)
    }

    // The details line's widths. The short items (the alarm, the battery)
    // keep their own; the long ones (the event, the song) share what is
    // left, each taking no more than it needs, so one that needs little
    // leaves the rest to the other, and both are cut short only when the
    // line is full.
    fun fitWidths(natural: List<Int>, flexible: List<Boolean>, available: Int): List<Int> {
        val widths = natural.toMutableList()
        var room = available - natural.indices.filterNot { flexible[it] }.sumOf { natural[it] }
        val open = natural.indices.filter { flexible[it] }.sortedBy { natural[it] }.toMutableList()
        while (open.isNotEmpty()) {
            val share = room.coerceAtLeast(0) / open.size
            val index = open.removeAt(0)
            widths[index] = minOf(natural[index], share)
            room -= widths[index]
        }
        return widths
    }

    // The padding the band draws its lines in.
    fun padTopPx(density: Float): Int = (PAD_TOP_DP * density).toInt()

    fun padBottomPx(density: Float): Int = (PAD_BOTTOM_DP * density).toInt()

    private const val HOUR_MS = 60L * 60 * 1000
}
