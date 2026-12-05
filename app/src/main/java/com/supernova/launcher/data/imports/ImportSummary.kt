package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherRepository

// What another launcher's backup holds, for the dialog that asks before it
// is restored: its icons, folders and widgets, the home pages they sit on,
// and the apps among them that are not on this phone (which the restore
// leaves out). Counted from the backup itself, a drawer folder placed on
// home with the apps it holds; the import does its own conversion.
internal data class ImportSummary(
    // Apps, shortcuts and actions, those inside folders too.
    val icons: Int,
    val folders: Int,
    val widgets: Int,
    val pages: Int,
    // The missing apps' names, in the order the backup has them, one per
    // app; a nameless one goes by its package.
    val missingApps: List<String>
) {
    companion object {
        fun of(layout: ForeignLayout, installed: (packageName: String, userSerial: Long) -> Boolean): ImportSummary {
            val items = DrawerFolderItems.expanded(layout).items
            val missing = LinkedHashMap<Pair<String, Long>, String>()
            items.forEach { item ->
                val pkg = appPackage(item) ?: return@forEach
                val key = pkg to item.userSerial
                if (key !in missing && !installed(pkg, item.userSerial)) missing[key] = item.title.ifBlank { pkg }
            }
            return ImportSummary(
                icons = items.count { it.kind !in NOT_ICONS },
                folders = items.count { it.kind == ForeignKind.FOLDER },
                widgets = items.count { it.kind == ForeignKind.WIDGET },
                pages = pages(layout, items.filter { it.place == ForeignPlace.DESKTOP }),
                missingApps = missing.values.toList()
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

        // Real page numbers count the empty pages between, and those the
        // backup says it has; ids that only order the pages count the pages
        // used. No more than Supernova can have.
        private fun pages(layout: ForeignLayout, desktop: List<ForeignItem>): Int {
            val used = desktop.map { it.page }.filter { !layout.literalPages || it >= 0 }.distinct()
            val count = if (layout.literalPages) {
                maxOf((used.maxOrNull() ?: -1) + 1, layout.grid.pageCount ?: 0)
            } else {
                used.size
            }
            return count.coerceIn(1, LauncherRepository.MAX_PAGES)
        }

        private val NOT_ICONS = setOf(ForeignKind.FOLDER, ForeignKind.WIDGET)
        private const val ACTION_MAIN = "android.intent.action.MAIN"
        private const val CATEGORY_LAUNCHER = "android.intent.category.LAUNCHER"
    }
}
