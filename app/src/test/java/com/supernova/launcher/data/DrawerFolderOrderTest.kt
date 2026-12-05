package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// A drawer folder's own order (#76): a rearranged card stored as the
// members' order, and the card listed in it once it has one.
class DrawerFolderOrderTest {

    private fun folder(vararg members: String, manual: Boolean = false, smart: Boolean = false) =
        DrawerGroup("F", linkedSetOf(*members), 0, DrawerGroupType.FOLDER, smart = smart, manualOrder = manual)

    @Test
    fun aFolderWithoutItsOwnOrderListsAsGiven() {
        val entries = listOf("c", "a", "b")
        assertSame(entries, DrawerFolderOrder.sorted(entries, folder("a", "b", "c")) { it })
    }

    @Test
    fun aFolderWithItsOwnOrderListsByItsMembers() {
        val group = folder("b", "c", "a", manual = true)
        assertEquals(listOf("b", "c", "a"), DrawerFolderOrder.sorted(listOf("a", "b", "c"), group) { it })
        // Anything not a member goes last, as it came.
        assertEquals(listOf("b", "a", "y", "x"), DrawerFolderOrder.sorted(listOf("y", "a", "x", "b"), group) { it })
    }

    @Test
    fun aReorderStoresTheCardsOrderAndMarksIt() {
        val next = DrawerFolderOrder.reordered(folder("a", "b", "c"), listOf("c", "a", "b"))
        assertEquals(listOf("c", "a", "b"), next.members.toList())
        assertTrue(next.manualOrder)
    }

    @Test
    fun membersTheCardDoesntShowKeepTheirPlaces() {
        // b is hidden for now: it stays second.
        val next = DrawerFolderOrder.reordered(folder("a", "b", "c", "d"), listOf("d", "c", "a"))
        assertEquals(listOf("d", "b", "c", "a"), next.members.toList())
    }

    @Test
    fun keysThatArentMembersAreLeftOut() {
        val next = DrawerFolderOrder.reordered(folder("a", "b"), listOf("b", "z", "a", "b"))
        assertEquals(listOf("b", "a"), next.members.toList())
    }

    @Test
    fun aReorderMakesASmartFolderTheUsers() {
        assertFalse(DrawerFolderOrder.reordered(folder("a", "b", smart = true), listOf("b", "a")).smart)
    }

    @Test
    fun theStoredOrderSurvivesTheCodec() {
        val next = DrawerFolderOrder.reordered(folder("a", "b", "c"), listOf("b", "c", "a"))
        val decoded = DrawerGroup.decode(next.encode())!!
        assertEquals(listOf("b", "c", "a"), DrawerFolderOrder.sorted(listOf("a", "b", "c"), decoded) { it })
    }
}
