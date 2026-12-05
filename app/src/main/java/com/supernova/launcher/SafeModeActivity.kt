package com.supernova.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.data.AutoBackupEntry
import com.supernova.launcher.data.StoreRecovery
import com.supernova.launcher.data.autoBackupStamp
import com.supernova.launcher.databinding.ActivitySafeModeBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Safe mode (#104), opened in place of the home screen once it has failed to
// start twice in a row (StartGuard). It never loads the layout, which may be
// what fails: an automatic backup goes back in, or the layout is emptied, or
// the home screen gets one more try. Each clears the count and opens it.
class SafeModeActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySafeModeBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySafeModeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Nothing to go back to: the home screen behind this is what failed.
        onBackPressedDispatcher.addCallback(this) { }
        binding.restoreBackup.setOnClickListener { pickBackup() }
        binding.resetLayout.setOnClickListener { confirmReset() }
        binding.continueAnyway.setOnClickListener { openHome() }
    }

    // The automatic backups as Settings lists them: each one's date, then
    // the items and pages it holds, newest first.
    private fun pickBackup() {
        lifecycleScope.launch {
            val backups = appGraph.repository.autoBackupEntries()
            if (isFinishing || isDestroyed) return@launch
            if (backups.isEmpty()) {
                Toast.makeText(this@SafeModeActivity, R.string.no_auto_backups, Toast.LENGTH_LONG).show()
                return@launch
            }
            MaterialAlertDialogBuilder(this@SafeModeActivity)
                .setTitle(R.string.safe_mode_restore)
                .setItems(backups.map(::label).toTypedArray()) { _, which -> restore(backups[which].file) }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun label(entry: AutoBackupEntry): String {
        val stamp = autoBackupStamp(entry.file.name)
        val date = if (stamp != null) {
            java.text.DateFormat.getDateTimeInstance().format(java.util.Date(stamp))
        } else {
            entry.file.name
        }
        val counts = entry.counts ?: return date
        return getString(
            R.string.auto_backup_details,
            date,
            resources.getQuantityString(R.plurals.auto_backup_items, counts.items, counts.items),
            resources.getQuantityString(R.plurals.auto_backup_pages, counts.pages, counts.pages)
        )
    }

    // No snapshot of the layout it replaces: that layout may be what fails
    // to read, and a copy of it would push a good backup out.
    private fun restore(file: File) {
        val graph = appGraph
        perform(R.string.backup_import_failed) { app ->
            StoreRecovery.restoreSnapshot(app, graph.repository, graph.preferences, graph.catalog, file)
                .summary(app.resources)
        }
    }

    private fun confirmReset() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.safe_mode_reset_q)
            .setMessage(R.string.safe_mode_reset_message)
            .setPositiveButton(R.string.safe_mode_reset) { _, _ -> reset() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun reset() {
        val graph = appGraph
        perform(R.string.safe_mode_reset_failed) { app ->
            graph.repository.clearLayout(graph.preferences.snapshot())
            app.getString(R.string.safe_mode_reset_done)
        }
    }

    // One action at a time, off the main thread and seen through if the
    // screen goes meanwhile; on success its message shows and the home
    // screen opens, on failure the buttons come back.
    private fun perform(failed: Int, action: suspend (Context) -> String) {
        if (binding.progress.isVisible) return
        showBusy(true)
        val app = applicationContext
        lifecycleScope.launch {
            val outcome = withContext(NonCancellable + Dispatchers.IO) {
                runLogged("safe mode") { action(app) }
            }
            outcome.onSuccess { message ->
                Toast.makeText(app, message, Toast.LENGTH_LONG).show()
                openHome()
            }.onFailure {
                Toast.makeText(app, app.getString(failed, it.message ?: "unknown"), Toast.LENGTH_LONG).show()
                if (!isDestroyed) showBusy(false)
            }
        }
    }

    private fun showBusy(busy: Boolean) {
        binding.progress.isVisible = busy
        binding.restoreBackup.isEnabled = !busy
        binding.resetLayout.isEnabled = !busy
        binding.continueAnyway.isEnabled = !busy
    }

    // The count starts over, so the home screen gets its two tries again.
    private fun openHome() {
        StartGuard.counter(this).clear()
        applicationContext.startActivity(
            Intent(applicationContext, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    companion object {
        // From the home screen's start, in its place.
        fun open(context: Context) {
            context.startActivity(
                Intent(context, SafeModeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }
}
