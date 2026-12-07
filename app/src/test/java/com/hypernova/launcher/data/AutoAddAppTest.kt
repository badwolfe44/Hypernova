package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// "Add new apps to Home screen": the first free cell from the first page on,
// else a new page after the last; or a chosen page, or the New apps folder.
class AutoAddAppTest {

    private val newApp = LaunchableApp(packageName = "p.new", className = "c.new", label = "New")

    private fun app(id: String, page: Int, x: Int, y: Int) =
        LauncherItem(
            id = id, itemType = ItemType.APP, container = ContainerType.WORKSPACE, page = page,
            cellX = x, cellY = y, packageName = "p.$id", className = "c.$id"
        )

    private fun fullPage(page: Int) =
        (0 until 2).flatMap { y -> (0 until 2).map { x -> app("$page-$x-$y", page, x, y) } }

    private fun LauncherModel.added() = items.first { it.packageName == "p.new" }

    @Test
    fun firstFreeCellFromTheFirstPage() {
        val model = LauncherModel(items = fullPage(0) + app("b", 1, 0, 0), pageCount = 3, defaultPage = 2)
        val added = AutoAdd.place(model, newApp, "n", 2, 2).added()
        assertEquals(listOf(1, 1, 0), listOf(added.page, added.cellX, added.cellY))
    }

    @Test
    fun everyPageFullAddsANewLastPage() {
        val model = LauncherModel(items = fullPage(0) + fullPage(1), pageCount = 2)
        val after = AutoAdd.place(model, newApp, "n", 2, 2)
        assertEquals(listOf(2, 0, 0), listOf(after.added().page, after.added().cellX, after.added().cellY))
        assertEquals(3, after.pageCount)
    }

    @Test
    fun noRoomForAnotherPageLeavesItOut() {
        val model = LauncherModel(
            items = (0 until LauncherRepository.MAX_PAGES).flatMap { fullPage(it) },
            pageCount = LauncherRepository.MAX_PAGES
        )
        assertSame(model, AutoAdd.place(model, newApp, "n", 2, 2))
    }

    @Test
    fun alreadyOnHomeIsLeftAlone() {
        val model = LauncherModel(items = listOf(app("x", 0, 0, 0).copy(packageName = "p.new")))
        assertSame(model, AutoAdd.place(model, newApp, "n", 2, 2))
    }

    @Test
    fun aChosenPageTakesItWhileItHasRoom() {
        val model = LauncherModel(items = listOf(app("a", 0, 0, 0)), pageCount = 3)
        val added = AutoAdd.place(model, newApp, "n", 2, 2, AutoAddPlace.PAGE, page = 2).added()
        assertEquals(listOf(2, 0, 0), listOf(added.page, added.cellX, added.cellY))
    }

    @Test
    fun aFullOrMissingChosenPageFallsBackToTheFirstFreeSpot() {
        val model = LauncherModel(items = fullPage(0) + fullPage(1) + app("c", 2, 0, 0), pageCount = 3)
        val full = AutoAdd.place(model, newApp, "n", 2, 2, AutoAddPlace.PAGE, page = 1).added()
        assertEquals(listOf(2, 1, 0), listOf(full.page, full.cellX, full.cellY))
        val missing = AutoAdd.place(model, newApp, "n", 2, 2, AutoAddPlace.PAGE, page = 9).added()
        assertEquals(listOf(2, 1, 0), listOf(missing.page, missing.cellX, missing.cellY))
    }

    @Test
    fun noNewAppsFolderMakesOneInTheFirstFreeSpot() {
        val model = LauncherModel(items = fullPage(0), pageCount = 2)
        val after = AutoAdd.place(
            model, newApp, "n", 2, 2, AutoAddPlace.FOLDER, folderLabel = "New apps", folderId = "f"
        )
        val folder = after.items.single { it.id == "f" }
        assertEquals(ItemType.FOLDER, folder.itemType)
        assertTrue(folder.newAppsFolder)
        assertEquals("New apps", folder.label)
        assertEquals(
            listOf(ContainerType.WORKSPACE, 1, 0, 0),
            listOf(folder.container, folder.page, folder.cellX, folder.cellY)
        )
        val added = after.added()
        assertEquals(listOf(ContainerType.FOLDER, "f", 0), listOf(added.container, added.folderId, added.rank))
    }

    @Test
    fun theNewAppsFolderTakesItLastEvenWithEveryPageFull() {
        val folder =
            LauncherItem(id = "f", itemType = ItemType.FOLDER, container = ContainerType.DOCK, newAppsFolder = true)
        val other = LauncherItem(id = "g", itemType = ItemType.FOLDER, page = 1, cellX = 0, cellY = 0)
        val inside = listOf(0, 1).map {
            app("in$it", 0, 0, 0).copy(container = ContainerType.FOLDER, folderId = "f", rank = it)
        }
        val model = LauncherModel(
            items = (0 until LauncherRepository.MAX_PAGES).flatMap { fullPage(it) } + folder + other + inside,
            pageCount = LauncherRepository.MAX_PAGES
        )
        val after = AutoAdd.place(
            model, newApp, "n", 2, 2, AutoAddPlace.FOLDER, folderLabel = "New apps", folderId = "x"
        )
        val added = after.added()
        assertEquals(listOf(ContainerType.FOLDER, "f", 2), listOf(added.container, added.folderId, added.rank))
        assertFalse(after.items.any { it.id == "x" })
        assertEquals(model.items.size + 1, after.items.size)
    }

    @Test
    fun noRoomForANewFolderLeavesItOut() {
        val model = LauncherModel(
            items = (0 until LauncherRepository.MAX_PAGES).flatMap { fullPage(it) },
            pageCount = LauncherRepository.MAX_PAGES
        )
        assertSame(model, AutoAdd.place(model, newApp, "n", 2, 2, AutoAddPlace.FOLDER, folderId = "f"))
    }

    @Test
    fun workAppsOnlyWithTheirSwitch() {
        assertTrue(AutoAdd.wanted(0L, 0L, includeWork = false) { error("not asked for the own user") })
        assertFalse(AutoAdd.wanted(10L, 0L, includeWork = false) { true })
        assertTrue(AutoAdd.wanted(10L, 0L, includeWork = true) { true })
        // The private space or a clone profile isn't a work profile.
        assertFalse(AutoAdd.wanted(11L, 0L, includeWork = true) { false })
    }
}
