package com.supernova.launcher.ui

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ItemFeedMediaBinding
import com.supernova.launcher.feed.MediaCardSource
import com.supernova.launcher.feed.MediaPlayers
import com.supernova.launcher.runLogged

// The now-playing card, wherever it shows (the feed, the top of the app
// drawer): the plate, the title and artist, the artwork with the player's
// icon, the controls, and the switcher when several players are active. A
// tap anywhere outside the controls opens the player.
object MediaCardViews {

    fun bind(
        binding: ItemFeedMediaBinding,
        state: MediaCardSource.MediaState,
        cardColor: Int,
        textColor: Int,
        // After the player opened: the drawer closes, like an app tap.
        afterOpen: () -> Unit = {}
    ) {
        (binding.root.background?.mutate() as? GradientDrawable)?.setColor(cardColor)
        binding.mediaTitle.setTextColor(textColor)
        binding.mediaArtist.setTextColor(textColor)
        binding.mediaTitle.text = state.title
        binding.mediaArtist.text = state.artist
        bindArt(binding, state)
        binding.mediaPlayPause.setImageResource(
            if (state.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
        )
        val controls = state.controller.transportControls
        binding.mediaPlayPause.setOnClickListener {
            runLogged("media play or pause") { if (state.isPlaying) controls.pause() else controls.play() }
        }
        binding.mediaNext.setOnClickListener { runLogged("media next") { controls.skipToNext() } }
        binding.mediaPrev.setOnClickListener { runLogged("media previous") { controls.skipToPrevious() } }
        bindPlayers(binding, state, textColor)

        val label = state.players.firstOrNull { it.packageName == state.packageName }?.label
            ?: state.packageName
        binding.root.setOnClickListener { view -> if (open(view, state)) afterOpen() }
        ViewCompat.replaceAccessibilityAction(
            binding.root, AccessibilityActionCompat.ACTION_CLICK,
            binding.root.context.getString(R.string.media_open_player, label)
        ) { view, _ -> view.performClick() }
    }

    // The artwork with the player's icon on its corner; with no artwork the
    // icon takes its place; with neither, nothing.
    private fun bindArt(binding: ItemFeedMediaBinding, state: MediaCardSource.MediaState) {
        val icon = copied(state.appIcon)
        when {
            state.artwork != null -> {
                binding.mediaArt.scaleType = ImageView.ScaleType.CENTER_CROP
                binding.mediaArt.setImageBitmap(state.artwork)
                binding.mediaAppIcon.setImageDrawable(icon)
                binding.mediaAppIcon.visibility = if (icon != null) View.VISIBLE else View.GONE
                binding.mediaArtFrame.visibility = View.VISIBLE
            }
            icon != null -> {
                binding.mediaArt.scaleType = ImageView.ScaleType.FIT_CENTER
                binding.mediaArt.setImageDrawable(icon)
                binding.mediaAppIcon.setImageDrawable(null)
                binding.mediaAppIcon.visibility = View.GONE
                binding.mediaArtFrame.visibility = View.VISIBLE
            }
            else -> {
                binding.mediaArt.setImageDrawable(null)
                binding.mediaAppIcon.setImageDrawable(null)
                binding.mediaArtFrame.visibility = View.GONE
            }
        }
    }

    // One pill per player, the followed one full strength; a tap follows
    // that player instead.
    private fun bindPlayers(binding: ItemFeedMediaBinding, state: MediaCardSource.MediaState, textColor: Int) {
        val row = binding.mediaPlayers
        row.removeAllViews()
        if (!MediaPlayers.switcherShown(state.players.size)) {
            binding.mediaPlayersScroll.visibility = View.GONE
            return
        }
        val context = row.context
        val current = state.controller.sessionToken
        state.players.forEachIndexed { index, player ->
            val pill = CardViewBinder.pill(context, player.icon, player.label, textColor) {
                if (player.token != current) state.pick(player.token)
            }
            val chosen = player.token == current
            pill.isSelected = chosen
            pill.alpha = if (chosen) 1f else UNCHOSEN_ALPHA
            row.addView(pill, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { if (index > 0) marginStart = context.dp(PILL_GAP_DP) })
        }
        binding.mediaPlayersScroll.visibility = View.VISIBLE
    }

    // The session's own screen (what its notification opens); else the app.
    // The At a glance header's song (#128) opens the same way.
    fun open(view: View, state: MediaCardSource.MediaState): Boolean {
        val session = runCatching { state.controller.sessionActivity }.getOrNull()
        if (session != null && runLogged("open media player") { PendingStarts.send(session) }.isSuccess) {
            return true
        }
        val context = view.context
        val launch = runCatching {
            context.packageManager.getLaunchIntentForPackage(state.packageName)
        }.getOrNull() ?: return false
        return runLogged("open media app") {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    // A per-view copy: the source keeps one icon per app, and a drawable
    // shared between views shares its bounds.
    private fun copied(icon: android.graphics.drawable.Drawable?) =
        icon?.constantState?.newDrawable()?.mutate() ?: icon

    private const val UNCHOSEN_ALPHA = 0.55f
    private const val PILL_GAP_DP = 8
}
