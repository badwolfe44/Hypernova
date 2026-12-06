package com.supernova.launcher.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.ViewGroup
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.DialogLaunchPauseBinding
import com.supernova.launcher.ui.theme.StyleConfig

// Pause before opening (#123): for the apps the user picks (Settings > App
// drawer > Pause before opening, or the app's Edit sheet), opening one from
// the launcher - home, dock, folder, drawer, search, a gesture - first shows
// a short full-screen pause: a calm countdown, how often the app was opened
// from the launcher today, and Not now (back home) or Open anyway, which
// only works once the countdown is over. An app opened by another app or a
// notification never goes through the launcher, so it opens as it always
// did.
//
// The picks are each app's own (AppOverride.pauseBeforeOpening), so they go
// in backups with the rest of the app's edit. The pause length is kept in
// the style settings (StyleConfig.pauseSeconds), as LauncherPrefs has no
// room for another field; settings and backups from before it read as 5
// seconds. Today's opens are the launcher's own count (DailyLaunches): no
// usage-stats permission.
object LaunchPause {

    const val MIN_SECONDS = 3
    const val MAX_SECONDS = 30

    fun seconds(styleConfig: String): Int =
        StyleConfig.decode(styleConfig).pauseSeconds.coerceIn(MIN_SECONDS, MAX_SECONDS)

    fun seconds(prefs: LauncherPrefs): Int = seconds(prefs.styleConfig)

    // The name the pause shows: the user's rename, else the app's label, else
    // the catalogue's (a gesture's or swipe's app carries no label of its
    // own, and "A moment before " read as a blank).
    fun title(customLabel: String?, label: String, catalogLabel: () -> String): String =
        customLabel ?: label.ifBlank(catalogLabel)

    // The style settings' text with the length set, all else kept.
    fun into(styleConfig: String, seconds: Int): String =
        StyleConfig.decode(styleConfig).copy(pauseSeconds = seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)).encode()

    // The whole seconds still to wait, `elapsedMs` into a pause of `total`
    // seconds: the number shown, 0 once Open anyway works.
    fun remaining(total: Int, elapsedMs: Long): Int {
        val left = total * MS_PER_SECOND - elapsedMs.coerceAtLeast(0L)
        return if (left <= 0L) 0 else ((left + MS_PER_SECOND - 1) / MS_PER_SECOND).toInt()
    }

    // How long until the number shown next changes.
    fun untilNextTickMs(total: Int, elapsedMs: Long): Long {
        val left = total * MS_PER_SECOND - elapsedMs.coerceAtLeast(0L)
        if (left <= 0L) return 0L
        val part = left % MS_PER_SECOND
        return if (part == 0L) MS_PER_SECOND else part
    }

    private const val MS_PER_SECOND = 1000L

    // The pause itself, over `activity`. Not now and Back run onNotNow; a
    // Home press takes it down as it does the launcher's other dialogs
    // (OpenDialogs) and goes home by itself. None of them opens the app.
    // showCount fills in today's opens once read: null leaves the line out.
    class Screen(
        private val activity: Activity,
        private val label: String,
        icon: Drawable?,
        private val seconds: Int,
        private val onOpen: () -> Unit,
        private val onNotNow: () -> Unit
    ) {
        private val binding = DialogLaunchPauseBinding.inflate(LayoutInflater.from(activity))
        private val dialog = Dialog(activity, R.style.Theme_Supernova_LaunchPause)
        private var startedAt = 0L
        private val tick = Runnable { render() }

        val isShowing: Boolean get() = dialog.isShowing

        init {
            binding.pauseIcon.setImageDrawable(icon)
            binding.pauseTitle.text = activity.getString(R.string.launch_pause_title, label)
            dialog.setContentView(binding.root)
            dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            binding.pauseOpen.setOnClickListener {
                if (remainingNow() > 0) return@setOnClickListener
                dialog.dismiss()
                onOpen()
            }
            binding.pauseNotNow.setOnClickListener { dialog.cancel() }
            dialog.setOnCancelListener { onNotNow() }
            dialog.setOnDismissListener { binding.root.removeCallbacks(tick) }
        }

        fun show() {
            startedAt = android.os.SystemClock.elapsedRealtime()
            dialog.show()
            OpenDialogs.track(dialog)
            render()
        }

        // Taken down with its screen (the activity going): nothing opens and
        // nothing is closed behind it.
        fun close() {
            if (dialog.isShowing) dialog.dismiss()
            binding.root.removeCallbacks(tick)
        }

        // Today's opens, before this one.
        fun showCount(count: Int?) {
            if (count == null) return
            binding.pauseCount.text = if (count == 0) {
                activity.getString(R.string.launch_pause_count_none, label)
            } else {
                activity.resources.getQuantityString(R.plurals.launch_pause_count, count, label, count)
            }
            binding.pauseCount.visibility = android.view.View.VISIBLE
        }

        private fun elapsed(): Long = android.os.SystemClock.elapsedRealtime() - startedAt

        private fun remainingNow(): Int = remaining(seconds, elapsed())

        private fun render() {
            if (!dialog.isShowing) return
            val left = remainingNow()
            binding.pauseOpen.isEnabled = left == 0
            // The number alone, read out as seconds; it goes once Open
            // anyway works, the space kept so nothing jumps.
            if (left > 0) {
                binding.pauseCountdown.text = java.text.NumberFormat.getIntegerInstance().format(left)
                binding.pauseCountdown.contentDescription =
                    activity.resources.getQuantityString(R.plurals.launch_pause_seconds, left, left)
                binding.root.postDelayed(tick, untilNextTickMs(seconds, elapsed()))
            } else {
                binding.pauseCountdown.visibility = android.view.View.INVISIBLE
            }
        }
    }
}
