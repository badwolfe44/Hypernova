package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

// A drop inside a folder a drag sprang open lands at the place it was let
// go among the folder's icons, and the folder keeps that order.
class FolderDropsTest {

    private fun item(
        id: String,
        container: ContainerType,
        type: ItemType = ItemType.APP,
        rank: Int = 0,
        folder: String? = null
    ) = LauncherItem(
        id = id, itemType = type, container = container, rank = rank, folderId = folder,
        packageName = "p.$id", className = "c.$id", workspaceX = 0.5f, workspaceY = 0.5f
    )

    private fun LauncherModel.item(id: String) = items.first { it.id == id }

    private fun LauncherModel.order(folderId: String) =
        items.filter { it.container == ContainerType.FOLDER && it.folderId == folderId }
            .sortedBy { it.rank }.map { it.id }

    private val folder = item("f", ContainerType.WORKSPACE, ItemType.FOLDER)

    private fun withFolder(vararg extra: LauncherItem) = LauncherModel(
        items = listOf(
            folder,
            item("a", ContainerType.FOLDER, rank = 0, folder = "f"),
            item("b", ContainerType.FOLDER, rank = 1, folder = "f"),
            item("c", ContainerType.FOLDER, rank = 2, folder = "f")
        ) + extra,
        pageCount = 1
    )

    @Test
    fun drawerAppGoesInAtItsPlace() {
        val model = withFolder()
        val next = FolderDrops.inserted(model, item("n", ContainerType.DOCK), "f", 1)
        assertEquals(listOf("a", "n", "b", "c"), next.order("f"))
        assertEquals(ContainerType.FOLDER, next.item("n").container)
        assertEquals("f", next.item("n").folderId)
        assertNull(next.item("n").workspaceX)
        assertEquals(listOf(0, 1, 2, 3), next.order("f").map { next.item(it).rank })
    }

    @Test
    fun homeIconMovesInFirst() {
        val model = withFolder(item("h", ContainerType.WORKSPACE))
        val next = FolderDrops.inserted(model, model.item("h"), "f", 0)
        assertEquals(listOf("h", "a", "b", "c"), next.order("f"))
        assertEquals(model.items.size, next.items.size)
        assertNull(next.item("h").workspaceY)
    }

    @Test
    fun placePastTheEndIsLast() {
        val model = withFolder(item("d", ContainerType.DOCK, rank = 3))
        val next = FolderDrops.inserted(model, model.item("d"), "f", 99)
        assertEquals(listOf("a", "b", "c", "d"), next.order("f"))
    }

    @Test
    fun appFromATwoAppFolderLeavesItDissolved() {
        val model = withFolder(
            item("g", ContainerType.WORKSPACE, ItemType.FOLDER),
            item("x", ContainerType.FOLDER, rank = 0, folder = "g"),
            item("y", ContainerType.FOLDER, rank = 1, folder = "g")
        )
        val next = FolderDrops.inserted(model, model.item("x"), "f", 2)
        assertEquals(listOf("a", "b", "x", "c"), next.order("f"))
        assertEquals(null, next.items.firstOrNull { it.id == "g" })
        assertEquals(ContainerType.WORKSPACE, next.item("y").container)
    }

    @Test
    fun folderNeverGoesIntoItself() {
        val model = withFolder()
        assertSame(model, FolderDrops.inserted(model, model.item("f"), "f", 0))
    }

    @Test
    fun widgetStaysOut() {
        val model = withFolder(item("w", ContainerType.WORKSPACE, ItemType.WIDGET))
        assertSame(model, FolderDrops.inserted(model, model.item("w"), "f", 0))
    }

    @Test
    fun goneFolderTakesNothing() {
        val model = withFolder(item("h", ContainerType.WORKSPACE))
        assertSame(model, FolderDrops.inserted(model, model.item("h"), "missing", 0))
    }

    @Test
    fun memberAlreadyThereIsLeftAlone() {
        val model = withFolder()
        assertSame(model, FolderDrops.inserted(model, model.item("b"), "f", 0))
    }
}
