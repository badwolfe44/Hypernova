package com.hypernova.launcher.ui

import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.WorkspaceGeometry

// Where a page's items sit in its page-overview thumbnail (#79), worked out
// from the layout model rather than a live page view: every page gets one,
// however far it is from the page in view. Pure, for tests.
object PageThumbLayout {

    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    class Placed(val item: LauncherItem, val box: Box)

    // The page's home items, already fitted to the grid in use
    // (WorkspaceGeometry.fitted), in a width x height thumbnail with `inset`
    // kept clear on every side. Model order, so what overlaps stacks as on
    // the page itself.
    fun placed(
        items: List<LauncherItem>,
        page: Int,
        cols: Int,
        rows: Int,
        width: Float,
        height: Float,
        inset: Float
    ): List<Placed> {
        if (cols <= 0 || rows <= 0) return emptyList()
        val cellW = (width - 2 * inset) / cols
        val cellH = (height - 2 * inset) / rows
        if (cellW <= 0f || cellH <= 0f) return emptyList()
        return items
            .filter { it.container == ContainerType.WORKSPACE && it.page == page }
            .map { item ->
                val rect = WorkspaceGeometry.itemRect(item, cols, rows)
                Placed(
                    item,
                    Box(
                        inset + rect.left * cellW,
                        inset + rect.top * cellH,
                        inset + rect.right * cellW,
                        inset + rect.bottom * cellH
                    )
                )
            }
    }

    // An icon's square: `fraction` of its box's shorter side, centred in it.
    fun iconBox(box: Box, fraction: Float): Box {
        val side = minOf(box.width, box.height) * fraction
        val left = box.left + (box.width - side) / 2f
        val top = box.top + (box.height - side) / 2f
        return Box(left, top, left + side, top + side)
    }
}
