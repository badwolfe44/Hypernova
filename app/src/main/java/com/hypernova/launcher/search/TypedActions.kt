package com.hypernova.launcher.search

// Reads what was typed in search as something to act on (#118): a phone
// number to call, message or save, an email address to write to, a timer
// ("timer 10 min", "90s timer") or an alarm ("alarm 7:30 pm", "wake me at
// 6"). English phrasing; an alarm's time in 12-hour or 24-hour form.
//
// Deliberately conservative, as LinkParser is: a query matches only when it
// plainly is one of these, so ordinary typing never grows action rows. A
// web address is LinkParser's (the Open row), not this. Pure Kotlin, no
// Android types.
object TypedActions {

    sealed class Match {
        // The number as typed (the dialer formats it).
        data class Phone(val number: String) : Match()
        data class Email(val address: String) : Match()
        // 1 second to 24 hours, as the clock app's timer takes.
        data class Timer(val seconds: Int) : Match()
        // hour 0..23, minute 0..59.
        data class Alarm(val hour: Int, val minute: Int) : Match()
    }

    // What a match offers, one search row each, in this order.
    enum class Kind { CALL, MESSAGE, SAVE_CONTACT, EMAIL, TIMER, ALARM }

    fun kinds(match: Match): List<Kind> = when (match) {
        is Match.Phone -> listOf(Kind.CALL, Kind.MESSAGE, Kind.SAVE_CONTACT)
        is Match.Email -> listOf(Kind.EMAIL)
        is Match.Timer -> listOf(Kind.TIMER)
        is Match.Alarm -> listOf(Kind.ALARM)
    }

    private const val MAX_LENGTH = 64
    private const val MIN_PHONE_DIGITS = 7
    private const val MAX_PHONE_DIGITS = 15
    private const val MAX_TIMER_SECONDS = 24 * 60 * 60

    fun parse(query: String): Match? {
        val q = query.trim()
        if (q.isEmpty() || q.length > MAX_LENGTH) return null
        return phone(q) ?: email(q) ?: timer(q) ?: alarm(q)
    }

    // ---------------------------------------------------------------- phone

    // Digits with the usual spacing: "+44 20 7946 0958", "(555) 123-4567",
    // "555-123-4567". No letters, dots or slashes, so decimals, addresses,
    // and sums like "12/5" stay what they are.
    private val PHONE = Regex("""^\+?[\d(][\d\s()\-]*\d$""")
    private val DASHED_DATE = Regex("""^(\d{4}-\d{1,2}-\d{1,2}|\d{1,2}-\d{1,2}-\d{4})$""")
    // A dash with a space beside it is a sum ("15000 - 2500"), not a number.
    private val SPACED_DASH = Regex("""\s-|-\s""")
    // Two years joined by a dash ("2020-2024").
    private val YEAR_RANGE = Regex("""^(19|20)\d{2}-(19|20)\d{2}$""")
    // A bare number ending in three zeros is an amount ("2500000").
    private val ROUND_NUMBER = Regex("""^\d*000$""")

    private fun phone(q: String): Match? {
        if (!PHONE.matches(q)) return null
        val digits = q.count { it.isDigit() }
        if (digits !in MIN_PHONE_DIGITS..MAX_PHONE_DIGITS) return null
        // One pair of brackets at most, opened before it is closed.
        val open = q.indexOf('(')
        val close = q.indexOf(')')
        if (q.count { it == '(' } > 1 || q.count { it == ')' } > 1) return null
        if ((open < 0) != (close < 0) || (open >= 0 && close < open + 2)) return null
        // A date written with dashes is not a number to call.
        if (DASHED_DATE.matches(q)) return null
        // Nor are sums, year ranges, round amounts, or codes such as an ISBN
        // ("978-3-16-148410-0") with a single digit after a dash. A lone
        // digit elsewhere stays: "+44 (0) 20 7946 0958", "+1 555 123 4567".
        if (SPACED_DASH.containsMatchIn(q) || YEAR_RANGE.matches(q) || ROUND_NUMBER.matches(q)) return null
        if (q.split('-').drop(1).any { group -> group.count { it.isDigit() } == 1 }) return null
        return Match.Phone(q)
    }

    // ---------------------------------------------------------------- email

    private val EMAIL = Regex(
        """^[A-Za-z0-9._%+\-]+@[A-Za-z0-9](?:[A-Za-z0-9\-]*[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9\-]*[A-Za-z0-9])?)*\.[A-Za-z]{2,}$"""
    )

    private fun email(q: String): Match? {
        if (!EMAIL.matches(q)) return null
        val local = q.substringBefore('@')
        if (local.startsWith('.') || local.endsWith('.') || ".." in local) return null
        return Match.Email(q)
    }

    // ---------------------------------------------------------------- timer

    // A duration: one or more "<number> <unit>" parts, each unit at most
    // once ("1 hour 30 min", "1h30m", "90s", "10-minute").
    private val PART = Regex("""(\d{1,5})\s*-?\s*(hours|hour|hrs|hr|h|minutes|minute|mins|min|m|seconds|second|secs|sec|s)(?![a-z])""")
    private val FILLER = Regex("""^[\s,]*(?:and\s*)?$""")

    private val TIMER_FIRST = Regex("""^(?:set\s+)?(?:an?\s+)?timer\s+(?:for\s+)?(.+)$""")
    private val TIMER_LAST = Regex("""^(?:set\s+)?(?:an?\s+)?(.+?)\s+timer$""")

    private fun timer(q: String): Match? {
        val text = normalized(q)
        val duration = TIMER_FIRST.matchEntire(text)?.groupValues?.get(1)
            ?: TIMER_LAST.matchEntire(text)?.groupValues?.get(1)
            ?: return null
        val seconds = durationSeconds(duration) ?: return null
        return if (seconds in 1..MAX_TIMER_SECONDS) Match.Timer(seconds) else null
    }

    private fun durationSeconds(text: String): Int? {
        var total = 0L
        var at = 0
        val seen = mutableSetOf<Char>()
        for (part in PART.findAll(text)) {
            // Only spaces, a comma or an "and" between the parts.
            if (!FILLER.matches(text.substring(at, part.range.first))) return null
            val unit = part.groupValues[2].first()
            if (!seen.add(unit)) return null
            val amount = part.groupValues[1].toLong()
            total += amount * when (unit) {
                'h' -> 3600
                'm' -> 60
                else -> 1
            }
            at = part.range.last + 1
        }
        if (seen.isEmpty() || text.substring(at).isNotBlank()) return null
        return total.takeIf { it <= Int.MAX_VALUE }?.toInt()
    }

    // ---------------------------------------------------------------- alarm

    // "7", "7:30", "7.30", "19:45", "7:30pm", "7 am"; a.m. and p.m. are
    // read as am and pm.
    private const val TIME = """(\d{1,2})(?:[:.](\d{2}))?\s*(am|pm|a|p)?"""
    private val ALARM_FIRST = Regex("""^(?:set\s+)?(?:an?\s+)?alarm\s+(?:for\s+|at\s+)?$TIME$""")
    private val ALARM_LAST = Regex("""^$TIME\s+alarm$""")
    private val WAKE = Regex("""^wake\s+me(?:\s+up)?\s+(?:at\s+)?$TIME$""")

    private fun alarm(q: String): Match? {
        val text = normalized(q).replace("a.m.", "am").replace("p.m.", "pm")
            .replace("a.m", "am").replace("p.m", "pm")
        val m = ALARM_FIRST.matchEntire(text) ?: ALARM_LAST.matchEntire(text) ?: WAKE.matchEntire(text)
            ?: return null
        val hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (minute !in 0..59) return null
        val meridiem = m.groupValues[3]
        val hour24 = when {
            meridiem.isEmpty() -> hour.takeIf { it in 0..23 }
            hour !in 1..12 -> null
            meridiem.startsWith('a') -> hour % 12
            else -> hour % 12 + 12
        } ?: return null
        return Match.Alarm(hour24, minute)
    }

    private val SPACES = Regex("""\s+""")

    private fun normalized(q: String): String = q.lowercase().replace(SPACES, " ").trim()
}
