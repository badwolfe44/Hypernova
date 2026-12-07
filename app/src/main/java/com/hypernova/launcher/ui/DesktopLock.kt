package com.hypernova.launcher.ui

import android.content.Context
import android.widget.Toast
import com.hypernova.launcher.R

// Lock layout: nothing on the home screen is added, moved, removed or
// re-paged, by drag or by tap, and its wallpaper is not changed from the edit
// panel either. Every path that would change it asks here first, so a refusal
// always says why rather than doing nothing.
object DesktopLock {

    // True, with the "locked" message, when the layout is locked.
    fun refused(context: Context, viewModel: LauncherViewModel): Boolean {
        val prefs = viewModel.state.value.prefs
        if (!LauncherModes.locked(prefs)) return false
        // Easy mode locks it too, and says so where Lock layout is off.
        val why = if (prefs.desktopLocked) R.string.desktop_locked_toast else R.string.easy_mode_locked_toast
        Toast.makeText(context, why, Toast.LENGTH_SHORT).show()
        return true
    }
}
