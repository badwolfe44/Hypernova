package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherRepository

// Full-screen desktop-previews overlay (the DESKTOP_PREVIEWS action): page
// thumbnails in a horizontal row over a dim scrim, with jump / set-default /
// remove / reorder / add-page controls. Thumbnails are drawn from the
// layout model at 1/4 of the screen (PageThumbnailView, #79): every page
// shows its icons, and its widgets as named outlines, however far it is from
// the page in view - a live render only had the pages the pager still kept,
// and capturing the others would mean re-parenting live widget views, which
// the workspace owns. A small "+" before each page puts a new page in there.
class DesktopPreviewsOverlay(
    private val context: Context,
    private val container: ViewGroup,
    private val host: Host
) {

    interface Host {
        fun pageCount(): Int
        fun currentPage(): Int
        fun defaultPage(): Int
        // The grid in use, columns to rows.
        fun grid(): Pair<Int, Int>
        // The home items as the pages show them: fitted to the grid in use.
        fun shownItems(): List<LauncherItem>
        // An item's icon as the home screen shows it, or null (or the
        // picture it showed before) with a render queued: `onLate` runs on
        // the main thread once it is in.
        fun thumbIcon(item: LauncherItem, onLate: () -> Unit): Drawable?
        // The overlay closed: icons kept for its rebuilds can go.
        fun closed()
        fun accentColor(): Int
        fun jumpToPage(page: Int)
        fun addPage()
        // A new empty page at `at`, the pages from there on one along.
        // False when it was refused (Lock layout, or the page limit).
        fun insertPage(at: Int): Boolean
        fun removePage(page: Int)
        // False when the move was refused (Lock layout).
        fun movePage(from: Int, to: Int): Boolean
        fun setDefaultPage(page: Int)
    }

    private val density = context.resources.displayMetrics.density

    private var overlay: FrameLayout? = null
    private var thumbRow: LinearLayout? = null

    // A page move (or a page put in between two, #79) is on its way to
    // DataStore: the tiles still carry the old page numbers until the
    // rebuild, so their actions wait for it rather than act on the wrong page
    // (#66 review). The moved (or new) page's tile takes accessibility focus
    // then, so a screen reader keeps its place.
    private var pageMoving = false
    private var focusAfterMove: Int? = null
    private var movedAnnouncement: String? = null
    private val moveTimeout = Runnable { pageMoving = false }

    val isShowing: Boolean get() = overlay != null

    fun show() {
        if (isShowing) return
        val scrim = FrameLayout(context).apply {
            setBackgroundColor(SCRIM_COLOR)
            isClickable = true
            setOnClickListener { dismiss() }
        }
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            // Taps on the strip's empty space fall through to the scrim.
            isClickable = false
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(24), 0, context.dp(24), 0)
        }
        scroll.addView(
            row,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        scrim.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        container.addView(
            scrim,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        scrim.elevation = context.dp(24).toFloat()
        overlay = scrim
        thumbRow = row
        rebuild()
        // With many pages the one in view may be far along the row: it opens
        // centred on that page's tile, not on the first.
        val current = host.currentPage()
        scroll.post {
            val tile = pageColumn(row, current) ?: return@post
            scroll.scrollTo(tile.left + tile.width / 2 - scroll.width / 2, 0)
        }
    }

    fun dismiss() {
        val scrim = overlay ?: return
        scrim.removeCallbacks(moveTimeout)
        clearPendingMove()
        overlay = null
        thumbRow = null
        container.removeView(scrim)
        host.closed()
    }

    // Repository ops round-trip through DataStore; the caller re-invokes this
    // once the new model lands (or after a short beat).
    fun rebuild() {
        val row = thumbRow ?: return
        row.removeAllViews()

        val pages = host.pageCount()
        val current = host.currentPage()
        val default = host.defaultPage()
        val accent = host.accentColor()
        val (cols, rows) = host.grid()
        val byPage = host.shownItems().groupBy { it.page }

        // Each page's column follows its own "+": the row runs insert slot,
        // page, insert slot, page..., then the add-page tile (pageColumn).
        for (page in 0 until pages) {
            row.addView(buildInsertSlot(page, pages))
            row.addView(
                buildThumbColumn(page, pages, current, default, accent, byPage[page].orEmpty(), cols, rows)
            )
        }
        row.addView(buildAddColumn(pages))
        overlay?.removeCallbacks(moveTimeout)
        pageMoving = false
        focusMovedTile(row)
    }

    // The tile that held focus went with the rebuild: focus the moved page's
    // new tile, then say where it went. Focus is put back on the page the
    // reader was already on, which their own move took away, not moved
    // anywhere new; it is a no-op without touch exploration.
    @android.annotation.SuppressLint("AccessibilityFocus")
    private fun focusMovedTile(row: LinearLayout) {
        val page = focusAfterMove ?: return
        val announcement = movedAnnouncement
        clearPendingMove()
        if (page !in 0 until host.pageCount()) return
        val thumb = (pageColumn(row, page) as? ViewGroup)?.getChildAt(0) ?: return
        thumb.post {
            if (!thumb.isAttachedToWindow) return@post
            thumb.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
            announcement?.let { thumb.announceForAccessibility(it) }
        }
    }

    private fun pageColumn(row: LinearLayout, page: Int): View? = row.getChildAt(page * 2 + 1)

    private fun clearPendingMove() {
        pageMoving = false
        focusAfterMove = null
        movedAnnouncement = null
    }

    private fun buildThumbColumn(
        page: Int,
        pages: Int,
        current: Int,
        default: Int,
        accent: Int,
        items: List<LauncherItem>,
        cols: Int,
        rows: Int
    ): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val metrics = context.resources.displayMetrics
        val thumbWidth = metrics.widthPixels / 4
        val thumbHeight = metrics.heightPixels / 4

        val thumb = FrameLayout(context).apply {
            background = thumbBackground(highlighted = page == current, accent = accent)
            layoutParams = LinearLayout.LayoutParams(thumbWidth, thumbHeight)
            contentDescription = context.getString(R.string.page_desc, page + 1, pages)
            setOnClickListener {
                if (pageMoving) return@setOnClickListener
                host.jumpToPage(page)
                dismiss()
            }
        }
        addPageMoveActions(thumb, page, pages)
        thumb.addView(
            PageThumbnailView(context).apply { bind(items, page, cols, rows, host::thumbIcon) },
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        column.addView(thumb)

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(6) }
        }
        // The row mirrors in a right-to-left language, where the earlier
        // page lies to the right: the arrows point the way the page goes (B82),
        // and a screen reader says that way too (#66).
        val rtl = isRtl()
        if (page > 0) {
            val toEarlier = if (rtl) R.string.move_page_right else R.string.move_page_left
            actions.addView(glyphButton(if (rtl) "▶" else "◀", toEarlier) {
                movePage(page, page - 1, pages)
            })
        }
        actions.addView(
            glyphButton(
                if (page == default) "★" else "☆",
                R.string.set_default_page
            ) { if (!pageMoving) host.setDefaultPage(page) }.apply {
                if (page == default) setTextColor(accent)
            }
        )
        if (pages > 1) {
            actions.addView(glyphButton("✕", R.string.remove_page) {
                if (!pageMoving) host.removePage(page)
            })
        }
        if (page < pages - 1) {
            val toLater = if (rtl) R.string.move_page_left else R.string.move_page_right
            actions.addView(glyphButton(if (rtl) "◀" else "▶", toLater) {
                movePage(page, page + 1, pages)
            })
        }
        column.addView(actions)
        return column
    }

    private fun isRtl(): Boolean =
        context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    // The page's own tile carries Move page left / right as actions too, so a
    // screen reader on the page needn't hunt for the arrows under it (#66).
    private fun addPageMoveActions(thumb: View, page: Int, pages: Int) {
        val rtl = isRtl()
        for ((toLeft, id, label) in listOf(
            Triple(true, R.id.a11y_move_page_left, R.string.move_page_left),
            Triple(false, R.id.a11y_move_page_right, R.string.move_page_right)
        )) {
            val to = PageMoves.target(page, pages, toLeft, rtl) ?: continue
            ViewCompat.replaceAccessibilityAction(
                thumb,
                AccessibilityNodeInfoCompat.AccessibilityActionCompat(id, null),
                context.getString(label)
            ) { _, _ ->
                movePage(page, to, pages)
                true
            }
        }
    }

    // One move at a time: the next starts from the page's new place, once
    // the rebuild has numbered the tiles again. Should the write never land,
    // the tiles come back to life after a beat.
    private fun movePage(from: Int, to: Int, pages: Int) {
        val scrim = overlay ?: return
        if (pageMoving) return
        if (!host.movePage(from, to)) return
        pageMoving = true
        focusAfterMove = to
        movedAnnouncement = context.getString(R.string.page_moved, to + 1, pages)
        scrim.removeCallbacks(moveTimeout)
        scrim.postDelayed(moveTimeout, MOVE_WAIT_MS)
    }

    // A new page put in at `at`, one at a time like a page move: the tiles
    // wait for the rebuild that numbers them again.
    private fun insertPage(at: Int, pages: Int) {
        val scrim = overlay ?: return
        if (pageMoving) return
        if (!host.insertPage(at)) return
        pageMoving = true
        focusAfterMove = at
        movedAnnouncement = context.getString(R.string.page_inserted, at + 1, pages + 1)
        scrim.removeCallbacks(moveTimeout)
        scrim.postDelayed(moveTimeout, MOVE_WAIT_MS)
    }

    // The small "+" before page `at` (#79), level with the thumbnails'
    // middle. At the page limit it keeps its room, so the row doesn't close
    // up, but can't be seen or tapped.
    private fun buildInsertSlot(at: Int, pages: Int): View {
        val thumbHeight = context.resources.displayMetrics.heightPixels / 4
        val width = context.dp(INSERT_WIDTH_DP)
        val height = context.dp(INSERT_HEIGHT_DP)
        val inX = (width - context.dp(INSERT_CIRCLE_DP)) / 2
        val inY = (height - context.dp(INSERT_CIRCLE_DP)) / 2
        return TextView(context).apply {
            text = "+"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            background = InsetDrawable(
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(THUMB_BG)
                    setStroke(context.dp(1), THUMB_STROKE)
                },
                inX, inY, inX, inY
            )
            contentDescription = context.getString(R.string.insert_page_here, at + 1)
            layoutParams = LinearLayout.LayoutParams(width, height).apply {
                gravity = Gravity.TOP
                topMargin = ((thumbHeight - height) / 2).coerceAtLeast(0)
            }
            visibility = if (pages < LauncherRepository.MAX_PAGES) View.VISIBLE else View.INVISIBLE
            setOnClickListener { insertPage(at, pages) }
        }
    }

    private fun buildAddColumn(pages: Int): View {
        val metrics = context.resources.displayMetrics
        val thumbWidth = metrics.widthPixels / 4
        val thumbHeight = metrics.heightPixels / 4
        return TextView(context).apply {
            text = "+"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
            background = thumbBackground(highlighted = false, accent = 0)
            contentDescription = context.getString(R.string.add_page)
            // Clear of the last page, as the insert "+" keeps the others.
            layoutParams = LinearLayout.LayoutParams(thumbWidth, thumbHeight).apply {
                marginStart = context.dp(12)
            }
            visibility = if (pages < LauncherRepository.MAX_PAGES) View.VISIBLE else View.GONE
            setOnClickListener { host.addPage() }
        }
    }

    private fun thumbBackground(highlighted: Boolean, accent: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(THUMB_BG)
            cornerRadius = context.dp(12).toFloat()
            if (highlighted) setStroke(context.dp(2), accent) else setStroke(context.dp(1), THUMB_STROKE)
        }

    private fun glyphButton(glyph: String, descriptionRes: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = glyph
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            contentDescription = context.getString(descriptionRes)
            setPadding(context.dp(10), context.dp(6), context.dp(10), context.dp(6))
            setOnClickListener { onClick() }
        }


    private companion object {
        // 70%-black dim, matching the immersive folder scrim.
        const val SCRIM_COLOR = -0x4D000000
        const val THUMB_BG = 0x33000000
        const val THUMB_STROKE = 0x66FFFFFF
        // As long as edit mode waits for a page move to land.
        const val MOVE_WAIT_MS = 1_000L
        // The insert "+": a 48dp-tall target round a 28dp circle.
        const val INSERT_WIDTH_DP = 40
        const val INSERT_HEIGHT_DP = 48
        const val INSERT_CIRCLE_DP = 28
    }
}
