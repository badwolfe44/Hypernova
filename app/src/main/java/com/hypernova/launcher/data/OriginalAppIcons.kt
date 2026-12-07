package com.hypernova.launcher.data

import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.hypernova.launcher.ui.theme.StyleConfig

// Apps' original icons (#41, Settings > Icons & labels > Icons): some phone
// skins (Samsung's One UI, Xiaomi's MIUI and HyperOS) hand a launcher each
// app's icon with a plate or squircle of their own behind it. With this on,
// the app's icon resource is read straight from its own package, at the
// launcher's icon density, the way LegacyAppIcons reads its raw files; any
// failure keeps the icon the system gave. Off by default: the system's icon,
// as it always was.
//
// Only the app's own icon changes (AppCatalog.appOwnIcon, and for an app
// with nothing to launch AppCatalog.unlaunchableAppIcon), so everything
// that already came before it still does: an icon edit (a picked picture,
// pack icon or Original/Themed variant) first, then the icon pack's own
// icon, then the themed look, and only then the app's own icon, on the
// pack's plate if it has one. Within the app's own icon, a date icon
// (DynamicAppIcons) comes first, then this original one (or the system's),
// and Older app icons may still swap an adaptive one for its older bitmap.
//
// Kept in the style settings (StyleConfig.originalIcons), as LauncherPrefs
// has no room for another field; settings and backups from before it read
// as off.
class OriginalAppIcons(private val pm: PackageManager, private val density: Int) {

    // The app's own icon in place of `system`, or `system` when there is
    // none to read.
    fun iconFor(info: LauncherActivityInfo, system: Drawable): Drawable =
        pick(enabled = true, launcherIconResource(pm, info), system) { id ->
            pm.getResourcesForApplication(info.applicationInfo).getDrawableForDensity(id, density, null)
        }

    // The same for an app with nothing to launch (a widget-only package in
    // the widget sheet, AppCatalog.appIconFor): its application icon read
    // from its own package, or `system` when there is none to read.
    fun iconFor(app: ApplicationInfo, system: Drawable): Drawable =
        pick(enabled = true, app.icon, system) { id ->
            pm.getResourcesForApplication(app).getDrawableForDensity(id, density, null)
        }

    companion object {
        // The icon to show: the one read from the app's resource `id` while
        // the switch is on and it reads, else the system's. A missing
        // resource (0), a load that fails or one that gives nothing all
        // keep the system's.
        fun <T : Any> pick(enabled: Boolean, id: Int, system: T, load: (Int) -> T?): T =
            if (!enabled || id == 0) system else runCatching { load(id) }.getOrNull() ?: system

        fun enabled(styleConfig: String): Boolean = StyleConfig.decode(styleConfig).originalIcons

        fun enabled(prefs: LauncherPrefs): Boolean = enabled(prefs.styleConfig)

        // The style settings' text with the switch set, all else kept.
        fun into(styleConfig: String, on: Boolean): String =
            StyleConfig.decode(styleConfig).copy(originalIcons = on).encode()
    }
}
