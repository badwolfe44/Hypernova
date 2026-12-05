package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import com.supernova.launcher.R
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import kotlin.math.roundToInt

// One page of the page overview (#79), drawn from the layout model: its
// icons where they sit, and each widget as an outline with its name. No
// live page view is needed, so every page has one, near the page in view or
// not. Icons still to be rendered are rendered on the icon thread (the
// host's icon lookup queues them) and drawn once they are in; what is left
// on the main thread is a handful of drawable draws.
class PageThumbnailView(context: Context) : View(context) {

    private var items: List<LauncherItem> = emptyList()
    private var page = 0
    private var cols = 0
    private var rows = 0
    private var iconOf: (LauncherItem, () -> Unit) -> Drawable? = { _, _ -> null }
    private val icons = HashMap<String, Drawable>()
    private val inset = context.dp(INSET_DP).toFloat()
    private val corner = context.dp(WIDGET_CORNER_DP).toFloat()
    private val widgetName = context.getString(R.string.widget)
    private val rect = RectF()
    private val widgetFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WIDGET_FILL }
    private val widgetOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat().coerceAtLeast(1f)
        color = WIDGET_OUTLINE
    }
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = LABEL_COLOR
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, LABEL_SP, context.resources.displayMetrics
        )
    }

    init {
        // The tile it sits in speaks for the page.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    // The page's items (fitted to the grid in use), and how to get an item's
    // icon as the home screen shows it: null with a render queued, `onLate`
    // then running on the main thread once it is in.
    fun bind(
        items: List<LauncherItem>,
        page: Int,
        cols: Int,
        rows: Int,
        iconOf: (item: LauncherItem, onLate: () -> Unit) -> Drawable?
    ) {
        this.items = items
        this.page = page
        this.cols = cols
        this.rows = rows
        this.iconOf = iconOf
        icons.clear()
        resolveIcons(::onLateIcon)
        invalidate()
    }

    private fun resolveIcons(onLate: () -> Unit) {
        for (item in items) {
            if (item.itemType == ItemType.WIDGET || item.page != page || icons.containsKey(item.id)) continue
            iconOf(item, onLate)?.let { icons[item.id] = it }
        }
    }

    // A queued icon is in: the ones still missing are looked up again, with
    // no callback of their own (their first lookup's is still coming), so a
    // page of late icons doesn't queue each one again on every arrival.
    private fun onLateIcon() {
        if (!isAttachedToWindow) return
        resolveIcons(onLate = {})
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val placed = PageThumbLayout.placed(
            items, page, cols, rows, width.toFloat(), height.toFloat(), inset
        )
        for (each in placed) {
            if (each.item.itemType == ItemType.WIDGET) drawWidget(canvas, each) else drawIcon(canvas, each)
        }
    }

    private fun drawWidget(canvas: Canvas, placed: PageThumbLayout.Placed) {
        val pad = widgetOutline.strokeWidth
        val box = placed.box
        rect.set(box.left + pad, box.top + pad, box.right - pad, box.bottom - pad)
        if (rect.width() <= 0f || rect.height() <= 0f) return
        canvas.drawRoundRect(rect, corner, corner, widgetFill)
        canvas.drawRoundRect(rect, corner, corner, widgetOutline)
        val room = rect.width() - 2 * corner
        if (room <= 0f || rect.height() < labelPaint.textSize) return
        val name = TextUtils.ellipsize(
            placed.item.label.ifBlank { widgetName }, labelPaint, room, TextUtils.TruncateAt.END
        )
        if (name.isEmpty()) return
        val baseline = rect.centerY() - (labelPaint.ascent() + labelPaint.descent()) / 2f
        canvas.drawText(name, 0, name.length, rect.centerX(), baseline, labelPaint)
    }

    // The icon drawable may be the one the page itself shows: its own bounds
    // are put back after, so the home screen's icon isn't moved.
    private fun drawIcon(canvas: Canvas, placed: PageThumbLayout.Placed) {
        val icon = icons[placed.item.id] ?: return
        val box = PageThumbLayout.iconBox(placed.box, ICON_FRACTION)
        if (box.width < 1f) return
        val before = icon.copyBounds()
        icon.setBounds(
            box.left.roundToInt(), box.top.roundToInt(), box.right.roundToInt(), box.bottom.roundToInt()
        )
        icon.draw(canvas)
        icon.bounds = before
    }

    private companion object {
        const val INSET_DP = 6
        const val WIDGET_CORNER_DP = 4
        // An icon's share of its cell's shorter side, about as on the page.
        const val ICON_FRACTION = 0.7f
        const val LABEL_SP = 9f
        const val WIDGET_FILL = 0x22FFFFFF
        const val WIDGET_OUTLINE = -0x66000001 // #99FFFFFF
        const val LABEL_COLOR = -0x1 // white
    }
}
