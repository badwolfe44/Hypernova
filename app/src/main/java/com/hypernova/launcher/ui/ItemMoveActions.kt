package com.hypernova.launcher.ui

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.data.AccessibleMoves
import com.hypernova.launcher.data.AccessibleMoves.Move
import com.hypernova.launcher.data.AccessibleMoves.Place
import com.hypernova.launcher.data.AppOverride
import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.WorkspaceGeometry

// Moving a home screen icon is a long-press and a drag, which a screen
// reader or a switch can't perform. Each dock and desktop icon offers the
// same moves as actions instead: a cell over, a page over, into the dock or
// out of it. The actions are listed only when an accessibility service asks
// for the icon, so they cost a bound icon nothing.
class ItemMoveActions(private val host: Host) {

    interface Host {
        fun state(): LauncherUiState
        fun moveToCell(itemId: String, target: AccessibleMoves.Target.Cell)
        fun moveToDock(itemId: String, rank: Int)
        fun moveIntoFolder(itemId: String, folderId: String)
        // A widget's new cells; done says whether there was room for them.
        fun placeWidget(itemId: String, rect: WorkspaceGeometry.CellRect, done: (Boolean) -> Unit)
        // A widget to the same cells on another page, found free already.
        fun moveWidgetToPage(itemId: String, page: Int, rect: WorkspaceGeometry.CellRect)
        fun announce(message: Int)
        fun announce(message: String)
        // The activity, for the Move to list's dialog: a widget's view is
        // built on the application context, which has no window to show a
        // dialog in.
        fun dialogContext(): Context
        // An icon's rename, the name it is shown and read by.
        fun overrideFor(item: LauncherItem): AppOverride?
    }

    fun attach(view: View, itemId: String) {
        ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                offered(itemId).forEach { move ->
                    val (id, label) = ACTIONS.getValue(move)
                    info.addAction(AccessibilityActionCompat(id, host.context.getString(label)))
                }
                addListAction(host, info, itemId)
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                if (action == R.id.a11y_move_to_list && hasPlaces(itemId)) {
                    showMoveTo(this@ItemMoveActions.host.dialogContext(), itemId)
                    return true
                }
                val move = MOVES_BY_ACTION[action] ?: return super.performAccessibilityAction(host, action, args)
                perform(itemId, move)
                return true
            }
        })
    }

    // A widget is moved and resized by dragging its frame. As actions: a
    // cell over in each direction, and a cell wider, narrower, taller or
    // shorter (from its right and bottom edges), each only where the grid
    // has room for it; and to the page before or after, at its size, the
    // way an icon goes there.
    fun attachWidget(view: View, itemId: String) {
        ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                widgetChanges(itemId).forEach { change ->
                    info.addAction(AccessibilityActionCompat(change.action, host.context.getString(change.label)))
                }
                widgetPageMoves(itemId).forEach { move ->
                    val (id, label) = ACTIONS.getValue(move)
                    info.addAction(AccessibilityActionCompat(id, host.context.getString(label)))
                }
                addListAction(host, info, itemId)
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                if (action == R.id.a11y_move_to_list && hasPlaces(itemId)) {
                    showMoveTo(this@ItemMoveActions.host.dialogContext(), itemId)
                    return true
                }
                val pageMove = MOVES_BY_ACTION[action]?.takeIf { it in widgetPageMoves(itemId) }
                if (pageMove != null) {
                    performWidgetPageMove(host, itemId, pageMove)
                    return true
                }
                val change = widgetChanges(itemId).firstOrNull { it.action == action }
                    ?: return super.performAccessibilityAction(host, action, args)
                this@ItemMoveActions.host.placeWidget(itemId, change.rect) { placed ->
                    val said = when {
                        !placed -> R.string.a11y_no_room
                        change.resizes -> R.string.a11y_resized
                        else -> R.string.a11y_moved
                    }
                    this@ItemMoveActions.host.announce(said)
                }
                return true
            }
        })
    }

    private class WidgetChange(
        val action: Int,
        val label: Int,
        val rect: WorkspaceGeometry.CellRect,
        val resizes: Boolean
    )

    private fun widgetChanges(itemId: String): List<WidgetChange> {
        val state = host.state()
        val widget = movable(state, itemId)
            ?.takeIf { it.container == ContainerType.WORKSPACE } ?: return emptyList()
        val cols = state.prefs.gridCols
        val rows = state.prefs.gridRows
        val r = WorkspaceGeometry.itemRect(widget, cols, rows)
        val width = r.right - r.left
        val height = r.bottom - r.top
        fun moved(dx: Float, dy: Float) =
            WorkspaceGeometry.CellRect(r.left + dx, r.top + dy, r.right + dx, r.bottom + dy)
        return listOfNotNull(
            WidgetChange(R.id.a11y_move_left, R.string.a11y_move_left, moved(-1f, 0f), false).takeIf { r.left >= 1f },
            WidgetChange(R.id.a11y_move_right, R.string.a11y_move_right, moved(1f, 0f), false)
                .takeIf { r.right <= cols - 1f },
            WidgetChange(R.id.a11y_move_up, R.string.a11y_move_up, moved(0f, -1f), false).takeIf { r.top >= 1f },
            WidgetChange(R.id.a11y_move_down, R.string.a11y_move_down, moved(0f, 1f), false)
                .takeIf { r.bottom <= rows - 1f },
            WidgetChange(R.id.a11y_wider, R.string.a11y_wider, r.copy(right = r.right + 1f), true)
                .takeIf { r.right <= cols - 1f },
            WidgetChange(R.id.a11y_narrower, R.string.a11y_narrower, r.copy(right = r.right - 1f), true)
                .takeIf { width >= 2f },
            WidgetChange(R.id.a11y_taller, R.string.a11y_taller, r.copy(bottom = r.bottom + 1f), true)
                .takeIf { r.bottom <= rows - 1f },
            WidgetChange(R.id.a11y_shorter, R.string.a11y_shorter, r.copy(bottom = r.bottom - 1f), true)
                .takeIf { height >= 2f }
        )
    }

    private fun widgetPageMoves(itemId: String): List<Move> {
        val state = host.state()
        return movable(state, itemId)?.let { AccessibleMoves.widgetPageMoves(state.model, it, grid(state)) }.orEmpty()
    }

    // Says the page it went to, as the widget leaves the one in view.
    private fun performWidgetPageMove(view: View, itemId: String, move: Move) {
        val state = host.state()
        val widget = movable(state, itemId) ?: return
        val spot = AccessibleMoves.widgetTarget(state.model, widget, move, grid(state))
        if (spot == null) {
            host.announce(R.string.a11y_no_room)
            return
        }
        host.moveWidgetToPage(itemId, spot.page, spot.rect)
        host.announce(view.context.getString(R.string.a11y_moved_to_page, spot.page + 1))
    }

    // Nothing while the desktop is locked: it refuses a drag, and so these.
    private fun movable(state: LauncherUiState, itemId: String): LauncherItem? =
        state.model.items.firstOrNull { it.id == itemId }.takeUnless { LauncherModes.locked(state.prefs) }

    private fun grid(state: LauncherUiState) = AccessibleMoves.Grid(
        state.prefs.gridCols,
        state.prefs.gridRows,
        if (state.prefs.dockEnabled) state.prefs.dockCount * state.prefs.dockPages else 0
    )

    private fun offered(itemId: String): List<Move> {
        val state = host.state()
        return movable(state, itemId)?.let { AccessibleMoves.offered(state.model, it, grid(state)) }.orEmpty()
    }

    private fun perform(itemId: String, move: Move) {
        val state = host.state()
        val item = movable(state, itemId) ?: return
        val target = AccessibleMoves.target(state.model, item, move, grid(state), state.currentPage)
        when (target) {
            is AccessibleMoves.Target.Cell -> host.moveToCell(itemId, target)
            is AccessibleMoves.Target.Dock -> host.moveToDock(itemId, target.rank)
            is AccessibleMoves.Target.Folder -> host.moveIntoFolder(itemId, target.folderId)
            null -> Unit
        }
        host.announce(if (target == null) R.string.a11y_no_room else R.string.a11y_moved)
    }

    // Move to… (#109): the places the item can go, in a plain list, as a
    // screen reader action and a row in its menu. None on a locked desktop.
    private fun addListAction(view: View, info: AccessibilityNodeInfoCompat, itemId: String) {
        if (!hasPlaces(itemId)) return
        info.addAction(AccessibilityActionCompat(R.id.a11y_move_to_list, view.context.getString(R.string.move_to_list)))
    }

    private fun places(itemId: String): List<Place> {
        val state = host.state()
        return movable(state, itemId)?.let { AccessibleMoves.places(state.model, it, grid(state)) }.orEmpty()
    }

    // Whether the item's menu and actions offer Move to…
    fun hasPlaces(itemId: String): Boolean = places(itemId).isNotEmpty()

    // The list itself: a pick moves the item there at once, through the
    // same moves a drop makes. A page with no room for it says so, and
    // nothing moves.
    fun showMoveTo(context: Context, itemId: String) {
        val places = places(itemId)
        if (places.isEmpty()) return
        val items = host.state().model.items.associateBy { it.id }
        val labels = places.map { place -> label(context, place, items) }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.move_to_title)
            .setItems(labels.toTypedArray()) { _, which -> moveTo(context, itemId, places[which]) }
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
    }

    private fun label(context: Context, place: Place, items: Map<String, LauncherItem>): String = when (place) {
        is Place.Page -> context.getString(R.string.page_number, place.page + 1)
        is Place.DockSlot -> place.occupantId?.let(items::get)?.let { nameOf(context, it) }
            ?.let { context.getString(R.string.move_to_dock_slot_swap, place.rank + 1, it) }
            ?: context.getString(R.string.move_to_dock_slot, place.rank + 1)
        is Place.Folder -> items[place.folderId]?.label?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { context.getString(R.string.move_to_folder, it) }
            ?: context.getString(R.string.move_to_folder_unnamed)
    }

    // The name the icon shows: its rename first, as the dock draws it.
    private fun nameOf(context: Context, item: LauncherItem): String? =
        (host.overrideFor(item)?.customLabel ?: item.label).trim().takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.folder).takeIf { item.itemType == ItemType.FOLDER }

    // Read again at the pick: the layout may have changed under the list.
    private fun moveTo(context: Context, itemId: String, place: Place) {
        val state = host.state()
        val item = movable(state, itemId) ?: return
        if (item.itemType == ItemType.WIDGET) {
            val page = (place as? Place.Page)?.page ?: return
            val spot = AccessibleMoves.widgetSpot(state.model, item, page, grid(state))
            if (spot == null) {
                Toast.makeText(context, R.string.no_room_on_page, Toast.LENGTH_SHORT).show()
                return
            }
            host.moveWidgetToPage(itemId, spot.page, spot.rect)
            movedToPage(context, spot.page)
            return
        }
        when (val target = AccessibleMoves.placeTarget(state.model, item, place, grid(state))) {
            is AccessibleMoves.Target.Cell -> {
                host.moveToCell(itemId, target)
                movedToPage(context, target.page)
            }
            is AccessibleMoves.Target.Dock -> {
                host.moveToDock(itemId, target.rank)
                host.announce(R.string.a11y_moved)
            }
            is AccessibleMoves.Target.Folder -> {
                host.moveIntoFolder(itemId, target.folderId)
                host.announce(R.string.a11y_moved)
            }
            null -> Toast.makeText(context, R.string.no_room_on_page, Toast.LENGTH_SHORT).show()
        }
    }

    // The item leaves the page in view, so where it went is shown as well
    // as said.
    private fun movedToPage(context: Context, page: Int) {
        Toast.makeText(context, context.getString(R.string.a11y_moved_to_page, page + 1), Toast.LENGTH_SHORT).show()
    }

    private companion object {
        val ACTIONS: Map<Move, Pair<Int, Int>> = mapOf(
            Move.LEFT to (R.id.a11y_move_left to R.string.a11y_move_left),
            Move.RIGHT to (R.id.a11y_move_right to R.string.a11y_move_right),
            Move.UP to (R.id.a11y_move_up to R.string.a11y_move_up),
            Move.DOWN to (R.id.a11y_move_down to R.string.a11y_move_down),
            Move.PREVIOUS_PAGE to (R.id.a11y_move_previous_page to R.string.a11y_move_previous_page),
            Move.NEXT_PAGE to (R.id.a11y_move_next_page to R.string.a11y_move_next_page),
            Move.TO_DOCK to (R.id.a11y_move_to_dock to R.string.a11y_move_to_dock),
            Move.TO_HOME to (R.id.a11y_move_to_home to R.string.a11y_move_to_home)
        )
        val MOVES_BY_ACTION: Map<Int, Move> = ACTIONS.entries.associate { (move, action) -> action.first to move }
    }
}
