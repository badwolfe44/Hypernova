package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeepPlaceTest {

    private val token = 42L

    // A Bundle stand-in: the entries as the activity writes them.
    private fun read(entries: Map<String, Any>, token: Long = this.token): KeepPlace? =
        KeepPlace.read(token, { entries[it] as? Int }, { entries[it] as? String })

    @Test
    fun `a page with the drawer and a home folder open comes back whole`() {
        val place = KeepPlace(
            page = 2,
            drawer = KeepPlace.Drawer(KeepPlace.groupTab("g1"), DrawerTabScroll.Spot(item = 14, offset = -22, page = 3)),
            homeFolder = "folder-7"
        )
        assertEquals(place, read(place.entries(token)))
    }

    @Test
    fun `a drawer folder and the Work tab come back`() {
        val place = KeepPlace(
            page = 0,
            drawer = KeepPlace.Drawer(KeepPlace.TAB_WORK, DrawerTabScroll.Spot(-1, 0, 0)),
            drawerFolder = "group-3"
        )
        assertEquals(place, read(place.entries(token)))
    }

    @Test
    fun `a closed drawer writes no drawer entries`() {
        val entries = KeepPlace(page = 1).entries(token)
        assertEquals(setOf(KeepPlace.KEY_TOKEN, KeepPlace.KEY_PAGE), entries.keys)
        assertEquals(KeepPlace(page = 1), read(entries))
    }

    @Test
    fun `a state saved before a process was killed is not used`() {
        assertNull(read(KeepPlace(page = 3).entries(token), token = 7L))
    }

    @Test
    fun `saved state without the place reads as nothing to come back to`() {
        assertNull(read(emptyMap()))
        // Another key of the activity's own, and no place.
        assertNull(read(mapOf("android:viewHierarchyState" to "x")))
    }

    @Test
    fun `a drawer tab without its scroll entries opens that tab from the top`() {
        val entries = mapOf(
            KeepPlace.KEY_TOKEN to token.toString(),
            KeepPlace.KEY_PAGE to 1,
            KeepPlace.KEY_DRAWER_TAB to KeepPlace.TAB_ALL
        )
        assertEquals(
            KeepPlace(1, KeepPlace.Drawer(KeepPlace.TAB_ALL, DrawerTabScroll.Spot(0, 0, 0))),
            read(entries)
        )
    }

    private val drawer = KeepPlace.Drawer(KeepPlace.groupTab("g1"), DrawerTabScroll.Spot(item = 9, offset = -4, page = 0))

    @Test
    fun `a home press from an app keeps the page and the spared drawer, never a folder`() {
        val place = KeepPlace(page = 3, drawer = drawer, homeFolder = "folder-7")
        assertEquals(KeepPlace(page = 3, drawer = drawer), place.keptThrough(keepPage = true, keepDrawer = true))
        assertEquals(KeepPlace(page = 3), place.keptThrough(keepPage = true, keepDrawer = false))
        assertEquals(KeepPlace(page = null, drawer = drawer), place.keptThrough(keepPage = false, keepDrawer = true))
    }

    @Test
    fun `a reset that keeps nothing of the place leaves nothing to put back`() {
        assertNull(KeepPlace(page = 3, drawerFolder = "group-3").keptThrough(keepPage = false, keepDrawer = true))
        assertNull(KeepPlace(page = 3, drawer = drawer).keptThrough(keepPage = false, keepDrawer = false))
    }

    @Test
    fun `a place without its page writes none and comes back without one`() {
        val place = KeepPlace(page = null, drawer = drawer)
        val entries = place.entries(token)
        assertFalse(KeepPlace.KEY_PAGE in entries)
        assertEquals(place, read(entries))
        assertNull(read(mapOf(KeepPlace.KEY_TOKEN to token.toString())))
    }

    @Test
    fun `the save count beside the place leaves it reading the same`() {
        val place = KeepPlace(page = 2, homeFolder = "folder-7")
        assertEquals(place, read(place.entries(token) + (KeepPlace.KEY_SAVE to 5)))
    }

    @Test
    fun `group tabs are told apart from the fixed tabs by their id`() {
        assertEquals("group:all", KeepPlace.groupTab("all"))
        assertNotEquals(KeepPlace.TAB_ALL, KeepPlace.groupTab("all"))
    }
}
