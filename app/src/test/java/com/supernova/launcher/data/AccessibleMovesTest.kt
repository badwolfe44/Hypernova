package com.supernova.launcher.data

import com.supernova.launcher.data.AccessibleMoves.Move
import com.supernova.launcher.data.AccessibleMoves.Place
import com.supernova.launcher.data.AccessibleMoves.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibleMovesTest {

    private val dockSlots = 4
    private val grid = AccessibleMoves.Grid(cols = 4, rows = 5, dockSlots = dockSlots)

    private fun app(id: String, page: Int, x: Int, y: Int) = LauncherItem(
        id = id, itemType = ItemType.APP, container = ContainerType.WORKSPACE, page = page, cellX = x, cellY = y
    )

    private fun dock(id: String, rank: Int) = LauncherItem(
        id = id, itemType = ItemType.APP, container = ContainerType.DOCK, rank = rank
    )

    private fun target(model: LauncherModel, item: LauncherItem, move: Move, homePage: Int = 0) =
        AccessibleMoves.target(model, item, move, grid, homePage)

    @Test
    fun `a step lands on the free cell beside the icon`() {
        val icon = app("a", 0, 1, 1)
        val model = LauncherModel(items = listOf(icon))
        assertEquals(Target.Cell(0, 2, 1), target(model, icon, Move.RIGHT))
        assertEquals(Target.Cell(0, 1, 0), target(model, icon, Move.UP))
    }

    @Test
    fun `a step onto another icon doesn't happen, so nothing merges into a folder`() {
        val icon = app("a", 0, 1, 1)
        val model = LauncherModel(items = listOf(icon, app("b", 0, 2, 1)))
        assertNull(target(model, icon, Move.RIGHT))
    }

    @Test
    fun `moves off the grid or past the last page aren't offered`() {
        val corner = app("a", 0, 0, 0)
        val model = LauncherModel(pageCount = 1, items = listOf(corner))
        val offered = AccessibleMoves.offered(model, corner, grid)
        assertEquals(listOf(Move.RIGHT, Move.DOWN, Move.TO_DOCK), offered)
    }

    @Test
    fun `a page move takes the first free cell of that page`() {
        val icon = app("a", 0, 3, 3)
        val model = LauncherModel(pageCount = 2, items = listOf(icon, app("b", 1, 0, 0)))
        assertTrue(Move.NEXT_PAGE in AccessibleMoves.offered(model, icon, grid))
        assertEquals(Target.Cell(1, 1, 0), target(model, icon, Move.NEXT_PAGE))
    }

    @Test
    fun `the dock takes an icon in its first free slot, and none when it is full`() {
        val icon = app("a", 0, 0, 0)
        val roomy = LauncherModel(items = listOf(icon, dock("d0", 0), dock("d2", 2)))
        assertEquals(Target.Dock(1), target(roomy, icon, Move.TO_DOCK))

        val full = LauncherModel(items = listOf(icon) + (0 until dockSlots).map { dock("d$it", it) })
        assertNull(target(full, icon, Move.TO_DOCK))
    }

    @Test
    fun `a dock icon moves out to the page in view`() {
        val docked = dock("d", 0)
        val model = LauncherModel(pageCount = 2, items = listOf(docked, app("b", 1, 0, 0)))
        assertEquals(listOf(Move.TO_HOME), AccessibleMoves.offered(model, docked, grid))
        assertEquals(Target.Cell(1, 1, 0), target(model, docked, Move.TO_HOME, homePage = 1))
    }

    @Test
    fun `a widget is left to its own resize and move`() {
        val widget = LauncherItem(
            id = "w", itemType = ItemType.WIDGET, container = ContainerType.WORKSPACE, spanX = 2, spanY = 2
        )
        val model = LauncherModel(items = listOf(widget))
        assertEquals(emptyList<Move>(), AccessibleMoves.offered(model, widget, grid))
    }

    private fun widget(id: String, page: Int, x: Int, y: Int, spanX: Int = 2, spanY: Int = 2, half: Boolean = false) =
        LauncherItem(
            id = id, itemType = ItemType.WIDGET, container = ContainerType.WORKSPACE,
            page = page, cellX = x, cellY = y, spanX = spanX, spanY = spanY, halfCells = half
        )

    @Test
    fun `a widget offers the pages either side of it, and none past the first or last`() {
        val first = widget("w", 0, 0, 0)
        val middle = widget("m", 1, 0, 0)
        val model = LauncherModel(pageCount = 3, items = listOf(first, middle))
        assertEquals(listOf(Move.NEXT_PAGE), AccessibleMoves.widgetPageMoves(model, first, grid))
        assertEquals(listOf(Move.PREVIOUS_PAGE, Move.NEXT_PAGE), AccessibleMoves.widgetPageMoves(model, middle, grid))
        assertEquals(emptyList<Move>(), AccessibleMoves.widgetPageMoves(LauncherModel(items = listOf(first)), first, grid))
    }

    @Test
    fun `an icon's page moves aren't a widget's`() {
        val icon = app("a", 0, 0, 0)
        val model = LauncherModel(pageCount = 2, items = listOf(icon))
        assertEquals(emptyList<Move>(), AccessibleMoves.widgetPageMoves(model, icon, grid))
        assertNull(AccessibleMoves.widgetTarget(model, icon, Move.NEXT_PAGE, grid))
    }

    @Test
    fun `a widget moves to the first spot on the next page with room for its size`() {
        val moving = widget("w", 0, 1, 1)
        val model = LauncherModel(
            pageCount = 2,
            items = listOf(moving, app("a", 1, 0, 0), app("b", 1, 2, 0))
        )
        // Row 0 is broken up by the two icons, so the first 2x2 room starts on row 1.
        assertEquals(
            AccessibleMoves.WidgetSpot(1, WorkspaceGeometry.CellRect(0f, 1f, 2f, 3f)),
            AccessibleMoves.widgetTarget(model, moving, Move.NEXT_PAGE, grid)
        )
    }

    @Test
    fun `a widget on half cells keeps its size on the other page`() {
        // 3 half cells wide and 2 tall: 1.5 by 1 cells.
        val moving = widget("w", 1, 2, 2, spanX = 3, spanY = 2, half = true)
        val model = LauncherModel(pageCount = 2, items = listOf(moving))
        assertEquals(
            AccessibleMoves.WidgetSpot(0, WorkspaceGeometry.CellRect(0f, 0f, 1.5f, 1f)),
            AccessibleMoves.widgetTarget(model, moving, Move.PREVIOUS_PAGE, grid)
        )
    }

    @Test
    fun `a widget doesn't move to a page with no room for it`() {
        val moving = widget("w", 0, 0, 0, spanX = 4, spanY = 5)
        val model = LauncherModel(pageCount = 2, items = listOf(moving, app("a", 1, 3, 4)))
        assertNull(AccessibleMoves.widgetTarget(model, moving, Move.NEXT_PAGE, grid))
    }

    @Test
    fun `a widget a grid change pushed to the next page moves from the page it is shown on`() {
        // Stored on page 1 hanging over the right edge, where every cell it
        // could be pulled into is taken: it is shown on page 2 instead.
        val moving = widget("w", 0, 3, 0)
        val icons = (0 until grid.rows).flatMap { y -> (0 until grid.cols).map { x -> x to y } }
            .filterNot { (x, y) -> x == 3 && y < 2 }
            .map { (x, y) -> app("a$x$y", 0, x, y) }
        val model = LauncherModel(pageCount = 3, items = listOf(moving) + icons)
        assertEquals(1, WorkspaceGeometry.fitted(model, grid.cols, grid.rows).items.first { it.id == "w" }.page)
        assertEquals(listOf(Move.PREVIOUS_PAGE, Move.NEXT_PAGE), AccessibleMoves.widgetPageMoves(model, moving, grid))
        assertEquals(
            AccessibleMoves.WidgetSpot(2, WorkspaceGeometry.CellRect(0f, 0f, 2f, 2f)),
            AccessibleMoves.widgetTarget(model, moving, Move.NEXT_PAGE, grid)
        )
        // Page 1 is full, so there is no room to move back.
        assertNull(AccessibleMoves.widgetTarget(model, moving, Move.PREVIOUS_PAGE, grid))
    }

    // Move to… (#109)

    private fun folder(id: String, page: Int, x: Int, y: Int) = LauncherItem(
        id = id, itemType = ItemType.FOLDER, container = ContainerType.WORKSPACE, page = page, cellX = x, cellY = y
    )

    @Test
    fun `a desktop icon lists the other pages, every dock slot and the folders`() {
        val icon = app("a", 0, 0, 0)
        val model = LauncherModel(
            pageCount = 3, items = listOf(icon, dock("d1", 1), folder("f", 1, 0, 0))
        )
        assertEquals(
            listOf(
                Place.Page(1), Place.Page(2),
                Place.DockSlot(0, null), Place.DockSlot(1, "d1"), Place.DockSlot(2, null), Place.DockSlot(3, null),
                Place.Folder("f")
            ),
            AccessibleMoves.places(model, icon, grid)
        )
    }

    @Test
    fun `a dock icon lists every page and the other dock slots, to reorder the dock in place`() {
        val docked = dock("d0", 0)
        val model = LauncherModel(pageCount = 2, items = listOf(docked, dock("d2", 2)))
        assertEquals(
            listOf(
                Place.Page(0), Place.Page(1),
                Place.DockSlot(1, null), Place.DockSlot(2, "d2"), Place.DockSlot(3, null)
            ),
            AccessibleMoves.places(model, docked, grid)
        )
        // A taken slot trades places, as a drop on it does.
        assertEquals(Target.Dock(2), AccessibleMoves.placeTarget(model, docked, Place.DockSlot(2, "d2"), grid))
    }

    @Test
    fun `a folder isn't offered itself or a folder inside it`() {
        val outer = folder("outer", 0, 0, 0)
        val inner = LauncherItem(
            id = "inner", itemType = ItemType.FOLDER, container = ContainerType.FOLDER, folderId = "outer"
        )
        val member = LauncherItem(
            id = "m", itemType = ItemType.APP, container = ContainerType.FOLDER, folderId = "inner"
        )
        val other = folder("other", 0, 1, 0)
        val model = LauncherModel(pageCount = 1, items = listOf(outer, inner, member, other))
        val folders = AccessibleMoves.places(model, outer, grid).filterIsInstance<Place.Folder>()
        assertEquals(listOf(Place.Folder("other")), folders)
    }

    @Test
    fun `a page pick takes the first free cell there, or none on a full page`() {
        val icon = app("a", 0, 3, 3)
        val roomy = LauncherModel(pageCount = 2, items = listOf(icon, app("b", 1, 0, 0)))
        assertEquals(Target.Cell(1, 1, 0), AccessibleMoves.placeTarget(roomy, icon, Place.Page(1), grid))

        val filled = (0 until grid.rows).flatMap { y -> (0 until grid.cols).map { x -> app("p$x$y", 1, x, y) } }
        val full = LauncherModel(pageCount = 2, items = listOf(icon) + filled)
        assertNull(AccessibleMoves.placeTarget(full, icon, Place.Page(1), grid))
        // A page that no longer exists isn't used either.
        assertNull(AccessibleMoves.placeTarget(roomy, icon, Place.Page(5), grid))
    }

    @Test
    fun `a folder pick goes into it, and a folder gone by then goes nowhere`() {
        val icon = app("a", 0, 0, 0)
        val model = LauncherModel(items = listOf(icon, folder("f", 0, 1, 0)))
        assertEquals(Target.Folder("f"), AccessibleMoves.placeTarget(model, icon, Place.Folder("f"), grid))
        assertNull(AccessibleMoves.placeTarget(LauncherModel(items = listOf(icon)), icon, Place.Folder("f"), grid))
    }

    @Test
    fun `a widget lists only the other pages, and lands where it fits`() {
        val moving = widget("w", 0, 0, 0)
        val model = LauncherModel(pageCount = 3, items = listOf(moving, folder("f", 1, 0, 0), dock("d", 0)))
        assertEquals(listOf(Place.Page(1), Place.Page(2)), AccessibleMoves.places(model, moving, grid))
        assertEquals(
            AccessibleMoves.WidgetSpot(1, WorkspaceGeometry.CellRect(1f, 0f, 3f, 2f)),
            AccessibleMoves.widgetSpot(model, moving, 1, grid)
        )
        assertNull(AccessibleMoves.placeTarget(model, moving, Place.Page(1), grid))
    }

    @Test
    fun `no dock slots are listed when the dock is off`() {
        val icon = app("a", 0, 0, 0)
        val noDock = grid.copy(dockSlots = 0)
        val model = LauncherModel(pageCount = 1, items = listOf(icon))
        assertTrue(AccessibleMoves.places(model, icon, noDock).isEmpty())
    }

    @Test
    fun `a folder the dock doesn't show isn't listed, nor a folder inside it`() {
        val icon = app("a", 0, 0, 0)
        val docked = LauncherItem(id = "games", itemType = ItemType.FOLDER, container = ContainerType.DOCK, rank = 1)
        val inner = LauncherItem(
            id = "inner", itemType = ItemType.FOLDER, container = ContainerType.FOLDER, folderId = "games"
        )
        val past = LauncherItem(id = "past", itemType = ItemType.FOLDER, container = ContainerType.DOCK, rank = 9)
        val model = LauncherModel(pageCount = 1, items = listOf(icon, docked, inner, past, folder("desk", 0, 1, 0)))

        fun folders(g: AccessibleMoves.Grid) =
            AccessibleMoves.places(model, icon, g).filterIsInstance<Place.Folder>()
        // The dock on: its folders and the ones inside them are listed, but
        // not one in a slot past the dock's last.
        assertEquals(listOf(Place.Folder("games"), Place.Folder("inner"), Place.Folder("desk")), folders(grid))
        // The dock off: its items stay but none is shown, so only the
        // desktop's folder is listed, and a pick of a dock one goes nowhere.
        val noDock = grid.copy(dockSlots = 0)
        assertEquals(listOf(Place.Folder("desk")), folders(noDock))
        assertNull(AccessibleMoves.placeTarget(model, icon, Place.Folder("inner"), noDock))
        assertEquals(Target.Folder("desk"), AccessibleMoves.placeTarget(model, icon, Place.Folder("desk"), noDock))
    }
}
