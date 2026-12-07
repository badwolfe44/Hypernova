package com.hypernova.launcher.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import com.hypernova.launcher.R
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.FeedTheme

// Pure black (the Pure black switch, pureBlack): for OLED screens, the
// launcher's own dark shades - the drawer, folders, popups and cards, the
// search bar, the settings pages, dialogs and sheets - turn true black while
// the theme is dark. Only the theme's defaults change: a surface the user
// gave a colour keeps it, and the light theme is untouched.
object PureBlack {

    const val BLACK = 0xFF000000.toInt()

    // Whether the shades go black: the switch is on and the theme is dark.
    fun applies(enabled: Boolean, night: Boolean): Boolean = enabled && night

    // A theme shade, or black in its place while Pure black applies. The
    // shade's alpha is kept (none of the theme's shades has one today).
    fun shade(themeShade: Int, active: Boolean): Int =
        if (active) (themeShade and ALPHA) or (BLACK and RGB) else themeShade

    // Whether anything can be dark for the switch to act on: a theme other
    // than Light, or a shown feed held Dark by its own theme while the
    // launcher is Light. The switch is offered only while this holds.
    fun reachable(prefs: LauncherPrefs): Boolean =
        prefs.themeMode != ThemeMode.LIGHT ||
            (prefs.feedEnabled && prefs.feedTheme == FeedTheme.DARK)

    fun isNight(context: Context): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    // For this context's theme: its own dark or light, so a feed held light
    // or dark by its own theme answers for itself.
    fun active(context: Context, prefs: LauncherPrefs): Boolean = applies(prefs.pureBlack, isNight(context))

    // A theme colour resource as this context draws it under Pure black.
    fun color(context: Context, prefs: LauncherPrefs, colorRes: Int): Int =
        shade(context.getColor(colorRes), active(context, prefs))

    // Dialogs, sheets and the time picker read their plate from the theme;
    // this overlay points them at black. Call before setContentView, after
    // any other theme overlay. Returns whether it was applied, which the
    // activity compares to know when to recreate.
    fun applyTo(activity: Activity, prefs: LauncherPrefs): Boolean {
        val on = active(activity, prefs)
        if (on) activity.theme.applyStyle(R.style.ThemeOverlay_Hypernova_PureBlack, true)
        return on
    }

    private const val ALPHA = 0xFF000000.toInt()
    private const val RGB = 0x00FFFFFF
}
