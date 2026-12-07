package com.supernova.launcher.ui

import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.updateLayoutParams
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ActivityLauncherBinding
import com.supernova.launcher.databinding.ViewFeedPaneBinding
import com.supernova.launcher.feed.CalendarCardSource
import com.supernova.launcher.feed.ContactsCardSource
import com.supernova.launcher.feed.DrawerCards
import com.supernova.launcher.feed.FeedCard
import com.supernova.launcher.feed.FeedOrder
import com.supernova.launcher.feed.FeedGames
import com.supernova.launcher.feed.MediaCardSource
import com.supernova.launcher.feed.PicturesCardSource
import com.supernova.launcher.feed.PicturesQuery
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

// Owns the feed page: a ViewStub-lazy sibling overlay pane before the
// workspace's first page - on its left, or its right in a right-to-left
// layout (FeedSide) - never a page inside the pager's infinite-scroll trick,
// following the DrawerController pattern. Open paths: the OPEN_FEED action,
// the edge swipe on the feed's side (driven from
// LauncherActivity.dispatchTouchEvent through onTouch), and the page-0 pull.
// Card sources are strictly dormant while the pane is hidden.
//
// Cards: every enabled card is in the feed, the built-in ones among them,
// in the user's order, with a fullscreen card last (FeedOrder). A custom
// card with a feed schedule is in it only while that schedule holds: looked
// at as the pane opens, on the way back to the launcher, and at the next
// start or end of a schedule while the pane stays open.
//
// A long-press picks a card up and a drag moves it within its group; let go
// where it was, it opens the card's menu instead (FeedCardDrag).
class FeedController(
    private val binding: ActivityLauncherBinding,
    private val viewModel: LauncherViewModel,
    private val scope: CoroutineScope,
    private val cardBinder: CardViewBinder,
    private val host: Host,
    // Whether a swipe that started at (x, y) on the workspace may pull the
    // feed in like a pager page (first page, no wrap-around, nothing armed).
    private val canPullFromWorkspace: (x: Float, y: Float) -> Boolean = { _, _ -> false },
    // A long-press has armed an item drag (its menu is up): the gesture is
    // that drag's, wherever it started.
    private val itemDragArmed: () -> Boolean = { false }
) {

    // The page hides the status bar while a full-page card is in it, so
    // the widget has the whole screen; the activity owns the window's
    // chrome and puts it back. Set by the activity.
    var setStatusBarHidden: (Boolean) -> Unit = {}

    interface Host {
        fun onOpenSearch()

        // The footer's Feed settings: the Feed page section.
        fun openFeedSettings()

        fun requestCalendarPermission()

        fun requestContactsPermission()

        // The photo and screenshot cards read pictures.
        fun requestPicturesPermission()

        fun openPicture(uri: android.net.Uri)

        // A pictures card's header: the gallery at this album (a folder id),
        // or the gallery app itself for null.
        fun openGallery(album: Long?)

        // An app from the Games card or the Frequently used apps row.
        fun launchApp(app: com.supernova.launcher.data.LaunchableApp, anchor: View)

        fun launchShortcut(pill: SuggestedShortcuts.Pill, anchor: View)

        // A Frequent shortcuts entry held: its menu, and a drag to the home
        // screen.
        fun longPressShortcut(pill: SuggestedShortcuts.Pill, anchor: View)

        // The media card reads sessions through notification access.
        fun requestMediaAccess()

        fun openCalendarEvent(event: com.supernova.launcher.feed.CalendarCardSource.Event)

        fun openContact(contact: ContactsCardSource.Starred, anchor: View)

        // A starred contact's tile held: Call and Message (#85).
        fun longPressContact(contact: ContactsCardSource.Starred, anchor: View)

        // The empty page goes straight to either kind of card.
        fun addWidgetCard()

        fun addShortcutsCard()
    }

    enum class TouchResult { PASS, TAKE_OVER, CONSUMED }

    private val context get() = binding.root.context

    var isOpen = false
        private set

    private var ui: ViewFeedPaneBinding? = null
    private var shown = false

    // One rebuild at the next start or end of a card's feed schedule.
    private val scheduleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val scheduleBoundary = Runnable { rebuild() }

    private val adapter = FeedAdapter(
        FeedAdapter.Callbacks(
            onGrantCalendar = { host.requestCalendarPermission() },
            onGrantContacts = { host.requestContactsPermission() },
            onOpenEvent = { event -> host.openCalendarEvent(event) },
            onOpenContact = { contact, view -> host.openContact(contact, view) },
            onContactLongPress = { contact, view -> host.longPressContact(contact, view) },
            onGrantPictures = { host.requestPicturesPermission() },
            onOpenPicture = { uri -> host.openPicture(uri) },
            onOpenGallery = { album -> host.openGallery(album) },
            onLaunchGame = { app, view -> host.launchApp(app, view) },
            onLaunchShortcut = { pill, view -> host.launchShortcut(pill, view) },
            onShortcutLongPress = { pill, view -> host.longPressShortcut(pill, view) },
            // A bind only reads the cache: rebuild renders the misses on the
            // icon thread and builds the rows again once they land (#277).
            gameIcon = { app -> viewModel.appCatalog().cachedIcon(app) },
            onLaunchApp = { app, view -> host.launchApp(app, view) },
            appIcon = { app ->
                GreyIcons.of(
                    viewModel.appCatalog().cachedIcon(app),
                    viewModel.state.value.pausedApps.isPaused(app.userSerial, app.packageName)
                )
            },
            onFeedSettings = { host.openFeedSettings() },
            onAddWidget = { host.addWidgetCard() },
            onAddShortcuts = { host.addShortcutsCard() },
            onShowBuiltIn = { key -> showBuiltIn(key) }
        ),
        cardBinder
    )

    // Sources exist from construction (cheap value objects) but touch no
    // system service until onShown.
    private val mediaSource = MediaCardSource(context.applicationContext)
    private val calendarSource = CalendarCardSource(context.applicationContext, scope) {
        calendarOptions(viewModel.state.value.prefs)
    }
    private val contactsSource = ContactsCardSource(context.applicationContext, scope) {
        viewModel.state.value.prefs.feedContactsCount
    }
    private val photosSource = PicturesCardSource(context.applicationContext, scope, PicturesQuery.Kind.PHOTOS) {
        viewModel.state.value.prefs.feedPhotosAlbums
    }
    private val screenshotsSource =
        PicturesCardSource(context.applicationContext, scope, PicturesQuery.Kind.SCREENSHOTS)
    private var collectJob: Job? = null

    // Swipe state. The drag path mutates translationX only - no allocations
    // per frame (the VelocityTracker is obtained once per gesture). Three
    // gestures share it: the edge swipe, the page-0 pull (both open the
    // pane under the finger) and, while open, a swipe back towards the feed's
    // side that drags it out - together they make the feed feel like the page
    // before the first. All mirror in a right-to-left layout (FeedSide).
    private var edgeTracking = false
    // Armed by the page-0 pull rather than the edge gutter.
    private var pullTracking = false
    // Armed while open: a swipe towards the feed's side closes.
    private var closeTracking = false
    private var dragging = false
    // translationX at the drag's start (0 open, parkedX() closed).
    private var dragOrigin = 0f
    private var downX = 0f
    private var downY = 0f
    private var velocityTracker: VelocityTracker? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4

    private var appliedStyle: List<Any?>? = null

    // ---- Open / close ----------------------------------------------------

    // arriving: the user came to the feed, so "Show keyboard when opened"
    // applies; false when it opens for another task (adding a widget card
    // from Settings), where the keyboard would only be in the way (B9).
    fun open(arriving: Boolean = true) {
        if (isOpen || dragging) return
        val pane = ensureInflated().root
        isOpen = true
        beginShown()
        pane.visibility = View.VISIBLE
        pane.doOnLayout {
            if (!isOpen) return@doOnLayout
            if (Animations.enabled(viewModel.state.value.prefs)) {
                if (pane.translationX == 0f) pane.translationX = parkedX()
                val duration = Animations.duration(viewModel.state.value.prefs, OPEN_MS)
                slidePane(pane, open = true, duration, DecelerateInterpolator(), DecelerateInterpolator())
            } else {
                pane.translationX = 0f
                applyHomeFade(1f)
            }
            if (arriving) openSearchIfWanted()
        }
    }

    // The feedAutoKeyboard setting: the search window, keyboard up, as the
    // feed arrives. Both ways in (open() and a swipe settling open) ask.
    private fun openSearchIfWanted() {
        val prefs = viewModel.state.value.prefs
        if (prefs.feedAutoKeyboard && prefs.feedShowSearch) host.onOpenSearch()
    }

    // The search window opened from the feed's bar is see-through wherever the
    // drawer's surface or the bar's glass is, and the page must not show in it.
    fun setBehindSearch(behind: Boolean) {
        ui?.root?.alpha = if (behind) 0f else 1f
    }

    fun close() {
        if (!isOpen && !dragging) return
        isOpen = false
        dragging = false
        stopTracking()
        endShown()
        val pane = ui?.root ?: return
        pane.animate().cancel()
        if (Animations.enabled(viewModel.state.value.prefs)) {
            val duration = Animations.duration(viewModel.state.value.prefs, CLOSE_MS)
            // Said outright: the view's animator keeps whichever interpolator
            // it was last given, and that may be a swipe's settle.
            slidePane(pane, open = false, duration, DecelerateInterpolator(), null)
        } else {
            pane.translationX = parkedX()
            pane.visibility = View.GONE
            applyHomeFade(0f)
        }
    }

    // ---- Desktop fade -----------------------------------------------------
    //
    // The feed page shows dimmed wallpaper, never the home screen. The
    // pane's background is only a dim, so the desktop underneath goes in
    // step with how far the pane is in (0 = parked, 1 = open): it fades out
    // under the Overlay transition, and on Page it is pushed aside by the
    // pane's edge instead (FeedTransition).

    private val homeViews: List<View> by lazy {
        listOf(
            binding.workspacePager, binding.dockBar, binding.pageIndicator,
            binding.dockSwipeIndicator, binding.desktopSearchBar, binding.desktopSearchWidget,
            binding.glanceHeader, binding.listHome
        )
    }
    private var homeAnimator: android.animation.ValueAnimator? = null

    // How far in the desktop was last drawn for, so a relayout or a change
    // of transition can draw it again.
    private var homeShown = 0f

    private fun transition(): FeedTransition = viewModel.state.value.prefs.feedTransition

    // Before the first page: the left, or the right in a right-to-left
    // layout, read from the pager as the page swipes are (B119).
    private fun side(): FeedSide =
        FeedSide.of(binding.workspacePager.layoutDirection == View.LAYOUT_DIRECTION_RTL)

    // The pane's translation while closed: one width off the feed's side.
    private fun parkedX(): Float = side().parkedX(paneWidth().toFloat())

    private fun applyHomeFade(shown: Float) {
        homeAnimator?.cancel()
        drawHome(shown)
    }

    // The pane parks one width off the feed's side; the desktop moves away
    // from it.
    private fun drawHome(shown: Float) {
        homeShown = shown.coerceIn(0f, 1f)
        val transition = transition()
        val alpha = transition.homeAlpha(homeShown)
        val shift = transition.homeShiftX(homeShown, parkedX())
        for (view in homeViews) {
            view.alpha = alpha
            view.translationX = shift
        }
    }

    private fun animateHomeFade(shown: Float, duration: Long, interpolator: android.view.animation.Interpolator?) {
        homeAnimator?.cancel()
        if (duration == 0L) {
            applyHomeFade(shown)
            return
        }
        val from = 1f - binding.workspacePager.alpha
        homeAnimator = android.animation.ValueAnimator.ofFloat(from, shown).apply {
            this.duration = duration
            if (interpolator != null) this.interpolator = interpolator
            addUpdateListener { animator -> drawHome(animator.animatedValue as Float) }
            start()
        }
    }

    // The pane slides in (or back out to park) and the desktop goes with it.
    // On Page the desktop is drawn from the pane's own animator, frame by
    // frame, so the two edges never drift apart; the Overlay fade keeps its
    // own animator, with homeInterpolator, as it always had. The listener
    // is set either way: the view's animator keeps the last one it was given.
    private fun slidePane(
        pane: View,
        open: Boolean,
        duration: Long,
        interpolator: android.view.animation.Interpolator,
        homeInterpolator: android.view.animation.Interpolator?
    ) {
        val animator = pane.animate()
            .translationX(if (open) 0f else parkedX())
            .setDuration(duration)
            .setInterpolator(interpolator)
        if (transition() == FeedTransition.PAGE) {
            homeAnimator?.cancel()
            animator.setUpdateListener { drawHome(paneShown(pane)) }
        } else {
            animator.setUpdateListener(null)
            animateHomeFade(if (open) 1f else 0f, duration, homeInterpolator)
        }
        if (!open) animator.withEndAction { if (!isOpen && !dragging) pane.visibility = View.GONE }
        animator.start()
    }

    // How far in the pane is by its translation (0 parked, 1 open).
    private fun paneShown(pane: View): Float = side().shown(pane.translationX, paneWidth().toFloat())

    // ---- Edge swipe (fed by LauncherActivity.dispatchTouchEvent) ---------

    // True while a swipe that began on the workspace may still become a
    // feed pull; the pager's overscroll opener stands down for it.
    val isTracking: Boolean get() = edgeTracking || pullTracking || dragging

    fun onTouch(ev: MotionEvent): TouchResult {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                edgeTracking = false
                pullTracking = false
                closeTracking = false
                dragging = false
                val prefs = viewModel.state.value.prefs
                if (!prefs.feedEnabled) return TouchResult.PASS
                if (isOpen) {
                    closeTracking = true
                } else {
                    edgeTracking = prefs.feedEdgeSwipe &&
                        side().inEdgeGutter(ev.x, binding.root.width.toFloat(), context.dp(EDGE_GUTTER_DP).toFloat())
                    pullTracking = !edgeTracking && canPullFromWorkspace(ev.x, ev.y)
                }
                if (edgeTracking || pullTracking || closeTracking) {
                    downX = ev.x
                    downY = ev.y
                    velocityTracker = VelocityTracker.obtain().also { it.addMovement(ev) }
                }
                return TouchResult.PASS
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // A second finger is a pinch or a two-finger gesture, never
                // a page pull.
                if (!dragging) stopTracking()
                return if (dragging) TouchResult.CONSUMED else TouchResult.PASS
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    velocityTracker?.addMovement(ev)
                    dragTo(ev.x)
                    return TouchResult.CONSUMED
                }
                // A card picked up in the pane is being moved: a sideways
                // drift is that card's, not a swipe closing the pane.
                if (cardDrag.holding) {
                    stopTracking()
                    return TouchResult.PASS
                }
                if (edgeTracking || pullTracking || closeTracking) {
                    velocityTracker?.addMovement(ev)
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    val opening = edgeTracking || pullTracking
                    // Towards the far side to open, back to the feed's to close.
                    val inward = dx * side().opening
                    val towards = if (opening) inward else -inward
                    // ViewPager's rule: horizontal wins only when it clearly
                    // dominates (2:1), so a vertical swipe that drifts
                    // sideways never becomes a feed drag.
                    if (towards > touchSlop && towards > abs(dy) * DIRECTION_BIAS) {
                        // Re-check at the takeover: a long-press may have
                        // armed an item drag since the down. The edge swipe
                        // too - a long-press near the left edge took the
                        // feed at the touch slop, then the drag started
                        // anyway, and the feed never saw the lift: the pane
                        // froze part way in, and Back couldn't close it.
                        if ((pullTracking && !canPullFromWorkspace(downX, downY)) || itemDragArmed()) {
                            stopTracking()
                            return TouchResult.PASS
                        }
                        // Take over the stream: the activity cancels the
                        // underlying views and routes every further event here.
                        startDrag(ev.x)
                        return TouchResult.TAKE_OVER
                    }
                    // Decided vertical (or moving the wrong way): this swipe
                    // is no longer ours, whatever it does later.
                    if ((abs(dy) > touchSlop && abs(dy) >= towards) || -towards > touchSlop) {
                        stopTracking()
                    }
                }
                return TouchResult.PASS
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    settle(cancelled = ev.actionMasked == MotionEvent.ACTION_CANCEL)
                    return TouchResult.CONSUMED
                }
                stopTracking()
                return TouchResult.PASS
            }
        }
        return if (dragging) TouchResult.CONSUMED else TouchResult.PASS
    }

    private fun stopTracking() {
        edgeTracking = false
        pullTracking = false
        closeTracking = false
        recycleVelocityTracker()
    }

    private fun startDrag(currentX: Float) {
        dragging = true
        edgeTracking = false
        pullTracking = false
        closeTracking = false
        val pane = ensureInflated().root
        pane.animate().cancel()
        if (isOpen) {
            dragOrigin = 0f
        } else {
            dragOrigin = parkedX()
            beginShown()
            pane.visibility = View.VISIBLE
        }
        dragTo(currentX)
    }

    private fun dragTo(x: Float) {
        val pane = ui?.root ?: return
        pane.translationX = side().clamp(dragOrigin + (x - downX), paneWidth().toFloat())
        applyHomeFade(paneShown(pane))
    }

    private fun settle(cancelled: Boolean) {
        val pane = ui?.root
        dragging = false
        val tracker = velocityTracker
        var xVelocity = 0f
        if (tracker != null) {
            tracker.computeCurrentVelocity(1000)
            xVelocity = tracker.xVelocity
        }
        recycleVelocityTracker()
        if (pane == null) return
        val side = side()
        val width = paneWidth().toFloat()
        // The finger's speed towards open (away from the feed's side).
        val inward = xVelocity * side.opening
        val shouldOpen = when {
            // A cancelled stream leaves things as they were.
            cancelled -> dragOrigin == 0f
            inward > minFlingVelocity -> true
            inward < -minFlingVelocity -> false
            else -> side.shown(pane.translationX, width) > 0.5f
        }
        // The pane carries on from the finger's own speed rather than leaping
        // into a fixed slide (SwipeSettle).
        val nominal = Animations.duration(viewModel.state.value.prefs, SwipeSettle.NOMINAL_MS)
        val toOpen = abs(pane.translationX)
        val settle = if (shouldOpen) {
            SwipeSettle.of(toOpen, inward, nominal)
        } else {
            SwipeSettle.of(width - toOpen, -inward, nominal)
        }
        val duration = settle.durationMs
        if (shouldOpen) {
            // A drag that began on the open feed and let go open is no arrival.
            val arriving = !isOpen || dragOrigin != 0f
            isOpen = true
            if (Animations.enabled(viewModel.state.value.prefs)) {
                slidePane(pane, open = true, duration, settle, settle)
            } else {
                pane.translationX = 0f
                applyHomeFade(1f)
            }
            if (arriving) openSearchIfWanted()
        } else {
            isOpen = false
            endShown()
            if (Animations.enabled(viewModel.state.value.prefs)) {
                slidePane(pane, open = false, duration, settle, settle)
            } else {
                pane.translationX = side.parkedX(width)
                pane.visibility = View.GONE
                applyHomeFade(0f)
            }
        }
    }

    private fun recycleVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    // ---- Shown lifecycle -------------------------------------------------

    private fun beginShown() {
        if (shown) return
        shown = true
        applyStyle()
        configureHeader()
        syncSources(viewModel.state.value.prefs)
        collectJob = scope.launch {
            launch {
                combine(
                    mediaSource.state, calendarSource.state, contactsSource.state,
                    photosSource.state, screenshotsSource.state
                ) { _, _, _, _, _ -> Unit }.collect { rebuild() }
            }
            launch {
                // Card edits made while the pane is open (editor sheet on top),
                // and moves. The first emission is where they stood as it
                // opened, which the rebuild below shows.
                viewModel.state.map { it.model.feedCards to it.model.feedOrder }
                    .distinctUntilChanged().drop(1).collect { rebuild() }
            }
            launch {
                // A launch from the pane leaves it open behind the app: the
                // Frequently used apps row and the Suggested shortcuts strip
                // catch up. The first value is where the counts stood as it
                // opened.
                viewModel.launchGeneration.drop(1).collect {
                    val prefs = viewModel.state.value.prefs
                    // A Your week card (#131) counts the launch too.
                    if (prefs.feedShowFrequent || prefs.feedShowShortcuts ||
                        viewModel.feedCards().any { it.enabled && com.supernova.launcher.feed.YourWeek.isWeek(it) }
                    ) {
                        rebuild()
                    }
                }
            }
            launch {
                // The app rows show what the apps are now: an app hidden,
                // renamed or uninstalled, apps paused or suspended, or the icons
                // redrawn while the pane is open (from Settings on top, the
                // shade) reach the Frequently used apps row, the Games card
                // and the shortcut pills without closing it; a shortcut told
                // Don't suggest leaves the pills at once.
                viewModel.state.distinctUntilChanged { old, new ->
                    old.apps === new.apps && old.prefs.hiddenApps == new.prefs.hiddenApps &&
                        old.prefs.frequentShortcutsHidden == new.prefs.frequentShortcutsHidden &&
                        old.model.appOverrides == new.model.appOverrides &&
                        old.pausedApps == new.pausedApps &&
                        old.iconGeneration == new.iconGeneration
                }.drop(1).collect {
                    val prefs = it.prefs
                    if (prefs.feedShowFrequent || prefs.feedShowGames || prefs.feedShowShortcuts ||
                        prefs.feedShowFrequentShortcuts
                    ) {
                        rebuild()
                    }
                }
            }
        }
        // Opening is not a change of fullscreen card: the page goes
        // straight to it below rather than travelling there.
        fullscreenCard = viewModel.feedCards().firstOrNull(::fillsPage)?.id
        rebuild()
        // The page opens on the full-page card, so it has the screen from
        // the first frame; the list says so again once it is laid out.
        pageCovered = hasFullPageCard()
        applyStatusBar()
        ui?.feedRecycler?.post { fillPages?.showFillPage() }
    }

    // The activity is being destroyed with the pane open: let go of every
    // source, or their system listeners keep the old activity alive.
    fun release() = endShown()

    private fun endShown() {
        if (!shown) return
        shown = false
        scheduleHandler.removeCallbacks(scheduleBoundary)
        endResize()
        applyStatusBar()
        collectJob?.cancel()
        collectJob = null
        mediaSource.onHidden()
        calendarSource.onHidden()
        contactsSource.onHidden()
        photosSource.onHidden()
        screenshotsSource.onHidden()
    }

    // In-card permission grants land while the pane is open; re-pull both
    // permission-gated sources.
    // A card's featured widget has one view, and a card shown elsewhere
    // meanwhile (search) takes it: the open pane binds its cards again to
    // get it back.
    fun rebindCards() = rebuild()

    fun refreshSources() {
        if (!shown) return
        mediaSource.refresh()
        calendarSource.refresh()
        contactsSource.refresh()
        photosSource.refresh()
        screenshotsSource.refresh()
        // The boundary timer stops while the phone sleeps: back on the
        // launcher, scheduled cards look at the clock again, and countdowns
        // at the day.
        if (viewModel.feedCards().any {
                it.enabled && (
                    it.feedSchedule != null || com.supernova.launcher.feed.CardCountdowns.isCountdowns(it) ||
                        com.supernova.launcher.feed.YourWeek.isWeek(it)
                    )
            }
        ) {
            rebuild()
        }
    }

    // The custom cards the feed has now: those without a feed schedule, and
    // those whose schedule holds.
    private fun cardsNow(): List<FeedCard> {
        val (day, minute) = DrawerCards.now()
        return DrawerCards.inFeedNow(viewModel.feedCards(), day, minute)
    }

    // The next start or end of any card's feed schedule, while the pane
    // shows (it can be left open behind an app), rebuilds the feed; so does
    // midnight while a countdowns card is on, to count down a day.
    private fun scheduleNextBoundary() {
        scheduleHandler.removeCallbacks(scheduleBoundary)
        if (!shown) return
        val calendar = java.util.Calendar.getInstance()
        val minute = DrawerCards.now(calendar).second
        val cards = viewModel.feedCards()
        val minutes = listOfNotNull(
            DrawerCards.minutesToNextFeedBoundary(cards, minute),
            com.supernova.launcher.feed.CardCountdowns.minutesToNextDay(cards, minute)
        ).minOrNull() ?: return
        // To the start of that minute, plus a moment so the clock has passed it.
        val delayMs = minutes * MINUTE_MS - calendar.get(java.util.Calendar.SECOND) * SECOND_MS + SETTLE_MS
        scheduleHandler.postDelayed(scheduleBoundary, delayMs.coerceAtLeast(SECOND_MS))
    }

    private fun rebuild() {
        if (!shown) return
        // Never under a held card: the rows it is being moved among would
        // be swapped for new ones mid-drag. The drop catches up.
        if (cardDrag.holding) {
            rebuildPending = true
            return
        }
        rebuildPending = false
        scheduleNextBoundary()
        val prefs = viewModel.state.value.prefs
        // The built-in cards with something to show, by their order key.
        val builtIns = HashMap<String, FeedAdapter.Row>()
        if (prefs.feedShowMedia) {
            mediaSource.state.value?.let { builtIns[FeedOrder.MEDIA] = FeedAdapter.Row.Media(it) }
        }
        if (prefs.feedShowCalendar) {
            when (val state = calendarSource.state.value) {
                CalendarCardSource.CalendarState.NeedsPermission ->
                    builtIns[FeedOrder.CALENDAR] = FeedAdapter.Row.CalendarRow(state)
                is CalendarCardSource.CalendarState.Events ->
                    // Granted but empty week: no card beats an empty card.
                    if (state.events.isNotEmpty()) builtIns[FeedOrder.CALENDAR] = FeedAdapter.Row.CalendarRow(state)
                null -> Unit
            }
        }
        if (prefs.feedShowContacts) {
            when (val state = contactsSource.state.value) {
                ContactsCardSource.ContactsState.NeedsPermission ->
                    builtIns[FeedOrder.CONTACTS] = FeedAdapter.Row.Contacts(state)
                is ContactsCardSource.ContactsState.Contacts ->
                    if (state.contacts.isNotEmpty()) builtIns[FeedOrder.CONTACTS] = FeedAdapter.Row.Contacts(state)
                null -> Unit
            }
        }
        for ((key, on, source) in listOf(
            Triple(FeedOrder.PHOTOS, prefs.feedShowPhotos, photosSource),
            Triple(FeedOrder.SCREENSHOTS, prefs.feedShowScreenshots, screenshotsSource)
        )) {
            if (!on) continue
            when (val state = source.state.value) {
                PicturesCardSource.PicturesState.NeedsPermission ->
                    builtIns[key] = FeedAdapter.Row.Pictures(key, state)
                is PicturesCardSource.PicturesState.Pictures ->
                    // Nothing taken yet: no card beats an empty card. With
                    // only picked pictures readable and none picked, the card
                    // stays, as the one way to pick some (B158). Limited to
                    // albums that hold none, it stays to say so, its Choose
                    // albums menu in reach.
                    if (state.pictures.isNotEmpty() || state.partial || state.filtered) {
                        builtIns[key] = FeedAdapter.Row.Pictures(key, state)
                    }
                null -> Unit
            }
        }
        // Apps whose icons the rows below show, for renderMissingIcons.
        val iconApps = ArrayList<com.supernova.launcher.data.LaunchableApp>()
        if (prefs.feedShowGames) {
            val games = viewModel.gameApps(FeedGames.MAX_GAMES)
            if (games.isNotEmpty()) builtIns[FeedOrder.GAMES] = FeedAdapter.Row.Games(games)
            iconApps += games
        }
        // The Frequent shortcuts card and the Suggested shortcuts strip share
        // one lookup, as many pills as the larger of them asks for.
        val pillCount = SuggestedShortcuts.feedLookupSize(
            prefs.feedShowShortcuts, prefs.feedShortcutRows, context.resources.configuration.screenWidthDp,
            prefs.feedShowFrequentShortcuts, FeedAdapter.SHORTCUT_SLOTS
        )
        if (pillCount > 0) {
            // Asking the apps for their shortcuts is not free: looked up again
            // only when the launch counts or the apps change.
            // And off the main thread, as the drawer's row does: the opening
            // frame used to wait on a home-app query, up to 8 shortcut
            // lookups and their icons (E4). The row shows what it has until
            // the new pills arrive; the icon generation and the count asked
            // for are in the key too.
            // The shortcuts told Don't suggest too: one goes at once.
            val key = (((viewModel.launchCounts().hashCode() * 31 + viewModel.visibleApps().size) * 31 +
                viewModel.state.value.iconGeneration) * 31 + pillCount) * 31 +
                prefs.frequentShortcutsHidden.hashCode()
            if (key != shortcutsKey && key != shortcutsLoading) {
                shortcutsLoading = key
                com.supernova.launcher.data.IconThread.compute({
                    SuggestedShortcuts.pills(viewModel, pillCount)
                }) { pills ->
                    if (shortcutsLoading != key) return@compute
                    shortcutsLoading = null
                    shortcutsKey = key
                    shortcutsCache = pills
                    rebuild()
                }
            }
        }
        if (prefs.feedShowFrequentShortcuts && shortcutsCache.isNotEmpty()) {
            builtIns[FeedOrder.SHORTCUTS] = FeedAdapter.Row.Shortcuts(shortcutsCache.take(FeedAdapter.SHORTCUT_SLOTS))
        }
        val rows = ArrayList<FeedAdapter.Row>()
        val cards = cardsNow()
        FeedOrder.layout(viewModel.feedOrder(), cards, builtIns.keys).forEach { entry ->
            val card = entry.card
            rows.add(if (card != null) FeedAdapter.Row.Custom(card) else builtIns.getValue(entry.key))
        }
        // Nothing to show: the page says what it is for, with the
        // ready-made cards that are off. With cards, the list is the cards
        // alone - Add card and Feed settings live on the Feed page, which
        // the search pill's own button opens.
        if (rows.isEmpty()) rows.add(FeedAdapter.Row.Empty(readyMadeOff(prefs)))
        // Suggested shortcuts: pills on feedShortcutRows lines, above every
        // card and under the Frequently used apps row. No pills, no strip.
        if (prefs.feedShowShortcuts && shortcutsCache.isNotEmpty()) {
            rows.add(0, FeedAdapter.Row.SuggestedPills(shortcutsCache, prefs.feedShortcutRows.coerceAtLeast(1)))
        }
        // Frequently used apps: the most launched apps, a row above every
        // card. None launched yet, no row.
        if (prefs.feedShowFrequent) {
            val frequent = viewModel.mostUsedApps(FeedAdapter.FREQUENT_SLOTS)
            if (frequent.isNotEmpty()) rows.add(0, FeedAdapter.Row.Frequent(frequent))
            iconApps += frequent
        }
        renderMissingIcons(iconApps)
        adapter.submit(rows)
        // The last full-page card may have gone with this rebuild.
        if (!hasFullPageCard()) pageCovered = false
        applyStatusBar()
        // A card made fullscreen while the page is open: the feed goes to
        // it, so the choice shows itself rather than waiting to be found.
        // The fullscreen card is told apart by the cards themselves, not by
        // the ones the clock lets in: its feed schedule starting is not a
        // choice, and the page stays where it is being read. The card just
        // joins the list at its end.
        val fullscreen = viewModel.feedCards().firstOrNull(::fillsPage)?.id
        if (fullscreen != null && fullscreen != fullscreenCard && cards.any { it.id == fullscreen }) {
            ui?.feedRecycler?.post { fillPages?.showFillPage(smooth = true) }
        }
        fullscreenCard = fullscreen
    }

    // The app rows bind from the icon cache alone; icons not rendered yet
    // (after a restart, Clear icon cache, an icon pack change) are drawn on
    // the icon thread, and the rows are built again once they are. The same
    // missing set at the same icon generation is asked for once, so an icon
    // that never renders can't loop.
    private fun renderMissingIcons(apps: List<com.supernova.launcher.data.LaunchableApp>) {
        val catalog = viewModel.appCatalog()
        val missing = apps.distinct().filter { catalog.cachedIcon(it) == null }
        if (missing.isEmpty()) {
            missingIconsAsked = null
            return
        }
        val key = missing.map { "${it.userSerial}/${it.packageName}/${it.className}" } to
            viewModel.state.value.iconGeneration
        if (key == missingIconsAsked) return
        missingIconsAsked = key
        com.supernova.launcher.data.IconThread.renderAll(catalog, missing.map { it to null }) { rebuild() }
    }

    private var missingIconsAsked: Pair<List<String>, Int>? = null

    private var shortcutsKey: Int? = null
    private var shortcutsLoading: Int? = null
    private var shortcutsCache: List<SuggestedShortcuts.Pill> = emptyList()

    private fun readyMadeOff(prefs: LauncherPrefs): List<String> = listOfNotNull(
        FeedOrder.MEDIA.takeUnless { prefs.feedShowMedia },
        FeedOrder.CALENDAR.takeUnless { prefs.feedShowCalendar },
        FeedOrder.CONTACTS.takeUnless { prefs.feedShowContacts },
        FeedOrder.PHOTOS.takeUnless { prefs.feedShowPhotos },
        FeedOrder.SCREENSHOTS.takeUnless { prefs.feedShowScreenshots },
        FeedOrder.GAMES.takeUnless { prefs.feedShowGames },
        FeedOrder.SHORTCUTS.takeUnless { prefs.feedShowFrequentShortcuts }
    )

    // A ready-made card turned on from the empty page; calendar and contacts
    // ask for their access as they would from settings.
    private fun showBuiltIn(key: String) {
        when (key) {
            FeedOrder.MEDIA -> {
                viewModel.set(com.supernova.launcher.data.Pref.feedShowMedia, true)
                host.requestMediaAccess()
            }
            FeedOrder.CALENDAR -> {
                viewModel.set(com.supernova.launcher.data.Pref.feedShowCalendar, true)
                host.requestCalendarPermission()
            }
            FeedOrder.CONTACTS -> {
                viewModel.set(com.supernova.launcher.data.Pref.feedShowContacts, true)
                host.requestContactsPermission()
            }
            FeedOrder.PHOTOS -> {
                viewModel.set(com.supernova.launcher.data.Pref.feedShowPhotos, true)
                host.requestPicturesPermission()
            }
            FeedOrder.SCREENSHOTS -> {
                viewModel.set(com.supernova.launcher.data.Pref.feedShowScreenshots, true)
                host.requestPicturesPermission()
            }
            FeedOrder.GAMES -> viewModel.set(com.supernova.launcher.data.Pref.feedShowGames, true)
            FeedOrder.SHORTCUTS -> viewModel.set(com.supernova.launcher.data.Pref.feedShowFrequentShortcuts, true)
        }
    }

    private var rebuildPending = false

    // Moving cards: a long-press picks one up and a drag moves it.
    // Its moves are in a custom card's menu too (FeedCardRoutes).
    val cardOrder = FeedCardOrder(adapter, viewModel, scope)
    private val cardDrag = FeedCardDrag(adapter, viewModel, cardOrder) { if (rebuildPending) rebuild() }

    // ---- Chrome ----------------------------------------------------------

    private fun ensureInflated(): ViewFeedPaneBinding {
        ui?.let { return it }
        val root = binding.feedStub.inflate()
        val pane = ViewFeedPaneBinding.bind(root)
        ui = pane

        // System bar padding, like the search overlay; the pane accepts IME
        // overlap (it hosts no input of its own).
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            paneBars = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            applyPaneInsets()
            insets
        }
        root.requestApplyInsets()

        pane.feedRecycler.adapter = adapter
        pane.feedRecycler.itemAnimator = null
        cardOrder.attachMoveActions(pane.feedRecycler)
        fillPages = FeedFillPages(
            adapter,
            cardBinder,
            cardHeld = { cardDrag.holding },
            cornerRadiusPx = { context.dp(viewModel.state.value.prefs.widgetCornerRadius).toFloat() }
        )
            .also {
                it.attach(pane.feedRecycler, pane.feedHeaderRow)
                it.onCovered = { covered ->
                    pageCovered = covered
                    applyStatusBar()
                }
            }
        pane.feedHeaderRow.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyPaneInsets() }
        applyPaneInsets()
        val list = pane.feedRecycler
        list.layoutManager = FeedLayoutManager(context) { list.widgetHolds && !cardDrag.holding }
        cardDrag.attach(pane.feedRecycler)
        pane.feedSearchBar.onTap = { host.onOpenSearch() }
        pane.feedSearchBar.prefs = { viewModel.state.value.prefs }
        // The feed's Settings button opens the Feed page.
        pane.feedSearchBar.onChip = { chip ->
            (chip == com.supernova.launcher.ui.SearchBarChip.SETTINGS).also { if (it) host.openFeedSettings() }
        }

        // Park closed and keep parked across relayouts (rotation, inset
        // changes) - but never fight an active drag or the open state.
        root.addOnLayoutChangeListener { view, left, _, right, _, _, _, _, _ ->
            if (!isOpen && !dragging) {
                view.translationX = side().parkedX((right - left).toFloat())
            } else if (isOpen && !dragging && transition() == FeedTransition.PAGE) {
                // A new width (rotation, a window resize): the desktop moves
                // by the new one, or its edge would show under the page.
                drawHome(homeShown)
            }
        }
        root.visibility = View.GONE
        return pane
    }

    private fun paneWidth(): Int {
        val width = ui?.root?.width ?: 0
        return if (width > 0) width else binding.root.width.coerceAtLeast(1)
    }

    // Settings reach an open pane as well. Changed from the pane's own menu
    // (the ⋮, then Settings) and back, it went on showing its old rows and
    // styling; turned off, an open pane could no longer be swiped shut.
    // Only the switched-on cards' sources run: each open queried photos,
    // contacts, the calendar and media sessions even for cards that were
    // off (E25).
    private fun syncSources(prefs: LauncherPrefs) {
        fun sync(source: com.supernova.launcher.feed.CardSource<*>, on: Boolean) =
            if (on) source.onShown() else source.onHidden()
        sync(mediaSource, prefs.feedShowMedia)
        sync(calendarSource, prefs.feedShowCalendar)
        sync(contactsSource, prefs.feedShowContacts)
        sync(photosSource, prefs.feedShowPhotos)
        sync(screenshotsSource, prefs.feedShowScreenshots)
    }

    fun onPrefs(prefs: LauncherPrefs) {
        if (!shown) return
        if (!prefs.feedEnabled) {
            close()
            return
        }
        applyStyle()
        // The transition changed with the feed open (its Settings button):
        // the desktop behind it is drawn the new way, faded or pushed aside.
        if (prefs.feedTransition != appliedTransition) {
            appliedTransition = prefs.feedTransition
            if (isOpen && !dragging && homeAnimator?.isRunning != true) applyHomeFade(homeShown)
        }
        // A card turned on while the feed is open starts its source.
        syncSources(prefs)
        if (prefs.feedShowSearch != appliedHeader) {
            appliedHeader = prefs.feedShowSearch
            configureHeader()
        }
        val rows = listOf(
            prefs.feedShowFrequent, prefs.feedShowMedia, prefs.feedShowCalendar, prefs.feedShowContacts,
            prefs.feedShowPhotos, prefs.feedShowScreenshots, prefs.feedShowGames, prefs.feedShowFrequentShortcuts,
            prefs.feedShowShortcuts, prefs.feedShortcutRows,
            // Widgets in cards wear the widget colours too.
            com.supernova.launcher.widget.WidgetColors.key(prefs)
        )
        if (rows != appliedRows) {
            appliedRows = rows
            rebuild()
        }
        // Albums chosen for Latest photos with the feed open (its card
        // menu): the card asks again for them at once.
        if (prefs.feedPhotosAlbums != appliedPhotoAlbums) {
            if (appliedPhotoAlbums != null) photosSource.refresh()
            appliedPhotoAlbums = prefs.feedPhotosAlbums
        }
        // Starred contacts shown changed with the feed open: the card reads
        // that many again.
        if (prefs.feedContactsCount != appliedContactsCount) {
            if (appliedContactsCount != null) contactsSource.refresh()
            appliedContactsCount = prefs.feedContactsCount
        }
        // Days ahead, Events shown or Hide declined invitations changed with
        // the feed open: the calendar card reads its events again.
        val calendar = calendarOptions(prefs)
        if (calendar != appliedCalendarOptions) {
            if (appliedCalendarOptions != null) calendarSource.refresh()
            appliedCalendarOptions = calendar
        }
    }

    private fun calendarOptions(prefs: LauncherPrefs) = CalendarCardSource.Options(
        days = prefs.feedCalendarDays,
        events = prefs.feedCalendarEvents,
        hideDeclined = prefs.feedCalendarHideDeclined
    )

    private var appliedHeader: Boolean? = null
    private var appliedPhotoAlbums: Set<String>? = null
    private var appliedContactsCount: Int? = null
    private var appliedCalendarOptions: CalendarCardSource.Options? = null
    private var appliedTransition: FeedTransition? = null
    private var appliedRows: List<Any>? = null

    private fun applyStyle() {
        val prefs = viewModel.state.value.prefs
        // The feed's bar wears the desktop bar's styling, so that is part of
        // the key: restyling the search bar never reached the feed's.
        val key = listOf(
            prefs.styleConfig, prefs.paletteSource, prefs.paletteSeed, prefs.accentColor, prefs.searchBarConfig,
            prefs.feedBarButtons, prefs.feedTheme, prefs.themedIcons,
            // The bar as Custom glass draws with these.
            com.supernova.launcher.data.CustomGlass.from(prefs)
        )
        if (key == appliedStyle) return
        appliedStyle = key
        val pane = ui ?: return
        val resolved = Styles.resolve(prefs.feedTheme.contextFor(context), prefs)
        // The pane is a dim over the wallpaper (the feed page look); its
        // text takes the DRAWER surface's text color, the embedded bar wears
        // SEARCH_BAR and the cards the CARDS surface (POPUP's colours until
        // styled), keeping every color user-styleable through the pickers.
        // The page behind the cards: the Feed page style, else the half black
        // dim; its text the style's once the page is styled, else the feed's own.
        val feedSurface = resolved.of(SurfaceId.FEED)
        val feedStyle = com.supernova.launcher.ui.theme.StyleConfig.decode(prefs.styleConfig).styleFor(SurfaceId.FEED)
        val feedStyled = !(feedStyle.surface.isDefault && feedStyle.alpha == null && feedStyle.text.isDefault)
        val paneText = if (feedStyled) feedSurface.text else paneTextColor(prefs)
        pane.root.setBackgroundColor(feedSurface.surface)
        val cards = resolved.of(SurfaceId.CARDS)
        adapter.setAppearance(cards.surface, cards.text, cards.accent, paneText)
        // The feed bar borrows the desktop bar's styling (opacity, wireframe,
        // glass) - placement is this pane's own business, and so are its
        // buttons (feedBarButtons), and its radius and shadow once set.
        val buttons = SearchBarButtons.decode(prefs.feedBarButtons).map { it.name }
        pane.feedSearchBar.apply(
            SearchBarConfig.decode(prefs.searchBarConfig).feedBar(buttons),
            resolved.of(SurfaceId.FEED_SEARCH_BAR),
            com.supernova.launcher.data.CustomGlass.from(prefs)
        )
    }

    // Text drawn straight on the pane (the footer, the empty page) sits on
    // FEED_DIM, which is always dark: a light drawer theme's
    // dark text vanished there, so a dark drawer text falls back to white.
    private fun paneTextColor(prefs: LauncherPrefs): Int {
        val text = Styles.resolve(prefs.feedTheme.contextFor(context), prefs).of(SurfaceId.DRAWER).text
        val dark = androidx.core.graphics.ColorUtils.calculateLuminance(text) < DARK_TEXT_LUMINANCE
        return if (dark) android.graphics.Color.WHITE else text
    }

    // Wallpaper-palette invalidation arrives without a prefs emission.
    fun invalidateStyle() {
        appliedStyle = null
        if (shown) applyStyle()
    }

    // The header is the search pill alone; with it off there is none.
    private fun configureHeader() {
        val pane = ui ?: return
        pane.feedHeaderRow.visibility = if (viewModel.state.value.prefs.feedShowSearch) View.VISIBLE else View.GONE
        applyPaneInsets()
    }

    // The system bars the pane last saw, as they are when shown: hiding
    // the status bar for a full-page card must not move the pill.
    private var paneBars: Insets = Insets.NONE
    private var fillPages: FeedFillPages? = null

    // The bars sit on the chrome, not on the pane itself, so a full-page
    // widget card can reach the screen's edges: the header row carries the
    // top inset, and the list carries the rest. Only the side gaps are the
    // list's padding - the top and bottom ones ride on the first and last
    // rows, which a full-page card does without, so it rests against the
    // screen's edges (FeedFillPages.setEdgeGaps).
    private fun applyPaneInsets() {
        val pane = ui ?: return
        val density = pane.root.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        pane.root.setPadding(0, 0, 0, 0)
        pane.feedHeaderRow.setPadding(paneBars.left, paneBars.top, paneBars.right, 0)
        pane.feedRecycler.setPadding(paneBars.left + dp(LIST_SIDE_DP), 0, paneBars.right + dp(LIST_SIDE_DP), 0)
        // What the pill covers, with a card's usual gap under it: a
        // full-page card pulled down meets the pill no closer than any
        // other card does.
        val pill = if (pane.feedHeaderRow.isVisible) {
            maxOf(pane.feedHeaderRow.bottom, paneBars.top)
        } else {
            paneBars.top
        }
        fillPages?.setEdgeGaps(dp(LIST_BOTTOM_DP) + paneBars.bottom, pill + dp(LIST_TOP_DP))
    }

    // ---- Resize ----------------------------------------------------------
    //
    // A widget card's menu offers Resize: the card is framed and a handle
    // on its bottom edge changes the widget's height, as the home screen
    // resizes a widget but in height alone (FeedWidgetResize). The height
    // is stored when the finger lifts, which rebinds the card.
    private var resizing: FeedWidgetResize? = null

    fun startResize(card: FeedCard, row: View) {
        val pane = ui ?: return
        endResize()
        val hosted = widgetIn(row) ?: return
        val range = FeedWidgetResize.heightRange(context)
        val frame = FeedWidgetResize(
            context,
            list = pane.feedRecycler,
            widget = hosted,
            heights = range,
            card = FeedWidgetResize.Card(
                onHeight = { px -> hosted.updateLayoutParams { height = px } },
                onCommit = { px ->
                    viewModel.upsertFeedCard(card.copy(widgetHeightDp = FeedWidgetResize.heightDp(context, px)))
                },
                onDismiss = { resizing = null }
            )
        )
        resizing = frame
        frame.show(pane.root)
    }

    private fun endResize() {
        resizing?.hide()
        resizing = null
    }

    // The status bar goes while a full-page card has the screen: its
    // widget is the whole screen, status bar included. Scroll the page
    // off that card and the bar comes back; snap onto it and it goes.
    private var pageCovered = false

    // The card that was fullscreen when the feed last rebuilt, whether or
    // not its feed schedule held then.
    private var fullscreenCard: String? = null

    private fun applyStatusBar() {
        setStatusBarHidden(shown && pageCovered)
    }

    // One out of its feed schedule is not in the feed either.
    private fun hasFullPageCard(): Boolean = cardsNow().any(::fillsPage)

    // A full-page card that is shown: one switched off is not in the feed,
    // and still counted, it kept the status bar hidden (B89).
    private fun fillsPage(card: com.supernova.launcher.feed.FeedCard): Boolean = card.fillPage && card.enabled

    private companion object {
        // Horizontal must beat vertical by this much before a drag is ours.
        const val DIRECTION_BIAS = 2f
        // The feed schedule's boundary timer.
        const val SECOND_MS = 1_000L
        const val MINUTE_MS = 60_000L
        const val SETTLE_MS = 500L
        const val EDGE_GUTTER_DP = 24
        // The card list's own padding, inside the system bars.
        const val LIST_SIDE_DP = 12
        const val LIST_TOP_DP = 8
        const val LIST_BOTTOM_DP = 24
        const val OPEN_MS = 220L
        const val CLOSE_MS = 180L
        // The feed page dims the wallpaper by about half.
        const val FEED_DIM = Styles.FEED_DIM
        // Pane text darker than this can't be read on FEED_DIM.
        const val DARK_TEXT_LUMINANCE = 0.5
    }
}
