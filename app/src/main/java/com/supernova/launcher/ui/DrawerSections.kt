package com.supernova.launcher.ui

import com.supernova.launcher.data.LaunchableApp

// The fast scrollbar's sections for the drawer's orders that are not by
// name (DrawerOrder): the install month for Newest installed, and bands of
// launches for Most opened. Recently used puts the recently opened apps under
// Today, This week and Earlier, by the day each was last opened on (the
// opens by day the usage store keeps, #131), then goes on as Most opened
// does; with no opens by day kept yet, they are all under one Recent. The
// apps never opened sit by name at the end of a usage order, so they keep
// their letters. Only what the drawer already knows: the apps' install
// times and launch counts.
internal object DrawerSections {

    // The launch counts that start a band, the most first: an app opened 37
    // times is under 20+.
    val LAUNCH_BANDS = intArrayOf(100, 50, 20, 10, 5, 1)

    // How a section reads: a month (as "Dec 2026" in the device language),
    // a band from its least count (as "20+"), the recent apps' heading, a
    // name's letter (LabelSections), and the recent apps' headings by the
    // day they were last opened on.
    class Labels(
        val month: (Long) -> String,
        val launches: (Int) -> String,
        val recent: String,
        val letter: (String) -> String,
        val today: String = recent,
        val thisWeek: String = recent,
        val earlier: String = recent
    )

    // Where a recently opened app goes by the day it was last opened on
    // (days since 1970): today, one of the 6 days before, or earlier (no
    // day kept for it: before the last 14 days, or before they were kept).
    enum class Recency { TODAY, THIS_WEEK, EARLIER }

    fun recency(lastDay: Long?, today: Long): Recency = when {
        lastDay == null -> Recency.EARLIER
        // A day past today (the clock put back) is still the latest.
        lastDay >= today -> Recency.TODAY
        lastDay > today - com.supernova.launcher.feed.YourWeek.DAYS -> Recency.THIS_WEEK
        else -> Recency.EARLIER
    }

    // The band an app opened `count` times is in, by its least count; null
    // for one never opened.
    fun launchBand(count: Int): Int? = LAUNCH_BANDS.firstOrNull { count >= it }

    // Each app's section under `sort`; null for the name orders, whose
    // letters the list has already.
    fun labeler(
        sort: DrawerSort,
        usage: AppUsage,
        labels: Labels,
        today: Long = java.time.LocalDate.now().toEpochDay()
    ): ((LaunchableApp) -> String)? =
        when (sort) {
            DrawerSort.ALPHA, DrawerSort.ALPHA_REVERSE -> null
            // No install time (0) sorts last, under "#".
            DrawerSort.INSTALL_DATE -> { app ->
                if (app.installTime > 0L) labels.month(app.installTime) else UNKNOWN
            }
            DrawerSort.MOST_USED -> { app -> byLaunches(app, usage, labels) }
            DrawerSort.RECENTLY_USED -> {
                val recent = usage.recent.toHashSet()
                val byDay = usage.lastOpenedDay.isNotEmpty()
                val labeler: (LaunchableApp) -> String = { app ->
                    val key = usage.keyOf(app)
                    when {
                        key !in recent -> byLaunches(app, usage, labels)
                        !byDay -> labels.recent
                        else -> when (recency(usage.lastOpenedDay[key], today)) {
                            Recency.TODAY -> labels.today
                            Recency.THIS_WEEK -> labels.thisWeek
                            Recency.EARLIER -> labels.earlier
                        }
                    }
                }
                labeler
            }
        }

    private fun byLaunches(app: LaunchableApp, usage: AppUsage, labels: Labels): String {
        val band = launchBand(usage.count(app)) ?: return labels.letter(app.label)
        return labels.launches(band)
    }

    private const val UNKNOWN = "#"
}
