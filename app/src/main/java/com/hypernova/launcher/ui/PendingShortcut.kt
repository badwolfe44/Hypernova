package com.hypernova.launcher.ui

import android.os.Bundle
import com.hypernova.launcher.data.WorkspaceGeometry

// A shortcut row whose app's shortcut screen is open: the app that answers,
// and where the row was dropped (null for a tap). Kept in the activity's
// saved state as PendingWidget is, so an answer that reaches a process
// started for it still lands on the dropped cell rather than on a free one
// (B137, #107). Only for as long as the screen is up; nothing is stored.
internal data class PendingShortcut(
    val creator: String,
    val cell: ShortcutPlacer.DropCell?
) {
    fun toBundle(): Bundle = Bundle().apply {
        putString(CREATOR, creator)
        cell ?: return@apply
        putIntArray(CELL, intArrayOf(cell.page, cell.cellX, cell.cellY))
        putFloatArray(AT, floatArrayOf(cell.workspaceX ?: Float.NaN, cell.workspaceY ?: Float.NaN))
        putStringArray(MOVE_IDS, cell.displace.map { it.itemId }.toTypedArray())
        putIntArray(MOVE_X, cell.displace.map { it.dCellX }.toIntArray())
        putIntArray(MOVE_Y, cell.displace.map { it.dCellY }.toIntArray())
        putBooleanArray(MOVE_SNAP, cell.displace.map { it.snapToCell }.toBooleanArray())
    }

    companion object {
        private const val CREATOR = "creator"
        private const val CELL = "cell"
        private const val AT = "at"
        private const val MOVE_IDS = "move_ids"
        private const val MOVE_X = "move_x"
        private const val MOVE_Y = "move_y"
        private const val MOVE_SNAP = "move_snap"

        // Null for an empty bundle (nothing was pending, or saved state from
        // a version that kept none).
        fun fromBundle(state: Bundle): PendingShortcut? = decode(
            state.getString(CREATOR),
            state.getIntArray(CELL),
            state.getFloatArray(AT),
            state.getStringArray(MOVE_IDS),
            state.getIntArray(MOVE_X),
            state.getIntArray(MOVE_Y),
            state.getBooleanArray(MOVE_SNAP)
        )

        // The bundle's fields, read on their own so they can be checked
        // without a device. A missing or short cell is a tap: a free cell is
        // found when the answer comes, as it was before this was kept.
        fun decode(
            creator: String?,
            cell: IntArray?,
            at: FloatArray?,
            ids: Array<String>?,
            dx: IntArray?,
            dy: IntArray?,
            snap: BooleanArray?
        ): PendingShortcut? {
            if (creator.isNullOrEmpty()) return null
            val drop = cell?.takeIf { it.size == CELL_FIELDS }?.let { (page, cellX, cellY) ->
                val moveIds = ids.orEmpty()
                val moveX = dx ?: IntArray(0)
                val moveY = dy ?: IntArray(0)
                val moves = moveIds.indices.filter { it < moveX.size && it < moveY.size }.map { i ->
                    WorkspaceGeometry.ReorderMove(moveIds[i], moveX[i], moveY[i], snap?.getOrNull(i) ?: false)
                }
                ShortcutPlacer.DropCell(
                    page, cellX, cellY,
                    workspaceX = at?.getOrNull(0)?.takeUnless { it.isNaN() },
                    workspaceY = at?.getOrNull(1)?.takeUnless { it.isNaN() },
                    displace = moves
                )
            }
            return PendingShortcut(creator, drop)
        }

        // page, cellX, cellY
        private const val CELL_FIELDS = 3
    }
}
