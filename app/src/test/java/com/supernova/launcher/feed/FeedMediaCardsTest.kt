package com.supernova.launcher.feed

import com.supernova.launcher.data.LaunchableApp
import org.junit.Assert.assertEquals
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
