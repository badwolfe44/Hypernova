package com.supernova.launcher.search

import com.supernova.launcher.data.LaunchableApp

// Matches the drawer's visible apps with the same AppMatcher rules the
// drawer filter uses. A query with a dot in it ("google.android", "com.x.y")
// also finds apps by package name, after the ones whose name matches; without
// a dot a query never looks at package names, so ordinary typing gets no noise
// from them. Suppliers keep it decoupled from the ViewModel class: both are
// cheap snapshot reads.
class AppSearchProvider(
    private val apps: () -> List<LaunchableApp>,
    private val launchCounts: () -> Map<String, Int> = { emptyMap() }
) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return emptyList()
        val counts = launchCounts()
        val all = apps()
        val byName = all
            .mapNotNull { app -> AppMatcher.match(app.label, trimmed)?.let { app to it } }
            // How well the name matches comes first, so a typo-tolerant hit
            // never outranks a real prefix however often it is launched.
            .sortedWith(
                // A typo stands level with a run here, as it always has.
                compareBy<Pair<LaunchableApp, AppMatcher.Match>> { it.second.tier.coerceAtMost(AppMatcher.TIER_LOOSE) }
                    .thenByDescending { counts[countKey(it.first)] ?: 0 }
                    .then(com.supernova.launcher.data.LabelOrder.by { it.first.label })
            )
            .map { (app, match) -> SearchResult.App(app, match.ranges) }
        if (!matchesPackages(trimmed)) return byName.take(MAX_RESULTS)
        // Found by package name alone, after every app found by its name: the
        // ones launched most first, then by name. Nothing of the name to embolden.
        val named = byName.mapTo(HashSet()) { it.app }
        val byPackage = all
            .filter { it !in named && it.packageName.lowercase().contains(trimmed) }
            .sortedWith(
                compareByDescending<LaunchableApp> { counts[countKey(it)] ?: 0 }
                    .then(com.supernova.launcher.data.LabelOrder.by { it.label })
            )
            .map { SearchResult.App(it) }
        return (byName + byPackage).take(MAX_RESULTS)
    }

    companion object {
        const val ID = "apps"
        // Two rows of the search window's grid.
        const val MAX_RESULTS = 10

        // Whether a query reads as part of a package name: a dot in it, and
        // something besides dots, so a lone "." or ".." matches nothing.
        fun matchesPackages(query: String): Boolean =
            query.contains('.') && query.count { it != '.' } >= 2

        // Same "userSerial/pkg/cls" key the launch-count store uses.
        fun countKey(app: LaunchableApp): String =
            "${app.userSerial}/${app.packageName}/${app.className}"
    }
}
