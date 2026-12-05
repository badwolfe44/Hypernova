package com.supernova.launcher.data

import java.io.File

// Placeholder icons (#103): an app, or one of its shortcuts, on the home
// screen, the dock or in a folder whose app is not installed here stays in
// its place, greyed, instead of going. A backup brings such items, and so
// does a restore to a new phone while its apps are still being installed
// (B131). Each comes alive when its app is installed, and Remove missing
// apps takes away the ones not wanted. Pure, for tests.
internal object Placeholders {

    // An item that waits for an app: an app, or a shortcut that names one.
    // Launcher actions, folders and widgets never do.
    fun needsApp(item: LauncherItem): Boolean =
        (item.itemType == ItemType.APP || item.itemType == ItemType.SHORTCUT) && item.packageName != null

    // The app an item needs, as "serial/package".
    fun key(item: LauncherItem): String = "${item.userSerial}/${item.packageName}"

    // Every item whose app is missing becomes a placeholder; the rest stay
    // as they are. Each app is asked about once.
    fun marked(
        items: List<LauncherItem>,
        missing: (packageName: String, userSerial: Long) -> Boolean
    ): List<LauncherItem> {
        val asked = HashMap<String, Boolean>()
        return items.map { item ->
            val pkg = item.packageName
            if (item.placeholder || !needsApp(item) || pkg == null) return@map item
            if (asked.getOrPut(key(item)) { missing(pkg, item.userSerial) }) item.copy(placeholder = true) else item
        }
    }

    // Every placeholder whose app is installed now comes alive.
    fun revived(
        items: List<LauncherItem>,
        installed: (packageName: String, userSerial: Long) -> Boolean
    ): List<LauncherItem> {
        val asked = HashMap<String, Boolean>()
        return items.map { item ->
            val pkg = item.packageName
            if (!item.placeholder || pkg == null) return@map item
            if (asked.getOrPut(key(item)) { installed(pkg, item.userSerial) }) item.copy(placeholder = false) else item
        }
    }

    // A restored or imported layout as this phone has it: an item whose app
    // is not installed waits for it, and one the backup kept waiting whose
    // app is here comes alive.
    fun settled(
        items: List<LauncherItem>,
        installed: (packageName: String, userSerial: Long) -> Boolean
    ): List<LauncherItem> {
        val asked = HashMap<String, Boolean>()
        val isInstalled = { pkg: String, serial: Long -> asked.getOrPut("$serial/$pkg") { installed(pkg, serial) } }
        return revived(marked(items) { pkg, serial -> !isInstalled(pkg, serial) }, isInstalled)
    }

    fun count(items: List<LauncherItem>): Int = items.count { it.placeholder }

    // Remove missing apps: every placeholder goes. A folder they leave with
    // one item gives way to it and an empty one goes, as an uninstall's do
    // (PackageRemoval).
    fun removed(current: LauncherModel): LauncherModel {
        val gone = current.items.filter { it.placeholder }
        if (gone.isEmpty()) return current
        val goneIds = gone.mapTo(HashSet()) { it.id }
        val touchedFolders = gone.mapNotNullTo(LinkedHashSet()) { it.folderId }
        var next = current.copy(items = current.items.filterNot { it.id in goneIds })
        // Innermost first: a folder inside another that gives way changes
        // what the outer one holds (#369).
        touchedFolders.sortedByDescending { NestedFolders.holders(next.items, it).size }
            .forEach { next = LauncherRepository.withSparseFolderDissolved(next, it) }
        return next.copy(items = NestedFolders.withEmptyFoldersRemoved(next.items))
    }
}

// Whether the layout came to this phone with a restore (B131): Android's
// cloud backup and device transfer bring the files, but never the no-backup
// folder, where the launcher leaves a mark once it has settled a layout
// here. An app list (AppListCache) kept there means a launcher that ran here
// before the mark existed: an update, not a restore. On a restore, the apps
// not installed yet wait as placeholders rather than going as uninstalled.
internal class RestoreMark(noBackupDir: File) {

    private val mark = File(noBackupDir, MARK)
    private val appList = File(noBackupDir, AppListCache.FILE)

    // Asked before anything here writes the app list.
    fun restored(): Boolean = !mark.exists() && !appList.exists()

    fun settle() {
        if (!mark.exists()) com.supernova.launcher.runLogged("mark the layout settled") { mark.createNewFile() }
    }

    private companion object {
        const val MARK = "layout_settled"
    }
}
