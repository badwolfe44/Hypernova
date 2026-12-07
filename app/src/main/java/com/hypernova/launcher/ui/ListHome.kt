package com.hypernova.launcher.ui

import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.LauncherModel
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.theme.StyleConfig
import java.text.Collator

// Home screen's Style (#134): Grid, the pages of icons, or List, a plain
// list of the user's favourite apps by name (ListHomeView) standing where
// the pages stand, or Tiles, the same favourites as a Start screen of
// coloured tiles (ListHomeView's tile look). The dock, the gestures, the drawer and the At a glance
// header stay as they are. The grid is never touched by List: its pages stay
// bound under the list, so switching back shows them exactly as they were.
//
// The style, the icons switch and the favourites are kept in the style
// settings (StyleConfig), as LauncherPrefs has no room for another field (a
// JVM method takes at most 255 arguments); they go in backups with them.
enum class HomeStyle { GRID, LIST, TILES, MOSAIC }

object ListHome {

    // The letters of the strip along the list's edge; each opens the drawer
    // at its apps.
    val LETTERS: List<String> = ('A'..'Z').map(Char::toString)

    fun style(styleConfig: String): HomeStyle = StyleConfig.decode(styleConfig).let {
        when {
            it.extras.mosaicHome -> HomeStyle.MOSAIC
            it.extras.tileHome -> HomeStyle.TILES
            it.listHome -> HomeStyle.LIST
            else -> HomeStyle.GRID
        }
    }

    fun style(prefs: LauncherPrefs): HomeStyle = style(prefs.styleConfig)

    // List or Tiles: the favourites stand where the pages stand.
    fun enabled(prefs: LauncherPrefs): Boolean = style(prefs) != HomeStyle.GRID

    fun tiles(prefs: LauncherPrefs): Boolean = style(prefs) == HomeStyle.TILES

    fun mosaic(prefs: LauncherPrefs): Boolean = style(prefs) == HomeStyle.MOSAIC

    fun icons(styleConfig: String): Boolean = StyleConfig.decode(styleConfig).listHomeIcons

    fun icons(prefs: LauncherPrefs): Boolean = icons(prefs.styleConfig)

    // The favourites' keys in the list's order; null while none have been
    // chosen yet (List never shown), which seed fills in.
    fun favourites(styleConfig: String): List<String>? = StyleConfig.decode(styleConfig).listHomeApps

    // The style set, the rest of the style settings kept.
    fun styleInto(styleConfig: String, style: HomeStyle): String = StyleConfig.decode(styleConfig).let {
        it.copy(
            listHome = style == HomeStyle.LIST,
            extras = it.extras.copy(tileHome = style == HomeStyle.TILES, mosaicHome = style == HomeStyle.MOSAIC)
        ).encode()
    }

    fun iconsInto(styleConfig: String, on: Boolean): String =
        StyleConfig.decode(styleConfig).copy(listHomeIcons = on).encode()

    fun favouritesInto(styleConfig: String, keys: List<String>): String =
        StyleConfig.decode(styleConfig).copy(listHomeApps = cleaned(keys)).encode()

    // Favourites as they are kept: none blank, none twice.
    fun cleaned(keys: List<String>): List<String> = keys.filter { it.isNotBlank() }.distinct()

    // The style settings with one edit made to the favourites they hold.
    fun edited(styleConfig: String, change: (List<String>) -> List<String>): String =
        favouritesInto(styleConfig, change(favourites(styleConfig).orEmpty()))

    // The list's own favourites writes on their way to the store, in the
    // order made: the favourites before the first, then each one's. Each
    // edit builds on the one before it (base), as the store's copy does,
    // and until the last one's favourites come back those of the stages
    // before it are stale, the rows already showing the later ones.
    // Favourites that are none of these (changed from elsewhere) end the
    // wait and show as they are.
    class Writes {
        private val ahead = ArrayDeque<List<String>?>()

        fun base(stored: List<String>?): List<String>? = if (ahead.isEmpty()) stored else ahead.last()

        fun wrote(stored: List<String>?, keys: List<String>) {
            if (ahead.isEmpty()) ahead.addLast(stored)
            ahead.addLast(keys)
        }

        fun stale(stored: List<String>?): Boolean {
            val at = ahead.lastIndexOf(stored)
            if (at < 0 || at == ahead.lastIndex) {
                ahead.clear()
                return false
            }
            repeat(at) { ahead.removeFirst() }
            return true
        }
    }

    // An app's key, as the hidden-apps list keys it: one per launchable
    // activity and profile.
    fun key(app: LaunchableApp): String = "${app.userSerial}/${app.packageName}/${app.className}"

    private fun key(item: LauncherItem): String? {
        if (item.itemType != ItemType.APP || item.placeholder) return null
        val pkg = item.packageName ?: return null
        val cls = item.className ?: return null
        return "${item.userSerial}/$pkg/$cls"
    }

    // The favourites the first time List shows: the apps on the home page
    // (the default one) in reading order, then the dock's in its order. A
    // folder's apps stand in its place, in the folder's order. Shortcuts,
    // widgets and apps not installed yet (placeholders) are left out, and an
    // app placed twice counts once.
    fun seed(model: LauncherModel): List<String> {
        val members = model.items.filter { it.container == ContainerType.FOLDER }
            .groupBy { it.folderId }
        fun expand(item: LauncherItem): List<String> = if (item.itemType == ItemType.FOLDER) {
            members[item.id].orEmpty().sortedBy { it.rank }.mapNotNull(::key)
        } else {
            listOfNotNull(key(item))
        }
        val page = model.items
            .filter { it.container == ContainerType.WORKSPACE && it.page == model.defaultPage }
            .sortedWith(compareBy({ it.cellY }, { it.cellX }))
        val dock = model.items.filter { it.container == ContainerType.DOCK }.sortedBy { it.rank }
        return (page + dock).flatMap(::expand).distinct()
    }

    // The favourites as the list shows them: in their order, those
    // installed now, none twice, and none from the private space (it would
    // show while the space is locked).
    fun shown(apps: List<LaunchableApp>, keys: List<String>): List<LaunchableApp> {
        val byKey = apps.filterNot { it.privateSpace }.associateBy(::key)
        return keys.distinct().mapNotNull { byKey[it] }
    }

    // The favourites after the picker's changes: those kept stay where they
    // were, newly ticked ones go on the end in the picker's order, and
    // unticked ones come out. Keys the picker didn't list (an app gone for
    // now, a hidden one) are kept.
    fun withTicks(keys: List<String>, ticks: List<Pair<String, Boolean>>): List<String> {
        val off = ticks.filterNot { it.second }.map { it.first }.toSet()
        val kept = keys.filterNot { it in off }
        val added = ticks.filter { it.second && it.first !in kept }.map { it.first }
        return (kept + added).distinct()
    }

    // The favourites with the shown ones put in a new order (a drag, a Move
    // up or down). The keys the list doesn't show keep their places among
    // them, so an app away for now comes back where it was.
    fun reordered(keys: List<String>, shownInOrder: List<String>): List<String> {
        val shown = shownInOrder.toSet()
        val next = shownInOrder.iterator()
        return keys.distinct().map { if (it in shown && next.hasNext()) next.next() else it }
    }

    // A list with the entry at [from] moved to [to].
    fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }

    // Which of the drawer's sections a letter of the strip opens at: the
    // one of that letter, else the first after it in the drawer's order (or
    // the last, at the end). Null when the drawer has no sections (an order
    // not by name). [descending] for the drawer's Z to A.
    fun sectionFor(
        letter: String,
        labels: List<String>,
        descending: Boolean = false,
        collator: Collator = primaryCollator()
    ): Int? {
        if (labels.isEmpty()) return null
        labels.indexOfFirst { collator.compare(it, letter) == 0 }.takeIf { it >= 0 }?.let { return it }
        val after = labels.indexOfFirst {
            val order = collator.compare(it, letter)
            if (descending) order < 0 else order > 0
        }
        return if (after >= 0) after else labels.lastIndex
    }

    fun primaryCollator(): Collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
}
