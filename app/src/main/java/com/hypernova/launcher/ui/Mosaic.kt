package com.hypernova.launcher.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import com.hypernova.launcher.R
import com.hypernova.launcher.data.LabelOrder
import com.hypernova.launcher.data.LaunchableApp
import java.util.concurrent.ConcurrentHashMap

// Home screen's Style, Mosaic (HomeStyle.MOSAIC): every app the drawer shows,
// sorted into cards by the category each app gives itself (Games, Audio,
// Photos and images, Social, Maps and travel and so on, named in the phone's
// own words), with Recently installed first and the apps that name none in
// Other, last. Nothing is looked up online: the category is the one in the
// app's own manifest. ListHomeView draws the cards.
data class MosaicGroup(val key: String, val title: String, val apps: List<LaunchableApp>)

object Mosaic {

    // Each package's category, read once: a manifest's category does not
    // change without an update, which reinstalls (a package change).
    private val categories = ConcurrentHashMap<String, Int>()

    // Installed within these days: Recently installed.
    private const val RECENT_DAYS = 14L
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val RECENT_MAX = 8

    const val RECENT = "recent"
    const val OTHER = "other"

    // A package changed (installed, updated, removed): its category is read
    // again when next asked.
    fun forget(packageName: String) {
        categories.remove(packageName)
    }

    // Slow (the package manager), never on the main thread.
    fun groups(context: Context, apps: List<LaunchableApp>, nowMs: Long): List<MosaicGroup> {
        val order = LabelOrder.by<LaunchableApp> { it.label }
        val recent = apps.filter { it.installTime > 0 && nowMs - it.installTime in 0 until RECENT_DAYS * DAY_MS }
            .sortedByDescending { it.installTime }
            .take(RECENT_MAX)
        val byCategory = apps.groupBy { category(context, it.packageName) }
        val named = byCategory.filterKeys { it != ApplicationInfo.CATEGORY_UNDEFINED }
            .mapNotNull { (category, members) ->
                val title = ApplicationInfo.getCategoryTitle(context, category)?.toString() ?: return@mapNotNull null
                MosaicGroup("c$category", title, members.sortedWith(order))
            }
            .sortedWith(compareByDescending<MosaicGroup> { it.apps.size }.thenBy { it.title })
        // Apps whose category has no name on this phone join Other.
        val namedKeys = named.mapTo(mutableSetOf()) { it.key }
        val other = byCategory.filterKeys { "c$it" !in namedKeys }.values.flatten().sortedWith(order)
        return buildList {
            if (recent.isNotEmpty()) add(MosaicGroup(RECENT, context.getString(R.string.mosaic_recent), recent))
            addAll(named)
            if (other.isNotEmpty()) add(MosaicGroup(OTHER, context.getString(R.string.mosaic_other), other))
        }
    }

    private fun category(context: Context, packageName: String): Int = categories.getOrPut(packageName) {
        runCatching { context.packageManager.getApplicationInfo(packageName, 0).category }
            .getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
    }
}
