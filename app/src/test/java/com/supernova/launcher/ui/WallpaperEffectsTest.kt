package com.supernova.launcher.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.IntBuffer
import kotlin.math.sqrt

class WallpaperEffectsTest {

    private val delta = 0.001f

    @Test
    fun bothSlidersAtZeroChangeNothing() {
        assertEquals(0f, WallpaperEffects.dimFraction(0), delta)
        assertEquals(0f, WallpaperEffects.blurSigma(0, 3f), delta)
        assertEquals(0, WallpaperEffects.boxRadius(0f))
        assertEquals(0f, WallpaperEffects.renderEffectRadius(0f), delta)
        val line = intArrayOf(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 0x80000000.toInt(), 0xFF00FF00.toInt())
        val before = line.copyOf()
        WallpaperEffects.dimLine(line, line.size, 0f)
        WallpaperEffects.blurLine(line, line.size, 0, IntArray(line.size))
        assertArrayEquals(before, line)
    }

    @Test
    fun theSlidersAreClampedToTheirRanges() {
        assertEquals(0.9f, WallpaperEffects.dimFraction(150), delta)
        assertEquals(0f, WallpaperEffects.dimFraction(-5), delta)
        assertEquals(WallpaperEffects.MAX_BLUR_DP * 2f, WallpaperEffects.blurSigma(400, 2f), delta)
        assertEquals(WallpaperEffects.MAX_BLUR_DP, WallpaperEffects.blurSigma(50, 2f), delta)
    }

    @Test
    fun dimTakesColourTowardBlackAndKeepsAlpha() {
        assertEquals(0xFF804020.toInt(), WallpaperEffects.dim(0xFFFF8040.toInt(), 0.5f))
        assertEquals(0x7F000000, WallpaperEffects.dim(0x7FFFFFFF, 1f))
        assertEquals(0xFF336699.toInt(), WallpaperEffects.dim(0xFF336699.toInt(), 0f))
    }

    @Test
    fun theBoxRadiusSpreadsLikeTheSigma() {
        // Three boxes of radius r have variance r(r + 1).
        for (sigma in listOf(2f, 5f, 12.5f, 40f)) {
            val r = WallpaperEffects.boxRadius(sigma)
            assertEquals(sigma, sqrt((r * (r + 1)).toFloat()), 0.75f)
        }
    }

    @Test
    fun theRenderEffectRadiusGivesTheSameSigmaInSkia() {
        val sigma = 30f
        val radius = WallpaperEffects.renderEffectRadius(sigma)
        assertEquals(sigma, 0.57735f * radius + 0.5f, delta)
    }

    @Test
    fun aFlatLineStaysFlatWhenBlurred() {
        val line = IntArray(50) { 0xFF4080C0.toInt() }
        WallpaperEffects.blurLine(line, line.size, 6, IntArray(line.size))
        assertTrue(line.all { it == 0xFF4080C0.toInt() })
    }

    @Test
    fun aBlurSpreadsAnEdgeAndKeepsItsTotal() {
        // A black-to-white edge in the middle of a line, only the first
        // length pixels of a longer array used.
        val length = 40
        val line = IntArray(length + 10) { if (it < length / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val tail = line.copyOfRange(length, line.size)
        WallpaperEffects.blurLine(line, length, 3, IntArray(length))
        val blues = (0 until length).map { line[it] and 0xFF }
        // It rises smoothly from black to white across the edge.
        assertEquals(0, blues.first())
        assertEquals(255, blues.last())
        assertTrue(blues.zipWithNext().all { (a, b) -> a <= b })
        val middle = blues[length / 2 - 1]
        assertTrue(middle in 1..254)
        // Equal grey levels in, the same mean out, near enough for rounding.
        assertEquals(255f / 2f, blues.average().toFloat(), 2f)
        // Alpha stays opaque, and pixels past length are left alone.
        assertTrue((0 until length).all { line[it] ushr 24 == 0xFF })
        assertArrayEquals(tail, line.copyOfRange(length, line.size))
    }

    @Test
    fun aRadiusLongerThanTheLineStillWorks() {
        val line = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        WallpaperEffects.blurLine(line, line.size, 10, IntArray(2))
        assertTrue(line.all { (it and 0xFF) in 1..254 })
    }

    @Test
    fun pixelsAreDoneByRowThenColumnAndThePaddingIsLeftAlone() {
        val width = 5
        val height = 4
        val stride = 7
        val padding = 0x12345678
        val pixels = IntArray(stride * height) { i ->
            val x = i % stride
            val y = i / stride
            if (x >= width) padding else (0xFF shl 24) or ((x * 50) shl 16) or ((y * 60) shl 8) or (x * y * 10)
        }
        // The same work a line at a time, by hand.
        val expected = pixels.copyOf()
        val scratch = IntArray(height.coerceAtLeast(width))
        for (y in 0 until height) {
            val row = IntArray(width) { expected[y * stride + it] }
            WallpaperEffects.dimLine(row, width, 0.3f)
            WallpaperEffects.blurLine(row, width, 1, scratch)
            row.copyInto(expected, y * stride)
        }
        for (x in 0 until width) {
            val column = IntArray(height) { expected[it * stride + x] }
            WallpaperEffects.blurLine(column, height, 1, scratch)
            for (y in 0 until height) expected[y * stride + x] = column[y]
        }
        WallpaperEffects.applyToPixels(IntBuffer.wrap(pixels), width, height, stride, 0.3f, 1)
        assertArrayEquals(expected, pixels)
        assertTrue((0 until height).all { y -> (width until stride).all { pixels[y * stride + it] == padding } })
    }

    @Test
    fun redAndBlueSwappedGiveTheSameResultSwapped() {
        // A bitmap's raw pixels hold blue where getPixels' hold red: the
        // effects mustn't care which is which.
        fun swap(c: Int) = (c and 0xFF00FF00.toInt()) or (c shr 16 and 0xFF) or (c and 0xFF shl 16)
        val argb = IntArray(12) { (0xFF shl 24) or ((it * 20) shl 16) or (it * 7 shl 8) or (255 - it * 20) }
        val abgr = IntArray(argb.size) { swap(argb[it]) }
        WallpaperEffects.applyToPixels(IntBuffer.wrap(argb), 4, 3, 4, 0.25f, 2)
        WallpaperEffects.applyToPixels(IntBuffer.wrap(abgr), 4, 3, 4, 0.25f, 2)
        assertArrayEquals(argb.map(::swap).toIntArray(), abgr)
    }

    @Test
    fun noEffectLeavesThePixelsAsTheyWere() {
        val pixels = IntArray(6) { 0x80402010.toInt() + it }
        val before = pixels.copyOf()
        WallpaperEffects.applyToPixels(IntBuffer.wrap(pixels), 3, 2, 3, 0f, 0)
        assertArrayEquals(before, pixels)
    }

    @Test
    fun theApi28PreviewStepGrowsWithTheBlurAndIsCapped() {
        assertEquals(1, WallpaperEffects.previewStep(2f))
        assertEquals(4, WallpaperEffects.previewStep(16f))
        assertEquals(WallpaperEffects.MAX_PREVIEW_STEP, WallpaperEffects.previewStep(500f))
    }
}
