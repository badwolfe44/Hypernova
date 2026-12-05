package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.core.graphics.createBitmap
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

// The wallpaper crop screen's image: it fills the screen, which is the
// frame, and a drag moves it while a pinch zooms it. It always covers the
// whole frame, so what shows is what the wallpaper will be, dimmed and
// blurred as the Dim and Blur sliders set (setEffects).
class WallpaperCropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var image: Bitmap? = null
    private val drawMatrix = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var scale = 1f
    private var minScale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    // The Dim and Blur sliders: dim as the share of colour taken away, blur
    // as a sigma in this view's pixels, which are the saved bitmap's.
    private var dimFraction = 0f
    private var blurSigma = 0f

    // API 28 to 30 have no RenderEffect, so the blur shows as a copy of the
    // frame blurred off the main thread, made again whenever the image moves
    // or the blur changes: one at a time, with a newer request run after.
    // The last copy is drawn where the image is now, from where it was when
    // the copy was made, so a drag or pinch follows the finger while the
    // next copy is made; its edge pixels run on over any strip a drag
    // brings in.
    private var blurred: Bitmap? = null
    private var blurredShader: BitmapShader? = null
    private val blurredPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var blurredScale = 1f
    private var blurredOffsetX = 0f
    private var blurredOffsetY = 0f
    private var blurredStep = 1
    private var blurring = false
    private var blurAgain = false

    private val zoom = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoomBy(detector.scaleFactor, detector.focusX, detector.focusY)
            return true
        }
    })

    private val pan = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            moveBy(-distanceX, -distanceY)
            return true
        }
    })

    fun setImage(bitmap: Bitmap) {
        image = bitmap
        fit()
    }

    fun setEffects(dim: Float, sigma: Float) {
        dimFraction = dim
        blurSigma = sigma
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = WallpaperEffects.renderEffectRadius(sigma)
            setRenderEffect(
                if (radius > 0f) RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP) else null,
            )
        } else {
            refreshBlurred()
        }
        invalidate()
    }

    // The part of the image inside the frame, in the image's 0..1 terms.
    fun crop(): WallpaperCrop.Box? {
        val bitmap = image ?: return null
        return if (width == 0 || height == 0) null
        else WallpaperCrop.visible(bitmap.width, bitmap.height, scale, offsetX, offsetY, width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    // Covering the frame, centred.
    private fun fit() {
        val bitmap = image ?: return
        if (width == 0 || height == 0) return
        minScale = WallpaperCrop.coverScale(bitmap.width, bitmap.height, width, height)
        scale = minScale
        offsetX = (width - bitmap.width * scale) / 2f
        offsetY = (height - bitmap.height * scale) / 2f
        refreshBlurred()
        invalidate()
    }

    private fun zoomBy(factor: Float, focusX: Float, focusY: Float) {
        val next = (scale * factor).coerceIn(minScale, minScale * MAX_ZOOM)
        val applied = next / scale
        offsetX = focusX - (focusX - offsetX) * applied
        offsetY = focusY - (focusY - offsetY) * applied
        scale = next
        holdInFrame()
    }

    private fun moveBy(dx: Float, dy: Float) {
        offsetX += dx
        offsetY += dy
        holdInFrame()
    }

    private fun holdInFrame() {
        val bitmap = image ?: return
        offsetX = WallpaperCrop.clampOffset(offsetX, bitmap.width * scale, width.toFloat())
        offsetY = WallpaperCrop.clampOffset(offsetY, bitmap.height * scale, height.toFloat())
        refreshBlurred()
        invalidate()
    }

    // The blurred copy for API 28 to 30, remade for where the image is now.
    // The image there is decoded to software memory, so it can be drawn
    // off the main thread.
    private fun refreshBlurred() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val bitmap = image
        val sigma = blurSigma
        if (bitmap == null || width == 0 || height == 0 || WallpaperEffects.boxRadius(sigma) == 0) {
            showBlurred(null)
            return
        }
        if (blurring) {
            blurAgain = true
            return
        }
        val scope = findViewTreeLifecycleOwner()?.lifecycleScope ?: return
        val step = WallpaperEffects.previewStep(sigma)
        val atScale = scale
        val atX = offsetX
        val atY = offsetY
        val matrix = Matrix().apply {
            setScale(atScale / step, atScale / step)
            postTranslate(atX / step, atY / step)
        }
        val copyWidth = ceil(width.toFloat() / step).toInt()
        val copyHeight = ceil(height.toFloat() / step).toInt()
        val radius = WallpaperEffects.boxRadius(sigma / step)
        blurring = true
        scope.launch {
            val copy = withContext(Dispatchers.Default) {
                createBitmap(copyWidth, copyHeight).also {
                    Canvas(it).drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
                    it.applyWallpaperEffects(0f, radius)
                }
            }
            blurring = false
            if (blurAgain) {
                blurAgain = false
                refreshBlurred()
            }
            if (WallpaperEffects.boxRadius(blurSigma) == 0) {
                showBlurred(null)
            } else {
                blurredScale = atScale
                blurredOffsetX = atX
                blurredOffsetY = atY
                blurredStep = step
                showBlurred(copy)
            }
            invalidate()
        }
    }

    private fun showBlurred(copy: Bitmap?) {
        blurred = copy
        blurredShader = copy?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        blurredPaint.shader = blurredShader
    }

    override fun onDraw(canvas: Canvas) {
        val bitmap = image ?: return
        val shader = blurredShader
        if (shader != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // A copy's pixel is step frame pixels where the image was; the
            // image has since moved and zoomed by these.
            val zoom = scale / blurredScale
            drawMatrix.setScale(blurredStep * zoom, blurredStep * zoom)
            drawMatrix.postTranslate(offsetX - blurredOffsetX * zoom, offsetY - blurredOffsetY * zoom)
            shader.setLocalMatrix(drawMatrix)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), blurredPaint)
        } else {
            drawMatrix.setScale(scale, scale)
            drawMatrix.postTranslate(offsetX, offsetY)
            canvas.drawBitmap(bitmap, drawMatrix, paint)
        }
        if (dimFraction > 0f) canvas.drawColor(Color.argb((dimFraction * OPAQUE).roundToInt(), 0, 0, 0))
    }

    // Drags and pinches only: a tap does nothing here, so there is no click
    // to report.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        zoom.onTouchEvent(event)
        pan.onTouchEvent(event)
        return true
    }

    private companion object {
        // How far past covering the frame a pinch may zoom in.
        const val MAX_ZOOM = 6f

        const val OPAQUE = 255
    }
}
