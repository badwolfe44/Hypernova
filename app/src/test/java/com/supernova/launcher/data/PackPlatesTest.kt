package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// What a pack puts on the apps it has no icon for: every iconback, iconmask
// and iconupon image, its scale, and whether its mask keeps or cuts.
class PackPlatesTest {

    @Test
    fun everyNumberedImageCounts() {
        // A pack that starts at img0 or skips one still has its images read.
        assertEquals(listOf("icon_back"), PackPlates.images(listOf("img2" to "icon_back")))
        assertEquals(listOf("icon_upon"), PackPlates.images(listOf("img0" to "icon_upon")))
    }

    @Test
    fun imagesGoInTheirNumbersOrderAndSkipBlanks() {
        val attributes = listOf("img3" to "c", "img1" to " ", "img2" to "b ", "img10" to "d")
        assertEquals(listOf("b", "c", "d"), PackPlates.images(attributes))
    }

    @Test
    fun otherwiseNamedImagesFollowTheNumberedOnes() {
        // A gloss or mask under another name is read too, after img1, img2...
        assertEquals(listOf("gloss"), PackPlates.images(listOf("img" to "gloss")))
        assertEquals(listOf("m"), PackPlates.images(listOf("mask" to " m ")))
        val attributes = listOf("image" to "x", "img2" to "b", "imgA" to "y", "other" to " ", "img1" to "a")
        assertEquals(listOf("a", "b", "x", "y"), PackPlates.images(attributes))
    }

    @Test
    fun scaleIsClampedAndABadFactorKeepsIt() {
        assertEquals(0.55f, PackPlates.scaleOf(".55", PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(0.8f, PackPlates.scaleOf(" 0.8 ", PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(PackPlates.DEFAULT_SCALE, PackPlates.scaleOf(null, PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(PackPlates.DEFAULT_SCALE, PackPlates.scaleOf("big", PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(PackPlates.DEFAULT_SCALE, PackPlates.scaleOf("0", PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(PackPlates.DEFAULT_SCALE, PackPlates.scaleOf("-1", PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(PackPlates.DEFAULT_SCALE, PackPlates.scaleOf("NaN", PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(1f, PackPlates.scaleOf("1.4", PackPlates.DEFAULT_SCALE), 0f)
        assertEquals(PackPlates.MIN_SCALE, PackPlates.scaleOf("0.05", PackPlates.DEFAULT_SCALE), 0f)
        // A second <scale> that can't be read leaves the first one's.
        assertEquals(0.6f, PackPlates.scaleOf("?", 0.6f), 0f)
    }

    @Test
    fun aShapedMaskKeepsItsInside() {
        assertTrue(PackPlates.keepsInside(cornerAlpha = 0, middleAlpha = 255))
        // A cut-out mask: solid at the corner, clear in the middle.
        assertFalse(PackPlates.keepsInside(cornerAlpha = 255, middleAlpha = 0))
        // A mask clear all over cuts nothing.
        assertFalse(PackPlates.keepsInside(cornerAlpha = 0, middleAlpha = 0))
    }

    @Test
    fun aPackWithNoPlatesLeavesAppsAlone() {
        assertNull(PackPlates.EMPTY.forComponent("pkg/cls"))
        assertNull(PackPlates.EMPTY.forComponent(null))
    }

    @Test
    fun probesFromBeforeTheArtBoxStillCount() {
        // Written before the art box was kept: version, density, night.
        val old = IconPackRepository.rememberedProbes("1700|480|1", 1700L)!!
        assertEquals(listOf("1700", "480", "1"), old)
        val current = IconPackRepository.rememberedProbes("1700|480|0|0.84", 1700L)!!
        assertEquals(0.84f, PackArtBox.decode(current[3])!!, 0f)
        // A pack with no art to measure keeps an empty box.
        assertNull(PackArtBox.decode(IconPackRepository.rememberedProbes("1700|0|0|", 1700L)!![3]))
        // Another version's, or nothing at all, is worked out afresh.
        assertNull(IconPackRepository.rememberedProbes("1600|480|1|0.8", 1700L))
        assertNull(IconPackRepository.rememberedProbes(null, 1700L))
        assertNull(IconPackRepository.rememberedProbes("1700|480", 1700L))
    }

    @Test
    fun anotherPacksBoxIsRememberedPerVersion() {
        assertEquals(0.84f, PackArtBox.decode(IconPackRepository.rememberedArtBox("1700|0.84", 1700L))!!, 0f)
        // A pack with no art to measure is remembered as having none.
        assertEquals("", IconPackRepository.rememberedArtBox("1700|", 1700L))
        // Nothing remembered (a cache from before boxes were kept, or one
        // cleared), another version's, or anything else: measured afresh.
        assertNull(IconPackRepository.rememberedArtBox(null, 1700L))
        assertNull(IconPackRepository.rememberedArtBox("1600|0.84", 1700L))
        assertNull(IconPackRepository.rememberedArtBox("1700|480|0|0.84", 1700L))
    }
}
