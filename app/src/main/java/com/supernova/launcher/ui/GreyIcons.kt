package com.supernova.launcher.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.theme.DayWindow
import com.supernova.launcher.ui.theme.StyleConfig

// Greyscale icons (#121): every icon the launcher draws (home, dock,
// folders, the drawer, search) in shades of grey, for a calmer phone, all
// the time or only during set hours. The wallpaper, widgets and labels keep
// their colours. The grey is a colour filter laid over the icon as it is
// drawn (PausedIconDrawable), so the rendered icons in the cache are the
// same either way and nothing is rendered again; turning it on or off, or
// an hour boundary passing, only rebinds the icons (LauncherViewModel bumps
// the icon generation).
//
// Kept in the style settings (StyleConfig), as LauncherPrefs has no room
// for another field; settings and backups from before it read as off.
object GreyIcons {

    // The setting as stored: the switch, whether it holds only during set
    // hours, and those hours in minutes since midnight.
    data class Setting(
        val on: Boolean = false,
        val timed: Boolean = false,
        val start: Int = StyleConfig.GREY_START,
        val end: Int = StyleConfig.GREY_END
    ) {
        // Whether icons are grey at this minute of the day.
        fun activeAt(minute: Int): Boolean = on && (!timed || DayWindow.contains(minute, start, end))

        // How long until that can next change (an hour boundary), or null
        // when it can't: off, or on all day.
        fun untilChangeMs(minute: Int, second: Int): Long? =
            if (on && timed) DayWindow.untilNextEdgeMs(minute, second, start, end) else null
    }

    fun setting(styleConfig: String): Setting = StyleConfig.decode(styleConfig).let {
        Setting(
            it.greyIcons, it.greyIconsTimed,
            it.greyIconsStart.coerceIn(0, LAST_MINUTE), it.greyIconsEnd.coerceIn(0, LAST_MINUTE)
        )
    }

    fun setting(prefs: LauncherPrefs): Setting = setting(prefs.styleConfig)

    // The style settings' text with the switch set, all else kept.
    fun into(styleConfig: String, on: Boolean): String =
        StyleConfig.decode(styleConfig).copy(greyIcons = on).encode()

    // With "only during set hours" set, all else kept.
    fun timedInto(styleConfig: String, timed: Boolean): String =
        StyleConfig.decode(styleConfig).copy(greyIconsTimed = timed).encode()

    // With the hours set, all else kept.
    fun hoursInto(styleConfig: String, start: Int, end: Int): String =
        StyleConfig.decode(styleConfig).copy(
            greyIconsStart = start.coerceIn(0, LAST_MINUTE), greyIconsEnd = end.coerceIn(0, LAST_MINUTE)
        ).encode()

    // Whether binds draw icons grey now; set on the main thread by the view
    // model as the setting or the hour changes, before it asks for the
    // icons to be bound again.
    @Volatile
    var shown: Boolean = false

    // An icon as a bind shows it: grey while Greyscale icons is on.
    fun of(icon: Drawable?): Drawable? =
        if (icon == null || !shown || icon is PausedIconDrawable) icon else PausedIconDrawable(icon, filter)

    // A work app's or a placeholder's icon is greyed already (PausedIcon),
    // and lifted toward white too: that look wins.
    fun of(icon: Drawable?, paused: Boolean): Drawable? = if (paused) PausedIcon.of(icon, true) else of(icon)

    private val filter by lazy { ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }

    private const val LAST_MINUTE = 1439
}
