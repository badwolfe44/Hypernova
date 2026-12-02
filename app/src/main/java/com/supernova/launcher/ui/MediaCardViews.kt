package com.supernova.launcher.ui

import android.graphics.drawable.GradientDrawable
import android.view.View
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ItemFeedMediaBinding
import com.supernova.launcher.feed.MediaCardSource
import com.supernova.launcher.runLogged

// The now-playing card, wherever it shows (the feed, the top of the app
// drawer): the plate, the title and artist, the artwork, and the controls.
object MediaCardViews {

    fun bind(binding: ItemFeedMediaBinding, state: MediaCardSource.MediaState, cardColor: Int, textColor: Int) {
        (binding.root.background?.mutate() as? GradientDrawable)?.setColor(cardColor)
        binding.mediaTitle.setTextColor(textColor)
        binding.mediaArtist.setTextColor(textColor)
        binding.mediaTitle.text = state.title
        binding.mediaArtist.text = state.artist
        if (state.artwork != null) {
            binding.mediaArt.setImageBitmap(state.artwork)
            binding.mediaArt.visibility = View.VISIBLE
        } else {
            binding.mediaArt.setImageDrawable(null)
            binding.mediaArt.visibility = View.GONE
        }
        binding.mediaPlayPause.setImageResource(
            if (state.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
        )
        val controls = state.controller.transportControls
        binding.mediaPlayPause.setOnClickListener {
            runLogged("media play or pause") { if (state.isPlaying) controls.pause() else controls.play() }
        }
        binding.mediaNext.setOnClickListener { runLogged("media next") { controls.skipToNext() } }
        binding.mediaPrev.setOnClickListener { runLogged("media previous") { controls.skipToPrevious() } }
    }
}
