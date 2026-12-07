package com.hypernova.launcher.data

import kotlin.math.max

// Replace a dead widget in place: a home screen widget whose provider is gone
// gives its spot to a widget picked from its tile or its menu. The new widget
// takes the old one's cells, grown to its own minimum size where those are
// too small for it, and the old item goes in the same write.
object WidgetReplace {

    // Where the new widget may go, best first. The old cells when they are big
    // enough; else grown to the minimum (never past the grid), from the old
    // top-left corner, then from its other corners, and the old cells last, as
    // the nearest size there is room for when no grown one is free.
    fun candidates(
        old: WorkspaceGeometry.CellRect,
        minSpanX: Int,
        minSpanY: Int,
        cols: Int,
        rows: Int
    ): List<WorkspaceGeometry.CellRect> {
        val oldWidth = old.right - old.left
        val oldHeight = old.bottom - old.top
        val width = max(oldWidth, minSpanX.toFloat()).coerceAtMost(cols.toFloat())
        val height = max(oldHeight, minSpanY.toFloat()).coerceAtMost(rows.toFloat())
        if (width <= oldWidth && height <= oldHeight) return listOf(old)
        val lefts = listOf(old.left, old.right - width).map { it.coerceIn(0f, cols - width) }
        val tops = listOf(old.top, old.bottom - height).map { it.coerceIn(0f, rows - height) }
        val grown = tops.flatMap { top ->
            lefts.map { left -> WorkspaceGeometry.CellRect(left, top, left + width, top + height) }
        }
        return (grown + old).distinct()
    }

    // The model with `old` swapped for `widget` on the first free candidate,
    // at the old item's place in the stacking order. Items already under the
    // old widget were let in there, so they don't stop it, as with a resize.
    fun replaced(
        model: LauncherModel,
        old: LauncherItem,
        widget: LauncherItem,
        minSpanX: Int,
        minSpanY: Int,
        cols: Int,
        rows: Int
    ): LauncherModel {
        val oldRect = WorkspaceGeometry.itemRect(old, cols, rows)
        val underneath = WorkspaceGeometry.idsOverlapping(model, old.page, oldRect, cols, rows)
        val ignoreItems = WorkspaceGeometry.allowPlacementOverlap || WorkspaceGeometry.resizeOverItems()
        val area = candidates(oldRect, minSpanX, minSpanY, cols, rows).first { area ->
            area == oldRect || WorkspaceGeometry.isAreaFree(
                model, old.page, area, cols, rows, underneath + old.id, ignoreItems
            )
        }
        val placed = WorkspaceGeometry.widgetOn(widget.copy(page = old.page, container = old.container), area)
        return model.copy(items = model.items.map { if (it.id == old.id) placed else it })
    }
}
