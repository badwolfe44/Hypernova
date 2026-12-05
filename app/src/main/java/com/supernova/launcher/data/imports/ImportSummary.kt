package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherRepository

// What another launcher's backup holds, for the dialog that asks before it
// is restored: its icons, folders and widgets, the home pages they sit on,
// and the apps among them that are not on this phone (whose icons the
// restore keeps greyed, #103, and whose widgets it leaves out). Counted from
// the backup itself, a drawer folder placed on home with the apps it holds;
// the import does its own conversion.
internal data class ImportSummary(
    // Apps, shortcuts and actions, those inside folders too.
    val icons: Int,
    val folders: Int,
    val widgets: Int,
    val pages: Int,
    // The missing apps with an icon in the backup (kept greyed), by name,
    // in the order the backup has them, one per app; one only a shortcut
    // or a widget names goes by its package, as does a nameless one.
    val missingApps: List<String>,
    // The missing apps with a widget in the backup (left out), named alike;
    // an app with both an icon and a widget is in both lists.
    val missingWidgetApps: List<String> = emptyList()
) {
    companion object {
        // The backup's main profile is serial 0, which on a secondary user
        // is not this user: its apps are looked up as the launcher's own
        // user's, as the restore moves them there (B142).
        fun of(
            layout: ForeignLayout,
            ownUserSerial: Long = 0L,
            installed: (packageName: String, userSerial: Long) -> Boolean
        ): ImportSummary {
            val items = DrawerFolderItems.expanded(layout).items
            // The app's own name, null until an icon of the app gives it: a
            // shortcut's label ("Compose") or a widget's is not its name.
            val missing = LinkedHashMap<Pair<String, Long>, String?>()
            val withIcons = HashSet<Pair<String, Long>>()
            val withWidgets = HashSet<Pair<String, Long>>()
            items.forEach { item ->
                val pkg = appPackage(item) ?: return@forEach
                val serial = if (item.userSerial == 0L) ownUserSerial else item.userSerial
                val key = pkg to serial
                if (key !in missing) {
                    if (installed(pkg, serial)) return@forEach
                    missing[key] = null
                }
                if (item.kind == ForeignKind.WIDGET) withWidgets += key else withIcons += key
                if (missing[key] == null && item.kind in NAMES_THE_APP && item.title.isNotBlank()) {
                    missing[key] = item.title
                }
            }
            fun names(of: Set<Pair<String, Long>>) =
                missing.filterKeys { it in of }.map { (key, name) -> name ?: key.first }
            return ImportSummary(
                icons = items.count { it.kind !in NOT_ICONS },
                folders = items.count { it.kind == ForeignKind.FOLDER },
                widgets = items.count { it.kind == ForeignKind.WIDGET },
                pages = pages(layout, items.filter { it.place == ForeignPlace.DESKTOP }),
                missingApps = names(withIcons),
                missingWidgetApps = names(withWidgets)
            )
        }

        // The app an item needs: an app, an app's shortcut, an app's own
        // entry kept as an intent, or a widget's provider. Null for a
        // folder or another kind of intent.
        private fun appPackage(item: ForeignItem): String? {
            val intent = item.intent
            return when (item.kind) {
                ForeignKind.APP, ForeignKind.APP_SHORTCUT -> intent?.targetPackage
                ForeignKind.INTENT -> intent?.takeIf {
                    it.action == ACTION_MAIN && CATEGORY_LAUNCHER in it.categories && it.component != null
                }?.targetPackage
                ForeignKind.WIDGET -> item.widgetProvider?.let(IntentText::component)?.first
                ForeignKind.FOLDER -> null
            }?.takeIf { it.isNotBlank() }
        }

        // Real page numbers count the empty pages between; ids that only
        // order the pages count the pages used. Either way the pages the
        // backup says it has, if more, as the import makes them. No more
        // than Supernova can have.
        private fun pages(layout: ForeignLayout, desktop: List<ForeignItem>): Int {
            val used = desktop.map { it.page }.filter { !layout.literalPages || it >= 0 }.distinct()
            val shown = if (layout.literalPages) (used.maxOrNull() ?: -1) + 1 else used.size
            return maxOf(shown, layout.grid.pageCount ?: 0).coerceIn(1, LauncherRepository.MAX_PAGES)
        }

        private val NOT_ICONS = setOf(ForeignKind.FOLDER, ForeignKind.WIDGET)
        private val NAMES_THE_APP = setOf(ForeignKind.APP, ForeignKind.INTENT)
        private const val ACTION_MAIN = "android.intent.action.MAIN"
        private const val CATEGORY_LAUNCHER = "android.intent.category.LAUNCHER"
    }
}
