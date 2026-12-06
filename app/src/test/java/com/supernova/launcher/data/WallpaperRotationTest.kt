package com.supernova.launcher.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

// Settings > Home screen > Rotate wallpaper (#126): what the store holds,
// when a new picture is owed, which picture comes next, and how big it is
// decoded and cut.
class WallpaperRotationTest {

    private val hour = 60 * 60 * 1000L
    private val day = 24 * hour
    private val folder = "content://com.android.externalstorage.documents/tree/primary%3APictures"

    private fun on(frequency: RotationFrequency = RotationFrequency.DAILY) =
        WallpaperRotation(enabled = true, folder = folder, frequency = frequency)

    @Test
    fun `a store from before wallpaper rotation reads as off, as it behaved then`() {
        val older = mutablePreferencesOf(
            stringPreferencesKey("icon_pack") to "com.example.pack",
            stringPreferencesKey("scheduled_export_frequency") to "DAILY"
        )
        assertEquals(WallpaperRotation(), WallpaperRotation.read(older))
        assertEquals(WallpaperRotation(), WallpaperRotation.read(emptyPreferences()))
        assertFalse(WallpaperRotation.read(older).enabled)
        assertFalse(WallpaperRotation.read(older).isDue(System.currentTimeMillis()))
        assertFalse(WallpaperRotation.read(older).isDue(System.currentTimeMillis(), screenOff = true))
        // And the settings decode as they did: nothing new in LauncherPrefs.
        assertEquals(LauncherPrefs(), LauncherPreferences.decode(emptyPreferences()))
    }

    @Test
    fun `what is written reads back, and an unknown value keeps its default`() {
        val values = mutablePreferencesOf()
        WallpaperRotation.writeEnabled(values, true)
        WallpaperRotation.writeFolder(values, folder, "Pictures")
        WallpaperRotation.writeFrequency(values, RotationFrequency.HOURLY)
        WallpaperRotation.writeOrder(values, RotationOrder.IN_ORDER)
        WallpaperRotation.writeTarget(values, RotationTarget.BOTH)
        WallpaperRotation.writeOutcome(values, 1_000L, RotationOutcome.OK, "b.jpg")
        val read = WallpaperRotation.read(values)
        assertTrue(read.enabled)
        assertTrue(read.active)
        assertEquals(folder, read.folder)
        assertEquals("Pictures", read.folderName)
        assertEquals(RotationFrequency.HOURLY, read.frequency)
        assertEquals(RotationOrder.IN_ORDER, read.order)
        assertEquals(RotationTarget.BOTH, read.target)
        assertEquals("b.jpg", read.lastFile)
        assertEquals(1_000L, read.lastChangedAt)
        assertEquals(RotationOutcome.OK, read.outcome)

        values[stringPreferencesKey("wallpaper_rotation_frequency")] = "WEEKLY"
        values[stringPreferencesKey("wallpaper_rotation_order")] = "BACKWARDS"
        values[stringPreferencesKey("wallpaper_rotation_target")] = "WATCH"
        values[stringPreferencesKey("wallpaper_rotation_outcome")] = "SOMETHING"
        val unknown = WallpaperRotation.read(values)
        assertEquals(RotationFrequency.DAILY, unknown.frequency)
        assertEquals(RotationOrder.SHUFFLE, unknown.order)
        assertEquals(RotationTarget.HOME, unknown.target)
        assertEquals(RotationOutcome.NONE, unknown.outcome)
    }

    @Test
    fun `a failure keeps the last picture, and a new folder starts afresh`() {
        val values = mutablePreferencesOf(booleanPreferencesKey("wallpaper_rotation_enabled") to true)
        WallpaperRotation.writeFolder(values, folder, "Pictures")
        WallpaperRotation.writeOutcome(values, 1_000L, RotationOutcome.OK, "a.jpg")
        WallpaperRotation.writeOutcome(values, 2_000L, RotationOutcome.NO_IMAGES)
        val failed = WallpaperRotation.read(values)
        assertEquals(1_000L, failed.lastChangedAt)
        assertEquals(2_000L, failed.lastAttemptAt)
        assertEquals("a.jpg", failed.lastFile)
        assertEquals(RotationOutcome.NO_IMAGES, failed.outcome)

        WallpaperRotation.writeFolder(values, "$folder%2FOther", "Other")
        val fresh = WallpaperRotation.read(values)
        assertTrue(fresh.enabled)
        assertEquals(0L, fresh.lastChangedAt)
        assertEquals("", fresh.lastFile)
        assertEquals(RotationOutcome.NONE, fresh.outcome)
    }

    @Test
    fun `off, or on with no folder, is never due`() {
        val now = 100 * day
        assertFalse(WallpaperRotation(folder = folder).isDue(now))
        assertFalse(WallpaperRotation(enabled = true).isDue(now))
        assertFalse(WallpaperRotation(enabled = true).isDue(now, screenOff = true))
    }

    @Test
    fun `each interval is due once it has passed, a little early counting`() {
        val now = 100 * day
        assertTrue(on().isDue(now))
        val daily = on().copy(lastChangedAt = now - 23 * hour, outcome = RotationOutcome.OK)
        assertTrue(daily.isDue(now))
        assertFalse(daily.copy(lastChangedAt = now - 20 * hour).isDue(now))
        val twelve = on(RotationFrequency.TWELVE_HOURS).copy(lastChangedAt = now - 12 * hour)
        assertTrue(twelve.isDue(now))
        assertFalse(twelve.copy(lastChangedAt = now - 10 * hour).isDue(now))
        val hourly = on(RotationFrequency.HOURLY).copy(lastChangedAt = now - 58 * 60 * 1000L)
        assertTrue(hourly.isDue(now))
        assertFalse(hourly.copy(lastChangedAt = now - 30 * 60 * 1000L).isDue(now))
        // A clock set back counts as due.
        assertTrue(daily.copy(lastChangedAt = now + day).isDue(now))
    }

    @Test
    fun `each time the screen turns on is due only as the screen goes off`() {
        val now = 100 * day
        val screen = on(RotationFrequency.SCREEN_ON).copy(lastChangedAt = now - 1000L, outcome = RotationOutcome.OK)
        assertFalse(screen.isDue(now))
        assertTrue(screen.isDue(now, screenOff = true))
        // The timed ones catch up as the screen goes off too.
        assertTrue(on().isDue(now, screenOff = true))
    }

    @Test
    fun `a folder just picked is owed its first picture at once, whatever the schedule`() {
        val now = 100 * day
        val values = mutablePreferencesOf(booleanPreferencesKey("wallpaper_rotation_enabled") to true)
        WallpaperRotation.writeFrequency(values, RotationFrequency.SCREEN_ON)
        WallpaperRotation.writeFolder(values, folder, "Pictures")
        WallpaperRotation.writeOutcome(values, now - 1000L, RotationOutcome.OK, "a.jpg")
        assertFalse(WallpaperRotation.read(values).isDue(now))
        // Another folder picked: due now, not only as the screen goes off.
        WallpaperRotation.writeFolder(values, "$folder%2FOther", "Other")
        assertTrue(WallpaperRotation.read(values).isDue(now))
        // A first try that failed still waits its hour.
        WallpaperRotation.writeOutcome(values, now - 1000L, RotationOutcome.NO_IMAGES)
        assertFalse(WallpaperRotation.read(values).isDue(now))
        assertFalse(WallpaperRotation.read(values).isDue(now, screenOff = true))
    }

    @Test
    fun `in order goes on beyond unreadable files a try passed over`() {
        val names = listOf("a.jpg") + (1..10).map { "b%02d.jpg".format(it) } + listOf("c.jpg", "d.jpg")
        // From the last picture set: the ten that won't open come first.
        val first = WallpaperRotation.candidates(names, RotationOrder.IN_ORDER, "a.jpg").take(WallpaperRotation.MAX_TRIES)
        assertEquals((1..10).map { "b%02d.jpg".format(it) }, first)

        val values = mutablePreferencesOf(booleanPreferencesKey("wallpaper_rotation_enabled") to true)
        WallpaperRotation.writeFolder(values, folder, "Pictures")
        WallpaperRotation.writeOutcome(values, 1_000L, RotationOutcome.OK, "a.jpg")
        WallpaperRotation.writeOutcome(values, 2_000L, RotationOutcome.NO_IMAGES, passed = first.last())
        val stuck = WallpaperRotation.read(values)
        assertEquals("a.jpg", stuck.lastFile)
        assertEquals("b10.jpg", stuck.passedTo)
        // The next try goes on from there, the picture on show still last.
        assertEquals(
            listOf("c.jpg", "d.jpg") + (1..10).map { "b%02d.jpg".format(it) } + "a.jpg",
            WallpaperRotation.candidates(names, RotationOrder.IN_ORDER, stuck.lastFile, from = stuck.passedTo)
        )
        // A picture set forgets the place; so does another folder.
        WallpaperRotation.writeOutcome(values, 3_000L, RotationOutcome.OK, "c.jpg")
        assertEquals("", WallpaperRotation.read(values).passedTo)
        WallpaperRotation.writeOutcome(values, 4_000L, RotationOutcome.NO_IMAGES, passed = "d.jpg")
        WallpaperRotation.writeFolder(values, "$folder%2FOther", "Other")
        assertEquals("", WallpaperRotation.read(values).passedTo)
        // A store from before the place was kept reads as none.
        val older = mutablePreferencesOf(
            booleanPreferencesKey("wallpaper_rotation_enabled") to true,
            stringPreferencesKey("wallpaper_rotation_folder") to folder,
            stringPreferencesKey("wallpaper_rotation_last_file") to "a.jpg"
        )
        assertEquals("", WallpaperRotation.read(older).passedTo)
        assertEquals("a.jpg", WallpaperRotation.read(older).lastFile)
    }

    @Test
    fun `a failed try waits an hour before the next`() {
        val now = 100 * day
        val failed = on(RotationFrequency.SCREEN_ON).copy(
            lastChangedAt = now - 3 * day,
            lastAttemptAt = now - 10 * 60 * 1000L,
            outcome = RotationOutcome.FOLDER_GONE
        )
        assertFalse(failed.isDue(now, screenOff = true))
        assertTrue(failed.copy(lastAttemptAt = now - hour).isDue(now, screenOff = true))
        val daily = on().copy(lastChangedAt = now - 3 * day, lastAttemptAt = now - 1000L, outcome = RotationOutcome.FAILED)
        assertFalse(daily.isDue(now))
        assertTrue(daily.copy(lastAttemptAt = now - 2 * hour).isDue(now))
    }

    @Test
    fun `in order goes on by name from the last picture, around to the first`() {
        val names = listOf("c.jpg", "A.jpg", "b.png", "d.webp")
        assertEquals(
            listOf("A.jpg", "b.png", "c.jpg", "d.webp"),
            WallpaperRotation.candidates(names, RotationOrder.IN_ORDER, "")
        )
        assertEquals(
            listOf("c.jpg", "d.webp", "A.jpg", "b.png"),
            WallpaperRotation.candidates(names, RotationOrder.IN_ORDER, "b.png")
        )
        // The last one comes back round last; a last one since deleted is
        // passed by name.
        assertEquals(
            listOf("A.jpg", "b.png", "c.jpg", "d.webp"),
            WallpaperRotation.candidates(names, RotationOrder.IN_ORDER, "d.webp")
        )
        assertEquals(
            listOf("c.jpg", "d.webp", "A.jpg", "b.png"),
            WallpaperRotation.candidates(names, RotationOrder.IN_ORDER, "bb.jpg")
        )
    }

    @Test
    fun `shuffle takes every picture once, the last one set at the end`() {
        val names = listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg", "e.jpg")
        repeat(20) { seed ->
            val order = WallpaperRotation.candidates(names, RotationOrder.SHUFFLE, "c.jpg", Random(seed))
            assertEquals(names.toSet(), order.toSet())
            assertEquals(names.size, order.size)
            assertEquals("c.jpg", order.last())
        }
        // A folder of one picture still has it.
        assertEquals(listOf("a.jpg"), WallpaperRotation.candidates(listOf("a.jpg"), RotationOrder.SHUFFLE, "a.jpg"))
        assertEquals(emptyList<String>(), WallpaperRotation.candidates(emptyList(), RotationOrder.SHUFFLE, "a.jpg"))
    }

    @Test
    fun `pictures are told by their type, or by name where the type is unknown`() {
        assertTrue(WallpaperRotation.isImage("x", "image/jpeg"))
        assertTrue(WallpaperRotation.isImage("photo.HEIC", null))
        assertTrue(WallpaperRotation.isImage("photo.webp", "application/octet-stream"))
        assertFalse(WallpaperRotation.isImage("notes.txt", null))
        assertFalse(WallpaperRotation.isImage("Holidays", "vnd.android.document/directory"))
        assertFalse(WallpaperRotation.isImage("clip.jpg", "video/mp4"))
    }

    @Test
    fun `a picture is decoded no smaller than covers the screen either way up`() {
        // A 12 MP photo on a 1080 by 2400 screen: its short side, 3000, is
        // more than the screen's long side but not twice it.
        assertEquals(1, WallpaperRotation.sampleSize(4000, 3000, 1080, 2400))
        // A 48 MP one halves, still covering it.
        assertEquals(2, WallpaperRotation.sampleSize(8000, 6000, 1080, 2400))
        assertEquals(4, WallpaperRotation.sampleSize(12000, 10000, 1080, 2400))
        // A small picture stays as it is.
        assertEquals(1, WallpaperRotation.sampleSize(640, 480, 1080, 2400))
        // A huge panorama is held to the decode cap.
        val sample = WallpaperRotation.sampleSize(40000, 2000, 1080, 2400)
        assertTrue(40000L * 2000 / (sample.toLong() * sample) <= com.supernova.launcher.ui.WallpaperCrop.MAX_DECODE_PIXELS)
    }

    @Test
    fun `the middle of the picture is cut to the screen's shape`() {
        // Wider than the screen: all its height, the middle of its width.
        assertEquals(WallpaperRotation.Crop(1460, 0, 1080, 2400), WallpaperRotation.coverCrop(4000, 2400, 1080, 2400))
        // Taller: all its width, the middle of its height.
        assertEquals(WallpaperRotation.Crop(0, 400, 1080, 2400), WallpaperRotation.coverCrop(1080, 3200, 1080, 2400))
        // The same shape: all of it.
        assertEquals(WallpaperRotation.Crop(0, 0, 540, 1200), WallpaperRotation.coverCrop(540, 1200, 1080, 2400))
    }

    @Test
    fun `a scrolling home screen gets the picture beyond the framed part`() {
        // A wide picture framed in its middle, the home page in the middle
        // of three: half the framed width again on either side.
        val framed = WallpaperRotation.coverCrop(4000, 2400, 1080, 2400)
        assertEquals(
            WallpaperRotation.Crop(920, 0, 2160, 2400),
            WallpaperRotation.widenForScrolling(framed, 4000, 2400, 0.5f)
        )
        // The home page first: all the extra on the right.
        assertEquals(
            WallpaperRotation.Crop(1460, 0, 2160, 2400),
            WallpaperRotation.widenForScrolling(framed, 4000, 2400, 0f)
        )
        // Only as far as the picture reaches.
        val narrow = WallpaperRotation.coverCrop(1600, 2400, 1080, 2400)
        assertEquals(
            WallpaperRotation.Crop(0, 0, 1600, 2400),
            WallpaperRotation.widenForScrolling(narrow, 1600, 2400, 0.5f)
        )
        // A picture of the screen's shape has nothing beyond it.
        val exact = WallpaperRotation.coverCrop(1080, 2400, 1080, 2400)
        assertEquals(exact, WallpaperRotation.widenForScrolling(exact, 1080, 2400, 0.5f))
    }
}
