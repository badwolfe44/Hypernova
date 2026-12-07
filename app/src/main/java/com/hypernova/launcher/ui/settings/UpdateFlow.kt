package com.hypernova.launcher.ui.settings

import android.content.ActivityNotFoundException
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.hypernova.launcher.R
import com.hypernova.launcher.data.AvailableUpdate
import com.hypernova.launcher.data.UpdateOutcome
import com.hypernova.launcher.data.UpdateProblem
import com.hypernova.launcher.data.UpdateRejected
import com.hypernova.launcher.data.UpdateRelease
import com.hypernova.launcher.data.Updater
import com.hypernova.launcher.notification.UpdateNotification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

// About's Update row: an update found shows its notes and offers to install
// it; otherwise the row checks at once. Installing downloads the APK with a
// progress bar, has Updater check it, and hands it to Android's installer.
class UpdateFlow(
    private val activity: AppCompatActivity,
    private val updater: Updater
) {
    fun open() {
        val found = updater.current().available
        if (found != null) {
            show(found)
            return
        }
        Toast.makeText(activity, R.string.update_checking, Toast.LENGTH_SHORT).show()
        updater.checkNow { state ->
            if (activity.isFinishing || activity.isDestroyed) return@checkNow
            val update = state.available
            when {
                update != null -> show(update)
                state.outcome == UpdateOutcome.FAILED -> Toast.makeText(
                    activity,
                    activity.getString(R.string.update_check_failed, state.error),
                    Toast.LENGTH_LONG
                ).show()
                else -> Toast.makeText(activity, R.string.update_up_to_date, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun show(update: AvailableUpdate) {
        val notes = UpdateRelease.plainNotes(update.notes).take(MAX_NOTES)
            .ifEmpty { activity.getString(R.string.update_dialog_no_notes) }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.update_dialog_title, update.version))
            .setMessage(notes)
            .setPositiveButton(R.string.update_install) { _, _ -> install(update) }
            .setNegativeButton(R.string.update_later, null)
        if (update.pageUrl.isNotEmpty()) {
            dialog.setNeutralButton(R.string.update_release_page) { _, _ -> AboutLinks.open(activity, update.pageUrl) }
        }
        dialog.show()
    }

    private fun install(update: AvailableUpdate) {
        val bar = LinearProgressIndicator(activity).apply { isIndeterminate = true }
        val frame = FrameLayout(activity).apply {
            val pad = (PADDING_DP * activity.resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(bar)
        }
        val progress = MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.update_downloading, update.version))
            .setView(frame)
            .setCancelable(false)
            .show()
        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    updater.download(update) { done, total ->
                        if (total > 0) {
                            val percent = (done * PERCENT / total).toInt()
                            bar.post {
                                if (bar.isIndeterminate) bar.isIndeterminate = false
                                bar.setProgressCompat(percent, true)
                            }
                        }
                    }
                }
            }
            progress.dismiss()
            result.onSuccess { apk ->
                UpdateNotification.cancel(activity)
                try {
                    activity.startActivity(updater.installIntent(apk))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(activity, R.string.update_installer_failed, Toast.LENGTH_LONG).show()
                }
            }.onFailure { failure -> explain(failure) }
        }
    }

    private fun explain(failure: Throwable) {
        val message = when (failure) {
            is UpdateRejected -> activity.getString(
                when (failure.problem) {
                    UpdateProblem.NOT_AN_APP -> R.string.update_rejected_not_app
                    UpdateProblem.WRONG_APP -> R.string.update_rejected_wrong_app
                    UpdateProblem.NOT_NEWER -> R.string.update_rejected_not_newer
                    UpdateProblem.WRONG_SIGNATURE -> R.string.update_rejected_signature
                }
            )
            is java.net.UnknownHostException -> activity.getString(R.string.update_download_failed, "no connection")
            is IOException -> activity.getString(
                R.string.update_download_failed,
                failure.message ?: failure.javaClass.simpleName
            )
            else -> {
                com.hypernova.launcher.Diagnostics.caught("update download", failure)
                activity.getString(R.string.update_download_failed, failure.javaClass.simpleName)
            }
        }
        MaterialAlertDialogBuilder(activity)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private companion object {
        const val MAX_NOTES = 4000
        const val PADDING_DP = 24
        const val PERCENT = 100
    }
}
