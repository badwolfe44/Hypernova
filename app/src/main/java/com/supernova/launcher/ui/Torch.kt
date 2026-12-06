package com.supernova.launcher.ui

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import java.util.concurrent.Executors

// The flashlight for a quick toggles card. CameraManager.setTorchMode and
// its TorchCallback need no permission (no CAMERA): the camera is never
// opened. One per process: the callback, registered once the flash is
// found, keeps isOn in step with the system, whoever turned the light on or
// off (this card, Quick Settings, another app), and tells the buttons on
// screen. Called on the main thread; the lookup itself runs on a thread of
// its own (it talks to the camera service, a call or two per camera), and
// its answer comes back on the main thread.
object Torch {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "torch-probe").apply { isDaemon = true }
    }

    // The camera whose flash is the flashlight: a back one with a flash,
    // else any with one. Null on a phone without a flash, or until known.
    private var cameraId: String? = null

    // Whether the lookup has a firm answer. One that failed (the camera
    // service not up yet, the camera blocked for the moment) has none: it
    // is tried again when next asked, no sooner than RETRY_MS after.
    private var known = false
    private var probing = false
    private var failedAt = 0L
    private val waiting = ArrayList<() -> Unit>()

    // Each camera's light as the system last said, by camera id.
    private val lights = HashMap<String, Boolean>()

    // Whether the light is on now, as the system last said.
    val isOn: Boolean
        get() = cameraId?.let { lights[it] } == true

    private val listeners = LinkedHashSet<() -> Unit>()

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            lights[id] = enabled
            if (id == cameraId) notifyListeners()
        }

        // Another app has the camera: the light is off until it lets go.
        override fun onTorchModeUnavailable(id: String) {
            lights[id] = false
            if (id == cameraId) notifyListeners()
        }
    }

    private fun notifyListeners() {
        listeners.toList().forEach { it() }
    }

    private fun manager(context: Context): CameraManager? =
        context.applicationContext.getSystemService(CameraManager::class.java)

    // Whether this phone has a flashlight: the camera flash feature, and a
    // camera that says it has one. False until the lookup has answered; the
    // first ask starts it (whenKnown hears when it is done).
    fun available(context: Context): Boolean {
        if (!known) probe(context)
        return cameraId != null
    }

    // The answer when there is one; else null, and the lookup started.
    fun availableIfKnown(context: Context): Boolean? {
        if (!known) probe(context)
        return if (known) cameraId != null else null
    }

    // Calls onKnown on the main thread once the lookup now running (or
    // started here) is done, whatever it found. Never when the answer was
    // already known, or a lookup failed a moment ago and none may start.
    fun whenKnown(context: Context, onKnown: () -> Unit) {
        if (known) return
        if (probe(context)) waiting.add(onKnown)
    }

    // Starts the lookup unless one is running or one failed a moment ago.
    // True while one is running.
    private fun probe(context: Context): Boolean {
        if (probing) return true
        if (failedAt != 0L && SystemClock.elapsedRealtime() - failedAt < RETRY_MS) return false
        probing = true
        val app = context.applicationContext
        executor.execute {
            val found = findCamera(app)
            mainHandler.post {
                probing = false
                when (found) {
                    is Found.Camera -> {
                        cameraId = found.id
                        known = true
                    }
                    Found.None -> known = true
                    Found.Failed -> failedAt = SystemClock.elapsedRealtime()
                }
                val calls = waiting.toList()
                waiting.clear()
                calls.forEach { it() }
                if (found is Found.Camera) notifyListeners()
            }
        }
        return true
    }

    private sealed interface Found {
        data class Camera(val id: String) : Found

        // No flash on this phone: a firm answer.
        data object None : Found

        // No answer for now: asked again later.
        data object Failed : Found
    }

    // On the lookup's thread. The callback is registered here, before the
    // answer is posted, so the light's state is in from the start.
    private fun findCamera(context: Context): Found = runCatching {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) return Found.None
        val manager = manager(context) ?: return Found.Failed
        val ids = manager.cameraIdList
        // The phone says it has a flash, yet lists no camera: the service
        // isn't ready, or the camera is blocked for now.
        if (ids.isEmpty()) return Found.Failed
        val withFlash = ids.mapNotNull { id ->
            val traits = manager.getCameraCharacteristics(id)
            if (traits.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
                id to traits.get(CameraCharacteristics.LENS_FACING)
            } else {
                null
            }
        }
        val id = (withFlash.firstOrNull { it.second == CameraCharacteristics.LENS_FACING_BACK } ?: withFlash.firstOrNull())
            ?.first ?: return Found.None
        manager.registerTorchCallback(callback, mainHandler)
        Found.Camera(id)
    }.getOrElse { Found.Failed }

    // Turn the light on or off. False when it can't be (the camera is in
    // use, or there is no flash); the button stays as it was.
    fun toggle(context: Context): Boolean {
        if (!available(context)) return false
        val id = cameraId ?: return false
        val turnOn = !isOn
        val done = runCatching { manager(context)?.setTorchMode(id, turnOn) }.isSuccess
        // The callback says so as well; this keeps the button right should
        // it come late.
        if (done && isOn != turnOn) {
            lights[id] = turnOn
            notifyListeners()
        }
        return done
    }

    // Calls onChange whenever the light goes on or off, while view is on
    // screen: a card's button follows the light without holding on to it
    // once it is gone.
    fun watch(view: View, onChange: () -> Unit) {
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                listeners.add(onChange)
                onChange()
            }

            override fun onViewDetachedFromWindow(v: View) {
                listeners.remove(onChange)
            }
        })
        if (view.isAttachedToWindow) listeners.add(onChange)
    }

    // How long after a failed lookup the next may start.
    private const val RETRY_MS = 30_000L
}
