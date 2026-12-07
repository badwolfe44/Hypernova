package com.hypernova.launcher.ui

// Where the home screen stood as the launcher was torn down to be rebuilt,
// for a theme change (dark mode, font size, language, accent) to come back
// to it with only the colours changed (#106): the home page, the drawer if
// it was open (its tab, and where that tab was scrolled to), and a folder
// left open. Carried in the activity's saved instance state only: nothing
// is written to the settings or the layout.
data class KeepPlace(
    // null: the pager is already where it should be (a reset to home moved
    // it, see keptThrough).
    val page: Int?,
    val drawer: Drawer? = null,
    // The open folder: a home folder by its item's id, or a drawer folder
    // by its group's id. At most one is set.
    val homeFolder: String? = null,
    val drawerFolder: String? = null
) {

    // The open drawer's tab (tabKey) and that tab's place, as DrawerTabScroll
    // keeps it.
    data class Drawer(val tab: String, val spot: DrawerTabScroll.Spot)

    val isEmpty: Boolean
        get() = page == null && drawer == null && homeFolder == null && drawerFolder == null

    // What a reset to home (a home press, the screen going off) leaves of a
    // place still to be put back: the page when that reset keeps the page
    // (a press made in another app, #317), the drawer when it spares the
    // drawer (Close drawer on launch off with Remember position on). A
    // folder it always closes. null when nothing is left.
    fun keptThrough(keepPage: Boolean, keepDrawer: Boolean): KeepPlace? =
        KeepPlace(page.takeIf { keepPage }, drawer.takeIf { keepDrawer }).takeUnless { it.isEmpty }

    // The state as flat entries, for a Bundle; only Int and String values.
    fun entries(token: Long): Map<String, Any> = buildMap {
        put(KEY_TOKEN, token.toString())
        page?.let { put(KEY_PAGE, it) }
        drawer?.let {
            put(KEY_DRAWER_TAB, it.tab)
            put(KEY_DRAWER_ITEM, it.spot.item)
            put(KEY_DRAWER_OFFSET, it.spot.offset)
            put(KEY_DRAWER_PAGE, it.spot.page)
        }
        homeFolder?.let { put(KEY_HOME_FOLDER, it) }
        drawerFolder?.let { put(KEY_DRAWER_FOLDER, it) }
    }

    companion object {
        private const val PREFIX = "keepPlace."
        const val KEY_TOKEN = PREFIX + "token"
        const val KEY_PAGE = PREFIX + "page"
        const val KEY_DRAWER_TAB = PREFIX + "drawerTab"
        const val KEY_DRAWER_ITEM = PREFIX + "drawerItem"
        const val KEY_DRAWER_OFFSET = PREFIX + "drawerOffset"
        const val KEY_DRAWER_PAGE = PREFIX + "drawerPage"
        const val KEY_HOME_FOLDER = PREFIX + "homeFolder"
        const val KEY_DRAWER_FOLDER = PREFIX + "drawerFolder"
        // Which save of the activity's state this is, for a place that
        // changed after it was saved (the activity writes and reads it).
        const val KEY_SAVE = PREFIX + "save"

        // The drawer's tabs by what they stand for: All, Work, Private, or a
        // group by its id (its name can change, its id can't).
        const val TAB_ALL = "all"
        const val TAB_WORK = "work"
        const val TAB_PRIVATE = "private"
        private const val TAB_GROUP = "group:"

        fun groupTab(id: String): String = TAB_GROUP + id

        // Back from the entries. Only a state saved by this same process
        // (token) is used: one the system hands back after the process was
        // killed is a cold start, which opens as one always has. null when
        // there is nothing to come back to, or the state is not ours.
        fun read(token: Long, int: (String) -> Int?, string: (String) -> String?): KeepPlace? {
            if (string(KEY_TOKEN) != token.toString()) return null
            val page = int(KEY_PAGE)
            val tab = string(KEY_DRAWER_TAB)
            val drawer = tab?.let {
                Drawer(
                    it,
                    DrawerTabScroll.Spot(
                        int(KEY_DRAWER_ITEM) ?: 0, int(KEY_DRAWER_OFFSET) ?: 0, int(KEY_DRAWER_PAGE) ?: 0
                    )
                )
            }
            return KeepPlace(page, drawer, string(KEY_HOME_FOLDER), string(KEY_DRAWER_FOLDER))
                .takeUnless { it.isEmpty }
        }
    }
}
