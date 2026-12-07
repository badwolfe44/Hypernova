package com.hypernova.launcher.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.TextView
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.abs

// Host returning our own host-view subclass so every created widget gets the
// corner clip and the long-press interception.
class HypernovaWidgetHost(context: Context, hostId: Int) : AppWidgetHost(context, hostId) {

    companion object {
        // The launcher's one host id. Shared with SettingsActivity's reset flow
        // and PinRequestActivity, which free or allocate widget ids through a
        // host addressed by this same id.
        const val HOST_ID = 0xBEE
    }
    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView = HypernovaWidgetHostView(context)
}

// Jobs the stock AppWidgetHostView can't do:
//
// 1. Corner clip that survives updates. On API 31+ the framework re-runs its
//    own rounded-corner enforcement on every RemoteViews apply, replacing any
//    outline set once at creation - so the radius is re-asserted after every
//    update instead.
// 2. Long-press through interactive widgets. List/button children consume the
//    touch stream, so a listener on the host never fires; a timeout watcher on
//    the intercept pass performs the long-click and then steals the stream
//    (the children receive a cancel), mirroring Launcher3's helper.
// 3. Reporting when the hosted content is driving the gesture, so the home
//    swipe gestures can stay off a widget the user is scrolling.
// 5. Widget stacks (#130): a vertical swipe the content doesn't take moves
//    to the stack's next or previous widget, and dots at the edge show where
//    in the stack this one is.
class HypernovaWidgetHostView(context: Context) : AppWidgetHostView(context) {

    init {
        // The framework insets widget content with a default padding, which
        // parks the drawn card well inside the host - the corner clip at the
        // host bounds then never reaches visible pixels. The launcher supplies
        // its own spacing (the widgetPadding pref), so the host stays
        // edge-to-edge.
        setPadding(0, 0, 0, 0)
        // 4. Scrolling text. A widget's marquee runs only while its TextView
        //    holds focus (RemoteViews can't select it), and the launcher's
        //    window has one focus: a page change, the drawer search or a
        //    re-attach took it away and the text stopped at "..." (#325).
        //    Selected also runs a marquee, and every widget's can at once,
        //    so each marquee TextView that took focus (see requestChildFocus)
        //    is selected whenever content lands (applies may finish later,
        //    on the inflation executor), and selected again after a
        //    re-attach, which stops a running one. Marquee text that never
        //    asked for focus stays at "...", as in any other host (#370).
        setOnHierarchyChangeListener(object : OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) {
                post {
                    WidgetMarquees.select(this@HypernovaWidgetHostView, marqueeHolders, restart = false)
                }
            }

            override fun onChildViewRemoved(parent: View?, child: View?) = Unit
        })
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                post { WidgetMarquees.select(v, marqueeHolders, restart = true) }
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }

    // Marquee TextViews that took focus in this widget: the ones a widget
    // marks with <requestFocus/>, which hold focus (and scroll) in a stock
    // host. A request made during inflation reaches here when the focused
    // view is added, before onChildViewAdded; list rows bubble up the same
    // way. Weak, so replaced content drops out.
    private val marqueeHolders: MutableSet<TextView> = Collections.newSetFromMap(WeakHashMap())

    override fun requestChildFocus(child: View?, focused: View?) {
        if (focused is TextView && focused.ellipsize == TextUtils.TruncateAt.MARQUEE) {
            marqueeHolders.add(focused)
        }
        super.requestChildFocus(child, focused)
    }

    var cornerRadiusPx: Float = 0f
        set(value) {
            if (field == value) return
            field = value
            applyCornerClip()
        }

    // A "Fullscreen" card's widget is the whole screen, which has no
    // corners to round: the launcher pins a square outline and keeps the
    // framework's own rounding out, the way a chosen radius does.
    var squareCorners: Boolean = false
        set(value) {
            field = value
            applyCornerClip()
        }

    // How far inside its own bounds a fullscreen widget is drawn, and how
    // round, while the page it fills is pulled down: it takes the gaps a
    // card has as it comes down and gives them back as it snaps to the
    // screen again. A clip, not a layout, so every frame of the pull is
    // cheap.
    data class CardInset(val x: Float = 0f, val y: Float = 0f, val radius: Float = 0f) {
        val inUse: Boolean get() = x > 0f || y > 0f || radius > 0f
    }

    var cardInset: CardInset = CardInset()
        set(value) {
            if (field == value) return
            val was = field
            field = value
            // The inset carries its own radius while it lasts; the card's
            // own (WidgetController's, from the user's setting) is left
            // alone, so a card that stops being fullscreen keeps it.
            if (was.inUse != value.inUse) applyCornerClip() else invalidateOutline()
        }

    private val outline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val inset = cardInset
            val radius = when {
                inset.inUse -> inset.radius
                squareCorners -> 0f
                else -> cornerRadiusPx
            }
            outline.setRoundRect(
                inset.x.toInt(), inset.y.toInt(),
                (view.width - inset.x).toInt(), (view.height - inset.y).toInt(),
                radius
            )
        }
    }

    // The S+ host applies RemoteViews asynchronously and finishes each apply
    // by installing or resetting its own corner enforcement through these two
    // public setters - long after any synchronous re-assertion. While the
    // launcher owns a radius, competing writes are ignored.
    override fun setOutlineProvider(provider: ViewOutlineProvider?) {
        if (pinned && provider !== outline) return
        super.setOutlineProvider(provider)
    }

    override fun setClipToOutline(clip: Boolean) {
        if (pinned && !clip) return
        super.setClipToOutline(clip)
    }

    override fun setAppWidget(appWidgetId: Int, info: AppWidgetProviderInfo?) {
        super.setAppWidget(appWidgetId, info)
        // setAppWidget is where the framework applies its default padding.
        setPadding(0, 0, 0, 0)
        applyCornerClip()
    }

    // The launcher owns the shape: a radius it was given, or the square
    // of a full-page widget. Otherwise the framework keeps its own.
    private val pinned: Boolean get() = cornerRadiusPx > 0f || squareCorners || cardInset.inUse

    private fun applyCornerClip() {
        if (pinned) {
            super.setOutlineProvider(outline)
            super.setClipToOutline(true)
            invalidateOutline()
        } else {
            super.setOutlineProvider(ViewOutlineProvider.BACKGROUND)
            super.setClipToOutline(false)
        }
    }

    private var longPressFired = false
    private var downX = 0f
    private var downY = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    // Widget stacks (#130): how many widgets share this spot and this one's
    // place among them, from 0, set at every bind. One draws no dots and
    // takes no stack swipe.
    var stackSize: Int = 1
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var stackPosition: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    // Hears a finished stack swipe: +1 for the next widget (a swipe up),
    // -1 for the previous one (a swipe down).
    var onStackSwipe: ((Int) -> Unit)? = null

    // The press may still become a stack swipe; the swipe has started.
    private var stackSwipeArmed = false
    private var stackSwiping = false
    // The press landed on the dots' strip: there the stack takes a vertical
    // drag at the first slop, the moment a list beneath would claim it.
    private var stackEdgePress = false
    // A child (a list, a stack view) asked for this gesture: it scrolls, and
    // the stack doesn't move.
    private var childClaimed = false
    private val density = context.resources.displayMetrics.density
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val isStack: Boolean get() = stackSize > 1 && onStackSwipe != null

    // Whether a press at this x is on the dots' strip, where a stack swipes
    // even over a widget whose content scrolls.
    private fun onStackEdge(x: Float): Boolean = if (layoutDirection == LAYOUT_DIRECTION_RTL) {
        x <= STACK_EDGE_DP * density
    } else {
        x >= width - STACK_EDGE_DP * density
    }
    private val longPressCheck = Runnable {
        if (parent != null && hasWindowFocus() && !longPressFired) {
            longPressFired = performLongClick()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressFired = false
                contentOwnsTouch = hasScrollableContent()
                downX = ev.x
                downY = ev.y
                childClaimed = false
                stackSwiping = false
                // Content that scrolls keeps its vertical drags, except on
                // the dots' strip.
                stackEdgePress = isStack && onStackEdge(ev.x)
                stackSwipeArmed = isStack && (!contentOwnsTouch || stackEdgePress)
                postDelayed(longPressCheck, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                    removeCallbacks(longPressCheck)
                }
                if (startStackSwipe(ev)) return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longPressCheck)
        }
        return longPressFired
    }

    // A stack swipe starts once the finger has gone well past the slop and
    // mostly up or down: past twice the slop, so a child that scrolls that
    // way has claimed the gesture by then. Sideways it is a page turn. On
    // the dots' strip it starts at the slop itself: this intercept sees each
    // move before the content does, so it is taken before a list there can
    // start its own scroll and shut the intercept out for the gesture.
    private fun startStackSwipe(ev: MotionEvent): Boolean {
        if (!stackSwipeArmed || stackSwiping) return false
        val dx = abs(ev.x - downX)
        val dy = abs(ev.y - downY)
        val reach = if (stackEdgePress) touchSlop else touchSlop * STACK_SLOP_FACTOR
        if (childClaimed || (dx > reach && dx >= dy)) {
            stackSwipeArmed = false
            return false
        }
        if (dy <= reach || dy <= dx) return false
        stackSwipeArmed = false
        stackSwiping = true
        removeCallbacks(longPressCheck)
        // The launcher's home swipes stay off it, and the pager doesn't
        // take it for a page turn.
        contentOwnsTouch = true
        parent?.requestDisallowInterceptTouchEvent(true)
        return true
    }

    // The content follows the finger a little while a stack swipe lasts.
    private fun dragContent(offset: Float) {
        for (i in 0 until childCount) getChildAt(i).translationY = offset
    }

    private fun endStackSwipe(ev: MotionEvent, lifted: Boolean) {
        stackSwiping = false
        dragContent(0f)
        val dy = ev.y - downY
        if (lifted && abs(dy) >= STACK_SWIPE_DP * density) onStackSwipe?.invoke(if (dy < 0) 1 else -1)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            // A press no child took comes here directly, past the intercept
            // above, so the slop check has to be made here too: without it a
            // slow swipe starting on a bare part of a widget opened the
            // widget's menu part way and picked the widget up.
            MotionEvent.ACTION_MOVE -> {
                if (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop) {
                    removeCallbacks(longPressCheck)
                }
                startStackSwipe(ev)
                if (stackSwiping) dragContent((ev.y - downY) * STACK_DRAG_FOLLOW)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressCheck)
                longPressFired = false
                stackSwipeArmed = false
                if (stackSwiping) endStackSwipe(ev, lifted = ev.actionMasked == MotionEvent.ACTION_UP)
            }
        }
        // Consume the stolen stream so an intercepted gesture doesn't fall
        // through to the workspace beneath the widget.
        return true
    }

    // True while the hosted content is driving the current gesture: either it
    // could already scroll where the finger landed, or a child asked its
    // parents to stop intercepting - what AbsListView, ScrollView and the
    // stack/flipper widgets all do the moment they start moving. The launcher
    // reads this so a scroll inside a widget isn't also read as a home swipe
    // (see LauncherActivity.trackWidgetScroll).
    var contentOwnsTouch = false
        private set

    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        // Requests bubble up from any depth, so this covers grandchildren too.
        if (disallowIntercept) {
            contentOwnsTouch = true
            if (!stackSwiping) childClaimed = true
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    // The stack's dots, over the content at the end edge, the one showing
    // solid: each on a faint dark disc so they read on a light widget too.
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (stackSize < 2) return
        val radius = STACK_DOT_DP * density / 2f
        val gap = STACK_DOT_GAP_DP * density
        val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) {
            STACK_DOT_INSET_DP * density + radius
        } else {
            width - STACK_DOT_INSET_DP * density - radius
        }
        val top = height / 2f - gap * (stackSize - 1) / 2f
        for (i in 0 until stackSize) {
            val y = top + i * gap
            dotPaint.color = DOT_HALO
            canvas.drawCircle(x, y, radius + density, dotPaint)
            dotPaint.color = if (i == stackPosition) DOT_SHOWN else DOT_WAITING
            canvas.drawCircle(x, y, radius, dotPaint)
        }
    }

    // Scrollable content announces itself up front, before the finger has
    // moved far enough for anything to claim the stream.
    fun hasScrollableContent(): Boolean = scrollsVertically(this)

    // The workspace pager calls this on children when it takes over the
    // gesture for a page swipe.
    override fun cancelLongPress() {
        super.cancelLongPress()
        removeCallbacks(longPressCheck)
        longPressFired = false
    }

    private companion object {
        // A stack swipe: how far past the slop before it starts, how far it
        // goes to change widgets, and how much the content follows it.
        const val STACK_SLOP_FACTOR = 2
        const val STACK_SWIPE_DP = 32f
        const val STACK_DRAG_FOLLOW = 0.3f
        // The dots' strip at the end edge, which swipes over scrolling content.
        const val STACK_EDGE_DP = 20f
        const val STACK_DOT_DP = 5f
        const val STACK_DOT_GAP_DP = 9f
        const val STACK_DOT_INSET_DP = 6f
        const val DOT_SHOWN = 0xFFFFFFFF.toInt()
        const val DOT_WAITING = 0x80FFFFFF.toInt()
        const val DOT_HALO = 0x40000000
    }
}

private fun scrollsVertically(view: View): Boolean =
    view.canScrollVertically(1) || view.canScrollVertically(-1) ||
        view is ViewGroup && (0 until view.childCount).any { i ->
            val child = view.getChildAt(i)
            child.visibility == View.VISIBLE && scrollsVertically(child)
        }

// Keeps the marquees of a widget's focus-taking TextViews running by
// selecting them.
private object WidgetMarquees {
    fun select(view: View, holders: Set<TextView>, restart: Boolean) {
        if (view is TextView) {
            if (view in holders && view.ellipsize == TextUtils.TruncateAt.MARQUEE) {
                if (restart && view.isSelected) view.isSelected = false
                view.isSelected = true
            }
            return
        }
        if (view !is ViewGroup) return
        for (i in 0 until view.childCount) select(view.getChildAt(i), holders, restart)
    }
}
