package com.hypernova.launcher.ui

import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.StyleExtras

// Settings > Modes: switches that change how the whole launcher behaves
// without touching the settings they override, so turning one off puts
// everything back as it was. Each is read where its effect is decided
// (Animations, WallpaperScrollMode, HomePreload), never written into the
// settings themselves.
object LauncherModes {

    fun extras(prefs: LauncherPrefs): StyleExtras = StyleConfig.decode(prefs.styleConfig).extras

    // Low-spec mode: no animations, page effects, wallpaper zoom or
    // wallpaper scrolling, and no making every page ready at start.
    fun lowSpec(prefs: LauncherPrefs): Boolean = extras(prefs).lowSpec

    // Whether a mode holds the launcher still: what Disable animations
    // does, whatever that switch says.
    fun still(prefs: LauncherPrefs): Boolean = lowSpec(prefs)

    // The style settings' text with the extras changed, all else kept.
    fun extrasInto(styleConfig: String, change: (StyleExtras) -> StyleExtras): String {
        val config = StyleConfig.decode(styleConfig)
        return config.copy(extras = change(config.extras)).encode()
    }
}
