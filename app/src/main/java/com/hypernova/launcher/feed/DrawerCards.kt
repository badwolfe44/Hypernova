package com.hypernova.launcher.feed

import java.util.Calendar

// Which custom cards show in the app drawer right now: those switched on
// whose "Show in app drawer" schedule holds (Nova's drawer cards, with the
// day/time condition only). The feed reads its own schedule the same way
// ("Show in the feed at set times"). Pure, so the clock comes in as
// arguments.
object DrawerCards {

    const val MINUTES_PER_DAY = 24 * 60

    // In the drawer now, in the feed's stored order.
    fun shownNow(cards: List<FeedCard>, isoDay: Int, minute: Int): List<FeedCard> =
        cards.filter { card -> card.enabled && card.drawerSchedule?.let { holds(it, isoDay, minute) } == true }

    // A window that runs past midnight belongs to the day it began on: a
    // Friday 22:00-02:00 window still holds at 01:00 on Saturday, and not at
    // 01:00 on Friday.
    fun holds(schedule: DrawerSchedule, isoDay: Int, minute: Int): Boolean {
        val start = schedule.startMinute.coerceIn(0, MINUTES_PER_DAY - 1)
        val end = schedule.endMinute.coerceIn(0, MINUTES_PER_DAY - 1)
        val days = schedule.days.filter { it in 1..7 }
        fun on(day: Int) = days.isEmpty() || day in days
        return when {
            start == end -> on(isoDay)
            start < end -> on(isoDay) && minute in start until end
            minute >= start -> on(isoDay)
            minute < end -> on(previousDay(isoDay))
            else -> false
        }
    }

    // Minutes until the next start or end of any shown-in-drawer schedule,
    // so an open drawer can be refreshed just then; null when none has one.
    fun minutesToNextBoundary(cards: List<FeedCard>, minute: Int): Int? =
        nextBoundary(cards.filter { it.enabled }.mapNotNull { it.drawerSchedule }, minute)

    // In the feed now: a card with no feed schedule always is, one with a
    // schedule only while it holds. Switched off is the feed's to decide
    // (FeedOrder.layout), so it passes through here as it was.
    fun inFeedNow(cards: List<FeedCard>, isoDay: Int, minute: Int): List<FeedCard> =
        cards.filter { card -> card.feedSchedule?.let { holds(it, isoDay, minute) } ?: true }

    // Minutes until the next start or end of any feed schedule, so an open
    // feed can be refreshed just then; null when no card has one.
    fun minutesToNextFeedBoundary(cards: List<FeedCard>, minute: Int): Int? =
        nextBoundary(cards.filter { it.enabled }.mapNotNull { it.feedSchedule }, minute)

    private fun nextBoundary(schedules: List<DrawerSchedule>, minute: Int): Int? =
        schedules.asSequence()
            .flatMap { sequenceOf(it.startMinute, it.endMinute, 0) }
            .map { boundary ->
                // Midnight too: a day's schedule may begin or end with it.
                (boundary - minute).mod(MINUTES_PER_DAY).let { if (it == 0) MINUTES_PER_DAY else it }
            }
            .minOrNull()

    fun previousDay(isoDay: Int): Int = if (isoDay <= 1) 7 else isoDay - 1

    // The clock as the schedules read it: ISO day and minute of the day.
    fun now(calendar: Calendar = Calendar.getInstance()): Pair<Int, Int> {
        val isoDay = when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
        return isoDay to calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
    }
}
