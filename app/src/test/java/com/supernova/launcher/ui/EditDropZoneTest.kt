package com.supernova.launcher.ui

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The drop bar's Edit zone shows for a home or dock icon only.
class EditDropZoneTest {

    private fun item(type: ItemType, container: ContainerType) =
        LauncherItem(id = "i", itemType = type, container = container)

    @Test
    fun homeAndDockIconsAreEditable() {
        assertTrue(editableByDrop(item(ItemType.APP, ContainerType.WORKSPACE)))
        assertTrue(editableByDrop(item(ItemType.APP, ContainerType.DOCK)))
        assertTrue(editableByDrop(item(ItemType.SHORTCUT, ContainerType.WORKSPACE)))
        assertTrue(editableByDrop(item(ItemType.SHORTCUT, ContainerType.DOCK)))
    }

    @Test
    fun foldersWidgetsAndFolderMembersAreNot() {
        assertFalse(editableByDrop(item(ItemType.FOLDER, ContainerType.WORKSPACE)))
        assertFalse(editableByDrop(item(ItemType.FOLDER, ContainerType.DOCK)))
        assertFalse(editableByDrop(item(ItemType.WIDGET, ContainerType.WORKSPACE)))
        assertFalse(editableByDrop(item(ItemType.APP, ContainerType.FOLDER)))
        assertFalse(editableByDrop(item(ItemType.SHORTCUT, ContainerType.FOLDER)))
    }
}
