package com.hypernova.launcher.ui

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.hypernova.launcher.R
import com.hypernova.launcher.data.HiddenAppsLock
import kotlinx.coroutines.launch

// Require unlock to show hidden apps (#117): what shows the hidden apps goes
// through reveal, which asks for the phone's own screen lock first while the
// switch is on. The system's confirm screen (KeyguardManager) does the
// asking, so no permission is needed. One screen of the launcher's makes
// one, before it starts (it registers for the confirm screen's answer).
class HiddenAppsGate(
    private val activity: ComponentActivity,
    private val viewModel: () -> LauncherViewModel
) {
    // What waits for the confirm screen's answer. A screen made again while
    // it is up loses it: the unlock still counts, the user taps again.
    private var pending: (() -> Unit)? = null
    private var onDenied: (() -> Unit)? = null

    private val confirm = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val then = pending
        val denied = onDenied
        pending = null
        onDenied = null
        if (result.resultCode == Activity.RESULT_OK) {
            unlock()
            then?.invoke()
        } else {
            denied?.invoke()
        }
    }

    // Runs `then` once the hidden apps may show: at once while the switch is
    // off, the launcher already unlocked or the phone without a screen lock,
    // otherwise once the screen lock is confirmed. Cancelled, `denied` runs.
    fun reveal(denied: () -> Unit = {}, then: () -> Unit) {
        activity.lifecycleScope.launch {
            val lockOn = viewModel().hiddenAppsLockNow()
            if (!HiddenAppsLock.asks(lockOn, unlocked) { deviceSecure(activity) }) then() else ask(then, denied)
        }
    }

    // Leaving guest mode (#133): always asks for the screen lock, whatever
    // the hidden-apps switch says or an earlier unlock. A phone whose screen
    // lock has gone since has nothing to ask for, and `then` runs at once.
    fun confirm(title: Int, message: Int, denied: () -> Unit = {}, then: () -> Unit) {
        ask(then, denied, title, message)
    }

    // Whether what shows hidden apps may stay up: false once the launcher
    // has been in the background with the switch on (or not read yet).
    // With the switch off, every return home, the screen lock isn't looked up.
    fun mayShow(): Boolean =
        !HiddenAppsLock.asks(viewModel().hiddenAppsLockState.value ?: true, unlocked) { deviceSecure(activity) }

    private fun ask(
        then: () -> Unit,
        denied: () -> Unit,
        title: Int = R.string.show_hidden_apps,
        message: Int = R.string.hidden_apps_unlock_message
    ) {
        val keyguard = activity.getSystemService(KeyguardManager::class.java)
        // Deprecated for BiometricPrompt, which would need a permission
        // (USE_BIOMETRIC) and a library; this screen asks for the PIN,
        // pattern, password or biometrics the phone is set up with.
        @Suppress("DEPRECATION")
        val intent = keyguard?.createConfirmDeviceCredentialIntent(
            activity.getString(title),
            activity.getString(message)
        )
        // Null: no screen lock after all, nothing to ask for.
        if (intent == null) {
            then()
            return
        }
        pending = then
        onDenied = denied
        runCatching { confirm.launch(intent) }.onFailure {
            pending = null
            onDenied = null
            com.hypernova.launcher.Diagnostics.caught("open the screen lock for hidden apps", it)
            Toast.makeText(activity, R.string.hidden_apps_unlock_failed, Toast.LENGTH_SHORT).show()
            denied()
        }
    }

    companion object {
        private val session = HiddenAppsLock.Session()

        // Whether the screen lock was confirmed since the launcher was last
        // in the background.
        val unlocked: Boolean
            get() = synchronized(session) { session.unlocked }

        private fun unlock() = synchronized(session) { session.unlock() }

        // Whether the phone has a screen lock (PIN, pattern or password).
        // A call to the system, made on the main thread too (returning
        // home, a keystroke in search): looked up once while the launcher
        // stays in front (Session.deviceSecure).
        fun deviceSecure(context: Context): Boolean = synchronized(session) {
            session.deviceSecure {
                runCatching { context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure }.getOrNull() == true
            }
        }

        // Follows the launcher's screens, so an unlock ends with the last of
        // them going to the background.
        fun install(app: Application) {
            app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    synchronized(session) { session.started() }
                }
                override fun onActivityStopped(activity: Activity) {
                    synchronized(session) { session.stopped(activity.isChangingConfigurations) }
                }
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            })
        }
    }
}
