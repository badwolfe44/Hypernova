package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

// A damaged or hand-edited backup must not leave a layout the home screen
// can't draw (B132): page count, home item pages and the default page are
// held to MAX_PAGES.
class ModelBoundsTest {

    private val max = LauncherRepository.MAX_PAGES

    private fun app(id: String, page: Int, container: ContainerType = ContainerType.WORKSPACE) =
        LauncherItem(id = id, itemType = ItemType.APP, container = container, page = page, packageName = "com.$id")

    @Test
    fun `an enormous page count is cut to the limit`() {
        val clamped = ModelBounds.clamped(LauncherModel(pageCount = 2_000_000, defaultPage = 1_999_999))
        assertEquals(max, clamped.pageCount)
        assertEquals(max - 1, clamped.defaultPage)
    }

    @Test
    fun `home items on a page out of range go, others stay`() {
        val model = LauncherModel(
            pageCount = 3,
            items = listOf(app("a", 0), app("b", max), app("c", -1), app("d", 900, ContainerType.FOLDER))
        )
        assertEquals(listOf("a", "d"), ModelBounds.clamped(model).items.map { it.id })
    }

    @Test
    fun `a zero or negative page count becomes one page`() {
        assertEquals(1, ModelBounds.clamped(LauncherModel(pageCount = 0, defaultPage = -3)).pageCount)
        assertEquals(0, ModelBounds.clamped(LauncherModel(pageCount = -5, defaultPage = -3)).defaultPage)
    }

    @Test
    fun `a sound layout comes back as it was`() {
        val model = LauncherModel(pageCount = 4, defaultPage = 2, items = listOf(app("a", 3)))
        assertSame(model, ModelBounds.clamped(model))
    }
}
