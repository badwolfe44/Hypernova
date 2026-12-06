package com.supernova.launcher.data

// Settings > Data and privacy > Clean up leftovers (#108): what is still kept
// for an app, or a whole profile, that is gone - icons and shortcuts on the
// home screen, the dock or in folders, widgets with no provider (on the
// pages, a feed card's featured widget, and an app's pop-up widget, #129;
// in a widget stack, #130, only the dead ones go while any widget of it lives),
// the drawer's per-app overrides, hidden-app entries and usage counts. Counted first,
// then removed after a confirmation and an automatic backup.
//
// Placeholder icons (#103) wait for an app not installed yet: they are listed
// apart and go only when asked for, and so does what is kept for their apps.
// Whether an app is gone is the caller's to say (AppCatalog.isUninstalled,
// which also counts a removed profile's apps, B133): a paused or locked
// profile's apps are not gone. Pure, for tests.
internal object Leftovers {

    data class Found(
        // Dead icons: apps and app shortcuts, not placeholders.
        val icons: Set<String> = emptySet(),
        // Widgets whose provider is gone: a stack (#130) when all of its are.
        val widgets: Set<String> = emptySet(),
        // The dead widgets of stacks that keep a live one, by the stack's
        // item id: they leave the stack, and the rest stays (as an
        // uninstall's do, PackageRemoval).
        val stackWidgets: Map<String, Set<StackedWidget>> = emptyMap(),
        // Feed cards whose featured widget's provider is gone, by card id.
        val cards: Set<String> = emptySet(),
        // App keys ("userSerial/pkg/cls") of the drawer's overrides, hidden
        // apps and usage history whose app is gone.
        val overrides: Set<String> = emptySet(),
        val hidden: Set<String> = emptySet(),
        val usage: Set<String> = emptySet(),
        // App keys of installed apps whose pop-up widget (#129) has no
        // provider left: the choice goes, the rest of the override stays.
        val popups: Set<String> = emptySet(),
        // Placeholder icons, and their apps as "userSerial/pkg".
        val placeholders: Set<String> = emptySet(),
        val waitingApps: Set<String> = emptySet()
    ) {
        // The entries kept for apps a placeholder waits for stay with it.
        fun overrides(withPlaceholders: Boolean): Set<String> = kept(overrides, withPlaceholders)
        fun hidden(withPlaceholders: Boolean): Set<String> = kept(hidden, withPlaceholders)
        fun usage(withPlaceholders: Boolean): Set<String> = kept(usage, withPlaceholders)

        private fun kept(keys: Set<String>, withPlaceholders: Boolean): Set<String> =
            if (withPlaceholders) keys else keys.filterTo(LinkedHashSet()) { appOf(it) !in waitingApps }

        // Every dead widget: the whole items, those in a stack and the cards'.
        val widgetCount: Int get() = widgets.size + stackWidgets.values.sumOf { it.size } + cards.size

        // Everything that goes without the placeholders.
        val total: Int
            get() = icons.size + widgetCount + popups.size + overrides(false).size +
                hidden(false).size + usage(false).size

        val isEmpty: Boolean get() = total == 0 && placeholders.isEmpty()
    }

    // "userSerial/pkg" of an app key "userSerial/pkg/cls"; null for a key in
    // any other shape, which is never taken for gone.
    fun appOf(key: String): String? {
        val parts = key.split('/')
        if (parts.size < 3 || parts[0].toLongOrNull() == null || parts[1].isEmpty()) return null
        return "${parts[0]}/${parts[1]}"
    }

    fun find(
        model: LauncherModel,
        hiddenApps: Set<String>,
        usageKeys: Set<String>,
        gone: (packageName: String, userSerial: Long) -> Boolean,
        deadWidget: (LauncherItem) -> Boolean,
        // An app's pop-up widget, by its app key and override.
        deadPopup: (key: String, edit: AppOverride) -> Boolean = { _, _ -> false },
        deadCard: (com.supernova.launcher.feed.FeedCard) -> Boolean = { false }
    ): Found {
        val asked = HashMap<String, Boolean>()
        fun isGone(pkg: String, serial: Long) = asked.getOrPut("$serial/$pkg") { gone(pkg, serial) }
        fun keyGone(key: String): Boolean {
            val app = appOf(key) ?: return false
            return isGone(app.substringAfter('/'), app.substringBefore('/').toLong())
        }
        val placeholders = model.items.filter { it.placeholder }
        val overrides = model.appOverrides.keys.filterTo(LinkedHashSet(), ::keyGone)
        // Each widget of a stack is asked about as a widget of its own: the
        // stack goes whole only when every one of them is dead.
        val widgets = LinkedHashSet<String>()
        val stackWidgets = LinkedHashMap<String, Set<StackedWidget>>()
        model.items.filter { it.itemType == ItemType.WIDGET }.forEach { item ->
            if (!WidgetStacks.isStack(item)) {
                if (deadWidget(item)) widgets += item.id
                return@forEach
            }
            val members = WidgetStacks.members(item)
            val dead = members.filterTo(LinkedHashSet()) { deadWidget(WidgetStacks.withMembers(item, listOf(it), 0)) }
            when {
                members.all { it in dead } -> widgets += item.id
                dead.isNotEmpty() -> stackWidgets[item.id] = dead
            }
        }
        return Found(
            icons = model.items.filter { item ->
                val pkg = item.packageName
                Placeholders.needsApp(item) && !item.placeholder && pkg != null && isGone(pkg, item.userSerial)
            }.mapTo(LinkedHashSet()) { it.id },
            widgets = widgets,
            stackWidgets = stackWidgets,
            cards = model.feedCards.filter { com.supernova.launcher.feed.CardItems.isWidget(it) && deadCard(it) }
                .mapTo(LinkedHashSet()) { it.id },
            overrides = overrides,
            popups = model.appOverrides.filter { (key, edit) ->
                key !in overrides && edit.popupWidgetProvider != null && deadPopup(key, edit)
            }.keys.toCollection(LinkedHashSet()),
            hidden = hiddenApps.filterTo(LinkedHashSet(), ::keyGone),
            usage = usageKeys.filterTo(LinkedHashSet(), ::keyGone),
            placeholders = placeholders.mapTo(LinkedHashSet()) { it.id },
            waitingApps = placeholders.mapTo(LinkedHashSet(), Placeholders::key)
        )
    }

    // The layout without the dead icons and widgets (and the placeholders,
    // when asked for), and without the overrides of apps that are gone. A
    // folder they leave with one item gives way to it and an empty one goes,
    // as an uninstall's do (PackageRemoval). A feed card whose widget is gone
    // goes too, unless it holds action chips: then only the widget does.
    fun removed(current: LauncherModel, found: Found, withPlaceholders: Boolean): LauncherModel {
        val goneIds = found.icons + found.widgets
        // A stack loses only its dead widgets, the one showing handing over
        // as an uninstall's does; one with none left goes whole.
        val stacks = current.items.mapNotNull { item ->
            val dead = found.stackWidgets[item.id]?.takeIf { item.id !in goneIds } ?: return@mapNotNull null
            val kept = WidgetStacks.without(item) { it in dead }
            if (kept === item) null else item to kept
        }
        val thinned = stacks.mapNotNull { (item, kept) -> kept?.let { item.id to it } }.toMap()
        val gone = current.items.filter { it.id in goneIds || (withPlaceholders && it.placeholder) } +
            stacks.filter { it.second == null }.map { it.first }
        val overrides = found.overrides(withPlaceholders)
        val deadCards = current.feedCards.any { it.id in found.cards }
        val deadPopups = found.popups.any { it in current.appOverrides }
        if (gone.isEmpty() && thinned.isEmpty() && !deadCards && !deadPopups &&
            overrides.none { it in current.appOverrides }
        ) return current
        val ids = gone.mapTo(HashSet()) { it.id }
        val touchedFolders = gone.mapNotNullTo(LinkedHashSet()) { it.folderId }
        // An override held only for its pop-up widget goes with it. Its host
        // id, like a removed override's, is given back as the layout lets go
        // of it (PopupWidgets.released).
        val keptOverrides = current.appOverrides.filterKeys { it !in overrides }
            .mapValues { (key, edit) -> if (key in found.popups) edit.withoutPopupWidget() else edit }
            .filter { (key, edit) -> key !in found.popups || !edit.isEmpty() }
        var next = current.copy(
            items = current.items.filterNot { it.id in ids }.map { item -> thinned[item.id] ?: item },
            appOverrides = keptOverrides,
            feedCards = if (deadCards) withoutDeadWidgets(current.feedCards, found.cards) else current.feedCards
        )
        if (gone.isEmpty()) return next
        // Innermost first: a folder inside another that gives way changes
        // what the outer one holds (#369).
        touchedFolders.sortedByDescending { NestedFolders.holders(next.items, it).size }
            .forEach { next = LauncherRepository.withSparseFolderDissolved(next, it) }
        return next.copy(items = NestedFolders.withEmptyFoldersRemoved(next.items))
    }

    // The card's key stays in feedOrder, as a removed card's does; the next
    // reorder drops it.
    private fun withoutDeadWidgets(
        cards: List<com.supernova.launcher.feed.FeedCard>,
        dead: Set<String>
    ): List<com.supernova.launcher.feed.FeedCard> = cards.mapNotNull { card ->
        when {
            card.id !in dead -> card
            card.actions.isEmpty() -> null
            else -> card.copy(
                featuredType = null,
                featuredTarget = null,
                appWidgetId = null,
                widgetProvider = null,
                fillPage = false
            )
        }
    }
}
