package com.hypernova.launcher.ui

import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.LauncherModel
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.NestedFolders
import com.hypernova.launcher.ui.theme.StyleConfig

// Load all home pages at start (#115). Off, as before, the launcher makes
// ready only what its first frame draws, the default page and the dock
// (LauncherViewModel.firstFrameApps): another page's icons rendered as it
// was first swiped to and popped in one by one. On, once the first frame is
// drawn, every page's icons render behind it, the pages nearest the default
// one first, for as long as the icon cache has room.
object HomePreload {

    // Kept in the style settings (StyleConfig), as LauncherPrefs has no room
    // for another field; settings and backups from before it read as off.
    // Never in Low-spec mode (LauncherModes), whose phones are short of
    // memory for every page's icons.
    fun enabled(prefs: LauncherPrefs): Boolean =
        StyleConfig.decode(prefs.styleConfig).loadAllPages && !LauncherModes.lowSpec(prefs)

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
    fun items(model: LauncherModel, looping: Boolean): List<LauncherItem> =
        drawn(model, looping).filter { drawsAnAppIcon(it) }

    // Each page's placed items, top row first, then its folders' members.
    private fun drawn(model: LauncherModel, looping: Boolean): List<LauncherItem> {
        val byPage = model.items.filter { it.container == ContainerType.WORKSPACE }.groupBy { it.page }
        return pageOrder(model.defaultPage, model.pageCount, looping).flatMap { page ->
            val placed = byPage[page].orEmpty().sortedWith(compareBy({ it.cellY }, { it.cellX }))
            placed + placed.filter { it.itemType == ItemType.FOLDER }
                .flatMap { NestedFolders.contents(model.items, it.id) }
        }
    }

    private fun drawsAnAppIcon(item: LauncherItem): Boolean =
        (item.itemType == ItemType.APP || item.itemType == ItemType.SHORTCUT) &&
            !item.placeholder && item.packageName != null && item.className != null

    // The shortcuts among them, whose own pictures the activity keeps
    // (ItemIcons.shortcutLook), at most `max` of them: those placed on a
    // page and those in its folders, whose previews draw them the same way.
    fun shortcuts(model: LauncherModel, looping: Boolean, max: Int): List<LauncherItem> =
        drawn(model, looping).filter { it.itemType == ItemType.SHORTCUT }.take(max)

    // Goes through the items in order (AppCatalog.warmPlacedIcons). One
    // already cached passes at once, however full the cache is: the drawer's
    // own warm fills it too, and that must not stop the pages in front from
    // being looked at. One to render is rendered while what this warm has
    // itself added stays under three quarters of the cache (hasRoom), so its
    // pages further off never push out its icons in front. `render` returns
    // the size it added in KB, null for nothing. Returns how many it went
    // through before it stopped.
    fun warm(
        items: List<LauncherItem>,
        maxKb: Int,
        cached: (LauncherItem) -> Boolean,
        render: (LauncherItem) -> Int?
    ): Int {
        var addedKb = 0
        var done = 0
        for (item in items) {
            if (!cached(item)) {
                if (!hasRoom(addedKb, maxKb)) break
                addedKb += render(item) ?: 0
            }
            done++
        }
        return done
    }

    // Whether the warm renders more: what it has added stays under three
    // quarters of the cache, a quarter kept for the rest of the launcher.
    fun hasRoom(addedKb: Int, maxKb: Int): Boolean = addedKb < maxKb - maxKb / ROOM_KEPT

    private const val ROOM_KEPT = 4

    // Shortcut pictures made ready at most: half of what the screen keeps
    // (ItemIcons' SHORTCUT_LOOKS, 128), so the pages in view keep theirs.
    const val SHORTCUTS_MAX = 64
}
