package com.hypernova.launcher

import android.app.Application
import android.util.Log
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.ui.AnimationScale
import com.hypernova.launcher.ui.Animations
import com.hypernova.launcher.ui.theme.ThemeEngine
import com.hypernova.launcher.ui.theme.ThemeMode
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File

class HypernovaApp : Application() {

    // The app's one set of services (AppGraph); every screen draws from it.
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
        Diagnostics.install(this)
        com.hypernova.launcher.data.StoreRecovery.install(this)
        applyStoredTheme()
        followLauncherAnimations()
        // Require unlock to show hidden apps (#117): an unlock lasts until
        // the launcher goes to the background.
        com.hypernova.launcher.ui.HiddenAppsGate.install(this)
        showChangePreview()
    }

    // Preview mode's notification follows the mode: up while it is on (put
    // back when the process starts again), gone as it ends. Each full day it
    // has run, it comes back once as a reminder that alerts; a process
    // started after a day's mark reminds at once.
    private fun showChangePreview() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main).launch {
            appGraph.changePreview.flow.collectLatest { startedAt ->
                if (startedAt == null) {
                    com.hypernova.launcher.notification.ChangePreviewNotification.cancel(this@HypernovaApp)
                    return@collectLatest
                }
                val days = ((System.currentTimeMillis() - startedAt) / PREVIEW_REMINDER_MS).coerceAtLeast(0)
                com.hypernova.launcher.notification.ChangePreviewNotification.post(this@HypernovaApp, startedAt, reminder = days > 0)
                var next = startedAt + (days + 1) * PREVIEW_REMINDER_MS
                while (true) {
                    kotlinx.coroutines.delay((next - System.currentTimeMillis()).coerceAtLeast(0))
                    com.hypernova.launcher.notification.ChangePreviewNotification.post(this@HypernovaApp, startedAt, reminder = true)
                    next += PREVIEW_REMINDER_MS
                }
            }
        }
    }

    // In the background with memory short: let the icons go (AppCatalog
    // .trimMemory). Short while still in the foreground (Android before 14
    // says so; the gestures' accessibility service keeps the launcher
    // there): the older half goes. Hidden alone (UI_HIDDEN, the user opened
    // an app) keeps them, so going home stays quick.
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= TRIM_MEMORY_BACKGROUND -> graph.catalog.trimMemory(all = true)
            level == TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_RUNNING_CRITICAL ->
                graph.catalog.trimMemory(all = false)
        }
    }

    // The launcher's animations follow its own switch, whatever the
    // system's animation setting, unless Follow the system's animation
    // setting (#114) says otherwise (ui/AnimationScale).
    private fun followLauncherAnimations() {
        AnimationScale.install(this)
        MainScope().launch {
            graph.preferences.flow.map { !Animations.off(it) to Animations.followsSystem(it) }.distinctUntilChanged()
                .collect { (on, followsSystem) -> AnimationScale.setLauncherAnimations(on, followsSystem) }
        }
    }

    // Night mode must be set before the first activity inflates anything, so
    // this one preference read is deliberately synchronous.
    private fun applyStoredTheme() {
        runLogged("apply stored theme") {
            val preferences = graph.preferences
            val prefs = runBlocking {
                // Before the first snapshot, so the launcher's first frame is
                // already on the grid this screen deserves.
                preferences.applyDeviceProfileOnce(DeviceProfile.forDevice(this@HypernovaApp))
                // An unreadable store came back empty: the newest automatic
                // backup goes in before anything reads the settings.
                com.hypernova.launcher.data.StoreRecovery.recover(
                    this@HypernovaApp, graph.repository, preferences, graph.catalog
                )
                preferences.snapshot()
            }
            ThemeEngine.applyMode(this@HypernovaApp, prefs)
        }
    }

    private fun installCrashHandler() {
        val fallback = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                crashLog(this@HypernovaApp).appendText(
                    "\n$CRASH_ENTRY${java.time.Instant.now()} ===\n" +
                        "Version: ${versionLabel(this@HypernovaApp)}\n" +
                        "Thread: ${thread.name}\n" +
                        Log.getStackTraceString(throwable) +
                        "\n"
                )
            }
            fallback?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        // Preview mode reminds once a day while it runs.
        private const val PREVIEW_REMINDER_MS = 24L * 60 * 60 * 1000

        // Every entry opens with this marker, so a count of lines starting
        // with it is the number of crashes on record.
        const val CRASH_ENTRY = "=== "

        // Settings > About shares it: without a crash reporter, it is the
        // only way a tester's stack traces get back to the developer.
        fun crashLog(context: android.content.Context): File =
            File(context.filesDir, "hypernova_crash.log")

        fun crashCount(context: android.content.Context): Int = runCatching {
            crashLog(context).takeIf { it.exists() }
                ?.useLines { lines -> lines.count { it.startsWith(CRASH_ENTRY) } }
        }.getOrNull() ?: 0

        // "0.1 (1)": versionName and versionCode, as About shows them.
        fun versionLabel(context: android.content.Context): String? = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)})"
        }.getOrNull()
    }
}
