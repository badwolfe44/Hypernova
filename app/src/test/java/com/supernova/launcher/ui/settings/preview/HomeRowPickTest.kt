package com.supernova.launcher.ui.settings.preview

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The Home settings preview shows the home page's own first row of icons,
// and sample apps when that page has none (#94).
class HomeRowPickTest {

    private fun item(
        id: String,
        x: Int,
        y: Int,
        page: Int = 0,
        type: ItemType = ItemType.APP,
        spanX: Int = 1,
        spanY: Int = 1
    ) = LauncherItem(
        id = id, itemType = type, container = ContainerType.WORKSPACE, page = page,
        cellX = x, cellY = y, spanX = spanX, spanY = spanY
    )

    private fun ids(row: List<LauncherItem?>?) = row?.map { it?.id }

    @Test
    fun `an empty home page leaves the strip to the sample apps`() {
        assertNull(HomeRowPick.firstRow(LauncherModel(), cols = 5, rows = 6))
    }

    @Test
    fun `a page of widgets alone has no row of icons to show`() {
        val model = LauncherModel(items = listOf(item("clock", 0, 0, type = ItemType.WIDGET, spanX = 4, spanY = 2)))
        assertNull(HomeRowPick.firstRow(model, cols = 5, rows = 6))
    }

    @Test
    fun `the top row keeps its gaps, one place per column`() {
        val model = LauncherModel(
            items = listOf(item("a", 0, 0), item("c", 2, 0), item("e", 4, 0), item("below", 1, 1))
        )
        assertEquals(listOf("a", null, "c", null, "e"), ids(HomeRowPick.firstRow(model, cols = 5, rows = 6)))
    }

    @Test
    fun `apps, shortcuts and folders all show`() {
        val model = LauncherModel(
            items = listOf(
                item("app", 0, 0),
                item("shortcut", 1, 0, type = ItemType.SHORTCUT),
                item("folder", 2, 0, type = ItemType.FOLDER)
            )
        )
        assertEquals(listOf("app", "shortcut", "folder", null), ids(HomeRowPick.firstRow(model, cols = 4, rows = 5)))
    }

    @Test
    fun `under a widget, the first row that holds icons is the one shown`() {
        val model = LauncherModel(
            items = listOf(
                item("clock", 0, 0, type = ItemType.WIDGET, spanX = 4, spanY = 2),
                item("x", 3, 4),
                item("b", 1, 2),
                item("d", 3, 2)
            )
        )
        assertEquals(listOf(null, "b", null, "d"), ids(HomeRowPick.firstRow(model, cols = 4, rows = 5)))
    }

    @Test
    fun `the default page is the one read, not the first`() {
        val model = LauncherModel(
            items = listOf(item("first", 0, 0, page = 0), item("home", 1, 0, page = 1)),
            pageCount = 2,
            defaultPage = 1
        )
        assertEquals(listOf(null, "home", null), ids(HomeRowPick.firstRow(model, cols = 3, rows = 4)))
    }

    @Test
    fun `dock and folder members stay out of the row`() {
        val model = LauncherModel(
            items = listOf(
                item("home", 2, 0),
                LauncherItem(id = "dock", itemType = ItemType.APP, container = ContainerType.DOCK, rank = 0),
                LauncherItem(id = "member", itemType = ItemType.APP, container = ContainerType.FOLDER, folderId = "f")
            )
        )
        assertEquals(listOf(null, null, "home"), ids(HomeRowPick.firstRow(model, cols = 3, rows = 4)))
    }

    @Test
    fun `a large icon takes the column of its first cell`() {
        val model = LauncherModel(items = listOf(item("big", 1, 0, spanX = 2, spanY = 2), item("a", 3, 0)))
        assertEquals(listOf(null, "big", null, "a"), ids(HomeRowPick.firstRow(model, cols = 4, rows = 5)))
    }

    @Test
    fun `a default page past the last one falls back to the last page`() {
        val model = LauncherModel(items = listOf(item("only", 0, 0, page = 0)), pageCount = 1, defaultPage = 3)
        assertEquals(listOf("only", null), ids(HomeRowPick.firstRow(model, cols = 2, rows = 2)))
    }
}
