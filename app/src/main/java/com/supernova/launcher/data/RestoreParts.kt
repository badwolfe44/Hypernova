package com.supernova.launcher.data

// What a restore brings back from Supernova's own backup (#110): the home
// screen layout, the settings, or both, as it always did. The file keeps the
// two apart (its model and its prefs), so nothing about it changes.
//
// The layout is the model: icons, folders, widgets, pages, feed cards and
// per-app looks. The grid sizes that hold it travel with it, whichever way:
// icons placed on a 6 x 7 grid would land off a 5 x 5 one.
enum class RestoreParts {
    BOTH, LAYOUT, SETTINGS;

    val layout: Boolean get() = this != SETTINGS
    val settings: Boolean get() = this != LAYOUT

    // The settings to write: the backup's, the current ones, or one with
    // the other's grid.
    fun prefs(backup: LauncherPrefs, current: LauncherPrefs): LauncherPrefs = when (this) {
        BOTH -> backup
        LAYOUT -> withGrid(current, backup)
        SETTINGS -> withGrid(backup, current)
    }

    companion object {
        // The grid's settings as a backup's prefs name them: those withGrid
        // copies.
        internal val GRID_KEYS = setOf("gridCols", "gridRows", "subgrid", "dockCount", "dockPages")

        // `into` with the grid that holds `from`'s layout.
        internal fun withGrid(into: LauncherPrefs, from: LauncherPrefs): LauncherPrefs = into.copy(
            gridCols = from.gridCols,
            gridRows = from.gridRows,
            subgrid = from.subgrid,
            dockCount = from.dockCount,
            dockPages = from.dockPages
        )
    }
}
