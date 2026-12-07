package com.hypernova.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isEmpty
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.hypernova.launcher.R
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherPrefs
import kotlin.math.abs

// List-style home (#134): the favourite apps as a column of large names,
// standing where the home pages stand (the pager stays under it, bound and
// untouched). A tap opens an app. The strip of letters along the end edge
// opens the drawer at a letter. A long-press (a row's, or an empty spot's)
// starts the list's own edit mode: rows are dragged by their handle (or a
// long-press) to reorder, the cross takes one out, Add apps opens the
// picker and Done ends it. TalkBack reaches all of it: each letter is a
// button, a row's long-press is named Edit favourites, and in edit mode a
// row offers Move up, Move down and Remove.
//
// Tiles (HomeStyle.TILES) draws the same favourites as a Start screen:
// square tiles in the accent colour, three to a row, every fifth one wide,
// the app's icon in the middle and its name along the bottom. No letters;
// edit mode is the list's, a tile dragged any way to reorder.
class ListHomeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    interface Host {
        // An app's icon if already rendered; never renders (main thread).
        fun cachedIcon(app: LaunchableApp): Drawable?
        // A missing icon rendered off the main thread, handed back on it.
        fun renderIcon(app: LaunchableApp, onReady: (Drawable?) -> Unit)
        fun launch(app: LaunchableApp, anchor: View)
        fun openDrawerAt(letter: String)
        // The shown favourites' keys in their new order.
        fun saveOrder(keys: List<String>)
        fun remove(key: String)
        fun pickFavourites()
    }

    // What a touch on the home screen is to the list (onHomeTouch).
    enum class Touch {
        // Not the list's: the home gestures read it as ever.
        PASS,
        // The list's from its press: no home gesture sees it.
        OWN,
        // The list's from now on (a scroll): the home gestures that have
        // seen its start are to be cancelled.
        TAKE_OVER
    }

    var host: Host? = null

    var isEditing = false
        private set

    private val rows = Rows()
    private val list = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context)
        adapter = rows
        clipToPadding = false
        setPadding(0, dp(PAD_V_DP), 0, dp(PAD_V_DP))
        // The list's own fade at its ends would dim the names over the
        // wallpaper; the rows scroll under nothing.
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
    }
    private val touchHelper = ItemTouchHelper(Reorder())
    private val strip = LetterStrip(context)
    private val editBar = LinearLayout(context)
    private val empty = LinearLayout(context)
    private val emptyText = TextView(context)
    private val emptyAdd = MaterialButton(context)
    private var textColor = context.getColor(R.color.onWallpaper)
    private var tiles = false
    private var tileColor = 0
    private var tileText = 0
    private var prefs: LauncherPrefs? = null
    private var boundKey: List<Any?>? = null

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        touchHelper.attachToRecyclerView(list)

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        editBar.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(SIDE_DP), dp(4), dp(SIDE_DP), dp(4))
            addView(button(R.string.list_home_add) { host?.pickFavourites() })
            addView(
                button(R.string.list_home_done) { exitEdit() },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(12) }
            )
        }
        column.addView(editBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(column, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            marginEnd = dp(STRIP_WIDTH_DP)
        })

        empty.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
            emptyText.setText(R.string.list_home_empty)
            emptyText.setTextSize(TypedValue.COMPLEX_UNIT_SP, EMPTY_SP)
            emptyText.gravity = Gravity.CENTER
            addView(emptyText)
            emptyAdd.setText(R.string.list_home_add)
            emptyAdd.setOnClickListener { host?.pickFavourites() }
            addView(
                emptyAdd,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(12) }
            )
        }
        addView(empty, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        addView(strip, LayoutParams(dp(STRIP_WIDTH_DP), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END))
    }

    private fun button(text: Int, onClick: () -> Unit) = MaterialButton(context).apply {
        setText(text)
        setOnClickListener { onClick() }
    }

    // The favourites as installed now, drawn in the labels' colour, font and
    // shadow over the wallpaper; rebound only when any of that changes.
    // The whole list changes at once and it is short.
    @SuppressLint("NotifyDataSetChanged")
    fun bind(apps: List<LaunchableApp>, prefs: LauncherPrefs, iconGeneration: Int) {
        // Not under a row being dragged: the latest waits for its drop.
        if (dragging) {
            deferredBind = { bind(apps, prefs, iconGeneration) }
            return
        }
        val tiles = ListHome.tiles(prefs)
        // Tiles always show their icons.
        val showIcons = tiles || ListHome.icons(prefs)
        val key = listOf(
            apps, showIcons, iconGeneration, prefs.labelColor, prefs.labelFont, prefs.labelConfig, prefs.labelShadow,
            tiles, prefs.accentColor, prefs.styleConfig.takeIf { tiles }
        )
        if (key == boundKey) return
        // The rows' own edit coming back from the store: they show it already.
        val sameLook = boundKey?.drop(1) == key.drop(1)
        boundKey = key
        if (sameLook && apps == rows.apps) return
        this.prefs = prefs
        textColor = LabelStyler.wallpaperText(context, prefs)
        setTiles(tiles, prefs)
        rows.apps = apps.toMutableList()
        rows.showIcons = showIcons
        rows.notifyDataSetChanged()
        strip.setColor(textColor)
        emptyText.setTextColor(textColor)
        syncChrome()
    }

    // The list's shape for the style: a column of rows, or the tiles' grid
    // of six spans, a medium tile taking two and every fifth a wide four.
    private fun setTiles(on: Boolean, prefs: LauncherPrefs) {
        tileColor = if (LauncherModes.eink(prefs)) android.graphics.Color.BLACK
        else com.hypernova.launcher.ui.theme.ThemeEngine.accentColor(context, prefs.accentColor)
        tileText = if (androidx.core.graphics.ColorUtils.calculateLuminance(tileColor) > LIGHT_TILE) {
            android.graphics.Color.BLACK
        } else {
            android.graphics.Color.WHITE
        }
        if (on == tiles && list.layoutManager != null) return
        tiles = on
        list.layoutManager = if (on) {
            GridLayoutManager(context, TILE_SPANS).apply {
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int): Int = if (wideTile(position)) WIDE_SPAN else MEDIUM_SPAN
                }
            }
        } else {
            LinearLayoutManager(context)
        }
        val side = if (on) dp(TILE_EDGE_DP) else 0
        list.setPadding(side, dp(PAD_V_DP), side, dp(PAD_V_DP))
        (list.parent as? View)?.updateEnd(if (on) 0 else dp(STRIP_WIDTH_DP))
        list.adapter = rows
    }

    private fun View.updateEnd(margin: Int) {
        val params = layoutParams as? MarginLayoutParams ?: return
        if (params.marginEnd == margin) return
        params.marginEnd = margin
        layoutParams = params
    }

    fun enterEdit() {
        if (isEditing) return
        isEditing = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        announceForAccessibility(context.getString(R.string.list_home_editing))
        refreshRows()
        syncChrome()
    }

    // Done, Back, Home, or the list going away.
    fun exitEdit() {
        if (!isEditing) return
        isEditing = false
        refreshRows()
        syncChrome()
    }

    // Home pressed on the list: edit mode ends and the list goes back to
    // its top.
    fun onHome(): Boolean {
        val wasEditing = isEditing
        exitEdit()
        list.scrollToPosition(0)
        return wasEditing
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun refreshRows() = rows.notifyDataSetChanged()

    private fun syncChrome() {
        val none = rows.apps.isEmpty()
        editBar.visibility = if (isEditing) View.VISIBLE else View.GONE
        // Edit mode's own Add apps stands in the bar.
        empty.visibility = if (none) View.VISIBLE else View.GONE
        emptyAdd.visibility = if (isEditing) View.GONE else View.VISIBLE
        strip.visibility = when {
            tiles -> View.GONE
            isEditing -> View.INVISIBLE
            else -> View.VISIBLE
        }
    }

    // The list's part in a touch on the home screen, asked for every event
    // before the home gestures read it: the strip's scrub and anything in
    // edit mode are the list's alone, and a drag the list can scroll with
    // becomes its own once it is plainly up or down. Anything else, a swipe
    // past the list's end included, stays the home screen's.
    private var streamOwned = false
    private var scrollCandidate = false
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    fun onHomeTouch(ev: MotionEvent): Touch {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                streamOwned = false
                scrollCandidate = false
                if (!isShown || !hit(this, ev.rawX, ev.rawY)) return Touch.PASS
                if (isEditing || (strip.isShown && hit(strip, ev.rawX, ev.rawY))) {
                    streamOwned = true
                    return Touch.OWN
                }
                scrollCandidate = list.canScrollVertically(1) || list.canScrollVertically(-1)
                downX = ev.rawX
                downY = ev.rawY
                return Touch.PASS
            }
            MotionEvent.ACTION_MOVE -> {
                if (streamOwned) return Touch.OWN
                if (!scrollCandidate) return Touch.PASS
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (abs(dy) <= abs(dx)) {
                    if (abs(dx) > slop) scrollCandidate = false
                    return Touch.PASS
                }
                if (abs(dy) < slop / 2f) return Touch.PASS
                scrollCandidate = false
                // Finger up scrolls on down the list, and down back up it.
                if (!list.canScrollVertically(if (dy < 0) 1 else -1)) return Touch.PASS
                streamOwned = true
                return Touch.TAKE_OVER
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val owned = streamOwned
                streamOwned = false
                scrollCandidate = false
                return if (owned) Touch.OWN else Touch.PASS
            }
        }
        return if (streamOwned) Touch.OWN else Touch.PASS
    }

    // A long-press on an empty spot of the list starts edit mode, as one on
    // a row does.
    private val emptyPress = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true
        override fun onLongPress(e: MotionEvent) {
            if (isEditing || hit(strip, e.rawX, e.rawY) || hit(editBar, e.rawX, e.rawY) ||
                (emptyAdd.isShown && hit(emptyAdd, e.rawX, e.rawY))
            ) {
                return
            }
            if ((0 until list.childCount).any { hit(list.getChildAt(it), e.rawX, e.rawY) }) return
            enterEdit()
        }
    })

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        emptyPress.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private val hitRect = Rect()
    private val hitAt = IntArray(2)

    // A press on a name (or the empty list's Add apps): a home double tap
    // there doesn't count, as on an icon.
    fun pressOnItem(rawX: Float, rawY: Float): Boolean {
        if (!isShown) return false
        if (emptyAdd.isShown && hit(emptyAdd, rawX, rawY)) return true
        return (0 until list.childCount).any { hit(list.getChildAt(it), rawX, rawY) }
    }

    private fun hit(view: View, rawX: Float, rawY: Float): Boolean {
        if (!view.isShown) return false
        view.getLocationOnScreen(hitAt)
        hitRect.set(hitAt[0], hitAt[1], hitAt[0] + view.width, hitAt[1] + view.height)
        return hitRect.contains(rawX.toInt(), rawY.toInt())
    }

    private fun moveRow(from: Int, to: Int) {
        if (from !in rows.apps.indices || to !in rows.apps.indices || from == to) return
        rows.apps = ListHome.moved(rows.apps, from, to).toMutableList()
        rows.notifyItemMoved(from, to)
        host?.saveOrder(rows.apps.map(ListHome::key))
    }

    private fun removeRow(position: Int) {
        val app = rows.apps.getOrNull(position) ?: return
        rows.apps.removeAt(position)
        rows.notifyItemRemoved(position)
        syncChrome()
        host?.remove(ListHome.key(app))
    }

    private inner class Rows : RecyclerView.Adapter<Rows.Holder>() {
        var apps: MutableList<LaunchableApp> = mutableListOf()
        var showIcons = false

        inner class Holder(
            val row: ViewGroup,
            val remove: ImageView,
            val icon: ImageView,
            val label: TextView,
            val handle: ImageView
        ) : RecyclerView.ViewHolder(row)

        override fun getItemCount(): Int = apps.size

        override fun getItemViewType(position: Int): Int = if (tiles) TILE else ROW

        @SuppressLint("ClickableViewAccessibility")
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val context = parent.context
            if (viewType == TILE) return tileHolder(context)
            val remove = ImageView(context).apply {
                setImageResource(R.drawable.ic_menu_remove)
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = context.getString(R.string.list_home_remove)
                isClickable = true
                isFocusable = true
                background = ripple(context, borderless = true)
            }
            val icon = ImageView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            val label = TextView(context).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val handle = ImageView(context).apply {
                setImageResource(R.drawable.ic_drag_handle)
                scaleType = ImageView.ScaleType.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(ROW_MIN_DP)
                setPaddingRelative(dp(SIDE_DP), 0, dp(4), 0)
                isFocusable = true
                background = ripple(context, borderless = false)
                addView(remove, LinearLayout.LayoutParams(dp(TOUCH_DP), dp(TOUCH_DP)))
                addView(icon, LinearLayout.LayoutParams(dp(ICON_DP), dp(ICON_DP)).apply { marginEnd = dp(14) })
                addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(handle, LinearLayout.LayoutParams(dp(TOUCH_DP), dp(TOUCH_DP)))
            }
            row.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val holder = Holder(row, remove, icon, label, handle)
            remove.setOnClickListener {
                holder.bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let(::removeRow)
            }
            // The handle lifts its row at once.
            handle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN && isEditing) touchHelper.startDrag(holder)
                false
            }
            return holder
        }

        // A tile: the accent square, the icon in its middle, the name along
        // its bottom and edit mode's cross in its corner.
        private fun tileHolder(context: Context): Holder {
            val remove = ImageView(context).apply {
                setImageResource(R.drawable.ic_menu_remove)
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = context.getString(R.string.list_home_remove)
                isClickable = true
                isFocusable = true
                background = ripple(context, borderless = true)
            }
            val icon = ImageView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            val label = TextView(context).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val tile = Tile(context).apply {
                isFocusable = true
                foreground = ripple(context, borderless = false)
                addView(icon, LayoutParams(dp(TILE_ICON_DP), dp(TILE_ICON_DP), Gravity.CENTER))
                addView(
                    label,
                    LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
                        .apply { setMargins(dp(TILE_TEXT_DP), 0, dp(TILE_TEXT_DP), dp(TILE_TEXT_DP)) }
                )
                addView(remove, LayoutParams(dp(TOUCH_DP), dp(TOUCH_DP), Gravity.TOP or Gravity.END))
            }
            tile.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { val gap = dp(TILE_GAP_DP); setMargins(gap, gap, gap, gap) }
            val holder = Holder(tile, remove, icon, label, ImageView(context))
            remove.setOnClickListener {
                holder.bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let(::removeRow)
            }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = apps[position]
            val prefs = prefs
            if (holder.row is Tile) {
                bindTile(holder, holder.row, app, position)
                return
            }
            holder.label.text = app.label
            if (prefs != null) LabelStyler.apply(holder.label, prefs, onWallpaper = true, inGrid = false)
            // Large, whatever the labels' size: the list is the names.
            holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, LABEL_SP)
            holder.label.maxLines = 1
            holder.label.setTextColor(textColor)
            val tint = ColorStateList.valueOf(textColor)
            holder.remove.imageTintList = tint
            holder.handle.imageTintList = tint
            holder.icon.visibility = if (showIcons) View.VISIBLE else View.GONE
            bindIcon(holder.icon, app)
            holder.remove.visibility = if (isEditing) View.VISIBLE else View.GONE
            holder.handle.visibility = if (isEditing) View.VISIBLE else View.GONE
            holder.row.contentDescription = app.label
            val row = holder.row
            if (isEditing) {
                row.setOnClickListener(null)
                row.setOnLongClickListener(null)
                row.isClickable = false
                row.isLongClickable = false
            } else {
                row.setOnClickListener { host?.launch(app, if (showIcons) holder.icon else holder.label) }
                row.setOnLongClickListener {
                    enterEdit()
                    true
                }
            }
            ViewCompat.setAccessibilityDelegate(row, RowActions(holder))
        }

        private fun bindTile(holder: Holder, tile: Tile, app: LaunchableApp, position: Int) {
            tile.wide = wideTile(position)
            tile.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(tileColor)
                cornerRadius = dp(TILE_CORNER_DP).toFloat()
            }
            val prefs = prefs
            holder.label.text = app.label
            if (prefs != null) LabelStyler.apply(holder.label, prefs, onWallpaper = true, inGrid = false)
            holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, TILE_LABEL_SP)
            holder.label.maxLines = 1
            holder.label.setTextColor(tileText)
            holder.label.setShadowLayer(0f, 0f, 0f, 0)
            holder.remove.imageTintList = ColorStateList.valueOf(tileText)
            holder.remove.visibility = if (isEditing) View.VISIBLE else View.GONE
            holder.icon.visibility = View.VISIBLE
            bindIcon(holder.icon, app)
            tile.contentDescription = app.label
            if (isEditing) {
                tile.setOnClickListener(null)
                tile.setOnLongClickListener(null)
                tile.isClickable = false
                tile.isLongClickable = false
            } else {
                tile.setOnClickListener { host?.launch(app, holder.icon) }
                tile.setOnLongClickListener {
                    enterEdit()
                    true
                }
            }
            ViewCompat.setAccessibilityDelegate(tile, RowActions(holder))
        }
    }

    // Every fifth tile, from the first, is wide: a wide and a medium make one
    // row, three mediums the next.
    private fun wideTile(position: Int): Boolean = position % TILES_PER_PATTERN == 0

    // A tile as tall as a medium tile is wide; a wide one, twice as wide,
    // the same height.
    private inner class Tile(context: Context) : FrameLayout(context) {
        var wide = false
            set(value) {
                if (field == value) return
                field = value
                requestLayout()
            }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val height = if (wide) (width - dp(TILE_GAP_DP) * 2) / 2 else width
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
    }

    // A bind never renders an icon, as the drawer's doesn't (#277): a cached
    // one shows at once, a missing one renders on the icon thread and lands
    // if the row still shows that app.
    private fun bindIcon(view: ImageView, app: LaunchableApp) {
        if (!rows.showIcons) {
            view.setTag(R.id.tag_icon_app, null)
            view.setImageDrawable(null)
            return
        }
        val host = host ?: return
        val key = ListHome.key(app)
        val cached = host.cachedIcon(app)
        // Until a missing one lands the row keeps its app's last icon (an
        // icon setting changed), or none (recycled from another app).
        if (cached == null && view.getTag(R.id.tag_icon_app) != key) view.setImageDrawable(null)
        view.setTag(R.id.tag_icon_app, key)
        if (cached != null) {
            view.setImageDrawable(cached)
            return
        }
        host.renderIcon(app) { icon ->
            if (view.getTag(R.id.tag_icon_app) == key) view.setImageDrawable(host.cachedIcon(app) ?: icon)
        }
    }

    // TalkBack's names for a row's long-press, and edit mode's moves.
    private inner class RowActions(private val holder: Rows.Holder) : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            val position = holder.bindingAdapterPosition
            if (!isEditing) {
                info.addAction(
                    AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                        AccessibilityNodeInfoCompat.ACTION_LONG_CLICK, context.getString(R.string.list_home_edit)
                    )
                )
                return
            }
            if (position > 0) info.addAction(action(R.id.a11y_move_up, R.string.move_up))
            if (position in 0 until rows.apps.lastIndex) info.addAction(action(R.id.a11y_move_down, R.string.move_down))
            info.addAction(action(R.id.a11y_remove_favourite, R.string.remove))
        }

        override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
            val position = holder.bindingAdapterPosition
            if (position == RecyclerView.NO_POSITION || !isEditing) {
                return super.performAccessibilityAction(host, action, args)
            }
            when (action) {
                R.id.a11y_move_up -> moveRow(position, position - 1)
                R.id.a11y_move_down -> moveRow(position, position + 1)
                R.id.a11y_remove_favourite -> removeRow(position)
                else -> return super.performAccessibilityAction(host, action, args)
            }
            return true
        }

        private fun action(id: Int, label: Int) =
            AccessibilityNodeInfoCompat.AccessibilityActionCompat(id, context.getString(label))
    }

    // A row is being dragged, and the bind that came meanwhile.
    private var dragging = false
    private var deferredBind: (() -> Unit)? = null

    // Up and down in edit mode, by a long-press or the handle; the new
    // order is saved as the row is let go.
    private inner class Reorder : ItemTouchHelper.Callback() {
        private var moved = false

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) dragging = true
        }

        override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int =
            when {
                !isEditing -> 0
                // Tiles stand in rows: dragged any way.
                tiles -> makeMovementFlags(
                    ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.START or ItemTouchHelper.END, 0
                )
                else -> makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
            }

        override fun isLongPressDragEnabled(): Boolean = isEditing

        override fun isItemViewSwipeEnabled(): Boolean = false

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder
        ): Boolean {
            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
            rows.apps = ListHome.moved(rows.apps, from, to).toMutableList()
            rows.notifyItemMoved(from, to)
            moved = true
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            dragging = false
            val waiting = deferredBind
            deferredBind = null
            // Moved, the new order's write brings the latest back.
            if (!moved) {
                waiting?.invoke()
                return
            }
            moved = false
            host?.saveOrder(rows.apps.map(ListHome::key))
        }
    }

    // The letters along the edge. A press and a slide picks the letter under
    // the finger, which opens the drawer on the lift; for TalkBack each
    // letter is a button of its own.
    private inner class LetterStrip(context: Context) : LinearLayout(context) {
        private var picked: TextView? = null

        init {
            orientation = VERTICAL
            setPadding(0, dp(PAD_V_DP), 0, dp(PAD_V_DP))
            ListHome.LETTERS.forEach { letter ->
                addView(
                    TextView(context).apply {
                        text = letter
                        gravity = Gravity.CENTER
                        alpha = LETTER_ALPHA
                        isClickable = true
                        contentDescription = context.getString(R.string.list_home_letter, letter)
                        setOnClickListener { host?.openDrawerAt(letter) }
                        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                            this, LETTER_MIN_SP, LETTER_MAX_SP, 1, TypedValue.COMPLEX_UNIT_SP
                        )
                    },
                    LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                )
            }
            // The edge is the strip's, not the system Back swipe's, where
            // Android allows it.
            addOnLayoutChangeListener { view, left, top, right, bottom, _, _, _, _ ->
                ViewCompat.setSystemGestureExclusionRects(view, listOf(Rect(0, 0, right - left, bottom - top)))
            }
        }

        fun setColor(color: Int) {
            for (i in 0 until childCount) (getChildAt(i) as TextView).setTextColor(color)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> pick(letterAt(event.y))
                MotionEvent.ACTION_UP -> {
                    val letter = picked?.text?.toString()
                    pick(null)
                    if (letter != null) host?.openDrawerAt(letter)
                }
                MotionEvent.ACTION_CANCEL -> pick(null)
            }
            return true
        }

        private fun letterAt(y: Float): TextView? {
            if (isEmpty()) return null
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (y < child.bottom) return child as TextView
            }
            return getChildAt(childCount - 1) as TextView
        }

        private fun pick(letter: TextView?) {
            if (letter === picked) return
            picked?.let {
                it.alpha = LETTER_ALPHA
                it.scaleX = 1f
                it.scaleY = 1f
            }
            picked = letter
            letter?.let {
                it.alpha = 1f
                it.scaleX = LETTER_PICKED_SCALE
                it.scaleY = LETTER_PICKED_SCALE
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    private fun ripple(context: Context, borderless: Boolean): Drawable? {
        val value = TypedValue()
        val attr = if (borderless) android.R.attr.selectableItemBackgroundBorderless else android.R.attr.selectableItemBackground
        return if (context.theme.resolveAttribute(attr, value, true)) androidx.appcompat.content.res.AppCompatResources.getDrawable(context, value.resourceId) else null
    }

    companion object {
        private const val LABEL_SP = 26f
        private const val ROW = 0
        private const val TILE = 1
        private const val TILE_SPANS = 6
        private const val MEDIUM_SPAN = 2
        private const val WIDE_SPAN = 4
        private const val TILES_PER_PATTERN = 5
        private const val TILE_GAP_DP = 3
        private const val TILE_EDGE_DP = 9
        private const val TILE_ICON_DP = 44
        private const val TILE_TEXT_DP = 8
        private const val TILE_CORNER_DP = 2
        private const val TILE_LABEL_SP = 13f
        // A tile colour this light takes black text.
        private const val LIGHT_TILE = 0.55
        private const val EMPTY_SP = 18f
        private const val ROW_MIN_DP = 56
        private const val ICON_DP = 32
        private const val TOUCH_DP = 48
        private const val SIDE_DP = 16
        private const val PAD_V_DP = 8
        private const val STRIP_WIDTH_DP = 28
        private const val LETTER_MIN_SP = 6
        private const val LETTER_MAX_SP = 13
        private const val LETTER_ALPHA = 0.75f
        private const val LETTER_PICKED_SCALE = 1.5f
    }
}
