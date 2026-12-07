package com.hypernova.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.data.AutoBackupEntry
import com.hypernova.launcher.data.StoreRecovery
import com.hypernova.launcher.data.autoBackupStamp
import com.hypernova.launcher.databinding.ActivitySafeModeBinding
import com.hypernova.launcher.ui.reason
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Safe mode (#104), opened in place of the home screen once it has failed to
// start twice in a row (StartGuard). It never loads the layout, which may be
// what fails: an automatic backup goes back in, or the layout is emptied, or
// the home screen gets one more try. Each clears the count and opens it.
class SafeModeActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySafeModeBinding

    // The action under way, kept past a rotation or a theme change, which
    // recreate this screen while it runs.
    private val work: SafeModeWork by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySafeModeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Nothing to go back to: the home screen behind this is what failed.
        onBackPressedDispatcher.addCallback(this) { }
        binding.restoreBackup.setOnClickListener { pickBackup() }
        binding.resetLayout.setOnClickListener { confirmReset() }
        binding.continueAnyway.setOnClickListener { openHome() }
        // Recreated mid-action: still busy, and this screen sees it through.
        work.running?.let(::await)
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
            graph.repository.clearLayout()
            app.getString(R.string.safe_mode_reset_done)
        }
    }

    // One action at a time, off the main thread and seen through if the
    // screen goes meanwhile. It runs in the screen's view model, so a
    // recreated screen picks up its outcome: on success its message shows
    // and the home screen opens, on failure the buttons come back.
    private fun perform(failed: Int, action: suspend (Context) -> String) {
        if (work.running != null) return
        val app = applicationContext
        val running = SafeModeWork.Running(
            failed,
            work.viewModelScope.async {
                withContext(NonCancellable + Dispatchers.IO) {
                    runLogged("safe mode") { action(app) }
                }
            }
        )
        work.running = running
        await(running)
    }

    // Only the screen showing takes the outcome: a screen torn down while
    // waiting leaves it for the one that replaces it.
    private fun await(running: SafeModeWork.Running) {
        showBusy(true)
        val app = applicationContext
        lifecycleScope.launch {
            val outcome = running.outcome.await()
            work.running = null
            outcome.onSuccess { message ->
                Toast.makeText(app, message, Toast.LENGTH_LONG).show()
                openHome()
            }.onFailure {
                Toast.makeText(app, app.getString(running.failed, it.reason(app)), Toast.LENGTH_LONG).show()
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

// Safe mode's action under way, past the screen being recreated.
internal class SafeModeWork : ViewModel() {
    class Running(val failed: Int, val outcome: Deferred<Result<String>>)

    var running: Running? = null
}
