package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Folder covers (#127): the member a swipe-to-open folder's tap opens, and
// the one whose icon and name it wears.
class FolderCoverTest {

    private fun member(id: String, rank: Int, type: ItemType = ItemType.APP) = LauncherItem(
        id = id, itemType = type, container = ContainerType.FOLDER, rank = rank,
        label = "App $id", folderId = "f", packageName = "p.$id", className = "c.$id"
    )

    private val folder = LauncherItem(id = "f", itemType = ItemType.FOLDER, label = "Folder", swipeToOpen = true)

    // Out of rank order on purpose: the window's order is by rank.
    private val model = LauncherModel(items = listOf(folder, member("b", 1), member("a", 0), member("c", 2)))
    private val members = FolderCover.members(model, "f")

    @Test
    fun membersAreInTheWindowsOrder() {
        assertEquals(listOf("a", "b", "c"), members.map { it.id })
    }

    @Test
    fun noPickedCoverIsTheFirstApp() {
        assertEquals("a", FolderCover.cover(folder, members)?.id)
    }

    @Test
    fun aPickedCoverIsOpened() {
        assertEquals("c", FolderCover.cover(folder.copy(coverId = "c"), members)?.id)
    }

    @Test
    fun aCoverNoLongerInTheFolderFallsBackToTheFirst() {
        assertEquals("a", FolderCover.cover(folder.copy(coverId = "gone"), members)?.id)
    }

    @Test
    fun anEmptyFolderHasNoCover() {
        assertNull(FolderCover.cover(folder, emptyList()))
        assertNull(FolderCover.face(folder.copy(showCover = true), emptyList()))
    }

    @Test
    fun theFaceNeedsShowCoverAndSwipeToOpen() {
        assertNull(FolderCover.face(folder, members))
        assertNull(FolderCover.face(folder.copy(showCover = true, swipeToOpen = false), members))
        assertEquals("b", FolderCover.face(folder.copy(showCover = true, coverId = "b"), members)?.id)
    }

    @Test
    fun aFolderInsideIsNoChoiceAndFirstAppPassesItOver() {
        val inner = listOf(member("x", 0, ItemType.FOLDER), member("a", 1), member("b", 2))
        assertEquals(listOf("a", "b"), FolderCover.choices(inner).map { it.id })
        assertEquals("a", FolderCover.cover(folder, inner)?.id)
        assertEquals("a", FolderCover.face(folder.copy(showCover = true), inner)?.id)
        // A pick that is a folder (never offered) is passed over too.
        assertEquals("a", FolderCover.cover(folder.copy(coverId = "x"), inner)?.id)
    }

    // Open first app (GestureAction.LAUNCH_FOLDER_ITEM): an app or shortcut
    // by its place, a folder inside passed over as First app passes it.
    @Test
    fun openFirstAppTakesTheAppAtItsPlace() {
        assertEquals("a", FolderCover.itemAt(members, 0)?.id)
        assertEquals("c", FolderCover.itemAt(members, 2)?.id)
        val inner = listOf(member("x", 0, ItemType.FOLDER), member("a", 1), member("b", 2))
        assertEquals("a", FolderCover.itemAt(inner, 0)?.id)
        assertEquals("b", FolderCover.itemAt(inner, 1)?.id)
    }

    // A place the folder no longer has, or a folder of folders: nothing to
    // launch, so the folder opens instead.
    @Test
    fun openFirstAppHasNothingPastTheFolderApps() {
        assertNull(FolderCover.itemAt(members, 3))
        assertNull(FolderCover.itemAt(emptyList(), 0))
        assertNull(FolderCover.itemAt(listOf(member("x", 0, ItemType.FOLDER)), 0))
    }

    @Test
    fun aFolderOfFoldersOpensItsFirstAndHasNoFace() {
        val inner = listOf(member("x", 0, ItemType.FOLDER), member("y", 1, ItemType.FOLDER))
        assertEquals("x", FolderCover.cover(folder, inner)?.id)
        assertNull(FolderCover.face(folder.copy(showCover = true), inner))
    }

    @Test
    fun theKeyIsEmptyForAnUncoveredFolderAndFollowsTheCover() {
        assertEquals("", FolderCover.key(model, "f"))
        val covered = model.copy(items = model.items.map { if (it.id == "f") it.copy(showCover = true) else it })
        val renamed = covered.copy(items = covered.items.map { if (it.id == "a") it.copy(label = "New") else it })
        assertNotEquals("", FolderCover.key(covered, "f"))
        assertNotEquals(FolderCover.key(covered, "f"), FolderCover.key(renamed, "f"))
    }

    @Test
    fun aFolderSavedBeforeCoversDecodesWithNone() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val item = json.decodeFromString(
            LauncherItem.serializer(),
            """{"id":"f","itemType":"FOLDER","label":"Games","swipeToOpen":true,"keepSorted":true}"""
        )
        assertNull(item.coverId)
        assertFalse(item.showCover)
        assertEquals(true, item.swipeToOpen)
    }
}
