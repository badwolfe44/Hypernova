package com.hypernova.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.hypernova.launcher.R
import com.hypernova.launcher.data.LauncherPrefs

// What an icon does when its swipe up or down fires: the whole icon, label
// and shadow with it, moves 8dp the way the finger went, the action runs as
// it gets there, and the icon settles back. It doesn't follow the finger;
// the nudge is the feedback. Ported from upstream #455.
object IconSwipeNudge {
    const val OFFSET_DP = 8f
    const val OUT_MS = 125L
    const val BACK_MS = 100L

    // Up is toward the top of the screen. Only ever vertical, so the same
    // either way round in a right-to-left layout.
    fun offsetPx(density: Float, up: Boolean): Float = OFFSET_DP * density * if (up) -1f else 1f

    // Runs its action the first time it is called and never again: the
    // out leg's end, the whole nudge's end and a nudge cut short by the
    // next swipe all call it.
    class Once(private val action: () -> Unit) {
        private var ran = false

        fun run() {
            if (ran) return
            ran = true
            action()
        }
    }

    // Plays the nudge on `view` and runs `then` once, as the out leg ends,
    // or with `atRest` once the icon is back: a folder opening from the icon
    // places itself by where the icon is on screen. With the launcher's
    // animations off (Disable animations, or the system's removed while the
    // launcher follows them), or the view gone from the window, `then` runs
    // at once. The icon returns to the translation it had, which the reorder
    // preview may have set.
    fun play(view: View, up: Boolean, prefs: LauncherPrefs, atRest: Boolean = false, then: () -> Unit) {
        // A swipe still nudging from the last flick finishes first, its own
        // action included.
        (view.getTag(R.id.tag_swipe_nudge) as? Animator)?.end()
        if (!Animations.enabled(prefs) || !view.isAttachedToWindow) {
            then()
            return
        }
        val once = Once(then)
        val base = view.translationY
        val nudged = base + offsetPx(view.resources.displayMetrics.density, up)
        val out = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, base, nudged)
            .setDuration(Animations.duration(prefs, OUT_MS))
        out.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (!atRest) once.run()
            }
        })
        val back = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, nudged, base)
            .setDuration(Animations.duration(prefs, BACK_MS))
        val set = AnimatorSet()
        set.play(out).before(back)
        set.interpolator = DecelerateInterpolator()
        set.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                view.translationY = base
                if (view.getTag(R.id.tag_swipe_nudge) === set) view.setTag(R.id.tag_swipe_nudge, null)
                once.run()
            }
        })
        view.setTag(R.id.tag_swipe_nudge, set)
        set.start()
    }
}
