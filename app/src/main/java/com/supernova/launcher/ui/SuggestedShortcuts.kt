package com.supernova.launcher.ui

import android.graphics.drawable.Drawable
import com.supernova.launcher.search.AppSearchProvider

// "Suggested shortcuts": the first shortcuts of the most-launched
// apps, shown as icon+label pills on the feed page and in the search window.
// Launchers are left out: trying one out racks up launches, and its
// shortcuts ("Launcher settings", "Set launcher") are no use from inside
// another home app.
object SuggestedShortcuts {

    class Pill(
        val label: String,
        val icon: Drawable?,
        val packageName: String,
        val shortcutId: String,
        val userSerial: Long
    ) {
        // The gesture LAUNCH_SHORTCUT payload encoding.
        val target: String get() = "$packageName|$shortcutId@$userSerial"
    }

    fun pills(viewModel: LauncherViewModel, max: Int = MAX_PILLS): List<Pill> {
        val counts = viewModel.launchCounts()
        val catalog = viewModel.appCatalog()
        val launchers = catalog.homePackages()
        val topApps = viewModel.visibleApps()
            .filterNot { it.packageName in launchers }
            .sortedByDescending { counts[AppSearchProvider.countKey(it)] ?: 0 }
            // Two shortcuts an app at most: enough apps for the pills asked for.
            .take(maxOf(MIN_APPS, (max + 1) / 2))
        return buildList {
            for (app in topApps) {
                if (size >= max) break
                catalog.appShortcuts(app.packageName, app.userSerial).take(2).forEach { shortcut ->
                    if (size < max) {
                        add(
                            Pill(
                                label = (shortcut.shortLabel ?: shortcut.longLabel ?: app.label).toString(),
                                icon = catalog.shortcutIcon(shortcut) ?: catalog.iconFor(app),
                                packageName = app.packageName,
                                shortcutId = shortcut.id,
                                userSerial = app.userSerial
                            )
                        )
                    }
                }
            }
        }
    }

    // The feed's Suggested shortcuts strip: its lines of pills
    // (feedShortcutRows, 1..3). The strip's FlowLayout alone decides how many
    // pills share a line, so each line asks for as many as the narrowest pill
    // could fit across the screen (widthDp): on a wide screen 3 rows still
    // fill 3 lines, and 2 rows are more than 1. The strip hides whatever does
    // not fit on its lines.
    fun stripPills(rows: Int, widthDp: Int): Int =
        rows.coerceIn(1, com.supernova.launcher.data.Pref.FEED_SHORTCUT_ROWS_MAX) * pillsPerLine(widthDp)

    fun pillsPerLine(widthDp: Int): Int = maxOf(PILLS_PER_LINE, widthDp / MIN_PILL_DP)

    // One lookup serves the feed's strip and its Frequent shortcuts card: as
    // many pills as the larger of the two asks for, none when both are off.
    fun feedLookupSize(strip: Boolean, rows: Int, widthDp: Int, card: Boolean, cardSlots: Int): Int =
        maxOf(if (strip) stripPills(rows, widthDp) else 0, if (card) cardSlots else 0)

    private const val MAX_PILLS = 12
    private const val PILLS_PER_LINE = 4
    private const val MIN_APPS = 8
    // A pill with an icon and the shortest label, its gap included: the
    // icon, its margin and the padding alone take 60dp.
    private const val MIN_PILL_DP = 80
}
