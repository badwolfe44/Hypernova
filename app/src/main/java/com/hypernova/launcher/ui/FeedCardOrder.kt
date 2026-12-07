package com.hypernova.launcher.ui

import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.hypernova.launcher.R
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.feed.FeedOrder
import kotlin.math.abs

// The feed's cards put in the user's own order (#150): a long-press picks a
// card up and a drag moves it (FeedCardDrag).
class FeedCardOrder(
    private val adapter: FeedAdapter,
    private val viewModel: LauncherViewModel,
    // For reading the albums Latest photos' Choose albums lists.
    private val scope: kotlinx.coroutines.CoroutineScope
) {

    // A dragged card came to rest: after the card above it, or else
    // before the one below.
    fun dropped(key: String) {
        val rows = adapter.rowsShown
        val at = rows.indexOfFirst { it.key == key }
        if (at < 0) return
        val above = rows.getOrNull(at - 1)?.key
        val below = rows.getOrNull(at + 1)?.key
        when {
            above != null -> placeNextTo(key, above, after = true)
            below != null -> placeNextTo(key, below, after = false)
        }
    }

    // Move up, Move down and Move to top on each card, for TalkBack, Switch
    // Access and keyboards: the drag is a long-press, out of their reach
    // (B148). Only the moves that apply are offered (the first card has no
    // Move up, the last no Move down), so they are set again whenever a
    // row is attached or the list is laid out; the card is read again at
    // the moment of the action, as rows rebind in place.
    fun attachMoveActions(list: RecyclerView) {
        list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: android.view.View) = setMoveActions(list, view)

            override fun onChildViewDetachedFromWindow(view: android.view.View) = Unit
        })
        list.viewTreeObserver.addOnGlobalLayoutListener {
            for (i in 0 until list.childCount) setMoveActions(list, list.getChildAt(i))
        }
    }

    // The moves a row carries, whether it has Move to…, and the ids they
    // were given.
    private data class MoveActions(val steps: List<FeedOrder.Step>, val list: Boolean, val ids: List<Int>)

    private fun setMoveActions(list: RecyclerView, view: android.view.View) {
        val key = adapter.rowsShown.getOrNull(list.getChildAdapterPosition(view))?.key
        val steps = key?.let(::steps).orEmpty()
        val hasList = key != null && places(key).isNotEmpty()
        val had = view.getTag(R.id.tag_feed_move_actions) as? MoveActions
        if (had != null && had.steps == steps && had.list == hasList) return
        had?.ids?.forEach { androidx.core.view.ViewCompat.removeAccessibilityAction(view, it) }
        val stepIds = steps.map { step ->
            androidx.core.view.ViewCompat.addAccessibilityAction(view, view.resources.getString(label(step))) { v, _ ->
                val now = adapter.rowsShown.getOrNull(list.getChildAdapterPosition(v))?.key
                now != null && move(now, step, v)
            }
        }
        val listId = if (hasList) {
            androidx.core.view.ViewCompat.addAccessibilityAction(view, view.resources.getString(R.string.move_to_list)) { v, _ ->
                val now = adapter.rowsShown.getOrNull(list.getChildAdapterPosition(v))?.key
                now != null && showMoveTo(now, v)
            }
        } else {
            android.view.View.NO_ID
        }
        val ids = (stepIds + listId).filter { it != android.view.View.NO_ID }
        view.setTag(R.id.tag_feed_move_actions, MoveActions(steps, hasList, ids))
    }

    // The cards that can move, in the order shown: not the full-page card,
    // which stays last, nor a row that is no card.
    private fun movable(): List<String> = adapter.rowsShown
        .filter { (it as? FeedAdapter.Row.Custom)?.card?.fillPage != true }
        .mapNotNull { it.key }

    // The moves the card under `key` can make now, for its menu and its
    // screen reader actions.
    fun steps(key: String): List<FeedOrder.Step> = FeedOrder.steps(movable(), key)

    // One place up or down among the cards shown, or to the top of them.
    // False when the move doesn't apply.
    fun move(key: String, step: FeedOrder.Step, view: android.view.View): Boolean {
        val (target, after) = FeedOrder.stepTarget(movable(), key, step) ?: return false
        placeNextTo(key, target, after)
        view.announceForAccessibility(view.resources.getString(label(step)))
        return true
    }

    // Move to… (#109): above or below any other card, for the cards that
    // can move, from a plain list.
    fun places(key: String): List<Pair<String, Boolean>> = FeedOrder.places(movable(), key)

    // The list; a pick stores the new order and is said. False when the
    // card has nowhere to go.
    fun showMoveTo(key: String, view: android.view.View): Boolean {
        val places = places(key)
        if (places.isEmpty()) return false
        val context = view.context
        val labels = places.map { (target, after) ->
            context.getString(if (after) R.string.move_to_below_card else R.string.move_to_above_card, cardName(context, target))
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
            .setTitle(R.string.move_to_title)
            .setItems(labels.toTypedArray()) { _, which ->
                // The cards may have changed while the list was up.
                val (target, after) = places[which]
                if (target in movable() && key in movable()) {
                    placeNextTo(key, target, after)
                    view.announceForAccessibility(context.getString(R.string.a11y_moved))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
        return true
    }

    // A card as the list names it: a ready-made card by its title, a custom
    // card by its name, or else by its place among the cards.
    private fun cardName(context: android.content.Context, key: String): String {
        FeedAdapter.BUILT_IN_LABELS[key]?.let { return context.getString(it) }
        val custom = adapter.rowsShown.firstNotNullOfOrNull { row ->
            (row as? FeedAdapter.Row.Custom)?.card?.takeIf { it.id == key }
        }
        return custom?.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.move_to_card_number, movable().indexOf(key) + 1)
    }

    // Stores `key` right before or after `target` in the full order (hidden
    // built-ins and disabled cards keep their places around them).
    private fun placeNextTo(key: String, target: String, after: Boolean) {
        val order = FeedOrder.resolve(viewModel.feedOrder(), viewModel.feedCards().map { it.id })
        val moved = FeedOrder.move(order, key, target, after)
        if (moved != order) viewModel.setFeedOrder(moved)
    }

    // The held card's menu, at the point it was held. A custom card's is
    // the binder's (Edit, Resize, Fullscreen, the moves, Remove); a
    // ready-made card's has the moves that apply and Remove, which turns it
    // off, with an Undo, and Latest photos also Choose albums once it can
    // read pictures.
    fun openMenu(holder: RecyclerView.ViewHolder, key: String, at: android.graphics.PointF?) {
        if (adapter.openCardMenu(holder, at)) return
        val pref = when (key) {
            FeedOrder.MEDIA -> Pref.feedShowMedia
            FeedOrder.CALENDAR -> Pref.feedShowCalendar
            FeedOrder.CONTACTS -> Pref.feedShowContacts
            FeedOrder.PHOTOS -> Pref.feedShowPhotos
            FeedOrder.SCREENSHOTS -> Pref.feedShowScreenshots
            FeedOrder.GAMES -> Pref.feedShowGames
            FeedOrder.SHORTCUTS -> Pref.feedShowFrequentShortcuts
            else -> return
        }
        val anchor = holder.itemView
        val context = anchor.context
        val albums = key == FeedOrder.PHOTOS && com.hypernova.launcher.feed.PicturesQuery.hasAccess(context)
        val rows = buildList<Pair<Int, () -> Unit>> {
            if (albums) add(R.string.feed_photos_albums_menu to { PhotoAlbumsPick.show(context, scope, viewModel) })
            steps(key).forEach { step -> add(label(step) to { move(key, step, anchor) }) }
            if (places(key).isNotEmpty()) add(R.string.move_to_list to { showMoveTo(key, anchor) })
            add(
                R.string.card_menu_remove to {
                    viewModel.set(pref, false)
                    com.google.android.material.snackbar.Snackbar
                        .make(anchor.rootView, R.string.card_removed, com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                        .setAction(R.string.undo) { viewModel.set(pref, true) }
                        .show()
                }
            )
        }
        ChoiceMenu.showActions(anchor, viewModel.state.value.prefs, rows.map { context.getString(it.first) }, at) { which ->
            rows.getOrNull(which)?.second?.invoke()
        }
    }

    companion object {
        // What a move is called, in a menu, as an action and when it is said.
        fun label(step: FeedOrder.Step): Int = when (step) {
            FeedOrder.Step.UP -> R.string.move_up
            FeedOrder.Step.DOWN -> R.string.move_down
            FeedOrder.Step.TOP -> R.string.move_to_top
        }
    }
}

// Long-press to pick a card up: its menu opens at once, under the finger,
// and a drag from there takes the menu away and moves the card instead.
// Letting go puts the card down; the order is stored then.
class FeedCardDrag(
    private val adapter: FeedAdapter,
    private val viewModel: LauncherViewModel,
    private val order: FeedCardOrder,
    // The card is down and settled: rows held back while it was up can come.
    private val onSettled: () -> Unit
) : ItemTouchHelper.Callback() {

    // A card is in the hand (picked up and not yet settled).
    var holding = false
        private set
    private var heldKey: String? = null
    // Rows changed places under it.
    private var reordered = false
    // The finger moved it at all; a still card opens its menu.
    private var travelled = false
    private var touchSlop = 0
    // A card was picked up during the current touch.
    private var liftedThisTouch = false
    // Where that touch went down.
    private val press = android.graphics.PointF()
    // The held card is the full-page one, which stays where it is (B93).
    private var heldFullscreen = false
    // The touch went down on a Frequent shortcuts entry, whose long-press is
    // its own (menu and drag): the card stays put under it.
    private var pressOnEntry = false

    // ItemTouchHelper only takes the touch over on a move once a card is up,
    // so a finger lifted dead still left the release with whatever was
    // under it: a widget or the app tile took it as a tap and launched,
    // and the card's menu then opened over the app. Once a card is up, the
    // release is the feed's: what was under the finger gets a cancel. Added
    // after the helper's own listener, so the helper still sees it first.
    private val keepRelease = object : RecyclerView.SimpleOnItemTouchListener() {
        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                liftedThisTouch = false
                // Where the card's menu will open: the finger, in window
                // coordinates, not the card's edge.
                val location = IntArray(2).also(rv::getLocationInWindow)
                press.set(location[0] + e.x, location[1] + e.y)
                pressOnEntry = adapter.pressOnShortcutEntry(
                    rv.findChildViewUnder(e.x, e.y)?.let(rv::getChildViewHolder), e.rawX.toInt(), e.rawY.toInt()
                )
            }
            return liftedThisTouch && e.actionMasked == MotionEvent.ACTION_UP
        }
    }

    fun attach(recycler: RecyclerView) {
        touchSlop = ViewConfiguration.get(recycler.context).scaledTouchSlop
        ItemTouchHelper(this).attachToRecyclerView(recycler)
        recycler.addOnItemTouchListener(keepRelease)
    }

    // Cards move, up and down; the Add card button doesn't.
    override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
        val row = adapter.rowsShown.getOrNull(viewHolder.bindingAdapterPosition)
        // The full-page card is picked up too: the pick-up is what opens a
        // card's menu, and with no drag flags its long-press did nothing (or
        // fell through to the widget as a tap). It stays last all the same:
        // it drops over nothing and is drawn where it is (B93).
        return if (row?.key == null || (pressOnEntry && !holding)) {
            0
        } else {
            makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
        }
    }

    override fun canDropOver(
        recyclerView: RecyclerView,
        current: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        val rows = adapter.rowsShown
        val held = rows.getOrNull(current.bindingAdapterPosition)
        val over = rows.getOrNull(target.bindingAdapterPosition)
        val overFullscreen = (over as? FeedAdapter.Row.Custom)?.card?.fillPage == true
        return held?.key != null && over?.key != null && !overFullscreen && !heldIsFullscreen(current)
    }

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        adapter.moveRow(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
        reordered = true
        // The first row's gap belongs to whichever card is first now (B92).
        if (recyclerView.isComputingLayout) {
            recyclerView.post { recyclerView.invalidateItemDecorations() }
        } else {
            recyclerView.invalidateItemDecorations()
        }
        return true
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

    override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewHolder, actionState)
        if (actionState != ItemTouchHelper.ACTION_STATE_DRAG || viewHolder == null) return
        holding = true
        liftedThisTouch = true
        heldKey = adapter.rowsShown.getOrNull(viewHolder.bindingAdapterPosition)?.key
        heldFullscreen = heldIsFullscreen(viewHolder)
        reordered = false
        travelled = false
        val view = viewHolder.itemView
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        // The menu is up as soon as the card is held, with no wait for the
        // finger: move it and the menu goes, and the drag has the card.
        heldKey?.let { order.openMenu(viewHolder, it, press) }
        // The same small growth whatever the card's size: a fraction of a
        // tall card is a lot of pixels. A fullscreen card is left alone
        // altogether - it is the screen, and there is nothing around it
        // for a lift or a fade to read against.
        if (!heldIsFullscreen(viewHolder)) {
            val lift = 1f + view.dp(LIFT_DP).toFloat() / maxOf(view.width, view.height).coerceAtLeast(1)
            view.animate().scaleX(lift).scaleY(lift).alpha(HELD_ALPHA)
                .setDuration(Animations.duration(viewModel.state.value.prefs, LIFT_MS)).start()
        }
        // Neighbours slide aside rather than jump while a card is held; the
        // feed has no item animations otherwise.
        (view.parent as? RecyclerView)?.itemAnimator = DefaultItemAnimator()
    }

    private fun heldIsFullscreen(viewHolder: RecyclerView.ViewHolder): Boolean =
        (adapter.rowsShown.getOrNull(viewHolder.bindingAdapterPosition) as? FeedAdapter.Row.Custom)
            ?.card?.fillPage == true

    override fun onChildDraw(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
    ) {
        // The full-page card is held in place: it is the screen, and it
        // can't move (B93). Its menu stays up while the finger is down.
        if (heldFullscreen) {
            super.onChildDraw(c, recyclerView, viewHolder, dX, 0f, actionState, isCurrentlyActive)
            return
        }
        super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
        if (isCurrentlyActive && abs(dY) > touchSlop && !travelled) {
            travelled = true
            ChoiceMenu.dismissCurrent()
        }
    }

    // Nor does the list scroll under a held full-page card.
    override fun interpolateOutOfBoundsScroll(
        recyclerView: RecyclerView,
        viewSize: Int,
        viewSizeOutOfBounds: Int,
        totalSize: Int,
        msSinceStartScroll: Long
    ): Int = if (heldFullscreen) {
        0
    } else {
        super.interpolateOutOfBoundsScroll(recyclerView, viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll)
    }

    // A card put down unmoved settles at once, so its menu isn't late.
    override fun getAnimationDuration(
        recyclerView: RecyclerView,
        animationType: Int,
        animateDx: Float,
        animateDy: Float
    ): Long = if (travelled) super.getAnimationDuration(recyclerView, animationType, animateDx, animateDy) else 0L

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)
        val view = viewHolder.itemView
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
        view.alpha = 1f
        val key = heldKey
        holding = false
        heldKey = null
        heldFullscreen = false
        recyclerView.itemAnimator = null
        // The menu opened when the card was picked up; a card that then
        // travelled has had it dismissed, and its new place is stored.
        if (key != null && reordered) order.dropped(key)
        onSettled()
    }

    private companion object {
        // A picked-up card grows by this much across its longest side and
        // fades to this, over this long.
        const val LIFT_DP = 6
        const val HELD_ALPHA = 0.8f
        const val LIFT_MS = 120L
    }
}
