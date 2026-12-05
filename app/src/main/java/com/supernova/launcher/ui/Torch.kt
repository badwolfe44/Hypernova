package com.supernova.launcher.ui

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.view.View

// The flashlight for a quick toggles card. CameraManager.setTorchMode and
// its TorchCallback need no permission (no CAMERA): the camera is never
// opened. One per process: the callback, registered the first time a card
// asks, keeps isOn in step with the system, whoever turned the light on or
// off (this card, Quick Settings, another app), and tells the buttons on
// screen. Main thread only.
object Torch {

    // The camera whose flash is the flashlight: a back one with a flash,
    // else any with one. Null on a phone without a flash. Looked up once.
    private var cameraId: String? = null
    private var probed = false
    private var registered = false

    // Whether the light is on now, as the system last said.
    var isOn: Boolean = false
        private set

    private val listeners = LinkedHashSet<() -> Unit>()

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id != cameraId) return
            isOn = enabled
            notifyListeners()
        }

        // Another app has the camera: the light is off until it lets go.
        override fun onTorchModeUnavailable(id: String) {
            if (id != cameraId) return
            isOn = false
            notifyListeners()
        }
    }

    private fun notifyListeners() {
        listeners.toList().forEach { it() }
    }

    private fun manager(context: Context): CameraManager? =
        context.applicationContext.getSystemService(CameraManager::class.java)

    // Whether this phone has a flashlight: the camera flash feature, and a
    // camera that says it has one.
    fun available(context: Context): Boolean {
        if (!probed) {
            probed = true
            cameraId = if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
                findCamera(context)
            } else {
                null
            }
        }
        val id = cameraId ?: return false
        if (!registered) {
            registered = runCatching {
                manager(context)?.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
            }.isSuccess
        }
        return id.isNotEmpty()
    }

    private fun findCamera(context: Context): String? = runCatching {
        val manager = manager(context) ?: return@runCatching null
        val withFlash = manager.cameraIdList.filter { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        withFlash.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    }.getOrNull()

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
            isOn = turnOn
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
}
