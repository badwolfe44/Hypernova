package com.hypernova.launcher.ui

import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Add to Dock from the drawer's or search's menu: the first free dock slot.
class DockFirstFreeRankTest {

    private fun dock(rank: Int) =
        LauncherItem(id = "d$rank", itemType = ItemType.APP, container = ContainerType.DOCK, rank = rank)

    @Test
    fun anEmptyDockTakesItsFirstSlot() {
        assertEquals(0, DockPages.firstFreeRank(emptyList(), dockCount = 5, pages = 1))
    }

    @Test
    fun theFirstGapFromTheLeftIsTaken() {
        val items = listOf(dock(0), dock(1), dock(3))
        assertEquals(2, DockPages.firstFreeRank(items, dockCount = 5, pages = 1))
    }

    @Test
    fun aFullMainPageGoesOnToTheAddedPages() {
        val items = (0 until 5).map(::dock) + dock(6)
        assertEquals(5, DockPages.firstFreeRank(items, dockCount = 5, pages = 2))
        assertEquals(7, DockPages.firstFreeRank(items + dock(5), dockCount = 5, pages = 2))
    }

    @Test
    fun aFullDockHasNoSlot() {
        assertNull(DockPages.firstFreeRank((0 until 5).map(::dock), dockCount = 5, pages = 1))
        assertNull(DockPages.firstFreeRank((0 until 10).map(::dock), dockCount = 5, pages = 2))
        assertNull(DockPages.firstFreeRank(emptyList(), dockCount = 0, pages = 1))
    }

    @Test
    fun homeScreenItemsAndRanksPastTheDockDoNotCount() {
        val home = LauncherItem(id = "h", itemType = ItemType.APP, container = ContainerType.WORKSPACE, rank = 0)
        assertEquals(0, DockPages.firstFreeRank(listOf(home, dock(9)), dockCount = 5, pages = 1))
        // A stored page count of 0 still reads as the one main page.
        assertEquals(1, DockPages.firstFreeRank(listOf(dock(0)), dockCount = 5, pages = 0))
    }
}
