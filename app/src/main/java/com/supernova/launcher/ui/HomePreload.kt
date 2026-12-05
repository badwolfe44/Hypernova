package com.supernova.launcher.ui

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.NestedFolders
import com.supernova.launcher.ui.theme.StyleConfig

// Load all home pages at start (#115). Off, as before, the launcher makes
// ready only what its first frame draws, the default page and the dock
// (LauncherViewModel.firstFrameApps): another page's icons rendered as it
// was first swiped to and popped in one by one. On, once the first frame is
// drawn, every page's icons render behind it, the pages nearest the default
// one first, for as long as the icon cache has room.
object HomePreload {

    // Kept in the style settings (StyleConfig), as LauncherPrefs has no room
    // for another field; settings and backups from before it read as off.
    fun enabled(prefs: LauncherPrefs): Boolean = StyleConfig.decode(prefs.styleConfig).loadAllPages

    // The style settings' text with the switch set, all else kept.
    fun into(styleConfig: String, on: Boolean): String =
        StyleConfig.decode(styleConfig).copy(loadAllPages = on).encode()

    // Every page, by how many swipes it is from the default page, the one to
    // its right before the one to its left. While the pages loop, the last
    // page is one swipe left of the first.
    fun pageOrder(defaultPage: Int, pageCount: Int, looping: Boolean): List<Int> {
        if (pageCount <= 0) return emptyList()
        val start = defaultPage.coerceIn(0, pageCount - 1)
        fun distance(page: Int): Int {
            val straight = kotlin.math.abs(page - start)
            return if (looping) minOf(straight, pageCount - straight) else straight
        }
        // Reached by swiping left: while looping, when going right would
        // take more swipes than its distance.
        fun leftOfStart(page: Int): Boolean =
            if (looping) (page - start + pageCount) % pageCount != distance(page) else page < start
        return (0 until pageCount).sortedWith(compareBy<Int>({ distance(it) }, { leftOfStart(it) }))
    }

    // The items whose icons a page's bind draws, page by page in that order:
    // its apps and shortcuts, and the members of its folders (a folder's
    // preview draws theirs), nested ones too. A widget draws no icon, and a
    // placeholder's app isn't there to draw from.
    fun items(model: LauncherModel, looping: Boolean): List<LauncherItem> {
        val byPage = model.items.filter { it.container == ContainerType.WORKSPACE }.groupBy { it.page }
        return pageOrder(model.defaultPage, model.pageCount, looping).flatMap { page ->
            val placed = byPage[page].orEmpty().sortedWith(compareBy({ it.cellY }, { it.cellX }))
            val members = placed.filter { it.itemType == ItemType.FOLDER }
                .flatMap { NestedFolders.contents(model.items, it.id) }
            (placed + members).filter { drawsAnAppIcon(it) }
        }
    }

    private fun drawsAnAppIcon(item: LauncherItem): Boolean =
        (item.itemType == ItemType.APP || item.itemType == ItemType.SHORTCUT) &&
            !item.placeholder && item.packageName != null && item.className != null

    // The shortcuts among them, whose own pictures the activity keeps
    // (ItemIcons.shortcutLook), at most `max` of them.
    fun shortcuts(model: LauncherModel, looping: Boolean, max: Int): List<LauncherItem> {
        val byPage = model.items.filter {
            it.container == ContainerType.WORKSPACE && it.itemType == ItemType.SHORTCUT
        }.groupBy { it.page }
        return pageOrder(model.defaultPage, model.pageCount, looping)
            .flatMap { byPage[it].orEmpty() }
            .take(max)
    }

    // Whether the icon cache takes more: the warm stops at three quarters
    // full, so pages further off never push out the icons in front, nor
    // the room the drawer's own icons need.
    fun hasRoom(usedKb: Int, maxKb: Int): Boolean = usedKb < maxKb - maxKb / ROOM_KEPT

    private const val ROOM_KEPT = 4

    // Shortcut pictures made ready at most: half of what the screen keeps
    // (ItemIcons' SHORTCUT_LOOKS, 128), so the pages in view keep theirs.
    const val SHORTCUTS_MAX = 64
}
