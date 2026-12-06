package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp

// Guest mode's screen (#133): a plain grid of the picked apps over the whole
// home screen, which stays as it is underneath and comes back when this
// goes. It takes every touch, so nothing below (the drawer pull, home
// gestures, long-press menus, edit mode) can be reached; the launcher keeps
// Back and Home from opening anything while it is up. A tap opens an app;
// Exit guest mode, or a long-press on an empty spot, asks to leave.
class GuestModeScreen(
    private val context: Context,
    private val container: ViewGroup,
    private val host: Host
) {
    interface Host {
        fun iconFor(app: LaunchableApp): Drawable?
        fun launch(app: LaunchableApp, anchor: View)
        // Exit guest mode, or a long-press on an empty spot: the screen
        // lock is asked for before guest mode ends.
        fun requestExit()
    }

    private var overlay: GuestRoot? = null
    private var grid: RecyclerView? = null
    private var exit: View? = null
    private var empty: TextView? = null
    private val adapter = Cells()

    // What the views behind had for TalkBack, given back as this goes.
    private val hiddenFromTalkBack = mutableMapOf<View, Int>()

    val isShowing: Boolean get() = overlay != null

    // The whole list changes at once (a pick, an app gone), and it is short.
    @SuppressLint("NotifyDataSetChanged")
    // loading: the app list isn't read yet (a start in guest mode), so an
    // empty list doesn't mean the picked apps are gone.
    fun show(apps: List<LaunchableApp>, loading: Boolean = false) {
        if (overlay == null) build()
        adapter.apps = apps
        adapter.notifyDataSetChanged()
        empty?.visibility = if (apps.isEmpty() && !loading) View.VISIBLE else View.GONE
    }

    fun hide() {
        val root = overlay ?: return
        overlay = null
        grid = null
        exit = null
        empty = null
        container.removeView(root)
        hiddenFromTalkBack.forEach { (view, was) -> view.importantForAccessibility = was }
        hiddenFromTalkBack.clear()
    }

    private fun build() {
        val root = GuestRoot(context).apply {
            setBackgroundColor(BACKGROUND)
            isClickable = true
            isFocusable = true
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(24), context.dp(24), context.dp(24), context.dp(16))
        }
        column.addView(
            text(R.string.guest_mode, 24f).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        column.addView(
            text(R.string.guest_mode_note, 13f).apply { alpha = NOTE_ALPHA },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(4)
                bottomMargin = context.dp(16)
            }
        )
        val list = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, MIN_COLUMNS)
            adapter = this@GuestModeScreen.adapter
            clipToPadding = false
            // As many columns as fit, however wide the screen is now.
            addOnLayoutChangeListener { view, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (right - left == oldRight - oldLeft) return@addOnLayoutChangeListener
                val columns = ((right - left) / view.dp(CELL_WIDTH_DP)).coerceAtLeast(MIN_COLUMNS)
                (layoutManager as GridLayoutManager).spanCount = columns
            }
        }
        val listArea = FrameLayout(context)
        listArea.addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val none = text(R.string.guest_mode_empty, 16f).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        listArea.addView(
            none,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        column.addView(listArea, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val button = MaterialButton(context).apply {
            setText(R.string.guest_mode_exit)
            setOnClickListener { host.requestExit() }
        }
        column.addView(
            button,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = context.dp(12)
            }
        )
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Clear of the status and navigation bars: the launcher draws edge
        // to edge.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        root.onEmptyLongPress = { x, y ->
            if (!onCellOrButton(x, y)) {
                root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                host.requestExit()
            }
        }
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            hiddenFromTalkBack[child] = child.importantForAccessibility
            child.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        container.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Above everything the home screen can raise (the drawer, the feed).
        root.elevation = context.dp(ELEVATION_DP).toFloat()
        ViewCompat.requestApplyInsets(root)
        overlay = root
        grid = list
        exit = button
        empty = none
    }

    // Whether a long-press at this point on the screen is on an app or the
    // Exit button, which aren't empty spots.
    private fun onCellOrButton(rawX: Float, rawY: Float): Boolean {
        val hit = Rect()
        val location = IntArray(2)
        fun contains(view: View): Boolean {
            view.getLocationOnScreen(location)
            hit.set(location[0], location[1], location[0] + view.width, location[1] + view.height)
            return hit.contains(rawX.toInt(), rawY.toInt())
        }
        if (exit?.let(::contains) == true) return true
        val list = grid ?: return false
        return (0 until list.childCount).any { contains(list.getChildAt(it)) }
    }

    private fun text(res: Int, sizeSp: Float) = TextView(context).apply {
        setText(res)
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }

    private inner class Cells : RecyclerView.Adapter<Cells.Holder>() {
        var apps: List<LaunchableApp> = emptyList()

        inner class Holder(val cell: LinearLayout, val icon: ImageView, val label: TextView) : RecyclerView.ViewHolder(cell)

        override fun getItemCount(): Int = apps.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val icon = ImageView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            val label = TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER_HORIZONTAL
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(context.dp(4), context.dp(12), context.dp(4), context.dp(12))
                isClickable = true
                isFocusable = true
                val ripple = TypedValue()
                if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
                    setBackgroundResource(ripple.resourceId)
                }
                addView(icon, LinearLayout.LayoutParams(context.dp(ICON_DP), context.dp(ICON_DP)))
                addView(
                    label,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = context.dp(6)
                    }
                )
            }
            cell.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            return Holder(cell, icon, label)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = apps[position]
            holder.icon.setImageDrawable(host.iconFor(app))
            holder.label.text = app.label
            holder.cell.contentDescription = app.label
            // Taps only: no long-press menu in guest mode.
            holder.cell.setOnClickListener { host.launch(app, holder.icon) }
        }
    }

    // Takes every touch, and reports a long-press wherever it lands; the
    // screen sorts out whether it was on an empty spot.
    private class GuestRoot(context: Context) : FrameLayout(context) {
        var onEmptyLongPress: ((Float, Float) -> Unit)? = null

        private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onLongPress(e: MotionEvent) {
                onEmptyLongPress?.invoke(e.rawX, e.rawY)
            }
        })

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            detector.onTouchEvent(ev)
            super.dispatchTouchEvent(ev)
            return true
        }
    }

    companion object {
        // Nearly opaque, so the home screen underneath doesn't show through.
        private const val BACKGROUND = 0xF2101418.toInt()
        private const val NOTE_ALPHA = 0.8f
        private const val MIN_COLUMNS = 3
        private const val CELL_WIDTH_DP = 96
        private const val ICON_DP = 56
        private const val ELEVATION_DP = 48
    }
}
