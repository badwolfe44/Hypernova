package com.hypernova.launcher.ui

import android.content.Context
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R

// Remove missing apps (#103): every placeholder icon - an app or shortcut
// whose app is not installed here - goes at once, after a confirmation and
// an automatic backup. Offered in a placeholder's long-press menu and on
// the Backup settings page.
object MissingApps {

    fun confirmRemove(context: Context, viewModel: LauncherViewModel) {
        val count = viewModel.placeholderCount()
        if (count == 0) {
            Toast.makeText(context, R.string.remove_missing_apps_none_toast, Toast.LENGTH_SHORT).show()
            return
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.remove_missing_apps)
            .setMessage(context.resources.getQuantityString(R.plurals.remove_missing_apps_message, count, count))
            .setPositiveButton(R.string.remove) { _, _ -> viewModel.removePlaceholders() }
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
    }
}
