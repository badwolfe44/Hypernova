package com.supernova.launcher.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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
    fun theApi28PreviewStepGrowsWithTheBlurAndIsCapped() {
        assertEquals(1, WallpaperEffects.previewStep(2f))
        assertEquals(4, WallpaperEffects.previewStep(16f))
        assertEquals(WallpaperEffects.MAX_PREVIEW_STEP, WallpaperEffects.previewStep(500f))
    }
}
