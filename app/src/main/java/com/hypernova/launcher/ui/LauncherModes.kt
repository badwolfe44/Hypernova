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

    // E-ink mode, for e-paper screens, which redraw slowly and in greys: no
    // animations, page effects or wallpaper motion (as Low-spec mode); the
    // light theme; every panel white and solid with black text (EinkLook),
    // the wallpaper under a white home screen; black labels with no shadow;
    // icons in grey; no press ripple; dark bar icons.
    fun eink(prefs: LauncherPrefs): Boolean = extras(prefs).eink

    // Easy mode, for anyone who finds the phone fiddly: icons a quarter
    // bigger everywhere (home, dock, drawer, folders), labels large, bold
    // and shadowed, and the layout locked so nothing is dragged away by
    // mistake. Drawn over the settings, never written into them.
    fun easy(prefs: LauncherPrefs): Boolean = extras(prefs).easy

    // An icon size setting as drawn: a quarter bigger in Easy mode, up to
    // the largest the slider offers.
    fun iconScale(prefs: LauncherPrefs, scale: Float): Float =
        if (easy(prefs)) (scale * EASY_ICONS).coerceAtMost(EASY_ICONS_MAX) else scale

    // A label size as drawn: Easy mode's at least.
    fun labelSize(prefs: LauncherPrefs, size: Int): Int = if (easy(prefs)) maxOf(size, EASY_LABEL_SP) else size

    // Whether the layout is locked: Lock layout, or Easy mode.
    fun locked(prefs: LauncherPrefs): Boolean = prefs.desktopLocked || easy(prefs)

    private const val EASY_ICONS = 1.25f
    private const val EASY_ICONS_MAX = 2f
    const val EASY_LABEL_SP = 16

    // Whether a mode holds the launcher still: what Disable animations
    // does, whatever that switch says.
    fun still(prefs: LauncherPrefs): Boolean = lowSpec(prefs) || eink(prefs)

    // The mode holding the launcher still, for the reason a row is greyed.
    fun stillReason(prefs: LauncherPrefs): Int? = when {
        lowSpec(prefs) -> com.hypernova.launcher.R.string.needs_low_spec_off
        eink(prefs) -> com.hypernova.launcher.R.string.needs_eink_off
        else -> null
    }

    // The style settings' text with the extras changed, all else kept.
    fun extrasInto(styleConfig: String, change: (StyleExtras) -> StyleExtras): String {
        val config = StyleConfig.decode(styleConfig)
        return config.copy(extras = change(config.extras)).encode()
    }
}
