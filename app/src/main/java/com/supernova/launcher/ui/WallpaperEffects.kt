package com.supernova.launcher.ui

import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The Dim and Blur sliders on the wallpaper crop screen: how far each
// slider goes, and the pixel work that bakes them into the bitmap set as
// the wallpaper. The arithmetic works on plain ints, alpha in the top byte,
// so it can be tested; the Bitmap side is applyWallpaperEffects below.
//
// Blur is a Gaussian in the frame's pixels: the saved bitmap is scaled to
// the frame's height, so a sigma that looks right on screen is the same
// sigma in the saved image. It is approximated by three box blurs, which
// run in the same time at any radius and on any API level.
object WallpaperEffects {

    // The Dim slider stops short of black: a wallpaper dimmed all the way
    // would be no wallpaper.
    const val MAX_DIM_PERCENT = 90

    const val MAX_BLUR_PERCENT = 100

    // The strongest blur's sigma, in dp of the frame.
    const val MAX_BLUR_DP = 20f

    // Box passes that together spread like a Gaussian.
    const val BLUR_PASSES = 3

    // Largest step the API 28 to 30 preview draws its blurred copy at.
    const val MAX_PREVIEW_STEP = 8

    // Skia turns a RenderEffect blur radius into sigma as 0.57735 r + 0.5.
    private const val SKIA_RADIUS_TO_SIGMA = 0.57735f
    private const val SKIA_SIGMA_OFFSET = 0.5f

    // How much of each colour the Dim slider at this percent takes away.
    fun dimFraction(percent: Int): Float = percent.coerceIn(0, MAX_DIM_PERCENT) / 100f

    // The Blur slider at this percent as a sigma in pixels.
    fun blurSigma(percent: Int, density: Float): Float =
        percent.coerceIn(0, MAX_BLUR_PERCENT) / 100f * MAX_BLUR_DP * density

    // The RenderEffect blur radius that gives this sigma, for the API 31+
    // preview; 0 when there is nothing to blur.
    fun renderEffectRadius(sigma: Float): Float =
        if (sigma <= SKIA_SIGMA_OFFSET) 0f else (sigma - SKIA_SIGMA_OFFSET) / SKIA_RADIUS_TO_SIGMA

    // The box radius whose three passes spread like a Gaussian of this
    // sigma: a box of radius r has variance r(r + 1) / 3, so three of them
    // r(r + 1), solved here for r.
    fun boxRadius(sigma: Float): Int =
        if (sigma <= 0f) 0 else ((sqrt(1f + 4f * sigma * sigma) - 1f) / 2f).roundToInt()

    // How many frame pixels to each pixel of the API 28 to 30 preview's
    // blurred copy: the stronger the blur, the coarser the copy can be
    // without showing it, and the quicker it is made.
    fun previewStep(sigma: Float): Int = (sigma / 4f).toInt().coerceIn(1, MAX_PREVIEW_STEP)

    // One colour taken fraction of the way to black, its alpha kept.
    fun dim(color: Int, fraction: Float): Int {
        if (fraction <= 0f) return color
        val keep = 1f - fraction.coerceIn(0f, 1f)
        val red = ((color shr 16 and 0xFF) * keep).roundToInt()
        val green = ((color shr 8 and 0xFF) * keep).roundToInt()
        val blue = ((color and 0xFF) * keep).roundToInt()
        return (color and ALPHA_MASK) or (red shl 16) or (green shl 8) or blue
    }

    fun dimLine(line: IntArray, length: Int, fraction: Float) {
        if (fraction <= 0f) return
        for (i in 0 until length) line[i] = dim(line[i], fraction)
    }

    // Blurs the first length pixels of line in place, the ends held as if
    // they ran on. scratch must be at least length long.
    fun blurLine(line: IntArray, length: Int, radius: Int, scratch: IntArray) {
        if (radius <= 0 || length <= 1) return
        var from = line
        var to = scratch
        repeat(BLUR_PASSES) {
            boxPass(from, to, length, radius)
            val swap = from
            from = to
            to = swap
        }
        if (from !== line) from.copyInto(line, 0, 0, length)
    }

    // Dims and blurs width by height pixels held stride ints to a row, a
    // row then a column at a time so only a line's pixels are copied out.
    fun applyToPixels(pixels: IntBuffer, width: Int, height: Int, stride: Int, dimFraction: Float, blurRadius: Int) {
        if (dimFraction <= 0f && blurRadius <= 0) return
        val line = IntArray(maxOf(width, height))
        val scratch = IntArray(line.size)
        for (y in 0 until height) {
            pixels.position(y * stride)
            pixels.get(line, 0, width)
            dimLine(line, width, dimFraction)
            blurLine(line, width, blurRadius, scratch)
            pixels.position(y * stride)
            pixels.put(line, 0, width)
        }
        if (blurRadius <= 0) return
        for (x in 0 until width) {
            for (y in 0 until height) line[y] = pixels.get(y * stride + x)
            blurLine(line, height, blurRadius, scratch)
            for (y in 0 until height) pixels.put(y * stride + x, line[y])
        }
    }

    // One box blur of radius r over n pixels, each channel the rounded mean
    // of the 2r + 1 pixels around it.
    private fun boxPass(src: IntArray, dst: IntArray, n: Int, r: Int) {
        val window = 2 * r + 1
        val half = window / 2
        var alpha = 0
        var red = 0
        var green = 0
        var blue = 0
        for (k in -r..r) {
            val c = src[k.coerceIn(0, n - 1)]
            alpha += c ushr 24
            red += c shr 16 and 0xFF
            green += c shr 8 and 0xFF
            blue += c and 0xFF
        }
        for (i in 0 until n) {
            dst[i] = ((alpha + half) / window shl 24) or
                ((red + half) / window shl 16) or
                ((green + half) / window shl 8) or
                ((blue + half) / window)
            val leaving = src[(i - r).coerceAtLeast(0)]
            val entering = src[(i + r + 1).coerceAtMost(n - 1)]
            alpha += (entering ushr 24) - (leaving ushr 24)
            red += (entering shr 16 and 0xFF) - (leaving shr 16 and 0xFF)
            green += (entering shr 8 and 0xFF) - (leaving shr 8 and 0xFF)
            blue += (entering and 0xFF) - (leaving and 0xFF)
        }
    }

    private const val ALPHA_MASK = -0x1000000
}

// Dims and blurs a mutable ARGB_8888 bitmap in place. Off the main thread:
// a screen-sized bitmap takes a moment.
//
// The work is on the bitmap's raw pixels, copied out to native memory and
// back, not through getPixels and setPixels: those convert to sRGB and
// back, which clips a wide-gamut (Display P3) photo's colours. The raw
// ints are premultiplied and, read in native order, laid out A, B, G, R
// from the top byte (Bitmap.Config.ARGB_8888); dim and blur treat red and
// blue alike and keep alpha in the top byte, so the order doesn't matter.
fun Bitmap.applyWallpaperEffects(dimFraction: Float, blurRadius: Int) {
    if (dimFraction <= 0f && blurRadius <= 0) return
    require(config == Bitmap.Config.ARGB_8888) { "wallpaper effects need ARGB_8888, not $config" }
    val bytes = ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder())
    copyPixelsToBuffer(bytes)
    bytes.rewind()
    WallpaperEffects.applyToPixels(bytes.asIntBuffer(), width, height, rowBytes / Int.SIZE_BYTES, dimFraction, blurRadius)
    bytes.rewind()
    copyPixelsFromBuffer(bytes)
}
