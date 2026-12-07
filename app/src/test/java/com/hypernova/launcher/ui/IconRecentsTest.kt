package com.hypernova.launcher.ui

import com.hypernova.launcher.data.AppIconSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconRecentsTest {

    private val calendar = RecentIcon("com.example.pack", "ic_calendar")
    private val camera = RecentIcon("com.example.pack", "ic_camera")
    private val chrome = RecentIcon(AppIconSource.PACK, "0/com.android.chrome/com.google.android.apps.chrome.Main")

    @Test
    fun nothingSavedIsThePickerAsBefore() {
        // A phone that never picked an icon, or data from before #102.
        assertTrue(IconRecents.decode(null).isEmpty())
        assertTrue(IconRecents.decode("").isEmpty())
        assertNull(IconRecents.openOn(null, setOf("com.example.pack")))
    }

    @Test
    fun recentsRoundTrip() {
        val recents = listOf(calendar, chrome, camera)
        assertEquals(recents, IconRecents.decode(IconRecents.encode(recents)))
    }

    @Test
    fun unreadableLinesAreSkipped() {
        val text = "garbage\n\tic_x\ncom.example.pack\t\n" + IconRecents.encode(listOf(calendar))
        assertEquals(listOf(calendar), IconRecents.decode(text))
    }

    @Test
    fun aPickGoesFirstOnceAndTheRowKeepsADozen() {
        assertEquals(listOf(camera, calendar), IconRecents.add(listOf(calendar), camera))
        // Picked again: moved to the front, not listed twice.
        assertEquals(listOf(calendar, camera), IconRecents.add(listOf(camera, calendar), calendar))
        val many = (1..IconRecents.MAX).map { RecentIcon("com.example.pack", "ic_$it") }
        val added = IconRecents.add(many, camera)
        assertEquals(IconRecents.MAX, added.size)
        assertEquals(camera, added.first())
        assertEquals(many.dropLast(1), added.drop(1))
    }

    @Test
    fun decodingKeepsAtMostADozen() {
        val many = (1..IconRecents.MAX + 3).map { RecentIcon("com.example.pack", "ic_$it") }
        assertEquals(many.take(IconRecents.MAX), IconRecents.decode(IconRecents.encode(many)))
    }

    @Test
    fun opensOnTheLastSourceOnlyWhileItIsThere() {
        assertEquals("com.example.pack", IconRecents.openOn("com.example.pack", setOf("com.example.pack")))
        // The pack was uninstalled: back to the source list.
        assertNull(IconRecents.openOn("com.example.pack", setOf("com.other.pack")))
        // App icons are always there.
        assertEquals(AppIconSource.PACK, IconRecents.openOn(AppIconSource.PACK, emptySet()))
    }

    @Test
    fun aGoneSourceIsDroppedButAnUnknownOneIsOnlyHidden() {
        val recents = listOf(calendar, chrome, camera)
        // The pack left: its icons go from the row and from the saved list.
        val (shown, kept) = IconRecents.sift(recents, installed = { it.pack != calendar.pack }, known = { true })
        assertEquals(listOf(chrome), shown)
        assertEquals(listOf(chrome), kept)
        // No app list yet: the app icon is hidden but stays saved.
        val (hidden, saved) = IconRecents.sift(
            recents,
            installed = { !AppIconSource.isAppIcon(it.pack) },
            known = { !AppIconSource.isAppIcon(it.pack) }
        )
        assertEquals(listOf(calendar, camera), hidden)
        assertEquals(recents, saved)
    }
}
