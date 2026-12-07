package com.hypernova.launcher.data

import kotlin.math.ceil
import kotlin.math.roundToInt

// Where a home screen icon goes when it is moved without a drag: a screen
// reader's or a switch's actions on the icon (ui/ItemMoveActions). Every
// move lands on a free spot or doesn't happen, so none of them can merge two
// icons into a folder or push another aside the way a drop can.
object AccessibleMoves {

    enum class Move { LEFT, RIGHT, UP, DOWN, PREVIOUS_PAGE, NEXT_PAGE, TO_DOCK, TO_HOME }

    sealed interface Target {
        data class Cell(val page: Int, val cellX: Int, val cellY: Int) : Target
        data class Dock(val rank: Int) : Target
        // Into a folder, at the end of it (a Move to list's pick).
        data class Folder(val folderId: String) : Target
    }

    // The grid in use and the dock's slots, all pages of it.
    data class Grid(val cols: Int, val rows: Int, val dockSlots: Int)

    // The moves worth offering for an item, by where it sits: the ones that
    // run off the grid's edge or past the last page are left out. Whether
    // the spot is free is only known when one is asked for (target).
    fun offered(model: LauncherModel, item: LauncherItem, grid: Grid): List<Move> {
        val cell = cellOf(model, item, grid)
        return when {
            item.itemType == ItemType.WIDGET -> emptyList()
            item.container == ContainerType.DOCK -> listOf(Move.TO_HOME)
            item.container == ContainerType.WORKSPACE && cell != null -> listOfNotNull(
                Move.LEFT.takeIf { cell.first > 0 },
                Move.RIGHT.takeIf { cell.first < grid.cols - spanOf(item).first },
                Move.UP.takeIf { cell.second > 0 },
                Move.DOWN.takeIf { cell.second < grid.rows - spanOf(item).second },
                Move.PREVIOUS_PAGE.takeIf { item.page > 0 },
                Move.NEXT_PAGE.takeIf { item.page < pages(model) - 1 },
                Move.TO_DOCK.takeIf { grid.dockSlots > 0 }
            )
            else -> emptyList()
        }
    }

    // Where the move puts the item, or null when there is no free spot for
    // it. `homePage` is the page a dock icon moves out to.
    fun target(model: LauncherModel, item: LauncherItem, move: Move, grid: Grid, homePage: Int): Target? =
        when (move) {
            Move.LEFT -> step(model, item, -1, 0, grid)
            Move.RIGHT -> step(model, item, 1, 0, grid)
            Move.UP -> step(model, item, 0, -1, grid)
            Move.DOWN -> step(model, item, 0, 1, grid)
            Move.PREVIOUS_PAGE -> firstFree(model, item.page - 1, grid, spanOf(item))
            Move.NEXT_PAGE -> firstFree(model, item.page + 1, grid, spanOf(item))
            Move.TO_HOME -> firstFree(model, homePage, grid, 1 to 1)
            Move.TO_DOCK -> {
                val taken = model.items.filter { it.container == ContainerType.DOCK }.map { it.rank }.toSet()
                (0 until grid.dockSlots).firstOrNull { it !in taken }?.let(Target::Dock)
            }
        }

    // Where a widget lands on another page: its page and its cells there.
    data class WidgetSpot(val page: Int, val rect: WorkspaceGeometry.CellRect)

    // A desktop widget's page moves. Its cell steps and resizes are its
    // frame's (ui/ItemMoveActions); these take it to the page before or
    // after the one it is shown on, left out past the first and last page.
    // A grid change can show a widget on a later page than its stored one
    // (WorkspaceGeometry.fitted), so the page is the shown one.
    fun widgetPageMoves(model: LauncherModel, widget: LauncherItem, grid: Grid): List<Move> {
        if (widget.itemType != ItemType.WIDGET || widget.container != ContainerType.WORKSPACE) return emptyList()
        val shownModel = WorkspaceGeometry.fitted(model, grid.cols, grid.rows)
        val shown = shownModel.items.firstOrNull { it.id == widget.id } ?: return emptyList()
        return listOfNotNull(
            Move.PREVIOUS_PAGE.takeIf { shown.page > 0 },
            Move.NEXT_PAGE.takeIf { shown.page < pages(shownModel) - 1 }
        )
    }

    // Where a page move puts a widget, at the size it has now: the first
    // spot on that page with room for it (a half cell counted as a whole one
    // in the search), or null when the page has none.
    fun widgetTarget(model: LauncherModel, widget: LauncherItem, move: Move, grid: Grid): WidgetSpot? {
        if (move !in widgetPageMoves(model, widget, grid)) return null
        val shown = WorkspaceGeometry.fitted(model, grid.cols, grid.rows).items
            .firstOrNull { it.id == widget.id } ?: return null
        val page = if (move == Move.PREVIOUS_PAGE) shown.page - 1 else shown.page + 1
        return widgetSpot(model, widget, page, grid)
    }

    // The first spot on `page` with room for the widget at the size it has
    // now, or null when the page has none (or doesn't exist).
    fun widgetSpot(model: LauncherModel, widget: LauncherItem, page: Int, grid: Grid): WidgetSpot? {
        if (widget.itemType != ItemType.WIDGET || widget.container != ContainerType.WORKSPACE) return null
        val shownModel = WorkspaceGeometry.fitted(model, grid.cols, grid.rows)
        if (page !in 0 until pages(shownModel)) return null
        val shown = shownModel.items.firstOrNull { it.id == widget.id } ?: return null
        val rect = WorkspaceGeometry.itemRect(shown, grid.cols, grid.rows)
        val width = rect.right - rect.left
        val height = rect.bottom - rect.top
        val spanX = ceil(width).toInt().coerceIn(1, grid.cols)
        val spanY = ceil(height).toInt().coerceIn(1, grid.rows)
        val (cellX, cellY) = WorkspaceGeometry.findFreeCell(
            model, page, spanX, spanY, grid.cols, grid.rows, excludeIds = setOf(widget.id)
        ) ?: return null
        return WidgetSpot(
            page,
            WorkspaceGeometry.CellRect(cellX.toFloat(), cellY.toFloat(), cellX + width, cellY + height)
        )
    }

    // One place a Move to list (#109) offers an item: a home page (the
    // first free cell there, found when it is picked), a dock slot (its
    // icon, if any, trades places with the item, as a drop there does), or
    // a folder (at its end).
    sealed interface Place {
        data class Page(val page: Int) : Place
        data class DockSlot(val rank: Int, val occupantId: String?) : Place
        data class Folder(val folderId: String) : Place
    }

    // Every place worth listing for a desktop or dock item, pages first,
    // then the dock's slots, then the folders: not the page it is shown on,
    // nor its own dock slot, nor a folder it is in or that can't hold it.
    // A widget goes to pages only. Whether a page has room is only known
    // when it is picked (placeTarget).
    fun places(model: LauncherModel, item: LauncherItem, grid: Grid): List<Place> {
        if (item.container != ContainerType.WORKSPACE && item.container != ContainerType.DOCK) return emptyList()
        val shownModel = WorkspaceGeometry.fitted(model, grid.cols, grid.rows)
        val shownPage = shownModel.items.firstOrNull { it.id == item.id }?.page
            ?.takeIf { item.container == ContainerType.WORKSPACE }
        val pages = (0 until pages(shownModel)).filter { it != shownPage }.map(Place::Page)
        if (item.itemType == ItemType.WIDGET) {
            return if (item.container == ContainerType.WORKSPACE) pages else emptyList()
        }
        val docked = model.items.filter { it.container == ContainerType.DOCK }
        val slots = (0 until grid.dockSlots)
            .filterNot { item.container == ContainerType.DOCK && it == item.rank }
            .map { rank -> Place.DockSlot(rank, docked.firstOrNull { it.rank == rank && it.id != item.id }?.id) }
        val folders = model.items
            .filter { it.itemType == ItemType.FOLDER && it.id != item.id }
            .filter { NestedFolders.canHold(model.items, it.id, item) && folderShown(model, it, grid) }
            .map { Place.Folder(it.id) }
        return pages + slots + folders
    }

    // Whether a folder can be seen and opened: its outermost holder (or the
    // folder itself) sits on a page, or in a dock slot the dock shows. A
    // turned-off dock keeps its items, folders and all, but shows none of
    // them, so an item moved into one would vanish from view.
    private fun folderShown(model: LauncherModel, folder: LauncherItem, grid: Grid): Boolean {
        val outermost = NestedFolders.holders(model.items, folder.id).lastOrNull() ?: folder
        return when (outermost.container) {
            ContainerType.WORKSPACE -> true
            ContainerType.DOCK -> outermost.rank in 0 until grid.dockSlots
            // A holder missing from the model, or a loop in a damaged one.
            ContainerType.FOLDER -> false
        }
    }

    // Where a picked place puts a desktop or dock icon or folder, or null
    // when there is no room there (a full page) or the place is gone. A
    // widget's page is widgetSpot's.
    fun placeTarget(model: LauncherModel, item: LauncherItem, place: Place, grid: Grid): Target? {
        if (item.itemType == ItemType.WIDGET) return null
        return when (place) {
            is Place.Page -> {
                if (place.page !in 0 until pages(WorkspaceGeometry.fitted(model, grid.cols, grid.rows))) return null
                val (spanX, spanY) = spanOf(item)
                WorkspaceGeometry.findFreeCell(
                    model, place.page, spanX, spanY, grid.cols, grid.rows, excludeIds = setOf(item.id)
                )?.let { (cellX, cellY) -> Target.Cell(place.page, cellX, cellY) }
            }
            is Place.DockSlot -> Target.Dock(place.rank).takeIf { place.rank in 0 until grid.dockSlots }
            is Place.Folder -> Target.Folder(place.folderId).takeIf {
                val folder = model.items.firstOrNull { it.id == place.folderId && it.itemType == ItemType.FOLDER }
                folder != null && NestedFolders.canHold(model.items, place.folderId, item) &&
                    folderShown(model, folder, grid)
            }
        }
    }

    // A page exists once an item sits on it, whatever the stored count says.
    private fun pages(model: LauncherModel): Int = maxOf(
        model.pageCount,
        model.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page + 1 } ?: 1
    )

    // The cells a side an icon takes on the desktop: a large one keeps its
    // 2x2 when it moves there.
    private fun spanOf(item: LauncherItem): Pair<Int, Int> =
        if (item.isLargeIcon) item.spanX to item.spanY else 1 to 1

    // The cell a desktop icon is shown in: its own on the grid in use, or
    // the one its free (subgrid) position is nearest to.
    private fun cellOf(model: LauncherModel, item: LauncherItem, grid: Grid): Pair<Int, Int>? {
        if (item.container != ContainerType.WORKSPACE) return null
        val shown = WorkspaceGeometry.fitted(model, grid.cols, grid.rows).items.firstOrNull { it.id == item.id }
        return shown?.let { WorkspaceGeometry.itemRect(it, grid.cols, grid.rows) }?.let { rect ->
            rect.left.roundToInt().coerceIn(0, grid.cols - 1) to rect.top.roundToInt().coerceIn(0, grid.rows - 1)
        }
    }

    private fun step(model: LauncherModel, item: LauncherItem, dx: Int, dy: Int, grid: Grid): Target? {
        val (cellX, cellY) = cellOf(model, item, grid) ?: return null
        val (spanX, spanY) = spanOf(item)
        val area = WorkspaceGeometry.cellRect(cellX + dx, cellY + dy, spanX, spanY)
        val free = WorkspaceGeometry.isAreaFree(
            model, item.page, area, grid.cols, grid.rows, excludeIds = setOf(item.id)
        )
        return if (free) Target.Cell(item.page, cellX + dx, cellY + dy) else null
    }

    private fun firstFree(model: LauncherModel, page: Int, grid: Grid, span: Pair<Int, Int>): Target? {
        if (page !in 0 until pages(model)) return null
        return WorkspaceGeometry.findFreeCell(model, page, span.first, span.second, grid.cols, grid.rows)
            ?.let { (cellX, cellY) -> Target.Cell(page, cellX, cellY) }
    }
}
