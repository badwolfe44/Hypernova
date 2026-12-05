package com.supernova.launcher.ui

import com.supernova.launcher.data.SettingEnumSerializer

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
