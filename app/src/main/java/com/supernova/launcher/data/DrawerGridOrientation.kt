package com.supernova.launcher.data

// The drawer's grid per screen orientation. Drawer grid (drawerColumns,
// drawerRows) is the portrait grid. Landscape has its own pair, each
// FOLLOW until set: a following count is the portrait one, laid out as
// before (DrawerController scales the columns to keep the portrait cell
// and cuts the rows to what fits). A set count is a landscape number,
// 0 for Auto as in portrait.
object DrawerGridOrientation {
    const val FOLLOW = -1

    // Both landscape counts left to the portrait grid (the default).
    fun followsPortrait(prefs: LauncherPrefs): Boolean =
        prefs.drawerColumnsLandscape < 0 && prefs.drawerRowsLandscape < 0

    // Landscape's own column count (0 = Auto), or null while it follows.
    fun landscapeColumns(prefs: LauncherPrefs): Int? = prefs.drawerColumnsLandscape.takeIf { it >= 0 }

    // Landscape's own row count (0 = Auto), or null while it follows.
    fun landscapeRows(prefs: LauncherPrefs): Int? = prefs.drawerRowsLandscape.takeIf { it >= 0 }

    // The column setting for the orientation: its own, else the portrait one.
    fun columns(prefs: LauncherPrefs, landscape: Boolean): Int =
        landscapeColumns(prefs)?.takeIf { landscape } ?: prefs.drawerColumns

    // The row setting for the orientation: its own, else the portrait one.
    fun rows(prefs: LauncherPrefs, landscape: Boolean): Int =
        landscapeRows(prefs)?.takeIf { landscape } ?: prefs.drawerRows
}
