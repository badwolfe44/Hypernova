package com.supernova.launcher.ui

// Where the home screen stood as the launcher was torn down to be rebuilt,
// for a theme change (dark mode, font size, language, accent) to come back
// to it with only the colours changed (#106): the home page, the drawer if
// it was open (its tab, and where that tab was scrolled to), and a folder
// left open. Carried in the activity's saved instance state only: nothing
// is written to the settings or the layout.
data class KeepPlace(
    val page: Int,
    val drawer: Drawer? = null,
    // The open folder: a home folder by its item's id, or a drawer folder
    // by its group's id. At most one is set.
    val homeFolder: String? = null,
    val drawerFolder: String? = null
) {

    // The open drawer's tab (tabKey) and that tab's place, as DrawerTabScroll
    // keeps it.
    data class Drawer(val tab: String, val spot: DrawerTabScroll.Spot)

    // The state as flat entries, for a Bundle; only Int and String values.
    fun entries(token: Long): Map<String, Any> = buildMap {
        put(KEY_TOKEN, token.toString())
        put(KEY_PAGE, page)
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
            val page = int(KEY_PAGE) ?: return null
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
        }
    }
}
