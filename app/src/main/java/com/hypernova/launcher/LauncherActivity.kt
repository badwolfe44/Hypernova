package com.hypernova.launcher

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import androidx.core.view.isGone
import androidx.core.view.updateLayoutParams
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hypernova.launcher.ui.ShortcutItem
import com.hypernova.launcher.ui.dp
import com.hypernova.launcher.ui.reason
import com.hypernova.launcher.ui.showTracked
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.view.drawToBitmap
import androidx.core.view.isVisible
import com.hypernova.launcher.ui.DragPayload
import com.hypernova.launcher.ui.LiveDragController
import com.hypernova.launcher.ui.WidgetController
import com.hypernova.launcher.ui.clampAnchor
import com.hypernova.launcher.ui.folderDescription
import com.hypernova.launcher.ui.shownFolderName
import com.hypernova.launcher.ui.currentWorkspaceCanvas
import com.hypernova.launcher.ui.screenRect
import com.hypernova.launcher.ui.toLaunchableApp
import com.hypernova.launcher.ui.WorkspaceCanvas
import com.hypernova.launcher.data.AppOverride
import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.DrawerGroup
import com.hypernova.launcher.data.DrawerTarget
import com.hypernova.launcher.data.FolderToDrawer
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LARGE_ICON_SPAN
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.launchFollowing
import com.hypernova.launcher.data.isLargeIcon
import com.hypernova.launcher.data.LauncherRepository
import com.hypernova.launcher.data.SystemApps
import com.hypernova.launcher.data.WorkspaceGeometry
import com.hypernova.launcher.databinding.ActivityLauncherBinding
import com.hypernova.launcher.databinding.DialogMoveToDrawerBinding
import com.hypernova.launcher.databinding.ItemIconBinding
import com.hypernova.launcher.gesture.BackButtonAction
import com.hypernova.launcher.gesture.Gesture
import com.hypernova.launcher.gesture.GestureAction
import com.hypernova.launcher.gesture.GestureDefaults
import com.hypernova.launcher.gesture.HomeButtonAction
import com.hypernova.launcher.gesture.HomeGestureDetector
import com.google.android.material.snackbar.Snackbar
import com.hypernova.launcher.notification.HypernovaNotificationListener
import com.hypernova.launcher.ui.Animations
import com.hypernova.launcher.ui.AppEditSheet
import com.hypernova.launcher.ui.DesktopPreviewsOverlay
import com.hypernova.launcher.ui.LaunchAnimation
import com.hypernova.launcher.ui.PopupExtraRow
import com.hypernova.launcher.ui.PopupRows
import com.hypernova.launcher.ui.HomeOrientation
import com.hypernova.launcher.ui.WallpaperScrollMode
import com.hypernova.launcher.ui.MenuPlace
import com.hypernova.launcher.ui.HypernovaPopupMenu
import com.hypernova.launcher.ui.snapToHalfCell
import com.hypernova.launcher.ui.BadgeDiff
import com.hypernova.launcher.ui.BadgeStyle
import com.hypernova.launcher.ui.FolderEditSheet
import com.hypernova.launcher.ui.LabelStyler
import com.hypernova.launcher.ui.LauncherModes
import com.hypernova.launcher.ui.SwipeArrowDrawable
import com.hypernova.launcher.ui.FolderIconDrawable
import com.hypernova.launcher.ui.FolderMemberAdapter
import com.hypernova.launcher.ui.FolderTileSwipeHold
import com.hypernova.launcher.ui.FolderPopup
import com.hypernova.launcher.ui.FolderReorderDrag
import com.hypernova.launcher.ui.PausedIcon
import com.hypernova.launcher.ui.PendingStarts
import com.hypernova.launcher.ui.LauncherUiState
import com.hypernova.launcher.ui.LauncherViewModel
import com.hypernova.launcher.ui.BottomChrome
import com.hypernova.launcher.ui.BottomChrome.BarSlot
import com.hypernova.launcher.ui.PageTransformers
import com.hypernova.launcher.ui.pagePaddingVPx
import com.hypernova.launcher.ui.CustomCardEditorSheet
import com.hypernova.launcher.ui.DockBgStyle
import com.hypernova.launcher.ui.DrawerController
import com.hypernova.launcher.ui.KeepPlace
import com.hypernova.launcher.ui.FeedController
import com.hypernova.launcher.ui.IconFitRoom
import com.hypernova.launcher.ui.IndicatorStyle
import com.hypernova.launcher.ui.PageIndicatorView
import com.hypernova.launcher.ui.SearchBarConfig
import com.hypernova.launcher.ui.SearchBarPlacement
import com.hypernova.launcher.ui.SearchController
import com.hypernova.launcher.ui.SearchPaste
import com.hypernova.launcher.ui.ScrollEffect
import com.hypernova.launcher.ui.WorkspacePagerAdapter
import com.hypernova.launcher.ui.theme.AccentColor
import com.hypernova.launcher.ui.theme.ThemeEngine
import com.hypernova.launcher.widget.WidgetResizeFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class LauncherActivity :
    AppCompatActivity(),
    WorkspacePagerAdapter.Host,
    LiveDragController.Host,
    WidgetController.Host,
    com.hypernova.launcher.ui.VoiceSearch.Host {

    private lateinit var binding: ActivityLauncherBinding
    private val viewModel: LauncherViewModel by viewModels { LauncherViewModel.Factory(appGraph) }

    // Require unlock to show hidden apps (#117): the All tab's Show hidden
    // apps and Hide apps ask for the screen lock first.
    private val hiddenGate = com.hypernova.launcher.ui.HiddenAppsGate(this) { viewModel }

    // The All tab's Hide apps list while it is up, closed when the launcher
    // comes back from the background locked.
    private var hiddenAppsChecklist: android.app.Dialog? = null

    override lateinit var workspaceAdapter: WorkspacePagerAdapter
    private lateinit var drawer: DrawerController
    private lateinit var drag: LiveDragController
    private lateinit var widgets: WidgetController
    private lateinit var search: SearchController
    private lateinit var feed: FeedController
    // Swipe-up drawer pull (a finger-tracking open): armed on a down
    // that may become a swipe-up, active once it does. See trackDrawerPull.
    private var drawerPullArmed = false
    private var drawerPullActive = false
    private var drawerPullDownX = 0f
    private var drawerPullDownY = 0f
    private var drawerPullVelocity: android.view.VelocityTracker? = null
    // A drawer left open behind a launched app because drawerAutoClose is off.
    // Screen-off resets the home screen, but honours that pref: locking the
    // phone while inside the launched app must not close the drawer the user
    // is coming back to. Cleared once the launcher is resumed.
    private var drawerKeptBehindLaunch = false
    // Circle's and Adaptive icon's launcher-side part (launchWithAnimation).
    private val launchPrelude by lazy { com.hypernova.launcher.ui.LaunchPrelude(binding.root) }
    // Custom cards on every surface that shows them: one look, one way to
    // launch, edit and pin.
    private val cards by lazy {
        com.hypernova.launcher.ui.FeedCardRoutes(
            this, viewModel, { actions }, { widgets },
            requestCalendar = { requestFeedCalendarPermission.launch(android.Manifest.permission.READ_CALENDAR) },
            requestContacts = { requestFeedContactsPermission.launch(android.Manifest.permission.READ_CONTACTS) },
            requestPictures = {
                requestFeedPicturesPermission.launch(
                    com.hypernova.launcher.feed.PicturesQuery.requestFor(android.os.Build.VERSION.SDK_INT)
                )
            }
        )
    }
    // A home swipe turns the page or swipes up or down, never both (#82).
    private val pageSwipeGuard by lazy { com.hypernova.launcher.ui.PageSwipeGuard(binding.workspacePager) }

    private val gestureDetector by lazy {
        HomeGestureDetector(
            this,
            { actions.runGesture(it) },
            ::workspaceCanScroll,
            ::pressOnItem,
            pageTookSwipe = { pageSwipeGuard.pageTookStream }
        )
    }

    // What a gesture, the home button, an action shortcut or a feed card is
    // bound to, carried out on this screen's surfaces.
    private val actions by lazy {
        com.hypernova.launcher.ui.ActionRunner(
            this, viewModel,
            object : com.hypernova.launcher.ui.ActionRunner.Host {
                override val root: View get() = binding.root
                override fun openDrawer() = this@LauncherActivity.openDrawer()
                override fun expandNotificationShade() = this@LauncherActivity.expandNotificationShade()
                override fun showPage(page: Int) = binding.workspacePager.setCurrentItem(
                    workspaceAdapter.centerPosition(page), Animations.scrollPages(viewModel.state.value.prefs)
                )
                override fun openSearch(query: String?) = if (query == null) search.open() else search.open(query)
                override fun launchApp(app: LaunchableApp) = this@LauncherActivity.launchApp(app)
                override fun launchShortcut(packageName: String, shortcutId: String, userSerial: Long) =
                    this@LauncherActivity.launchShortcut(packageName, shortcutId, userSerial)
                override fun launchIntentUri(uri: String) = this@LauncherActivity.launchIntentUri(uri, null)
                override fun toggleDock() = this@LauncherActivity.toggleDock()
                override fun showMainDockPage() =
                    this@LauncherActivity.showMainDockPage(Animations.scrollPages(viewModel.state.value.prefs))
                override fun showDesktopPreviews() = desktopPreviews.show()
                override fun openFeed() = feed.open()
                override fun openPrivateSpace(anchor: View?) = privateSpaceCard.open(anchor)
                override fun startGuestMode() = this@LauncherActivity.startGuestMode()
                // The removal it offered to take back stands (#132).
                override fun onHomeProfileSwitched() {
                    undoSnackbar?.dismiss()
                }
            }
        )
    }

    // Guest mode (#133): whether it is on, and the apps it shows, kept on
    // this phone alone; its screen, made the first time it shows.
    private val guestStore by lazy { com.hypernova.launcher.data.GuestModeStore.get(this) }
    private var guestScreen: com.hypernova.launcher.ui.GuestModeScreen? = null
    private val guestShowing: Boolean get() = guestScreen?.isShowing == true

    // Home screen's At a glance header (#128): it listens only while the
    // launcher is started and the header is on.
    private val glance by lazy {
        com.hypernova.launcher.ui.GlanceHeaderController(this, binding.glanceHeader, lifecycleScope)
    }

    // The Private space action's card (#75), a folder card of the space's
    // apps over the home screen.
    private val privateSpaceCard by lazy {
        com.hypernova.launcher.ui.PrivateSpaceCard(
            this, viewModel, folderPopup,
            object : com.hypernova.launcher.ui.PrivateSpaceCard.Host {
                override val homeAnchor: View get() = binding.workspacePager

                override fun dockTopOnScreen(): Int? = this@LauncherActivity.dockTopOnScreen()

                override fun sideDockOnScreen(): IntRange? = this@LauncherActivity.sideDockOnScreen()

                override fun homeIsClear(): Boolean =
                    !drawer.isVisible && !search.isOpen && !feed.isOpen && !desktopPreviews.isShowing &&
                        activeFolderPopup == null && drag.activeItemPopup == null && homeMenuDialog == null &&
                        !(::editMode.isInitialized && editMode.isOpen)

                override fun closeOtherCards() {
                    activeFolderPopup?.dismiss()
                    activeFolderPopup = null
                }

                override fun launchApp(app: LaunchableApp) = this@LauncherActivity.launchApp(app)

                override fun holdApp(view: View, app: LaunchableApp, card: android.widget.PopupWindow?) {
                    drag.arm(view, DragPayload.DrawerApp(app), window = card, draggable = false) {
                        showDrawerItemMenu(view, app, source = card)
                    }
                }

                override fun decorate(icon: android.graphics.drawable.Drawable?, item: LauncherItem) =
                    itemIcons.withBadge(icon, item)

                override fun showMenu(anchor: View, rows: (HypernovaPopupMenu) -> Unit) {
                    drag.activeItemPopup?.dismiss()
                    val menu = newItemPopup()
                    rows(menu)
                    drag.activeItemPopup = menu
                    menu.show(anchor)
                    menu.makeModal()
                }

                // The interceptor routes the item gesture; taps still reach
                // the card's own click listeners.
                @android.annotation.SuppressLint("ClickableViewAccessibility")
                override fun onShown(card: android.widget.PopupWindow, adapter: FolderMemberAdapter) {
                    animateWallpaperZoom(1f)
                    // As in a folder: a held app and its menu go through the
                    // item gesture, the card being a window of its own.
                    cardSwipeClose.onCardShown()
                    card.setTouchInterceptor { _, ev ->
                        cardSwipeClose.onTouch(ev.actionMasked)
                        drag.routeGesture(ev, card)
                    }
                    activeFolderPopup = card
                    activeFolderAdapter = adapter
                }

                override fun onClosed(card: android.widget.PopupWindow?) {
                    cardSwipeClose.onCardClosed(
                        SystemClock.uptimeMillis(), carried = card != null && drag.ownsGestureIn(card)
                    )
                    // A menu open over the card closes with it.
                    drag.activeItemPopup?.dismiss()
                    drag.activeItemPopup = null
                    drag.onWindowDismissed(card)
                    if (activeFolderPopup === card) {
                        activeFolderPopup = null
                        activeFolderAdapter = null
                    }
                    animateWallpaperZoom(0f)
                }
            }
        )
    }

    private val launchStartMs = SystemClock.elapsedRealtime()

    // The first resume of this screen is its start-up; later ones are a
    // return to it, which Problems and performance (#113) doesn't count.
    private var startupRecorded = false

    private lateinit var editMode: com.hypernova.launcher.ui.HomeEditController

    // A screen reader's way to move a dock or desktop icon, in place of the
    // drag it can't perform.
    private val itemMoves = com.hypernova.launcher.ui.ItemMoveActions(
        object : com.hypernova.launcher.ui.ItemMoveActions.Host {
            override fun state(): LauncherUiState = viewModel.state.value

            override fun moveToCell(itemId: String, target: com.hypernova.launcher.data.AccessibleMoves.Target.Cell) =
                viewModel.moveItemToWorkspace(itemId, target.page, target.cellX, target.cellY, mergeFolders = false)

            override fun moveToDock(itemId: String, rank: Int) {
                viewModel.moveItemToDock(itemId, rank)
            }

            override fun moveIntoFolder(itemId: String, folderId: String) =
                viewModel.moveIntoFolder(itemId, folderId)

            override fun placeWidget(
                itemId: String,
                rect: com.hypernova.launcher.data.WorkspaceGeometry.CellRect,
                done: (Boolean) -> Unit
            ) = viewModel.resizeWidget(itemId, rect, onRefused = { done(false) }, onSaved = { done(true) })

            override fun moveWidgetToPage(
                itemId: String,
                page: Int,
                rect: com.hypernova.launcher.data.WorkspaceGeometry.CellRect
            ) = viewModel.moveWidget(itemId, page, rect, displace = emptyList())

            override fun announce(message: Int) = announce(getString(message))

            override fun announce(message: String) = com.hypernova.launcher.ui.LegacyApis.announce(binding.root, message)

            override fun dialogContext(): android.content.Context = this@LauncherActivity

            override fun overrideFor(item: LauncherItem) = viewModel.overrideFor(item)
        }
    )
    private lateinit var pageDrag: com.hypernova.launcher.ui.PageDragController
    // What a drag over a page previews and what its drop does there.
    private val workspaceDrops by lazy {
        com.hypernova.launcher.ui.WorkspaceDrops(
            this, viewModel,
            object : com.hypernova.launcher.ui.WorkspaceDrops.Host {
                override fun forEachWorkspaceIcon(action: (Int, View) -> Unit) = drag.forEachWorkspaceIcon(action)
                override fun shortcutItem(shortcut: DragPayload.DrawerShortcut) =
                    this@LauncherActivity.shortcutItem(shortcut)
                override fun bindWidget(
                    info: android.appwidget.AppWidgetProviderInfo,
                    target: WidgetController.Target
                ) = widgets.bind(info, target)
                override fun placeShortcut(
                    target: com.hypernova.launcher.ui.ShortcutTarget,
                    cell: com.hypernova.launcher.ui.ShortcutPlacer.DropCell
                ) = shortcutPlacer.pick(target, cell)
            }
        )
    }
    private var homeMenuDialog: com.google.android.material.bottomsheet.BottomSheetDialog? = null
    private val folderPopup by lazy { FolderPopup(this) }
    // The open folder card, if any. A PopupWindow outlives a home press on its
    // own, so onNewIntent has to close it like every other overlay.
    private var activeFolderPopup: android.widget.PopupWindow? = null
    // The open folder's members, so a badge moving redraws them too.
    private var activeFolderAdapter: FolderMemberAdapter? = null
    // Which folder the card open last is (a home folder by its item's id, a
    // drawer folder by its group's id), for a theme change to open it again
    // (#106). Counted only while that card is the open one.
    private class OpenFolder(val window: android.widget.PopupWindow, val itemId: String?, val groupId: String?)
    private var openFolder: OpenFolder? = null
    // Where a theme change's recreate found the launcher (#106), from the
    // saved instance state: put back once the layout has drawn, trimmed by
    // a home press or the screen going off first to what that keeps.
    // keptPlaceScheduled: the put-back is on its way.
    private var keptPlace: KeepPlace? = null
    private var keptPlaceScheduled = false
    // The number of the state saved as this launcher last stopped, until
    // it starts again (see rewriteSavedPlace).
    private var savedPlaceSave: Int? = null
    // A home folder's card, or the private space's, closed by the press the
    // system's home swipe began with: that swipe's home press counts it.
    private val cardSwipeClose = com.hypernova.launcher.ui.CardSwipeClose()
    // True from onStart until the activity is resumed. Pressing home in
    // another app restarts the launcher, so onStart runs before the home
    // intent is delivered; pressing home on the launcher itself only pauses
    // and resumes it, with no onStart in between. That difference is the only
    // reliable read of "was the user already looking at the home screen" by
    // the time onNewIntent runs - the Lifecycle state is STARTED either way,
    // because the temporary pause has already been dispatched.
    private var startedSinceResume = false

    // When the launcher's window last gained focus (uptime ms): a home press
    // only counts as made on the home screen once it has held focus a moment.
    private var focusGainedAt = 0L
    private var appliedScrollEffect: ScrollEffect? = null

    // X of the last touch-down, in window coordinates - dispatchTouchEvent
    // sees every event, and the activity's own view IS the window, so ev.x
    // needs no conversion. Read by the item menus when they open. A drawer
    // folder's card, its own full-screen window, sets it too (routeItemGesture).
    private var menuTouchX = 0f
    // Edit mode's "+" page asked for a real page, maybe with a pick from the
    // sheet to land on it. Once the model carries the page, edit mode closes
    // there; the pick waits one emission more, for the current page to be
    // the new one (observeState).
    private class PendingEditAddPage(val page: Int, val then: (() -> Unit)?) {
        var landed = false
    }
    private var pendingEditAddPage: PendingEditAddPage? = null
    // Pages just removed from under the pager: once the adapter has the new
    // count, the pager goes to `page`, where what was in view now is.
    private class PageAfterRemoval(val pageCount: Int, val page: Int)
    private var pendingPageAfterRemoval: PageAfterRemoval? = null
    // A removal's Undo is waiting: empty pages stay until it goes, so the
    // item it would put back still has its page to go back to.
    private var undoSnackbar: Snackbar? = null
    // Transient dock hide from the TOGGLE_DOCK action; mirrors dockAutoClosed
    // (visibility only, reserved margins stay), never persisted.
    private var dockToggledOff = false

    // Guard so system-chrome window calls run only when the prefs change.
    private var appliedSystemChrome: List<Any>? = null

    // Save-APK flow: the SAF launcher is registered up front; the popup row
    // parks the source path here until the document is picked.


    private var appliedAccent: AccentColor = AccentColor.BLUE
    // Pure black as in effect when this activity was themed (its dialogs
    // and sheets read it from the theme); a change recreates it.
    private var appliedPureBlack = false
    private var lastRenderedState: LauncherUiState? = null
    // What the dock currently shows; see dockSignature. Null forces a rebuild.
    private var renderedDock: List<Any?>? = null
    // The icon box the dock last drew at (#383).
    private var drawnDockIconBox = 0
    // The badge state the icons were last drawn from, so a replay of the same
    // state - which arrives on every return to the home screen - does nothing.
    private var renderedBadges: com.hypernova.launcher.notification.BadgeState? = null
    // Every icon the home screen and the drawer draw beyond an app's own:
    // folder previews, shortcut pictures, and the badges on all of them.
    private val itemIcons by lazy {
        com.hypernova.launcher.ui.ItemIcons(this, viewModel).also { it.sideDockColumn = ::sideDockColumnPx }
    }
    private var reportedFullyDrawn = false
    private var lastWallpaperPages = -1

    // Which dock page is showing (transient) and the applied dock chrome guard.
    // Page 0 is the main one, drawn in the middle (DockPages).
    private var dockPage = 0
    private val dockSlide by lazy { com.hypernova.launcher.ui.DockSlide(binding.dockBar) }
    // A paged side dock's page dots, in the column's overlay.
    private val sideDockDots by lazy {
        com.hypernova.launcher.ui.SideDockDots(binding.dockBar).also { binding.dockBar.overlay.add(it) }
    }
    private var appliedDockChrome: List<Any>? = null

    // The window shape the chrome was last laid out against. The activity
    // handles orientation and size changes itself (see the manifest's
    // configChanges), and onConfigurationChanged fires for changes that move
    // none of these - so the relayout is gated on one of them actually moving.
    private var lastConfigOrientation = 0
    private var lastConfigWidthDp = 0
    private var lastConfigHeightDp = 0
    // The dock's laid-out height. It grows with the icon scale and the label
    // line(s) rather than sitting at a constant, so everything stacked above
    // it measures off this; the layout listener in setupDock keeps it current
    // and the chrome guard carries it. 0 until the first layout, which reads
    // as the old design height so the first pass is spaced sensibly - and
    // re-spaced from the real height before it draws.
    private var dockHeightPx = 0
    // Width an icon column gets in the dock: the slot the LinearLayout hands
    // each item, which is the dock's width split dockCount ways. A dock full
    // of icons can make that narrower than the icon box, so viewForItem sizes
    // dock icons against it instead of letting them overflow the slot.
    private var dockSlotWidthPx = 0
    // A side dock's slot length along its column, so the icon box fits that
    // way too (0 for the usual row).
    private var dockSlotLengthPx = 0
    // The display rotation the side dock last stood for. A half turn from
    // one landscape to the other changes no configuration, so a display
    // listener moves the column to the other edge.
    private var sideDockRotation = -1
    private val sideDockWatch = object : android.hardware.display.DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val rotation = displayRotation()
            if (rotation == sideDockRotation) return
            sideDockRotation = rotation
            val state = viewModel.state.value
            // Only the half turn between the two landscapes: any other turn
            // changes the configuration, and its relayout renders the dock.
            // The signature carries the edge, so the column is rebuilt only
            // when it has to move.
            val sideways = rotation == android.view.Surface.ROTATION_90 || rotation == android.view.Surface.ROTATION_270
            if (state.iconsReady && isLandscape && sideways) renderDock(state)
        }
    }
    // System bar + cutout insets. A launcher draws its wallpaper edge to edge
    // and pads its own chrome out of the bars; this is the single source those
    // paddings read, so a bar appearing or hiding re-lays everything out.
    private var systemInsets: Insets = Insets.NONE
    private var dockTouchDownX = Float.NaN
    private var dockTouchDownY = Float.NaN
    private var dockTouchDownAt = 0L
    // Overlay auto-close: hidden after a launch until home is re-entered.
    private var dockAutoClosed = false

    // Wallpaper zoom-out while the drawer or a folder is open (API 30+).
    private var wallpaperZoomAnimator: android.animation.ValueAnimator? = null
    private var wallpaperZoomTarget = 0f
    private var wallpaperZoomValue = 0f
    // Some OEM wallpaper services throw; stop calling after the first failure.
    private var wallpaperZoomBroken = false

    // Shortcuts picked from the add sheet, placed on the page in view.
    private val shortcutPlacer = com.hypernova.launcher.ui.ShortcutPlacer(this) { viewModel }

    // An icon swipe waiting on an app's shortcut screen (the action picker's
    // Shortcuts tab): the item and side are kept in the view model, across
    // a recreate (B39); the Edit sheet's row refresh only by this screen.
    private var swipeShortcutPicked: ((String?) -> Unit)? = null

    private val createSwipeShortcutLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val (itemId, down) = viewModel.pendingSwipeShortcut ?: return@registerForActivityResult
            val onPicked = swipeShortcutPicked
            viewModel.pendingSwipeShortcut = null
            swipeShortcutPicked = null
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val created = result.data?.let { com.hypernova.launcher.ui.CreatedShortcuts.read(this, it) }
            if (created == null) {
                Toast.makeText(this, R.string.shortcut_unusable, Toast.LENGTH_SHORT).show()
                return@registerForActivityResult
            }
            val target = when (created) {
                is com.hypernova.launcher.ui.CreatedShortcut.Pinned -> created.target
                is com.hypernova.launcher.ui.CreatedShortcut.Legacy -> created.intentUri
            }
            viewModel.setSwipeAction(itemId, target, created.label, down)
            onPicked?.invoke(created.label)
        }

    // A search bar's mic: what was said goes into the search window, over
    // whichever page the bar was on.
    private val voiceSearchLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val said = com.hypernova.launcher.ui.VoiceSearch.heard(it.data)
        if (it.resultCode != RESULT_OK || said == null) return@registerForActivityResult
        if (::drawer.isInitialized && drawer.isVisible) hideDrawer()
        if (feed.isOpen) feed.setBehindSearch(true)
        search.open(said)
    }

    override fun startVoiceSearch() {
        // No recognizer to answer: the phone's own voice search instead.
        if (runCatching { voiceSearchLauncher.launch(com.hypernova.launcher.ui.VoiceSearch.listenIntent()) }.isFailure) {
            com.hypernova.launcher.ui.VoiceSearch.webSearch(this)
        }
    }

    private val requestHomeRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Result is informational; the user may decline and we never re-prompt automatically.
    }

    // Labs' Export PNG: the image is drawn when the row is tapped and waits
    // in the view model while the picker asks where it goes, so a recreate
    // behind the picker (a theme flip at sunset) keeps it. The picker has
    // made the file by the time it answers: when the process died meanwhile
    // and the image with it, that empty file goes again.
    private val exportPngLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val bitmap = viewModel.pendingExportPng
        viewModel.pendingExportPng = null
        if (uri == null) return@registerForActivityResult
        if (bitmap == null) {
            runLogged("delete the unwritten PNG") {
                android.provider.DocumentsContract.deleteDocument(contentResolver, uri)
            }
            Toast.makeText(this, R.string.export_png_lost, Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            runLogged("export icon as PNG") {
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use {
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    } ?: error("no output stream")
                }
            }.onSuccess {
                Toast.makeText(this@LauncherActivity, R.string.export_png_saved, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(
                    this@LauncherActivity,
                    getString(R.string.export_png_failed, it.reason(this@LauncherActivity)),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // The item as it sits on the home screen, on a transparent background.
    private fun addExportPngRow(menu: HypernovaPopupMenu, view: View, name: String) {
        if (!viewModel.state.value.prefs.labsExportPng) return
        menu.addRow(getString(R.string.export_png), R.drawable.ic_menu_export) {
            viewModel.pendingExportPng = runLogged("draw icon for PNG export") {
                view.drawToBitmap()
            }.getOrNull() ?: return@addRow
            val file = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "hypernova" }
            // No app to save files with (a stripped-down phone) threw here.
            runLogged("open PNG save picker") { exportPngLauncher.launch("$file.png") }
                .onFailure {
                    viewModel.pendingExportPng = null
                    Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
                }
        }
    }

    // Gallery picker for per-app custom icons. The launcher must be registered
    // up front; the sheet that wants the result parks its callback here.
    private var photoPickCallback: ((android.net.Uri?) -> Unit)? = null
    private val pickPhotoLauncher =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            photoPickCallback?.invoke(uri)
            photoPickCallback = null
        }

    // The system file picker reaches every storage provider and file manager,
    // where the photo picker shows only the media library.
    private val pickPhotoFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            photoPickCallback?.invoke(uri)
            photoPickCallback = null
        }

    private fun pickPhoto(fromFiles: Boolean, onPicked: (android.net.Uri?) -> Unit) {
        photoPickCallback = onPicked
        runLogged("open photo picker") {
            if (fromFiles) {
                pickPhotoFileLauncher.launch(arrayOf("image/*"))
            } else {
                pickPhotoLauncher.launch(
                    androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        }.onFailure { Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
    }

    // A wallpaper image from any folder: the system file picker reaches
    // every storage provider and file manager, where the photo picker shows
    // only the media library.
    private val pickWallpaperFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) openWallpaperCrop(uri)
        }

    private val saveApkLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri -> writePendingApk(uri) }

    // A split app's .apks archive. Octet-stream, not zip: a folder provider
    // keeps the .apks name for it, where for zip it adds ".zip".
    private val saveApksLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> writePendingApk(uri) }

    private fun writePendingApk(uri: android.net.Uri?) {
        val pending = viewModel.pendingApk
        viewModel.pendingApk = null
        if (uri == null) return
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runLogged("save APK") {
                    // The picker made the file: with nothing to write in it
                    // (the process was gone meanwhile), it goes, as one a
                    // failed copy leaves does.
                    val files = checkNotNull(pending) { "nothing waiting to be saved" }
                    contentResolver.openOutputStream(uri)?.use { output ->
                        com.hypernova.launcher.data.ApkArchive.write(files, output)
                    }
                }.onFailure {
                    runCatching { android.provider.DocumentsContract.deleteDocument(contentResolver, uri) }
                }
            }
            val message = when {
                result.isFailure -> R.string.apk_save_failed
                // Split apps: the base and every split, in one archive.
                pending != null && com.hypernova.launcher.data.ApkArchive.isArchive(pending) -> R.string.apks_saved
                else -> R.string.apk_saved
            }
            Toast.makeText(this@LauncherActivity, message, Toast.LENGTH_SHORT).show()
        }
    }

    // Desktop previews overlay (DESKTOP_PREVIEWS action). Lazy: costs nothing
    // until the action first runs; views exist only while shown.
    private val desktopPreviews by lazy {
        DesktopPreviewsOverlay(this, binding.root, object : DesktopPreviewsOverlay.Host {
            override fun pageCount(): Int = workspaceAdapter.realPageCount
            // The pager's page, which a page put in before it has just moved
            // along; the state's catches up a moment later.
            override fun currentPage(): Int = pageInView()
            override fun defaultPage(): Int = viewModel.state.value.model.defaultPage
            override fun grid(): Pair<Int, Int> =
                viewModel.state.value.prefs.let { it.gridCols to it.gridRows }
            override fun shownItems(): List<LauncherItem> {
                val state = viewModel.state.value
                return WorkspaceGeometry.fitted(state.model, state.prefs.gridCols, state.prefs.gridRows).items
                    .filter { it.container == ContainerType.WORKSPACE }
            }
            override fun thumbIcon(item: LauncherItem, onLate: () -> Unit) = thumbnailIcon(item, onLate)
            override fun closed() {
                thumbFolderIcons.clear()
                thumbFolderSession++
            }
            override fun accentColor(): Int =
                ThemeEngine.accentColor(this@LauncherActivity, viewModel.state.value.prefs.accentColor)
            override fun jumpToPage(page: Int) {
                binding.workspacePager.setCurrentItem(
                    workspaceAdapter.centerPosition(page), Animations.scrollPages(viewModel.state.value.prefs)
                )
            }
            // Lock layout refuses here as it does in edit mode.
            override fun addPage() {
                if (com.hypernova.launcher.ui.DesktopLock.refused(this@LauncherActivity, viewModel)) return
                viewModel.addPage()
                refreshPreviewsSoon()
            }
            override fun insertPage(at: Int): Boolean {
                if (com.hypernova.launcher.ui.DesktopLock.refused(this@LauncherActivity, viewModel)) return false
                val pages = workspaceAdapter.realPageCount
                if (pages >= LauncherRepository.MAX_PAGES) return false
                val inView = pageInView()
                viewModel.insertPage(at)
                // A page in before the one in view, or in its place, moves
                // that page along: the pager goes with it once the new count
                // lands, rather than staying on the new empty page.
                val follow = com.hypernova.launcher.data.PageInsertion.pageInViewAfter(inView, at.coerceIn(0, pages))
                if (follow != inView) pendingPageAfterRemoval = PageAfterRemoval(pages + 1, follow)
                refreshPreviewsSoon()
                return true
            }
            override fun removePage(page: Int) {
                if (com.hypernova.launcher.ui.DesktopLock.refused(this@LauncherActivity, viewModel)) return
                if (viewModel.workspaceItems(page).isEmpty()) {
                    viewModel.removePage(page)
                } else {
                    removePageWithUndo(page, onUndo = ::refreshPreviewsSoon)
                }
                refreshPreviewsSoon()
            }
            override fun movePage(from: Int, to: Int): Boolean {
                if (com.hypernova.launcher.ui.DesktopLock.refused(this@LauncherActivity, viewModel)) return false
                viewModel.movePage(from, to)
                refreshPreviewsSoon()
                return true
            }
            override fun setDefaultPage(page: Int) {
                if (com.hypernova.launcher.ui.DesktopLock.refused(this@LauncherActivity, viewModel)) return
                viewModel.setDefaultPage(page)
                refreshPreviewsSoon()
            }
        })
    }

    // Page ops round-trip through DataStore; rebuild once the model lands.
    // The previews follow the model once the change lands (observeState),
    // not a fixed 200 ms later, which a slow write missed and a fast one
    // waited out (B36). Asked for here; done when the new pages arrive.
    private var previewsStale = false

    private fun refreshPreviewsSoon() {
        previewsStale = true
    }

    // This start's count (#104), until it has drawn its layout.
    private var unfinishedStart: StartCounter? = null

    // Whether the clear waits on the first frame of the bound layout.
    private var finishStartScheduled = false

    // A start that drew, or that was covered before it could (the screen
    // turned off, an app opened over it) and so did not fail.
    private fun finishStart() {
        unfinishedStart?.clear()
        unfinishedStart = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Counted before anything is laid out; after two starts in a row
        // that never drew, safe mode opens in this one's place, before the
        // view model (and with it the layout) is touched (#104).
        val starts = StartGuard.counter(this)
        if (starts.begin()) {
            SafeModeActivity.open(this)
            finish()
            return
        }
        unfinishedStart = starts
        liveLaunchers.removeAll { it.get() == null }
        liveLaunchers += java.lang.ref.WeakReference(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        viewModel.onDisplayDensity(resources.displayMetrics.densityDpi)
        appliedAccent = viewModel.state.value.prefs.accentColor
        ThemeEngine.applyAccent(this, appliedAccent)
        appliedPureBlack = com.hypernova.launcher.ui.theme.PureBlack.applyTo(this, viewModel.state.value.prefs)
        binding = ActivityLauncherBinding.inflate(layoutInflater)
        setContentView(binding.root)
        keptPlace = savedInstanceState?.let { saved ->
            val bundled = KeepPlace.read(
                KEEP_PLACE_TOKEN,
                { key -> if (saved.containsKey(key)) saved.getInt(key) else null },
                saved::getString
            ) ?: return@let null
            // The place as it changed after this state was saved, if it did.
            val save = saved.getInt(KeepPlace.KEY_SAVE, 0)
            if (rewrittenPlaces.containsKey(save)) rewrittenPlaces.remove(save) else bundled
        }
        lifecycleScope.launch {
            viewModel.saveFailed.collect {
                Toast.makeText(this@LauncherActivity, R.string.save_failed, Toast.LENGTH_LONG).show()
            }
        }
        rememberConfiguration(resources.configuration)
        setUpEdgeToEdge()
        // A theme flip, or new system colors, recreates this activity with no
        // pref changing; by now its colors are the new ones.
        viewModel.refreshThemedIcons()

        widgets = WidgetController(this, binding, viewModel, host = this)
        // A shortcut screen's drop cell kept across a process death (B137).
        shortcutPlacer.restorePending()

        // Without this, back falls through to the system's task-root handling,
        // which re-delivers a home intent - a full onNewIntent reset just to
        // close the drawer. A launcher always consumes back itself.
        onBackPressedDispatcher.addCallback(this) {
            when {
                // Guest mode (#133): Back opens and closes nothing.
                guestShowing -> Unit
                // A long-press menu first: it is not focusable, so back
                // reaches here, and closing the drawer under it left the
                // menu floating over the home screen.
                drag.activeItemPopup?.isShowing == true -> drag.activeItemPopup?.dismiss()
                // A widget's resize frame next: it sits on the page, under
                // whatever else is open.
                widgets.activeResizeFrame != null -> widgets.dismissResizeFrame()
                ::editMode.isInitialized && editMode.isOpen -> editMode.exit()
                desktopPreviews.isShowing -> desktopPreviews.dismiss()
                ::search.isInitialized && search.isOpen -> search.hide()
                // Feed before drawer: the pane overlays the workspace, so back
                // must close it before it can ever reach the (hidden) drawer.
                ::feed.isInitialized && feed.isOpen -> feed.close()
                // A query typed in the drawer goes first: the full list
                // comes back, and the next Back closes the drawer.
                ::drawer.isInitialized && drawer.isExpanded -> if (!drawer.clearQuery()) drawer.hide()
                // The list-style home's edit mode (#134), with nothing over it.
                binding.listHome.isEditing -> binding.listHome.exitEdit()
                // A Mosaic category opened: back to the cards.
                binding.listHome.isExpanded -> binding.listHome.collapse()
                // Nothing left to close: the Back button's own action, if
                // one is bound (#59). Always this callback, never the
                // system's, so a predictive back on Android 13+ ends here too.
                else -> runBackButtonAction()
            }
        }

        setupWorkspace()
        setupListHome()
        setupDrawer()
        setupSearch()
        setupFeed()
        setupDock()
        drag = LiveDragController(binding, viewModel, host = this, drops = workspaceDrops)
        setupEditMode()
        observeState()
        observeGuestMode()
        maybeShowOnboarding()
        // Settings' Add card > Widget can start the launcher, when it isn't
        // running (not the home app yet): the hand-off was then lost (B136).
        // Once the layout is in, as a re-delivered intent would find it.
        lifecycleScope.launch {
            viewModel.state.first { it.loaded }
            handleAddFeedWidget(intent) || handleSearchBarWidgetPick(intent)
        }
        widgets.adoptRestoredIdsAndSweep()
        observeBadges()
        restoreDockPage()

        // Wallpaper-derived palettes go stale without any prefs emission, so
        // re-resolve and re-apply the styled chrome when the wallpaper changes.
        WallpaperManager.getInstance(this).addOnColorsChangedListener(
            wallpaperColorsListener, android.os.Handler(mainLooper)
        )

        // Registered for the activity's whole lifetime rather than between
        // onStart and onStop: the broadcast races onStop when the screen turns
        // off on the launcher itself, and a lock made from inside a launched
        // app has to reach this too.
        androidx.core.content.ContextCompat.registerReceiver(
            this, screenOffReceiver,
            android.content.IntentFilter(Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    // Short-and-wide window. Read from the live configuration rather than
    // cached, so a rotation handled in place is reflected immediately.
    private val isLandscape: Boolean
        get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    override fun landscape(): Boolean = isLandscape

    override fun sideDockColumn(prefs: LauncherPrefs): Int = sideDockColumnPx(prefs)

    // Dark mode, font size, language and accent changes rebuild the activity:
    // where it stands goes into the saved state, to come back to (#106). A
    // place still waiting to be put back is the one kept.
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val place = placeToSave() ?: return
        for ((key, value) in place.entries(KEEP_PLACE_TOKEN)) {
            when (value) {
                is Int -> outState.putInt(key, value)
                is String -> outState.putString(key, value)
            }
        }
        // This state is saved as the launcher stops, and not again until it
        // stops once more: a later change has to be noted apart from it.
        forgetRewrittenPlace()
        val save = ++keepPlaceSaves
        savedPlaceSave = save
        outState.putInt(KeepPlace.KEY_SAVE, save)
    }

    // The place to save: one still waiting to be put back, on the page the
    // pager shows when a reset to home moved it, else the place as it is.
    private fun placeToSave(): KeepPlace? {
        if (!::binding.isInitialized || !::workspaceAdapter.isInitialized) return null
        return keptPlace?.let { if (it.page == null) it.copy(page = shownRealPage()) else it } ?: currentPlace()
    }

    private fun shownRealPage(): Int = workspaceAdapter.realPage(binding.workspacePager.currentItem)
        .coerceIn(0, (workspaceAdapter.realPageCount - 1).coerceAtLeast(0))

    private fun currentPlace(): KeepPlace {
        val folder = openFolder?.takeIf { it.window === activeFolderPopup && it.window.isShowing }
        return KeepPlace(
            page = shownRealPage(),
            drawer = if (::drawer.isInitialized) drawer.keptPlace() else null,
            homeFolder = folder?.itemId,
            drawerFolder = folder?.groupId
        )
    }

    // A reset to home while the launcher is stopped behind an app (the
    // screen going off) changes the place after its state was saved, and
    // that state can't be saved again: the place as it is now is noted for
    // a recreate to read instead, so a theme change doesn't bring back a
    // folder, page or drawer place that reset had closed.
    private fun rewriteSavedPlace() {
        val save = savedPlaceSave ?: return
        rewrittenPlaces[save] = placeToSave() ?: return
    }

    private fun forgetRewrittenPlace() {
        savedPlaceSave?.let { rewrittenPlaces.remove(it) }
        savedPlaceSave = null
    }

    // Back where the recreate found the launcher (#106), once the first
    // layout and its icons are bound: the page first, then, once that page
    // has laid out (a home folder opens from its icon), the drawer and a
    // folder, at once and with no slide.
    // A reset to home before then trims it to what that reset keeps
    // (keptThrough), so each step reads it afresh.
    private fun restoreKeptPlace() {
        if (keptPlace == null || keptPlaceScheduled) return
        keptPlaceScheduled = true
        binding.root.post {
            val place = keptPlace ?: return@post
            val page = place.page
            if (page != null && page in 0 until workspaceAdapter.realPageCount) {
                binding.workspacePager.setCurrentItem(workspaceAdapter.centerPosition(page), false)
                viewModel.setCurrentPage(page)
                binding.pageIndicator.onPageScrolled(page, 0f)
                updateWallpaperOffset(page.toFloat())
            }
            binding.root.doOnPreDraw {
                binding.root.post {
                    val left = keptPlace ?: return@post
                    keptPlace = null
                    reopenKeptPlace(left)
                }
            }
            binding.root.invalidate()
        }
    }

    private fun reopenKeptPlace(place: KeepPlace) {
        place.drawer?.let {
            animateWallpaperZoom(1f)
            drawer.reopen(it)
        }
        place.homeFolder?.let { id ->
            val folder = viewModel.state.value.model.items
                .firstOrNull { it.id == id && it.itemType == ItemType.FOLDER } ?: return@let
            showFolderPopup(shownItemView(binding.root, id) ?: binding.workspacePager, folder)
        }
        place.drawerFolder?.let { id ->
            viewModel.drawerFolderGroups().firstOrNull { it.id == id }
                ?.let { showDrawerFolderPopup(binding.workspacePager, it, viewModel.drawerFolderApps(it)) }
        }
    }

    // The home or dock icon bound to an item, if it is showing.
    private fun shownItemView(root: View, itemId: String): View? = when {
        root.getTag(R.id.tag_item_id) == itemId && root.isShown -> root
        root is ViewGroup ->
            (0 until root.childCount).firstNotNullOfOrNull { shownItemView(root.getChildAt(it), itemId) }
        else -> null
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val moved = newConfig.orientation != lastConfigOrientation ||
            newConfig.screenWidthDp != lastConfigWidthDp ||
            newConfig.screenHeightDp != lastConfigHeightDp
        rememberConfiguration(newConfig)
        if (!moved) return
        relayoutForConfiguration()
    }

    private fun rememberConfiguration(config: Configuration) {
        lastConfigOrientation = config.orientation
        lastConfigWidthDp = config.screenWidthDp
        lastConfigHeightDp = config.screenHeightDp
    }

    // A rotation (or a multi-window resize) with the activity kept alive.
    // Everything below is either measured in pixels against the old window or
    // anchored to a view that has just moved, so it is torn down and rebuilt
    // rather than left pointing at the previous geometry.
    private fun relayoutForConfiguration() {
        // A choice menu is a popup placed against the old window too.
        com.hypernova.launcher.ui.ChoiceMenu.dismissCurrent()
        // Overlays positioned against the old window. A PopupWindow does not
        // reposition itself, and a resize frame's span limits were worked out
        // in the old cells.
        homeMenuDialog?.dismiss()
        homeMenuDialog = null
        drag.activeItemPopup?.dismiss()
        drag.activeItemPopup = null
        activeFolderPopup?.dismiss()
        activeFolderPopup = null
        widgets.dismissResizeFrame()
        widgets.dismissWidgetPopup()
        if (desktopPreviews.isShowing) desktopPreviews.dismiss()
        // Edit mode's page zoom, sheet height and chip row were all worked
        // out for the old window; left open, the page sat off-centre under
        // a sheet covering half a landscape screen.
        if (::editMode.isInitialized && editMode.isOpen) editMode.exit()
        // A drag in flight holds cell arithmetic from the old grid; the
        // preview offsets it applied are cleared with it.
        workspaceDrops.cancelReorderPreview(animate = false)

        // Cached pixel geometry, and every guard that would otherwise skip
        // the re-apply because the prefs themselves did not change.
        dockHeightPx = 0
        dockSlotWidthPx = 0
        appliedDockChrome = null
        renderedDock = null
        appliedSystemChrome = null
        widgets.clearReportedSizes()

        val state = viewModel.state.value
        applySystemChrome(state.prefs)
        applyWindowInsets()
        renderDock(state)
        // Icons are placed from normalized coordinates read off the live
        // canvas, and widgets from cell sizes; both change with the window.
        workspaceAdapter.invalidateAll()
        if (::drawer.isInitialized) drawer.onWindowResized()
        if (::search.isInitialized) search.onWindowResized()
        // The feed's Suggested shortcuts strip asks for pills by the
        // window's width: an open feed looks them up again for the new one.
        if (::feed.isInitialized && feed.isOpen) feed.rebindCards()
        // The wallpaper's scroll step is per-page across the new width.
        lastWallpaperPages = -1
        binding.workspacePager.post {
            updateWallpaperOffset(binding.workspacePager.currentItem.toFloat())
        }
    }

    private fun observeBadges() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                HypernovaNotificationListener.badgeState.collect { badges ->
                    val previous = renderedBadges
                    // Recorded even with badges off, so switching them on
                    // diffs against what is really on screen rather than
                    // against nothing.
                    renderedBadges = badges
                    // A StateFlow replays its value to every new collector,
                    // and this one is re-collected on every onStart: without
                    // this, every return to the home screen tore the whole
                    // workspace down and re-inflated it, during the
                    // return-home animation.
                    if (previous == badges) return@collect
                    val prefs = viewModel.state.value.prefs
                    val labels = com.hypernova.launcher.ui.NotificationLabels.on(prefs)
                    if (!prefs.badges && !labels) return@collect
                    val changed = BadgeDiff.changedKeys(previous?.counts.orEmpty(), badges.counts).toMutableSet()
                    // One chat read as another gets a message: the app's
                    // count is the same, its shortcuts' aren't (#388).
                    BadgeDiff.changedKeys(previous?.shortcutCounts.orEmpty(), badges.shortcutCounts)
                        .mapTo(changed) { it.appKey }
                    // A new notification can change a Dynamic badge's
                    // picture without changing its count.
                    // And the label's text, when the labels show it.
                    if (labels || BadgeStyle.effective(prefs) == BadgeStyle.DYNAMIC) {
                        changed += BadgeDiff.changedValues(previous?.faces.orEmpty(), badges.faces)
                        BadgeDiff.changedValues(previous?.shortcutFaces.orEmpty(), badges.shortcutFaces)
                            .mapTo(changed) { it.appKey }
                    }
                    if (changed.isEmpty()) return@collect
                    applyBadgeChanges(changed)
                }
            }
        }
    }

    // Redraw only what these apps' badges are actually on. "changed" holds the
    // listener's "$userHash/$packageName" keys, which is also how withBadge
    // looks a count up.
    private fun applyBadgeChanges(changed: Set<String>) {
        val prefs = viewModel.state.value.prefs

        fun carries(item: LauncherItem): Boolean {
            val pkg = item.packageName ?: return false
            // Per-app badge filter: an item excluded there never shows one,
            // so its count moving changes nothing on screen.
            // Notification text in labels follows every app.
            if (prefs.badges && !com.hypernova.launcher.ui.NotificationLabels.on(prefs) &&
                prefs.badgeApps.isNotEmpty() &&
                "${item.userSerial}/$pkg/${item.className.orEmpty()}" !in prefs.badgeApps
            ) {
                return false
            }
            val user = viewModel.appCatalog().userForSerial(item.userSerial) ?: Process.myUserHandle()
            return "${user.hashCode()}/$pkg" in changed
        }

        // A folder sums its members' counts, so a member changing is the
        // folder changing - but only while folder badges are on.
        fun affected(item: LauncherItem): Boolean =
            if (item.itemType == ItemType.FOLDER) {
                prefs.folderBadges && viewModel.folderLeaves(item.id).any(::carries)
            } else {
                carries(item)
            }

        // Redrawn in place: the icon's view stays, with a press on it.
        val pages = binding.workspacePager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView
        if (pages != null) {
            workspaceAdapter.redrawItemsWith(pages, ::affected, ::redrawItemView)
        } else {
            workspaceAdapter.invalidatePagesWith(::affected)
        }
        val dockHits = viewModel.dockItems().filter(::affected)
        if (dockHits.isNotEmpty() && !redrawDockItems(dockHits)) {
            renderDock(viewModel.state.value, force = true)
        }
        drawer.onBadgeChanged()
        activeFolderAdapter?.refreshIcons()
    }

    // Phase 8 first-run gate. GRANDFATHERING: existing users must never see
    // the wizard - an install that already has layout items or has been
    // through the old home prompt predates onboarding, so onboarding_done is
    // written silently and control falls through to the normal home-role
    // prompt. Items the wizard planted itself as it opened don't count. Until
    // the wizard finishes or is skipped (both write the flag), this re-checks
    // on every launcher create, so pressing Home mid-wizard isn't a trap: it
    // simply re-opens next launch.
    private fun maybeShowOnboarding() {
        if (startedAsHome()) {
            // The first run that just made this the home app finishes from
            // here, rather than this opening a second; the launcher it was
            // opened over goes once its writes are in.
            val handover = com.hypernova.launcher.onboarding.OnboardingHomeHandover
            if (handover.finishForHome(this, ::closeOtherLaunchers)) return
            closeOtherLaunchers()
        }
        lifecycleScope.launch {
            if (!viewModel.onboardingDone()) {
                val predates = viewModel.hasModelItems() && !viewModel.defaultLayoutSeeded()
                if (predates || viewModel.homePromptShown()) {
                    viewModel.markOnboardingDone()
                } else {
                    startActivity(
                        Intent(this@LauncherActivity, com.hypernova.launcher.onboarding.OnboardingActivity::class.java)
                    )
                    return@launch
                }
            }
            maybePromptDefaultHome()
        }
    }

    private fun startedAsHome(): Boolean = intent?.hasCategory(Intent.CATEGORY_HOME) == true

    // Opened from another launcher's icon, this runs in an ordinary task;
    // once it becomes the home app, the system starts the home screen in a
    // task of its own, and the first copy stayed alive behind it, with its
    // own view model, for as long as the process lived. The home copy closes
    // it as it starts.
    private fun closeOtherLaunchers() {
        liveLaunchers.mapNotNull { it.get() }
            .filter { it !== this && !it.isFinishing && !it.startedAsHome() }
            .forEach { it.finishAndRemoveTask() }
    }

    private fun maybePromptDefaultHome() {
        if (!HomeRole.isNeeded(this)) return
        val request = HomeRole.requestIntent(this) ?: return
        lifecycleScope.launch {
            // The onboarding wizard owns the ROLE_HOME ask until it completes;
            // finishing or skipping it writes homePromptShown too, so this
            // prompt can never double-ask afterwards.
            if (!viewModel.onboardingDone()) return@launch
            if (viewModel.homePromptShown()) return@launch
            viewModel.markHomePromptShown()
            runLogged("ask for the home role") { requestHomeRoleLauncher.launch(request) }
        }
    }

    private val wallpaperColorsListener =
        WallpaperManager.OnColorsChangedListener { _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                com.hypernova.launcher.ui.theme.Styles.onWallpaperChanged()
                com.hypernova.launcher.widget.WidgetColors.invalidate()
                // A Wallpaper palette's themed icons: nothing recreates the
                // activity for that one.
                viewModel.refreshThemedIcons()
                // Based-on-wallpaper status icons; the guard skips it when
                // their colour stays.
                applySystemChrome(viewModel.state.value.prefs)
                appliedDockChrome = null
                // Palette-derived colors moved under everything the dock
                // draws, and none of that is in its signature.
                renderedDock = null
                applyDockChrome(viewModel.state.value.prefs)
                if (::drawer.isInitialized) drawer.invalidateStyle()
                if (::search.isInitialized) search.invalidateStyle()
                if (::feed.isInitialized) feed.invalidateStyle()
                workspaceAdapter.invalidateAll()
            }
        }

    override fun onDestroy() {
        // Its static reference would otherwise hold this activity (B70).
        com.hypernova.launcher.ui.ChoiceMenu.dismissCurrent()
        // A pause before opening (#123) goes quietly: it reset nothing.
        launchPause?.close()
        launchPause = null
        // Sheets open over this screen go with it, not leak (B126).
        com.hypernova.launcher.ui.OpenDialogs.dismissAll(this)
        liveLaunchers.removeAll { it.get() == null || it.get() === this }
        // A recreate reads it once this is gone; any other end leaves no one to.
        if (!isChangingConfigurations) forgetRewrittenPlace()
        // A recreate (a theme flip, an accent change) can come with the feed
        // showing; its media and calendar listeners are registered with the
        // system and would keep this activity alive for good.
        if (::feed.isInitialized) feed.release()
        // The drawer's cards (its media listener) likewise.
        if (::drawer.isInitialized) drawer.releaseCards()
        WallpaperManager.getInstance(this).removeOnColorsChangedListener(wallpaperColorsListener)
        runCatching { unregisterReceiver(screenOffReceiver) }
        // It takes itself off once the dock has settled; a destroy can come
        // first, and the window it is on may be handed to the next instance.
        if (::binding.isInitialized) binding.root.viewTreeObserver.removeOnPreDrawListener(dockChromeWatch)
        super.onDestroy()
    }

    // Refreshes dynamic calendar icons when the day rolls over while the
    // launcher is visible; a no-op for packs without calendar icons. The
    // minute's tick turns pack clock icons' hands (#82), only while the
    // launcher is started, as this listens.
    private val dateChangeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            if (intent.action != Intent.ACTION_TIME_TICK) redrawForNewDay()
            redrawClockIcons()
        }
    }

    // Pack clock icons (#82) drawn for an earlier minute redrawn where they
    // show: home, dock, folders holding one, the drawer, an open folder.
    // Nothing happens without a clock pack, or when no clock was drawn.
    private fun redrawClockIcons() {
        val catalog = viewModel.appCatalog()
        if (!catalog.onMinuteChanged()) return

        fun clock(item: LauncherItem): Boolean =
            item.itemType != ItemType.WIDGET && catalog.showsClock(item.packageName, item.className)

        fun affected(item: LauncherItem): Boolean =
            if (item.itemType == ItemType.FOLDER) viewModel.folderLeaves(item.id).any(::clock) else clock(item)

        val pages = binding.workspacePager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView
        if (pages != null) {
            workspaceAdapter.redrawItemsWith(pages, ::affected, ::redrawItemView)
        } else {
            workspaceAdapter.invalidatePagesWith(::affected)
        }
        val dockHits = viewModel.dockItems().filter(::affected)
        if (dockHits.isNotEmpty() && !redrawDockItems(dockHits)) {
            renderDock(viewModel.state.value, force = true)
        }
        if (::drawer.isInitialized) drawer.onBadgeChanged()
        // An open folder card binds its icons on the main thread, where a
        // clock member's new minute would render: its clocks render on the
        // icon thread first, and the card rebinds once they're in.
        val folder = activeFolderAdapter ?: return
        val clocks = folder.members.filter(::clock).mapNotNull { member ->
            member.toLaunchableApp()?.let { it to member.appEdit }
        }
        com.hypernova.launcher.data.IconThread.renderAll(catalog, clocks) {
            if (activeFolderAdapter === folder) folder.refreshIcons()
        }
    }

    // The day the calendar icons were drawn for. The receiver only listens
    // while the launcher is started, and midnight usually passes with the
    // screen off, so onStart catches up when this has fallen behind.
    private var iconsDrawnFor: java.time.LocalDate = java.time.LocalDate.now()

    private fun redrawForNewDay() {
        iconsDrawnFor = java.time.LocalDate.now()
        // The date buttons first: they show the date whether or not any
        // icon does, and no window change comes while home stays in view.
        binding.desktopSearchBar.refreshDate()
        if (::drawer.isInitialized) drawer.refreshDate()
        // Only date icons change with the day. Without any, there is
        // nothing to redraw: this rebound every page on the morning's first
        // return home.
        if (!viewModel.appCatalog().onDayChanged()) return
        workspaceAdapter.invalidateAll()
        // onDayChanged evicts the calendar icons without touching the
        // prefs, the model or the icon generation, so the dock's
        // signature is unmoved and it has to be told.
        renderDock(viewModel.state.value, force = true)
        drawer.notifyContentChanged()
    }

    // Screen off: close everything over the home screen, so unlocking lands on
    // the home screen rather than on whatever was open when the screen went
    // dark, as Launcher3 does. The page stays where it was (#317), unless
    // Return to default page is on.
    private val screenOffReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            privateSpaceCard.cancelPending()
            val keepPage = !viewModel.state.value.prefs.homeReturnToDefaultPage
            resetToHome(animate = false, keepDrawer = drawerKeptBehindLaunch, keepPage = keepPage)
            if (drawerKeptBehindLaunch && ::drawer.isInitialized) drawer.resetPosition()
            // The drawer's reset counts too (#106).
            rewriteSavedPlace()
        }
    }

    // ACTION_BATTERY_CHANGED, while started: the device status widgets redrawn.
    private val batteryStatusReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            com.hypernova.launcher.widget.DeviceStatusWidget.refresh(context)
        }
    }

    // E-ink mode: the volume keys turn pages, as an e-reader's buttons do:
    // down for the next home page (or the drawer a screen on), up for the
    // last. Only while home or the drawer is all that shows; elsewhere, and
    // with the mode off, they change the volume as ever.
    private var volumeTurned = false

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val forward = when (keyCode) {
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> true
            android.view.KeyEvent.KEYCODE_VOLUME_UP -> false
            else -> return super.onKeyDown(keyCode, event)
        }
        if (!LauncherModes.eink(viewModel.state.value.prefs) || !turnPage(forward)) {
            return super.onKeyDown(keyCode, event)
        }
        volumeTurned = true
        return true
    }

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val volume = keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP
        if (volume && volumeTurned) {
            volumeTurned = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    // A page on or back, with no slide; false where there is nothing to turn.
    private fun turnPage(forward: Boolean): Boolean {
        if (!::drawer.isInitialized) return false
        if (drawer.isVisible) {
            if (drawer.isClosing || search.isOpen) return false
            drawer.turnPage(forward)
            return true
        }
        val homeClear = !search.isOpen && !feed.isOpen && !desktopPreviews.isShowing &&
            activeFolderPopup == null && drag.activeItemPopup == null && homeMenuDialog == null &&
            !(::editMode.isInitialized && editMode.isOpen)
        // One page: nothing to turn, so the keys keep the volume.
        if (!homeClear || workspaceAdapter.realPageCount <= 1) return false
        val pager = binding.workspacePager
        val last = (pager.adapter?.itemCount ?: 1) - 1
        pager.setCurrentItem((pager.currentItem + if (forward) 1 else -1).coerceIn(0, last), false)
        return true
    }

    override fun onStart() {
        super.onStart()
        // Started without a recreate: the saved place's rewrite is not needed.
        forgetRewrittenPlace()
        MainStallWatch.start()
        startedSinceResume = true
        widgets.startListening()
        // Device status widgets follow the battery while the home screen is
        // up, and show what is current as it comes up.
        com.hypernova.launcher.widget.DeviceStatusWidget.refresh(this)
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this, batteryStatusReceiver, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this, dateChangeReceiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        if (java.time.LocalDate.now() != iconsDrawnFor) redrawForNewDay()
        // Clocks drawn before the launcher was left show the time it was.
        redrawClockIcons()
        glance.start()
        // Turned over while away: the side dock stands at the new bottom edge.
        sideDockRotation = displayRotation()
        getSystemService(android.hardware.display.DisplayManager::class.java)
            ?.registerDisplayListener(sideDockWatch, null)
        viewModel.state.value.takeIf { it.iconsReady }?.let { renderDock(it) }
        relockHiddenApps()
        // A listener with access but no connection a while after start is
        // one the system dropped: no badge would ever come (#344).
        if (viewModel.state.value.prefs.badges) {
            binding.root.postDelayed({
                HypernovaNotificationListener.rebindIfDropped(applicationContext)
            }, LISTENER_REBIND_CHECK_MS)
        }
    }

    // Back from the background with Require unlock to show hidden apps on
    // (#117): the unlock has ended, so what showed hidden apps goes (the
    // All tab's peek, the Hide apps list) and search runs its query again
    // without them.
    private fun relockHiddenApps() {
        if (hiddenGate.mayShow()) return
        if (::drawer.isInitialized && drawer.hiddenAppsShown) drawer.toggleHiddenApps()
        hiddenAppsChecklist?.takeIf { it.isShowing }?.dismiss()
        if (::search.isInitialized && viewModel.state.value.prefs.searchHiddenApps) search.refresh()
    }

    // Guest mode (#133) follows its store: its screen goes up over the home
    // screen while it is on, with the picked apps as they are installed
    // now, and comes down when it ends. Collected from creation, so a start
    // in guest mode covers the home screen before its first frame; its
    // icons are drawn again once the catalog is set up (iconsReady).
    private fun observeGuestMode() {
        lifecycleScope.launch {
            combine(
                guestStore.state,
                viewModel.state.map { (it.loaded && it.iconsReady) to it.apps }.distinctUntilChanged()
            ) { guest, (loaded, apps) ->
                if (!guest.active) null else loaded to com.hypernova.launcher.data.GuestMode.shown(apps, guest.apps, packageName)
            }.distinctUntilChanged().collect { shown ->
                if (shown == null) {
                    guestScreen?.hide()
                } else {
                    showGuestScreen(shown.second, loading = !shown.first)
                }
            }
        }
    }

    private fun showGuestScreen(apps: List<LaunchableApp>, loading: Boolean) {
        val screen = guestScreen ?: com.hypernova.launcher.ui.GuestModeScreen(
            this, binding.root,
            object : com.hypernova.launcher.ui.GuestModeScreen.Host {
                override fun iconFor(app: LaunchableApp) = viewModel.appCatalog().iconFor(app)
                override fun launch(app: LaunchableApp, anchor: View) = launchApp(app, anchor)
                override fun requestExit() = exitGuestMode()
            }
        ).also { guestScreen = it }
        // Going up: whatever stands over the home screen closes first, a
        // drag in flight included, so nothing is left open under it.
        if (!screen.isShowing) {
            com.hypernova.launcher.ui.OpenDialogs.dismissAll(this)
            drag.cancel()
            resetToHome(animate = false, keepDrawer = false, keepPage = true)
        }
        screen.show(apps, loading)
    }

    // The Start guest mode action: on when there is a screen lock to leave
    // it with and a picked app to show, else a toast says what is missing.
    private fun startGuestMode() {
        val shown = com.hypernova.launcher.data.GuestMode.shown(
            viewModel.state.value.apps, guestStore.state.value.apps, packageName
        )
        val check = com.hypernova.launcher.data.GuestMode.canStart(
            com.hypernova.launcher.ui.HiddenAppsGate.deviceSecure(this), shown.size
        )
        when (check) {
            com.hypernova.launcher.data.GuestMode.Start.NO_SCREEN_LOCK ->
                Toast.makeText(this, R.string.guest_mode_no_screen_lock, Toast.LENGTH_LONG).show()
            com.hypernova.launcher.data.GuestMode.Start.NO_APPS ->
                Toast.makeText(this, R.string.guest_mode_pick_in_settings, Toast.LENGTH_LONG).show()
            com.hypernova.launcher.data.GuestMode.Start.OK -> {
                guestStore.setActive(true)
                Toast.makeText(this, R.string.guest_mode_started, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Exit guest mode, or a long-press on an empty spot: the phone's screen
    // lock first, through the same confirm screen as the hidden apps (#117).
    private fun exitGuestMode() {
        hiddenGate.confirm(R.string.guest_mode_exit, R.string.guest_mode_exit_message) {
            guestStore.setActive(false)
            Toast.makeText(this, R.string.guest_mode_ended, Toast.LENGTH_SHORT).show()
        }
    }

    // List-style home (#134): the list's taps, letters and edits. Its
    // favourites are kept in the style settings, so they go in backups.
    private fun setupListHome() {
        binding.listHome.host = object : com.hypernova.launcher.ui.ListHomeView.Host {
            override fun cachedIcon(app: LaunchableApp) = viewModel.appCatalog().cachedIcon(app)
            override fun renderIcon(app: LaunchableApp, onReady: (android.graphics.drawable.Drawable?) -> Unit) =
                com.hypernova.launcher.data.IconThread.render(viewModel.appCatalog(), app, onReady)
            override fun launch(app: LaunchableApp, anchor: View) = launchApp(app, anchor)
            override fun openDrawerAt(letter: String) {
                animateWallpaperZoom(1f)
                drawer.openAt(letter)
            }
            override fun saveOrder(keys: List<String>) =
                saveListFavourites { com.hypernova.launcher.ui.ListHome.reordered(it, keys) }
            override fun remove(key: String) = saveListFavourites { it - key }
            override fun pickFavourites() = showListFavouritesPicker()
        }
    }

    // The list's own favourites writes still on their way to the store.
    private val listWrites = com.hypernova.launcher.ui.ListHome.Writes()

    // One edit of the favourites. The store's copy changes in one read and
    // write, so quick edits in a row each build on the last; the list's
    // copy is worked out from the edit before, not from the settings in
    // hand, which a write reaches only a moment later.
    private fun saveListFavourites(change: (List<String>) -> List<String>) {
        val stored = com.hypernova.launcher.ui.ListHome.favourites(viewModel.state.value.prefs.styleConfig)
        listWrites.wrote(stored, com.hypernova.launcher.ui.ListHome.cleaned(change(listWrites.base(stored).orEmpty())))
        viewModel.update(com.hypernova.launcher.data.Pref.styleConfig) { prefs ->
            com.hypernova.launcher.ui.ListHome.edited(prefs.styleConfig, change)
        }
    }

    // Add apps: every app the drawer shows, the favourites ticked; new
    // ticks go on the end of the list.
    private fun showListFavouritesPicker() {
        val apps = viewModel.visibleApps()
        if (apps.isEmpty()) return
        val stored = com.hypernova.launcher.ui.ListHome.favourites(viewModel.state.value.prefs.styleConfig)
        val favourite = listWrites.base(stored).orEmpty().toSet()
        val checked = apps.map { com.hypernova.launcher.ui.ListHome.key(it) in favourite }.toBooleanArray()
        val checklist = com.hypernova.launcher.ui.AppChecklist(
            this, apps, checked.copyOf(), viewModel.appCatalog()::iconFor, LaunchableApp::label
        )
        checklist.show(getString(R.string.list_home_picker_title)) { ticks ->
            val changes = apps.indices.filter { ticks[it] != checked[it] }
                .map { com.hypernova.launcher.ui.ListHome.key(apps[it]) to ticks[it] }
            if (changes.isNotEmpty()) {
                saveListFavourites { com.hypernova.launcher.ui.ListHome.withTicks(it, changes) }
            }
        }
    }

    // Set once per run: the favourites seeded the first time List shows.
    private var listHomeSeeded = false

    // Style: List puts the list where the pages stand and hides them, still
    // bound and untouched, with their indicator; Grid puts them back as they
    // were. The first time List shows, its favourites start as the apps on
    // the home page and the dock.
    private fun applyListHome(state: LauncherUiState, bindRows: Boolean) {
        val list = binding.listHome
        if (!com.hypernova.launcher.ui.ListHome.enabled(state.prefs)) {
            if (list.visibility != View.GONE) {
                list.exitEdit()
                list.visibility = View.GONE
                binding.workspacePager.visibility = View.VISIBLE
                binding.pageIndicator.visibility = View.VISIBLE
            }
            return
        }
        if (list.visibility != View.VISIBLE) {
            list.visibility = View.VISIBLE
            binding.workspacePager.visibility = View.INVISIBLE
            binding.pageIndicator.visibility = View.INVISIBLE
        }
        if (!bindRows) return
        if (com.hypernova.launcher.ui.ListHome.mosaic(state.prefs)) {
            bindMosaic(state)
            return
        }
        val config = state.prefs.styleConfig
        val stored = com.hypernova.launcher.ui.ListHome.favourites(config)
        // An edit's favourites while a later edit's are still on their way:
        // the rows already show the later ones.
        if (stored != null && listWrites.stale(stored)) return
        val keys = stored
            ?: com.hypernova.launcher.ui.ListHome.seed(state.model).also { seed ->
                if (!listHomeSeeded) {
                    listHomeSeeded = true
                    listWrites.wrote(null, seed)
                    // Only if none were chosen in the meantime.
                    viewModel.update(com.hypernova.launcher.data.Pref.styleConfig) { prefs ->
                        if (com.hypernova.launcher.ui.ListHome.favourites(prefs.styleConfig) != null) {
                            prefs.styleConfig
                        } else {
                            com.hypernova.launcher.ui.ListHome.favouritesInto(prefs.styleConfig, seed)
                        }
                    }
                }
            }
        list.bind(
            com.hypernova.launcher.ui.ListHome.shown(viewModel.appsForPicking(), keys),
            state.prefs, state.iconGeneration
        )
    }

    // Mosaic's cards: every app the drawer shows, less the launcher itself,
    // grouped off the main thread (the package manager); a newer state's
    // grouping replaces one still under way.
    private var mosaicJob: kotlinx.coroutines.Job? = null

    private fun bindMosaic(state: LauncherUiState) {
        val apps = viewModel.visibleApps().filter { it.packageName != packageName }
        mosaicJob?.cancel()
        mosaicJob = lifecycleScope.launch {
            val groups = withContext(Dispatchers.Default) {
                com.hypernova.launcher.ui.Mosaic.groups(this@LauncherActivity, apps, System.currentTimeMillis())
            }
            binding.listHome.bindMosaic(groups, state.prefs, state.iconGeneration)
        }
    }

    override fun onStop() {
        // The launched app covers the launcher now: its circle can go, and
        // the lifted icon comes back.
        launchPrelude.clear()
        if (::drag.isInitialized) drag.cancel()
        getSystemService(android.hardware.display.DisplayManager::class.java)
            ?.unregisterDisplayListener(sideDockWatch)
        if (!viewModel.state.value.prefs.dockRememberPosition) showMainDockPage(animate = false)
        // A pop-up widget (#129) that opened its app is gone on the way back.
        widgets.dismissWidgetPopup()
        widgets.stopListening()
        runCatching { unregisterReceiver(dateChangeReceiver) }
        runCatching { unregisterReceiver(batteryStatusReceiver) }
        glance.stop()
        MainStallWatch.stop()
        finishStart()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Cleared after onNewIntent, which runs first on the way back in.
        startedSinceResume = false
        // The launcher is what the user is looking at again, so a drawer still
        // open is one they came back to, not one parked behind an app.
        drawerKeptBehindLaunch = false
        reopenDockIfAutoClosed()
        // Greyscale icons' hours (#121): one may have passed while the phone
        // slept, when nothing runs to notice.
        viewModel.recheckGreyIcons()
        // Back from granting an access (notification access, say) with the
        // feed still open: its cards look again.
        if (::feed.isInitialized) feed.refreshSources()
        // Settings > Backup > Scheduled export: written now if one is owed.
        // Nothing else wakes for it, so no alarm or permission is needed.
        appGraph.scheduledExporter.runIfDue()
        // Settings > Home screen > Rotate wallpaper (#126): a new picture if
        // one is owed. Its first use also starts listening for the screen
        // going off, while a rotation is on.
        appGraph.wallpaperRotator.runIfDue()
        // Settings > About > Check for updates: GitHub asked once a day,
        // and only while the user has turned checks on.
        appGraph.updater.runIfDue()
        // An add whose answer was lost: one "Finish adding" prompt (#107).
        // Posted: a screen recreated behind a see-through one (the allow
        // dialog) is resumed and paused at once, with that dialog's answer
        // still to come; only a resume that lasts counts.
        binding.root.post {
            // Guest mode (#133) offers no Finish adding: that edits the home
            // screen. It waits for guest mode to end.
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && !guestStore.state.value.active) {
                widgets.onResumed()
                shortcutPlacer.onResumed()
            }
        }
    }

    override fun onPause() {
        // Home pressed while a circle was still filling, say: that launch is
        // off. One already asked for carries on.
        launchPrelude.cancelPending()
        super.onPause()
    }

    override fun onPostResume() {
        super.onPostResume()
        val startupMs = SystemClock.elapsedRealtime() - launchStartMs
        Log.i("Hypernova", "startup_ms=$startupMs")
        if (!startupRecorded) {
            startupRecorded = true
            ProblemLog.recordStartup(startupMs)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // A finger is down: a page can only be lifted under one (B51).
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> fingerDown = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> fingerDown = false
        }
        // Guest mode's screen (#133) takes every touch: no home gesture,
        // drawer pull or feed swipe reaches what is under it.
        if (guestShowing) return super.dispatchTouchEvent(ev)
        // A press on the page indicator, when it takes touches (#78): the
        // stream is its tap, scrub or long-press. The feed's pull, the
        // sideways home swipes, a double tap and the dock's page flick leave
        // it alone; a swipe up or down from it still runs until it scrubs.
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            indicatorPress = ::binding.isInitialized && pressOnIndicator(ev.rawX, ev.rawY)
        }
        // Ahead of every route below: it has to see each stream's lift.
        if (::binding.isInitialized) pageSwipeGuard.onTouch(ev)
        // A press on the home screen: a home press after it is the user's
        // own, not the close of an unlock prompt that just went (#135).
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) privateSpaceCard.prompt.onHomeTouched()
        if (::pageDrag.isInitialized && pageDrag.isActive) {
            pageDrag.onTouch(ev)
            return true
        }
        if (::drag.isInitialized && drag.routeGesture(ev, window = null)) return true
        // An active drawer pull owns the stream until the finger lifts; it
        // runs before the visibility gate below, which the pull itself trips.
        if (drawerPullActive) return continueDrawerPull(ev)
        // Edit mode offers Resize too: a drag on that frame's edge is the frame's,
        // unless the press is on what edit mode puts over the page.
        val framedInEditMode = ::editMode.isInitialized && editMode.isOpen && !editMode.pressOnChrome(ev)
        if (framedInEditMode && widgets.trackResizeDrag(ev, keepOnPress = true)) return true
        // isVisible, not isExpanded: the sheet leaves EXPANDED the moment a
        // closing swipe starts, and the still-observing gesture detector
        // would read that swipe as the home swipe-down binding.
        if ((::drawer.isInitialized && drawer.isVisible && !drawer.isClosing) ||
            (::search.isInitialized && search.isOpen) ||
            // Edit mode: sheet drags and chip taps must not read as gestures.
            (::editMode.isInitialized && editMode.isOpen) ||
            // Desktop previews: its thumbnails take their own taps and
            // drags; a swipe there pulled the shade or opened the drawer
            // behind them, and a double tap ran the double-tap action.
            desktopPreviews.isShowing
        ) {
            return super.dispatchTouchEvent(ev)
        }
        // The list-style home (#134): its letter strip, its edit mode and a
        // scroll of a long list are its own, read by no home gesture; a
        // swipe past the list's end still opens the drawer or the shade.
        // Not under an open feed, which may only have faded the list: the
        // feed's own swipe to close starts anywhere on it.
        val listTouch = if (::feed.isInitialized && feed.isOpen) {
            com.hypernova.launcher.ui.ListHomeView.Touch.PASS
        } else {
            binding.listHome.onHomeTouch(ev)
        }
        when (listTouch) {
            com.hypernova.launcher.ui.ListHomeView.Touch.OWN -> return super.dispatchTouchEvent(ev)
            com.hypernova.launcher.ui.ListHomeView.Touch.TAKE_OVER -> {
                drawerPullArmed = false
                val cancel = MotionEvent.obtain(ev)
                cancel.action = MotionEvent.ACTION_CANCEL
                gestureDetector.onTouchEvent(cancel)
                if (::feed.isInitialized) feed.onTouch(cancel)
                cancel.recycle()
                return super.dispatchTouchEvent(ev)
            }
            com.hypernova.launcher.ui.ListHomeView.Touch.PASS -> Unit
        }
        // A drag on a widget resize frame's edge is the frame's alone, as a
        // live drag is the drag layer's: nothing below may read it. On the
        // first page the feed would take a rightward one for its pull, and
        // the drawer pull an upward one, each cancelling the frame a few
        // pixels in; a downward one would fire the swipe-down on the lift.
        if (widgets.trackResizeDrag(ev)) return true
        if (::feed.isInitialized) {
            if (!indicatorPress) when (feed.onTouch(ev)) {
                // The feed owns the rest of this stream (edge-swipe drag).
                FeedController.TouchResult.CONSUMED -> return true
                // Takeover moment: cancel the views underneath so the pager
                // and icons drop the gesture, then drive the pane instead.
                FeedController.TouchResult.TAKE_OVER -> {
                    val cancel = MotionEvent.obtain(ev)
                    cancel.action = MotionEvent.ACTION_CANCEL
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    return true
                }
                FeedController.TouchResult.PASS -> Unit
            }
            // An open feed pane handles its own touches; home gestures and
            // dock swipes stay out of it like they do for drawer/search.
            if (feed.isOpen) return super.dispatchTouchEvent(ev)
        }
        if (heldBySwipe(ev)) return true
        // A widget scrolling its own content owns the vertical stream. The
        // detector observes without consuming, so otherwise a drag inside a
        // list widget also read as the home swipe-up/down binding and fired
        // the drawer or the shade the moment the finger lifted.
        if (widgets.trackWidgetScroll(ev)) {
            drawerPullArmed = false
            return super.dispatchTouchEvent(ev)
        }
        // Swipe-up bound to the drawer: once the drag reads as a swipe-up the
        // sheet comes in under the finger instead of on the lift.
        if (trackDrawerPull(ev)) {
            val cancel = MotionEvent.obtain(ev)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            gestureDetector.onTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        // Gestures observe every event without consuming it, so drags, page
        // swipes and icon taps keep working underneath - until a swipe up or
        // down runs mid-stream: the views are cancelled and it takes the rest.
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) gestureDetector.moveSwipesAllowed = !inGestureStrip(ev)
        gestureDetector.onTouchEvent(ev)
        if (indicatorPress && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            gestureDetector.suppressSwipe(up = false, down = false, sideways = true)
        }
        if (gestureDetector.takeSwipedMidStream()) return takeStreamForSwipe(ev)
        // After the views: an icon's swipe that is only decided on the lift
        // (runIconSwipe) has then cancelled the page turn on that same lift.
        val handled = super.dispatchTouchEvent(ev)
        if (!indicatorPress) trackDockSwipe(ev)
        return handled
    }

    // Set on each press for the rest of its stream: it landed on the page
    // indicator while that takes touches (dispatchTouchEvent).
    private var indicatorPress = false

    private fun pressOnIndicator(rawX: Float, rawY: Float): Boolean {
        val indicator = binding.pageIndicator
        // Hidden (the list-style home, #134), it takes no taps.
        if (!indicator.touchEnabled || !indicator.isShown) return false
        val at = IntArray(2)
        indicator.getLocationOnScreen(at)
        return indicator.takesTouchAt(rawX - at[0], rawY - at[1])
    }

    // The page indicator's taps and scrubs (#78), the pager moving as a
    // Jump to page action moves it. A tap takes the short way round with
    // infinite scroll; a scrub follows the finger along the row.
    private fun showIndicatorPage(page: Int, shortWay: Boolean) {
        val pager = binding.workspacePager
        val count = workspaceAdapter.realPageCount
        if (count <= 1 || (::editMode.isInitialized && editMode.isOpen)) return
        val current = pager.currentItem
        val from = workspaceAdapter.realPage(current).coerceAtMost(count - 1)
        val prefs = viewModel.state.value.prefs
        val step = com.hypernova.launcher.ui.PageIndicatorMath.pageStep(
            from, page.coerceIn(0, count - 1), count, shortWay && prefs.infiniteScroll
        )
        if (step == 0) return
        val last = (pager.adapter?.itemCount ?: 1) - 1
        pager.setCurrentItem((current + step).coerceIn(0, last), Animations.scrollPages(prefs))
    }

    private fun setupPageIndicatorTouch() {
        binding.pageIndicator.touchListener = object : PageIndicatorView.TouchListener {
            override fun onPageTapped(page: Int) = showIndicatorPage(page, shortWay = true)

            // A scrub is sideways along the strip: no swipe up or down, and
            // no drawer pull, on its way.
            override fun onScrubStart() {
                gestureDetector.suppressSwipe(up = true, down = true, sideways = true)
                drawerPullArmed = false
            }

            override fun onScrubTo(page: Int) = showIndicatorPage(page, shortWay = false)

            override fun onLongPress() {
                if (!desktopPreviews.isShowing) desktopPreviews.show()
            }

            override fun clearAt(x: Float, y: Float): Boolean = indicatorPressClear(x, y)
        }
    }

    // Whether a press on the page indicator's 48dp strip, off its marks'
    // rows, misses the grid and the dock it reaches over (#78): the
    // indicator comes after both in the layout and would take their bottom
    // row's and top edge's taps. The grid is the current page's canvas,
    // inside the page padding; a dock without a background leaves the
    // padding over its icons to the indicator, which sits in it.
    private fun indicatorPressClear(x: Float, y: Float): Boolean {
        val at = IntArray(2)
        binding.pageIndicator.getLocationOnScreen(at)
        val rawX = at[0] + x.toInt()
        val rawY = at[1] + y.toInt()
        binding.workspacePager.currentWorkspaceCanvas()?.let { canvas ->
            if (canvas.isShown && canvas.screenRect().contains(rawX, rawY)) return false
        }
        val dock = binding.dockBar
        if (dock.isShown) {
            val prefs = viewModel.state.value.prefs
            val rect = dock.screenRect()
            if (sideDockEdge(prefs) == 0 && prefs.dockBgStyle == DockBgStyle.NONE) {
                rect.top += dock.paddingTop + dp(DOCK_SLOT_PADDING_V_DP + DOCK_ITEM_PADDING_V_DP)
            }
            if (rect.contains(rawX, rawY)) return false
        }
        return true
    }

    // The drawer pull's stream, from the move that started it to the lift.
    private fun continueDrawerPull(ev: MotionEvent): Boolean {
        drawerPullVelocity?.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> drawer.pullTo(drawerPullDownY - ev.y)
            MotionEvent.ACTION_UP -> finishDrawerPull(cancelled = false)
            MotionEvent.ACTION_CANCEL -> finishDrawerPull(cancelled = true)
            else -> Unit
        }
        return true
    }

    // A home swipe ran mid-stream: the views under the finger are cancelled
    // and the rest of the stream is held from them (heldBySwipe).
    private fun takeStreamForSwipe(ev: MotionEvent): Boolean {
        swipeOwnsStream = true
        val cancel = MotionEvent.obtain(ev)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        gestureDetector.onTouchEvent(cancel)
        cancel.recycle()
        return true
    }

    // Set while a home swipe that ran mid-stream owns the rest of it.
    private var swipeOwnsStream = false

    // The rest of a stream a home swipe ran in is the swipe's: true to drop
    // the event. A new press also finishes a nearly settled page first.
    private fun heldBySwipe(ev: MotionEvent): Boolean {
        val held = swipeOwnsStream && ev.actionMasked != MotionEvent.ACTION_DOWN
        if (!held || ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            swipeOwnsStream = false
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) finishPageSettleForPress()
        return held
    }

    // A press while a page swipe is still settling: the pager would take it
    // as a new drag, so a tap on an icon as the page came to rest did
    // nothing. Close to rest, the page is put there and the press is a
    // press, as Launcher3 does.
    private fun finishPageSettleForPress() {
        val pager = binding.workspacePager
        val pages = pager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView
        val nearRest = pages != null &&
            pager.scrollState == androidx.viewpager2.widget.ViewPager2.SCROLL_STATE_SETTLING &&
            abs(pages.computeHorizontalScrollOffset() - pager.currentItem * pages.width) <= dp(SETTLE_TAP_THROUGH_DP)
        if (!nearRest) return
        pages.stopScroll()
        pager.setCurrentItem(pager.currentItem, false)
    }

    // A quick horizontal flick across the dock switches dock pages. Observed,
    // never consumed: slower or shorter motion stays a tap/long-press.
    // Arms on a down that could become a swipe-up while the drawer is the
    // swipe-up binding; returns true at the moment the drag qualifies, when
    // the caller cancels the views underneath and the pull takes the stream.
    private fun trackDrawerPull(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawerPullArmed = drawerPullAllowed(ev)
                if (drawerPullArmed) {
                    drawerPullDownX = ev.x
                    drawerPullDownY = ev.y
                    drawerPullVelocity?.recycle()
                    drawerPullVelocity = android.view.VelocityTracker.obtain().also { it.addMovement(ev) }
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> drawerPullArmed = false
            MotionEvent.ACTION_MOVE -> if (drawerPullArmed) {
                drawerPullVelocity?.addMovement(ev)
                val dx = ev.x - drawerPullDownX
                val dy = ev.y - drawerPullDownY
                val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
                if (-dy > slop && -dy > kotlin.math.abs(dx) * DRAWER_PULL_BIAS) {
                    // The second press of a double tap. A bound double-tap
                    // swipe up owns it outright: the pull took it at the
                    // slop, long before the swipe's own distance, so that
                    // gesture could never fire. A bound double tap keeps it
                    // until the finger has gone a swipe's distance, past a
                    // tap's drift.
                    if (gestureDetector.inDoubleTap) {
                        val bindings = GestureDefaults.decode(viewModel.state.value.prefs.gestureBindings)
                        if (bindings[Gesture.DOUBLE_TAP_SWIPE_UP]?.action != GestureAction.NONE) {
                            drawerPullArmed = false
                            return false
                        }
                        if (bindings[Gesture.DOUBLE_TAP]?.action != GestureAction.NONE &&
                            -dy < gestureDetector.minSwipeDistance
                        ) {
                            return false
                        }
                    }
                    drawerPullArmed = false
                    // A long-press may have armed an item drag since the down.
                    if (drag.isArmed || drag.activeItemPopup != null) return false
                    drawerPullActive = true
                    drawer.beginPull()
                    drawer.pullTo(-dy)
                    // The Open App Drawer haptic: one tick as the swipe
                    // takes the drawer.
                    if (viewModel.state.value.prefs.drawerSwipeHaptic) {
                        binding.root.performHapticFeedback(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                android.view.HapticFeedbackConstants.GESTURE_START
                            } else {
                                android.view.HapticFeedbackConstants.VIRTUAL_KEY
                            }
                        )
                    }
                    return true
                }
                if (dy > slop || (kotlin.math.abs(dx) > slop && kotlin.math.abs(dx) > -dy)) {
                    drawerPullArmed = false
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drawerPullArmed = false
                drawerPullVelocity?.recycle()
                drawerPullVelocity = null
            }
            else -> Unit
        }
        return false
    }

    // An icon, folder or widget on the page in view, or a docked item, under
    // a press. Everything else - empty cells, the dock's background, the
    // strip between - is home screen, where a double tap counts.
    private fun pressOnItem(rawX: Float, rawY: Float): Boolean {
        // The page indicator's taps are its own, never a double tap.
        if (pressOnIndicator(rawX, rawY)) return true
        val x = rawX.toInt()
        val y = rawY.toInt()
        binding.workspacePager.currentWorkspaceCanvas()?.let { canvas ->
            for (c in 0 until canvas.childCount) {
                val child = canvas.getChildAt(c)
                if (child is WidgetResizeFrame || !child.isShown || child.getTag(R.id.tag_item_id) == null) continue
                if (child.screenRect().contains(x, y)) return true
            }
        }
        // A name in the list-style home (#134), as an icon on the page.
        if (binding.listHome.pressOnItem(rawX, rawY)) return true
        if (binding.dockBar.isShown) {
            for (i in 0 until binding.dockBar.childCount) {
                val slot = binding.dockBar.getChildAt(i) as? ViewGroup ?: continue
                for (c in 0 until slot.childCount) {
                    val child = slot.getChildAt(c)
                    if (child.getTag(R.id.tag_item_id) != null && child.screenRect().contains(x, y)) return true
                }
            }
        }
        return false
    }

    // A press in the bottom strip where the system always takes a swipe
    // (gesture navigation's home bar); never with button navigation.
    private fun inGestureStrip(ev: MotionEvent): Boolean {
        val inset = ViewCompat.getRootWindowInsets(binding.root)
            ?.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures())?.bottom ?: 0
        return inset > 0 && ev.y >= binding.root.height - inset
    }

    private fun drawerPullAllowed(ev: MotionEvent): Boolean {
        if (!::drawer.isInitialized || (drawer.isVisible && !drawer.isClosing)) return false
        // A press in the system's own gesture strip (gesture navigation's
        // home swipe) is the system's: the pull it started was cancelled a
        // moment later, and the sheet closing again swallowed the Home press
        // that followed.
        if (inGestureStrip(ev)) return false
        if (::feed.isInitialized && feed.isOpen) return false
        if (::search.isInitialized && search.isOpen) return false
        if (::editMode.isInitialized && editMode.isOpen) return false
        if (desktopPreviews.isShowing) return false
        if (drag.isArmed || drag.activeItemPopup != null) return false
        return GestureDefaults.swipeUpOpensDrawer(viewModel.state.value.prefs.gestureBindings)
    }

    private fun finishDrawerPull(cancelled: Boolean) {
        drawerPullActive = false
        val tracker = drawerPullVelocity
        var velocity = 0f
        if (tracker != null) {
            tracker.computeCurrentVelocity(1000)
            velocity = tracker.yVelocity
            tracker.recycle()
        }
        drawerPullVelocity = null
        drawer.endPull(velocity, cancelled)
    }

    // Whether a swipe from (x, y) may pull the feed in like a pager page:
    // first page, no wrap-around, above the dock, nothing else armed.
    private fun feedPullAllowed(x: Float, y: Float): Boolean {
        val prefs = viewModel.state.value.prefs
        if (!prefs.feedEnabled) return false
        // The list-style home (#134) is one page: the feed is always beside it.
        val list = binding.listHome.isVisible
        if (!list && prefs.infiniteScroll && workspaceAdapter.realPageCount > 1) return false
        if (!list && workspaceAdapter.realPage(binding.workspacePager.currentItem) != 0) return false
        if (drag.isArmed || drag.activeItemPopup != null) return false
        if (desktopPreviews.isShowing) return false
        if (::editMode.isInitialized && editMode.isOpen) return false
        val dock = binding.dockBar
        // A side dock is a column at one edge: the pull starts anywhere off it.
        if (dock.isVisible && dock.orientation == android.widget.LinearLayout.VERTICAL) {
            return y >= binding.workspacePager.top && x >= 0f && (x < dock.left || x >= dock.right)
        }
        val dockTop = if (dock.isVisible) dock.top else binding.root.height
        return y >= binding.workspacePager.top && y < dockTop && x >= 0f
    }

    private fun onDockTouchDown(ev: MotionEvent) {
        val dock = binding.dockBar
        val inBand = ev.y >= dock.top && ev.y <= dock.bottom
        // A side dock's band is the whole height: the column's own width too.
        val inDock = if (dock.orientation == android.widget.LinearLayout.VERTICAL) {
            inBand && ev.x >= dock.left && ev.x <= dock.right
        } else {
            inBand
        }
        // A flick across a paged dock turns its page; the home swipe
        // left/right bindings fired on the same lift and opened their apps
        // instead. The detector saw this down first and cleared its claims,
        // so this one stands for the gesture.
        // A side dock's column turns on a flick along it, so there the swipe
        // up and down are the dock's: neither the home bindings nor the
        // drawer pull (armed on this same down) take it.
        if (inDock && dock.orientation == android.widget.LinearLayout.VERTICAL) {
            gestureDetector.suppressSwipe(up = true, down = true)
            drawerPullArmed = false
        } else if (inDock) {
            gestureDetector.suppressSwipe(up = false, down = false, sideways = true)
        }
        dockTouchDownX = if (inDock) ev.x else Float.NaN
        dockTouchDownY = ev.y
        dockTouchDownAt = ev.eventTime
    }

    private fun trackDockSwipe(ev: MotionEvent) {
        val prefs = viewModel.state.value.prefs
        if (!prefs.dockEnabled || prefs.dockPages <= 1) return
        // A dock hidden for now (the Toggle dock action, auto-close) has no
        // pages to turn: a flick over where it was is a home gesture.
        if (binding.dockBar.visibility != View.VISIBLE) {
            dockTouchDownX = Float.NaN
            return
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDockTouchDown(ev)
            MotionEvent.ACTION_UP -> {
                if (dockTouchDownX.isNaN()) return
                val dx = ev.x - dockTouchDownX
                val dy = ev.y - dockTouchDownY
                dockTouchDownX = Float.NaN
                val quick = ev.eventTime - dockTouchDownAt < 350
                // Sideways across the row, along a side dock's column.
                val turn = com.hypernova.launcher.ui.DockPages.flick(
                    dx, dy,
                    vertical = binding.dockBar.orientation == android.widget.LinearLayout.VERTICAL,
                    distance = dp(56).toFloat(),
                    slack = dp(48).toFloat()
                )
                if (quick && turn != 0) turnDockPage(prefs, toRight = turn > 0)
            }
        }
    }

    private fun turnDockPage(prefs: LauncherPrefs, toRight: Boolean) {
        val next = com.hypernova.launcher.ui.DockPages.step(
            dockPage, prefs.dockPages, toRight, prefs.dockInfiniteScroll
        )
        if (next == dockPage) return
        dockPage = next
        if (prefs.dockRememberPosition) viewModel.persistDockPage(dockPage)
        renderDock(viewModel.state.value, slide = if (toRight) 1 else -1)
    }

    private fun setupWorkspace() {
        workspaceAdapter = WorkspacePagerAdapter(this)
        binding.workspacePager.adapter = workspaceAdapter
        // Build the neighbour page before the fling starts instead of during
        // it, and stop the default cross-fade on page rebinds.
        binding.workspacePager.offscreenPageLimit = 1
        (binding.workspacePager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView)?.apply {
            itemAnimator = null
            // The pager's list takes focus when the drawer's search field
            // lets it go (a drag out of search results, say), and with keys
            // typed it drew the system's focus highlight: a grey wash over
            // the whole home screen until the drawer next opened. The
            // settings root's reason (8dc7642).
            defaultFocusHighlightEnabled = false
            com.hypernova.launcher.ui.PageFlingSettle.attach(this)
            // A scroll effect leaves every page out of view see-through, and
            // a page that has slid out of the list keeps that look in its
            // cache. Turned off (None, or Disable animations), the effect
            // resets only the pages laid out then, and with no transformer
            // left nothing reset the rest: a page came back invisible, its
            // widgets and icons still taking taps (#374).
            addOnChildAttachStateChangeListener(object :
                androidx.recyclerview.widget.RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) {
                    if (appliedScrollEffect == ScrollEffect.NONE) PageTransformers.resetTransforms(view)
                }

                override fun onChildViewDetachedFromWindow(view: View) = Unit
            })
        }
        setupPageIndicatorTouch()
        binding.workspacePager.registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (::editMode.isInitialized && editMode.isOpen) editMode.onPageChanged()
                val pages = workspaceAdapter.realPageCount
                val addPage = workspaceAdapter.isAddPage(position)
                // Edit mode's add-page slot reports as the page past the
                // last: the model's current page stays a real one, and the
                // clock rule sees the slot as away from home.
                val page = workspaceAdapter.realPage(position).coerceAtMost(pages - 1)
                viewModel.setCurrentPage(page)
                // Leaving the page takes an open resize frame down with it.
                widgets.activeResizeFrame?.let { frame ->
                    val framePage = viewModel.state.value.model.items.firstOrNull { it.id == frame.itemId }?.page
                    if (addPage || framePage != page) widgets.dismissResizeFrame()
                }
                com.hypernova.launcher.ui.LegacyApis.announce(binding.workspacePager, 
                    if (addPage) getString(R.string.add_page) else getString(R.string.page_desc, page + 1, pages)
                )
            }

            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                val realPage = workspaceAdapter.realPage(position)
                updateWallpaperOffset(
                    WallpaperScrollMode.scrollPosition(
                        realPage,
                        positionOffset,
                        workspaceAdapter.realPageCount,
                        workspaceAdapter.wrapsAfter(position),
                    )
                )
                binding.pageIndicator.onPageScrolled(realPage, positionOffset)
                workspaceAdapter.claimWidgetsInView()
            }

            override fun onPageScrollStateChanged(state: Int) {
                binding.pageIndicator.onScrollStateChanged(state)
                val idle = state == androidx.viewpager2.widget.ViewPager2.SCROLL_STATE_IDLE
                // The page effects scale, fade and rotate whole pages; a
                // hardware layer per page while they move draws each page
                // once and transforms the texture, instead of re-rasterising
                // every icon and widget on every frame. Dropped again at rest
                // so widgets and badges keep repainting normally.
                setPageHardwareLayers(!idle && appliedScrollEffect != ScrollEffect.NONE)
                if (idle) {
                    workspaceAdapter.onPagerIdle(binding.workspacePager)
                    removeEmptyPages()
                }
            }
        })
    }

    private var pageHardwareLayers = false

    private fun setPageHardwareLayers(on: Boolean) {
        if (on == pageHardwareLayers) return
        pageHardwareLayers = on
        val recycler = binding.workspacePager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView ?: return
        val type = if (on) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE
        for (index in 0 until recycler.childCount) {
            recycler.getChildAt(index).setLayerType(type, null)
        }
    }

    // Parallax for live and static wallpapers: report our scroll position as a
    // 0..1 offset so the wallpaper pans with the pages.
    private fun updateWallpaperOffset(scrollPosition: Float) {
        val mode = WallpaperScrollMode.fromPrefs(viewModel.state.value.prefs)
        if (mode == WallpaperScrollMode.OFF) return
        val token = binding.root.windowToken ?: return
        val pages = workspaceAdapter.realPageCount
        val offset = mode.offset(scrollPosition, pages)
        // Steps depend only on the page count, so they go only when it moves.
        val step = if (pages != lastWallpaperPages) {
            lastWallpaperPages = pages
            if (pages <= 1) 0f else 1f / (pages - 1)
        } else {
            null
        }
        com.hypernova.launcher.ui.WallpaperOffsets.send(this, token, offset, step)
    }

    private fun setupDrawer() {
        drawer = DrawerController(
            binding = binding,
            viewModel = viewModel,
            decorateIcon = { icon, app -> itemIcons.withBadge(icon, app.packageName, app.className, app.userSerial) },
            onAppClick = { view, app -> launchApp(app, view) },
            onAppLongPress = ::longPressNewApp,
            onWebSearch = { query ->
                val engine = com.hypernova.launcher.search.WebEngine.of(viewModel.state.value.prefs)
                if (openUri(engine.searchUrl(query))) hideDrawer()
            },
            onChipSearch = { chip, query ->
                if (openUri(chip.url(query), chip.fallbackUrl(query))) hideDrawer()
            },
            // Deferred: `search` is initialized right after the drawer, and
            // this only runs on a user tap.
            onGlobalSearch = {
                hideDrawer()
                search.open()
            },
            buildFolderIcon = { group, members, onLate ->
                itemIcons.drawerFolderIcon(group, members, onLate = onLate)
            },
            decorateFolderIcon = itemIcons::withFolderBadge,
            onFolderClick = { view, group, members -> showDrawerFolderPopup(view, group, members) },
            onFolderLongPress = ::longPressDrawerFolder,
            onTabMenu = ::showDrawerTabMenu,
            onSelectTabApps = ::showDrawerGroupChecklist,
            customTabIcon = { group ->
                itemIcons.customFolderIcon(group.iconBase64, group.iconPack, group.iconName, group.iconRaw)
            },
            onSearchBarLongPress = ::showDrawerSearchBarMenu,
            onShortcutClick = { view, pill -> launchShortcut(pill.packageName, pill.shortcutId, pill.userSerial, view) },
            onShortcutLongPress = ::longPressSuggestedShortcut
        )
        // Covers every close path (back, close button, drag-dismiss); opening
        // is also triggered directly from openDrawer for immediacy.
        drawer.onOpenStateChanged = { open ->
            animateWallpaperZoom(if (open) 1f else 0f)
        }
        drawer.onCoversBars = { text ->
            barsOverDrawer = text
            applySystemChrome(viewModel.state.value.prefs)
        }
    }

    // Search's private space row (PrivateSpaceSearchProvider): offered
    // while the phone has a private space, with the action's own tile.
    private fun privateSpaceSearchLabel(): String? =
        viewModel.privateSpace()?.let { getString(R.string.action_private_space) }

    private fun privateSpaceSearchIcon(): android.graphics.drawable.Drawable? =
        androidx.appcompat.content.res.AppCompatResources.getDrawable(this, R.drawable.ic_action_private_space)
            ?.let { viewModel.appCatalog().renderActionTile(it) }

    private fun setupSearch() {
        search = SearchController(
            binding = binding,
            viewModel = viewModel,
            scope = lifecycleScope,
            onLaunchApp = { view, app -> launchApp(app, view) },
            onLaunchShortcut = { view, shortcut ->
                launchShortcut(shortcut.packageName, shortcut.shortcutId, shortcut.userSerial, view)
            },
            onOpenUri = ::openUri,
            onAppInfo = { app ->
                val user = viewModel.appCatalog().userForSerial(app.userSerial)
                    ?: android.os.Process.myUserHandle()
                runLogged("open app info") {
                    getSystemService(android.content.pm.LauncherApps::class.java).startAppDetailsActivity(
                        android.content.ComponentName(app.packageName, app.className), user, null, null
                    )
                }
            },
            folderHits = {
                val items = viewModel.state.value.model.items
                    .filter { it.itemType == ItemType.FOLDER }
                    .map {
                        com.hypernova.launcher.search.FolderSearchProvider.Hit(
                            it.id, null, shownFolderName(it.label)
                        )
                    }
                val groups = viewModel.drawerFolderGroups()
                    .map { com.hypernova.launcher.search.FolderSearchProvider.Hit(null, it.id, it.name) }
                items + groups
            },
            folderIcon = { hit ->
                hit.itemId?.let { id ->
                    viewModel.state.value.model.items.firstOrNull { it.id == id }
                        ?.let(itemIcons::folderPreviewDrawable)
                } ?: hit.groupId?.let { id ->
                    viewModel.drawerFolderGroups().firstOrNull { it.id == id }?.let { group ->
                        itemIcons.drawerFolderIcon(group, viewModel.drawerFolderApps(group))
                    }
                }
            },
            onOpenFolder = { folder ->
                if (folder.privateSpace) {
                    privateSpaceCard.open(null)
                } else if (folder.hiddenApps) {
                    // Unlocked, search runs its query again with them.
                    hiddenGate.reveal { search.refresh() }
                } else if (folder.itemId != null) {
                    viewModel.state.value.model.items.firstOrNull { it.id == folder.itemId }
                        ?.let { showFolderPopup(binding.workspacePager, it) }
                } else {
                    viewModel.drawerFolderGroups().firstOrNull { it.id == folder.groupId }
                        ?.let { showDrawerFolderPopup(binding.workspacePager, it, viewModel.drawerFolderApps(it)) }
                }
            },
            // A card launch from search hides the overlay, as every result does.
            cardBinder = cards.binder(afterLaunch = { search.hide() }),
            drawerColumns = { drawer.columns() },
            drawerTiles = { drawer.tileLook() },
            onShown = ::holdHomeUnderSearch,
            // A widget card it showed took the feed card's widget view.
            onHidden = {
                drawer.holdHomeForSearch(false)
                setHomeAccessible(true)
                if (::feed.isInitialized) {
                    feed.setBehindSearch(false)
                    if (feed.isOpen) feed.rebindCards()
                }
            },
            // Search's apps, shortcuts and drawer folders are drawer icons
            // too, in the drawer's field or the search window alike.
            onAppLongPress = ::longPressNewApp,
            // A shortcut's menu there also pins it to search, or unpins it (#119).
            onShortcutLongPress = { view, shortcut ->
                longPressNewShortcut(
                    view,
                    DragPayload.DrawerShortcut(
                        shortcut.packageName, shortcut.shortcutId, shortcut.userSerial, shortcut.label, shortcut.icon
                    ),
                    searchPin = search.pinRow(shortcut)
                )
            },
            onFolderLongPress = { view, folder ->
                viewModel.drawerFolderGroups().firstOrNull { it.id == folder.groupId }?.let { group ->
                    longPressDrawerFolder(view, group, viewModel.drawerFolderApps(group))
                }
            },
            privateSpaceLabel = ::privateSpaceSearchLabel,
            privateSpaceIcon = ::privateSpaceSearchIcon,
            hiddenAppsIcon = {
                androidx.appcompat.content.res.AppCompatResources.getDrawable(this, R.drawable.ic_action_lock)
                    ?.let { viewModel.appCatalog().renderActionTile(it) }
            },
            // A held contact, calculation, address or typed text's row: its
            // small menu (#119), as the search bar's.
            showMenu = { anchor, rows ->
                drag.activeItemPopup?.dismiss()
                val menu = newItemPopup()
                rows(menu)
                drag.activeItemPopup = menu
                menu.show(anchor, menuTouchX)
                menu.makeModal()
            }
        )
        // The drawer search is the search window: the drawer's field feeds
        // the same results (top hit, bold tiles, "Search with") and completes
        // inline. An app or shortcut launched from there behaves like any
        // drawer tap; everything else closes the drawer on its way out.
        // Cards at the top of the drawer: the media card while something
        // plays, and custom cards on their schedule. A launch from one closes
        // the drawer like an app tap.
        drawer.cardHost = com.hypernova.launcher.ui.DrawerCardHost(
            this, viewModel, cards.binder(afterLaunch = { hideDrawer() }),
            afterMediaOpen = { hideDrawer() }
        ) { drawer.refreshCards() }
        drawer.externalSearch = search.attachDrawer(
            input = binding.drawerSearch,
            ghost = binding.drawerSearchGhost,
            results = binding.drawerSearchResults,
            cards = cards.binder(afterLaunch = { hideDrawer() }),
            afterLaunch = {},
            dismiss = { hideDrawer() }
        )
        // The home bar opens the drawer, not the search window: the drawer
        // arrives with its own field focused and the keyboard up, whatever
        // the drawer's keyboard setting. The bar's search chip and the
        // gestures still reach the global overlay.
        binding.desktopSearchBar.onTap = { openDrawer(forSearch = true) }
        binding.desktopSearchBar.prefs = { viewModel.state.value.prefs }
        binding.desktopSearchBar.onLongPress = { anchor -> showSearchBarMenu(anchor) }
    }

    // The Direct dial intent waiting on the phone permission (kept in the
    // view model, B39). Refused, it opens the dialer with the number in
    // instead.
    private val requestCallPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val call = viewModel.pendingCall ?: return@registerForActivityResult
            viewModel.pendingCall = null
            val intent = if (granted) call else Intent(call).setAction(Intent.ACTION_DIAL).setComponent(null)
            runLogged("launch direct dial") { startActivity(intent) }
                .onFailure { Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
        }

    // In-card grant buttons on the feed's calendar/contacts cards; a grant
    // refreshes the still-open feed so the card upgrades in place.
    private val requestFeedCalendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && ::feed.isInitialized) feed.refreshSources()
            // The At a glance header (#128) reads the calendar too: the
            // dialog only paused the launcher, so it was not started again.
            if (granted) glance.refresh()
        }

    private val requestFeedContactsPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && ::feed.isInitialized) feed.refreshSources()
        }

    // The photo and screenshot cards' grant button, and the add sheet's.
    private val requestFeedPicturesPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (com.hypernova.launcher.feed.PicturesQuery.hasAccess(this) && ::feed.isInitialized) feed.refreshSources()
        }

    private fun setupFeed() {
        feed = FeedController(
            binding = binding,
            viewModel = viewModel,
            scope = lifecycleScope,
            // In the feed a long-press picks a card up; its menu opens when
            // it is let go unmoved.
            cardBinder = cards.binder(
                afterLaunch = null,
                inFeed = true,
                onResize = { card, row -> feed.startResize(card, row) },
                moves = { feed.cardOrder }
            ),
            canPullFromWorkspace = ::feedPullAllowed,
            itemDragArmed = { drag.isArmed || drag.isActive },
            host = object : FeedController.Host {
                override fun onOpenSearch() {
                    feed.setBehindSearch(true)
                    search.open()
                }

                override fun requestCalendarPermission() {
                    val permission = android.Manifest.permission.READ_CALENDAR
                    com.hypernova.launcher.ui.PermissionPrompts.askRuntime(this@LauncherActivity, permission) {
                        requestFeedCalendarPermission.launch(permission)
                    }
                }

                override fun requestContactsPermission() {
                    val permission = android.Manifest.permission.READ_CONTACTS
                    com.hypernova.launcher.ui.PermissionPrompts.askRuntime(this@LauncherActivity, permission) {
                        requestFeedContactsPermission.launch(permission)
                    }
                }

                override fun requestMediaAccess() {
                    com.hypernova.launcher.ui.PermissionPrompts.explainNotificationAccess(
                        this@LauncherActivity, R.string.notification_access_media
                    )
                }

                // The occurrence shown, not the series' first: the calendar
                // app reads its times from the extras.
                override fun openCalendarEvent(event: com.hypernova.launcher.feed.CalendarCardSource.Event) {
                    runLogged("open calendar event") {
                        startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                android.content.ContentUris.withAppendedId(
                                    android.provider.CalendarContract.Events.CONTENT_URI, event.eventId
                                )
                            ).apply {
                                if (event.instanceEnd > 0L) {
                                    putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.instanceBegin)
                                    putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, event.instanceEnd)
                                    putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, event.allDay)
                                }
                            }
                        )
                    }.onFailure { Toast.makeText(this@LauncherActivity, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
                }

                override fun openContact(
                    contact: com.hypernova.launcher.feed.ContactsCardSource.Starred,
                    anchor: View
                ) {
                    val uri = android.provider.ContactsContract.Contacts.getLookupUri(
                        contact.contactId, contact.lookupKey
                    )
                    runCatching {
                        android.provider.ContactsContract.QuickContact.showQuickContact(
                            this@LauncherActivity, anchor, uri,
                            android.provider.ContactsContract.QuickContact.MODE_LARGE, null
                        )
                    }.onFailure {
                        runLogged("open contact") { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    }
                }

                override fun longPressContact(
                    contact: com.hypernova.launcher.feed.ContactsCardSource.Starred,
                    anchor: View
                ) = showStarredContactMenu(contact, anchor)

                override fun requestPicturesPermission() {
                    val permission =
                        com.hypernova.launcher.feed.PicturesQuery.permissionFor(android.os.Build.VERSION.SDK_INT)
                    com.hypernova.launcher.ui.PermissionPrompts.askRuntime(this@LauncherActivity, permission) {
                        requestFeedPicturesPermission.launch(
                            com.hypernova.launcher.feed.PicturesQuery.requestFor(android.os.Build.VERSION.SDK_INT)
                        )
                    }
                }

                override fun openPicture(uri: android.net.Uri) {
                    runLogged("open picture") {
                        startActivity(
                            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        )
                    }.onFailure { Toast.makeText(this@LauncherActivity, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
                }

                // No intent names an album for every gallery: the media
                // store's picture list with the folder's id is the one the
                // galleries that take an album understand. One that doesn't
                // take it, or none at all, opens the gallery app itself.
                override fun openGallery(album: Long?) {
                    val atAlbum = album?.let { bucket ->
                        Intent(Intent.ACTION_VIEW).setDataAndType(
                            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI.buildUpon()
                                .appendQueryParameter("bucketId", bucket.toString()).build(),
                            "vnd.android.cursor.dir/image"
                        )
                    }
                    val opened = atAlbum != null && runLogged("open album") { startActivity(atAlbum) }.isSuccess
                    if (opened) return
                    runLogged("open gallery") {
                        startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
                    }.onFailure { Toast.makeText(this@LauncherActivity, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
                }

                override fun launchShortcut(pill: com.hypernova.launcher.ui.SuggestedShortcuts.Pill, anchor: View) {
                    this@LauncherActivity.launchShortcut(pill.packageName, pill.shortcutId, pill.userSerial, anchor)
                }

                override fun longPressShortcut(pill: com.hypernova.launcher.ui.SuggestedShortcuts.Pill, anchor: View) {
                    longPressSuggestedShortcut(anchor, pill)
                }

                override fun launchApp(app: LaunchableApp, anchor: View) {
                    this@LauncherActivity.launchApp(app, anchor)
                }

                override fun addWidgetCard() = cards.addWidget()

                override fun addShortcutsCard() = cards.edit(null)

                override fun openFeedSettings() {
                    startActivity(
                        Intent(this@LauncherActivity, SettingsActivity::class.java)
                            .putExtra(SettingsActivity.EXTRA_SECTION_TITLE_RES, R.string.settings_section_feed)
                    )
                }

            }
        )
        feed.setStatusBarHidden = { hidden ->
            if (feedHidesStatusBar != hidden) {
                feedHidesStatusBar = hidden
                applyStatusBarVisibility(hidden || viewModel.state.value.prefs.hideStatusBar)
                applyStatusBarBand(viewModel.state.value.prefs)
            }
        }
        // Edge swipes flip pages rather than run system Back, while nothing
        // is over the home screen.
        com.hypernova.launcher.ui.HomeEdgeSwipes(
            binding.workspacePager,
            homeInFront = {
                !((::drawer.isInitialized && drawer.isVisible) ||
                    (::search.isInitialized && search.isOpen) ||
                    (::editMode.isInitialized && editMode.isOpen) ||
                    feed.isOpen || desktopPreviews.isShowing)
            }
        )
        // A launch from the drawer leaves it open behind the app (unless Close
        // drawer after launching is on), so its frequent row catches up here
        // rather than on the next open. The feed pane watches for itself.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.launchGeneration.collect {
                    if (drawer.isVisible) drawer.refreshFrequentRow()
                }
            }
        }
        // Android's Remove animations or animator scale changing is no change
        // to the launcher's state, so the page-swipe effect is picked again
        // here when this process's animators stop or start (#114 review),
        // also on coming back home after changing it, and once the system
        // first sets the scale after a cold start.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                com.hypernova.launcher.ui.AnimationScale.animatorsOn.collect {
                    lastRenderedState?.let { applyScrollEffect(scrollEffectFor(it.prefs)) }
                }
            }
        }
        // A query typed before the Latin forms of names in other scripts were
        // ready runs again once they are, in the drawer and the search window.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.latinNamesGeneration.collect {
                    if (::drawer.isInitialized) drawer.refilter()
                    if (::search.isInitialized) search.refresh()
                }
            }
        }

        // Page 0's outer edge (the left, or the right in a right-to-left
        // layout, where the feed parks - FeedSide) draws no overscroll glow:
        // a clearly horizontal drag there is the feed pull
        // (FeedController.onTouch takes the stream before the pager can), and
        // anything less horizontal is a vertical gesture that merely drifted
        // - which must NOT open the feed. The old snap-open on overscroll
        // fired on exactly that drift.
        (binding.workspacePager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView)
            ?.edgeEffectFactory = object : androidx.recyclerview.widget.RecyclerView.EdgeEffectFactory() {
            override fun createEdgeEffect(
                view: androidx.recyclerview.widget.RecyclerView,
                direction: Int
            ): android.widget.EdgeEffect {
                val feedEdge = if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) DIRECTION_RIGHT else DIRECTION_LEFT
                if (direction != feedEdge) return super.createEdgeEffect(view, direction)
                return object : android.widget.EdgeEffect(view.context) {
                    override fun onPull(deltaDistance: Float) = Unit

                    override fun onPull(deltaDistance: Float, displacement: Float) = Unit
                }
            }
        }
    }

    // Search targets (web engines, chips) launch without probing for a
    // handler (no <queries> entry): a refusal tries the fallback page, and
    // with nothing to open either the user is told. False then, so the search
    // that asked stays open on its query.
    private fun openUri(uri: String, fallback: String? = null): Boolean {
        fun open(target: String) =
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(target))) }.isSuccess
        val opened = open(uri) || (fallback != null && open(fallback))
        if (!opened) Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
        return opened
    }

    private fun setupDock() {
        // The dock sizes itself to its icon columns, so its height is only
        // known once it has been laid out - and the workspace, indicator and
        // an above-dock search bar are all spaced off that height. Reading it
        // back here keeps them in step with a label that wrapped, an icon
        // scale change or a font-size change, whatever caused it. The margins
        // can't be rewritten from inside a layout pass, so dockChromeWatch
        // applies them after it, before the pass draws.
        binding.dockBar.addOnLayoutChangeListener { view, left, top, right, bottom, _, _, _, _ ->
            // A portrait row's slots are sized from its laid-out width, and
            // a padding or margin change only shows in the next layout: the
            // icons kept the old box until some other change came (B42).
            val content = right - left - view.paddingLeft - view.paddingRight
            if (!isLandscape && binding.dockBar.orientation == android.widget.LinearLayout.HORIZONTAL &&
                content > 0 && content != dockContentWidthSeen
            ) {
                val first = dockContentWidthSeen < 0
                dockContentWidthSeen = content
                if (!first) view.post { renderDock(viewModel.state.value, force = true) }
            }
            val height = bottom - top
            if (height > 0 && height != dockHeightPx) {
                dockHeightPx = height
                dockChromePending = true
                val observer = binding.root.viewTreeObserver
                observer.removeOnPreDrawListener(dockChromeWatch)
                observer.addOnPreDrawListener(dockChromeWatch)
            }
        }
        // A search pill beside the side dock is sized from the window's
        // height, which a rotation only lays out after applyDockChrome ran
        // against the old one. The dock's own listener above catches that,
        // but not while the dock is hidden (toggled off, or auto-closed):
        // the pill ran past the column into the system bars.
        binding.root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top == oldBottom - oldTop) return@addOnLayoutChangeListener
            val prefs = viewModel.state.value.prefs
            if (!prefs.dockSideSearchPill || sideDockEdge(prefs) == 0) return@addOnLayoutChangeListener
            dockChromePending = true
            val observer = binding.root.viewTreeObserver
            observer.removeOnPreDrawListener(dockChromeWatch)
            observer.addOnPreDrawListener(dockChromeWatch)
        }
    }

    // The window height a search pill beside the side dock is measured
    // against, or 0 when there is no pill to measure.
    private fun pillRootHeight(prefs: LauncherPrefs, edge: Int): Int =
        if (prefs.dockSideSearchPill && edge != 0) binding.root.height else 0

    // A dock height that moved in a layout pass leaves everything spaced off
    // it - the workspace, the page indicator, an above-dock search bar - laid
    // out against the old height, and a posted re-space came too late: the
    // frame drew first. On a cold start the dock fills in the same pass page
    // 0 first binds, and the post only ran after the next frame as well, so
    // the page and its indicator drew twice sized for the empty dock before
    // jumping up. Instead the chrome is re-spaced between layout and draw and
    // the frame dropped, so the pass re-runs against the new margins before
    // anything reaches the screen.
    //
    // Only a height that really moved holds a frame, and at most
    // MAX_DOCK_CHROME_HOLDS in a row: a cold start can move it in back-to-back
    // passes (the empty dock, then its icons), but a height still moving
    // after that is not settling, and holding every frame would freeze the
    // screen.
    private var dockChromePending = false
    private var dockChromeHolds = 0
    private val dockChromeWatch = object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            if (dockChromePending) {
                dockChromePending = false
                applyDockChrome(viewModel.state.value.prefs)
                if (dockChromeHolds < MAX_DOCK_CHROME_HOLDS) {
                    dockChromeHolds++
                    return false
                }
            }
            // Laid out against the chrome as it stands (or out of holds).
            binding.root.viewTreeObserver.removeOnPreDrawListener(this)
            dockChromeHolds = 0
            return true
        }
    }

    // dockRememberPosition: pull the persisted page back in (0 when the pref
    // is off); renderDock clamps it against the current page count.
    // Back to the dock's main page (page 0, the middle one): a Home press on
    // the home screen and the Default page action slide it there; leaving home
    // with Remember position off puts it there unseen.
    private fun showMainDockPage(animate: Boolean) {
        if (dockPage == 0) return
        val state = viewModel.state.value
        val direction = com.hypernova.launcher.ui.DockPages.direction(dockPage, 0, state.prefs.dockPages)
        dockPage = 0
        if (state.prefs.dockRememberPosition) viewModel.persistDockPage(0)
        // Not yet bindable: the emission that flips iconsReady renders page 0.
        if (state.iconsReady) renderDock(state, slide = if (animate) direction else 0)
    }

    private fun restoreDockPage() {
        lifecycleScope.launch {
            val saved = viewModel.restoredDockPage()
            if (saved > 0 && saved != dockPage) {
                dockPage = saved
                val state = viewModel.state.value
                // Not yet bindable: the state emission that flips iconsReady
                // renders the dock on this page anyway.
                if (state.iconsReady) renderDock(state)
            }
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    // The stateIn placeholder would paint an empty workspace
                    // for one frame before the real layout decodes.
                    if (!state.loaded) return@collect
                    widgets.rebindRestoredWidgets(state.model)
                    ThemeEngine.applyMode(this@LauncherActivity, state.prefs)
                    val pureBlack = com.hypernova.launcher.ui.theme.PureBlack.active(this@LauncherActivity, state.prefs)
                    if (state.prefs.accentColor != appliedAccent || pureBlack != appliedPureBlack) {
                        appliedAccent = state.prefs.accentColor
                        appliedPureBlack = pureBlack
                        recreate()
                        return@collect
                    }
                    pendingEditAddPage?.let { pending ->
                        if (pending.landed && state.currentPage == pending.page) {
                            pendingEditAddPage = null
                            pending.then?.invoke()
                        }
                    }
                    // A page swipe emits a state differing only in currentPage;
                    // everything below is page-agnostic, so skip it and leave
                    // the settle animation's frames alone.
                    val last = lastRenderedState
                    lastRenderedState = state
                    if (last != null && state.onlyPageMovedFrom(last)) return@collect
                    applyScrollEffect(scrollEffectFor(state.prefs))
                    applySystemChrome(state.prefs)
                    feed.onPrefs(state.prefs)
                    glance.onPrefs(state.prefs)
                    // The list-style home (#134) takes the pages' place from
                    // the first frame; its rows bind below, with the icons.
                    applyListHome(state, bindRows = false)
                    // Everything above needs no icons, so it runs as soon as
                    // the persisted state decodes. Everything below binds
                    // icons: doing that before the catalog is configured and
                    // the first frame's icons are warmed renders them on this
                    // thread, and with an icon pack draws stock icons that
                    // are evicted moments later. The generation going 0 -> 1
                    // brings us straight back here.
                    if (!state.iconsReady) return@collect
                    if (!reportedFullyDrawn) {
                        reportedFullyDrawn = true
                        runCatching { reportFullyDrawn() }
                        // Load all home pages at start (#115): after this
                        // first frame, never ahead of it.
                        binding.root.doOnPreDraw { binding.root.post(::preloadHomePages) }
                    } else if (last != null && !com.hypernova.launcher.ui.HomePreload.enabled(last.prefs) &&
                        com.hypernova.launcher.ui.HomePreload.enabled(state.prefs)
                    ) {
                        // Turned on in Settings: no need to wait for the next start.
                        binding.root.post(::preloadHomePages)
                    }
                    drawer.onState(state)
                    applyListHome(state, bindRows = true)
                    // Search lists what the apps, the hidden set, app edits
                    // and the drawer's groups made; a change to any of them
                    // (Hide, Edit or Rename from one of its own menus, an
                    // install) runs a showing query again. So does App
                    // shortcuts in Search settings: its rows come or go.
                    if (last != null && (last.apps !== state.apps ||
                            last.prefs.searchShortcuts != state.prefs.searchShortcuts ||
                            last.prefs.hiddenApps != state.prefs.hiddenApps ||
                            last.prefs.drawerGroups != state.prefs.drawerGroups ||
                            last.model.appOverrides != state.model.appOverrides)
                    ) {
                        search.refresh()
                    } else if (last != null && (last.pausedApps != state.pausedApps ||
                            last.iconGeneration != state.iconGeneration)
                    ) {
                        // Apps pausing (work apps) or being suspended, or
                        // turning back on, greys or restores their icons in
                        // the results, as do icons drawn anew: Greyscale
                        // icons' hours starting or ending while results
                        // show (#121), say.
                        search.refresh()
                    }
                    // An open folder card's icons bind again with the rest:
                    // the card stays open as Greyscale icons' hours start or
                    // end (#121), and turns grey or back with the home screen.
                    // And as an app is suspended or let go again, which the
                    // card would otherwise only show once closed.
                    if (last != null && (last.iconGeneration != state.iconGeneration ||
                            last.pausedApps != state.pausedApps)
                    ) {
                        activeFolderAdapter?.refreshIcons()
                    }
                    // A new page count or looping gives the pager's position
                    // another meaning: back to the page that was showing,
                    // with the indicator and wallpaper (B75). A drag's carry
                    // over and a page removal below still choose their own.
                    val shownPage = workspaceAdapter.realPage(binding.workspacePager.currentItem)
                    if (workspaceAdapter.refresh()) {
                        showPageAfterRemoval(shownPage.coerceIn(0, workspaceAdapter.realPageCount - 1))
                    }
                    workspaceAdapter.recenterIfNeeded(binding.workspacePager)
                    drag.carryOverToNewPage()
                    pendingPageAfterRemoval?.let { pending ->
                        pendingPageAfterRemoval = null
                        if (workspaceAdapter.realPageCount == pending.pageCount) showPageAfterRemoval(pending.page)
                    }
                    // After the pager has settled on its page, which the
                    // overview marks: a page put in before the one in view
                    // moves it along (#79 review).
                    if (previewsStale && last != null && last.model !== state.model) {
                        previewsStale = false
                        if (desktopPreviews.isShowing) desktopPreviews.rebuild()
                    }
                    // Edit mode's Remove page follows the page emptying or filling.
                    if (::editMode.isInitialized) editMode.onPageChanged()
                    // Snapshot once the real layout has arrived, so a bad edit
                    // later in the session is recoverable.
                    if (state.model.items.isNotEmpty()) {
                        viewModel.writeAutoBackupOnce()
                        viewModel.repinShortcutsOnce()
                    }
                    // Its own color, or the labels' as the swipe arrow has.
                    binding.pageIndicator.touchEnabled = state.prefs.pageIndicatorTouch
                    binding.pageIndicator.configure(
                        state.prefs.pageIndicatorStyle,
                        workspaceAdapter.realPageCount,
                        state.prefs.pageIndicatorAutoHide,
                        LabelStyler.wallpaperText(
                            this@LauncherActivity, state.prefs, state.prefs.pageIndicatorColor.ifEmpty { state.prefs.labelColor }
                        ),
                        Animations.factor(state.prefs)
                    )
                    // Edit mode's "+" page asked for a page; it exists now, so
                    // leave edit mode on it. When not looping the pager already
                    // sits at its position - the slot became the page - so no
                    // scroll event tells the indicator and the wallpaper.
                    pendingEditAddPage?.let { pending ->
                        if (!pending.landed && pending.page < workspaceAdapter.realPageCount) {
                            pending.landed = true
                            if (pending.then == null) pendingEditAddPage = null
                            editMode.exit()
                            binding.workspacePager.setCurrentItem(
                                workspaceAdapter.centerPosition(pending.page), false
                            )
                            viewModel.setCurrentPage(pending.page)
                            binding.pageIndicator.onPageScrolled(pending.page, 0f)
                            updateWallpaperOffset(pending.page.toFloat())
                        }
                    }
                    renderDock(state)
                    restoreKeptPlace()
                    // The start went well once the layout is bound and has
                    // drawn a frame (#104): not at `loaded`, whose first
                    // frame is an empty pager, the icon warm-up still to
                    // come. The pages bind in the layout pass before the
                    // pre-draw; the post runs after that frame's drawing.
                    if (!finishStartScheduled && unfinishedStart != null) {
                        finishStartScheduled = true
                        binding.root.doOnPreDraw { binding.root.post(::finishStart) }
                        binding.root.invalidate()
                    }
                }
            }
        }
    }

    // Disable-animations forces the NONE transformer path, as does the
    // system's Remove animations while the launcher follows it (#114).
    private fun scrollEffectFor(prefs: LauncherPrefs): ScrollEffect =
        if (Animations.pageEffects(prefs)) prefs.scrollEffect else ScrollEffect.NONE

    private fun applyScrollEffect(effect: ScrollEffect) {
        if (effect == appliedScrollEffect) return
        appliedScrollEffect = effect
        // Transformers only reset the properties they mutate, so the previous
        // effect's leftovers (rotation, alpha, ...) must be cleared by hand.
        (binding.workspacePager.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView)?.let { recycler ->
            for (index in 0 until recycler.childCount) {
                PageTransformers.resetTransforms(recycler.getChildAt(index))
            }
        }
        binding.workspacePager.setPageTransformer(PageTransformers.forEffect(effect))
    }

    // The open drawer's text colour while it covers the bars (DrawerController
    // .onCoversBars), else null.
    private var barsOverDrawer: Int? = null

    // Status bar visibility/icon tint, nav bar transparency and rotation
    // (Part E). Guarded so repeat emissions don't touch the window.
    private fun applySystemChrome(prefs: LauncherPrefs) {
        // Over the open drawer, its text colour decides (dark text, dark
        // icons), unless Bar icons follow the drawer is off.
        val overDrawer = barsOverDrawer?.takeIf { com.hypernova.launcher.ui.LauncherModes.extras(prefs).barsFollowDrawer }
            ?.let { androidx.core.graphics.ColorUtils.calculateLuminance(it) < DARK_TEXT_LUMINANCE }
        val lightBars = overDrawer ?: com.hypernova.launcher.ui.SystemBarIcons.lightStatusBar(this, prefs)
        val lightNav = overDrawer ?: com.hypernova.launcher.ui.SystemBarIcons.lightNavBar(this, prefs)
        val key = listOf(
            prefs.hideStatusBar, lightBars, lightNav, prefs.transparentNav,
            prefs.transparentStatus, prefs.homeRotation,
            prefs.homeOrientation, prefs.homeUpsideDown
        )
        if (appliedSystemChrome == key) return
        appliedSystemChrome = key

        applyStatusBarVisibility(prefs.hideStatusBar || feedHidesStatusBar)

        WindowInsetsControllerCompat(window, binding.root).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightNav
        }

        com.hypernova.launcher.ui.LegacyApis.setStatusBarColor(
            window,
            if (prefs.transparentStatus) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK
        )
        // Same contrast scrim story as the nav bar below, on the other edge.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            com.hypernova.launcher.ui.LegacyApis.setStatusBarContrastEnforced(window, !prefs.transparentStatus)
        }
        com.hypernova.launcher.ui.LegacyApis.setNavigationBarColor(
            window,
            if (prefs.transparentNav) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK
        )
        // Without this the system paints its own translucent scrim over a
        // transparent nav bar (API 29+ contrast enforcement), leaving a dim
        // strip instead of true wallpaper.
        // Contrast scrim control is Android 10+; Android 9 keeps its default.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = !prefs.transparentNav
        }
        // From targetSdk 35 the window colours above are ignored (the bars
        // are always transparent), so the opaque choice is drawn by hand.
        applyStatusBarBand(prefs)
        binding.navBarBand.isVisible = !prefs.transparentNav

        requestedOrientation = homeOrientationRequest(prefs)
    }

    // Landscape keeps the portrait grid: every icon stays in its cell,
    // and the cells reshape to the wider window. The manifest doesn't pin
    // orientation; this is the one pin (HomeOrientation.request). Android
    // 16 ignores a portrait pin on large screens anyway.
    private fun homeOrientationRequest(prefs: LauncherPrefs): Int =
        HomeOrientation.request(prefs, com.hypernova.launcher.data.DeviceProfile.isWide(this))

    // The feed page asks for the status bar while a full-page card has the
    // screen; it is ORed with the user's own "Hide status bar".
    private var feedHidesStatusBar = false

    // Whether an app offers widgets, for its menu's Widgets row: asked of
    // the system once per app while the app list stays the same, where
    // every long-press asked again on the main thread (E10).
    private val widgetOffers = HashMap<String, Boolean>()
    private var widgetOffersToken: Any? = null

    private fun offersWidgets(packageName: String): Boolean {
        val token = viewModel.state.value.apps
        if (token !== widgetOffersToken) {
            widgetOffers.clear()
            widgetOffersToken = token
        }
        return widgetOffers.getOrPut(packageName) {
            com.hypernova.launcher.ui.WidgetPickerGroups.offersAny(this, packageName)
        }
    }

    // The dock row's content width at its last layout (B42); -1 before one.
    private var dockContentWidthSeen = -1

    // The opaque band behind the status bar goes with the bar: a full-page
    // feed card that hides the bar used to leave the band standing over it
    // (B41).
    private fun applyStatusBarBand(prefs: LauncherPrefs) {
        binding.statusBarBand.isVisible =
            !prefs.transparentStatus && !(prefs.hideStatusBar || feedHidesStatusBar)
    }

    private fun applyStatusBarVisibility(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val controller = window.insetsController ?: return
            if (hide) {
                controller.systemBarsBehavior =
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(android.view.WindowInsets.Type.statusBars())
            } else {
                controller.show(android.view.WindowInsets.Type.statusBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (hide) {
                window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_FULLSCREEN
            } else {
                window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_FULLSCREEN.inv()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) focusGainedAt = SystemClock.uptimeMillis()
        // A launched app can restore the status bar; re-hide on return.
        if (hasFocus && (viewModel.state.value.prefs.hideStatusBar || feedHidesStatusBar)) {
            applyStatusBarVisibility(true)
        }
    }

    // Whether the workspace pager can still move in a direction (+1 = next
    // page). Horizontal edge-swipe gestures fire only when it can't.
    private fun workspaceCanScroll(direction: Int): Boolean {
        // The list-style home (#134) is one page, its pager hidden.
        if (binding.listHome.isVisible) return false
        val pages = workspaceAdapter.realPageCount
        if (viewModel.state.value.prefs.infiniteScroll && pages > 1) return true
        val page = workspaceAdapter.realPage(binding.workspacePager.currentItem)
        // The direction is physical (a finger to the right is positive); in
        // a right-to-left layout the later pages lie to the left (B119).
        val rtl = binding.workspacePager.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val logical = if (rtl) -direction else direction
        return if (logical > 0) page < pages - 1 else page > 0
    }

    // force: the dock's content changed without anything in its signature
    // moving. Two callers need it - a badge count, and the day rolling over
    // under a calendar icon - because neither lives in the prefs or the model.
    // slide: a page turn to animate, 1 when the new page comes in from the
    // right and -1 from the left; 0 rebuilds in place.
    // A page turn slides when animations are on and the dock is on screen,
    // never under a drag (its drop lookup reads the slots' places).
    private fun dockSlides(slide: Int, prefs: LauncherPrefs): Boolean {
        val wanted = slide != 0 && Animations.enabled(prefs)
        return wanted && binding.dockBar.isShown && !drag.isActive
    }

    private fun renderDock(state: LauncherUiState, force: Boolean = false, slide: Int = 0) {
        val key = dockSignature(state)
        if (!force && renderedDock == key) return
        renderedDock = key
        val prefs = state.prefs
        dockSlide.cancel()
        val leaving = if (dockSlides(slide, prefs)) dockSlide.capture() else null
        binding.dockBar.removeAllViews()
        if (!prefs.dockEnabled) {
            applyDockChrome(prefs)
            sideDockDots.show(0, 0, 0, 0)
            return
        }

        // Fewer pages than the one showing: back to the main page.
        if (dockPage >= prefs.dockPages) dockPage = 0
        val dockByRank = viewModel.dockItems().associateBy { it.rank }
        val rankBase = dockPage * prefs.dockCount
        // What each icon column has to work with, so the icon can be sized to
        // its slot rather than overflowing it. The dock's laid-out width is
        // authoritative once there is one; before that the window minus the
        // dock's own margins is the same number.
        // A side dock stands its slots in a column, the first at the bottom.
        val edge = sideDockEdge(prefs)
        val side = edge != 0
        // A row's slots are its laid-out width split up, but a width laid out
        // while the dock was a column is the column's.
        val wasColumn = binding.dockBar.orientation == android.widget.LinearLayout.VERTICAL
        binding.dockBar.orientation =
            if (side) android.widget.LinearLayout.VERTICAL else android.widget.LinearLayout.HORIZONTAL
        if (side) {
            dockSlotWidthPx = dockSlotPx(prefs, tight = true)
            dockSlotLengthPx = com.hypernova.launcher.ui.SideDock.slotLength(sideDockLengthPx(prefs), prefs.dockCount)
        } else {
            dockSlotWidthPx = dockContentWidth(prefs, laidOutIsRow = !wasColumn) / prefs.dockCount.coerceAtLeast(1)
            dockSlotLengthPx = 0
        }
        drawnDockIconBox = dockIconBoxPx(prefs)
        // An empty dock still has to be a drop target, so it never collapses
        // below a bare icon column even with every slot empty. A side dock
        // runs the window's height; each of its slots keeps that much.
        val column = drawnDockIconBox + dp(DOCK_ITEM_PADDING_V_DP * 2 + DOCK_SLOT_PADDING_V_DP * 2)
        binding.dockBar.minimumHeight = if (side) 0 else column
        val ranks = if (side) {
            com.hypernova.launcher.ui.SideDock.ranksTopDown(rankBase, prefs.dockCount)
        } else {
            (0 until prefs.dockCount).map { rankBase + it }
        }
        // The column's slots are spread down it with even space round them.
        fun spacer() = binding.dockBar.addView(
            android.widget.Space(this),
            android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        if (side) spacer()

        ranks.forEach { rank ->
            val slot = FrameLayout(this).apply {
                // No horizontal inset: the LinearLayout already spaces the
                // slots evenly, so padding here only narrowed the label - the
                // reason "Chrome" used to render as "Chro".
                setPadding(0, dp(DOCK_SLOT_PADDING_V_DP), 0, dp(DOCK_SLOT_PADDING_V_DP))
                // A corner badge (#250) reaches past its tile.
                clipChildren = false
                clipToPadding = false
                // An empty slot takes its own taps, so they don't fall
                // through to whatever lies behind the dock.
                isClickable = true
                // The drag layer turns "the slot under the finger" into a rank.
                setTag(R.id.tag_dock_rank, rank)
                if (side) minimumHeight = column
            }

            dockByRank[rank]?.let { item ->
                val itemView = viewForItem(item)
                if (itemView.parent != null) {
                    (itemView.parent as? ViewGroup)?.removeView(itemView)
                }
                // Same as the workspace rebind: never inherit the
                // drag-source hiding on a reused view - but an item whose
                // drop is still settling stays hidden until it lands.
                itemView.alpha = if (drag.isSettling(item.id)) 0f else 1f
                slot.addView(
                    itemView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        if (side) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }

            binding.dockBar.addView(
                slot,
                if (side) {
                    android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                } else {
                    android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                }
            )
            if (side) spacer()
        }
        // The slots go in at MATCH_PARENT under a wrap_content dock, so they
        // come out uniform at the tallest column's height and every icon lines
        // up whether or not its neighbour's label wrapped. The chrome goes on
        // after the slots: the height it spaces from is theirs.
        applyDockChrome(prefs)
        sideDockDots.show(
            prefs.dockPages, dockPage, edge,
            LabelStyler.wallpaperText(this, prefs)
        )
        leaving?.let { dockSlide.play(it, slide, Animations.duration(prefs, DOCK_SLIDE_MS), vertical = side) }
    }

    // Everything the dock draws from. renderDock tears the row down with
    // removeAllViews and rebuilds every slot, and it runs on every state
    // emission that gets past observeState's guard - so dragging an icon
    // around page 3 re-inflated the dock on every model write.
    //
    // The whole prefs object goes in rather than a list of the dock-relevant
    // fields: a pref change is rare and user-driven, so rebuilding on all of
    // them costs nothing, while missing one would leave the dock stale. The
    // laid-out width is in for the same reason - the icon box is sized from
    // it, and the first render can happen before the row has been measured.
    private fun dockSignature(state: LauncherUiState): List<Any?> {
        val items = viewModel.dockItems().joinToString(";") { item ->
            "${item.id}:${item.rank}:${item.label}:${item.hideLabel}:${item.packageName}/${item.className}" +
                // The swipes decide the icon's touch handling and its mark.
                ":${item.swipeAction}:${item.swipeActionDown}:${item.swipeToOpen}" +
                PausedIcon.mark(state, item) +
                FolderIconDrawable.customIconKey(item) +
                // A folder's icon is drawn from its members, which are not
                // dock items themselves, or from its own custom icon.
                if (item.itemType == ItemType.FOLDER) {
                    com.hypernova.launcher.ui.FolderPreviewKey.of(state, item.id)
                } else {
                    ""
                }
        }
        return listOf(
            state.prefs,
            state.iconGeneration,
            dockPage,
            drag.settlingItemId,
            isLandscape,
            sideDockEdge(state.prefs),
            binding.dockBar.width,
            // A matched dock draws the desktop's drawn icon, which the home
            // screen's cell decides (#383): the box changes while the prefs
            // do not, and a page resize ticks this signature.
            dockIconBoxPx(state.prefs),
            items
        )
    }

    // How wide the bottom chrome is allowed to grow in landscape: the
    // display's short edge (the width this same chrome has in portrait) with
    // some slack, so it uses the extra room without spreading across it. 0 in
    // portrait, and whenever the window is already narrower than the cap.
    private fun landscapeChromeWidthPx(): Int {
        if (!isLandscape) return 0
        val metrics = resources.displayMetrics
        val available = metrics.widthPixels - systemInsets.left - systemInsets.right
        val cap = (minOf(metrics.widthPixels, metrics.heightPixels) * LANDSCAPE_CHROME_WIDTH).toInt()
        return if (cap in 1 until available) cap else 0
    }

    // A phone (not a tablet) on its side with a dock: the dock and a search
    // bar share one row, when the dock's icons fit beside a usable bar.
    private fun phoneSideBySide(prefs: LauncherPrefs): Boolean =
        isLandscape && !com.hypernova.launcher.data.DeviceProfile.isWide(this) && prefs.dockEnabled

    private fun displayRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: android.view.Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }

    // The edge a side dock stands on (Gravity.LEFT or RIGHT), or 0 for the
    // usual row (SideDock).
    private fun sideDockEdge(prefs: LauncherPrefs): Int = com.hypernova.launcher.ui.SideDock.edge(
        isLandscape, com.hypernova.launcher.data.DeviceProfile.isWide(this), prefs.dockEnabled,
        prefs.dockSideLandscape, displayRotation(), prefs.dockSideEdge, prefs.dockSideLargePortrait
    )

    // A side dock's width: a tight icon column (label and all) with the
    // dock's thickness padding, and its background's, on both sides.
    private fun sideDockWidthPx(prefs: LauncherPrefs): Int {
        val bgPad = if (prefs.dockBgStyle == DockBgStyle.NONE) 0 else dp(DOCK_BG_PADDING_V_DP)
        val padding = dp(prefs.dockPaddingV) + bgPad
        return dockSlotPx(prefs, tight = true) + 2 * padding + sideDockDotsRoomPx(prefs, padding)
    }

    // The room a paged column's page dots take on its inner side
    // (SideDock.dotsRoom), past the padding it already has there.
    private fun sideDockDotsRoomPx(prefs: LauncherPrefs, padding: Int): Int =
        com.hypernova.launcher.ui.SideDock.dotsRoom(
            if (prefs.dockEnabled) prefs.dockPages else 0, padding,
            dp(com.hypernova.launcher.ui.SideDock.DOTS_ROOM_DP)
        )

    // How long a side dock's slots have to share: the window's height less
    // the bars, the column's margins and the dock's end padding.
    private fun sideDockLengthPx(prefs: LauncherPrefs): Int {
        val height = binding.root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        return (height - systemInsets.top - systemInsets.bottom - 2 * dp(SIDE_DOCK_MARGIN_DP) -
            2 * dp(prefs.dockPaddingH)).coerceAtLeast(1)
    }

    // The dock's icon box before any slot squeezes it.
    private fun dockBoxPx(prefs: LauncherPrefs): Int =
        (dp(ICON_BASE_DP) * LauncherModes.iconScale(prefs, if (prefs.dockMatchDesktop) prefs.iconScale else prefs.dockIconScale)).toInt()

    // A dock slot's width: roomy, about a portrait dock's spacing, or as
    // tight as an icon (and its label) still reads at.
    private fun dockSlotPx(prefs: LauncherPrefs, tight: Boolean): Int {
        val box = dockBoxPx(prefs)
        return if (tight) {
            maxOf(dp(DOCK_SLOT_TIGHT_DP), box + dp(DOCK_SLOT_TIGHT_EXTRA_DP))
        } else {
            maxOf(dp(DOCK_SLOT_ROOMY_DP), box + dp(DOCK_SLOT_ROOMY_EXTRA_DP))
        }
    }

    private class SharedRow(val bar: Int, val dock: Int)

    // The shared row's split: the dock as wide as its icons need at a roomy
    // spacing (tighter only to leave the bar its minimum), the bar the rest.
    // Splitting the row in half crammed a seven-icon dock and spread three
    // icons far apart. Null when even tight slots leave the bar too short:
    // the two stack instead.
    private fun sharedRowPx(prefs: LauncherPrefs): SharedRow? {
        val available = resources.displayMetrics.widthPixels - systemInsets.left - systemInsets.right -
            dp(SIDE_BY_SIDE_GAP_DP) * SIDE_BY_SIDE_GAPS
        val padding = 2 * dp(prefs.dockPaddingH)
        val count = prefs.dockCount.coerceAtLeast(1)
        val slot = ((available - dp(SHARED_BAR_MIN_DP) - padding) / count)
            .coerceAtMost(dockSlotPx(prefs, tight = false))
        if (slot < dockSlotPx(prefs, tight = true)) return null
        val dock = slot * count + padding
        return SharedRow(available - dock, dock)
    }

    // A landscape dock on a row of its own: no wider than roomy slots need
    // and no wider than the cap near its portrait width, so three icons
    // don't spread across the screen; but never so narrow its icons lose
    // their tight slots, up to the window.
    // A tablet keeps the cap itself: its dock has room, and its bar matches.
    private fun stackedDockWidthPx(prefs: LauncherPrefs, cap: Int): Int {
        if (com.hypernova.launcher.data.DeviceProfile.isWide(this)) return cap
        val available = resources.displayMetrics.widthPixels - systemInsets.left - systemInsets.right
        val padding = 2 * dp(prefs.dockPaddingH)
        val roomy = prefs.dockCount * dockSlotPx(prefs, tight = false) + padding
        val tight = prefs.dockCount * dockSlotPx(prefs, tight = true) + padding
        return maxOf(minOf(cap, roomy), tight).coerceAtMost(available)
    }

    // The dock's margin at each side. A dock without a background spans the
    // width, so its slots stand on the grid's columns; a
    // background floats 10dp in from the edges unless it runs edge to edge.
    private fun dockSideMarginPx(prefs: LauncherPrefs, edgeToEdge: Boolean): Int =
        if (edgeToEdge || prefs.dockBgStyle == DockBgStyle.NONE) 0 else dp(10)

    // Width the dock has for its slots: its laid-out width once it has one,
    // else the window minus the margins applyDockChrome is about to give it.
    private fun dockContentWidth(prefs: LauncherPrefs, laidOutIsRow: Boolean = true): Int {
        val laidOut = binding.dockBar.width - binding.dockBar.paddingLeft - binding.dockBar.paddingRight
        // A landscape dock's width follows its icon count and size, so the
        // last layout's width is stale the moment one of those changes.
        if (laidOutIsRow && laidOut > 0 && !isLandscape) return laidOut
        val sideMargins = 2 * (dockSideMarginPx(prefs, false) + dp(prefs.dockPaddingH)) +
            systemInsets.left + systemInsets.right
        val prefsBar = SearchBarConfig.decode(prefs.searchBarConfig).desktop
        val barShown = SearchBarPlacement.fromName(prefsBar.placement).let {
            it != SearchBarPlacement.NONE && it != SearchBarPlacement.TOP
        }
        val shared = if (barShown && phoneSideBySide(prefs)) sharedRowPx(prefs) else null
        val content = if (shared != null) {
            shared.dock - 2 * dp(prefs.dockPaddingH)
        } else {
            val window = landscapeChromeWidthPx().takeIf { it > 0 }
                ?.let { stackedDockWidthPx(prefs, it) + systemInsets.left + systemInsets.right }
                ?: resources.displayMetrics.widthPixels
            window - sideMargins
        }
        return content.coerceAtLeast(1)
    }

    // The icon box a dock item draws in. The scale rides in the box size
    // rather than in scaleX/scaleY so the row measures what it draws, and the
    // box never outgrows its slot - a seven-icon dock hands out slots narrower
    // than the 42dp base, and an oversized icon used to be clipped to them.
    override fun dockIconBoxPx(prefs: LauncherPrefs): Int {
        val box = if (prefs.dockMatchDesktop) {
            desktopDrawnIconBoxPx(prefs)
        } else {
            (dp(ICON_BASE_DP) * LauncherModes.iconScale(prefs, prefs.dockIconScale)).toInt()
        }
        val slotLimit = dockSlotWidthPx - dp(DOCK_ITEM_PADDING_H_DP * 2)
        val fitted = if (slotLimit > 0) minOf(box, slotLimit) else box
        // A side dock's slot is short as well as narrow: the box, its padding
        // and its label share the slot's length. The label's room counts the
        // gap over it (icon_label_gap), which item_icon puts above the label.
        if (dockSlotLengthPx <= 0) return fitted
        val label = if (prefs.dockLabels) {
            dp(DOCK_LABEL_ROOM_DP) + resources.getDimensionPixelSize(R.dimen.icon_label_gap)
        } else {
            0
        }
        val lengthLimit = dockSlotLengthPx - dp(DOCK_ITEM_PADDING_V_DP * 2 + DOCK_SLOT_PADDING_V_DP * 2) - label
        return if (lengthLimit > 0) minOf(fitted, lengthLimit) else fitted
    }

    // The desktop icon as the home screen actually draws it: a cell too small
    // for the icon size shrinks it into the cell (WorkspaceCanvas.IconFit),
    // and "Match desktop size" means the drawn size, not the size the bar
    // asks for - a matched dock kept the full size beside shrunken home icons
    // and looked a size larger (#383). The same arithmetic as the canvas, so
    // the two land on the same pixel. Before the home screen has been laid
    // out there is no cell to fit into; renderDock runs again once there is
    // (onCanvasRoomChanged).
    fun desktopDrawnIconBoxPx(prefs: LauncherPrefs): Int = IconFitRoom.desktopDrawnBoxPx(
        prefs.gridCols, prefs.gridRows, desktopIconBoxPx(prefs), dp(ICON_ITEM_PADDING_DP)
    )

    // The icon box a desktop item draws in, sized for the same reason. It has
    // no slot to stay inside: the canvas places an item by its centre, and a
    // big icon's item may be larger than its cell.
    override fun desktopIconBoxPx(prefs: LauncherPrefs): Int =
        (dp(ICON_BASE_DP) * LauncherModes.iconScale(prefs, prefs.iconScale)).toInt()

    // How many cells a side a desktop icon takes, and how many times the
    // desktop size its icon is drawn: 2 for a large icon.
    private fun iconSpan(item: LauncherItem): Int = if (item.isLargeIcon) LARGE_ICON_SPAN else 1

    // Dock visibility, background, scrims, the desktop search bar, and the
    // workspace/indicator insets that depend on them; guarded so repeat
    // emissions don't rebuild drawables.
    // Edge-to-edge: the window draws behind the status and navigation bars so
    // the wallpaper is unbroken. Nothing is consumed here - the drawer sheet,
    // the search overlay, the feed pane and the edit-mode overlay all run their
    // own listeners downstream of this one.
    private fun setUpEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Without SHORT_EDGES the window stops at the cutout in landscape,
        // leaving a bare strip down the camera edge. The listener below already
        // unions displayCutout() in, so content still clears the notch.
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            if (bars != systemInsets) {
                systemInsets = bars
                applyWindowInsets()
            }
            insets
        }
    }

    // Fans the current insets out to the chrome that is always present. The
    // dock, workspace, indicator and desktop bar take theirs inside
    // applyDockChrome, which already owns every margin on those views.
    private fun applyWindowInsets() {
        binding.scrimTop.updateLayoutParams { height = dp(96) + systemInsets.top }
        binding.scrimBottom.updateLayoutParams { height = dp(96) + systemInsets.bottom }
        binding.statusBarBand.updateLayoutParams { height = systemInsets.top }
        binding.navBarBand.updateLayoutParams { height = systemInsets.bottom }
        if (::drawer.isInitialized) drawer.setSystemInsets(systemInsets)
        binding.dropTargetBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = systemInsets.top + dp(16)
        }
        // applyDockChrome's guard key carries systemInsets, so this re-applies.
        applyDockChrome(viewModel.state.value.prefs)
    }

    // The side dock's edge is physical (SideDock.edge), so its gravity and
    // margins are left and right, not start and end.
    @SuppressLint("RtlHardcoded")
    private fun applyDockChrome(prefs: LauncherPrefs) {
        val edge = sideDockEdge(prefs)
        val key = listOf(
            edge,
            prefs.dockEnabled, prefs.dockBgStyle, prefs.dockBgOpacity, prefs.dockBgRadius,
            prefs.dockOverlay, prefs.showScrims, prefs.dockShadow,
            prefs.styleConfig, prefs.paletteSource, prefs.paletteSeed, prefs.themedIcons,
            prefs.searchBarConfig, prefs.searchBarWidgetId,
            // The bar as Custom glass draws with these.
            com.hypernova.launcher.data.CustomGlass.from(prefs),
            prefs.dockPaddingH, prefs.dockPaddingV, prefs.dockPages,
            prefs.dockBgBehindNav, prefs.dockBgPadding, prefs.dockSideSearchPill,
            // What a landscape dock's width is worked out from.
            prefs.dockCount, LauncherModes.iconScale(prefs, prefs.iconScale),
            LauncherModes.iconScale(prefs, prefs.dockIconScale), prefs.dockMatchDesktop,
            swipeArrowWanted(prefs), prefs.labelColor,
            prefs.pageIndicatorStyle != IndicatorStyle.NONE, prefs.pageIndicatorTouch, prefs.desktopPaddingV,
            systemInsets, dockHeightPx, isLandscape,
            // A search pill beside the side dock is as long as the window
            // is tall: a rotation applies before the new height is laid out.
            pillRootHeight(prefs, edge),
            // The At a glance band's height follows the font size, and the
            // label font its lines are measured in.
            resources.configuration.fontScale, prefs.labelFont, prefs.labelConfig
        )
        if (appliedDockChrome == key) return
        appliedDockChrome = key

        binding.dockBar.visibility =
            if (prefs.dockEnabled && !dockAutoClosed && !dockToggledOff) View.VISIBLE else View.GONE
        syncSwipeArrow(prefs)
        binding.scrimTop.visibility = if (prefs.showScrims) View.VISIBLE else View.GONE
        binding.scrimBottom.visibility =
            if (com.hypernova.launcher.ui.DockShadow.shown(prefs)) View.VISIBLE else View.GONE
        // Desktop search bar placement, resolved against the dock
        // (BottomChrome.slotFor). A WIDGET placement's widget is bound below,
        // as a Replace widget is.
        val barConfig = SearchBarConfig.decode(prefs.searchBarConfig).desktop
        val slot = BottomChrome.slotFor(
            SearchBarPlacement.fromName(barConfig.placement), prefs.dockEnabled, sideDock = edge != 0
        )
        val topBar = if (slot == BarSlot.TOP) {
            BottomChrome.topBar(resources.displayMetrics.density, systemInsets.top)
        } else {
            null
        }
        // A Replace widget takes the bar's slot; the built-in bar steps aside
        // but keeps driving the slot's geometry below.
        val barWidget = if (slot == null) null else widgets.bindSearchBarWidget(prefs)
        binding.desktopSearchWidget.visibility =
            if (barWidget == null) View.GONE else View.VISIBLE
        binding.desktopSearchBar.visibility =
            if (slot == null || barWidget != null) View.GONE else View.VISIBLE
        if (slot != null) {
            binding.desktopSearchBar.apply(
                barConfig,
                com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                    .of(com.hypernova.launcher.ui.theme.SurfaceId.SEARCH_BAR),
                com.hypernova.launcher.data.CustomGlass.from(prefs)
            )
        }
        // Search bar beside the side dock: the bar stands up next to the
        // column, and the bottom is laid out as if it had no bar at all.
        val pill = com.hypernova.launcher.ui.SideDock.pillShown(
            prefs.dockSideSearchPill, edge, slot, barWidget != null
        )
        // A phone on its side shares one row between the bar (left) and the
        // dock (right): stacked, the two took a third of the short window
        // and the grid's icons shrank to half size to fit what was left.
        val shared = if (edge == 0 && slot != null && topBar == null && phoneSideBySide(prefs)) {
            sharedRowPx(prefs)
        } else {
            null
        }
        val sideBySide = shared != null
        // Behind-nav mode drops the side and bottom margins so the background
        // slab runs flush to the window's bottom edge. Neither edge-to-edge
        // style fits a dock that has only part of a row.
        val dockBehindNav = edge == 0 && !sideBySide && prefs.dockBgBehindNav &&
            prefs.dockBgStyle != DockBgStyle.NONE &&
            slot != BarSlot.BELOW_DOCK
        // Un-inset background: the slab spans the full width and rests on the
        // navigation bar rather than floating clear of it. Behind-nav is the
        // stronger version of the same thing, so it wins.
        val dockFullBleed = edge == 0 && !sideBySide && !prefs.dockBgPadding && !dockBehindNav &&
            prefs.dockBgStyle != DockBgStyle.NONE &&
            slot != BarSlot.BELOW_DOCK
        // A background gets room above and below the icons, so they don't
        // touch its edges.
        val bgPadV = if (prefs.dockBgStyle == DockBgStyle.NONE) 0 else dp(DOCK_BG_PADDING_V_DP)
        if (edge != 0) {
            // A column: the end padding runs along it, the thickness across.
            // A paged one has room for its page dots on the side facing the
            // page (sideDockWidthPx counts it too).
            val across = dp(prefs.dockPaddingV) + bgPadV
            val dots = sideDockDotsRoomPx(prefs, across)
            binding.dockBar.setPadding(
                across + if (edge == Gravity.RIGHT) dots else 0, dp(prefs.dockPaddingH),
                across + if (edge == Gravity.LEFT) dots else 0, dp(prefs.dockPaddingH)
            )
        } else {
            binding.dockBar.setPadding(
                dp(prefs.dockPaddingH) + if (dockBehindNav) systemInsets.left else 0,
                dp(prefs.dockPaddingV) + bgPadV,
                dp(prefs.dockPaddingH) + if (dockBehindNav) systemInsets.right else 0,
                dp(prefs.dockPaddingV) + bgPadV + if (dockBehindNav) systemInsets.bottom else 0
            )
        }
        val density = resources.displayMetrics.density
        val arrowWanted = swipeArrowWanted(prefs)
        val arrow = if (arrowWanted) {
            SwipeArrowDrawable(density, LabelStyler.wallpaperText(this, prefs))
        } else {
            null
        }
        // Heights above the window bottom for the dock, the bar, the arrow,
        // the page indicator and the workspace's floor (BottomChrome). Before
        // the dock's first layout the old fixed bar height stands in;
        // behind-nav folds the navigation bar into the dock's own padding, so
        // the laid-out height counts it already.
        val chrome = BottomChrome.layout(
            BottomChrome.Spec(
                density = density,
                landscape = isLandscape,
                navInset = systemInsets.bottom,
                // A side dock leaves the bottom as a dockless home screen has it.
                dockEnabled = prefs.dockEnabled && edge == 0,
                dockOverlay = prefs.dockOverlay,
                dockBehindNav = dockBehindNav,
                dockFullBleed = dockFullBleed,
                dockHeight = dockHeightPx.takeIf { it > 0 } ?: dp(72),
                dockIconInset = binding.dockBar.paddingTop + dp(DOCK_SLOT_PADDING_V_DP + DOCK_ITEM_PADDING_V_DP),
                dockBare = prefs.dockBgStyle == DockBgStyle.NONE,
                slot = if (pill) null else slot,
                arrowWanted = arrowWanted,
                arrowHeight = arrow?.intrinsicHeight ?: 0,
                indicatorOn = prefs.pageIndicatorStyle != IndicatorStyle.NONE,
                pagePadding = pagePaddingVPx(prefs.desktopPaddingV, density, isLandscape),
                sideBySide = sideBySide
            )
        )
        val dockParams = binding.dockBar.layoutParams as ViewGroup.MarginLayoutParams
        // A side dock: a column down its edge, between the bars.
        val sideMargin = dp(SIDE_DOCK_MARGIN_DP)
        dockParams.height = if (edge != 0) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        dockParams.topMargin = if (edge != 0) systemInsets.top + sideMargin else resources.getDimensionPixelSize(R.dimen.space_ms)
        dockParams.bottomMargin = if (edge != 0) systemInsets.bottom + sideMargin else chrome.dockBottom
        val dockSideMargin = dockSideMarginPx(prefs, dockBehindNav || dockFullBleed)
        dockParams.leftMargin = if (dockBehindNav) 0 else dockSideMargin + systemInsets.left
        dockParams.rightMargin = if (dockBehindNav) 0 else dockSideMargin + systemInsets.right
        // Landscape: the slots share the bar's width by weight, so a bar that
        // spans a window twice as wide leaves the same icons stranded a
        // half-screen apart. Cap the bar near its portrait width and centre
        // it, so the dock reads as one row rather than a scattered line. The
        // edge-to-edge background styles are the exception - a slab that
        // stops short of the edges is not the thing they are asking for.
        val dockCap = landscapeChromeWidthPx()
        if (edge != 0) {
            dockParams.width = sideDockWidthPx(prefs)
            dockParams.leftMargin = if (edge == Gravity.LEFT) systemInsets.left + sideMargin else 0
            dockParams.rightMargin = if (edge == Gravity.RIGHT) systemInsets.right + sideMargin else 0
            (dockParams as? androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)
                ?.gravity = edge or Gravity.CENTER_VERTICAL
        } else if (shared != null) {
            dockParams.width = shared.dock
            // The bar's 16dp, mirrored at the other edge.
            dockParams.rightMargin = dp(SIDE_BY_SIDE_GAP_DP) + systemInsets.right
            (dockParams as? androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)
                ?.gravity = Gravity.BOTTOM or Gravity.END
        } else if (dockCap > 0 && !dockBehindNav && !dockFullBleed) {
            dockParams.width = stackedDockWidthPx(prefs, dockCap)
            (dockParams as? androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)
                ?.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        } else {
            dockParams.width = ViewGroup.LayoutParams.MATCH_PARENT
            (dockParams as? androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)
                ?.gravity = Gravity.BOTTOM
        }
        binding.dockBar.layoutParams = dockParams

        val barParams = binding.desktopSearchBar.layoutParams as ViewGroup.MarginLayoutParams
        barParams.bottomMargin = if (topBar != null) 0 else chrome.barBottom
        barParams.topMargin = topBar?.barTop ?: 0
        // The page, its indicator and the bar keep clear of a side dock's
        // column, unless the dock floats over the page.
        // A pill standing beside the column is kept clear of the same way.
        val pillThickness = dp(BottomChrome.SEARCH_BAR_HEIGHT_DP)
        val pillReserve = if (pill && !prefs.dockOverlay) pillThickness + sideMargin else 0
        val sideReserve = if (edge != 0 && !prefs.dockOverlay) sideDockWidthPx(prefs) + sideMargin + pillReserve else 0
        val reserveLeft = if (edge == Gravity.LEFT) sideReserve else 0
        val reserveRight = if (edge == Gravity.RIGHT) sideReserve else 0
        barParams.leftMargin = dp(16) + systemInsets.left + reserveLeft
        barParams.rightMargin = dp(16) + systemInsets.right + reserveRight
        // Same landscape cap the dock takes: a search field running the full
        // width of a landscape window is a very long, very empty box.
        // Side by side it takes what the dock leaves of the row, at the start.
        var barWidth = when {
            shared != null -> shared.bar
            dockCap > 0 -> dockCap
            else -> ViewGroup.LayoutParams.MATCH_PARENT
        }
        val barEdge = if (topBar != null) Gravity.TOP else Gravity.BOTTOM
        var barGravity = when {
            shared != null -> barEdge or Gravity.START
            dockCap > 0 -> barEdge or Gravity.CENTER_HORIZONTAL
            else -> barEdge
        }
        if (pill) {
            // Laid out lying down, centred on the column's height, then
            // turned a quarter about its centre (SideDock.pillRotation): the
            // margin puts that centre half a bar in from the column's inner
            // side, a side-dock gap clear of it.
            val height = binding.root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            val column = height - systemInsets.top - systemInsets.bottom - 2 * sideMargin
            val length = com.hypernova.launcher.ui.SideDock.pillLength(column, dp(SIDE_PILL_MAX_LENGTH_DP))
            val inset = if (edge == Gravity.LEFT) systemInsets.left else systemInsets.right
            val offset = inset + sideMargin + sideDockWidthPx(prefs) + sideMargin
            val margin = com.hypernova.launcher.ui.SideDock.pillMargin(offset, pillThickness, length)
            barParams.leftMargin = if (edge == Gravity.LEFT) margin else 0
            barParams.rightMargin = if (edge == Gravity.RIGHT) margin else 0
            barParams.topMargin = systemInsets.top + sideMargin
            barParams.bottomMargin = systemInsets.bottom + sideMargin
            barWidth = length
            barGravity = edge or Gravity.CENTER_VERTICAL
        }
        binding.desktopSearchBar.rotation = if (pill) {
            com.hypernova.launcher.ui.SideDock.pillRotation(
                resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            )
        } else {
            0f
        }
        barParams.width = barWidth
        (barParams as? androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)
            ?.gravity = barGravity
        binding.desktopSearchBar.layoutParams = barParams
        binding.desktopSearchWidget.layoutParams =
            (binding.desktopSearchWidget.layoutParams as ViewGroup.MarginLayoutParams).apply {
                bottomMargin = barParams.bottomMargin
                topMargin = barParams.topMargin
                leftMargin = barParams.leftMargin
                rightMargin = barParams.rightMargin
                width = barWidth
                (this as? androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)
                    ?.gravity = barGravity
            }

        if (arrow != null) {
            binding.dockSwipeIndicator.setImageDrawable(arrow)
            binding.dockSwipeIndicator.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = chrome.arrowBottom
            }
        }
        // At a glance (#128): a band of its own at the top, under a top
        // search bar if there is one, and the workspace starts below it, as
        // it does below that bar; every page keeps its rows.
        val glanceOn = com.hypernova.launcher.ui.GlanceHeader.enabled(prefs)
        val glancePlace = if (glanceOn) {
            com.hypernova.launcher.ui.GlanceHeader.place(
                systemInsets.top, topBar?.pagerTop,
                com.hypernova.launcher.ui.GlanceHeader.heightPx(
                    density, resources.configuration.fontScale, binding.glanceHeader.linesHeight(prefs)
                )
            )
        } else {
            null
        }
        binding.glanceHeader.visibility = if (glancePlace != null) View.VISIBLE else View.GONE
        if (glancePlace != null) {
            // It keeps clear of a side dock's column, and a pill beside it,
            // even when the dock floats over the page: drawn above the dock,
            // it would cover its first slots and take their taps.
            val glanceSide = if (edge != 0) {
                sideDockWidthPx(prefs) + sideMargin + if (pill) pillThickness + sideMargin else 0
            } else {
                0
            }
            binding.glanceHeader.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = glancePlace.top
                height = glancePlace.pagerTop - glancePlace.top
                leftMargin = systemInsets.left + if (edge == Gravity.LEFT) glanceSide else 0
                rightMargin = systemInsets.right + if (edge == Gravity.RIGHT) glanceSide else 0
            }
        }
        val pagerParams = binding.workspacePager.layoutParams as ViewGroup.MarginLayoutParams
        pagerParams.bottomMargin = chrome.pagerBottom
        pagerParams.topMargin = glancePlace?.pagerTop ?: topBar?.pagerTop ?: systemInsets.top
        pagerParams.leftMargin = systemInsets.left + reserveLeft
        pagerParams.rightMargin = systemInsets.right + reserveRight
        binding.workspacePager.layoutParams = pagerParams
        // The list-style home (#134) stands exactly where the pages do.
        binding.listHome.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = pagerParams.topMargin
            bottomMargin = pagerParams.bottomMargin
            leftMargin = pagerParams.leftMargin
            rightMargin = pagerParams.rightMargin
        }
        val indicatorParams = binding.pageIndicator.layoutParams as ViewGroup.MarginLayoutParams
        // Taking touches it stands 48dp tall for a finger, its marks
        // centred on the same line as at its usual 24dp.
        val indicatorHeight = dp(
            (if (prefs.pageIndicatorTouch) PageIndicatorView.TOUCH_HEIGHT_DP else PageIndicatorView.HEIGHT_DP).toInt()
        )
        indicatorParams.height = indicatorHeight
        indicatorParams.bottomMargin =
            chrome.indicatorBottom - (indicatorHeight - dp(PageIndicatorView.HEIGHT_DP.toInt())) / 2
        indicatorParams.leftMargin = systemInsets.left + reserveLeft
        indicatorParams.rightMargin = systemInsets.right + reserveRight
        binding.pageIndicator.layoutParams = indicatorParams

        // The Home surface: a color over the wallpaper, under everything on the
        // home screen. Transparent until one is picked, so the wallpaper shows.
        binding.root.setBackgroundColor(
            com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                .of(com.hypernova.launcher.ui.theme.SurfaceId.HOME).surface
        )
        val resolvedDock = com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
            .of(com.hypernova.launcher.ui.theme.SurfaceId.DOCK)
        binding.dockBar.background = when (prefs.dockBgStyle) {
            DockBgStyle.NONE -> null
            DockBgStyle.ROUNDED -> dockBackgroundDrawable(
                resolvedDock, dp(prefs.dockBgRadius).toFloat(), dockBehindNav || dockFullBleed
            )
            DockBgStyle.SQUARE -> dockBackgroundDrawable(resolvedDock, 0f, dockBehindNav || dockFullBleed)
        }
    }

    private fun dockBackgroundDrawable(
        resolved: com.hypernova.launcher.ui.theme.ResolvedSurface,
        defaultRadius: Float,
        squareBottom: Boolean = false
    ): android.graphics.drawable.Drawable {
        // Behind-nav squares the bottom corners of the default shape.
        val radii = if (squareBottom) floatArrayOf(defaultRadius, defaultRadius, 0f, 0f) else null
        return com.hypernova.launcher.ui.theme.SurfaceShapes.background(resolved.surface, radii, defaultRadius)
    }

    private fun openDrawer(forSearch: Boolean = false) {
        animateWallpaperZoom(1f)
        drawer.open(forSearch)
    }

    // Ramp the wallpaper zoom toward target (0 = normal, 1 = zoomed out).
    // Zooming in requires the pref; restoring to 0 is always allowed so a
    // mid-open pref flip can't strand a zoomed wallpaper.
    override fun animateWallpaperZoom(target: Float) {
        if (wallpaperZoomBroken) return
        val method = com.hypernova.launcher.ui.WallpaperZoom.method ?: return
        val prefs = viewModel.state.value.prefs
        if (target > 0f && (!prefs.wallpaperZoom || !Animations.enabled(prefs))) return
        val token = binding.root.windowToken ?: return
        if (target == wallpaperZoomTarget) return
        wallpaperZoomTarget = target
        wallpaperZoomAnimator?.cancel()
        // Sent from a background thread (WallpaperOffsets): each is a binder
        // call, per frame of the ramp. A service that throws stops the zoom.
        val onFail: () -> Unit = {
            wallpaperZoomBroken = true
            wallpaperZoomAnimator?.cancel()
        }
        if (!Animations.enabled(prefs)) {
            // Restore-to-0 still applies (a mid-open pref flip can't strand a
            // zoomed wallpaper), just without the ramp.
            wallpaperZoomValue = target
            com.hypernova.launcher.ui.WallpaperOffsets.zoom(this, token, method, target, onFail)
            return
        }
        wallpaperZoomAnimator = android.animation.ValueAnimator.ofFloat(wallpaperZoomValue, target).apply {
            duration = Animations.duration(prefs, WALLPAPER_ZOOM_MS)
            addUpdateListener { animator ->
                wallpaperZoomValue = animator.animatedValue as Float
                com.hypernova.launcher.ui.WallpaperOffsets.zoom(
                    this@LauncherActivity, token, method, wallpaperZoomValue, onFail
                )
            }
            start()
        }
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    private fun expandNotificationShade() {
        val statusBarService = getSystemService("statusbar") ?: return
        val statusBarManagerClass = runCatching {
            Class.forName("android.app.StatusBarManager")
        }.getOrElse { error ->
            Log.w("Hypernova", "Unable to resolve StatusBarManager", error)
            return
        }

        val candidateMethods = listOf("expandNotificationsPanel", "expand")
        var lastError: Throwable? = null

        for (methodName in candidateMethods) {
            val method = runCatching {
                statusBarManagerClass.getMethod(methodName)
            }.getOrNull() ?: runCatching {
                statusBarManagerClass.getDeclaredMethod(methodName).apply { isAccessible = true }
            }.getOrNull()

            if (method != null) {
                val result = runCatching { method.invoke(statusBarService) }
                if (result.isSuccess) {
                    return
                }
                lastError = result.exceptionOrNull()
            }
        }

        Log.w("Hypernova", "Unable to expand notification shade from launcher", lastError)
    }

    private fun hideDrawer(instant: Boolean = false) {
        drawer.hide(instant)
    }

    // Everything the home screen can have standing over its default page:
    // menus, popups, edit mode, the page previews, a widget resize frame, the
    // feed, the drawer, search and move mode - then the page itself. Two
    // callers: the home press, and the screen turning off (which keeps the
    // page, as does a press made in another app).
    //
    // Returns whether any of it was actually open, which the home press needs
    // to tell a press with a job to do from a second press with none.
    // keepDrawer spares the drawer alone (the drawerAutoClose pref), keepPage
    // the page (a press that only closed the private space's unlock prompt),
    // and animate = false makes the whole reset instant, for a screen nobody
    // is looking at.
    private fun resetToHome(animate: Boolean, keepDrawer: Boolean, keepPage: Boolean = false): Boolean {
        var closed = false
        // A theme change's place not yet put back (#106) keeps what this
        // reset would have kept: the page with keepPage, the drawer with
        // keepDrawer. Its folder stays closed.
        keptPlace = keptPlace?.keptThrough(keepPage, keepDrawer)
        // Home closes a choice menu as it does every other menu (B70).
        com.hypernova.launcher.ui.ChoiceMenu.dismissCurrent()
        homeMenuDialog?.let {
            it.dismiss()
            closed = true
        }
        homeMenuDialog = null
        drag.activeItemPopup?.let {
            it.dismiss()
            closed = true
        }
        drag.activeItemPopup = null
        activeFolderPopup?.let {
            it.dismiss()
            closed = true
        }
        activeFolderPopup = null
        if (widgets.dismissWidgetPopup()) closed = true
        if (::editMode.isInitialized && editMode.isOpen) {
            editMode.exit()
            closed = true
        }
        if (desktopPreviews.isShowing) {
            desktopPreviews.dismiss()
            closed = true
        }
        if (widgets.dismissResizeFrame()) closed = true
        reopenDockIfAutoClosed()
        if (::feed.isInitialized && feed.isOpen) {
            feed.close()
            closed = true
        }
        // A drawer already sliding shut isn't closed by this press: its Home
        // action (open the drawer, by default) runs and turns it round.
        if (::drawer.isInitialized && drawer.isExpanded && !drawer.isClosing) {
            closed = true
            if (!keepDrawer) hideDrawer(instant = !animate)
        }
        if (::search.isInitialized && search.isOpen) {
            search.hide()
            closed = true
        }
        if (!keepPage) binding.workspacePager.setCurrentItem(defaultPagePosition(), animate)
        // The list-style home (#134): its edit mode ends, and Home puts the
        // list back at its top as it puts the pager back on its home page.
        if (binding.listHome.isEditing) {
            binding.listHome.exitEdit()
            closed = true
        }
        if (!keepPage && binding.listHome.isVisible) binding.listHome.onHome()
        rewriteSavedPlace()
        return closed
    }

    // Where the model's default page sits in the pager (centred when looping).
    private fun defaultPagePosition(): Int {
        val model = viewModel.state.value.model
        return workspaceAdapter.centerPosition(model.defaultPage.coerceIn(0, model.pageCount - 1))
    }

    // Settings' Add card chose a widget: the feed opens and the picker comes
    // up over it (only the launcher can bind one). True when the intent was
    // that hand-off. Only Settings' own, never another app's intent: the
    // extra alone could open the feed and its widget picker (B40).
    private fun handleAddFeedWidget(intent: Intent): Boolean {
        if (!intent.getBooleanExtra(EXTRA_ADD_FEED_WIDGET, false)) return false
        intent.removeExtra(EXTRA_ADD_FEED_WIDGET)
        val fromSettings = addFeedWidgetRequested
        addFeedWidgetRequested = false
        if (fromSettings && viewModel.state.value.prefs.feedEnabled) {
            com.hypernova.launcher.ui.OpenDialogs.dismissAll(this)
            feed.open(arriving = false)
            cards.addWidget()
        }
        return true
    }

    // Settings' search bar Placement chose Widget with none picked yet: the
    // home screen comes up with the search widget picker over it (only the
    // launcher can bind one), the long-press Replace's own. True when the
    // intent was that hand-off; only Settings' own is acted on, as with
    // handleAddFeedWidget. The drawer (kept open behind Settings when
    // drawerAutoClose is off), the feed and search all close first, as a
    // home press would, so the picker and the widget it binds land on the
    // home screen rather than under one of them. The page stays put.
    private fun handleSearchBarWidgetPick(intent: Intent): Boolean {
        if (!intent.getBooleanExtra(EXTRA_PICK_SEARCH_BAR_WIDGET, false)) return false
        intent.removeExtra(EXTRA_PICK_SEARCH_BAR_WIDGET)
        val fromSettings = searchBarWidgetRequested
        searchBarWidgetRequested = false
        if (fromSettings) {
            com.hypernova.launcher.ui.OpenDialogs.dismissAll(this)
            resetToHome(animate = false, keepDrawer = false, keepPage = true)
            widgets.showSearchWidgetPicker()
        }
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Guest mode (#133): Home runs no action and opens nothing; a
        // dialog left over the guest screen goes.
        if (guestShowing || guestStore.state.value.active) {
            com.hypernova.launcher.ui.OpenDialogs.dismissAll(this)
            return
        }
        // Settings' Add card chose a widget: the feed opens and the picker
        // comes up over it (only the launcher can bind one).
        if (handleAddFeedWidget(intent)) return
        // Settings' search bar Placement > Widget: the search widget picker.
        if (handleSearchBarWidgetPick(intent)) return
        // Home press re-delivers MAIN/HOME to the singleTask instance: drawer
        // and menus close. cameFromBackground separates the two presses that
        // land here: one made on the home screen itself, and one made in another
        // app to get back to it. Only the first is a home press "on" the
        // launcher, and only it goes to the default page; from an app home
        // comes back on the page the user left (#317), unless Return to
        // default page is on.
        val cameFromBackground = startedSinceResume
        val onHome = pressedOnHome(intent)
        val keepDrawerOpen = keepDrawerForHomePress(cameFromBackground)
        // Read before the reset moves the pager off it.
        // The dock counts too: a press on home with the dock on a side page
        // brings it back to its main page rather than running the action.
        // A dock page only counts while the dock is on: one left over from
        // before it was switched off swallowed the first Home press.
        val wasOnDefaultPage = binding.workspacePager.currentItem == defaultPagePosition() &&
            (dockPage == 0 || !viewModel.state.value.prefs.dockEnabled)
        // Whether this press had a job of its own. Anything dismissed by the
        // reset is what the press was for, so the home-button action stays out
        // of it.
        // A sheet or dialog left open is one too: the Edit sheet stayed up
        // and the drawer opened behind it (#91). `or`, so both run.
        // A private space card still waiting on its unlock is called off too,
        // and a swipe home over its unlock prompt is that prompt's close:
        // the home screen stays on its page under it (#135), even when the
        // prompt finished as the swipe began and the launcher is already
        // back in front.
        val promptClosed = privateSpaceCard.cancelPending()
        // With animations off (the launcher's or the system's) home lands
        // at once instead of scrolling past every page in between (#123).
        // From another app the launcher wasn't showing: whatever it closes
        // closes at once (#292), and the page stays put, or with Return to
        // default page on lands on the default page at once, as Launcher3's
        // does: scrolled, a slow return showed the pages in between (#292).
        val keepPage = keepPageForHomePress(onHome, promptClosed)
        val scroll = Animations.scrollPages(viewModel.state.value.prefs) && !cameFromBackground &&
            !movesPageUnseen(onHome, keepPage)
        // A folder card the same swipe closed on its first touch (#110), read
        // after the reset, whose own closes don't count twice.
        val closed = com.hypernova.launcher.ui.OpenDialogs.dismissAll(this) or
            resetToHome(animate = scroll, keepDrawer = keepDrawerOpen, keepPage = keepPage) or
            cardSwipeClose.takeFor(SystemClock.uptimeMillis()) or promptClosed
        // A press on the home screen itself also slides the dock back to its
        // main page. One made in another app leaves it, unless onStop already
        // put it there (Remember position off).
        if (onHome && !promptClosed) showMainDockPage(animate = scroll)
        // The double-home action: pressing home when there was nothing to
        // close and nowhere to scroll runs the configured action instead of
        // no-opping. homeButtonAction supersedes the legacy homeSearch flag
        // ("" derives from it), and dispatch reuses the gesture action path.
        // Three things have to hold for the press to count as that second
        // press: the launcher was already what the user was looking at (a
        // press made in another app is how you GET home, not a press on it),
        // it was already showing the main page, and nothing above needed
        // closing - a drag in flight included.
        val prefs = viewModel.state.value.prefs
        val reachedHome = wasOnDefaultPage || !prefs.homeButtonOnMainPage
        if (onHome && reachedHome && !closed && !drag.isActive) {
            actions.run(HomeButtonAction.effective(prefs.homeButtonAction, prefs.homeSearch))
        }
    }

    // Back on an idle home screen runs its bound action (None by default).
    // A folder or the home menu holds focus and takes Back itself; they and a
    // drag in flight are checked here too, so the action never runs under one.
    private fun runBackButtonAction() {
        val somethingOpen = activeFolderPopup?.isShowing == true ||
            homeMenuDialog?.isShowing == true || drag.isActive
        BackButtonAction.forPress(viewModel.state.value.prefs.backButtonAction, somethingOpen)
            ?.let { actions.run(it) }
    }

    // A home press made on the home screen: the launcher was in front, with
    // its window focused for a moment, and no bring to front: a swipe home from the
    // system's recents screen sends more home intents after the launcher has
    // resumed but before it has focus, which went to the default page and ran
    // the home-button action (#317).
    private fun pressedOnHome(intent: Intent): Boolean =
        !startedSinceResume && hasWindowFocus() &&
            SystemClock.uptimeMillis() - focusGainedAt > HOME_FOCUS_SETTLE_MS &&
            intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT == 0

    // Whether a home press leaves the page where it is: one that only closed
    // the private space's unlock prompt does, and so does one made in another
    // app unless Return to default page is on (#317).
    private fun keepPageForHomePress(onHome: Boolean, promptClosed: Boolean): Boolean =
        promptClosed || (!onHome && !viewModel.state.value.prefs.homeReturnToDefaultPage)

    // A page change the user didn't ask for on the home screen itself (Return
    // to default page), made at once rather than scrolled.
    private fun movesPageUnseen(onHome: Boolean, keepPage: Boolean): Boolean = !onHome && !keepPage

    // Whether a home press spares the drawer. drawerAutoClose off keeps a
    // drawer that stayed open behind a launched app open on return home, when
    // Remember position is on; with it off the press closes that drawer at
    // once, so the next open lands on the default tab at the top (#275). A
    // home press while the launcher itself is frontmost resets it like any
    // launcher.
    private fun keepDrawerForHomePress(cameFromBackground: Boolean): Boolean {
        val prefs = viewModel.state.value.prefs
        if (!cameFromBackground || prefs.drawerAutoClose) return false
        if (!prefs.drawerRememberPosition && ::drawer.isInitialized && drawer.isExpanded) {
            hideDrawer(instant = true)
        }
        return prefs.drawerRememberPosition
    }

    // An app picked for Pause before opening (#123) first shows the pause,
    // wherever it is opened from in the launcher; Open anyway opens it. A
    // gesture or swipe action set before the app switched its launcher
    // entry asks about the entry it opens now.
    private fun launchApp(target: LaunchableApp, anchor: View? = null) {
        val app = viewModel.launchedAs(target)
        if (viewModel.pausesBeforeOpening(app)) {
            showLaunchPause(app)
        } else {
            launchAppNow(app, anchor)
        }
    }

    // The pause up now, at most one.
    private var launchPause: com.hypernova.launcher.ui.LaunchPause.Screen? = null

    // `open` runs on Open anyway: the launch itself, or Relaunch's close and
    // launch, so Not now leaves the app as it was.
    private fun showLaunchPause(app: LaunchableApp, open: () -> Unit = { launchAppNow(app, null) }) {
        if (launchPause?.isShowing == true) return
        val label = com.hypernova.launcher.ui.LaunchPause.title(
            viewModel.overrideFor(app).customLabel, app.label
        ) { viewModel.rawLabelOf(app) }
        val screen = com.hypernova.launcher.ui.LaunchPause.Screen(
            this, label,
            runLogged("draw pause icon") { viewModel.appCatalog().iconFor(app) }.getOrNull(),
            com.hypernova.launcher.ui.LaunchPause.seconds(viewModel.state.value.prefs),
            onOpen = {
                launchPause = null
                open()
            },
            // Not now: back to the home screen, its page kept.
            onNotNow = {
                launchPause = null
                resetToHome(animate = true, keepDrawer = false, keepPage = true)
            }
        )
        launchPause = screen
        screen.show()
        lifecycleScope.launch {
            val count = runCatching { viewModel.launchesToday(app) }.getOrNull()
            if (launchPause === screen) screen.showCount(count)
        }
    }

    private fun launchAppNow(app: LaunchableApp, anchor: View?) {
        launchWithAnimation(anchor) { bounds, options ->
            runLogged("launch app") {
                viewModel.appCatalog().launchFollowing(app, bounds, options)
            }.onSuccess { launched ->
                viewModel.noteLaunch(launched)
                maybeAutoCloseDock()
                maybeAutoCloseDrawer()
            }.onFailure {
                Toast.makeText(this, getString(R.string.unable_to_launch, app.label), Toast.LENGTH_SHORT).show()
            }.isSuccess
        }
    }

    // drawerAutoClose: the drawer slides away behind the opening app or
    // shortcut; off keeps it open, so returning to the launcher (back/recents)
    // lands back in the drawer - and the screen turning off while that app is
    // in front leaves it alone too. A launch with no drawer open (home, dock,
    // gestures, the feed) leaves this nothing to do.
    private fun maybeAutoCloseDrawer() {
        if (!::drawer.isInitialized || !drawer.isExpanded) return
        if (viewModel.state.value.prefs.drawerAutoClose) {
            hideDrawer()
        } else {
            drawerKeptBehindLaunch = true
        }
    }

    // Overlay-only auto-close: the dock hides after a launch and reappears
    // when home is re-entered (onNewIntent/onResume).
    private fun maybeAutoCloseDock() {
        val prefs = viewModel.state.value.prefs
        if (!prefs.dockEnabled || !prefs.dockOverlay || !prefs.dockAutoClose) return
        dockAutoClosed = true
        binding.dockBar.visibility = View.GONE
        syncSwipeArrow(prefs)
    }

    private fun reopenDockIfAutoClosed() {
        if (!dockAutoClosed) return
        dockAutoClosed = false
        if (viewModel.state.value.prefs.dockEnabled && !dockToggledOff) {
            binding.dockBar.visibility = View.VISIBLE
        }
        syncSwipeArrow(viewModel.state.value.prefs)
    }

    // TOGGLE_DOCK action: transient visibility flip, mirroring the overlay
    // auto-close behavior (reserved margins stay, so no workspace relayout).
    private fun toggleDock() {
        if (!viewModel.state.value.prefs.dockEnabled) return
        dockToggledOff = !dockToggledOff
        binding.dockBar.visibility =
            if (dockToggledOff || dockAutoClosed) View.GONE else View.VISIBLE
        syncSwipeArrow(viewModel.state.value.prefs)
    }

    // The swipe indicator belongs to a swipe up that opens the drawer, and
    // points at the dock: it is only wanted with both.
    private fun swipeArrowWanted(prefs: LauncherPrefs): Boolean =
        prefs.drawerSwipeIndicator && prefs.dockEnabled &&
            GestureDefaults.swipeUpOpensDrawer(prefs.gestureBindings)

    // It hides and comes back with the dock (auto-close, the dock toggle),
    // keeping its strip as the dock keeps its margins.
    private fun syncSwipeArrow(prefs: LauncherPrefs) {
        binding.dockSwipeIndicator.visibility =
            if (swipeArrowWanted(prefs) && binding.dockBar.visibility == View.VISIBLE) View.VISIBLE else View.GONE
    }

    // The app-open transition. Single choke point: every app, shortcut and
    // intent launch routes through here, so the launchAnimation pref and the
    // disable-animations switch apply everywhere. [launch] starts the app
    // with the icon's screen bounds and the transition's options, and says
    // whether it did. Circle and Adaptive icon play their launcher-side part
    // first (LaunchPrelude) and launch as it ends.
    private fun launchWithAnimation(item: View?, launch: (Rect?, android.os.Bundle?) -> Boolean) {
        // A tap while another launch's prelude plays.
        if (launchPrelude.isBusy) return
        val prefs = viewModel.state.value.prefs
        // With animations off (or the system's transitions removed, while
        // the launcher follows them): no transition at all.
        val none = if (Animations.launchTransition(prefs)) null else
            android.app.ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
        // From the icon, as Launcher3's opens, rather than the whole item: a
        // desktop icon spans its cell, label and all.
        val anchor = item?.findViewById<View>(R.id.icon) ?: item?.findViewById<View>(R.id.appIcon) ?: item
        if (anchor == null || anchor.width == 0 || anchor.height == 0) {
            launch(null, none)
            return
        }
        val bounds = anchor.screenRect()
        if (none != null) {
            launch(bounds, none)
            return
        }
        val style = prefs.launchAnimation
        // An icon sized but waiting on a layout pass (a Mosaic card's corner
        // icon, just rebound) can't be drawn yet: it opens with the plain
        // zoom from its bounds instead.
        val snapshot = if (anchor.isLaidOut && (style == LaunchAnimation.CIRCLE || style == LaunchAnimation.ADAPTIVE_ICON)) {
            runLogged("draw launch icon") { anchor.drawToBitmap() }.getOrNull()
        } else {
            null
        }
        if (snapshot == null) {
            launch(bounds, runLogged("build launch options") { launchOptions(style, anchor) }.getOrNull())
            return
        }
        val root = IntArray(2).also { binding.root.getLocationOnScreen(it) }
        val rect = android.graphics.RectF(bounds).apply { offset(-root[0].toFloat(), -root[1].toFloat()) }
        if (style == LaunchAnimation.CIRCLE) {
            val color = viewModel.appCatalog().dominantColorOf(snapshot) ?: android.graphics.Color.WHITE
            launchPrelude.circle(rect.centerX(), rect.centerY(), color, Animations.duration(prefs, CIRCLE_FILL_MS)) {
                if (!launch(bounds, launchOptions(style, anchor))) launchPrelude.clear()
            }
        } else {
            // The press ripple would stay behind as a gray tile where the
            // lifted icon was.
            item?.let {
                it.isPressed = false
                it.jumpDrawablesToCurrentState()
            }
            // The tapped item's height stands in for Launcher3's cell height.
            val cellHeight = (item ?: anchor).height.toFloat()
            launchPrelude.liftIcon(anchor, rect, snapshot, cellHeight, Animations.factor(prefs)) { from ->
                val scaleUp = android.app.ActivityOptions.makeScaleUpAnimation(
                    binding.root, from.left, from.top, from.width(), from.height()
                ).toBundle()
                if (!launch(bounds, scaleUp)) launchPrelude.clear()
            }
        }
    }

    // Each style's options. Circle's is the fade the
    // app opens with once its circle has filled the screen; Adaptive icon
    // falls back to the plain scale-up when its icon can't be pictured.
    private fun launchOptions(style: LaunchAnimation, anchor: View): android.os.Bundle = when (style) {
        LaunchAnimation.SYSTEM, LaunchAnimation.REVEAL -> android.app.ActivityOptions
            .makeClipRevealAnimation(anchor, 0, 0, anchor.width, anchor.height)
        LaunchAnimation.ADAPTIVE_ICON, LaunchAnimation.ZOOM -> android.app.ActivityOptions
            .makeScaleUpAnimation(anchor, 0, 0, anchor.width, anchor.height)
        LaunchAnimation.CIRCLE -> android.app.ActivityOptions
            .makeCustomAnimation(this, R.anim.launch_fade_enter, R.anim.launch_fade_exit)
        LaunchAnimation.SLIDE_UP -> android.app.ActivityOptions
            .makeCustomAnimation(this, R.anim.launch_slide_up_enter, R.anim.launch_slide_up_exit)
        LaunchAnimation.BLINK -> android.app.ActivityOptions
            .makeCustomAnimation(this, R.anim.launch_blink_enter, R.anim.launch_blink_exit)
        LaunchAnimation.SLIDE_LEFT -> android.app.ActivityOptions
            .makeCustomAnimation(this, R.anim.launch_slide_left_enter, R.anim.launch_slide_left_exit)
    }.toBundle()

    private fun launchItem(item: LauncherItem, anchor: View? = null) {
        if (item.placeholder) {
            offerPlaceholderApp(item)
            return
        }
        when (item.itemType) {
            ItemType.FOLDER -> showFolderPopup(anchor ?: binding.root, item)
            ItemType.WIDGET -> Unit
            ItemType.APP -> item.toLaunchableApp()?.let { launchApp(it, anchor) }
            ItemType.SHORTCUT -> {
                val uri = item.intentUri
                when {
                    uri != null -> {
                        val action = com.hypernova.launcher.gesture.ActionShortcut.decode(uri)
                        if (action != null) actions.run(action, anchor) else launchIntentUri(uri, anchor)
                    }
                    item.packageName != null && item.shortcutId != null ->
                        launchShortcut(item.packageName, item.shortcutId, item.userSerial, anchor)
                    else -> item.toLaunchableApp()?.let { launchApp(it, anchor) }
                }
            }
        }
    }

    // Long-press on a recent search. Pinning keeps the query as a home icon
    // that re-runs it - "make shortcuts from my recent searches".
    // The search-bar long press: paste and search, swap the bar for a search
    // widget, or jump to the bar's own settings.
    private fun showSearchBarMenu(anchor: View) {
        val canPaste = clipboardHasText()
        val menu = newItemPopup()
        drag.activeItemPopup = menu
        // Paste and search (#61): what a tap on the bar opens - the drawer
        // for search - with the clipboard's text in its field. A drawer field
        // that is hidden or hands taps to the global search sends the text
        // to the search window instead.
        if (canPaste) {
            menu.addRow(getString(android.R.string.paste), R.drawable.ic_menu_paste) {
                val query = clipboardQuery() ?: return@addRow
                if (drawer.searchTypable) {
                    openDrawer(forSearch = true)
                    drawer.pasteIntoSearch(query, keyboard = false)
                } else {
                    search.open(query)
                }
            }
        }
        menu.addRow(getString(R.string.search_bar_replace), R.drawable.ic_menu_resize) {
            widgets.showSearchWidgetPicker()
        }
        val searchWidgetId = viewModel.state.value.prefs.searchBarWidgetId
        if (searchWidgetId != 0) {
            menu.addRow(getString(R.string.search_bar_restore), R.drawable.ic_menu_remove) {
                widgets.restoreBuiltInSearchBar()
            }
        }
        // The replacing widget's own settings screen, as a home-screen
        // widget's menu offers it, for widgets that open it again once placed.
        if (widgets.isReconfigurable(searchWidgetId)) {
            menu.addRow(getString(R.string.widget_settings), R.drawable.ic_menu_edit) {
                widgets.openWidgetSettings(searchWidgetId)
            }
        }
        menu.addRow(getString(R.string.search_bar_settings), R.drawable.ic_tab_settings) {
            startActivity(
                Intent(this, SettingsActivity::class.java)
                    .putExtra(SettingsActivity.EXTRA_OPEN_SEARCH_BAR, true)
            )
        }
        menu.show(anchor, menuTouchX)
        menu.makeModal()
    }

    // The drawer search bar held (#217): Paste while the clipboard has text
    // and the field takes typing, and the bar's own settings page.
    private fun showDrawerSearchBarMenu(anchor: View) {
        val canPaste = drawer.searchTypable && clipboardHasText()
        drawer.hideKeyboardIfShowing()
        val menu = newItemPopup()
        drag.activeItemPopup = menu
        if (canPaste) {
            menu.addRow(getString(android.R.string.paste), R.drawable.ic_menu_paste) {
                clipboardQuery()?.let { drawer.pasteIntoSearch(it) }
            }
        }
        menu.addRow(getString(R.string.search_bar_settings), R.drawable.ic_tab_settings) {
            startActivity(
                Intent(this, SettingsActivity::class.java)
                    .putExtra(SettingsActivity.EXTRA_SECTION_TITLE_RES, R.string.drawer_search_bar)
            )
        }
        menu.show(anchor, menuTouchX)
        menu.makeModal()
    }

    // The search bars' Paste rows show while the clipboard holds text. Only
    // the clip's type is checked here: reading it shows the system's
    // "pasted" notice, so the text is read on the row's tap (clipboardQuery).
    private fun clipboardHasText(): Boolean {
        val description = getSystemService(android.content.ClipboardManager::class.java)
            ?.takeIf { it.hasPrimaryClip() }?.primaryClipDescription ?: return false
        return description.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_PLAIN) ||
            description.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_HTML)
    }

    // The clipboard's text as a one-line query, null when there is none.
    private fun clipboardQuery(): String? {
        val clip = getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
            ?.takeIf { it.itemCount > 0 } ?: return null
        return SearchPaste.query(clip.getItemAt(0).coerceToText(this))
    }

    private fun launchShortcut(
        packageName: String,
        shortcutId: String,
        userSerial: Long,
        anchor: View? = null
    ) {
        // A paused work app's shortcut can't start (an app itself gets the
        // system's own prompt): offer to turn work apps back on instead.
        if (userSerial in viewModel.state.value.pausedWorkProfiles) {
            offerTurnOnWorkApps()
            return
        }
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return
        val user = viewModel.appCatalog().userForSerial(userSerial) ?: Process.myUserHandle()
        launchWithAnimation(anchor) { bounds, options ->
            runLogged("launch shortcut") {
                launcherApps.startShortcut(packageName, shortcutId, bounds, options, user)
            }.onSuccess {
                maybeAutoCloseDock()
                maybeAutoCloseDrawer()
            }.onFailure {
                // A pin-only shortcut (an app's "add to home screen") doesn't
                // outlive the install that pinned it: a reinstall and restore
                // brings the icon back but not the shortcut, and only its app
                // can make it again.
                if (shortcutInfo(packageName, shortcutId, userSerial) == null) {
                    val app = installedApp(packageName, userSerial)?.label ?: packageName
                    Toast.makeText(this, getString(R.string.shortcut_gone, app), Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, R.string.shortcut_failed, Toast.LENGTH_SHORT).show()
                }
            }.isSuccess
        }
    }

    private fun offerTurnOnWorkApps() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.work_apps_paused_title)
            .setPositiveButton(R.string.work_apps_turn_on) { _, _ -> viewModel.setWorkPaused(false) }
            .setNegativeButton(android.R.string.cancel, null)
            .showTracked()
    }

    // Fires an arbitrary intent stored on an item (an activity chosen from the
    // picker, or a legacy created shortcut). Reuses the app-launch reveal.
    private fun launchIntentUri(uri: String, anchor: View?) {
        val intent = runLogged("read intent item") { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }.getOrNull()
        if (intent == null) {
            Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
            return
        }
        // Fired as the launcher, so a stored intent could open the
        // launcher's own unexported screens (the setup wizard): those are
        // refused, and a selector can't redirect it somewhere else.
        intent.selector = null
        if (opensOwnHiddenScreen(intent)) {
            Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // A Direct dial shortcut places the call itself, which needs the
        // phone permission; ask once, then call (or dial, when refused).
        if (intent.action == Intent.ACTION_CALL &&
            checkSelfPermission(android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.pendingCall = intent
            requestCallPermission.launch(android.Manifest.permission.CALL_PHONE)
            return
        }
        launchWithAnimation(anchor) { bounds, options ->
            intent.sourceBounds = bounds
            runLogged("launch intent item") { startActivity(intent, options) }
                .onSuccess { maybeAutoCloseDock() }
                .onFailure { Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
                .isSuccess
        }
    }

    // An intent aimed at one of this app's activities that other apps can't
    // open. The exported ones (the Settings entry) stay launchable.
    private fun opensOwnHiddenScreen(intent: Intent): Boolean {
        val target = intent.component?.packageName ?: intent.`package` ?: return false
        if (target != packageName) return false
        val info = runCatching { packageManager.resolveActivity(intent, 0)?.activityInfo }.getOrNull()
        return info == null || !info.exported
    }

    // The resolved POPUP surface styles every HypernovaPopupMenu.
    private fun popupSurface(): com.hypernova.launcher.ui.theme.ResolvedSurface =
        com.hypernova.launcher.ui.theme.Styles.resolve(this, viewModel.state.value.prefs)
            .of(com.hypernova.launcher.ui.theme.SurfaceId.POPUP)

    // forItem: an app's, folder's or widget's own menu, whose actions can be
    // a row of icons (popupActionIcons); the smaller menus keep their labels.
    private fun newItemPopup(forItem: Boolean = false): HypernovaPopupMenu {
        val menu = HypernovaPopupMenu(
            this, popupSurface(), Animations.enabled(viewModel.state.value.prefs),
            cardBackground = viewModel.state.value.prefs.popupCardBg,
            style = viewModel.state.value.prefs.popupStyle,
            groupShortcuts = viewModel.state.value.prefs.popupGroupShortcuts
        )
        menu.actionIcons = forItem && viewModel.state.value.prefs.popupActionIcons
        // Same dismiss contract PopupMenu had; the armed-drag interplay
        // (activeItemPopup dismissal in routeItemGesture) relies on it.
        menu.setOnDismissListener { if (drag.activeItemPopup === menu) drag.activeItemPopup = null }
        return menu
    }

    // The app's latest notification lines on top of the popup, as many as
    // the Notification lines setting asks (#32, 2 unless changed), gated by
    // the pref and by notification access (previews are empty without the
    // listener).
    private fun addNotificationRows(menu: HypernovaPopupMenu, packageName: String?, userSerial: Long) {
        packageName ?: return
        if (!viewModel.state.value.prefs.popupNotifications) return
        val user = viewModel.appCatalog().userForSerial(userSerial) ?: Process.myUserHandle()
        val lines = com.hypernova.launcher.ui.PopupNotificationLines.lines(viewModel.state.value.prefs)
        HypernovaNotificationListener.previewsFor(packageName, user.hashCode()).take(lines).forEach { preview ->
            menu.addNotification(preview.title, preview.text) {
                // The app's own tap intent; a stale one just no-ops.
                runLogged("open notification") { preview.contentIntent?.let(PendingStarts::send) }
            }
        }
    }

    // The configurable extra rows (popupItemsHome/popupItemsDrawer). HIDE is
    // added by the drawer menu itself so it keeps its historical position.
    private fun addExtraRows(menu: HypernovaPopupMenu, extras: Set<PopupExtraRow>, app: LaunchableApp) {
        // Opens the app's market:// page, which any installed store can
        // take, so the row names no store.
        if (PopupExtraRow.PLAY_STORE in extras) {
            menu.addRow(getString(R.string.popup_row_store), R.drawable.ic_play_store) {
                openPlayStore(app.packageName)
            }
        }
        // Only for an app in the launcher's own profile: Android ends only
        // that profile's processes for a launcher, so for a work or clone
        // app the row ended the personal copy instead, if there was one (B44).
        if (PopupExtraRow.CLOSE_APP in extras && inOwnProfile(app)) {
            menu.addRow(getString(R.string.popup_row_close_app), R.drawable.ic_menu_close_app) {
                closeApp(app.packageName, app.label)
            }
        }
        if (PopupExtraRow.RELAUNCH in extras) {
            menu.addRow(getString(R.string.popup_row_relaunch), R.drawable.ic_menu_relaunch) {
                relaunchApp(app)
            }
        }
        if (PopupExtraRow.SAVE_APK in extras) {
            menu.addRow(getString(R.string.popup_row_save_apk), R.drawable.ic_menu_save) {
                saveApk(app)
            }
        }
    }

    private fun shortcutIcon(shortcut: ShortcutInfo): android.graphics.drawable.Drawable? =
        viewModel.appCatalog().badgedShortcutIcon(shortcut)

    // What a new item's menu closes as it sends the item home, and what its
    // drag leaves for the home screen: the drawer, the search window, and the
    // feed that search was opened over - the item lands on a home page.
    private fun placeTapped(page: Int, add: (LauncherViewModel.FreeSpot) -> Unit) =
        com.hypernova.launcher.ui.TappedPlacement.place(viewModel, page, add = add)

    override fun closeItemSources() {
        // A folder card is a window of its own: a shortcut dragged out of a
        // member's menu left it standing over the home screen. Not the card
        // a drag is carried by, which closes with the drop.
        activeFolderPopup?.takeUnless { drag.ownsGestureIn(it) }?.dismiss()
        hideDrawer()
        if (::search.isInitialized && search.isOpen) search.hide()
        if (::feed.isInitialized && feed.isOpen) feed.close()
    }

    // The installed app a package and user resolve to (a shortcut's owner).
    override fun installedApp(packageName: String, userSerial: Long): LaunchableApp? =
        viewModel.state.value.apps.firstOrNull { it.packageName == packageName && it.userSerial == userSerial }

    // A drawer shortcut's home item, worked out as it is placed: filed under
    // the activity the shortcut belongs to (else its app), with the
    // shortcut's own icon kept inline as a pin request's is
    // (handleCreateShortcutResult) - without it the item drew its app's icon
    // - and pinned to this launcher (pinShortcut).
    private fun shortcutItem(shortcut: DragPayload.DrawerShortcut): ShortcutItem {
        val info = shortcutInfo(shortcut.packageName, shortcut.shortcutId, shortcut.userSerial)
        val className = info?.activity?.className
            ?: installedApp(shortcut.packageName, shortcut.userSerial)?.className.orEmpty()
        val icon = info?.let(::shortcutOwnIcon) ?: shortcut.icon
        pinShortcut(shortcut.packageName, shortcut.shortcutId, shortcut.userSerial)
        return ShortcutItem(
            LaunchableApp(shortcut.packageName, className, shortcut.label, shortcut.userSerial),
            icon?.let { com.hypernova.launcher.data.GalleryIconCodec.encode(it) }
        )
    }

    private fun shortcutInfo(packageName: String, shortcutId: String, userSerial: Long): ShortcutInfo? {
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return null
        val user = viewModel.appCatalog().userForSerial(userSerial) ?: Process.myUserHandle()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setShortcutIds(listOf(shortcutId))
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        return runCatching { launcherApps.getShortcuts(query, user)?.firstOrNull() }.getOrNull()
    }

    // A shortcut on the home screen is pinned to this launcher, as a pin
    // request's is and as Launcher3 pins its own: an app can drop a dynamic
    // shortcut at any time, and an unpinned home item then no longer starts.
    // pinShortcuts sets the package's whole pinned list, so it is the list
    // already pinned plus this one. Never unpinned here: an undone removal
    // would find a pin-only shortcut gone.
    private fun pinShortcut(packageName: String, shortcutId: String, userSerial: Long) {
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return
        val user = viewModel.appCatalog().userForSerial(userSerial) ?: Process.myUserHandle()
        runLogged("query app shortcuts") {
            val query = LauncherApps.ShortcutQuery()
                .setPackage(packageName)
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            val pinned = launcherApps.getShortcuts(query, user).orEmpty().map { it.id }
            if (shortcutId !in pinned) launcherApps.pinShortcuts(packageName, pinned + shortcutId, user)
        }
    }

    private fun shortcutOwnIcon(shortcut: ShortcutInfo): android.graphics.drawable.Drawable? =
        runCatching {
            getSystemService(LauncherApps::class.java)
                ?.getShortcutIconDrawable(shortcut, resources.displayMetrics.densityDpi)
        }.getOrNull()

    // source: the drawer folder's window the app was long-pressed in, if any.
    // It closes with the drawer when the app goes home, before Edit (as a
    // focusable window it would keep the sheet's field from the keyboard),
    // after Hide, which takes the app out of it, and after a shortcut the
    // menu opens if the Close folder when launching setting is on, as after
    // the card's own launches.
    private fun showDrawerItemMenu(
        anchor: View,
        app: LaunchableApp,
        source: android.widget.PopupWindow? = null
    ): HypernovaPopupMenu {
        val menu = newItemPopup(forItem = true)
        addNotificationRows(menu, app.packageName, app.userSerial)
        val extras = PopupRows.decode(
            viewModel.state.value.prefs.popupItemsDrawer, PopupRows.drawerDefaults
        )

        // Drawer menu: Add to home, Add to dock, Edit (+ Hide), then App info
        // and Uninstall last (MenuPlace). Placement on a chosen dock slot,
        // opening, and widgets are all drag/tap gestures, so they leave the
        // menu. Extra rows stay opt-in.
        // Nothing of a private space app goes home (longPressNewApp).
        val homeClosed = desktopLocked || app.privateSpace
        if (!homeClosed) {
            menu.addRow(getString(R.string.add_to_home), R.drawable.ic_menu_add) {
                placeTapped(viewModel.state.value.currentPage) { spot ->
                    viewModel.addAppToWorkspace(app, spot.page, spot.cellX, spot.cellY)
                    source?.dismiss()
                    closeItemSources()
                }
            }
            // Add to Dock: the first free slot, the added dock pages' too. A
            // full dock moves nothing aside, as a drop would; it only says so.
            // No row while the dock is off.
            if (viewModel.state.value.prefs.dockEnabled) {
                menu.addRow(getString(R.string.add_to_dock), R.drawable.ic_menu_dock) {
                    val state = viewModel.state.value
                    val rank = com.hypernova.launcher.ui.DockPages.firstFreeRank(
                        state.model.items, state.prefs.dockCount, state.prefs.dockPages
                    )
                    if (rank == null) {
                        Toast.makeText(this, R.string.dock_full, Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.addAppToDock(app, rank, state.currentPage)
                        source?.dismiss()
                        closeItemSources()
                    }
                }
            }
        }
        menu.addRow(getString(R.string.app_info), R.drawable.ic_menu_info, MenuPlace.APP_INFO) {
            viewModel.appCatalog().openAppInfo(app.packageName, app.className, app.userSerial)
        }
        if (PopupExtraRow.UNINSTALL in extras) {
            // A system app can't go: its row shows greyed, and a tap says why
            // (upstream #402). Asked in the app's own profile (B34).
            val catalog = viewModel.appCatalog()
            val user = catalog.userForSerial(app.userSerial) ?: Process.myUserHandle()
            val system = SystemApps.isSystem(this, app.packageName, user) == true
            menu.addRow(getString(R.string.uninstall), R.drawable.ic_menu_uninstall, MenuPlace.REMOVE, dimmed = system) {
                if (system) {
                    Toast.makeText(this, R.string.uninstall_system_app, Toast.LENGTH_SHORT).show()
                } else {
                    startActivity(catalog.uninstallIntent(app.packageName, app.userSerial))
                }
            }
        }
        menu.addRow(getString(R.string.edit), R.drawable.ic_menu_edit) {
            source?.dismiss()
            AppEditSheet.show(this, lifecycleScope, viewModel, app, ::pickPhoto, fromDrawer = true)
        }
        // A hidden app only gets here through search or Show hidden apps,
        // whatever the row setting.
        if (viewModel.isAppHidden(app)) {
            menu.addRow(getString(R.string.unhide_app), R.drawable.ic_menu_hide) {
                viewModel.setAppHidden(app, false)
                source?.dismiss()
            }
        } else if (PopupExtraRow.HIDE in extras) {
            menu.addRow(getString(R.string.hide_app), R.drawable.ic_menu_hide) {
                viewModel.setAppHidden(app, true)
                source?.dismiss()
                // Where it went, and the way back.
                // Raised over the drawer and the search window it was hidden
                // from: at its own elevation it drew under them, and a tap
                // on Undo opened the app beneath (#137).
                Snackbar.make(binding.root, getString(R.string.app_hidden, app.label), Snackbar.LENGTH_LONG)
                    .setAction(R.string.undo) { viewModel.setAppHidden(app, false) }
                    .apply { view.elevation = dp(OVER_OVERLAYS_ELEVATION_DP) }
                    .show()
            }
        }
        addExtraRows(menu, extras, app)

        // A tapped shortcut opens, as from a home icon's menu (it used to be
        // put on the home screen); held, it drags out onto the home screen
        // unless that takes nothing new (a locked desktop, a private space
        // app). The card or search window it came from closes as after any
        // launch from them.
        viewModel.appCatalog().appShortcuts(app.packageName, app.userSerial).take(4).forEach { shortcut ->
            menu.addShortcut(
                shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id,
                shortcutIcon(shortcut),
                onLongPress = shortcutDrag(menu, app.packageName, shortcut, app.userSerial).takeUnless { homeClosed }
            ) {
                launchShortcut(app.packageName, shortcut.id, app.userSerial, anchor)
                if (viewModel.state.value.prefs.folderCloseOnLaunch) source?.dismiss()
                if (::search.isInitialized && search.isOpen) search.hide()
            }
        }
        menu.show(anchor, menuTouchX)
        return menu
    }

    // A starred contact's tile held in the feed (#85): Call and Message on
    // its default number, as contact search's card has them (#72), plus a
    // pick of every number when it has more. Call opens the dialer with the
    // number in it; it places no call by itself.
    private fun showStarredContactMenu(contact: com.hypernova.launcher.feed.ContactsCardSource.Starred, anchor: View) {
        val actions = com.hypernova.launcher.feed.StarredContactActions
        val number = actions.defaultNumber(contact.numbers)
        val offered = actions.of(contact.numbers)
        if (number == null || offered.isEmpty()) {
            Toast.makeText(this, R.string.contact_no_number, Toast.LENGTH_SHORT).show()
            return
        }
        val contactActions = com.hypernova.launcher.ui.ContactActions
        val menu = newItemPopup()
        offered.forEach { action ->
            when (action) {
                com.hypernova.launcher.feed.StarredContactActions.Action.CALL ->
                    menu.addRow(getString(R.string.contact_call), R.drawable.ic_action_phone) {
                        contactActions.dial(this, number)
                    }
                com.hypernova.launcher.feed.StarredContactActions.Action.MESSAGE ->
                    menu.addRow(getString(R.string.contact_message), R.drawable.ic_action_message) {
                        contactActions.message(this, number)
                    }
                com.hypernova.launcher.feed.StarredContactActions.Action.CALL_OTHER ->
                    menu.addRow(getString(R.string.contact_call_other), R.drawable.ic_action_phone) {
                        contactActions.chooseNumber(this, contact.displayName, contact.numbers) {
                            contactActions.dial(this, it)
                        }
                    }
                com.hypernova.launcher.feed.StarredContactActions.Action.MESSAGE_OTHER ->
                    menu.addRow(getString(R.string.contact_message_other), R.drawable.ic_action_message) {
                        contactActions.chooseNumber(this, contact.displayName, contact.numbers) {
                            contactActions.message(this, it)
                        }
                    }
            }
        }
        menu.show(anchor, menuTouchX)
    }

    // An app shortcut long-pressed in search:
    // Add to Home and its app's App info. A drag pins it where it lands.
    // A Frequent shortcuts entry held (the drawer's row, the feed's card or
    // strip): the same menu and drag as a shortcut found by search, plus
    // Don't suggest, which keeps it out of the suggestions from then on.
    private fun longPressSuggestedShortcut(view: View, pill: com.hypernova.launcher.ui.SuggestedShortcuts.Pill) {
        val shortcut = DragPayload.DrawerShortcut(pill.packageName, pill.shortcutId, pill.userSerial, pill.label, pill.icon)
        drawer.hideKeyboardIfShowing()
        drag.arm(view, shortcut, draggable = !viewModel.isPrivateSerial(shortcut.userSerial)) {
            showShortcutItemMenu(view, shortcut, suggestionKey = pill.target)
        }
    }

    // Don't suggest: the shortcut leaves every Frequent shortcuts row, with
    // an Undo; Settings > App drawer brings them all back.
    private fun dontSuggestShortcut(key: String, label: String) {
        val spec = com.hypernova.launcher.data.Pref.frequentShortcutsHidden
        viewModel.update(spec) { it.frequentShortcutsHidden + key }
        Snackbar.make(binding.root, getString(R.string.shortcut_not_suggested, label), Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { viewModel.update(spec) { it.frequentShortcutsHidden - key } }
            .apply { view.elevation = dp(OVER_OVERLAYS_ELEVATION_DP) }
            .show()
    }

    private fun showShortcutItemMenu(
        anchor: View,
        shortcut: DragPayload.DrawerShortcut,
        // A suggested shortcut's key (SuggestedShortcuts.key): the menu
        // offers Don't suggest for it.
        suggestionKey: String? = null,
        // Held in search: Pin to search or Unpin from search (#119).
        searchPin: SearchController.PinRow? = null
    ): HypernovaPopupMenu {
        val menu = newItemPopup()
        if (!desktopLocked && !viewModel.isPrivateSerial(shortcut.userSerial)) {
            menu.addRow(getString(R.string.add_to_home), R.drawable.ic_menu_add) {
                placeTapped(viewModel.state.value.currentPage) { spot ->
                    val item = shortcutItem(shortcut)
                    viewModel.addShortcutToWorkspace(
                        item.owner, shortcut.shortcutId, shortcut.label, spot.page, spot.cellX, spot.cellY,
                        iconBase64 = item.iconBase64
                    )
                    closeItemSources()
                }
            }
        }
        installedApp(shortcut.packageName, shortcut.userSerial)?.let { app ->
            menu.addRow(getString(R.string.app_info), R.drawable.ic_menu_info, MenuPlace.APP_INFO) {
                viewModel.appCatalog().openAppInfo(app.packageName, app.className, app.userSerial)
            }
        }
        if (suggestionKey != null) {
            menu.addRow(getString(R.string.dont_suggest), R.drawable.ic_menu_hide) {
                dontSuggestShortcut(suggestionKey, shortcut.label)
            }
        }
        searchPin?.let { pin -> menu.addRow(getString(pin.label), R.drawable.ic_menu_pin) { pin.run() } }
        menu.show(anchor, menuTouchX)
        return menu
    }

    // A drawer folder long-pressed: Add to Home puts a copy of it on the
    // home screen (a drag does too, where it lands); Select apps picks its
    // apps; Edit opens its page in Settings > Drawer groups, and Group
    // settings that list.
    private fun showDrawerFolderMenu(anchor: View, group: DrawerGroup, apps: List<LaunchableApp>): HypernovaPopupMenu {
        val menu = newItemPopup()
        addGroupToHomeRow(menu, group, apps)
        menu.addRow(getString(R.string.select_apps), R.drawable.ic_menu_select_apps) { showDrawerGroupChecklist(group) }
        // A drawer folder lists its apps in the drawer's order until they
        // are dragged into one of their own (#76); Sort puts that order
        // back. Without one there is nothing to Sort. Not under a locked
        // desktop, which refuses the drag that would build the order again.
        if (!desktopLocked && group.manualOrder) {
            menu.addRow(getString(R.string.sort), R.drawable.ic_menu_sort) { sortDrawerFolderWithUndo(group.id) }
        }
        // Its page in Settings > Drawer groups: name, icon, tab or folder,
        // apps, and Delete.
        menu.addRow(getString(R.string.edit), R.drawable.ic_menu_edit) { openDrawerGroupSettings(group.id) }
        // The Drawer groups list, as a tab's menu has it.
        menu.addRow(getString(R.string.group_settings), R.drawable.ic_tab_settings) { openDrawerGroupSettings(null) }
        menu.show(anchor, menuTouchX)
        return menu
    }

    // Add to Home for a drawer folder or a group tab: a home folder with the
    // group's name, icon and the apps given, and the drawer folders inside
    // it as folders inside it (#420). None while the desktop is locked or
    // there is nothing to put in it, which the folder would refuse.
    private fun addGroupToHomeRow(menu: HypernovaPopupMenu, group: DrawerGroup, apps: List<LaunchableApp>) {
        if (desktopLocked || (apps.isEmpty() && !viewModel.drawerFolderHasContent(group))) return
        menu.addRow(getString(R.string.add_to_home), R.drawable.ic_menu_add) {
            placeTapped(viewModel.state.value.currentPage) { spot ->
                viewModel.addFolderToWorkspace(group, apps, spot.page, spot.cellX, spot.cellY)
                closeItemSources()
            }
        }
    }

    // A shortcut held in an item's menu drags out of it onto the home screen
    // or the dock, as one from search does. The menu's window carries the rest
    // of that gesture, so it hands its touches to the drag engine while the
    // drag is the engine's; the menu stays the active one until the drag
    // starts, and then hides and closes with the drop. Private space
    // shortcuts stay in the menu: on the home screen they would show while
    // the space is locked. The interceptor only hands a drag to the engine;
    // a tap still reaches the row as a click.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun shortcutDrag(
        menu: HypernovaPopupMenu,
        packageName: String,
        shortcut: ShortcutInfo,
        userSerial: Long
    ): ((View) -> Unit)? {
        if (viewModel.isPrivateSerial(userSerial)) return null
        val window = menu.window
        window.setTouchInterceptor { _, ev ->
            drag.ownsGestureIn(window) && drag.routeGesture(ev, window)
        }
        return { row ->
            val label = (shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id).toString()
            val payload = DragPayload.DrawerShortcut(
                packageName, shortcut.id, userSerial, label, shortcutIcon(shortcut)
            )
            drag.arm(row, payload, window = window, menu = null)
            drag.activeItemPopup = menu
        }
    }

    // The long-presses of every new-item surface - the drawer's grid, recent
    // row and folders, search's results, a drawer folder's apps - end here:
    // the item's menu while the finger is held, and a drag to the home
    // screen once it moves. The drawer's keyboard goes first: otherwise the
    // menu opens over it and only slides down a moment later, when the
    // finger lifts and the menu takes focus - the menu appearing to jump for
    // no reason the user can see. The drawer is adjustNothing, so nothing
    // under the menu moves when the keyboard goes.
    private fun longPressNewApp(view: View, app: LaunchableApp) {
        drawer.hideKeyboardIfShowing()
        // A private space app stays in the drawer: on the home screen it
        // would show while the space is locked.
        // The list-style home (#134) has no grid to drop on: the menu only.
        drag.arm(
            view, DragPayload.DrawerApp(app), draggable = !app.privateSpace && !binding.listHome.isVisible
        ) { showDrawerItemMenu(view, app) }
    }

    private fun longPressNewShortcut(
        view: View,
        shortcut: DragPayload.DrawerShortcut,
        searchPin: SearchController.PinRow? = null
    ) {
        drawer.hideKeyboardIfShowing()
        drag.arm(view, shortcut, draggable = !viewModel.isPrivateSerial(shortcut.userSerial)) {
            showShortcutItemMenu(view, shortcut, searchPin = searchPin)
        }
    }

    private fun longPressDrawerFolder(view: View, group: DrawerGroup, apps: List<LaunchableApp>) {
        drawer.hideKeyboardIfShowing()
        // Search finds a folder whose apps are all hidden too; lifted, it
        // closed the drawer only to be refused where it was dropped.
        val draggable = viewModel.drawerFolderHasContent(group)
        drag.arm(view, DragPayload.DrawerFolder(group, apps), draggable = draggable) {
            showDrawerFolderMenu(view, group, apps)
        }
    }

    private fun showWorkspaceItemMenu(anchor: View, item: LauncherItem): HypernovaPopupMenu {
        val locked = desktopLocked
        val menu = newItemPopup(forItem = true)
        if (item.placeholder) {
            addPlaceholderRows(menu, item) { removeItemWithUndo(item) }
            menu.show(anchor, menuTouchX)
            return menu
        }
        if (item.itemType == ItemType.APP || item.itemType == ItemType.SHORTCUT) {
            addNotificationRows(menu, item.packageName, item.userSerial)
        }

        when (item.itemType) {
            ItemType.FOLDER -> {
                // Select apps, Sort, Edit, Remove. The icon is changed in
                // Edit, as an app's is.
                if (!locked) {
                    menu.addRow(getString(R.string.remove), R.drawable.ic_menu_remove_item, MenuPlace.REMOVE) {
                        removeItemWithUndo(item)
                    }
                    addMoveToRow(menu, item)
                    menu.addRow(getString(R.string.select_apps), R.drawable.ic_menu_select_apps) {
                        showFolderChecklist(item)
                    }
                    menu.addRow(getString(R.string.sort), R.drawable.ic_menu_sort) {
                        sortFolderWithUndo(item.id)
                    }
                    addIconSizeRow(menu, item)
                }
                addMoveToDrawerRow(menu, item)
                // Folder Edit: name, icon, Swipe to open folder and the swipe
                // actions in one sheet, as an app's Edit holds its label, icon
                // and swipes - and like an app's, it keeps the name and icon
                // on a locked desktop.
                menu.addRow(getString(R.string.edit), R.drawable.ic_menu_edit) {
                    FolderEditSheet.show(
                        this, lifecycleScope, viewModel, item, ::pickPhoto,
                        onEditSwipe = { down, onPicked -> showSwipeActionPicker(item, down) { onPicked(it) } }
                    )
                }
                addExportPngRow(menu, anchor, item.label)
            }
            ItemType.WIDGET -> {
                // A widget whose provider is gone: a picked widget takes its
                // place and size, and it goes.
                if (!locked && widgets.isDead(item)) {
                    menu.addRow(getString(R.string.widget_replace), R.drawable.ic_menu_widgets) {
                        widgets.showReplacePicker(item)
                    }
                }
                if (!locked) {
                    menu.addRow(getString(R.string.widget_resize), R.drawable.ic_menu_resize) {
                        widgets.showResizeFrame(item, anchor)
                    }
                    addMoveToRow(menu, item)
                    // Widget stacks (#130): another widget in this spot, and
                    // a stack's own order, its removals and Unstack.
                    menu.addRow(getString(R.string.widget_stack_add), R.drawable.ic_menu_add) {
                        widgets.showAddToStackPicker(item)
                    }
                    if (com.hypernova.launcher.data.WidgetStacks.isStack(item)) {
                        menu.addRow(getString(R.string.widget_stack_edit), R.drawable.ic_menu_widgets) {
                            widgets.showEditStack(item)
                        }
                    }
                    menu.addRow(getString(R.string.padding), R.drawable.ic_menu_padding) {
                        widgets.showPaddingDialog(item, anchor)
                    }
                    // Only Android 14 lets a host answer a widget's colour resources.
                    if (com.hypernova.launcher.widget.WidgetColors.supported()) {
                        menu.addRow(getString(R.string.widget_colors_menu), R.drawable.ic_style_accent) {
                            widgets.showColorsDialog(item)
                        }
                    }
                    // The quickmenu pair, for a widget that overlaps other
                    // items: which of them draws on top and takes the touch.
                    // Each row is offered only when it would change something.
                    val stacking = viewModel.stacking(item)
                    if (stacking.above) {
                        menu.addRow(getString(R.string.bring_to_front), R.drawable.ic_menu_to_front) {
                            viewModel.restackItem(item.id, toFront = true)
                        }
                    }
                    if (stacking.below) {
                        menu.addRow(getString(R.string.send_to_back), R.drawable.ic_menu_to_back) {
                            viewModel.restackItem(item.id, toFront = false)
                        }
                    }
                    menu.addRow(getString(R.string.remove), R.drawable.ic_menu_remove_item, MenuPlace.REMOVE) {
                        removeItemWithUndo(item)
                    }
                }
                // The widget menu has the provider's App info, locked or not,
                // as an app's menu does.
                item.widgetProvider?.let(ComponentName::unflattenFromString)?.let { provider ->
                    menu.addRow(getString(R.string.app_info), R.drawable.ic_menu_info, MenuPlace.APP_INFO) {
                        // The provider names the package and, through the
                        // user, the profile its details open in.
                        viewModel.appCatalog().openAppInfo(provider.packageName, provider.className, item.userSerial)
                    }
                }
                // The widget's own settings screen, for widgets that offer it
                // after they are placed.
                if (widgets.isReconfigurable(item)) {
                    menu.addRow(getString(R.string.widget_settings), R.drawable.ic_menu_edit) {
                        widgets.openWidgetSettings(item)
                    }
                }
                val widgetLabel = item.appWidgetId?.let(widgets::label)
                addExportPngRow(menu, anchor, widgetLabel ?: item.label)
            }
            ItemType.APP,
            ItemType.SHORTCUT -> {
                // Four rows: Widgets, Edit, App info, Remove. Everything
                // configurable (swipe gestures, label, icon) lives in Edit; the
                // per-context "extra" rows are opt-in through settings.
                if (!locked) {
                    menu.addRow(getString(R.string.remove), R.drawable.ic_menu_remove_item, MenuPlace.REMOVE) {
                        removeItemWithUndo(item)
                    }
                    addMoveToRow(menu, item)
                }
                if (item.itemType == ItemType.APP && !locked &&
                    item.packageName?.let { offersWidgets(it) } == true
                ) {
                    menu.addRow(getString(R.string.widgets_row), R.drawable.ic_menu_widgets) {
                        widgets.showPickerFor(item.packageName)
                    }
                }
                if (!locked) addIconSizeRow(menu, item)
                // A launcher action or a picked activity has no package, and
                // the row did nothing for it.
                item.packageName?.let { pkg ->
                    menu.addRow(getString(R.string.app_info), R.drawable.ic_menu_info, MenuPlace.APP_INFO) {
                        viewModel.appCatalog().openAppInfo(pkg, item.className, item.userSerial)
                    }
                }
                menu.addRow(getString(R.string.edit), R.drawable.ic_menu_edit) {
                    showItemEditSheet(item, allowSwipe = !locked)
                }
                item.toLaunchableApp()?.let { app ->
                    addExtraRows(
                        menu,
                        PopupRows.decode(
                            viewModel.state.value.prefs.popupItemsHome, PopupRows.homeDefaults
                        ),
                        app
                    )
                }
                addExportPngRow(menu, anchor, item.label)
                // Workspace semantics: tapping a shortcut launches it.
                item.packageName?.let { pkg ->
                    viewModel.appCatalog().appShortcuts(pkg, item.userSerial).take(4).forEach { shortcut ->
                        menu.addShortcut(
                            shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id,
                            shortcutIcon(shortcut),
                            onLongPress = shortcutDrag(menu, pkg, shortcut, item.userSerial).takeUnless { locked }
                        ) { launchShortcut(pkg, shortcut.id, item.userSerial) }
                    }
                }
            }
        }

        if (!menu.hasRows) {
            Toast.makeText(this, R.string.desktop_locked_toast, Toast.LENGTH_SHORT).show()
            return menu
        }

        menu.show(anchor, menuTouchX)
        return menu
    }

    // Move to… (#109), for a desktop or dock icon, folder or widget: a
    // list of the pages, dock slots and folders it can go to, which moves it
    // there without a drag. Not on a locked desktop, nor with nowhere to go.
    private fun addMoveToRow(menu: HypernovaPopupMenu, item: LauncherItem) {
        if (!itemMoves.hasPlaces(item.id)) return
        menu.addRow(getString(R.string.move_to_list), R.drawable.ic_menu_move_right) {
            itemMoves.showMoveTo(this, item.id)
        }
    }

    // Large icon / Normal icon, for an icon or folder on the desktop: a large
    // one takes 2x2 cells and draws its icon twice the size. A grid too
    // small for one has no row; a page with no room says so.
    private fun addIconSizeRow(menu: HypernovaPopupMenu, item: LauncherItem) {
        if (item.container != ContainerType.WORKSPACE) return
        val prefs = viewModel.state.value.prefs
        val large = item.isLargeIcon
        if (!large && (prefs.gridCols < LARGE_ICON_SPAN || prefs.gridRows < LARGE_ICON_SPAN)) return
        menu.addRow(getString(if (large) R.string.normal_icon else R.string.large_icon), R.drawable.ic_menu_resize) {
            if (!viewModel.setIconSize(item.id, !large)) {
                Toast.makeText(this, R.string.no_room_on_page, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Edit for a placed workspace item: the app-level fields (label, icon)
    // plus per-item swipe gestures, so the popup menu stays minimal.
    private fun showItemEditSheet(item: LauncherItem, allowSwipe: Boolean) {
        // A launcher action has a name and an icon of its own, as a folder has.
        if (com.hypernova.launcher.gesture.ActionShortcut.decode(item.intentUri) != null) {
            com.hypernova.launcher.ui.FolderEditSheet.show(
                this, lifecycleScope, viewModel, item, ::pickPhoto,
                onEditSwipe = { down, onPicked -> showSwipeActionPicker(item, down) { onPicked(it) } }
            )
        } else {
            showAppEditSheet(item, allowSwipe)
        }
    }

    private fun showAppEditSheet(item: LauncherItem, allowSwipe: Boolean) {
        val app = item.toLaunchableApp()
        // Anything but an app icon edits its own name, label and icon, not
        // its app's.
        val shortcut = if (item.itemType == ItemType.APP) {
            null
        } else {
            AppEditSheet.ShortcutEdit(
                item.label, item.shortcutEdit ?: AppOverride(), pinnedShortcutLabel(item),
                // Drawn as the item is on home, with the edit in the sheet.
                preview = { edit ->
                    itemIcons.intentItemIcon(item.copy(shortcutEdit = edit))
                        ?: app?.let { viewModel.appCatalog().iconFor(it) }
                }
            ) { label, edit -> viewModel.editShortcut(item.id, label, edit) }
        }
        if (app == null && shortcut == null) return
        // An app icon's Edit is this copy's own, not the drawer's.
        val placed = item.takeIf { shortcut == null }
        if (!allowSwipe) {
            AppEditSheet.show(this, lifecycleScope, viewModel, app, ::pickPhoto, shortcut = shortcut, placed = placed)
            return
        }
        AppEditSheet.show(
            this, lifecycleScope, viewModel, app, ::pickPhoto, shortcut = shortcut, placed = placed,
            // Read live so a re-open (or a just-committed pick) shows the
            // current binding, not the snapshot captured when the menu opened.
            swipeLabels = { down ->
                val live = viewModel.state.value.model.items.firstOrNull { it.id == item.id }
                if (down) live?.swipeLabelDown else live?.swipeLabel
            },
            onEditSwipe = { down, onPicked -> showSwipeActionPicker(item, down) { onPicked(it) } }
        )
    }

    // The name an app gives its pinned shortcut, for Edit's Reset; null when
    // the item isn't one or the app no longer has it.
    private fun pinnedShortcutLabel(item: LauncherItem): String? {
        val id = item.shortcutId
        val info = item.packageName?.takeIf { id != null }
            ?.let { pkg -> shortcutsFor(pkg, item.userSerial).firstOrNull { it.id == id } }
        return (info?.shortLabel ?: info?.longLabel)?.toString()?.takeIf { it.isNotBlank() }
    }

    // A widget's host id is kept while the Undo bar shows, so Undo brings the
    // same widget back; it is deleted once the bar goes without an Undo.
    override fun removeItemWithUndo(item: LauncherItem) = removeItemWithUndo(item, null, null)

    // The drop bar's Edit zone: the same sheet as the menu's Edit row.
    override fun editItem(item: LauncherItem) = showItemEditSheet(item, allowSwipe = !desktopLocked)

    // `window` is a view in the window the bar shows in (null: the
    // activity's), as an open folder covers the activity's; `onUndo` is
    // handed the model from before the Undo, to redraw that folder.
    private fun removeItemWithUndo(
        item: LauncherItem,
        window: View?,
        onUndo: ((com.hypernova.launcher.data.LauncherModel) -> Unit)?
    ) {
        val widget = item.itemType == ItemType.WIDGET
        if (widget) widgets.onWidgetItemRemoved(item)
        // Capture before removal: the exact item plus everything in it (the
        // folders inside a folder too, #369), so undo restores the same ids
        // into the same cells (or the nearest free).
        val members = if (item.itemType == ItemType.FOLDER) {
            viewModel.folderContents(item.id)
        } else {
            emptyList()
        }
        // An item out of a two-item folder leaves the other in the folder's
        // place (#345): Undo puts the whole folder back, name and icon too.
        val dissolved = item.folderId?.takeIf { item.container == ContainerType.FOLDER }
            ?.let { folderId ->
                val folderMembers = viewModel.folderMembers(folderId)
                val folder = viewModel.state.value.model.items.firstOrNull { it.id == folderId }
                if (folder != null && folderMembers.size == 2) listOf(folder) + folderMembers + members else null
            }
        viewModel.removeItem(item.id)
        if (!viewModel.state.value.prefs.undoRemove) {
            if (widget) widgets.releaseWidget(item)
            removeEmptyPages(emptied = item.desktopPage())
            return
        }
        val host = window ?: binding.root
        val switches = viewModel.homeProfileSwitches
        val snackbar = Snackbar
            .make(host, R.string.item_removed, UNDO_DURATION_MS)
            .setAction(R.string.undo) {
                // Another home profile on show since (#132): the item left
                // with its own layout, so the removal stands.
                if (viewModel.homeProfileSwitches != switches) {
                    if (widget) widgets.releaseWidget(item)
                    return@setAction
                }
                val before = viewModel.state.value.model
                if (dissolved != null) {
                    viewModel.restoreFolder(dissolved)
                } else {
                    viewModel.restoreItems(listOf(item) + members)
                    onUndo?.invoke(before)
                }
            }
        if (host === binding.root && binding.dockBar.visibility == View.VISIBLE) {
            snackbar.anchorView = binding.dockBar
        }
        snackbar.addCallback(object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                // Before the check below: a bar replaced by the next removal's
                // is final too.
                if (widget && event != DISMISS_EVENT_ACTION) widgets.releaseWidget(item)
                if (undoSnackbar !== transientBottomBar) return
                undoSnackbar = null
                if (event != DISMISS_EVENT_ACTION) removeEmptyPages(emptied = item.desktopPage())
            }
        })
        undoSnackbar = snackbar
        snackbar.show()
    }

    // A folder's Sort rewrites its stored order, so the order it had stays an
    // Undo away (#136). `window` is a view in the window the bar shows in
    // (null: the activity's); `refresh` is handed the model from before each
    // change, to redraw an open folder once that change is saved.
    private fun sortFolderWithUndo(
        folderId: String,
        window: View? = null,
        refresh: ((com.hypernova.launcher.data.LauncherModel) -> Unit)? = null
    ) {
        val host = window ?: binding.root
        val members = viewModel.folderMembers(folderId)
        val manual = members.map { it.id }
        val model = viewModel.state.value.model
        viewModel.sortFolder(folderId)
        refresh?.invoke(model)
        // Already A-Z: nothing to take back.
        val sortedIds = com.hypernova.launcher.data.LabelOrder
            .sorted(members, label = com.hypernova.launcher.data.FolderSort::shownLabel).map { it.id }
        if (sortedIds == manual) return
        val bar = Snackbar
            .make(host, R.string.folder_sorted, UNDO_DURATION_MS)
            .setAction(R.string.undo) {
                val sorted = viewModel.state.value.model
                viewModel.reorderFolder(folderId, manual)
                refresh?.invoke(sorted)
            }
        if (host === binding.root && binding.dockBar.isVisible) bar.anchorView = binding.dockBar
        bar.show()
    }

    // An order set by hand in the open folder (a drag, Move earlier / later).
    // In a folder kept A to Z it turns that off, and says so.
    private fun reorderFolderByHand(folderId: String, order: List<String>) {
        val model = viewModel.state.value.model
        val kept = model.items.firstOrNull { it.id == folderId }?.keepSorted == true
        viewModel.reorderFolder(folderId, order)
        if (kept && com.hypernova.launcher.data.FolderSort.reordered(model, folderId, order) !== model) {
            Toast.makeText(this, R.string.folder_keep_sorted_off, Toast.LENGTH_SHORT).show()
        }
    }

    // A drawer folder's Sort drops the order its apps were dragged into, so
    // that order stays an Undo away, as a home folder's does (#76).
    private fun sortDrawerFolderWithUndo(groupId: String) {
        viewModel.clearDrawerFolderOrder(groupId)
        val bar = Snackbar
            .make(binding.root, R.string.drawer_folder_sorted, UNDO_DURATION_MS)
            .setAction(R.string.undo) { viewModel.restoreDrawerFolderOrder(groupId) }
        if (binding.dockBar.isVisible) bar.anchorView = binding.dockBar
        bar.show()
    }

    // Move to drawer, in a home or dock folder's menus: offered on an
    // unlocked desktop, for a folder holding an app, in a folder inside it
    // too. `first` runs before the dialog opens (the open folder closes).
    private fun addMoveToDrawerRow(menu: HypernovaPopupMenu, folder: LauncherItem, first: () -> Unit = {}) {
        val movable = FolderToDrawer.movable(viewModel.folderLeaves(folder.id))
        if (desktopLocked || movable.isEmpty()) return
        menu.addRow(getString(R.string.move_to_drawer), R.drawable.ic_menu_export) {
            first()
            promptMoveFolderToDrawer(folder)
        }
    }

    // Move to drawer: a home or dock folder becomes a drawer folder, on the
    // main list or in a tab, or a tab of its own. Its apps and the folders
    // inside it go with it (#420); what a drawer group can't hold
    // (shortcuts, contacts) stays on the home screen.
    private fun promptMoveFolderToDrawer(opened: LauncherItem) {
        // The folder as stored now: the open folder's menu hands over the
        // copy it opened with, and a title renamed since then is in the store
        // (B43).
        val folder = viewModel.state.value.model.items.firstOrNull { it.id == opened.id } ?: opened
        val members = viewModel.folderLeaves(folder.id)
        val movable = FolderToDrawer.movable(members)
        // An app in two of its folders counts once.
        val apps = movable.distinctBy(FolderToDrawer::memberKey).size
        val stays = members.size - movable.size
        val name = FolderToDrawer.groupName(folder.label, getString(R.string.folder))
        val view = DialogMoveToDrawerBinding.inflate(layoutInflater)
        val iconSize = resources.getDimensionPixelSize(R.dimen.move_folder_icon)
        val icon = itemIcons.folderPreviewDrawable(folder)?.apply { setBounds(0, 0, iconSize, iconSize) }
        view.moveFolderSummary.setCompoundDrawablesRelative(icon, null, null, null)
        view.moveFolderSummary.text = resources.getQuantityString(R.plurals.move_to_drawer_summary, apps, name, apps)
        view.moveTabHint.text = getString(R.string.move_to_drawer_tab_hint, name)
        view.moveLeftBehind.isVisible = stays > 0
        view.moveLeftBehind.text = resources.getQuantityString(R.plurals.move_to_drawer_stays, stays, stays)
        val tabTargets = addMoveTabChips(view.moveTabs)
        view.moveType.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            view.moveTabSection.isVisible = id == R.id.moveAsFolder
            view.moveTabHint.isVisible = id == R.id.moveAsTab
        }
        // Tracked, so a Home press closes it as it does the launcher's others.
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.move_to_drawer)
            .setView(view.root)
            .showTracked()
        view.moveCancel.setOnClickListener { dialog.dismiss() }
        view.moveConfirm.setOnClickListener {
            dialog.dismiss()
            val target = if (view.moveType.checkedButtonId == R.id.moveAsTab) {
                DrawerTarget.OwnTab
            } else {
                tabTargets[view.moveTabs.checkedChipId] ?: DrawerTarget.MainList
            }
            viewModel.moveFolderToDrawer(folder.id, target, ::showFolderMovedBar)
        }
    }

    // The Put it in chips: All, then each drawer tab, All chosen. Returns
    // each chip's id with the place it stands for.
    private fun addMoveTabChips(group: ChipGroup): Map<Int, DrawerTarget> {
        val targets = listOf(DrawerTarget.MainList) +
            viewModel.drawerTabGroups().map { DrawerTarget.InTab(it.id, it.name) }
        val byId = targets.associateBy { View.generateViewId() }
        byId.forEach { (id, target) ->
            val chip = layoutInflater.inflate(R.layout.chip_move_tab, group, false) as Chip
            chip.id = id
            chip.text = if (target is DrawerTarget.InTab) {
                target.label
            } else {
                com.hypernova.launcher.ui.AllTab.name(this, viewModel.state.value.prefs)
            }
            group.addView(chip)
        }
        group.check(byId.keys.first())
        return byId
    }

    // A page goes with everything on it (#215). Its widgets keep their host
    // ids while the Undo bar shows, so Undo brings the same widgets back;
    // they go once the bar ends without one. `onRemoved` runs once the page
    // has gone, `onUndo` once Undo is tapped.
    private fun removePageWithUndo(page: Int, onUndo: () -> Unit = {}, onRemoved: () -> Unit = {}) {
        val count = workspaceAdapter.realPageCount
        val switches = viewModel.homeProfileSwitches
        viewModel.removePageWithItems(page) { removed ->
            onRemoved()
            removed.widgets.forEach(widgets::onWidgetItemRemoved)
            if (!viewModel.state.value.prefs.undoRemove) {
                removed.widgets.forEach(widgets::releaseWidget)
                return@removePageWithItems
            }
            val snackbar = Snackbar.make(binding.root, R.string.page_removed, UNDO_DURATION_MS)
                .setAction(R.string.undo) {
                    // Another home profile on show since (#132): the page
                    // left with its own layout, so the removal stands.
                    if (viewModel.homeProfileSwitches != switches) {
                        removed.widgets.forEach(widgets::releaseWidget)
                        return@setAction
                    }
                    viewModel.restorePage(removed)
                    followRemovedPages(count, removed.page)
                    onUndo()
                }
            // Over the Desktop previews scrim, so Undo isn't a tap on the scrim.
            if (desktopPreviews.isShowing) snackbar.view.elevation = dp(OVER_PREVIEWS_ELEVATION_DP)
            // In edit mode, over the peeking Widgets sheet rather than under it.
            when {
                ::editMode.isInitialized && editMode.isOpen -> snackbar.anchorView = binding.editWidgetSheet
                binding.dockBar.isVisible -> snackbar.anchorView = binding.dockBar
            }
            snackbar.addCallback(object : Snackbar.Callback() {
                override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                    if (event != DISMISS_EVENT_ACTION) removed.widgets.forEach(widgets::releaseWidget)
                    if (undoSnackbar === transientBottomBar) undoSnackbar = null
                }
            })
            undoSnackbar = snackbar
            snackbar.show()
        }
    }

    // Says what stayed on the home screen, and offers the move back.
    private fun showFolderMovedBar(move: com.hypernova.launcher.data.FolderMove) {
        val text = if (move.leftBehind == 0) {
            getString(R.string.moved_to_drawer)
        } else {
            resources.getQuantityString(R.plurals.moved_to_drawer_left_behind, move.leftBehind, move.leftBehind)
        }
        val snackbar = Snackbar.make(binding.root, text, UNDO_DURATION_MS)
            .setAction(R.string.undo) { viewModel.undoFolderMove(move) }
        if (binding.dockBar.isVisible) snackbar.anchorView = binding.dockBar
        val page = move.items.firstNotNullOfOrNull { it.desktopPage() }
        snackbar.addCallback(object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                if (undoSnackbar !== transientBottomBar) return
                undoSnackbar = null
                if (event != DISMISS_EVENT_ACTION) removeEmptyPages(emptied = page)
            }
        })
        undoSnackbar = snackbar
        snackbar.show()
    }

    // Posted: a drag can end inside the pickup of the next one (its settle cut
    // short), and that drag is under way by the time this runs.
    override fun onDragFinished(sourcePage: Int?) {
        binding.root.post { removeEmptyPages(emptied = sourcePage) }
    }

    private fun LauncherItem.desktopPage(): Int? = page.takeIf { container == ContainerType.WORKSPACE }

    // Remove empty pages: every page left with nothing on it goes, but the
    // home page and the one in view - so a page being filled (edit mode's
    // "+", a widget's setup screen) is never taken from under it. Runs when
    // a drag ends, when the pager comes to rest and when an Undo times out;
    // not while anything is still moving items or pages about.
    //
    // emptied: a page the user just emptied (its last item removed or
    // dragged away). That one goes even while in view - it is not a page
    // being filled - and the pager steps back onto the page before it.
    private fun removeEmptyPages(emptied: Int? = null) {
        if (!emptyPagesRemovable()) return
        val inView = workspaceAdapter.realPage(binding.workspacePager.currentItem)
        val count = workspaceAdapter.realPageCount
        val keep = if (emptied == inView) emptySet() else setOf(inView)
        viewModel.removeEmptyPages(keep) { removed ->
            val remaining = count - removed.size
            val shifted = inView - removed.count { it < inView }
            val page = if (inView in removed) shifted - 1 else shifted
            followRemovedPages(remaining, page.coerceIn(0, remaining - 1))
        }
    }

    private fun emptyPagesRemovable(): Boolean =
        viewModel.state.value.prefs.removeEmptyPages &&
            !drag.isArmed && !drag.isActive && drag.settlingItemId == null &&
            !(::editMode.isInitialized && editMode.isOpen) &&
            !desktopPreviews.isShowing && pendingEditAddPage == null && undoSnackbar == null &&
            binding.workspacePager.scrollState == androidx.viewpager2.widget.ViewPager2.SCROLL_STATE_IDLE &&
            workspaceAdapter.realPageCount > 1 && !workspaceAdapter.isAddPage(binding.workspacePager.currentItem)

    // Pages before the one in view went, so it is further left now. The
    // adapter may have the new count already (then the pager moves at once)
    // or not yet (then the emission bringing it does; see observeState).
    private fun followRemovedPages(pageCount: Int, page: Int) {
        if (workspaceAdapter.realPageCount == pageCount) {
            showPageAfterRemoval(page)
        } else {
            pendingPageAfterRemoval = PageAfterRemoval(pageCount, page)
        }
    }

    // No scroll event tells the indicator and the wallpaper when the pager
    // jumps to a page showing what it already showed.
    private fun showPageAfterRemoval(page: Int) {
        binding.workspacePager.setCurrentItem(workspaceAdapter.centerPosition(page), false)
        viewModel.setCurrentPage(page)
        binding.pageIndicator.onPageScrolled(page, 0f)
        updateWallpaperOffset(page.toFloat())
        if (::editMode.isInitialized) editMode.onPageChanged()
    }

    // A placeholder's menu (#103): the app's store page, Remove, and Remove
    // missing apps for every placeholder at once. Its app isn't there, so
    // nothing else an app's menu holds would work.
    private fun addPlaceholderRows(
        menu: HypernovaPopupMenu,
        item: LauncherItem,
        close: () -> Unit = {},
        remove: () -> Unit
    ) {
        item.packageName?.let { pkg ->
            menu.addRow(getString(R.string.placeholder_open_store), R.drawable.ic_play_store) {
                close()
                openPlayStore(pkg)
            }
        }
        if (desktopLocked) return
        menu.addRow(getString(R.string.remove), R.drawable.ic_menu_remove_item) { remove() }
        menu.addRow(getString(R.string.remove_missing_apps), R.drawable.ic_menu_remove_item) {
            close()
            com.hypernova.launcher.ui.MissingApps.confirmRemove(this, viewModel)
        }
    }

    // A placeholder tapped (#103): its app is not installed, and its store
    // page is offered. The store app opens it; the launcher itself goes
    // online for nothing.
    private fun offerPlaceholderApp(item: LauncherItem) {
        val pkg = item.packageName ?: return
        val label = viewModel.overrideFor(item)?.customLabel ?: item.label
        MaterialAlertDialogBuilder(this)
            .setTitle(label)
            .setMessage(R.string.placeholder_message)
            .setPositiveButton(R.string.placeholder_open_store) { _, _ -> openPlayStore(pkg) }
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
    }

    private fun openPlayStore(packageName: String) {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$packageName"))
            )
        }.onFailure {
            openUri("https://play.google.com/store/apps/details?id=$packageName")
        }
    }

    // Android only lets a launcher end an app's background processes, and
    // from Android 14 on not even those of another app, so the toast says
    // what was asked rather than claiming the app closed (#169).
    private fun closeApp(packageName: String, label: CharSequence, toast: Boolean = true) {
        runLogged("close app") {
            getSystemService(android.app.ActivityManager::class.java)
                ?.killBackgroundProcesses(packageName)
        }
        if (toast) Toast.makeText(this, getString(R.string.app_closed, label), Toast.LENGTH_SHORT).show()
    }

    // An app in another profile can't be ended from here (closeApp would
    // end the personal copy): it is just opened again. An app picked for
    // Pause before opening (#123) is ended only on Open anyway, so Not now
    // leaves it running.
    private fun relaunchApp(app: LaunchableApp) {
        val relaunch = {
            if (inOwnProfile(app)) closeApp(app.packageName, app.label, toast = false)
            launchAppNow(app, null)
        }
        if (viewModel.pausesBeforeOpening(app)) showLaunchPause(app, relaunch) else relaunch()
    }

    private fun inOwnProfile(app: LaunchableApp): Boolean =
        app.userSerial == 0L || app.userSerial == viewModel.appCatalog().ownUserSerial()

    // Read in the app's own profile: an app only in the work profile isn't
    // installed for the launcher's user, so Save APK always failed for it
    // (B44).
    private fun saveApk(app: LaunchableApp) {
        val packageName = app.packageName
        val user = viewModel.appCatalog().userForSerial(app.userSerial) ?: android.os.Process.myUserHandle()
        val info = runCatching {
            getSystemService(LauncherApps::class.java).getApplicationInfo(packageName, 0, user)
        }.getOrNull()
        if (info == null) {
            Toast.makeText(this, R.string.apk_save_failed, Toast.LENGTH_SHORT).show()
            return
        }
        // A split app saves as one .apks archive: base.apk alone doesn't
        // install.
        val files = com.hypernova.launcher.data.ApkArchive.files(info.sourceDir, info.splitSourceDirs)
        val name = com.hypernova.launcher.data.ApkArchive.fileName(packageName, files)
        viewModel.pendingApk = files
        runLogged("open APK save picker") {
            if (com.hypernova.launcher.data.ApkArchive.isArchive(files)) saveApksLauncher.launch(name)
            else saveApkLauncher.launch(name)
        }.onFailure { viewModel.pendingApk = null }
    }

    // onPicked reports the committed label (null = cleared) so the Edit sheet
    // can refresh its row without reading the async model write back.
    // The action picker for an icon swipe: the launcher's actions (Jump to
    // page included), any app or one of its shortcuts, or an app's shortcut
    // screen. Targets are stored as LaunchTarget strings, action uris
    // (ActionShortcut) or intent URIs (CreatedShortcuts).
    private fun showSwipeActionPicker(item: LauncherItem, down: Boolean, onPicked: (String?) -> Unit = {}) {
        // An app's icon can also pop up the app's widget (#129), and a
        // folder's open its first app, listed first, right under Nothing.
        val actions = listOfNotNull(GestureAction.LAUNCH_FOLDER_ITEM.takeIf { item.itemType == ItemType.FOLDER }) +
            com.hypernova.launcher.gesture.ActionShortcut.homeChoices +
            listOfNotNull(GestureAction.SHOW_WIDGET.takeIf { item.itemType == ItemType.APP })
        com.hypernova.launcher.ui.ActionPickerSheet.show(
            this,
            viewModel,
            getString(if (down) R.string.set_swipe_down_action else R.string.set_swipe_up_action),
            actions
        ) { pick ->
            fun save(target: String?, label: String?) {
                viewModel.setSwipeAction(item.id, target, label, down)
                onPicked(label)
            }
            when (pick) {
                com.hypernova.launcher.ui.ActionPick.None -> save(null, null)
                is com.hypernova.launcher.ui.ActionPick.Action ->
                    save(com.hypernova.launcher.gesture.ActionShortcut.encode(pick.action), pick.label)
                is com.hypernova.launcher.ui.ActionPick.Page -> {
                    val page = pick.index.toString()
                    val target = com.hypernova.launcher.gesture.ActionShortcut.encode(GestureAction.JUMP_TO_PAGE, page)
                    save(target, pick.label)
                }
                is com.hypernova.launcher.ui.ActionPick.FolderItem -> save(
                    com.hypernova.launcher.gesture.ActionShortcut.encode(
                        GestureAction.LAUNCH_FOLDER_ITEM, pick.index.toString()
                    ),
                    pick.label
                )
                // With the app's profile: a swipe can open a work app from a
                // personal icon, and used to open its personal copy.
                is com.hypernova.launcher.ui.ActionPick.App -> {
                    val component = ComponentName(pick.app.packageName, pick.app.className).flattenToString()
                    save("$component@${pick.app.userSerial}", pick.app.label)
                }
                is com.hypernova.launcher.ui.ActionPick.Shortcut ->
                    save("${pick.app.packageName}|${pick.shortcutId}@${pick.app.userSerial}", pick.label)
                is com.hypernova.launcher.ui.ActionPick.Activity -> save(pick.intentUri, pick.label)
                is com.hypernova.launcher.ui.ActionPick.Legacy -> {
                    viewModel.pendingSwipeShortcut = item.id to down
                    swipeShortcutPicked = onPicked
                    val create = Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(pick.component)
                    runLogged("open shortcut creator") { createSwipeShortcutLauncher.launch(create) }.onFailure {
                        viewModel.pendingSwipeShortcut = null
                        swipeShortcutPicked = null
                        Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // An app in a home folder: its home icon's rows, with Move to Home
    // among them. The folder's own order is changed by dragging.
    private fun folderMemberMenu(
        folder: LauncherItem,
        member: LauncherItem,
        memberView: View,
        closeFolder: () -> Unit,
        applied: (com.hypernova.launcher.data.LauncherModel) -> Unit
    ): HypernovaPopupMenu {
        val locked = desktopLocked
        val menu = newItemPopup(forItem = true)
        val remove = {
            val before = viewModel.state.value.model
            // The folder's last app takes the folder with it, and one of
            // two leaves the other in its place (#345).
            val left = viewModel.folderMembers(folder.id).size
            // A member's Undo bar shows in the folder's own window, as
            // Sort's does; when the folder goes, the folder closes and
            // the bar shows on the home screen.
            if (left <= 1) {
                removeItemWithUndo(folder)
            } else if (left == 2) {
                removeItemWithUndo(member)
            } else {
                removeItemWithUndo(member, memberView, applied)
            }
            applied(before)
        }
        if (member.placeholder) {
            addPlaceholderRows(menu, member, closeFolder, remove)
            return menu
        }
        addNotificationRows(menu, member.packageName, member.userSerial)
        if (!locked) {
            menu.addRow(getString(R.string.remove), R.drawable.ic_menu_remove_item, MenuPlace.REMOVE) { remove() }
        }
        member.packageName?.let { pkg ->
            if (member.itemType == ItemType.APP && !locked &&
                offersWidgets(pkg)
            ) {
                menu.addRow(getString(R.string.widgets_row), R.drawable.ic_menu_widgets) {
                    closeFolder()
                    widgets.showPickerFor(pkg)
                }
            }
            menu.addRow(getString(R.string.app_info), R.drawable.ic_menu_info, MenuPlace.APP_INFO) {
                viewModel.appCatalog().openAppInfo(pkg, member.className, member.userSerial)
            }
        }
        menu.addRow(getString(R.string.edit), R.drawable.ic_menu_edit) {
            // The folder closes first: as a focusable window it
            // would keep the keyboard from the sheet's name field.
            closeFolder()
            editFolderMember(member, allowSwipe = !locked)
        }
        if (!locked) addMoveToHomeRow(menu, folder, member, applied)
        member.toLaunchableApp()?.let { app ->
            addExtraRows(
                menu,
                PopupRows.decode(viewModel.state.value.prefs.popupItemsHome, PopupRows.homeDefaults),
                app
            )
        }
        addExportPngRow(menu, memberView, member.label)
        member.packageName?.let { pkg ->
            viewModel.appCatalog().appShortcuts(pkg, member.userSerial).take(4).forEach { shortcut ->
                // Held, a row drags out onto the home screen or the dock, as
                // from a home icon's menu; the card closes as the drag starts.
                menu.addShortcut(
                    shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id,
                    shortcutIcon(shortcut),
                    onLongPress = shortcutDrag(menu, pkg, shortcut, member.userSerial).takeUnless { locked }
                ) {
                    closeFolder()
                    launchShortcut(pkg, shortcut.id, member.userSerial)
                }
            }
        }
        return menu
    }

    // A folder inside a folder (#369) gets a folder's Edit sheet.
    private fun editFolderMember(member: LauncherItem, allowSwipe: Boolean) {
        if (member.itemType == ItemType.FOLDER) {
            FolderEditSheet.show(
                this, lifecycleScope, viewModel, member, ::pickPhoto,
                onEditSwipe = { down, onPicked -> showSwipeActionPicker(member, down) { onPicked(it) } }
            )
        } else {
            showItemEditSheet(member, allowSwipe)
        }
    }

    private fun addMoveToHomeRow(
        menu: HypernovaPopupMenu,
        folder: LauncherItem,
        member: LauncherItem,
        applied: (com.hypernova.launcher.data.LauncherModel) -> Unit
    ) {
        menu.addRow(getString(R.string.remove_from_folder), R.drawable.ic_menu_add) {
            placeTapped(pageForFolderMembers(folder)) { spot ->
                val before = viewModel.state.value.model
                // The move a drag onto that free cell makes, so a folder
                // left with one app gives way to it here too.
                viewModel.moveItemToWorkspace(member.id, spot.page, spot.cellX, spot.cellY, mergeFolders = false)
                applied(before)
            }
        }
    }

    // A tap in a home folder's card. A folder inside opens in the card's
    // place (#369); Back then closes it, as a drawer folder's does.
    private fun openFolderMember(anchor: View, member: LauncherItem, closeCard: () -> Unit) {
        // A swipe-to-open folder inside works as on home: a tap opens its
        // cover app, and only a folder with nothing to launch opens.
        val target = if (member.itemType == ItemType.FOLDER && member.swipeToOpen) {
            viewModel.folderCoverMember(member) ?: member
        } else {
            member
        }
        if (target.itemType == ItemType.FOLDER) {
            closeCard()
            showFolderPopup(anchor, target)
        } else {
            if (viewModel.state.value.prefs.folderCloseOnLaunch) closeCard()
            launchItem(target)
        }
    }

    // A swipe-to-open folder inside a folder: its tap launches its cover
    // app, so a screen reader gets the open as an action of its own, as on
    // home. Tiles are recycled, so another member's tile drops it (no label
    // and no command).
    private fun bindOpenFolderAction(tile: View, member: LauncherItem, open: (LauncherItem) -> Unit) {
        val opensOnSwipe = member.itemType == ItemType.FOLDER && member.swipeToOpen
        ViewCompat.replaceAccessibilityAction(
            tile,
            androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.a11y_open_folder, null
            ),
            if (opensOnSwipe) getString(R.string.open_folder) else null,
            if (opensOnSwipe) { _, _ -> open(member); true } else null
        )
    }

    // A home folder card's icons: apps with their badges, shortcuts with
    // their own pictures, and a folder inside (#369) as its preview, as it
    // would show on home, with its apps' summed badge.
    private fun drawFolderTiles(adapter: FolderMemberAdapter) {
        adapter.decorateIcon = { icon, member ->
            if (member.itemType == ItemType.FOLDER) {
                itemIcons.folderWithBadge(icon, member)
            } else {
                itemIcons.withBadge(icon, member)
            }
        }
        adapter.shortcutIcon = { member ->
            when (member.itemType) {
                // A placeholder's app isn't there to draw from (#103).
                ItemType.SHORTCUT -> itemIcons.intentItemIcon(member)
                    ?: member.takeIf { it.placeholder }?.let(itemIcons::placeholderIcon)
                ItemType.APP -> member.takeIf { it.placeholder }?.let(itemIcons::placeholderIcon)
                ItemType.FOLDER -> itemIcons.folderPreviewDrawable(member)
                else -> null
            }
        }
    }

    // A folder a drag springs open (springOpenFolder): the item the drag
    // carries, shown as a place at the end of the card, the home drag's
    // picture, and the write for a drop at a place in the card.
    private class FolderSpring(
        val member: LauncherItem,
        val picture: LiveDragController.SpringPicture,
        val drop: (Int) -> Unit
    )

    // spring: opened under a drag (FolderSpring); the card's window and the
    // drag carried on inside it are handed back for it.
    private fun showFolderPopup(
        anchor: View,
        folder: LauncherItem,
        spring: FolderSpring? = null
    ): LiveDragController.SpringFolder? {
        var folderAdapter: FolderMemberAdapter? = null
        var popup: android.widget.PopupWindow? = null
        // Moving an app inside the card, before it is taken out past the
        // card's edge (FolderReorderDrag).
        var reorder: FolderReorderDrag? = null
        // A member's long-press menu, closed with the folder: Back, Home,
        // the screen going off and rotation all close the folder, and the
        // menu used to float on over the home screen, its rows still aimed
        // at the closed folder.
        var memberMenu: HypernovaPopupMenu? = null

        // The folder shows its members again once a change is saved - waited
        // for, not guessed at with a delay.
        fun applied(before: com.hypernova.launcher.data.LauncherModel) {
            lifecycleScope.launch {
                withTimeoutOrNull(FOLDER_SAVE_WAIT_MS) { viewModel.state.first { it.model !== before } }
                val remaining = viewModel.folderMembers(folder.id)
                if (remaining.isEmpty()) popup?.dismiss() else folderAdapter?.submit(remaining)
            }
        }

        val folderPrefs = viewModel.state.value.prefs
        val adapter = FolderMemberAdapter(
            appCatalog = viewModel.appCatalog(),
            showLabels = folderPrefs.folderLabels,
            labelPrefs = folderPrefs,
            iconScale = LauncherModes.iconScale(
                folderPrefs, if (folderPrefs.folderMatchDesktop) folderPrefs.iconScale else folderPrefs.folderIconScale
            ),
            onClick = { openFolderMember(anchor, it) { popup?.dismiss() } },
            // An app in a home folder is a home icon like any other: its
            // menu while the finger is held, and a drag once it moves - to
            // another place in the folder, or out past the card's edge onto
            // the home screen or the dock. The card is its own
            // window, so the gesture's touches come in through its
            // interceptor (below), not dispatchTouchEvent.
            onLongPress = { memberView, member ->
                memberMenu?.dismiss()
                drag.arm(memberView, DragPayload.ExistingItem(member.id), window = popup) {
                    folderMemberMenu(folder, member, memberView, { popup?.dismiss() }, ::applied).also {
                        it.show(memberView, menuTouchX)
                        memberMenu = it
                    }
                }
                reorder?.let(drag::armWindowDrag)
            }
        )
        drawFolderTiles(adapter)
        // Swipes work in the open folder too, as on the home screen: an
        // app's, and a folder inside's from its Edit sheet. A swipe-to-open
        // folder's swipe up opens it in place of this card.
        val openInPlace: (LauncherItem) -> Unit = {
            popup?.dismiss()
            showFolderPopup(anchor, it)
        }
        adapter.attachSwipe = { tile, member ->
            val close = { if (viewModel.state.value.prefs.folderCloseOnLaunch) popup?.dismiss() }
            attachIconSwipe(tile, member, close, openFolder = openInPlace)
            // A recycled tile drops the last member's swipe actions here too.
            attachSwipeActions(
                tile, member, com.hypernova.launcher.ui.IconSwipeActions.offered(member), close, openInPlace
            )
            bindOpenFolderAction(tile, member, openInPlace)
        }
        folderAdapter = adapter
        // Move earlier / Move later on each app: the reorder a drag in the
        // card makes, for a screen reader or a switch (#76). Not under a
        // locked desktop, which refuses that drag.
        adapter.onReordered = { order -> reorderFolderByHand(folder.id, order) }
        adapter.canReorder = { !com.hypernova.launcher.ui.LauncherModes.locked(viewModel.state.value.prefs) }
        // The item a drag springs the folder open for waits at the end, an
        // empty place until it is let go in the card.
        spring?.let { adapter.hiddenItemId = it.member.id }

        animateWallpaperZoom(1f)
        val prefs = viewModel.state.value.prefs
        popup = folderPopup.show(
            anchor = anchor,
            title = folder.label,
            members = viewModel.folderMembers(folder.id) + listOfNotNull(spring?.member),
            adapter = adapter,
            columnsOverride = prefs.folderColumns,
            mode = prefs.folderMode,
            alignBottom = prefs.folderAlignBottom,
            rowsOverride = prefs.folderRows,
            scroll = prefs.folderScroll,
            surfaceColor = com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                .of(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER).surface,
            textColor = com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                .of(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER).text,
            cornerRadiiDp = com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                .of(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER).cornerRadiiDp,
            showTitle = prefs.folderShowName,
            showCount = prefs.folderShowCount,
            shadow = prefs.folderShadow,
            animate = Animations.enabled(prefs),
            speed = Animations.factor(prefs),
            openAnimation = com.hypernova.launcher.ui.FolderOpenAnimation.of(prefs),
            keepAboveScreenY = dockTopOnScreen(),
            keepBesideScreenX = sideDockOnScreen(),
            dockColumnWidth = sideDockColumnPx(prefs),
            onRename = { viewModel.renameFolder(folder.id, it) },
            // The title row's overflow: Select apps and Sort, as the folder's
            // long-press has them. Opened by a tap, so modal at once, and the
            // card's touch interceptor closes it on a tap outside it.
            onMenu = menu@{ button ->
                memberMenu?.dismiss()
                // Every row changes the layout, as the long-press menu's
                // locked state has none of them.
                if (com.hypernova.launcher.ui.DesktopLock.refused(this@LauncherActivity, viewModel)) return@menu
                val menu = newItemPopup()
                menu.addRow(getString(R.string.select_apps), R.drawable.ic_menu_select_apps) {
                    // The folder closes first: as a focusable window it stays
                    // the IME target even under the dialog, so the checklist's
                    // rename field could never summon the keyboard while it
                    // was up.
                    popup?.dismiss()
                    showFolderChecklist(folder)
                }
                menu.addRow(getString(R.string.sort), R.drawable.ic_menu_sort) {
                    // The folder's window covers the activity's, so its
                    // Undo bar shows in the folder's own window.
                    sortFolderWithUndo(folder.id, popup?.contentView, ::applied)
                }
                addMoveToDrawerRow(menu, folder) { popup?.dismiss() }
                drag.activeItemPopup = menu
                menu.show(button)
                menu.makeModal()
                memberMenu = menu
            },
            onDismiss = {
                // A shortcut being dragged out of a member's menu closes the
                // card too, and that close is the drag's as well.
                val menuCarried = memberMenu?.let { drag.ownsGestureIn(it.window) } == true
                cardSwipeClose.onCardClosed(
                    SystemClock.uptimeMillis(), carried = popup?.let(drag::ownsGestureIn) == true || menuCarried
                )
                // That menu carries the rest of the gesture, and closes with
                // its drop.
                if (!menuCarried) memberMenu?.dismiss()
                memberMenu = null
                // Closed under a held app or its drag (a home press, Back, a
                // rotation): the rest of that gesture would only ever have
                // come through this card, so it ends here.
                drag.onWindowDismissed(popup)
                // Not a card opened since over this one (a folder a drag out
                // of this one sprang open), which stays the open one.
                if (activeFolderPopup === popup) {
                    activeFolderPopup = null
                    activeFolderAdapter = null
                    animateWallpaperZoom(0f)
                }
            }
        )
        // Every touch on the card goes through the item gesture first: an
        // app held there, the drag it becomes, and the press that closes its
        // menu once modal, swallowed so it doesn't also launch the app it
        // lands on. A modal menu leaves outside taps to its host (see
        // makeModal), and the card's window is the host here: the activity
        // never sees taps in a folder.
        cardSwipeClose.onCardShown()
        popup.setTouchInterceptor { _, ev ->
            cardSwipeClose.onTouch(ev.actionMasked)
            drag.routeGesture(ev, popup)
        }
        reorder = (popup.contentView as? ViewGroup)?.let { content ->
            FolderReorderDrag(content, adapter, { viewModel.state.value.prefs }) { order ->
                reorderFolderByHand(folder.id, order)
            }
        }
        activeFolderPopup = popup
        activeFolderAdapter = adapter
        openFolder = OpenFolder(popup, itemId = folder.id, groupId = null)
        if (spring == null) return null
        val window = popup
        val inCard = reorder ?: return null
        inCard.springIn(spring.member.id, spring.picture) { index ->
            val before = viewModel.state.value.model
            spring.drop(index)
            applied(before)
        }
        return LiveDragController.SpringFolder(window, inCard)
    }

    // The folder-popup Edit checklist: every visible app, checked = member.
    // Newly checked apps become fresh items inside the folder; unchecked
    // members move out to a free workspace cell (or are removed when no page
    // has room).
    private fun showFolderChecklist(folder: LauncherItem) {
        val apps = viewModel.visibleApps()
        if (apps.isEmpty()) return
        fun keyOf(pkg: String?, cls: String?, serial: Long) = "$serial/$pkg/$cls"
        val memberByKey = HashMap<String, LauncherItem>()
        // App icons only. A pinned shortcut carries its app's package and
        // class, and ticked the app as if it were in the folder - unticking
        // it then took the shortcut out.
        viewModel.folderMembers(folder.id).filter { it.itemType == ItemType.APP }.forEach { member ->
            memberByKey.putIfAbsent(keyOf(member.packageName, member.className, member.userSerial), member)
        }
        val checked = apps
            .map { keyOf(it.packageName, it.className, it.userSerial) in memberByKey }
            .toBooleanArray()

        val checklist = com.hypernova.launcher.ui.AppChecklist(
            this, apps, checked.copyOf(), viewModel.appCatalog()::iconFor, LaunchableApp::label
        )
        checklist.show(shownFolderName(folder.label)) { ticks ->
            val added = ArrayList<LaunchableApp>()
            val removed = HashSet<String>()
            apps.forEachIndexed { index, app ->
                val member = memberByKey[keyOf(app.packageName, app.className, app.userSerial)]
                when {
                    ticks[index] && member == null -> added += app
                    !ticks[index] && member != null -> removed += member.id
                }
            }
            if (added.isNotEmpty() || removed.isNotEmpty()) {
                viewModel.applyFolderChecklist(folder.id, added, removed)
            }
        }
    }

    // Where a member taken out of a folder goes: the folder's page. A docked
    // folder's page is left over from before it was docked and may be gone,
    // so its members land on the page in view instead.
    private fun pageForFolderMembers(folder: LauncherItem): Int {
        val lastPage = (viewModel.state.value.model.pageCount - 1).coerceAtLeast(0)
        val page = if (folder.container == ContainerType.DOCK) {
            workspaceAdapter.realPage(binding.workspacePager.currentItem)
        } else {
            folder.page
        }
        return page.coerceIn(0, lastPage)
    }

    // A drawer folder card's tiles: its apps as transient APP items, and the
    // folders inside it as FOLDER items, each put in held by its item id.
    // keys: each tile's member key by its item id, for a reorder (#76).
    private fun drawerFolderItems(
        group: DrawerGroup,
        members: List<LaunchableApp>,
        held: MutableMap<String, DrawerGroup>,
        keys: MutableMap<String, String>
    ): List<LauncherItem> = viewModel.drawerFolderContents(group, members).map { pick ->
        val item = when (pick) {
            is com.hypernova.launcher.data.GroupPick.App -> pick.app.let { app ->
                LauncherItem(
                    id = "drawer-folder/${app.userSerial}/${app.packageName}/${app.className}",
                    itemType = ItemType.APP,
                    label = app.label,
                    packageName = app.packageName,
                    className = app.className,
                    userSerial = app.userSerial
                )
            }
            is com.hypernova.launcher.data.GroupPick.Folder -> {
                val id = "drawer-folder/folder/${pick.group.id}"
                held[id] = pick.group
                LauncherItem(
                    id = id, itemType = ItemType.FOLDER, label = pick.group.name, hideLabel = pick.group.hideLabel
                )
            }
        }
        keys[item.id] = viewModel.drawerMemberKey(pick)
        item
    }

    // Drawer folders (FOLDER-type groups): the same popup chrome fed from
    // LaunchableApps via transient items - nothing here touches the model.
    private fun showDrawerFolderPopup(anchor: View, group: DrawerGroup, members: List<LaunchableApp>) {
        val prefs = viewModel.state.value.prefs
        // Its apps, and the drawer folders inside it (#229) as folder tiles.
        val held = HashMap<String, DrawerGroup>()
        val keys = HashMap<String, String>()
        val items = drawerFolderItems(group, members, held, keys)
        var popup: android.widget.PopupWindow? = null
        // Moving an app inside the card, before it is taken out past the
        // card's edge, as in a home folder (#76). The folder keeps the
        // order its card shows from then on.
        var reorder: FolderReorderDrag? = null
        val reordered: (List<String>) -> Unit = { order ->
            viewModel.reorderDrawerFolder(group.id, order.mapNotNull(keys::get))
        }
        // An app's menu open over the card, if any: it closes with the card.
        var memberMenu: HypernovaPopupMenu? = null
        // The group's name as of now: a rename typed into the title is saved
        // as the popup closes, which Edit does before opening the checklist.
        var groupName = group.name
        val adapter = FolderMemberAdapter(
            appCatalog = viewModel.appCatalog(),
            showLabels = prefs.folderLabels,
            labelPrefs = prefs,
            iconScale = LauncherModes.iconScale(prefs, if (prefs.folderMatchDesktop) prefs.iconScale else prefs.folderIconScale),
            onClick = { item ->
                // A folder inside opens in this card's place; Back then
                // closes it, not back to this one.
                val child = held[item.id]
                if (child != null || viewModel.state.value.prefs.folderCloseOnLaunch) popup?.dismiss()
                child?.let { showDrawerFolderPopup(anchor, it, viewModel.drawerFolderApps(it)) }
                item.toLaunchableApp()?.let { launchApp(it) }
            },
            // An app in a drawer folder is a drawer icon like any other: its
            // menu, and a drag once the finger moves - to another place in
            // the card, or out past its edge to the home screen. The
            // card is its own window, so the gesture's touches come in
            // through its interceptor (below), not dispatchTouchEvent.
            onLongPress = { memberView, item ->
                // A folder inside: the drawer folder's menu, and a drag of
                // it to the home screen.
                held[item.id]?.let { child ->
                    val apps = viewModel.drawerFolderApps(child)
                    val payload = DragPayload.DrawerFolder(child, apps)
                    val draggable = viewModel.drawerFolderHasContent(child)
                    drag.arm(memberView, payload, window = popup, draggable = draggable) {
                        showDrawerFolderMenu(memberView, child, apps).also { memberMenu = it }
                    }
                }
                item.toLaunchableApp()?.let { app ->
                    drag.arm(memberView, DragPayload.DrawerApp(app), window = popup) {
                        showDrawerItemMenu(memberView, app, source = popup).also { memberMenu = it }
                    }
                }
                reorder?.let(drag::armWindowDrag)
            }
        )
        // Move earlier / Move later on each tile, as in a home folder.
        adapter.onReordered = reordered
        adapter.canReorder = { !com.hypernova.launcher.ui.LauncherModes.locked(viewModel.state.value.prefs) }
        adapter.decorateIcon = { icon, member ->
            itemIcons.withBadge(icon, member)
        }
        val heldIcons = HashMap<String, android.graphics.drawable.Drawable>()
        adapter.shortcutIcon = { member ->
            held[member.id]?.let { child ->
                heldIcons.getOrPut(member.id) {
                    itemIcons.drawerFolderIcon(child, viewModel.drawerFolderApps(child), nested = false)
                }
            }
        }
        popup = folderPopup.show(
            anchor = anchor,
            title = group.name,
            members = items,
            adapter = adapter,
            columnsOverride = prefs.folderColumns,
            mode = prefs.folderMode,
            alignBottom = prefs.folderAlignBottom,
            rowsOverride = prefs.folderRows,
            scroll = prefs.folderScroll,
            surfaceColor = com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                .of(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER).surface,
            textColor = com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                .of(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER).text,
            cornerRadiiDp = com.hypernova.launcher.ui.theme.Styles.resolve(this, prefs)
                .of(com.hypernova.launcher.ui.theme.SurfaceId.FOLDER).cornerRadiiDp,
            showTitle = prefs.folderShowName,
            showCount = prefs.folderShowCount,
            shadow = prefs.folderShadow,
            animate = Animations.enabled(prefs),
            speed = Animations.factor(prefs),
            openAnimation = com.hypernova.launcher.ui.FolderOpenAnimation.of(prefs),
            onRename = { newName -> groupName = viewModel.renameGroup(group, newName) },
            onMenu = {
                // The group editor rewrites the members pref; the drawer
                // rebuilds from the emission, so close the stale popup.
                popup?.dismiss()
                // Titled with the name it has now: a rename in the title may
                // not be stored yet.
                showDrawerGroupChecklist(group, groupName)
            },
            onDismiss = {
                // A menu a shortcut is being dragged out of carries the rest
                // of that gesture, and closes with its drop.
                memberMenu?.takeUnless { drag.ownsGestureIn(it.window) }?.dismiss()
                memberMenu = null
                // Closed under a held app or its drag (a home press, Back, a
                // rotation): the rest of that gesture would only ever have
                // come through this card, so it ends here.
                drag.onWindowDismissed(popup)
                // Not a home folder a drag out of this card sprang open
                // since, which stays the open one.
                if (activeFolderPopup === popup) {
                    activeFolderPopup = null
                    activeFolderAdapter = null
                    // The drawer sheet is usually still open underneath;
                    // only release the wallpaper zoom when it isn't.
                    if (!drawer.isExpanded) animateWallpaperZoom(0f)
                }
            }
        )
        // Every touch on the card goes through the item gesture first: an
        // app held there, the drag it becomes, and the press that closes its
        // menu once modal (without also launching the app it lands on).
        popup.setTouchInterceptor { _, ev -> drag.routeGesture(ev, popup) }
        reorder = (popup.contentView as? ViewGroup)?.let { content ->
            FolderReorderDrag(content, adapter, { viewModel.state.value.prefs }, reordered)
        }
        activeFolderPopup = popup
        activeFolderAdapter = adapter
        openFolder = OpenFolder(popup, itemId = null, groupId = group.id)
    }

    // Full screen over the desktop, the search window keeps it faded as the
    // drawer does; the feed hides it already when search opens there.
    private fun holdHomeUnderSearch(fullScreen: Boolean) {
        if (fullScreen && !(::feed.isInitialized && feed.isOpen)) drawer.holdHomeForSearch(true)
        // The window style leaves home in view under its dim: out of
        // TalkBack's reach until search closes, so its icons can't be
        // reached, or opened, from the search window (B149).
        if (!fullScreen) setHomeAccessible(false)
    }

    private fun setHomeAccessible(accessible: Boolean) {
        val mode = if (accessible) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        listOf(
            binding.workspacePager, binding.dockBar, binding.desktopSearchBar, binding.pageIndicator,
            binding.glanceHeader, binding.listHome
        )
            .forEach { it.importantForAccessibility = mode }
    }

    // A drawer tab held, or tapped while it shows. A group tab: Add to Home (a
    // copy as a home folder), Select apps, Edit tab (its page in Settings >
    // Drawer groups), Move left and Move right (#71; each hidden at its end
    // of the bar), and Group settings (the Drawer groups list). The All tab:
    // its hidden apps, shown in its list for a moment (Show hidden apps) or
    // picked (Hide apps), and Group settings. Handed back so a drag of the
    // tab can close it.
    private fun showDrawerTabMenu(anchor: View, group: DrawerGroup?): HypernovaPopupMenu {
        drawer.hideKeyboardIfShowing()
        val menu = newItemPopup()
        if (group == null) {
            // Says what it will do: shown, the hidden apps go back out of sight.
            if (drawer.hiddenAppsShown) {
                menu.addRow(getString(R.string.hide_hidden_apps), R.drawable.ic_menu_hide) { drawer.toggleHiddenApps() }
            } else {
                menu.addRow(getString(R.string.show_hidden_apps), R.drawable.ic_menu_show) {
                    // Not on a drawer closed meanwhile: its next opening
                    // would show them.
                    hiddenGate.reveal {
                        if (!drawer.hiddenAppsShown && drawer.isVisible && !drawer.isClosing) drawer.toggleHiddenApps()
                    }
                }
            }
            menu.addRow(getString(R.string.hide_apps), R.drawable.ic_menu_hide) {
                hiddenGate.reveal(then = ::showHiddenAppsChecklist)
            }
            menu.addRow(getString(R.string.rename), R.drawable.ic_menu_edit) {
                com.hypernova.launcher.ui.AllTab.rename(this, viewModel.state.value.prefs) { name ->
                    val prefs = viewModel.state.value.prefs
                    viewModel.set(
                        com.hypernova.launcher.data.Pref.styleConfig,
                        com.hypernova.launcher.ui.LauncherModes.extrasInto(prefs.styleConfig) { it.copy(allTabName = name) }
                    )
                }
            }
        } else {
            // Same rows, same order as a drawer folder's menu (#241).
            addGroupToHomeRow(menu, group, viewModel.appsInGroup(group))
            menu.addRow(getString(R.string.select_apps), R.drawable.ic_menu_select_apps) {
                showDrawerGroupChecklist(group)
            }
            menu.addRow(getString(R.string.edit), R.drawable.ic_menu_edit) { openDrawerGroupSettings(group.id) }
            // A reorder without the drag. Left and right on screen: the
            // bar runs right to left in a right-to-left language.
            if (drawer.tabMoveOrder(group, toLeft = true) != null) {
                menu.addRow(getString(R.string.a11y_move_left), R.drawable.ic_menu_move_left) {
                    drawer.moveTab(group, toLeft = true)
                }
            }
            if (drawer.tabMoveOrder(group, toLeft = false) != null) {
                menu.addRow(getString(R.string.a11y_move_right), R.drawable.ic_menu_move_right) {
                    drawer.moveTab(group, toLeft = false)
                }
            }
        }
        menu.addRow(getString(R.string.group_settings), R.drawable.ic_tab_settings) { openDrawerGroupSettings(null) }
        // Tracked as the item menus are, so back and home close it.
        drag.activeItemPopup = menu
        menu.show(anchor)
        return menu
    }

    // Settings > Drawer groups, on the group's own page (by its id), or the list.
    private fun openDrawerGroupSettings(group: String?) {
        startActivity(
            Intent(this, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_DRAWER_GROUP, group.orEmpty())
        )
    }

    // Settings' Hidden apps picker, from the All tab's menu.
    private fun showHiddenAppsChecklist() {
        val apps = viewModel.state.value.apps
        val checked = apps.map { viewModel.isAppHidden(it) }.toBooleanArray()
        val checklist = com.hypernova.launcher.ui.AppChecklist(
            this, apps, checked.copyOf(), viewModel.appCatalog()::iconFor, LaunchableApp::label
        )
        hiddenAppsChecklist = checklist.show(getString(R.string.hidden_apps)) { ticks ->
            apps.indices.filter { ticks[it] != checked[it] }.forEach { viewModel.setAppHidden(apps[it], ticks[it]) }
        }
    }

    private fun showDrawerGroupChecklist(group: DrawerGroup, name: String? = null) {
        // A folder on the personal list offers no work apps while they have
        // their own tab.
        val personalOnly = group.type == com.hypernova.launcher.data.DrawerGroupType.FOLDER && viewModel.workTabActive()
        val apps = if (personalOnly) viewModel.personalApps() else viewModel.visibleApps()
        com.hypernova.launcher.ui.GroupChecklist(this, viewModel, itemIcons).show(group, apps, name)
    }

    private fun shortcutsFor(packageName: String, userSerial: Long): List<ShortcutInfo> {
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return emptyList()
        val user = viewModel.appCatalog().userForSerial(userSerial) ?: Process.myUserHandle()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )

        return runCatching {
            launcherApps.getShortcuts(query, user) ?: emptyList()
        }.getOrElse { emptyList() }
    }

    private val desktopLocked: Boolean
        get() = LauncherModes.locked(viewModel.state.value.prefs)

    // ---- LiveDragController.Host: what the drag engine asks of the activity
    // beyond the functions above that it shares with the rest of the screen.

    override val drawerExpanded: Boolean
        get() = ::drawer.isInitialized && drawer.isExpanded

    // The dock's top on screen, which a folder card opened over the home
    // screen stays above: none with the dock hidden or the drawer over it,
    // or as a side column (landscape), which is beside the cards, not below.
    private fun dockTopOnScreen(): Int? {
        val dock = binding.dockBar
        if (!dock.isShown || dock.height == 0 || drawerExpanded) return null
        if (dock.orientation == android.widget.LinearLayout.VERTICAL) return null
        return IntArray(2).also(dock::getLocationOnScreen)[1]
    }

    // How wide a side dock's column stands, with the search pill beside it
    // when it has one: what a home folder's window leaves out of its
    // landscape columns, and its icon's preview with it. Worked out from the
    // settings, not the laid-out column, so a preview drawn before a
    // rotation's layout picks the same members the window opens with. 0
    // without a side dock.
    private fun sideDockColumnPx(prefs: LauncherPrefs): Int {
        val edge = sideDockEdge(prefs)
        if (edge == 0) return 0
        val slot = BottomChrome.slotFor(
            SearchBarPlacement.fromName(SearchBarConfig.decode(prefs.searchBarConfig).desktop.placement),
            prefs.dockEnabled, sideDock = true
        )
        val pill = com.hypernova.launcher.ui.SideDock.pillShown(
            prefs.dockSideSearchPill, edge, slot, prefs.searchBarWidgetId != 0
        )
        val pillWidth = if (pill) dp(BottomChrome.SEARCH_BAR_HEIGHT_DP) + dp(SIDE_DOCK_MARGIN_DP) else 0
        return sideDockWidthPx(prefs) + pillWidth
    }

    // The screen x span of a side dock's column, which a folder card opened
    // over the home screen keeps beside: the column itself and, standing
    // next to it, the search pill and the gap before it. None with the dock
    // a row or hidden, or the drawer over it.
    private fun sideDockOnScreen(): IntRange? {
        val dock = binding.dockBar
        if (!dock.isShown || dock.width == 0 || drawerExpanded) return null
        if (dock.orientation != android.widget.LinearLayout.VERTICAL) return null
        val left = IntArray(2).also(dock::getLocationOnScreen)[0]
        var right = left + dock.width
        var start = left
        // The pill: the search bar turned on its side beside the column.
        val bar = binding.desktopSearchBar
        if (bar.isShown && bar.rotation != 0f) {
            val pill = bar.height + dp(SIDE_DOCK_MARGIN_DP)
            val onLeft = left + right < 2 * IntArray(2).also(binding.root::getLocationOnScreen)[0] + binding.root.width
            if (onLeft) right += pill else start -= pill
        }
        return start until right
    }

    override fun onGestureDown(ev: MotionEvent) {
        menuTouchX = ev.x
    }

    // Release the hierarchy under a drag that has just begun: the anchor
    // drops its press, the pager or list under it never reads the movement
    // as a scroll, and the gesture detector, which saw the same down, lets
    // go too.
    override fun cancelTouchesBelow(cancel: MotionEvent) {
        super.dispatchTouchEvent(cancel)
        gestureDetector.onTouchEvent(cancel)
    }

    override fun exitEditMode() {
        if (::editMode.isInitialized && editMode.isOpen) editMode.exit()
    }

    override fun dockIconTopInsetPx(): Int = dp(DOCK_SLOT_PADDING_V_DP + DOCK_ITEM_PADDING_V_DP)

    override fun desktopIconBasePx(): Int = dp(ICON_BASE_DP)

    override fun isSettling(itemId: String): Boolean = drag.isSettling(itemId)

    // False when the drop can't be taken: the picture then flies back.
    override fun canMergeIntoDock(payload: DragPayload, rank: Int): Boolean =
        dockMergeItem(payload, preview = true)?.let {
            com.hypernova.launcher.data.DockFolders.target(viewModel.state.value.model, it, rank)
        } != null

    // The item a dock merge drops: the dragged one, or a new one for an app
    // or shortcut from the drawer. preview: only asking, so a shortcut isn't
    // pinned yet.
    private fun dockMergeItem(payload: DragPayload, preview: Boolean): LauncherItem? = when (payload) {
        is DragPayload.ExistingItem -> viewModel.state.value.model.items.firstOrNull { it.id == payload.itemId }
        is DragPayload.DrawerApp -> LauncherItem(
            id = java.util.UUID.randomUUID().toString(),
            itemType = ItemType.APP,
            container = ContainerType.DOCK,
            label = payload.app.label,
            packageName = payload.app.packageName,
            className = payload.app.className,
            userSerial = payload.app.userSerial
        )
        is DragPayload.DrawerShortcut -> {
            val shortcut = if (preview) null else shortcutItem(payload)
            LauncherItem(
                id = java.util.UUID.randomUUID().toString(),
                itemType = ItemType.SHORTCUT,
                container = ContainerType.DOCK,
                label = payload.label,
                packageName = shortcut?.owner?.packageName ?: payload.packageName,
                className = shortcut?.owner?.className,
                shortcutId = payload.shortcutId,
                userSerial = shortcut?.owner?.userSerial ?: payload.userSerial,
                iconBase64 = shortcut?.iconBase64
            )
        }
        else -> null
    }

    // A home or dock folder a drag has rested on opens with the dragged item
    // as a place at its end (the item a dock merge would drop, shown in the
    // folder), and the drag carries on in its card. A drop there puts the
    // item in at its place; a shortcut from search is pinned only then.
    override fun springOpenFolder(
        folderId: String,
        anchor: View,
        payload: DragPayload,
        picture: LiveDragController.SpringPicture
    ): LiveDragController.SpringFolder? {
        if (desktopLocked) return null
        val folder = viewModel.state.value.model.items
            .firstOrNull { it.id == folderId && it.itemType == ItemType.FOLDER } ?: return null
        val incoming = dockMergeItem(payload, preview = true) ?: return null
        val member = incoming.copy(
            container = ContainerType.FOLDER, folderId = folder.id, workspaceX = null, workspaceY = null
        )
        val spring = FolderSpring(member, picture) { index ->
            val item = if (payload is DragPayload.ExistingItem) {
                incoming
            } else {
                dockMergeItem(payload, preview = false)?.copy(id = member.id)
            }
            item?.let { viewModel.dropIntoFolder(it, folder.id, index) }
        }
        return showFolderPopup(anchor, folder, spring)
    }

    override fun handleDropToDock(payload: DragPayload, rank: Int, merge: Boolean): Boolean {
        if (desktopLocked) return false
        if (merge && canMergeIntoDock(payload, rank)) {
            dockMergeItem(payload, preview = false)?.let { viewModel.mergeIntoDock(it, rank) }
            return true
        }
        when (payload) {
            is DragPayload.ExistingItem -> {
                // A folder's app on a docked folder, its own included, can't
                // trade places with it - a folder goes into no folder - and
                // the move leaves both where they are.
                val model = viewModel.state.value.model
                if (LauncherRepository.movedToDock(model, payload.itemId, rank) === model) return false
                viewModel.moveItemToDock(payload.itemId, rank)
            }
            is DragPayload.DrawerApp, is DragPayload.DrawerShortcut, is DragPayload.DrawerFolder -> {
                // A drawer folder with none of its apps showing, nor any
                // inside its folders, has nothing to put there.
                if (payload is DragPayload.DrawerFolder && !viewModel.drawerFolderHasContent(payload.group)) {
                    return false
                }
                val page = workspaceAdapter.realPage(binding.workspacePager.currentItem)
                // A new item onto an occupied slot sends that icon to the
                // home screen, which needs a free cell somewhere.
                val model = viewModel.state.value.model
                val occupied = model.items.any { it.container == ContainerType.DOCK && it.rank == rank }
                if (occupied && (0 until model.pageCount).none { viewModel.firstFreeWorkspaceCell(it) != null }) {
                    Toast.makeText(this, R.string.no_room_anywhere, Toast.LENGTH_SHORT).show()
                    return false
                }
                when (payload) {
                    is DragPayload.DrawerApp -> viewModel.addAppToDock(payload.app, rank, page)
                    is DragPayload.DrawerShortcut -> {
                        val item = shortcutItem(payload)
                        viewModel.addShortcutToDock(item.owner, payload.shortcutId, payload.label, item.iconBase64, rank, page)
                    }
                    is DragPayload.DrawerFolder -> viewModel.addFolderToDock(payload.group, payload.apps, rank, page)
                }
            }
            // Widgets don't dock, nor do the add sheet's shortcut rows.
            is DragPayload.NewWidget, is DragPayload.NewShortcut -> return false
        }
        return true
    }

    override fun state(): LauncherUiState = viewModel.state.value

    // A home or dock item's icon with its badge. An app's icon, or a
    // folder's member, still to be rendered is left out (an app's draws
    // nothing yet), rendered on the icon thread, and `onLate` runs on the
    // main thread once it is in. A bind used to render it right there.
    private fun itemIcon(item: LauncherItem, onLate: () -> Unit): android.graphics.drawable.Drawable? {
        val shown = lastItemIcons[item.id]
        val fresh = when (item.itemType) {
            // A folder cover (#127) wears its cover app's icon, at the
            // folder's own size.
            ItemType.FOLDER -> when (val face = viewModel.folderFace(item)) {
                null -> itemIcons.folderPreviewDrawable(item, onLate, pendingAsNull = shown != null)
                else -> PausedIcon.of(leafIcon(face, onLate, item.isLargeIcon), viewModel.state.value, face)
            }
            else -> leafIcon(item, onLate, item.isLargeIcon)
        }
        // While a late icon renders, the item keeps the picture it last
        // showed: a page built again blanked its icons until they came
        // back, which read as the home screen reloading (#292).
        return badgedItemIcon(item, fresh?.also { lastItemIcons[item.id] = it } ?: shown)
    }

    // An app's, shortcut's or widget's own icon on the home screen or the
    // dock, or a folder cover's (#127); null while an app's renders.
    private fun leafIcon(
        item: LauncherItem,
        onLate: () -> Unit,
        large: Boolean
    ): android.graphics.drawable.Drawable? {
        val app = item.toLaunchableApp()
        return when (item.itemType) {
            ItemType.FOLDER -> null
            ItemType.WIDGET -> getDrawable(R.drawable.ic_widget)
            // A placeholder's app isn't there to draw from (#103).
            ItemType.APP -> when {
                item.placeholder -> itemIcons.placeholderIcon(item)
                app == null -> getDrawable(R.drawable.ic_hypernova)
                else -> appItemIcon(item, app, onLate, large)
            }
            ItemType.SHORTCUT -> when (val look = itemIcons.shortcutLook(item, onLate)) {
                null -> null
                else -> look.icon
                    ?: (if (item.placeholder) itemIcons.placeholderIcon(item) else null)
                    ?: app?.let { appItemIcon(item, it, onLate, large) } ?: getDrawable(R.drawable.ic_hypernova)
            }
        }
    }

    // Load all home pages at start (#115), once the first frame is drawn:
    // every page's app icons render on the view model's side, and the
    // shortcuts' own pictures (placed or in a folder), which this screen
    // keeps (ItemIcons), on the icon thread behind its own late icons, up to
    // half of what it keeps so the pages in view keep theirs. Off (the
    // default), nothing more than before is made ready.
    private fun preloadHomePages() {
        if (isDestroyed) return
        val state = viewModel.state.value
        if (!com.hypernova.launcher.ui.HomePreload.enabled(state.prefs)) return
        viewModel.preloadHomePages()
        itemIcons.prepareShortcutLooks(
            com.hypernova.launcher.ui.HomePreload.shortcuts(
                state.model, state.prefs.infiniteScroll, com.hypernova.launcher.ui.HomePreload.SHORTCUTS_MAX
            )
        )
    }

    private fun badgedItemIcon(
        item: LauncherItem,
        icon: android.graphics.drawable.Drawable?
    ): android.graphics.drawable.Drawable? =
        if (item.itemType == ItemType.FOLDER) {
            itemIcons.folderWithBadge(icon, item)
        } else {
            itemIcons.withBadge(icon, item)
        }

    // Each home and dock item's last icon (before its badge), by item id.
    private val lastItemIcons = HashMap<String, android.graphics.drawable.Drawable>()

    // The page in view, as the pager shows it (its add-page slot counts as
    // the last page, as the state's current page does).
    private fun pageInView(): Int =
        workspaceAdapter.realPage(binding.workspacePager.currentItem)
            .coerceIn(0, (workspaceAdapter.realPageCount - 1).coerceAtLeast(0))

    // The page overview's icons (#79). A folder's own picture or pack icon
    // is decoded and rendered on the icon thread, not on the main thread for
    // every page at once, and kept while the overview is open, so its
    // rebuilds after a page move, insert or removal don't render them all
    // again (#79 review). Until it is in, the folder keeps the picture it
    // last showed. A null entry: no custom icon came of it (its pack gone),
    // so the folder is drawn as the home screen draws it.
    private val thumbFolderIcons = HashMap<List<Any?>, android.graphics.drawable.Drawable?>()
    private var thumbFolderSession = 0

    private fun thumbnailIcon(item: LauncherItem, onLate: () -> Unit): android.graphics.drawable.Drawable? {
        val custom = item.itemType == ItemType.FOLDER && viewModel.folderFace(item) == null &&
            (!item.iconBase64.isNullOrEmpty() || (item.customIconPack != null && item.customIconName != null))
        if (!custom) return itemIcon(item, onLate)
        val key = listOf(item.iconBase64, item.customIconPack, item.customIconName, item.iconRaw)
        if (thumbFolderIcons.containsKey(key)) {
            return thumbFolderIcons[key]?.let { badgedItemIcon(item, it) } ?: itemIcon(item, onLate)
        }
        val session = thumbFolderSession
        com.hypernova.launcher.data.IconThread.compute({
            listOfNotNull(
                itemIcons.customFolderIcon(
                    item.iconBase64, item.customIconPack, item.customIconName, item.iconRaw, isFolder = true
                )
            )
        }) { rendered ->
            if (session != thumbFolderSession) return@compute
            thumbFolderIcons[key] = rendered.firstOrNull()
            onLate()
        }
        return lastItemIcons[item.id]?.let { badgedItemIcon(item, it) }
    }

    // An item view's icon drawn again where it is (a badge moved, a clock
    // icon's minute turned). One whose icon isn't rendered keeps its picture
    // until the render lands, then draws that in, as a new view's does.
    private fun redrawItemView(view: View, item: LauncherItem) {
        if (item.itemType == ItemType.WIDGET) return
        val icon = runCatching { ItemIconBinding.bind(view) }.getOrNull() ?: return
        if (icon.root.getTag(R.id.tag_item_id) != item.id) return
        icon.icon.setImageDrawable(itemIcon(item) { redrawItemIcon(icon, item) })
        com.hypernova.launcher.ui.NotificationLabels.apply(
            icon.label, item, viewModel.state.value.prefs, notificationUserHash(item)
        )
    }

    // The item's user as the notification listener keys it.
    private fun notificationUserHash(item: LauncherItem): Int =
        (viewModel.appCatalog().userForSerial(item.userSerial) ?: Process.myUserHandle()).hashCode()

    // The dock's views for these items redrawn in place; false when one of
    // them isn't found, for the caller to build the dock again.
    private fun redrawDockItems(items: List<LauncherItem>): Boolean {
        val wanted = items.associateBy { it.id }
        val found = HashSet<String>()
        fun walk(view: View) {
            wanted[view.getTag(R.id.tag_item_id)]?.let {
                redrawItemView(view, it)
                found += it.id
                return
            }
            if (view is ViewGroup) for (index in 0 until view.childCount) walk(view.getChildAt(index))
        }
        walk(binding.dockBar)
        return found.size == wanted.size
    }

    // A placed app's icon from the cache (its Large copy for a Large icon),
    // or null with the render queued.
    private fun appItemIcon(
        item: LauncherItem,
        app: LaunchableApp,
        onLate: () -> Unit,
        large: Boolean = item.isLargeIcon
    ): android.graphics.drawable.Drawable? {
        val catalog = viewModel.appCatalog()
        return catalog.cachedIcon(app, item.appEdit, large) ?: run {
            com.hypernova.launcher.data.IconThread.renderAll(
                listOf { catalog.iconFor(app, item.appEdit, large) }, onLate
            )
            null
        }
    }

    // A late icon is in: drawn on the view, if it still shows this item.
    private fun redrawItemIcon(binding: ItemIconBinding, item: LauncherItem) {
        if (binding.root.getTag(R.id.tag_item_id) != item.id) return
        binding.icon.setImageDrawable(itemIcon(item) {})
    }

    override fun viewForItem(item: LauncherItem): View {
        if (item.itemType == ItemType.WIDGET) {
            return widgets.buildWidgetView(item).also { itemMoves.attachWidget(it, item.id) }
        }

        val iconBinding = ItemIconBinding.inflate(LayoutInflater.from(this))
        // Icons not rendered yet draw in once they are, off the main thread.
        iconBinding.icon.setImageDrawable(itemIcon(item) { redrawItemIcon(iconBinding, item) })

        val prefs = viewModel.state.value.prefs
        com.hypernova.launcher.ui.IconPress.apply(iconBinding.root, iconBinding.icon, prefs)
        val override = viewModel.overrideFor(item)
        val inDock = item.container == ContainerType.DOCK
        val labelVisible = (if (inDock) prefs.dockLabels else prefs.showLabels) &&
            !(override?.hideLabel ?: false)
        if (inDock) {
            // The dock splits a fixed width dockCount ways, so scaleX/scaleY
            // here drew outside the slot and was clipped by it. Sizing the box
            // instead means the column measures what it draws, and the dock
            // grows to fit rather than shaving the icon's top and bottom off.
            val box = dockIconBoxPx(prefs)
            iconBinding.icon.updateLayoutParams { width = box; height = box }
            // Icons align across the row while labels grow downward, so a
            // wrapped label doesn't push its own icon out of line.
            iconBinding.root.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            iconBinding.root.setPadding(
                dp(DOCK_ITEM_PADDING_H_DP), dp(DOCK_ITEM_PADDING_V_DP),
                dp(DOCK_ITEM_PADDING_H_DP), dp(DOCK_ITEM_PADDING_V_DP)
            )
        } else {
            // Sized, not scaled, for the dock's reason: scaleX/scaleY drew a
            // big icon out past its box, where the item's padding cut it
            // square and the label, drawn after it, covered its bottom. The
            // item now measures what it draws, so the label sits below the
            // icon at any size. The label fills the item, which the page's
            // canvas widens to its cell (WorkspaceCanvas), so it runs the
            // cell's width, whatever the icon's size. A large icon's box is
            // twice the size, over its 2x2 cells.
            val box = desktopIconBoxPx(prefs) * iconSpan(item)
            iconBinding.icon.updateLayoutParams { width = box; height = box }
        }
        // A folder cover (#127) wears its cover app's name.
        val face = viewModel.folderFace(item)
        val displayLabel = face?.let { viewModel.overrideFor(it)?.customLabel ?: it.label }
            ?: override?.customLabel ?: item.label
        // A folder's Hide label leaves its line blank, the name kept for
        // screen readers below.
        com.hypernova.launcher.ui.NotificationLabels.bind(
            iconBinding.label, if (item.hideLabel) "" else displayLabel, item, prefs, notificationUserHash(item)
        )
        LabelStyler.apply(
            iconBinding.label, prefs, onWallpaper = true,
            context = if (inDock) com.hypernova.launcher.ui.LabelContext.DOCK
            else com.hypernova.launcher.ui.LabelContext.DESKTOP
        )
        iconBinding.label.visibility = if (labelVisible) View.VISIBLE else View.GONE
        if (!inDock) iconBinding.root.setTag(R.id.tag_icon_fit, desktopIconFit(iconBinding, prefs))
        // Announce what the icon actually is; the label may be hidden.
        iconBinding.root.contentDescription = when {
            item.itemType == ItemType.FOLDER -> folderDescription(displayLabel)
            item.placeholder -> getString(R.string.placeholder_desc, displayLabel)
            else -> displayLabel
        }
        iconBinding.icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // The workspace adapter tags its children the same way; the dock has
        // no adapter, and the settle reveal looks items up by this tag.
        iconBinding.root.setTag(R.id.tag_item_id, item.id)
        // A bound icon swipe is invisible otherwise; the mark rides as the
        // icon's foreground so it costs no layout and can't move the label.
        // A swipe-to-open folder has a swipe too.
        iconBinding.icon.foreground =
            if (prefs.iconSwipeIndicator && (item.swipeAction != null || item.swipeActionDown != null || item.swipeToOpen)) {
                com.hypernova.launcher.ui.SwipeIndicatorDrawable(
                    resources.displayMetrics.density,
                    LabelStyler.wallpaperText(this, prefs)
                )
            } else {
                null
            }

        val swipeToOpen = item.itemType == ItemType.FOLDER && item.swipeToOpen
        iconBinding.root.setOnClickListener {
            if (swipeToOpen) launchFolderFirstItem(item, it) else launchItem(item, it)
        }
        iconBinding.root.setOnLongClickListener { v ->
            if (liftPageFromItem(v, item)) return@setOnLongClickListener true
            drag.arm(v, DragPayload.ExistingItem(item.id)) { showWorkspaceItemMenu(v, item) }
            true
        }
        attachIconSwipe(iconBinding.root, item)
        itemMoves.attach(iconBinding.root, item.id)
        attachSwipeActions(iconBinding.root, item, com.hypernova.launcher.ui.IconSwipeActions.offered(item))
        if (swipeToOpen) {
            // A tap no longer opens it, so a screen reader gets the swipe as
            // an action of its own.
            ViewCompat.addAccessibilityAction(iconBinding.root, getString(R.string.open_folder)) { view, _ ->
                showFolderPopup(view, item)
                true
            }
        }

        return iconBinding.root
    }

    // How a desktop icon shrinks into a cell smaller than it needs, which the
    // page's canvas decides: icon, label and padding by the same scale, and
    // the label on one line, so icons in a dense grid stay clear of their
    // neighbours. Scale 1 puts it back as bound.
    private fun desktopIconFit(iconBinding: ItemIconBinding, prefs: LauncherPrefs): WorkspaceCanvas.IconFit {
        val textPx = iconBinding.label.textSize
        val linePx = iconBinding.label.lineHeight
        val lines = iconBinding.label.maxLines
        val pad = iconBinding.root.paddingTop
        // The label's room is what the icon leaves less the gap over it.
        val gap = resources.getDimensionPixelSize(R.dimen.icon_label_gap)
        return WorkspaceCanvas.IconFit(desktopIconBoxPx(prefs), pad) { size, room ->
            iconBinding.icon.updateLayoutParams { width = size; height = size }
            fitDesktopLabel(iconBinding.label, textPx, linePx, lines, (room - gap).coerceAtLeast(0))
        }
    }

    // The label under a fitted desktop icon. The icon has taken its size
    // from the Icon size bar alone (#383), so the label takes what it left
    // of the cell: its own size while a line fits, wrapping only where two
    // do, and squeezed down to LABEL_FIT_MIN of its size where one does not.
    private fun fitDesktopLabel(label: android.widget.TextView, textPx: Float, linePx: Int, lines: Int, roomPx: Int) {
        if (label.isGone || linePx <= 0) return
        val fit = (roomPx.toFloat() / linePx).coerceAtMost(1f)
        val size = if (fit >= 1f) textPx else textPx * fit.coerceAtLeast(LABEL_FIT_MIN)
        if (label.textSize != size) label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size)
        val wanted = if (roomPx >= linePx * 2) lines else 1
        if (label.maxLines != wanted) label.maxLines = wanted
    }

    // Wallpapers: the installed wallpaper apps, or an image from any folder.
    private fun showWallpaperSources() {
        val sources = arrayOf(getString(R.string.wallpaper_apps), getString(R.string.wallpaper_from_files))
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.home_action_wallpaper)
            .setItems(sources) { _, which ->
                if (which == 0) {
                    runLogged("open wallpaper picker") { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
                } else {
                    runLogged("open wallpaper file picker") { pickWallpaperFileLauncher.launch(arrayOf("image/*")) }
                        .onFailure { Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
                }
            }
            .showTracked()
    }

    // The picked image opens in Hypernova's own crop screen, which asks
    // whether it goes on the home screen, the lock screen or both. With the
    // wallpaper scrolling it is told where the home page sits across it, so
    // the home page shows what is framed.
    private fun openWallpaperCrop(uri: android.net.Uri) {
        val state = viewModel.state.value
        val mode = WallpaperScrollMode.fromPrefs(state.prefs)
        val pages = workspaceAdapter.realPageCount
        val homePage = state.model.defaultPage.coerceIn(0, (pages - 1).coerceAtLeast(0))
        val intent = Intent(this, WallpaperCropActivity::class.java)
            .setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (mode != WallpaperScrollMode.OFF) {
            intent.putExtra(WallpaperCropActivity.EXTRA_HOME_OFFSET, mode.offset(homePage.toFloat(), pages))
        }
        runLogged("open wallpaper crop") { startActivity(intent) }
            .onFailure { Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show() }
    }

    // Per-icon swipe: a short vertical flick on the icon runs its bound app
    // (up and down independently), while taps and long-presses keep working
    // through the normal listeners. `inFolder` is set for an app in an open
    // folder (#224) and runs just before the action (the folder's close on
    // launch). `openFolder` opens a swipe-to-open folder inside an open
    // folder, which replaces that folder's card instead of opening from the
    // tile.
    private fun attachIconSwipe(
        view: View,
        item: LauncherItem,
        inFolder: (() -> Unit)? = null,
        openFolder: ((LauncherItem) -> Unit)? = null
    ) {
        // A swipe-to-open folder's swipe up is its own: it opens the folder,
        // whatever swipe-up action it still holds.
        val opensOnSwipe = item.itemType == ItemType.FOLDER && item.swipeToOpen
        val claimsUp = opensOnSwipe || item.swipeAction != null
        val claimsDown = item.swipeActionDown != null
        if (!claimsUp && !claimsDown) return
        var startY = 0f
        var startX = 0f
        // The swipe ran: the rest of the stream is the icon's, so the lift
        // can't also tap it.
        var swiped = false
        val hold = inFolder?.let { FolderTileSwipeHold(view, claimsUp, claimsDown) }
        view.setOnTouchListener { v, event ->
            // In an open folder the grid is held off until the finger has
            // gone one way.
            hold?.onTouch(v, event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    startX = event.rawX
                    swiped = false
                    // An open folder's window never feeds the home detector
                    // or the drawer pull.
                    if (hold == null) claimHomeSwipe(claimsUp, claimsDown)
                }
                // Decided as the finger crosses the home swipe's distance,
                // not on the lift: waiting for the lift needed twice that
                // distance, and a short flick still inside the icon read
                // as a tap, a slow one as a long-press.
                // The lift too, for a flick whose last move fell just short.
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> if (!swiped) {
                    val up = iconSwipeAt(event.rawX - startX, startY - event.rawY, claimsUp, claimsDown)
                    if (up != null) {
                        swiped = true
                        if (up && opensOnSwipe && openFolder != null) {
                            cancelIconPress(v, event)
                            nudgeIcon(v, up = true, atRest = true, inFolder = true) { openFolder(item) }
                        } else {
                            runIconSwipe(v, event, item, up, inFolder, openFolder)
                        }
                    }
                }
            }
            swiped
        }
    }

    // Each swipe the icon binds as an accessibility action ("Swipe up
    // action: Camera"), so TalkBack and switch users can run it without a
    // flick. Any the view held from an earlier bind are cleared first.
    // openFolder: as attachIconSwipe's, for an Open first app with nothing
    // to launch.
    private fun attachSwipeActions(
        view: View,
        item: LauncherItem,
        swipes: List<com.hypernova.launcher.ui.IconSwipeActions.Offered>,
        inFolder: (() -> Unit)? = null,
        openFolder: ((LauncherItem) -> Unit)? = null
    ) {
        ViewCompat.removeAccessibilityAction(view, R.id.a11y_swipe_up)
        ViewCompat.removeAccessibilityAction(view, R.id.a11y_swipe_down)
        swipes.forEach { swipe ->
            val text = when {
                swipe.label == null ->
                    getString(if (swipe.down) R.string.a11y_swipe_down_action_plain else R.string.a11y_swipe_up_action_plain)
                swipe.down -> getString(R.string.a11y_swipe_down_action, swipe.label)
                else -> getString(R.string.a11y_swipe_up_action, swipe.label)
            }
            val id = if (swipe.down) R.id.a11y_swipe_down else R.id.a11y_swipe_up
            ViewCompat.replaceAccessibilityAction(
                view,
                androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat(id, null),
                text
            ) { _, _ ->
                // Read before the folder closes: its tile then reads as the
                // screen's corner.
                val where = view.screenRect()
                inFolder?.invoke()
                // A folder's Open first app launches from its icon, unless
                // that sat in a folder card that has just closed.
                val from = view.takeIf { inFolder == null }
                if (swipe.down) {
                    launchSwipeAction(item, item.swipeActionDown, item.swipeLabelDown, where, from, openFolder)
                } else {
                    launchSwipeAction(item, item.swipeAction, item.swipeLabel, where, from, openFolder)
                }
                true
            }
        }
    }

    // The lift's swipe on an icon: true up, false down, null for neither.
    // dy is the finger's rise.
    // The home swipes' own distance (HomeGestureDetector.minSwipeDistance).
    private fun iconSwipeAt(dx: Float, dy: Float, claimsUp: Boolean, claimsDown: Boolean): Boolean? {
        val min = gestureDetector.minSwipeDistance
        return when {
            claimsUp && dy >= min && dy > abs(dx) -> true
            claimsDown && -dy >= min && -dy > abs(dx) -> false
            else -> null
        }
    }

    private fun claimHomeSwipe(claimsUp: Boolean, claimsDown: Boolean) {
        // Both the icon's listener and the home detector decide on the same
        // lift, so the icon claims the directions it binds - otherwise one
        // swipe ran the icon's action AND the home binding. dispatchTouchEvent
        // feeds the detector before the press reaches the icon, so this lands
        // after the detector has cleared the flags for this gesture.
        gestureDetector.suppressSwipe(up = claimsUp, down = claimsDown)
        // The drawer pull arms on the same down, before the press reaches the
        // icon, and takes the stream once the finger rises past the slop:
        // every icon's swipe up went to the drawer while a swipe up opens it.
        // The icon takes it back.
        if (claimsUp) drawerPullArmed = false
    }

    private fun runIconSwipe(
        v: View,
        event: MotionEvent,
        item: LauncherItem,
        up: Boolean,
        inFolder: (() -> Unit)?,
        openFolder: ((LauncherItem) -> Unit)? = null
    ) {
        val opensOnSwipe = item.itemType == ItemType.FOLDER && item.swipeToOpen
        cancelIconPress(v, event)
        // A side dock's icon swiped along the column ran its own swipe: the
        // lift is not also a page turn.
        dockTouchDownX = Float.NaN
        // The icon's bounds for a pop-up widget (#129), read at rest, before
        // the nudge moves it and before an open folder's close on launch
        // detaches its tile.
        val where = v.screenRect()
        nudgeIcon(v, up, atRest = up && opensOnSwipe, inFolder = inFolder != null) {
            inFolder?.invoke()
            // A folder's Open first app launches from its icon, unless that
            // sat in a folder card that has just closed, or the icon has
            // gone from the screen while it nudged.
            val from = v.takeIf { inFolder == null && it.isAttachedToWindow }
            when {
                // The folder opens from its icon once that is back at rest.
                // A page rebuilt while it nudged (an app updated, a badge
                // changed) has taken the swiped icon off the window: the
                // folder opens from its new icon, and a popup anchored to
                // the old one had no window to show in and crashed the
                // launcher.
                up && opensOnSwipe ->
                    (v.takeIf { it.isAttachedToWindow } ?: shownItemView(binding.root, item.id))
                        ?.let { showFolderPopup(it, item) }
                up -> launchSwipeAction(item, item.swipeAction, item.swipeLabel, where, from, openFolder)
                else -> launchSwipeAction(item, item.swipeActionDown, item.swipeLabelDown, where, from, openFolder)
            }
        }
    }

    // The swiped icon moves the way the finger went and the action runs as
    // it gets there (IconSwipeNudge), at once with animations off. Ported
    // from upstream #455. The action runs at most once, and not at all once
    // the launcher has gone, or, for an app in an open folder, once that
    // folder has closed under it while it nudged.
    private fun nudgeIcon(
        v: View,
        up: Boolean,
        atRest: Boolean = false,
        inFolder: Boolean = false,
        action: () -> Unit
    ) {
        com.hypernova.launcher.ui.IconSwipeNudge.play(v, up, viewModel.state.value.prefs, atRest) {
            if (isFinishing || isDestroyed) return@play
            if (inFolder && !v.isAttachedToWindow) return@play
            action()
        }
    }

    // The rest of the stream never reaches the icon's own handler, so its
    // press state and pending long-press are cancelled by hand; a folder
    // opening in place would keep the ripple.
    private fun cancelIconPress(v: View, event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        v.onTouchEvent(cancel)
        cancel.recycle()
        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    // A swipe-to-open folder's tap: its cover (#127), the app picked in its
    // Edit or else the first one its window shows, launched from the
    // folder's icon. A folder with nothing to launch opens instead.
    private fun launchFolderFirstItem(folder: LauncherItem, anchor: View) {
        val first = viewModel.folderCoverMember(folder)
        if (first == null) {
            showFolderPopup(anchor, folder)
            return
        }
        launchItem(first, anchor)
    }

    // A folder's Open first app swipe: the app or shortcut at [index] among
    // its apps (FolderCover.itemAt), launched from the folder's icon. A
    // place it no longer has opens the folder, as a swipe-to-open folder's
    // tap does with nothing to launch. openFolder: a folder inside an open
    // folder's card opens in that card's place (its openInPlace), as its
    // swipe up and its tap open it, not over the card or at the screen's
    // corner.
    private fun launchFolderItem(
        folder: LauncherItem,
        index: Int,
        from: View?,
        openFolder: ((LauncherItem) -> Unit)? = null
    ) {
        val member = com.hypernova.launcher.data.FolderCover.itemAt(viewModel.folderMembers(folder.id), index)
        if (member == null) {
            if (openFolder != null) openFolder(folder) else showFolderPopup(from ?: binding.root, folder)
            return
        }
        launchItem(member, from)
    }

    // anchor: the swiped icon's bounds on screen, which a pop-up widget
    // (#129) opens over. from: the swiped icon, while it is still on show,
    // which a folder's Open first app launches from. openFolder: how a
    // folder inside an open folder opens (launchFolderItem).
    private fun launchSwipeAction(
        item: LauncherItem,
        action: String?,
        label: String?,
        anchor: Rect? = null,
        from: View? = null,
        openFolder: ((LauncherItem) -> Unit)? = null
    ) {
        action ?: return
        // A launcher-action uri runs through the shared action dispatcher,
        // but for Show widget, which is the swiped app's own, and Open first
        // app, which is the swiped folder's.
        com.hypernova.launcher.gesture.ActionShortcut.decode(action)?.let {
            when (it.action) {
                GestureAction.SHOW_WIDGET ->
                    if (anchor != null && item.itemType == ItemType.APP) widgets.showWidgetPopup(item, anchor)
                GestureAction.LAUNCH_FOLDER_ITEM ->
                    if (item.itemType == ItemType.FOLDER) {
                        launchFolderItem(item, it.payload?.toIntOrNull()?.coerceAtLeast(0) ?: 0, from, openFolder)
                    }
                else -> actions.run(it)
            }
            return
        }
        // An intent an app's shortcut screen made (a direct dial, a route).
        if (com.hypernova.launcher.ui.CreatedShortcuts.isIntentUri(action)) {
            launchIntentUri(action, null)
            return
        }
        // Shortcut targets are stored "pkg|shortcutId"; anything else is a
        // flattened component, as written before shortcuts were supported.
        // Either carries its app's profile ("@serial"); older ones don't,
        // and open in the swiped icon's.
        val (target, storedSerial) = com.hypernova.launcher.data.LaunchTarget.parse(action)
        val serial = storedSerial ?: item.userSerial
        if (target.contains('|')) {
            launchShortcut(target.substringBefore('|'), target.substringAfter('|'), serial)
            return
        }
        val component = ComponentName.unflattenFromString(target) ?: return
        val app = LaunchableApp(component.packageName, component.className, label.orEmpty(), serial)
        launchApp(app)
    }

    override fun onCanvasTap(page: Int, cellX: Int, cellY: Int, workspaceX: Float, workspaceY: Float) {
        // A tap on empty space with a resize frame up only takes the frame
        // down. Here rather than in a click listener swapped onto the canvas
        // while the frame is up: that left the page with no listener once the
        // frame was gone, and a tap no longer closed edit mode.
        if (widgets.dismissResizeFrame()) return
        if (editMode.isOpen) editMode.exit()
    }

    // Empty-home actions: Widgets, Wallpapers, Settings. Page
    // management (add/remove/reorder/default) is the pinch/overview
    // (DESKTOP_PREVIEWS); backup lives in Settings.
    // Empty-space long-press: edit mode (zoomed page, home marker,
    // Wallpapers/Settings chips, peeking add sheet).
    override fun onCanvasLongPress() {
        if (editMode.isOpen) {
            startPageDrag()
            return
        }
        editMode.enter()
    }

    // A long-press on a page in edit mode: the rest of the stream moves the
    // page, so the pager and the canvas let it go.
    // A long-click with no finger down (an accessibility service's) used to
    // lift a page that nothing could then move or put down (B51).
    private var fingerDown = false

    private fun startPageDrag() {
        if (!fingerDown) return
        if (com.hypernova.launcher.ui.DesktopLock.refused(this, viewModel) || !pageDrag.start()) return
        val now = android.os.SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    // In edit mode a long-press on an icon, folder or widget lifts its page
    // like one on empty space: a page full of icons (an imported layout, say)
    // has no empty spot to hold. True when edit mode took the press.
    private fun liftPageFromItem(view: View, item: LauncherItem): Boolean {
        val taken = ::editMode.isInitialized && editMode.isOpen && !desktopLocked &&
            item.container == ContainerType.WORKSPACE
        // An item on a neighbouring page peeking at the edge doesn't lift the
        // page in view.
        if (taken && item.page == workspaceAdapter.realPage(binding.workspacePager.currentItem)) {
            // The page's picture is drawn as it lifts: without the press
            // highlight still on the held item.
            view.isPressed = false
            view.jumpDrawablesToCurrentState()
            startPageDrag()
        }
        return taken
    }

    // The live view rendering this page, when the pager still has one: with
    // infinite scroll, the copy nearest the one in view.
    private fun attachedPageView(page: Int): View? {
        val recycler = binding.workspacePager.getChildAt(0)
            as? androidx.recyclerview.widget.RecyclerView ?: return null
        return (0 until recycler.childCount)
            .map(recycler::getChildAt)
            .filter { child ->
                val position = recycler.getChildAdapterPosition(child)
                position != androidx.recyclerview.widget.RecyclerView.NO_POSITION &&
                    workspaceAdapter.realPage(position) == page && !workspaceAdapter.isAddPage(position)
            }
            .minByOrNull { kotlin.math.abs(it.left) }
    }

    // The add-page slot's "+" (and a pick from the sheet made on the slot):
    // one page is asked for; the model emission carrying it closes edit mode
    // on the new page and then runs the pick (observeState).
    private fun requestEditAddPage(then: (() -> Unit)?) {
        val page = workspaceAdapter.realPageCount
        if (pendingEditAddPage != null || page >= LauncherRepository.MAX_PAGES ||
            com.hypernova.launcher.ui.DesktopLock.refused(this, viewModel)
        ) {
            return
        }
        pendingEditAddPage = PendingEditAddPage(page, then)
        viewModel.addPage()
    }

    override fun onAddPageTap() = requestEditAddPage(then = null)

    // Beside the "+", the slot taps like any page's empty space.
    override fun onAddPageBackgroundTap() {
        if (editMode.isOpen) editMode.exit()
    }

    // Edit mode's page reorder, by a drag or by Move page left / right:
    // writes the new order, then puts the pager on the moved page.
    private fun movePageInEdit(from: Int, to: Int, done: () -> Unit) {
        val before = viewModel.state.value.model
        viewModel.movePage(from, to)
        lifecycleScope.launch {
            withTimeoutOrNull(FOLDER_SAVE_WAIT_MS) { viewModel.state.first { it.model !== before } }
            binding.workspacePager.setCurrentItem(workspaceAdapter.centerPosition(to), false)
            editMode.onPageChanged()
            // The moved pages rebind on the next layout pass.
            binding.root.postDelayed(done, PAGE_REBIND_WAIT_MS)
        }
    }

    private fun setupEditMode() {
        pageDrag = com.hypernova.launcher.ui.PageDragController(
            binding.root, binding.workspacePager,
            object : com.hypernova.launcher.ui.PageDragController.Host {
                override fun pageCount(): Int = workspaceAdapter.realPageCount
                override fun currentPage(): Int = workspaceAdapter.realPage(binding.workspacePager.currentItem)
                override fun pageView(page: Int): View? = attachedPageView(page)
                override fun animationMs(baseMs: Long): Long =
                    Animations.duration(viewModel.state.value.prefs, baseMs)
                override fun commit(from: Int, to: Int, done: () -> Unit) = movePageInEdit(from, to, done)
            }
        )
        editMode = com.hypernova.launcher.ui.HomeEditController(
            this, binding, viewModel,
            object : com.hypernova.launcher.ui.HomeEditController.Host {
                // Read off the pager: the model's page trails a swipe by an
                // emission, and the add-page slot is never in it.
                override fun currentPage(): Int =
                    workspaceAdapter.realPage(binding.workspacePager.currentItem)
                override fun defaultPage(): Int = viewModel.state.value.model.defaultPage
                override fun setDefaultPage(page: Int) = viewModel.setDefaultPage(page)
                override fun openWallpapers() = showWallpaperSources()
                override fun openSettings() {
                    startActivity(Intent(this@LauncherActivity, SettingsActivity::class.java))
                }
                override fun pickWidget(info: AppWidgetProviderInfo) = widgets.onWidgetPicked(info)
                override fun dragWidget(info: AppWidgetProviderInfo, preview: View): Boolean =
                    drag.armWidget(info, preview)
                override fun dragShortcut(target: com.hypernova.launcher.ui.ShortcutTarget, icon: View): Boolean =
                    drag.armShortcut(target, icon)
                override fun pickShortcut(target: com.hypernova.launcher.ui.ShortcutTarget) =
                    pickShortcutTarget(target)
                override fun cellSizePx(): Pair<Int, Int> = currentCellSizePx()
                override fun grid(): Pair<Int, Int> =
                    viewModel.state.value.prefs.let { it.gridCols to it.gridRows }
                override fun cancelPageDrag() = pageDrag.cancel()
                override fun setAddPageSlot(show: Boolean) =
                    workspaceAdapter.setAddPageSlot(show, binding.workspacePager)
                override fun onAddPage(): Boolean =
                    workspaceAdapter.isAddPage(binding.workspacePager.currentItem)
                override fun addPageFromSlot(then: (() -> Unit)?) = requestEditAddPage(then)
                override fun canRemoveCurrentPage(): Boolean = workspaceAdapter.realPageCount > 1
                override fun pageCount(): Int = workspaceAdapter.realPageCount
                override fun moveCurrentPage(to: Int, done: () -> Unit) = movePageInEdit(currentPage(), to, done)
                // The page before it takes its place in view, the first page
                // the page after. A page with something on it goes with an
                // Undo bar (#215).
                override fun removeCurrentPage() {
                    val page = currentPage()
                    val count = workspaceAdapter.realPageCount
                    val follow = { followRemovedPages(count - 1, (page - 1).coerceAtLeast(0)) }
                    if (viewModel.workspaceItems(page).isEmpty()) {
                        viewModel.removePage(page, follow)
                    } else {
                        removePageWithUndo(page) { follow() }
                    }
                }
            }
        )
    }

    override fun pickShortcutTarget(target: com.hypernova.launcher.ui.ShortcutTarget) = shortcutPlacer.pick(target)

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        widgets.onActivityResult(requestCode, resultCode, data)
    }

    // ---- WidgetController.Host

    override val activeResizeFrame: WidgetResizeFrame?
        get() = widgets.activeResizeFrame

    override val feedOpen: Boolean
        get() = ::feed.isInitialized && feed.isOpen

    override fun cancelGesture(cancel: MotionEvent) {
        gestureDetector.onTouchEvent(cancel)
    }

    override fun onWidgetLongPress(view: View, item: LauncherItem) {
        if (liftPageFromItem(view, item)) return
        drag.arm(view, DragPayload.ExistingItem(item.id)) { showWorkspaceItemMenu(view, item) }
    }

    override fun onSearchBarWidgetLongPress(anchor: View) = showSearchBarMenu(anchor)

    // A page's canvas has a new size, so the cell a desktop icon is fitted
    // into has one too. A dock that matches the desktop size draws that
    // fitted icon (#383), so it is built again at the new size; its
    // signature drops the rebuild when the box is unchanged, which also
    // settles the round trip through the dock's own height.
    private fun onCanvasRoomChanged() {
        if (isFinishing || isDestroyed) return
        val state = viewModel.state.value
        // A shorter dock leaves the page taller, which can make the fitted
        // icon a pixel larger again: rounding could otherwise leave the two
        // swapping that pixel back and forth for as long as the home screen
        // is up. A pixel of growth is dropped, so the swap settles on the
        // smaller icon and the dock is never the row that looks a size up.
        val grew = dockIconBoxPx(state.prefs) - drawnDockIconBox
        if (state.prefs.dockMatchDesktop && (grew < 0 || grew > 1)) renderDock(state)
        if (::drawer.isInitialized) drawer.onDesktopRoomChanged()
    }

    override fun onPageBound(canvas: ViewGroup) {
        // In edit mode icons, folders and widgets neither launch, open nor
        // scroll: a tap anywhere on a page closes edit mode, a long-press
        // lifts the page (#348).
        (canvas as? com.hypernova.launcher.ui.WorkspaceCanvas)?.let { page ->
            page.itemsInert = { ::editMode.isInitialized && editMode.isOpen }
            page.onPageTap = { event -> sendWallpaperTap(page, event) }
            page.onRoomChanged = { onCanvasRoomChanged() }
        }
        widgets.onPageBound(canvas)
    }

    // Hands a tap on the home screen to the wallpaper (#379). A live
    // wallpaper that takes touches - a KLWP preset, say - hears nothing
    // unless the launcher sends the standard tap command, and its own
    // workaround for a launcher that doesn't (reading the touch screen
    // itself) then also fires under whatever app is on top. The position is
    // the tap's on screen, where the wallpaper draws; the command is the
    // lifted pointer's, as Launcher3 and the reference launcher send it:
    // COMMAND_TAP for the last finger up, COMMAND_SECONDARY_TAP for one of
    // several.
    private fun sendWallpaperTap(page: View, event: MotionEvent) {
        if (!wallpaperTakesTaps()) return
        val token = binding.root.windowToken ?: return
        val onScreen = IntArray(2)
        page.getLocationOnScreen(onScreen)
        val pointer = event.actionIndex
        val command = if (event.actionMasked == MotionEvent.ACTION_UP) {
            android.app.WallpaperManager.COMMAND_TAP
        } else {
            android.app.WallpaperManager.COMMAND_SECONDARY_TAP
        }
        com.hypernova.launcher.ui.WallpaperOffsets.command(
            context = this,
            token = token,
            name = command,
            x = onScreen[0] + event.getX(pointer).toInt(),
            y = onScreen[1] + event.getY(pointer).toInt()
        )
    }

    // Only a tap the home screen itself is showing for. Edit mode's own tap
    // closes edit mode, and a tap with a widget's resize frame up takes the
    // frame down (onCanvasTap): the launcher acted on those, so they are not
    // the wallpaper's. The drawer, search, the feed and the previews sit over
    // the page and take its touches themselves, and a swipe that opens one
    // cancels the page's stream mid-gesture - but one that is already coming
    // in as the finger lifts must not slip a tap through underneath it, as
    // the wallpaper's own "direct touch" mode does.
    private fun wallpaperTakesTaps(): Boolean =
        !(::editMode.isInitialized && editMode.isOpen) &&
            widgets.activeResizeFrame == null &&
            !desktopPreviews.isShowing &&
            !(::drawer.isInitialized && drawer.isVisible) &&
            !(::search.isInitialized && search.isOpen) &&
            !feedOpen

    override fun reportWidgetSize(item: LauncherItem, view: View) = widgets.reportWidgetSize(item, view)

    override fun currentCellSizePx(): Pair<Int, Int> {
        val prefs = viewModel.state.value.prefs
        // Mirrors WorkspacePagerAdapter: pages carry the desktopPadding prefs.
        val width = (binding.workspacePager.width.takeIf { it > 0 }
            ?: resources.displayMetrics.widthPixels) - dp(prefs.desktopPaddingH) * 2
        val height = (binding.workspacePager.height.takeIf { it > 0 }
            ?: resources.displayMetrics.heightPixels) - dp(prefs.desktopPaddingV) * 2
        return max(1, width / max(1, prefs.gridCols)) to max(1, height / max(1, prefs.gridRows))
    }

    companion object {
        // Below this a drawer's text reads as dark, so the bars get dark icons.
        private const val DARK_TEXT_LUMINANCE = 0.5

        private const val LISTENER_REBIND_CHECK_MS = 5000L

        // This process's mark on a saved place (#106): a saved state handed
        // back after the process was killed is a cold start, not a recreate.
        private val KEEP_PLACE_TOKEN = kotlin.random.Random.nextLong()

        // Saves of a launcher's state counted (KeepPlace.KEY_SAVE), and the
        // places that changed after their save, by that count, for the
        // recreate to read instead (rewriteSavedPlace). Main thread only.
        private var keepPlaceSaves = 0
        private val rewrittenPlaces = mutableMapOf<Int, KeepPlace>()

        // Every live launcher activity, for closeOtherLaunchers. Main thread
        // only.
        private val liveLaunchers = mutableListOf<java.lang.ref.WeakReference<LauncherActivity>>()

        // Settings' Add card → Widget: pick and bind one onto a new feed card.
        const val EXTRA_ADD_FEED_WIDGET = "extra_add_feed_widget"

        // Set by Settings, in this process, just before it sends
        // EXTRA_ADD_FEED_WIDGET: what tells its hand-off from another app's.
        @Volatile
        var addFeedWidgetRequested = false

        // Settings' search bar Placement → Widget: pick the search widget
        // that takes the bar's place. Guarded like EXTRA_ADD_FEED_WIDGET.
        const val EXTRA_PICK_SEARCH_BAR_WIDGET = "extra_pick_search_bar_widget"

        @Volatile
        var searchBarWidgetRequested = false

        // Same vertical bias the gesture detector uses for swipe-up/down.
        private const val DRAWER_PULL_BIAS = 1.2f
        // How long the Circle takes to fill the screen before the app opens.
        private const val CIRCLE_FILL_MS = 280L
        // How long a folder member action waits for its change to be saved.
        private const val FOLDER_SAVE_WAIT_MS = 1_000L
        private const val PAGE_REBIND_WAIT_MS = 100L
        // How long the window must have held focus for a home press to count
        // as made on the home screen.
        private const val HOME_FOCUS_SETTLE_MS = 100L

        // Undo snackbar lifetime after a removal.
        private const val UNDO_DURATION_MS = 4000
        // Above the drawer (12dp), the edit sheet (14dp) and the search
        // window (16dp); below the drop targets (20dp).
        private const val OVER_OVERLAYS_ELEVATION_DP = 18f
        // Above the Desktop previews scrim (24dp).
        private const val OVER_PREVIEWS_ELEVATION_DP = 26f
        // How close to rest a settling page lets a press through as a press.
        private const val SETTLE_TAP_THROUGH_DP = 48

        // The icon box and item padding item_icon declares, and the padding a
        // dock icon column keeps around it instead. Kept here because the
        // dock derives its own height from them rather than from a fixed bar
        // height, and a drop's settle works out where a desktop item's icon
        // will sit from them.
        private const val ICON_BASE_DP = IconFitRoom.BASE_DP
        // item_icon's padding, all round. The dock keeps the same padding
        // around its icons, so one icon size leaves the same gap between
        // neighbours on the home screen and in the dock (#383).
        private const val ICON_ITEM_PADDING_DP = IconFitRoom.PADDING_DP
        private const val DOCK_ITEM_PADDING_H_DP = IconFitRoom.PADDING_DP
        private const val DOCK_ITEM_PADDING_V_DP = IconFitRoom.PADDING_DP
        // The smallest a desktop label is squeezed to when the icon leaves
        // it less than a line of the cell.
        private const val LABEL_FIT_MIN = 0.6f
        private const val DOCK_SLOT_PADDING_V_DP = 2
        // A dock page turn; Launcher3 settles a flicked page in about this.
        private const val DOCK_SLIDE_MS = 300L
        // The dock background's room above and below the icons.
        private const val DOCK_BG_PADDING_V_DP = 8

        // The dim behind a dialog that previews on the home screen.
        private const val PREVIEW_DIALOG_DIM = 0.15f

        // Frames dockChromeWatch may drop in a row while the dock's height
        // settles.
        private const val MAX_DOCK_CHROME_HOLDS = 2

        // Landscape cap on the dock and desktop search bar, as a multiple of
        // the display's short edge: wide enough to use the extra room, narrow
        // enough that five dock icons still read as a row.
        private const val LANDSCAPE_CHROME_WIDTH = 1.35f
        private const val SIDE_BY_SIDE_GAP_DP = 16
        // A side dock's gap from its edge and from the bars.
        private const val SIDE_DOCK_MARGIN_DP = 4
        // The longest a search pill standing beside a side dock gets.
        private const val SIDE_PILL_MAX_LENGTH_DP = 360
        // What a dock label's line takes of a side dock's slot length; the
        // gap over it is added on top.
        private const val DOCK_LABEL_ROOM_DP = 16
        // Start, middle and end.
        private const val SIDE_BY_SIDE_GAPS = 3
        // The shortest bar the shared row keeps; a dock that leaves less stacks.
        private const val SHARED_BAR_MIN_DP = 200
        // Dock slots in landscape: a roomy one, and the tightest kept.
        private const val DOCK_SLOT_ROOMY_DP = 72
        private const val DOCK_SLOT_ROOMY_EXTRA_DP = 24
        private const val DOCK_SLOT_TIGHT_DP = 56
        private const val DOCK_SLOT_TIGHT_EXTRA_DP = 8

        private const val WALLPAPER_ZOOM_MS = 250L
    }
}
