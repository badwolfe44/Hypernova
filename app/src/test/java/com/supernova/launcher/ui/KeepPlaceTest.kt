package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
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

    @Test
    fun `group tabs are told apart from the fixed tabs by their id`() {
        assertEquals("group:all", KeepPlace.groupTab("all"))
        assertNotEquals(KeepPlace.TAB_ALL, KeepPlace.groupTab("all"))
    }
}
