package com.supernova.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.text.TextUtils
import android.text.format.DateUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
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
            style(view, prefs, if (view === date) GlanceHeader.DATE_SP else GlanceHeader.DETAIL_SP)
        }
    }

    private fun style(view: TextView, prefs: LauncherPrefs, sp: Float) {
        LabelStyler.apply(view, prefs, onWallpaper = true, inGrid = false)
        LabelStyler.capLines(view, 1)
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        TextViewCompat.setCompoundDrawableTintList(view, ColorStateList.valueOf(view.currentTextColor))
    }

    // The height the date line and a details line take in the label style
    // of [prefs], measured with today's date in the phone's language, so a
    // tall font, or a script that falls back to a taller one, is counted
    // (GlanceHeader.heightPx). Measured on spare views: the shown ones keep
    // their text.
    fun linesHeight(prefs: LauncherPrefs): Int {
        val sample = DateUtils.formatDateTime(context, System.currentTimeMillis(), GlanceHeader.DATE_FLAGS)
        val unbounded = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        return listOf(
            line(GlanceHeader.DATE_SP) to GlanceHeader.DATE_SP,
            detail(R.drawable.ic_search_event) to GlanceHeader.DETAIL_SP
        ).sumOf { (probe, sp) ->
            style(probe, prefs, sp)
            probe.text = sample
            probe.measure(unbounded, unbounded)
            probe.measuredHeight
        }
    }

    // Edit mode fades the header out: faded, its items take no taps (a tap
    // there would open the calendar or the clock unseen) and are out of a
    // screen reader's reach. The band's own accessibility is the home
    // screen's (hidden under the search window), so its lines are set here.
    var inert = false
        set(value) {
            if (field == value) return
            field = value
            val mode = if (value) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
            date.importantForAccessibility = mode
            details.importantForAccessibility = mode
        }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = if (inert) false else super.dispatchTouchEvent(ev)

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
