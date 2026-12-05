package com.supernova.launcher.feed

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import com.supernova.launcher.notification.SupernovaNotificationListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Now-playing card. getActiveSessions works for us because the notification
// listener component is ours; the same enabled check the badges flow uses
// gates every call, and a SecurityException (access revoked mid-session)
// simply hides the card. Dormant while hidden: the sessions listener and the
// controller callback exist only between onShown and onHidden.
// With several players active the card follows the one playing, unless the
// user picks another from its switcher; that pick holds until the player
// goes away or the card is hidden.
class MediaCardSource(private val context: Context) : CardSource<MediaCardSource.MediaState> {

    // Equal when nothing shown changed, so the state flow drops the repeat
    // and the feed isn't rebuilt for it (publish reuses the artwork copy).
    data class MediaState(
        val title: String,
        val artist: String,
        // Bounded copy (<= ART_MAX_PX on the long edge), never the session's
        // original bitmap.
        val artwork: Bitmap?,
        val isPlaying: Boolean,
        val controller: MediaController,
        // The app behind the session: the card shows its icon, and a tap
        // outside the controls opens it.
        val packageName: String,
        val appIcon: Drawable?,
        // The players the switcher offers; it shows for two or more.
        val players: List<Player>,
        // Follow another player (a token from players). One instance per
        // source, so states stay equal across publishes.
        val pick: (MediaSession.Token) -> Unit
    )

    data class Player(
        val token: MediaSession.Token,
        val packageName: String,
        val label: String,
        val icon: Drawable?
    )

    override val state = MutableStateFlow<MediaState?>(null)

    private val handler = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private var controller: MediaController? = null
    private var shown = false

    // The active sessions as last reported, the player the user picked from
    // the switcher, and the players it offers.
    private var sessions: List<MediaController> = emptyList()
    private var picked: MediaSession.Token? = null
    private var players: List<Player> = emptyList()
    private val pickPlayer: (MediaSession.Token) -> Unit = { select(it) }

    // Label and icon per package, loaded once: the same icon instance keeps
    // each state equal to the last.
    private val apps = HashMap<String, Pair<String, Drawable?>>()

    private val listenerComponent by lazy {
        ComponentName(context, SupernovaNotificationListener::class.java)
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
            adoptController(sessions.orEmpty().filterNotNull())
        }

    private val controllerCallback = object : MediaController.Callback() {
        // What the callbacks bring is kept and used: publish() asked the
        // session for its metadata, album art included, over binder on every
        // playback tick (E27).
        override fun onPlaybackStateChanged(playbackState: PlaybackState?) {
            lastPlayback = playbackState
            publish()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            lastMetadata = metadata
            publish()
        }

        override fun onSessionDestroyed() {
            // The manager will usually follow up with a sessions-changed call;
            // drop the dead controller immediately so no control can target it.
            detachController()
            publish()
        }
    }

    override fun onShown() {
        if (shown) return
        shown = true
        if (!SupernovaNotificationListener.isEnabled(context)) {
            state.value = null
            return
        }
        val sessionManager = context.getSystemService(MediaSessionManager::class.java) ?: return
        manager = sessionManager
        try {
            sessionManager.addOnActiveSessionsChangedListener(
                sessionsListener, listenerComponent, handler
            )
            adoptController(sessionManager.getActiveSessions(listenerComponent))
        } catch (_: SecurityException) {
            // Access revoked since the isEnabled check; behave as if disabled.
            teardown()
        }
    }

    override fun onHidden() {
        if (!shown) return
        shown = false
        teardown()
    }

    // Shown with no access, and access granted since (in Settings, coming
    // back to the open feed): start listening now rather than at the next
    // open (B90).
    fun refresh() {
        if (!shown || manager != null) return
        shown = false
        onShown()
    }

    private fun teardown() {
        manager?.let {
            runCatching { it.removeOnActiveSessionsChangedListener(sessionsListener) }
        }
        manager = null
        detachController()
        sessions = emptyList()
        picked = null
        players = emptyList()
        state.value = null
    }

    // The switcher's pick: follow that player while it stays active.
    private fun select(token: MediaSession.Token) {
        if (!shown || sessions.none { it.sessionToken == token }) return
        picked = token
        adoptController(sessions)
    }

    private fun adoptController(all: List<MediaController>) {
        if (!shown) return
        sessions = all
        // The picked player while it lasts; else the session that is
        // actually playing; else the first one.
        val tokens = all.map { it.sessionToken }
        val playing = all.filter {
            runCatching { it.playbackState?.state }.getOrNull() == PlaybackState.STATE_PLAYING
        }.map { it.sessionToken }.toSet()
        val nextToken = MediaPlayers.choose(tokens, playing, picked)
        if (picked != null && picked != nextToken) picked = null
        val next = all.firstOrNull { it.sessionToken == nextToken }
        if (next?.sessionToken != controller?.sessionToken) {
            detachController()
            controller = next?.also { it.registerCallback(controllerCallback, handler) }
            lastMetadata = next?.let { runCatching { it.metadata }.getOrNull() }
            lastPlayback = next?.let { runCatching { it.playbackState }.getOrNull() }
        }
        // Offered: the players with something to show (an empty one would
        // hide the card once picked), and the followed one always.
        val withContent = all.filter { session ->
            val metadata = if (session === controller) lastMetadata else runCatching { session.metadata }.getOrNull()
            hasContent(metadata)
        }.map { it.sessionToken }.toSet()
        players = MediaPlayers.offered(tokens, withContent, nextToken).mapNotNull { token ->
            val session = all.firstOrNull { it.sessionToken == token } ?: return@mapNotNull null
            val (label, icon) = app(session.packageName)
            Player(token, session.packageName, label, icon)
        }
        publish()
    }

    private fun hasContent(metadata: MediaMetadata?): Boolean =
        !metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() ||
            !metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).isNullOrBlank() ||
            !metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).isNullOrBlank()

    private fun app(packageName: String): Pair<String, Drawable?> = apps.getOrPut(packageName) {
        val pm = context.packageManager
        val info = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull()
        val label = info?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
            ?.takeIf { it.isNotBlank() } ?: packageName
        label to info?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() }
    }

    private fun detachController() {
        controller?.let { runCatching { it.unregisterCallback(controllerCallback) } }
        controller = null
        lastMetadata = null
        lastPlayback = null
    }

    private var lastMetadata: MediaMetadata? = null
    private var lastPlayback: PlaybackState? = null

    private fun publish() {
        val active = controller
        if (!shown || active == null) {
            state.value = null
            return
        }
        val metadata = lastMetadata
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        // A session with no metadata at all renders as an empty card; skip it.
        if (title.isBlank() && artist.isBlank()) {
            state.value = null
            return
        }
        val art = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        state.value = MediaState(
            title = title,
            artist = artist,
            artwork = art?.let(::artworkFor),
            isPlaying = lastPlayback?.state == PlaybackState.STATE_PLAYING,
            controller = active,
            packageName = active.packageName,
            appIcon = app(active.packageName).second,
            players = players,
            pick = pickPlayer
        )
    }

    // Every callback brings the artwork as a new bitmap, even when the
    // picture is the same, and a new scaled copy would make each state
    // unequal to the last; players that report their state every second
    // would rebuild the feed as often. The same picture keeps its copy.
    private var artFingerprint: Long? = null
    private var artCopy: Bitmap? = null

    private fun artworkFor(source: Bitmap): Bitmap {
        val fingerprint = fingerprint(source)
        artCopy?.let { if (fingerprint == artFingerprint) return it }
        return bounded(source).also {
            artFingerprint = fingerprint
            artCopy = it
        }
    }

    // Size and a sparse sample of pixels: enough to tell album covers apart.
    private fun fingerprint(bitmap: Bitmap): Long {
        var hash = bitmap.width * 31L + bitmap.height
        for (i in 0 until 16) {
            val x = (bitmap.width - 1) * (i % 4) / 3
            val y = (bitmap.height - 1) * (i / 4) / 3
            hash = hash * 31 + runCatching { bitmap.getPixel(x, y) }.getOrDefault(0)
        }
        return hash
    }

    // Session artwork can be full-resolution album art; the card draws it at
    // 56dp, so cap the copy we hold.
    private fun bounded(source: Bitmap): Bitmap {
        val longEdge = maxOf(source.width, source.height)
        if (longEdge <= ART_MAX_PX) return source
        val scale = ART_MAX_PX.toFloat() / longEdge
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    private companion object {
        const val ART_MAX_PX = 256
    }
}
