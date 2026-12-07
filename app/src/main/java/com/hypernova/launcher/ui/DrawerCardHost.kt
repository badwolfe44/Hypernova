package com.hypernova.launcher.ui

import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.hypernova.launcher.databinding.ItemFeedMediaBinding
import com.hypernova.launcher.feed.DrawerCards
import com.hypernova.launcher.feed.MediaCardSource
import com.hypernova.launcher.ui.theme.Styles
import com.hypernova.launcher.ui.theme.SurfaceId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// The app drawer's cards (Nova's drawer cards): the now-playing card while
// something plays (Media controls in the app drawer), then the custom cards
// whose "Show in app drawer" schedule holds now. Everything here listens only
// while the drawer shows: the media session listener, the card and setting
// edits, and one timer for the next time a schedule begins or ends.
class DrawerCardHost(
    private val activity: AppCompatActivity,
    private val viewModel: LauncherViewModel,
    // Renders a custom card; a launch from it closes the drawer.
    private val binder: CardViewBinder,
    // The media card opened its player: the drawer closes like an app tap.
    private val afterMediaOpen: () -> Unit = {},
    // The drawer's own refresh, for whatever changes while it shows.
    private val refresh: () -> Unit
) : DrawerController.CardHost {

    // The drawer's own: the feed's source has its own shown and hidden.
    private val media = MediaCardSource(activity)
    private val handler = Handler(Looper.getMainLooper())
    private var jobs: List<Job> = emptyList()
    private var shown = false

    // Once the media card has come up in this opening it stays, paused or
    // not, so a pause from the card itself doesn't pull it from under the
    // finger. The next opening asks for something playing again.
    private var mediaUp = false

    private val boundary = Runnable {
        refresh()
        scheduleBoundary()
    }

    override fun onShown() {
        if (shown) return
        shown = true
        mediaUp = false
        if (viewModel.state.value.prefs.drawerMediaCard) media.onShown()
        jobs = listOf(
            activity.lifecycleScope.launch { media.state.drop(1).collect { refresh() } },
            activity.lifecycleScope.launch {
                viewModel.state.map { it.model.feedCards to it.prefs.drawerMediaCard }
                    .distinctUntilChanged().drop(1).collect { (_, mediaWanted) ->
                        if (mediaWanted) media.onShown() else media.onHidden()
                        scheduleBoundary()
                        refresh()
                    }
            }
        )
        scheduleBoundary()
    }

    override fun onHidden() {
        if (!shown) return
        shown = false
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        handler.removeCallbacks(boundary)
        media.onHidden()
    }

    // One refresh at the next start or end of any schedule while the drawer
    // stays up (it can be left open behind an app).
    private fun scheduleBoundary() {
        handler.removeCallbacks(boundary)
        if (!shown) return
        val calendar = java.util.Calendar.getInstance()
        val minute = DrawerCards.now(calendar).second
        val minutes = DrawerCards.minutesToNextBoundary(viewModel.feedCards(), minute) ?: return
        // To the start of that minute, plus a moment so the clock has passed it.
        val delayMs = minutes * MINUTE_MS - calendar.get(java.util.Calendar.SECOND) * SECOND_MS + SETTLE_MS
        handler.postDelayed(boundary, delayMs.coerceAtLeast(SECOND_MS))
    }

    override fun cards(): List<DrawerController.DrawerCard> {
        val prefs = viewModel.state.value.prefs
        val look = Styles.resolve(activity, prefs).of(SurfaceId.CARDS)
        val lookKey = "${look.surface}/${look.text}/${look.accent}"
        val out = ArrayList<DrawerController.DrawerCard>()
        val playing = media.state.value?.takeIf { prefs.drawerMediaCard && (it.isPlaying || mediaUp) }
        if (playing != null) {
            mediaUp = true
            val key = "media:${playing.title}:${playing.artist}:${playing.isPlaying}:" +
                "${playing.artwork?.generationId}:${playing.controller.sessionToken.hashCode()}:" +
                "${playing.players.joinToString(",") { it.packageName }}:$lookKey"
            out += DrawerController.DrawerCard(key) { parent ->
                ItemFeedMediaBinding.inflate(LayoutInflater.from(parent.context), parent, false)
                    .also { MediaCardViews.bind(it, playing, look.surface, look.text, afterMediaOpen) }
                    .root
            }
        }
        val (day, minute) = DrawerCards.now()
        DrawerCards.shownNow(viewModel.feedCards(), day, minute).forEach { card ->
            out += DrawerController.DrawerCard("card:${card.hashCode()}:$lookKey") { parent ->
                binder.setAppearance(look.surface, look.text, look.accent)
                binder.inflate(parent).also { binder.bind(it, card) }.root
            }
        }
        return out
    }

    private companion object {
        const val SECOND_MS = 1_000L
        const val MINUTE_MS = 60_000L
        const val SETTLE_MS = 500L
    }
}
