package com.supernova.launcher.ui.settings.preview

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.data.WorkspaceGeometry
import kotlin.math.floor

// The Home settings preview's own row: the apps, shortcuts and folders of
// the home page's first row of icons, as the dock preview shows the real
// dock, so the size and label bars are judged on the user's own layout.
object HomeRowPick {

    // One place per grid column, null where the row has a gap (or a
    // widget); the topmost row of the default page that holds an icon, as
    // the home screen fits it to the grid (WorkspaceGeometry.fitted). Null
    // when that page has no icons at all: the strip shows sample apps.
    fun firstRow(model: LauncherModel, cols: Int, rows: Int): List<LauncherItem?>? {
        if (cols <= 0 || rows <= 0) return null
        val fitted = WorkspaceGeometry.fitted(model, cols, rows)
        val page = fitted.defaultPage.coerceIn(0, (fitted.pageCount - 1).coerceAtLeast(0))
        // Each icon by the cell its top-left corner sits in: a large icon's
        // first cell, a subgrid icon's nearest.
        val placed = fitted.items
            .filter { it.container == ContainerType.WORKSPACE && it.page == page && it.itemType != ItemType.WIDGET }
            .map { item ->
                val rect = WorkspaceGeometry.itemRect(item, cols, rows)
                val col = floor(rect.left + HALF).toInt().coerceIn(0, cols - 1)
                val row = floor(rect.top + HALF).toInt().coerceIn(0, rows - 1)
                Placed(item, col, row, rect.left)
            }
        val top = placed.minOfOrNull { it.row } ?: return null
        val slots = arrayOfNulls<LauncherItem>(cols)
        placed.filter { it.row == top }
            .sortedBy { it.left }
            .forEach { if (slots[it.col] == null) slots[it.col] = it.item }
        return slots.toList()
    }

    private class Placed(val item: LauncherItem, val col: Int, val row: Int, val left: Float)

    private const val HALF = 0.5f
}
