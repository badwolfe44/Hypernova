package com.hypernova.launcher.feed

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// A countdowns card: dates the user typed in, each shown as how far off it
// is ("In 12 days", "Tomorrow", "Today"), the soonest first. Nothing is read
// from the phone's calendar and nothing goes online. A one-off date leaves
// the card once its day is over; a yearly one (a birthday, an anniversary)
// comes round again. Pure, so the day comes in as an argument; the feed
// asks again at midnight (minutesToNextDay).
object CardCountdowns {

    // How many dates one card holds.
    const val MAX = 8

    // One date as the card shows it: the countdown, the day it next falls
    // on, and how many days off that is (0 is today).
    data class Upcoming(val countdown: CardCountdown, val date: LocalDate, val days: Long)

    fun isCountdowns(card: FeedCard): Boolean = FeaturedType.fromName(card.featuredType) == FeaturedType.COUNTDOWNS

    // The stored day, or null for one a backup or a hand edit left unreadable.
    fun date(countdown: CardCountdown): LocalDate? =
        runCatching { LocalDate.parse(countdown.date.trim()) }.getOrNull()

    // The stored time of day, or null for none (or one out of range).
    fun minute(countdown: CardCountdown): Int? = countdown.minute?.takeIf { it in 0 until DrawerCards.MINUTES_PER_DAY }

    // The day it next falls on, today counting: a one-off date is its own
    // day, past or not. A yearly one is its day this year, or next year's
    // once this year's is gone; before its first time it is that first
    // time. 29 February falls on the 28th in other years.
    fun nextDate(countdown: CardCountdown, today: LocalDate): LocalDate? {
        val date = date(countdown) ?: return null
        if (!countdown.yearly || !date.isBefore(today)) return date
        val thisYear = date.withYear(today.year)
        return if (thisYear.isBefore(today)) date.withYear(today.year + 1) else thisYear
    }

    // A one-off date whose day is over: the card no longer shows it, so it
    // holds no place on the card either (an unreadable day is not "over").
    fun isOver(countdown: CardCountdown, today: LocalDate): Boolean =
        !countdown.yearly && date(countdown)?.isBefore(today) == true

    // The dates still on the card: those whose day is over dropped, the
    // rest as they are. What is counted against MAX and in summaries, and
    // what a save from the card or the editor keeps.
    fun current(countdowns: List<CardCountdown>, today: LocalDate): List<CardCountdown> =
        countdowns.filterNot { isOver(it, today) }

    // What the card shows: today's and later dates, the soonest first (on
    // one day, an all-day date before a timed one, then by time, then by
    // title). A one-off date whose day is over is left out.
    fun upcoming(countdowns: List<CardCountdown>, today: LocalDate): List<Upcoming> =
        countdowns.take(MAX)
            .mapNotNull { countdown ->
                val next = nextDate(countdown, today) ?: return@mapNotNull null
                val days = ChronoUnit.DAYS.between(today, next)
                if (days < 0) null else Upcoming(countdown, next, days)
            }
            .sortedWith(
                compareBy<Upcoming>({ it.days }, { minute(it.countdown) ?: -1 }, { it.countdown.title.trim().lowercase() })
            )

    // What the editor saves: titles trimmed, an unreadable day or time
    // dropped (a date) or cleared (a time), at most MAX.
    fun cleaned(countdowns: List<CardCountdown>): List<CardCountdown> =
        countdowns.filter { date(it) != null }
            .map { it.copy(title = it.title.trim(), date = it.date.trim(), minute = minute(it)) }
            .take(MAX)

    // A countdown added from the card itself, as the card to save, with
    // the dates whose day is over dropped; null when the card is full of
    // dates still to come.
    fun added(card: FeedCard, countdown: CardCountdown, today: LocalDate): FeedCard? {
        val kept = current(card.countdowns, today)
        return if (kept.size >= MAX) null else card.copy(countdowns = kept + countdown)
    }

    // One countdown edited (or, with null, deleted) from the card itself:
    // the first one equal to it, the rest as they are. The card as it was
    // when that one is no longer on it.
    fun replaced(card: FeedCard, old: CardCountdown, new: CardCountdown?): FeedCard {
        val at = card.countdowns.indexOf(old)
        if (at < 0) return card
        val list = card.countdowns.toMutableList()
        if (new == null) list.removeAt(at) else list[at] = new
        return card.copy(countdowns = list)
    }

    // Minutes until the next midnight while a countdowns card is on, so an
    // open feed counts down a day just then; null with none.
    fun minutesToNextDay(cards: List<FeedCard>, minute: Int): Int? =
        if (cards.any { it.enabled && isCountdowns(it) }) {
            DrawerCards.MINUTES_PER_DAY - minute.coerceIn(0, DrawerCards.MINUTES_PER_DAY - 1)
        } else {
            null
        }
}
