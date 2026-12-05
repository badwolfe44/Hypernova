package com.supernova.launcher.data

// How many of the user's apps an icon pack has an icon for (#83), and which
// it leaves out, for the icon pack setting's Pack coverage row. Worked out
// from the pack's own appfilter on the phone: nothing is asked of anyone.
object IconPackCoverage {

    class Result(
        // Every app counted, each once.
        val total: Int,
        // Those the pack has no icon for, A-Z as the drawer lists them.
        val missing: List<LaunchableApp>,
        // Every profile's copy of each listed app, by component.
        private val copies: Map<String, List<LaunchableApp>> = emptyMap()
    ) {
        val covered: Int get() = total - missing.size

        // The copies one listed row stands for: a work profile's copy is
        // merged into the personal one's row, so an icon picked there is
        // saved for both (an app's own icon is kept per profile).
        fun copiesOf(app: LaunchableApp): List<LaunchableApp> =
            copies[component(app)]?.takeIf { it.isNotEmpty() } ?: listOf(app)
    }

    // An app is covered when the pack would draw it as the applied pack
    // does: its exact component's drawable, else the first its package
    // lists (IconPackRepository.drawableFor), and that drawable is one the
    // pack really ships; or when the pack has a calendar icon for it.
    // `entries` is the appfilter by app package (component to drawable),
    // `calendars` the components with a calendar entry. A work profile's
    // copy of an app looks the same, so each component counts once.
    fun of(
        apps: List<LaunchableApp>,
        entries: Map<String, List<Pair<String, String>>>,
        calendars: Set<String>,
        hasDrawable: (String) -> Boolean
    ): Result {
        val counted = apps.distinctBy(::component)
        val missing = counted.filterNot { app ->
            val component = component(app)
            component in calendars ||
                drawableFor(entries[app.packageName].orEmpty(), component)?.let(hasDrawable) == true
        }
        val listed = missing.mapTo(HashSet(), ::component)
        return Result(counted.size, missing, apps.filter { component(it) in listed }.groupBy(::component))
    }

    private fun component(app: LaunchableApp) = "${app.packageName}/${app.className}"

    // The drawable a loaded pack would use: the component's own entry (the
    // last, as a later line of the appfilter replaces an earlier one), else
    // the package's first.
    fun drawableFor(entries: List<Pair<String, String>>, component: String): String? =
        entries.lastOrNull { it.first == component }?.second ?: entries.firstOrNull()?.second
}
