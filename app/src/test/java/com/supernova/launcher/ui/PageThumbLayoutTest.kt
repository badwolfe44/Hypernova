package com.supernova.launcher.ui

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// #79: a page's overview thumbnail places its items from the layout model.
class PageThumbLayoutTest {

    private fun item(
        id: String,
        page: Int,
        x: Int,
        y: Int,
        type: ItemType = ItemType.APP,
        spanX: Int = 1,
        spanY: Int = 1,
        container: ContainerType = ContainerType.WORKSPACE
    ) = LauncherItem(
        id = id, itemType = type, container = container, page = page,
        cellX = x, cellY = y, spanX = spanX, spanY = spanY
    )

    private val eps = 0.001f

    @Test
    fun anItemTakesItsCellsInsideTheInset() {
        // 4 x 4 cells of 10 x 20 inside a 5 inset.
        val placed = PageThumbLayout.placed(
            listOf(item("w", 0, 1, 2, ItemType.WIDGET, spanX = 2, spanY = 2)),
            page = 0, cols = 4, rows = 4, width = 50f, height = 90f, inset = 5f
        )
        val box = placed.single().box
        assertEquals(15f, box.left, eps)
        assertEquals(45f, box.top, eps)
        assertEquals(35f, box.right, eps)
        assertEquals(85f, box.bottom, eps)
    }

    @Test
    fun onlyThatPagesHomeItemsAreShown() {
        val items = listOf(
            item("a", 0, 0, 0),
            item("b", 1, 0, 0),
            item("d", 0, 0, 0, container = ContainerType.DOCK),
            item("c", 0, 1, 1)
        )
        val ids = PageThumbLayout.placed(items, 0, 4, 4, 100f, 100f, 0f).map { it.item.id }
        assertEquals(listOf("a", "c"), ids)
    }

    @Test
    fun aFreePlacedIconCentresWhereItWasPut() {
        val free = item("f", 0, 0, 0).copy(workspaceX = 0.5f, workspaceY = 0.25f)
        val box = PageThumbLayout.placed(listOf(free), 0, 4, 4, 100f, 100f, 0f).single().box
        assertEquals(50f, (box.left + box.right) / 2, eps)
        assertEquals(25f, (box.top + box.bottom) / 2, eps)
    }

    @Test
    fun noGridOrNoRoomPlacesNothing() {
        val items = listOf(item("a", 0, 0, 0))
        assertTrue(PageThumbLayout.placed(items, 0, 0, 4, 100f, 100f, 0f).isEmpty())
        assertTrue(PageThumbLayout.placed(items, 0, 4, 4, 10f, 10f, 5f).isEmpty())
    }

    @Test
    fun anIconIsASquareCentredInItsBox() {
        val icon = PageThumbLayout.iconBox(PageThumbLayout.Box(0f, 0f, 20f, 40f), 0.5f)
        assertEquals(10f, icon.width, eps)
        assertEquals(10f, icon.height, eps)
        assertEquals(10f, (icon.left + icon.right) / 2, eps)
        assertEquals(20f, (icon.top + icon.bottom) / 2, eps)
    }
}
