package com.supernova.launcher.ui

import com.supernova.launcher.data.LaunchableApp

// The fast scrollbar's sections for the drawer's orders that are not by
// name (DrawerOrder): the install month for Newest installed, and bands of
// launches for Most opened. Recently used puts the recently opened apps under
// one heading, then goes on as Most opened does. The apps never opened sit
// by name at the end of a usage order, so they keep their letters. Only what
// the drawer already knows: the apps' install times and launch counts.
internal object DrawerSections {

    // The launch counts that start a band, the most first: an app opened 37
    // times is under 20+.
    val LAUNCH_BANDS = intArrayOf(100, 50, 20, 10, 5, 1)

    // How a section reads: a month (as "Dec 2026" in the device language),
    // a band from its least count (as "20+"), the recent apps' heading, and
    // a name's letter (LabelSections).
    class Labels(
        val month: (Long) -> String,
        val launches: (Int) -> String,
        val recent: String,
        val letter: (String) -> String
    )

    // The band an app opened `count` times is in, by its least count; null
    // for one never opened.
    fun launchBand(count: Int): Int? = LAUNCH_BANDS.firstOrNull { count >= it }

    // Each app's section under `sort`; null for the name orders, whose
    // letters the list has already.
    fun labeler(sort: DrawerSort, usage: AppUsage, labels: Labels): ((LaunchableApp) -> String)? =
        when (sort) {
            DrawerSort.ALPHA, DrawerSort.ALPHA_REVERSE -> null
            // No install time (0) sorts last, under "#".
            DrawerSort.INSTALL_DATE -> { app ->
                if (app.installTime > 0L) labels.month(app.installTime) else UNKNOWN
            }
            DrawerSort.MOST_USED -> { app -> byLaunches(app, usage, labels) }
            DrawerSort.RECENTLY_USED -> {
                val recent = usage.recent.toHashSet()
                val labeler: (LaunchableApp) -> String = { app ->
                    if (usage.keyOf(app) in recent) labels.recent else byLaunches(app, usage, labels)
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
