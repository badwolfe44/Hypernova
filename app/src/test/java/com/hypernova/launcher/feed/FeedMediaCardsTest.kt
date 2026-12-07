package com.hypernova.launcher.feed

import com.hypernova.launcher.data.LaunchableApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMediaCardsTest {

    // The Screenshots card asks for the screenshots folder, Photos for every
    // other picture, both with the same one argument.
    @Test
    fun screenshotsAndPhotosAreEachOthersComplement() {
        assertEquals("bucket_display_name = ?", PicturesQuery.selection(PicturesQuery.Kind.SCREENSHOTS))
        val photos = PicturesQuery.selection(PicturesQuery.Kind.PHOTOS)
        assertTrue(photos.contains("!= ?"))
        // A picture whose folder is not named is a photo, not nothing.
        assertTrue(photos.contains("IS NULL"))
        assertEquals(listOf("Screenshots"), PicturesQuery.selectionArgs().toList())
    }

    // Photos limited to albums asks for those folders only, still never the
    // screenshots one, with one argument per album; Screenshots ignores them.
    @Test
    fun photosLimitedToAlbumsAskForThoseFolders() {
        val albums = listOf("Camera", "WhatsApp Images")
        assertEquals(
            "(bucket_display_name != ? AND bucket_display_name IN (?,?))",
            PicturesQuery.selection(PicturesQuery.Kind.PHOTOS, albums)
        )
        assertEquals(
            listOf("Screenshots", "Camera", "WhatsApp Images"),
            PicturesQuery.selectionArgs(PicturesQuery.Kind.PHOTOS, albums).toList()
        )
        // No albums chosen is today's query.
        assertEquals(
            PicturesQuery.selection(PicturesQuery.Kind.PHOTOS),
            PicturesQuery.selection(PicturesQuery.Kind.PHOTOS, emptyList())
        )
        assertEquals(listOf("Screenshots"), PicturesQuery.selectionArgs(PicturesQuery.Kind.PHOTOS).toList())
        assertEquals("bucket_display_name = ?", PicturesQuery.selection(PicturesQuery.Kind.SCREENSHOTS, albums))
        assertEquals(
            listOf("Screenshots"),
            PicturesQuery.selectionArgs(PicturesQuery.Kind.SCREENSHOTS, albums).toList()
        )
    }

    // A card's header opens its album when it is one: Screenshots always,
    // Photos only when limited to a single album. Every album, several, or
    // no picture shown yet opens the gallery app itself.
    @Test
    fun headerOpensTheAlbumOnlyWhenTheCardIsOne() {
        assertEquals(42L, PicturesQuery.albumToOpen(PicturesQuery.Kind.SCREENSHOTS, emptyList(), 42L))
        assertEquals(42L, PicturesQuery.albumToOpen(PicturesQuery.Kind.SCREENSHOTS, listOf("Camera", "Art"), 42L))
        assertEquals(7L, PicturesQuery.albumToOpen(PicturesQuery.Kind.PHOTOS, listOf("Camera"), 7L))
        assertNull(PicturesQuery.albumToOpen(PicturesQuery.Kind.PHOTOS, emptyList(), 7L))
        assertNull(PicturesQuery.albumToOpen(PicturesQuery.Kind.PHOTOS, listOf("Camera", "Art"), 7L))
        assertNull(PicturesQuery.albumToOpen(PicturesQuery.Kind.SCREENSHOTS, emptyList(), null))
        assertNull(PicturesQuery.albumToOpen(PicturesQuery.Kind.PHOTOS, listOf("Camera"), null))
    }

    // The header opens a folder only when every picture shown is in it: two
    // folders with the same name (Pictures/Screenshots and DCIM/Screenshots,
    // or a Camera folder on the SD card too) open the gallery app instead.
    @Test
    fun headerOpensAFolderOnlyWhenEveryShownPictureIsInIt() {
        assertEquals(42L, PicturesQuery.sharedBucket(listOf(42L, 42L, 42L)))
        assertEquals(42L, PicturesQuery.sharedBucket(listOf(42L)))
        assertNull(PicturesQuery.sharedBucket(listOf(42L, 7L, 42L)))
        assertNull(PicturesQuery.sharedBucket(listOf(42L, null)))
        assertNull(PicturesQuery.sharedBucket(listOf(null, null)))
        assertNull(PicturesQuery.sharedBucket(emptyList()))
        assertNull(
            PicturesQuery.albumToOpen(
                PicturesQuery.Kind.SCREENSHOTS, emptyList(), PicturesQuery.sharedBucket(listOf(42L, 7L))
            )
        )
    }

    // The checklist lists each folder once with its count, by name, leaving
    // out Screenshots and pictures with no folder.
    @Test
    fun albumsAreCountedAndSortedWithoutScreenshots() {
        val albums = PicturesQuery.albumsOf(
            listOf("Camera", "download", null, "Screenshots", "Camera", "", "WhatsApp Images", "Camera")
        )
        assertEquals(
            listOf(
                PicturesQuery.Album("Camera", 3),
                PicturesQuery.Album("download", 1),
                PicturesQuery.Album("WhatsApp Images", 1)
            ),
            albums
        )
    }

    // Every listed album ticked is every album (empty, new ones join);
    // otherwise the ticks, and albums not listed (partial access) stay.
    @Test
    fun theAlbumChecklistKeepsAlbumsItDidNotList() {
        val listed = listOf("Camera", "Download")
        assertEquals(emptySet<String>(), PicturesQuery.albumsAfter(emptySet(), listed, listed.toSet()))
        assertEquals(setOf("Camera"), PicturesQuery.albumsAfter(emptySet(), listed, setOf("Camera")))
        assertEquals(
            setOf("Old", "Download"),
            PicturesQuery.albumsAfter(setOf("Old", "Camera"), listed, setOf("Download"))
        )
        assertEquals(emptySet<String>(), PicturesQuery.albumsAfter(setOf("Old", "Camera"), listed, listed.toSet()))
        // Nothing ticked with full access would show nothing: refused.
        assertNull(PicturesQuery.albumsAfter(setOf("Old"), listed, emptySet()))
    }

    // With "Select photos", albums chosen earlier that the checklist didn't
    // list may still hold pictures not picked: OK with every listed album
    // ticked keeps them rather than going back to every album, and nothing
    // ticked still leaves them chosen.
    @Test
    fun selectPhotosKeepsChosenAlbumsTheChecklistDidNotList() {
        val listed = listOf("Camera")
        assertEquals(
            setOf("Camera", "WhatsApp Images"),
            PicturesQuery.albumsAfter(setOf("Camera", "WhatsApp Images"), listed, setOf("Camera"), partial = true)
        )
        assertEquals(
            setOf("WhatsApp Images"),
            PicturesQuery.albumsAfter(setOf("WhatsApp Images"), listed, emptySet(), partial = true)
        )
        // Nothing kept that way: all ticked is still every album, none refused.
        assertEquals(emptySet<String>(), PicturesQuery.albumsAfter(emptySet(), listed, setOf("Camera"), partial = true))
        assertEquals(emptySet<String>(), PicturesQuery.albumsAfter(setOf("Camera"), listed, setOf("Camera"), partial = true))
        assertNull(PicturesQuery.albumsAfter(setOf("Camera"), listed, emptySet(), partial = true))
    }

    // Android 13 split the storage permission; before it only that one exists.
    @Test
    fun theImagesPermissionFollowsTheAndroidVersion() {
        assertEquals("android.permission.READ_EXTERNAL_STORAGE", PicturesQuery.permissionFor(28))
        assertEquals("android.permission.READ_EXTERNAL_STORAGE", PicturesQuery.permissionFor(32))
        assertEquals("android.permission.READ_MEDIA_IMAGES", PicturesQuery.permissionFor(33))
        assertEquals("android.permission.READ_MEDIA_IMAGES", PicturesQuery.permissionFor(36))
    }

    // A thumbnail is shrunk by a power of two but never below the tile.
    @Test
    fun sampleSizeKeepsTheShorterSideAtTheTarget() {
        // 300 / 2 = 150 is already below it.
        assertEquals(1, PicturesQuery.sampleSize(300, 400, 192))
        // 1080 / 4 = 270 stays above it, 1080 / 8 = 135 does not.
        assertEquals(4, PicturesQuery.sampleSize(1080, 2400, 192))
        // 3000 / 8 = 375 stays above it, 3000 / 16 = 187 does not.
        assertEquals(8, PicturesQuery.sampleSize(4000, 3000, 192))
    }

    // Nothing sensible to say about a picture with no size.
    @Test
    fun sampleSizeOfNothingIsOne() {
        assertEquals(1, PicturesQuery.sampleSize(0, 0, 192))
        assertEquals(1, PicturesQuery.sampleSize(100, 100, 0))
    }

    private fun game(label: String) = LaunchableApp(packageName = "g.$label", className = "Main", label = label)

    // Most played first; the same count by name, so the order is stable.
    @Test
    fun gamesAreOrderedByLaunchesThenName() {
        val counts = mapOf("g.Zed" to 5, "g.Alpha" to 5, "g.Mid" to 9, "g.Never" to 0)
        val picked = FeedGames.pick(listOf(game("Zed"), game("Never"), game("Alpha"), game("Mid")), { counts[it.packageName] ?: 0 })
        assertEquals(listOf("Mid", "Alpha", "Zed", "Never"), picked.map { it.label })
    }

    // Names compare without case.
    @Test
    fun gameNamesSortWithoutCase() {
        val picked = FeedGames.pick(listOf(game("beta"), game("Alpha")), { 0 })
        assertEquals(listOf("Alpha", "beta"), picked.map { it.label })
    }

    // The card holds five, however many games there are.
    @Test
    fun theCardHoldsFiveGames() {
        val many = (1..9).map { game("G$it") }
        assertEquals(5, FeedGames.pick(many, { 0 }).size)
        assertEquals(2, FeedGames.pick(many, { 0 }, limit = 2).size)
    }
}
