package com.supernova.launcher.data

import android.content.ActivityNotFoundException
import android.graphics.Rect
import android.os.Bundle

// Launches an app by the activity it names, or, when the app has since
// switched which of its launcher activities is on (an activity-alias per
// icon), by the one on now: a swipe action, a gesture or a feed card keeps
// the name it was set with. Placed icons are pointed at the new one
// (AppRetargets). Returns the app as launched, for its launch to be counted
// under the activity that opened.
fun AppCatalog.launchFollowing(app: LaunchableApp, sourceBounds: Rect? = null, options: Bundle? = null): LaunchableApp {
    try {
        launch(app, sourceBounds, options)
        return app
    } catch (e: RuntimeException) {
        if (e !is SecurityException && e !is ActivityNotFoundException) throw e
        val now = launchActivity(app.packageName, app.className, app.userSerial)
        if (now == null || now == app.className) throw e
        val moved = app.copy(className = now)
        launch(moved, sourceBounds, options)
        return moved
    }
}
