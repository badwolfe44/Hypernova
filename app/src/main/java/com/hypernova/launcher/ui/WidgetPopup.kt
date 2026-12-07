package com.hypernova.launcher.ui

import android.app.Activity
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.hypernova.launcher.R

// Widget pop-ups from icons (#129): an app's widget in a floating card over
// the icon that was swiped, never placed on a page. Under the widget, its
// name and two buttons: Change widget, and Remove, which clears the app's
// choice. A focusable window, so Back closes it, and so does a tap outside.
class WidgetPopup(private val activity: Activity) {

    private var window: PopupWindow? = null

    val isShowing: Boolean get() = window?.isShowing == true

    // anchor: the swiped icon's bounds on screen, taken as the swipe ran (an
    // app in a folder: its folder is closing). widget: the host view, sized
    // widthPx by heightPx.
    @Suppress("LongParameterList")
    fun show(
        anchor: Rect,
        widget: View,
        widthPx: Int,
        heightPx: Int,
        title: CharSequence,
        surfaceColor: Int,
        textColor: Int,
        accentColor: Int,
        animate: Boolean,
        onChange: () -> Unit,
        onRemove: () -> Unit,
        onDismiss: () -> Unit
    ) {
        dismiss()
        val decor = activity.window?.decorView ?: return
        if (!decor.isAttachedToWindow) return
        (widget.parent as? ViewGroup)?.removeView(widget)

        val bars = ViewCompat.getRootWindowInsets(decor)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val edge = activity.dp(EDGE_DP)
        val pad = activity.dp(CARD_PAD_DP)
        // The widget never wider than the screen leaves room for.
        val widgetWidth = widthPx.coerceAtMost(decor.width - (edge + pad) * 2).coerceAtLeast(1)
        val widgetHeight = heightPx.coerceAtMost(
            decor.height - (bars?.top ?: 0) - (bars?.bottom ?: 0) - edge * 2 - pad * 2 - activity.dp(FOOTER_DP)
        ).coerceAtLeast(1)

        lateinit var shown: PopupWindow
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, 0)
            background = GradientDrawable().apply {
                cornerRadius = activity.dp(CORNER_DP).toFloat()
                setColor(surfaceColor)
            }
            elevation = activity.dp(ELEVATION_DP).toFloat()
            // Taps on the card's own padding are the card's, not outside.
            isClickable = true
            addView(widget, LinearLayout.LayoutParams(widgetWidth, widgetHeight))
            addView(footer(title, textColor, accentColor, { shown.dismiss(); onChange() }, { shown.dismiss(); onRemove() }))
        }
        // Room for the card's shadow inside the window.
        val shadowRoom = FrameLayout(activity).apply {
            clipToPadding = false
            clipChildren = false
            val room = activity.dp(SHADOW_DP)
            setPadding(room, room, room, room)
            addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        shown = PopupWindow(
            shadowRoom,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(0.toDrawable())
            isOutsideTouchable = true
            isClippingEnabled = false
            animationStyle = if (animate) R.style.FolderPopupAnimation else 0
            setOnDismissListener {
                // The host view goes back to the widget controller's cache.
                (widget.parent as? ViewGroup)?.removeView(widget)
                if (window === this) window = null
                onDismiss()
            }
        }
        shadowRoom.measure(
            View.MeasureSpec.makeMeasureSpec(decor.width, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(decor.height, View.MeasureSpec.AT_MOST)
        )
        val room = activity.dp(SHADOW_DP)
        val cardWidth = shadowRoom.measuredWidth - room * 2
        val cardHeight = shadowRoom.measuredHeight - room * 2
        val origin = IntArray(2).also(decor::getLocationOnScreen)
        val spot = WidgetPopupPlacement.place(
            anchorLeft = anchor.left - origin[0],
            anchorTop = anchor.top - origin[1],
            anchorRight = anchor.right - origin[0],
            anchorBottom = anchor.bottom - origin[1],
            cardWidth = cardWidth,
            cardHeight = cardHeight,
            screenWidth = decor.width,
            topLimit = (bars?.top ?: 0) + edge,
            bottomLimit = decor.height - (bars?.bottom ?: 0) - edge,
            edge = edge,
            gap = activity.dp(GAP_DP)
        )
        window = shown
        runCatching {
            shown.showAtLocation(decor, Gravity.NO_GRAVITY, spot.first - room, spot.second - room)
        }.onFailure { window = null }
    }

    // The widget's name, then Change widget and Remove as text buttons.
    private fun footer(
        title: CharSequence,
        textColor: Int,
        accentColor: Int,
        onChange: () -> Unit,
        onRemove: () -> Unit
    ): View = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = activity.dp(FOOTER_DP)
        addView(
            TextView(activity).apply {
                text = title
                setTextColor(textColor)
                textSize = TITLE_SP
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPaddingRelative(activity.dp(BUTTON_PAD_DP), 0, activity.dp(BUTTON_PAD_DP), 0)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        addView(button(R.string.widget_popup_change, accentColor, onChange))
        addView(button(R.string.widget_popup_remove, accentColor, onRemove))
    }

    private fun button(text: Int, color: Int, onClick: () -> Unit): View = TextView(activity).apply {
        setText(text)
        setTextColor(color)
        textSize = TITLE_SP
        gravity = Gravity.CENTER
        minimumHeight = activity.dp(FOOTER_DP)
        val side = activity.dp(BUTTON_PAD_DP)
        setPaddingRelative(side, 0, side, 0)
        val ripple = android.util.TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        if (ripple.resourceId != 0) setBackgroundResource(ripple.resourceId)
        setOnClickListener { onClick() }
    }

    // Whether one was up.
    fun dismiss(): Boolean {
        val shown = window ?: return false
        window = null
        val open = shown.isShowing
        shown.dismiss()
        return open
    }

    private companion object {
        const val EDGE_DP = 8
        const val CARD_PAD_DP = 8
        const val CORNER_DP = 24
        const val ELEVATION_DP = 8
        const val SHADOW_DP = 16
        const val GAP_DP = 4
        const val FOOTER_DP = 48
        const val BUTTON_PAD_DP = 12
        const val TITLE_SP = 14f
    }
}

// Where the pop-up's card goes, in the window's space: above its icon where
// it fits, else below, else on the roomier side, always inside the bars and
// the screen's edges; centred on the icon across. Pure, for tests.
object WidgetPopupPlacement {

    // The card's left and top.
    @Suppress("LongParameterList")
    fun place(
        anchorLeft: Int,
        anchorTop: Int,
        anchorRight: Int,
        anchorBottom: Int,
        cardWidth: Int,
        cardHeight: Int,
        screenWidth: Int,
        topLimit: Int,
        bottomLimit: Int,
        edge: Int,
        gap: Int
    ): Pair<Int, Int> {
        val centre = (anchorLeft + anchorRight) / 2
        val left = (centre - cardWidth / 2).coerceIn(edge, maxOf(edge, screenWidth - cardWidth - edge))
        val spaceAbove = anchorTop - gap - topLimit
        val spaceBelow = bottomLimit - (anchorBottom + gap)
        val top = when {
            spaceAbove >= cardHeight -> anchorTop - gap - cardHeight
            spaceBelow >= cardHeight -> anchorBottom + gap
            spaceAbove >= spaceBelow -> anchorTop - gap - cardHeight
            else -> anchorBottom + gap
        }.coerceAtMost(bottomLimit - cardHeight).coerceAtLeast(topLimit)
        return left to top
    }
}
