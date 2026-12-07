package com.hypernova.launcher.feed

// A Your week card (#131): the launcher's own launch history summed up. The
// apps opened most in the last 7 days with their opens, all the opens this
// week against the week before (up or down, as a percentage), and the
// busiest day. Counted from the opens per day the usage store keeps for 14
// days (LaunchHistory): only launches made from the launcher, kept on the
// phone, with no usage-stats permission. Pure; the card (CardViewBinder)
// gets its figures through here.
object YourWeek {

    // The days in a week, today the last of them.
    const val DAYS = 7

    // The apps the card lists, at most.
    const val TOP = 5

    fun isWeek(card: FeedCard): Boolean = FeaturedType.fromName(card.featuredType) == FeaturedType.WEEK

    class Summary(
        // Every open counted on the last 7 days (today one of them), and on
        // the 7 before.
        val thisWeek: Int,
        val lastWeek: Int,
        // The apps opened most this week, the most first: app key and opens.
        val top: List<Pair<String, Int>>,
        // This week's busiest day (days since 1970) and its opens; null with
        // no opens this week.
        val busiestDay: Long?,
        val busiestCount: Int
    ) {
        // This week against last, in percent, rounded: +25 for up a
        // quarter. Null when last week has no opens to compare with.
        val change: Int?
            get() = if (lastWeek <= 0) null else Math.round((thisWeek - lastWeek) * 100.0 / lastWeek).toInt()

        val isEmpty: Boolean get() = thisWeek == 0
    }

    // The figures on `today` from `history` (app key to day to opens).
    // `listed` says which apps may be named: those the drawer shows, so a
    // hidden or uninstalled app is counted in the totals but never listed.
    // Apps level on opens go by key, so the list doesn't shuffle; the
    // busiest of two level days is the later.
    fun summary(
        history: Map<String, Map<Long, Int>>,
        today: Long,
        listed: (String) -> Boolean = { true },
        limit: Int = TOP
    ): Summary {
        val weekStart = today - (DAYS - 1)
        val lastStart = weekStart - DAYS
        var lastWeek = 0
        val perApp = HashMap<String, Int>()
        val perDay = HashMap<Long, Int>()
        history.forEach { (key, days) ->
            days.forEach { (day, count) ->
                if (count <= 0) return@forEach
                when (day) {
                    in weekStart..today -> {
                        perApp[key] = (perApp[key] ?: 0) + count
                        perDay[day] = (perDay[day] ?: 0) + count
                    }
                    in lastStart until weekStart -> lastWeek += count
                }
            }
        }
        val top = perApp.entries
            .filter { listed(it.key) }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key to it.value }
        val busiest = perDay.entries.maxWithOrNull(compareBy<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
        return Summary(
            thisWeek = perDay.values.sum(),
            lastWeek = lastWeek,
            top = top,
            busiestDay = busiest?.key,
            busiestCount = busiest?.value ?: 0
        )
    }

    // A usage-store app key ("userSerial/pkg/cls") as a card's launch target
    // ("pkg/cls@userSerial"); null for one that doesn't read.
    fun targetOf(key: String): String? {
        val serial = key.substringBefore('/', "").toLongOrNull() ?: return null
        val component = key.substringAfter('/', "")
        if (component.substringBefore('/').isEmpty() || !component.contains('/')) return null
        return "$component@$serial"
    }
}
