package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.widget.TextViewCompat
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs

// The At a glance header's views (#128, GlanceHeader): the date on its own
// line, and under it the next event, the next alarm, the battery while
// charging and the song playing, each shown only while it has something to
// say. GlanceHeaderController fills them; each is its own tap target.
class GlanceHeaderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    val date: TextView = line(GlanceHeader.DATE_SP)
    val event: TextView = detail(R.drawable.ic_search_event)
    val alarm: TextView = detail(R.drawable.ic_search_alarm)
    val battery: TextView = detail(R.drawable.ic_glance_charging)
    val song: TextView = detail(R.drawable.ic_glance_song)

    private val details = DetailsRow(context) { it === event || it === song }.apply {
        addView(event)
        addView(alarm)
        addView(battery)
        addView(song)
    }

    init {
        orientation = VERTICAL
        val density = resources.displayMetrics.density
        setPaddingRelative(dp(GAP_DP), GlanceHeader.padTopPx(density), dp(GAP_DP), GlanceHeader.padBottomPx(density))
        addView(date, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(details, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    // The label style of the home screen's icons: their colour, font and
    // shadow, at the header's own sizes.
    fun applyStyle(prefs: LauncherPrefs) {
        listOf(date, event, alarm, battery, song).forEach { view ->
            LabelStyler.apply(view, prefs, onWallpaper = true, inGrid = false)
            LabelStyler.capLines(view, 1)
            view.setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                if (view === date) GlanceHeader.DATE_SP else GlanceHeader.DETAIL_SP
            )
            TextViewCompat.setCompoundDrawableTintList(view, ColorStateList.valueOf(view.currentTextColor))
        }
    }

    // Shows [view] with [text], or hides it for null.
    fun show(view: TextView, text: CharSequence?) {
        if (text == null) {
            view.visibility = GONE
            return
        }
        if (view.text.toString() != text.toString()) view.text = text
        view.visibility = VISIBLE
    }

    private fun line(sp: Float) = TextView(context).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        background = ripple()
    }

    private fun detail(@DrawableRes icon: Int) = line(GlanceHeader.DETAIL_SP).apply {
        val size = dp(ICON_DP)
        AppCompatResources.getDrawable(context, icon)?.mutate()?.let {
            it.setBounds(0, 0, size, size)
            setCompoundDrawablesRelative(it, null, null, null)
        }
        compoundDrawablePadding = dp(ICON_GAP_DP)
        visibility = GONE
    }

    private fun ripple() = TypedValue().takeIf {
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
    }?.resourceId?.takeIf { it != 0 }?.let { AppCompatResources.getDrawable(context, it) }

    // One line of details, start to end in their order, a gap between each
    // shown one. The event and the song share what the alarm and the
    // battery leave (GlanceHeader.fitWidths), and are cut short with an
    // ellipsis only when the line is full.
    private class DetailsRow(context: Context, private val flexible: (View) -> Boolean) : ViewGroup(context) {

        private fun shown(): List<View> = (0 until childCount).map(::getChildAt).filter { it.visibility != GONE }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val views = shown()
            val unbounded = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            views.forEach { it.measure(unbounded, unbounded) }
            val gaps = dp(GAP_DP) * (views.size - 1).coerceAtLeast(0)
            val widths = GlanceHeader.fitWidths(
                views.map { it.measuredWidth },
                views.map(flexible),
                width - paddingLeft - paddingRight - gaps
            )
            var height = 0
            views.forEachIndexed { index, view ->
                view.measure(
                    MeasureSpec.makeMeasureSpec(widths[index].coerceAtLeast(0), MeasureSpec.EXACTLY),
                    unbounded
                )
                height = maxOf(height, view.measuredHeight)
            }
            setMeasuredDimension(width, height + paddingTop + paddingBottom)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
            var x = if (rtl) r - l - paddingRight else paddingLeft
            shown().forEach { view ->
                val w = view.measuredWidth
                val top = paddingTop
                if (rtl) {
                    view.layout(x - w, top, x, top + view.measuredHeight)
                    x -= w + dp(GAP_DP)
                } else {
                    view.layout(x, top, x + w, top + view.measuredHeight)
                    x += w + dp(GAP_DP)
                }
            }
        }
    }

    private companion object {
        const val GAP_DP = 12
        const val ICON_DP = 16
        const val ICON_GAP_DP = 4
    }
}
