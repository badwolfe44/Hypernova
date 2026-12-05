package com.supernova.launcher.ui

import com.supernova.launcher.data.SettingEnumSerializer
import kotlin.math.abs

// How the feed comes in (feedTransition pref). OVERLAY, the default, is the
// pane sliding over the desktop while the desktop fades out under it, as the
// feed always has. PAGE is the feed as a page before the first: the desktop
// stays drawn and is pushed aside by the pane's edge, away from the side the
// feed parks on.
//
// Both take `shown`, how far the pane is in (0 parked, 1 open), so the
// swipe, the slides and a relayout all draw the desktop from one value.
@kotlinx.serialization.Serializable(with = FeedTransition.Names::class)
enum class FeedTransition {
    OVERLAY,
    PAGE;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<FeedTransition>("FeedTransition", entries, OVERLAY)

    // The desktop's alpha: fading out under the overlay, whole as a page.
    fun homeAlpha(shown: Float): Float = if (this == PAGE) 1f else 1f - shown.coerceIn(0f, 1f)

    // How far the desktop moves sideways. parkedX is the pane's translation
    // while closed (-width when it parks on the left): the desktop moves by
    // the distance the pane has come in, the other way, so its edge stays
    // against the pane's and it leaves by the far side. A pane parked on the
    // right pushes it left.
    fun homeShiftX(shown: Float, parkedX: Float): Float =
        if (this == PAGE) -parkedX * shown.coerceIn(0f, 1f) else 0f

    companion object {
        fun fromName(name: String): FeedTransition = Names.parse(name)
    }
}

// The side the feed parks on: before the first page, which is the left in a
// left-to-right layout and the right in a right-to-left one (the pager puts
// page 1 to the left of page 0 there). Everything the pane does - where it
// parks, the edge gutter, which way a finger brings it in or sends it back,
// and which way the desktop is pushed on Page - is taken from this.
enum class FeedSide(
    // The physical direction (+1 rightward) a finger moves to bring the pane in.
    val opening: Float
) {
    LEFT(1f),
    RIGHT(-1f);

    // The pane's translation while closed: one width off this side.
    fun parkedX(width: Float): Float = -opening * width

    // A dragged translation held between parked and open (0).
    fun clamp(translationX: Float, width: Float): Float =
        if (this == LEFT) translationX.coerceIn(-width, 0f) else translationX.coerceIn(0f, width)

    // How far in the pane is by its translation (0 parked, 1 open).
    fun shown(translationX: Float, width: Float): Float =
        if (width <= 0f) 0f else ((width - abs(translationX)) / width).coerceIn(0f, 1f)

    // Whether a press at x is in the edge gutter on this side.
    fun inEdgeGutter(x: Float, screenWidth: Float, gutter: Float): Boolean =
        if (this == LEFT) x <= gutter else x >= screenWidth - gutter

    companion object {
        fun of(rtl: Boolean): FeedSide = if (rtl) RIGHT else LEFT
    }
}
