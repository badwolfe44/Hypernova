package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// #79: the page overview's "+" between two pages puts an empty page there.
class PageInsertionTest {

    private fun item(
        id: String,
        page: Int,
        container: ContainerType = ContainerType.WORKSPACE
    ) = LauncherItem(id = id, itemType = ItemType.APP, container = container, page = page)

    private val model = LauncherModel(
        items = listOf(
            item("a", 0),
            item("b", 1),
            item("c", 2),
            item("d", 2, ContainerType.DOCK),
            item("m", 1, ContainerType.FOLDER)
        ),
        pageCount = 3,
        defaultPage = 1
    )

    private fun LauncherModel.pageOf(id: String) = items.first { it.id == id }.page

    @Test
    fun theNewPageGoesInAndThePagesFromThereMoveAlong() {
        val after = PageInsertion.inserted(model, 1)!!
        assertEquals(4, after.pageCount)
        assertEquals(0, after.pageOf("a"))
        assertEquals(2, after.pageOf("b"))
        assertEquals(3, after.pageOf("c"))
        // The home page moves with its page.
        assertEquals(2, after.defaultPage)
    }

    @Test
    fun onlyHomeItemsMove() {
        val after = PageInsertion.inserted(model, 0)!!
        assertEquals(2, after.pageOf("d"))
        assertEquals(1, after.pageOf("m"))
    }

    @Test
    fun aHomePageBeforeThePlaceStays() {
        val after = PageInsertion.inserted(model, 2)!!
        assertEquals(1, after.defaultPage)
        assertEquals(1, after.pageOf("b"))
        assertEquals(3, after.pageOf("c"))
    }

    @Test
    fun aPlacePastTheEndAddsTheLastPage() {
        val after = PageInsertion.inserted(model, 9)!!
        assertEquals(4, after.pageCount)
        assertEquals(listOf(0, 1, 2), after.items.filter { it.container == ContainerType.WORKSPACE }.map { it.page })
        assertEquals(1, after.defaultPage)
    }

    @Test
    fun pagesHoldingItemsPastThePageCountCount() {
        val stray = model.copy(items = model.items + item("far", 4))
        val after = PageInsertion.inserted(stray, 0)!!
        assertEquals(6, after.pageCount)
        assertEquals(5, after.pageOf("far"))
    }

    @Test
    fun nothingAtThePageLimit() {
        val full = model.copy(pageCount = LauncherRepository.MAX_PAGES)
        assertNull(PageInsertion.inserted(full, 1))
    }

    @Test
    fun thePageInViewMovesAlongWithItsItems() {
        // In view: page 2. A page in at 0 or at 2 puts it at 3, as its items.
        assertEquals(3, PageInsertion.pageInViewAfter(inView = 2, at = 0))
        assertEquals(3, PageInsertion.pageInViewAfter(inView = 2, at = 2))
        assertEquals(PageInsertion.inserted(model, 2)!!.pageOf("c"), PageInsertion.pageInViewAfter(2, 2))
        // One in after it leaves it where it is.
        assertEquals(2, PageInsertion.pageInViewAfter(inView = 2, at = 3))
    }
}
