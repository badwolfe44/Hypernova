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
        // Found by one of its search keywords (#116) and not its name: just
        // after every app found by its name, the ones launched most first,
        // then by name. Nothing of the name to embolden.
        val named = byName.mapTo(HashSet()) { it.app }
        val byKeyword = all
            .filter { it !in named && it.keywords.isNotEmpty() && AppMatcher.matchesKeyword(it.keywords, trimmed) }
            .sortedWith(
                compareByDescending<LaunchableApp> { counts[countKey(it)] ?: 0 }
                    .then(com.supernova.launcher.data.LabelOrder.by { it.label })
            )
            .map { SearchResult.App(it) }
        named += byKeyword.map { it.app }
        if (!matchesPackages(trimmed)) return (byName + byKeyword).take(MAX_RESULTS)
        // Found by package name alone, after every app found by its name or a
        // keyword: the ones launched most first, then by name. Nothing of the
        // name to embolden; the window shows the package name instead.
        val byPackage = all
            .filter { it !in named && it.packageName.lowercase().contains(trimmed) }
            .sortedWith(
                compareByDescending<LaunchableApp> { counts[countKey(it)] ?: 0 }
                    .then(com.supernova.launcher.data.LabelOrder.by { it.label })
            )
            .map { SearchResult.App(it, byPackage = true) }
        return (byName + byKeyword + byPackage).take(MAX_RESULTS)
    }

    companion object {
        const val ID = "apps"
        // Two rows of the search window's grid.
        const val MAX_RESULTS = 10

        // Whether a query reads as part of a package name: a dot in it, and
        // something besides dots, so a lone "." or ".." matches nothing.
        fun matchesPackages(query: String): Boolean =
            query.contains('.') && query.count { it != '.' } >= 2

        // Where a package-name hit's name holds the query, ignoring case and
        // the spaces around it, to embolden; null when it does not.
        fun packageMatch(packageName: String, query: String): IntRange? {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return null
            val start = packageName.indexOf(trimmed, ignoreCase = true)
            return if (start < 0) null else start until start + trimmed.length
        }

        // How many of the package-name hits the window shows as rows (the
        // first ones), the rest staying tiles after the name matches. A row
        // takes the place of a grid row, never adds one: the apps never take
        // more lines than their tiles alone would, so the one-row setting
        // still means one row and MAX_RESULTS still two (at five columns).
        fun packageRows(names: Int, packages: Int, columns: Int): Int {
            if (packages <= 0) return 0
            val cols = columns.coerceAtLeast(1)
            fun tileRows(count: Int) = (count + cols - 1) / cols
            val lines = tileRows(names + packages)
            return (packages downTo 0).first { k -> tileRows(names + packages - k) + k <= lines }
        }

        // Same "userSerial/pkg/cls" key the launch-count store uses.
        fun countKey(app: LaunchableApp): String =
            "${app.userSerial}/${app.packageName}/${app.className}"
    }
}
