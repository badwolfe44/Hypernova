package com.hypernova.launcher.ui

import android.content.Intent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager

// Android calls deprecated in newer versions that are still the way to do
// the job on the versions Hypernova runs on (Android 9 up). They are kept
// here, with the reason each stays, so the warnings live in one place
// rather than across the code.
object LegacyApis {

    // Says a one-off message ("Moved", "Page 2 of 3") to TalkBack. Android
    // 16 deprecates it in favour of live regions and pane titles, which suit
    // text that stays on screen, not a word after a drag; it still speaks.
    @Suppress("DEPRECATION")
    fun announce(view: View, text: CharSequence) = view.announceForAccessibility(text)

    // The bars' colours. Android 15 draws every app edge to edge and ignores
    // these; below it they are the only way to colour or clear the bars.
    @Suppress("DEPRECATION")
    fun setStatusBarColor(window: Window, color: Int) {
        window.statusBarColor = color
    }

    @Suppress("DEPRECATION")
    fun setNavigationBarColor(window: Window, color: Int) {
        window.navigationBarColor = color
    }

    // Whether Android 10 to 14 lays a contrast scrim over a clear status bar.
    @Suppress("DEPRECATION")
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.Q)
    fun setStatusBarContrastEnforced(window: Window, enforced: Boolean) {
        window.isStatusBarContrastEnforced = enforced
    }

    // A sheet's window shrinks to stay above the keyboard. Android 11
    // deprecates it in favour of handling the keyboard's insets, which the
    // sheets don't do themselves; it still works.
    @Suppress("DEPRECATION")
    const val ADJUST_RESIZE = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE

    // The name an app gives a shortcut made the old way (the Create shortcut
    // list), which apps still send.
    @Suppress("DEPRECATION")
    const val SHORTCUT_NAME = Intent.EXTRA_SHORTCUT_NAME

    // Shows the keyboard unless the user has hidden it on purpose.
    @Suppress("DEPRECATION")
    const val SHOW_IMPLICIT = InputMethodManager.SHOW_IMPLICIT
}
