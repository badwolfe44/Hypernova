package com.hypernova.launcher.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.view.View
import androidx.appcompat.content.res.AppCompatResources
import com.hypernova.launcher.R
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.SettingEnumSerializer

// Icons' Press effect: what an app or folder icon does under the finger, on
// the home screen, the dock, the drawer and in folders. RIPPLE is the
// grey ripple icons always had; SHRINK presses the icon picture in a
// little, its label staying put; NONE shows nothing. None of them holds the
// launch back: the app starts on the lift, as it always did. Kept in the
// style settings' extras (StyleExtras.pressEffect); missing = RIPPLE.
@kotlinx.serialization.Serializable(with = PressEffect.Names::class)
enum class PressEffect {
    RIPPLE,
    SHRINK,
    NONE;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<PressEffect>("PressEffect", entries, RIPPLE)
}

object IconPress {

    // How far SHRINK presses the icon in, and how long it takes to.
    const val SHRINK_SCALE = 0.88f
    private const val DOWN_MS = 90L
    private const val UP_MS = 160L

    // E-ink mode draws no press: a ripple is a smear on e-paper.
    fun of(prefs: LauncherPrefs): PressEffect =
        if (LauncherModes.eink(prefs)) PressEffect.NONE else LauncherModes.extras(prefs).pressEffect

    // Sets [item]'s press effect; [icon] is its picture, which SHRINK
    // scales. The picture takes its pressed state from the item, which
    // passes it down to children that are not clickable themselves.
    fun apply(item: View, icon: View, prefs: LauncherPrefs?) {
        val effect = prefs?.let { of(it) } ?: PressEffect.RIPPLE
        item.foreground = if (effect == PressEffect.RIPPLE) {
            item.foreground ?: AppCompatResources.getDrawable(item.context, R.drawable.ripple_icon)
        } else {
            null
        }
        icon.stateListAnimator = if (effect == PressEffect.SHRINK && prefs != null) shrink(prefs) else null
        if (effect != PressEffect.SHRINK) {
            icon.scaleX = 1f
            icon.scaleY = 1f
        }
    }

    private fun shrink(prefs: LauncherPrefs): StateListAnimator = StateListAnimator().apply {
        addState(intArrayOf(android.R.attr.state_pressed), scaleTo(SHRINK_SCALE, Animations.duration(prefs, DOWN_MS)))
        addState(intArrayOf(), scaleTo(1f, Animations.duration(prefs, UP_MS)))
    }

    private fun scaleTo(scale: Float, ms: Long) = AnimatorSet().apply {
        playTogether(
            ObjectAnimator.ofFloat(null, View.SCALE_X, scale),
            ObjectAnimator.ofFloat(null, View.SCALE_Y, scale)
        )
        duration = ms
    }
}
