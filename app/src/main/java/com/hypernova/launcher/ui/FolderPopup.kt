package com.hypernova.launcher.ui

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.PopupWindow
import androidx.core.animation.doOnEnd
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.recyclerview.widget.GridLayoutManager
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.databinding.PopupFolderBinding
import kotlin.math.ceil
import kotlin.math.min

// Opens a folder in place over the workspace instead of in a modal dialog.
// WINDOW mode is the classic anchored card; IMMERSIVE fills the screen over a
// dimmed scrim. Content lives in a RecyclerView grid that scrolls vertically
// or pages horizontally per FolderScroll. Reveal: the card expands
// out of the folder icon that was tapped and collapses back into it.
class FolderPopup(private val context: Context) {

    fun show(
        anchor: View,
        title: String,
        members: List<LauncherItem>,
        adapter: FolderMemberAdapter,
        columnsOverride: Int = 0,
        mode: FolderMode = FolderMode.WINDOW,
        // folderAlignBottom pref, IMMERSIVE only: the card rests at the bottom
        // of the screen, in reach of a thumb, instead of its middle.
        alignBottom: Boolean = false,
        // folderRows pref: the most rows shown before the folder scrolls or
        // pages; 0 leaves it to the room there is.
        rowsOverride: Int = 0,
        scroll: FolderScroll = FolderScroll.VERTICAL,
        // Resolved FOLDER surface; null keeps the drawable's default color.
        surfaceColor: Int? = null,
        // The resolved FOLDER text, for the name, its hint, the count and the
        // menu button; null keeps the theme's text color.
        textColor: Int? = null,
        // Style-engine radii/cuts for the card, in dp; null keeps bg_folder's
        // built-in 24dp round corners.
        cornerRadiiDp: FloatArray? = null,
        // folderShowName pref: hides the title row, its menu button too. The
        // folder's long-press menu still has what that menu held.
        showTitle: Boolean = true,
        // folderShowCount pref: the number of apps beside the name.
        showCount: Boolean = false,
        // folderShadow pref: the card's own elevation, not the window's - the
        // popup background is transparent, so the layout's 8dp is the shadow
        // anyone actually sees. Matches the menus; the window fills the screen,
        // so the only thing that could cut this shadow off is the card sitting
        // too close to the window's edge, which the margin below covers.
        shadow: Boolean = true,
        // Animations.enabled: false skips the open/close transition.
        animate: Boolean = true,
        // Duration multiplier from the animation-speed pref.
        speed: Float = 1f,
        // Folder open animation (#39): how the card arrives and leaves while
        // animations are on; DEFAULT grows it out of its icon.
        openAnimation: FolderOpenAnimation = FolderOpenAnimation.DEFAULT,
        // False: the title is a name to read, not a field to rename in (the
        // private space card's).
        titleEditable: Boolean = true,
        // A text button on the title row, before the menu (the private space
        // card's Lock).
        actionLabel: CharSequence? = null,
        onAction: ((View) -> Unit)? = null,
        onRename: (String) -> Unit,
        // The title row's overflow button, handed over to anchor a menu on.
        onMenu: ((View) -> Unit)? = null,
        onDismiss: (() -> Unit)? = null,
        // The screen y the card stays above: the dock's top, so a folder
        // opened from the dock or the home grid never covers the dock's
        // icons. Null leaves the whole screen to it.
        keepAboveScreenY: Int? = null,
        // The screen x span of a side dock's column (and a search pill
        // standing beside it) that the card keeps beside, never over: a
        // folder opened from the column or the page opens next to it. Null
        // where there is no side dock.
        keepBesideScreenX: IntRange? = null,
        // The width of that column (and pill) the landscape columns leave
        // out. A home folder's comes from the settings, as its icon's
        // preview has it (ItemIcons), so the two pick by the same columns;
        // by default, the span's own width.
        dockColumnWidth: Int = keepBesideScreenX?.let { it.last + 1 - it.first } ?: 0
    ): PopupWindow {
        // A drawer folder can be opened with the drawer's search keyboard up;
        // the card takes focus and would drop it a step late otherwise.
        anchor.hideKeyboardForWindow()

        val binding = PopupFolderBinding.inflate(LayoutInflater.from(context))
        binding.folderTitle.setText(title)

        if (cornerRadiiDp != null) {
            // Style-engine corners replace the stock drawable outright.
            val density = context.resources.displayMetrics.density
            binding.folderCard.background = com.hypernova.launcher.ui.theme.SurfaceShapes.background(
                surfaceColor ?: context.getColor(com.hypernova.launcher.R.color.drawerBackground),
                FloatArray(4) { cornerRadiiDp[it] * density },
                context.dp(24).toFloat()
            )
        } else {
            surfaceColor?.let { color ->
                // The card shares bg_drawer's constant state with the drawer
                // sheet; mutate before recoloring so the sheet keeps its color.
                (binding.folderCard.background?.mutate() as? GradientDrawable)?.setColor(color)
            }
        }
        // The title row reads on the card's own color: a fixed hint was white
        // on the light theme's white card. The hint only shows while the name
        // is being edited, as a cleared name shows nothing. It is clear the
        // rest of the time, not gone, so the row keeps its height and a
        // screen reader still has words for the field.
        val text = textColor ?: context.getColor(com.hypernova.launcher.R.color.textPrimary)
        binding.folderTitle.setTextColor(text)
        binding.folderTitle.setHintTextColor(
            android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                intArrayOf(
                    androidx.core.graphics.ColorUtils.setAlphaComponent(text, HINT_ALPHA),
                    android.graphics.Color.TRANSPARENT
                )
            )
        )
        binding.folderCount.setTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(text, COUNT_ALPHA))
        binding.folderEditButton.imageTintList = android.content.res.ColorStateList.valueOf(text)
        binding.folderAction.setTextColor(text)
        binding.folderTitle.visibility = if (showTitle) View.VISIBLE else View.GONE
        if (!titleEditable) {
            binding.folderTitle.apply {
                isFocusable = false
                isFocusableInTouchMode = false
                isLongClickable = false
                isCursorVisible = false
                keyListener = null
            }
        }

        val immersive = mode == FolderMode.IMMERSIVE
        // How the card comes and goes: NONE, at once, while animations are
        // off too.
        val motion = if (animate) openAnimation else FolderOpenAnimation.NONE
        val metrics = context.resources.displayMetrics
        // Beside a side dock the card has the width the column leaves.
        val besideDock = dockReserve(context, dockColumnWidth)
        val columns = columnsFor(context, members.size, columnsOverride, immersive, adapter.iconScale, besideDock)

        // Cells are wide enough for a typical label at 12sp, and the grid
        // width is fixed so GridLayoutManager centres each tile in its span
        // instead of packing wrap_content tiles against the left edge.
        // Beside a side dock it is held to the room actually left there: the
        // screen's width counts the bars, and the column stands inside them
        // and its own margin, so the reserve alone left a wide card running
        // over a right-hand column.
        val screenLeft = IntArray(2).also(anchor.rootView::getLocationOnScreen)[0]
        val roomBesideDock = keepBesideScreenX?.let { span ->
            val bars = ViewCompat.getRootWindowInsets(anchor)?.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val edgeMargin = if (immersive) 0 else context.dp(CARD_MARGIN_DP)
            roomBeside(
                span.first, span.last + 1,
                screenLeft + (bars?.left ?: 0) + edgeMargin,
                screenLeft + anchor.rootView.width - (bars?.right ?: 0) - edgeMargin,
                context.dp(DOCK_GAP_DP)
            ) - binding.folderCard.paddingLeft - binding.folderCard.paddingRight
        }
        val gridWidth = gridWidthPx(context, columns, adapter.iconScale, besideDock)
            .let { width -> if (roomBesideDock == null) width else min(width, roomBesideDock) }
            .coerceAtLeast(columns)
        val rowsNeeded = ceil(members.size / columns.toFloat()).toInt().coerceAtLeast(1)
        // Window folders cap at ~60% of the screen so long folders scroll;
        // immersive gets most of the height. Over the dock, no more than
        // the room above it (less the title row and the card's padding,
        // estimated: the card isn't measured yet).
        val screenTop = IntArray(2).also(anchor.rootView::getLocationOnScreen)[1]
        val roomAboveDock = keepAboveScreenY?.let { y ->
            y - screenTop - context.dp(STATUS_ROOM_DP) - context.dp(DOCK_GAP_DP) - 2 * context.dp(CARD_MARGIN_DP) -
                context.dp(if (showTitle) CARD_CHROME_DP else CARD_PADDING_DP)
        }
        val maxGridHeight = minOf(
            (metrics.heightPixels * if (immersive) 0.72f else 0.6f).toInt(),
            roomAboveDock ?: Int.MAX_VALUE
        ).coerceAtLeast(context.dp(MIN_GRID_DP))
        // A full-screen card centres between the bars and, over the dock,
        // above it.
        val dockClearance = keepAboveScreenY?.let { y ->
            screenTop + anchor.rootView.height - y + context.dp(DOCK_GAP_DP)
        } ?: 0
        // And beside a side dock, in what the column leaves of the width.
        val sideClearance = keepBesideScreenX?.let { span ->
            sidePadding(
                span.first - screenLeft, span.last + 1 - screenLeft, anchor.rootView.width, context.dp(DOCK_GAP_DP)
            )
        } ?: (0 to 0)
        adapter.cellWidthPx = gridWidth / columns

        when (scroll) {
            FolderScroll.VERTICAL -> {
                binding.folderGrid.layoutManager = GridLayoutManager(context, columns)
                // Content-sized up to the cap, scrolling beyond it; the rows
                // limit, when set, is a cap of its own.
                binding.folderGrid.maxHeight = if (rowsOverride > 0) {
                    minOf(maxGridHeight, rowsOverride * measureCellHeight(adapter, members, gridWidth / columns))
                } else {
                    maxGridHeight
                }
                binding.folderGrid.layoutParams = binding.folderGrid.layoutParams.apply {
                    width = gridWidth
                }
            }
            FolderScroll.HORIZONTAL -> {
                val cellHeight = measureCellHeight(adapter, members, gridWidth / columns)
                fun rowsIn(room: Int) = visibleRowsFor(rowsNeeded, (room / cellHeight).coerceAtLeast(1), rowsOverride)
                // More than one page brings the page dots under the grid,
                // which take their strip out of the room for rows.
                val visibleRows = rowsIn(maxGridHeight).let { rows ->
                    if (rows < rowsNeeded) rowsIn(maxGridHeight - context.dp(PageIndicatorView.HEIGHT_DP.toInt())) else rows
                }
                // Pages filled row by row, the order the preview reads.
                binding.folderGrid.layoutManager = PagedGridLayoutManager(columns, visibleRows)
                // Fixed viewport so paging has a page to snap to.
                binding.folderGrid.layoutParams = binding.folderGrid.layoutParams.apply {
                    width = gridWidth
                    height = visibleRows * cellHeight
                }
                attachColumnPaging(binding.folderGrid, gridWidth, smooth = animate)
                attachPageDots(
                    binding.folderGrid, adapter, binding.folderPageIndicator, text, if (animate) speed else 0f,
                    PageIndicatorMath.folderPagesFor(rowsNeeded, visibleRows)
                )
            }
        }

        if (!shadow) binding.folderCard.elevation = 0f

        binding.folderGrid.adapter = adapter
        adapter.submit(members)
        if (showTitle && showCount) {
            // Kept to the folder's contents as apps leave or are added.
            fun showCount() {
                binding.folderCount.text = java.text.NumberFormat.getIntegerInstance().format(adapter.itemCount)
            }
            binding.folderCount.visibility = View.VISIBLE
            showCount()
            adapter.registerAdapterDataObserver(
                object : androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
                    override fun onChanged() = showCount()
                }
            )
        }

        if (actionLabel != null && onAction != null && showTitle) {
            binding.folderAction.text = actionLabel
            binding.folderAction.visibility = View.VISIBLE
            binding.folderAction.setOnClickListener { onAction(it) }
        }

        if (onMenu != null && showTitle) {
            binding.folderEditButton.visibility = View.VISIBLE
            binding.folderEditButton.setOnClickListener { onMenu(it) }
        }

        val popup = PopupWindow(
            binding.root,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(0))
            elevation = 16f
            isOutsideTouchable = true
            // The expand-from-icon enter animation is driven in-view below.
            // The window style keeps a generic shrink+fade for the dismiss
            // paths that bypass the animated close (back key, launching an
            // app from the folder); 0 restores the old instant pop when
            // animations are disabled or the folder opens with None.
            animationStyle = if (motion != FolderOpenAnimation.NONE) {
                com.hypernova.launcher.R.style.FolderPopupAnimation
            } else {
                0
            }
            // Below Android 11 a resizing window is what reports the keyboard
            // at all; the card is lifted clear of it below either way. From
            // 11 the keyboard arrives as an inset, so the window keeps its
            // size: resized, it squeezed a long full-screen card into the
            // space above the keyboard, centred on the middle of its grid.
            softInputMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            } else {
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
        }

        // The root always fills the window so the card can expand from the
        // icon underneath it; WINDOW mode just keeps the scrim transparent.
        if (immersive) binding.folderScrim.setBackgroundColor(IMMERSIVE_SCRIM)
        binding.folderCard.layoutParams = FrameLayout.LayoutParams(
            if (immersive) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            if (immersive) immersiveGravity(alignBottom) else Gravity.TOP or Gravity.START
        ).apply { if (immersive) setMargins(context.dp(24), context.dp(24), context.dp(24), context.dp(24)) }
        // The card swallows taps; only true outside taps reach the scrim.
        binding.folderCard.isClickable = true

        // Where the card rests once positioned: over its icon in WINDOW mode,
        // centred in IMMERSIVE, or along its bottom when alignBottom says so.
        var restingY = 0f

        // Collapse back into the folder icon, then dismiss for real. The
        // pivot/scale captured at open time make close the exact reverse;
        // the other open animations (#39) play theirs backwards too.
        var openScale = 0.3f
        // CIRCLE's centre, in the card's own coordinates, kept from the open.
        var revealX = 0f
        var revealY = 0f
        // The opening circle while it may still be spreading, and when it
        // started: a close begun before it covers the card shrinks it from
        // where it got to, rather than jumping to the whole card first.
        var openReveal: android.animation.Animator? = null
        var openRevealStart = 0L
        var closing = false
        fun animateClose() {
            if (closing) return
            val card = binding.folderCard
            if (motion == FolderOpenAnimation.NONE || !card.isAttachedToWindow) {
                popup.dismiss()
                return
            }
            closing = true
            val closeMs = (CLOSE_MS * speed).toLong()
            binding.root.animate().alpha(0f).setDuration(closeMs).start()
            // Down from above the keyboard too, if the title had it up.
            val collapse = card.animate().translationY(restingY).setDuration(closeMs).setInterpolator(COLLAPSE)
            when (motion) {
                FolderOpenAnimation.DEFAULT -> collapse.scaleX(openScale).scaleY(openScale)
                FolderOpenAnimation.ZOOM ->
                    collapse.scaleX(FolderOpenAnimation.ZOOM_FROM).scaleY(FolderOpenAnimation.ZOOM_FROM).alpha(0f)
                FolderOpenAnimation.CIRCLE -> {
                    val fullRadius = FolderOpenAnimation.revealRadius(revealX, revealY, card.width, card.height)
                    var fromRadius = fullRadius
                    openReveal?.let { open ->
                        if (open.isRunning) {
                            val elapsed = android.view.animation.AnimationUtils.currentAnimationTimeMillis() -
                                openRevealStart
                            fromRadius = fullRadius *
                                EXPAND.getInterpolation(FolderOpenAnimation.progress(elapsed, open.duration))
                        }
                        // Stopped, so its end cannot lift the closing
                        // circle's clip and show the card whole.
                        open.cancel()
                    }
                    openReveal = null
                    android.view.ViewAnimationUtils.createCircularReveal(
                        card, revealX.toInt(), revealY.toInt(), fromRadius, 0f
                    ).apply {
                        duration = closeMs
                        interpolator = COLLAPSE
                        // Gone at the end, so the circle's last frame is not
                        // the card whole again before the window goes.
                        doOnEnd { card.visibility = View.INVISIBLE }
                    }.start()
                }
                // FADE: the window's fade above is all of it.
                else -> Unit
            }
            collapse.withEndAction { popup.dismiss() }.start()
        }
        binding.folderScrim.setOnClickListener { animateClose() }

        // Renaming in the title brings up the keyboard, which covered a card
        // opened low on the screen, title and all. While it is up the card
        // rises until its title row clears it, as a panned window would, and
        // it settles back when the keyboard goes.
        var imeBottom = 0
        fun clearKeyboard() {
            val card = binding.folderCard
            if (!card.isLaidOut || closing) return
            val keyboardTop = binding.root.height - imeBottom
            val cardBottom = card.top + restingY + card.height + context.dp(KEYBOARD_GAP_DP)
            val target = restingY - (cardBottom - keyboardTop).coerceAtLeast(0f)
            if (card.translationY == target) return
            if (animate) {
                card.animate().translationY(target)
                    .setDuration((LIFT_MS * speed).toLong()).setInterpolator(EXPAND).start()
            } else {
                card.translationY = target
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            if (immersive) {
                // The scrim runs behind the bars (layOutBehindBars); the card
                // centres in what is left between them.
                val bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                root.setPadding(
                    maxOf(bars.left, sideClearance.first), bars.top,
                    maxOf(bars.right, sideClearance.second), maxOf(bars.bottom, dockClearance)
                )
            }
            clearKeyboard()
            insets
        }
        // A window the keyboard resized (below Android 11) reports no
        // overlap, only a shorter root.
        binding.root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) clearKeyboard()
        }

        popup.setOnDismissListener {
            val newName = binding.folderTitle.text?.toString().orEmpty()
            // Blank too: the caller's onRename decides whether its name can
            // be cleared (a home folder's can, a drawer folder's cannot).
            if (newName != title) onRename(newName)
            onDismiss?.invoke()
        }

        // Start invisible either way: WINDOW mode can only be positioned once
        // the card has a measured size, and showing it centred for one frame
        // before that would flash.
        binding.root.alpha = 0f
        when (motion) {
            FolderOpenAnimation.DEFAULT -> {
                binding.folderCard.scaleX = 0f
                binding.folderCard.scaleY = 0f
            }
            FolderOpenAnimation.ZOOM -> binding.folderCard.alpha = 0f
            else -> Unit
        }

        fun startExpand(card: View) {
            when (motion) {
                FolderOpenAnimation.NONE -> {
                    binding.root.alpha = 1f
                    return
                }
                // The card fades in with the window, over the open's length.
                FolderOpenAnimation.FADE -> {
                    binding.root.animate().alpha(1f).setDuration((OPEN_MS * speed).toLong()).start()
                    return
                }
                else -> binding.root.animate().alpha(1f).setDuration((SCRIM_MS * speed).toLong()).start()
            }
            if (motion == FolderOpenAnimation.ZOOM) {
                // Grows a little from its own middle as it fades in.
                card.scaleX = FolderOpenAnimation.ZOOM_FROM
                card.scaleY = FolderOpenAnimation.ZOOM_FROM
                card.animate()
                    .scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration((OPEN_MS * speed).toLong())
                    .setInterpolator(EXPAND)
                    .start()
                return
            }
            val anchorAt = IntArray(2).also(anchor::getLocationOnScreen)
            // The card is mid-transform, so derive its untransformed screen
            // position from the (unscaled) root plus layout left/top and the
            // positioning translation applied below.
            val rootAt = IntArray(2).also(binding.root::getLocationOnScreen)
            val anchorCenterX = anchorAt[0] + anchor.width / 2f
            val anchorCenterY = anchorAt[1] + anchor.height / 2f
            if (motion == FolderOpenAnimation.CIRCLE) {
                // A circle spreads from the icon's middle, which may be off
                // the card (a full-screen folder's), until it covers it.
                revealX = anchorCenterX - (rootAt[0] + card.left + card.translationX)
                revealY = anchorCenterY - (rootAt[1] + card.top + card.translationY)
                openRevealStart = android.view.animation.AnimationUtils.currentAnimationTimeMillis()
                openReveal = android.view.ViewAnimationUtils.createCircularReveal(
                    card, revealX.toInt(), revealY.toInt(),
                    0f, FolderOpenAnimation.revealRadius(revealX, revealY, card.width, card.height)
                ).apply {
                    duration = (OPEN_MS * speed).toLong()
                    interpolator = EXPAND
                    start()
                }
                return
            }
            card.pivotX = (anchorCenterX - (rootAt[0] + card.left + card.translationX))
                .coerceIn(0f, card.width.toFloat())
            card.pivotY = (anchorCenterY - (rootAt[1] + card.top + card.translationY))
                .coerceIn(0f, card.height.toFloat())
            openScale = (anchor.width.toFloat() / card.width.coerceAtLeast(1))
                .coerceIn(0.15f, 0.45f)
            card.scaleX = openScale
            card.scaleY = openScale
            card.animate()
                .scaleX(1f).scaleY(1f)
                .setDuration((OPEN_MS * speed).toLong())
                .setInterpolator(EXPAND)
                .start()
        }

        binding.folderCard.doOnLayout { card ->
            if (!immersive) {
                // The folder expands in place: the card sits centred
                // over its own icon, clamped inside the screen with a small
                // margin. Positioned via translation - a margin change here
                // would need a second layout pass, and requestLayout from
                // inside a layout listener is unreliable.
                val anchorAt = IntArray(2).also(anchor::getLocationOnScreen)
                val rootAt = IntArray(2).also(binding.root::getLocationOnScreen)
                // Wide enough for the card's own shadow to fade out inside
                // the window rather than being cut off against its edge; a
                // material shadow reaches about twice the card's elevation.
                val margin = context.dp(CARD_MARGIN_DP)
                // Beside a side dock, never over its column.
                val left = windowLeft(
                    anchorAt[0] - rootAt[0] + (anchor.width - card.width) / 2,
                    card.width, binding.root.width, margin, context.dp(DOCK_GAP_DP),
                    keepBesideScreenX?.let { (it.first - rootAt[0])..(it.last - rootAt[0]) }
                )
                // Its bottom stays above the dock, when there is one.
                val bottom = keepAboveScreenY?.let { y -> y - rootAt[1] - context.dp(DOCK_GAP_DP) }
                    ?.coerceAtMost(binding.root.height - margin) ?: (binding.root.height - margin)
                val top = (anchorAt[1] - rootAt[1] + (anchor.height - card.height) / 2)
                    .coerceIn(margin, (bottom - card.height).coerceAtLeast(margin))
                card.translationX = left.toFloat()
                restingY = top.toFloat()
                card.translationY = restingY
            }
            startExpand(card)
        }

        if (immersive) layOutInScreen(popup, binding.root)
        popup.showAtLocation(anchor, Gravity.CENTER, 0, 0)
        if (immersive) layOutBehindBars(binding.root)
        return popup
    }

    // A popup window fits inside the system bars by default, so the
    // full-screen scrim stopped at them and transparent bars showed the
    // undimmed wallpaper as two bright bands (#256). These let the window
    // run under the bars; the insets listener pads the card back clear.
    @Suppress("DEPRECATION")
    private fun layOutInScreen(popup: PopupWindow, root: View) {
        popup.isClippingEnabled = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) popup.setIsLaidOutInScreen(true)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            // Before insets types, the layout flags are what reach the nav bar.
            root.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    // From Android 11 the window's own fit-insets types decide, and
    // PopupWindow has no setter for them: clear them on the shown window's
    // params, which PopupWindow.update() edits in place and so keeps.
    private fun layOutBehindBars(root: View) {
        val decor = root.rootView
        val params = decor.layoutParams as? WindowManager.LayoutParams ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.setFitInsetsTypes(0)
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        context.getSystemService(WindowManager::class.java)?.updateViewLayout(decor, params)
    }


    // Real height of one member tile at the cell width, from a probe holder
    // bound off-screen with the longest label (the one most likely to wrap)
    // and its icon box sized as every member's is. Horizontal paging needs
    // it to size a viewport of whole rows.
    // Horizontal folders page by the viewport: a whole page of columns per
    // swipe, settling with its columns square to the edges. PagerSnapHelper
    // centred a single column instead, so with an even column count the
    // tiles at both edges were cut in half after every swipe, and a fling
    // moved one column.
    private fun attachColumnPaging(
        grid: androidx.recyclerview.widget.RecyclerView,
        pageWidth: Int,
        smooth: Boolean
    ) {
        if (pageWidth <= 0) return
        // With animations off a page lands at once.
        fun scrollBy(rv: androidx.recyclerview.widget.RecyclerView, dx: Int) =
            if (smooth) rv.smoothScrollBy(dx, 0) else rv.scrollBy(dx, 0)
        fun maxOffset(rv: androidx.recyclerview.widget.RecyclerView) =
            (rv.computeHorizontalScrollRange() - rv.computeHorizontalScrollExtent()).coerceAtLeast(0)
        grid.onFlingListener = object : androidx.recyclerview.widget.RecyclerView.OnFlingListener() {
            override fun onFling(velocityX: Int, velocityY: Int): Boolean {
                val offset = grid.computeHorizontalScrollOffset()
                val page = offset / pageWidth
                val target = (if (velocityX > 0) page + 1 else page) * pageWidth
                scrollBy(grid, target.coerceIn(0, maxOffset(grid)) - offset)
                return true
            }
        }
        grid.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: androidx.recyclerview.widget.RecyclerView, newState: Int) {
                if (newState != androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE) return
                // A drag let go without a fling settles on the nearer page.
                val offset = rv.computeHorizontalScrollOffset()
                val target = (((offset + pageWidth / 2) / pageWidth) * pageWidth).coerceIn(0, maxOffset(rv))
                if (target != offset) scrollBy(rv, target - offset)
            }
        })
    }

    // Dots under a paged folder, one a page, the home screen's DOTS style in
    // the card's text color. They stay in sight - a folder at rest shows how
    // many pages it has - and go when one page holds every app, the view
    // itself hiding below two pages. They follow the grid as it scrolls, and
    // its page count as apps leave or join with the card open.
    private fun attachPageDots(
        grid: androidx.recyclerview.widget.RecyclerView,
        adapter: FolderMemberAdapter,
        dots: PageIndicatorView,
        color: Int,
        motion: Float,
        pages: Int
    ) {
        // Shown or not before the first measure: turned on from the grid's
        // first layout, the strip came after the card had been measured and
        // placed, so a WINDOW card over the dock sat its height lower than
        // its clamp allows.
        dots.configure(IndicatorStyle.DOTS, pages, false, color, motion)
        fun update() {
            val extent = grid.computeHorizontalScrollExtent()
            if (extent <= 0) return
            val range = grid.computeHorizontalScrollRange()
            val pages = PageIndicatorMath.folderPageCount(range, extent)
            dots.configure(IndicatorStyle.DOTS, pages, false, color, motion)
            val rtl = grid.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val position = PageIndicatorMath.folderScroll(grid.computeHorizontalScrollOffset(), range, extent, rtl)
            val page = position.toInt()
            dots.onPageScrolled(page, position - page)
        }
        grid.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) = update()

            // RecyclerView's DRAGGING is the pager's DRAGGING (1), the state
            // the indicator reads.
            override fun onScrollStateChanged(rv: androidx.recyclerview.widget.RecyclerView, newState: Int) =
                dots.onScrollStateChanged(newState)
        })
        // A member added or removed can add or drop a page; the grid knows
        // its new range once it has laid out again.
        adapter.registerAdapterDataObserver(
            object : androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
                override fun onChanged() { grid.post { update() } }
                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) { grid.post { update() } }
                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) { grid.post { update() } }
            }
        )
        grid.doOnLayout { update() }
    }

    private fun measureCellHeight(adapter: FolderMemberAdapter, members: List<LauncherItem>, cellWidth: Int): Int {
        val sample = members.maxByOrNull { it.shownLabel.length } ?: return context.dp(72)
        adapter.submit(listOf(sample))
        val holder = adapter.createViewHolder(FrameLayout(context), 0)
        adapter.bindViewHolder(holder, 0)
        holder.itemView.measure(
            View.MeasureSpec.makeMeasureSpec(cellWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return holder.itemView.measuredHeight.coerceAtLeast(1)
    }

    companion object {
        private const val HINT_ALPHA = 0x80
        private const val COUNT_ALPHA = 0xB3

        // A member's icon box grows with the folder's icon size
        // (FolderMemberAdapter), so its cell grows with it, as the drawer's
        // automatic cell does; a smaller icon keeps the base cell for its
        // label.
        private fun cellWidthPx(context: Context, iconScale: Float): Int =
            (context.dp(CELL_WIDTH_DP) * iconScale.coerceAtLeast(1f)).toInt()

        // The member grid's width: a cell per column, as wide as the icon
        // size needs, held inside the screen. The settings preview draws
        // its window at this width too.
        // reservedWidth: what a side dock's column takes of the width, which
        // the grid leaves to it (dockReserve).
        fun gridWidthPx(context: Context, columns: Int, iconScale: Float, reservedWidth: Int = 0): Int =
            min(
                columns * cellWidthPx(context, iconScale),
                context.resources.displayMetrics.widthPixels - context.dp(48) - reservedWidth
            )

        // How many columns a folder of `count` apps opens with. The preview
        // asks too, to show the window's top-left corner.
        fun columnsFor(
            context: Context,
            count: Int,
            columnsOverride: Int,
            immersive: Boolean,
            iconScale: Float,
            reservedWidth: Int = 0
        ): Int {
            if (columnsOverride > 0) return columnsOverride
            val portraitColumns = when {
                immersive -> 4
                count <= 4 -> 2
                count <= 9 -> 3
                else -> 4
            }
            // Landscape has width to spare and very little height: the same
            // column count there makes a tall card that has to scroll before
            // it has shown four apps, so the members lay out wider instead.
            // Capped by what the window can actually hold, and never wider
            // than the folder has members to fill.
            val metrics = context.resources.displayMetrics
            return if (metrics.widthPixels <= metrics.heightPixels) {
                portraitColumns
            } else {
                val fitsWidth = ((metrics.widthPixels - context.dp(48) - reservedWidth) / cellWidthPx(context, iconScale))
                    .coerceAtLeast(2)
                (portraitColumns + LANDSCAPE_EXTRA_COLUMNS)
                    .coerceAtMost(fitsWidth)
                    .coerceAtMost(count.coerceAtLeast(2))
            }
        }

        // 70%-black dim behind the immersive card (#B3000000).
        private const val IMMERSIVE_SCRIM = -0x4D000000

        // How many rows a paged folder shows: those it needs, no more than fit
        // the room, and no more than the rows limit when one is set (0 is none).
        fun visibleRowsFor(rowsNeeded: Int, fitInRoom: Int, rowsLimit: Int): Int =
            minOf(rowsNeeded, fitInRoom, if (rowsLimit > 0) rowsLimit else Int.MAX_VALUE).coerceAtLeast(1)

        // What a side dock's column `columnWidth` wide (its pill included)
        // takes of a folder window's width: the column and the gap the card
        // keeps from it. The folder icons' previews leave out the same.
        fun dockReserve(context: Context, columnWidth: Int): Int =
            if (columnWidth > 0) columnWidth + context.dp(DOCK_GAP_DP) else 0

        // The width a card has beside a side dock whose column runs from
        // columnLeft to columnRight, in a window whose room (inside its bars
        // and margins) runs from roomLeft to roomRight: the room on the
        // page's side of the column, a gap clear of it. The column's side is
        // the half its middle is in, as windowLeft has it.
        fun roomBeside(columnLeft: Int, columnRight: Int, roomLeft: Int, roomRight: Int, gap: Int): Int =
            if (columnLeft + columnRight < roomLeft + roomRight) {
                roomRight - (columnRight + gap)
            } else {
                (columnLeft - gap) - roomLeft
            }

        // A window card's left edge: centredLeft (over its icon) held inside
        // the window's margins and, beside a side dock whose column spans
        // `clear` (window x), on the page's side of it, a gap clear. The
        // column's side is the half of the window its middle is in. A card
        // too wide for the room keeps clear of the column all the same and
        // runs over the far margin instead, as far as the window's edge (the
        // grid is held to the room, so it fits there); with no column, or
        // one on the left, it keeps to its start.
        fun windowLeft(centredLeft: Int, cardWidth: Int, rootWidth: Int, margin: Int, gap: Int, clear: IntRange?): Int {
            var start = margin
            var end = rootWidth - margin
            val columnRight = clear != null && clear.first + clear.last + 1 >= rootWidth
            if (clear != null) {
                if (!columnRight) {
                    start = maxOf(start, clear.last + 1 + gap)
                } else {
                    end = minOf(end, clear.first - gap)
                }
            }
            if (columnRight && end - cardWidth < start) return (end - cardWidth).coerceAtLeast(0)
            return centredLeft.coerceIn(start, (end - cardWidth).coerceAtLeast(start))
        }

        // A full-screen card's padding (left, right) beside a side dock whose
        // column runs from columnLeft to columnRight in a window `width`
        // wide: the column and a gap on its side, nothing on the other.
        fun sidePadding(columnLeft: Int, columnRight: Int, width: Int, gap: Int): Pair<Int, Int> =
            if (columnLeft + columnRight < width) {
                (columnRight + gap).coerceAtLeast(0) to 0
            } else {
                0 to (width - columnLeft + gap).coerceAtLeast(0)
            }

        // Where the full-screen card sits in its window: the middle, or the
        // bottom edge (still centred across) when aligned to the bottom.
        fun immersiveGravity(alignBottom: Boolean): Int =
            if (alignBottom) Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL else Gravity.CENTER

        // Member tile width at the base icon size: the 48dp icon plus room
        // for a one-line 12sp label.
        private const val CELL_WIDTH_DP = 76

        // Columns a landscape folder gains over its portrait count, trading
        // the height it does not have for the width it does.
        private const val LANDSCAPE_EXTRA_COLUMNS = 2

        private const val OPEN_MS = 240L
        private const val CLOSE_MS = 160L
        private const val SCRIM_MS = 120L
        private const val LIFT_MS = 200L

        // Room left between the card's title row and the keyboard's top.
        private const val KEYBOARD_GAP_DP = 12
        // A window card's distance from the screen's edges, wide enough for
        // its shadow to fade out inside the window.
        private const val CARD_MARGIN_DP = 20
        // Between a card and the dock it stays above.
        private const val DOCK_GAP_DP = 8
        // Estimates for sizing the grid above the dock before the card is
        // measured: the status bar, the title row with the card's padding,
        // the padding alone, and the least grid left to scroll in.
        private const val STATUS_ROOM_DP = 48
        private const val CARD_CHROME_DP = 88
        private const val CARD_PADDING_DP = 32
        private const val MIN_GRID_DP = 96

        // Material fast-out-slow-in out, and its accelerating counterpart
        // for collapsing back into the icon.
        private val EXPAND = PathInterpolator(0.4f, 0f, 0.2f, 1f)
        private val COLLAPSE = PathInterpolator(0.4f, 0f, 1f, 1f)
    }
}
