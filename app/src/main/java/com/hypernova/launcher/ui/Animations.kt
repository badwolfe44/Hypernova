package com.hypernova.launcher.ui

import android.animation.ValueAnimator
import android.content.pm.ActivityInfo
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.SettingEnumSerializer
import com.hypernova.launcher.ui.theme.StyleConfig

// Master animation switch. Every animation the launcher owns (launch reveal,
// folder/popup transitions, drag fades, page effects, search fade, wallpaper
// zoom) consults this at its site; system-driven animations are unaffected.
// The system's animation setting doesn't: while this switch is on,
// AnimationScale runs the launcher's animators at 1 even with the system's
// scale at 0. The scale check below is the fallback should the platform
// refuse that; an animator at scale 0 only jumps to its end, while
// scroller-driven motion (page flips, smooth scrolls) would play on.
// With Follow the system's animation setting on (#114), AnimationScale
// leaves the system's scale alone instead, and that same check turns the
// launcher's animations off whenever the system's are removed.
object Animations {
    fun enabled(prefs: LauncherPrefs): Boolean = !off(prefs) && ValueAnimator.areAnimatorsEnabled()

    // Disable animations, or a mode that holds the launcher still
    // (LauncherModes.still: Low-spec mode).
    fun off(prefs: LauncherPrefs): Boolean = prefs.disableAnimations || LauncherModes.still(prefs)

    // Whether the launcher obeys the system's animation setting (#114). Kept
    // in the style settings (StyleConfig), as LauncherPrefs has no room for
    // another field; settings and backups from before it read as off.
    fun followsSystem(prefs: LauncherPrefs): Boolean =
        StyleConfig.decode(prefs.styleConfig).followSystemAnimations

    // The style settings' text with the switch set, all else kept.
    fun followSystemInto(styleConfig: String, on: Boolean): String =
        StyleConfig.decode(styleConfig).copy(followSystemAnimations = on).encode()

    // Whether an app opens with the launcher's transition: off with the
    // launcher's animations, and, while it follows the system, with the
    // system's window transitions removed too (their scale at 0), the
    // launcher-side part (Circle's fill, Adaptive icon's lift) included.
    fun launchTransition(prefs: LauncherPrefs): Boolean =
        enabled(prefs) && !(followsSystem(prefs) && AnimationScale.systemTransitionsOff)

    // Duration multiplier for the launcher's own animations; 0 when disabled.
    fun factor(prefs: LauncherPrefs): Float =
        if (!enabled(prefs)) 0f else prefs.animationSpeed.factor

    // Scales a base duration by the animation-speed preference.
    fun duration(prefs: LauncherPrefs, baseMs: Long): Long =
        (baseMs * factor(prefs)).toLong().coerceAtLeast(0L)

    // Whether a jump to another page (home press, page action, desktop
    // previews, a drag's edge flip) or a list's paging scrolls there or lands
    // at once.
    fun scrollPages(prefs: LauncherPrefs): Boolean = enabled(prefs)

    // Whether home page swipes play the chosen scroll effect. Only the
    // launcher's own switch turns it off: the effect follows the finger and
    // the scroller's settle, neither of which the system scale slows, so it
    // plays with the system's animations removed too, unless the launcher
    // follows the system's setting (#114).
    fun pageEffects(prefs: LauncherPrefs): Boolean =
        !off(prefs) && (!followsSystem(prefs) || ValueAnimator.areAnimatorsEnabled())
}

// Playback speed for launcher-owned animations. RELAXED keeps the tuned
// durations; FAST plays them in about half the time. "Disable animations"
// stays the on/off gate.
@kotlinx.serialization.Serializable(with = AnimationSpeed.Names::class)
enum class AnimationSpeed(val factor: Float) {
    RELAXED(1.0f),
    FAST(0.5f);

    // Its name in the store and in a backup, read back leniently. The four
    // speeds before these two map to the nearer one.
    object Names : SettingEnumSerializer<AnimationSpeed>(
        "AnimationSpeed", entries, RELAXED,
        aliases = mapOf("SLOW" to RELAXED, "DEFAULT" to RELAXED, "FASTER" to FAST)
    )

    companion object {
        fun fromName(name: String): AnimationSpeed = Names.parse(name)
    }
}

// App-launch transition styles (launchAnimation pref). LauncherActivity's
// launchWithAnimation plays them; ADAPTIVE_ICON is the default.
@kotlinx.serialization.Serializable(with = LaunchAnimation.Names::class)
enum class LaunchAnimation {
    // Launcher3's own launch, the clip reveal from the icon: the same
    // launch as REVEAL.
    SYSTEM,
    // The icon's color fills the screen from it as a circle, then the app
    // fades in (LaunchPrelude.circle).
    CIRCLE,
    // The icon lifts toward the screen's center and fades, and the system
    // scales the app up out of it (LaunchPrelude.liftIcon). One UI plays
    // that as its own splash, whose centered icon takes over from the
    // lifted one.
    ADAPTIVE_ICON,
    // The clip reveal from the icon (Marshmallow style).
    REVEAL,
    // Lollipop style: the app rises from below the screen.
    SLIDE_UP,
    // The system's scale-up from the icon (Jellybean style).
    ZOOM,
    // Ice Cream Sandwich style: the launcher blinks out, then the app opens.
    BLINK,
    // The app slides in from the right over the sinking launcher.
    SLIDE_LEFT;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<LaunchAnimation>("LaunchAnimation", entries, ADAPTIVE_ICON)

    companion object {
        fun fromName(name: String): LaunchAnimation = Names.parse(name)
    }
}

// How the app drawer arrives (drawerTransition pref). SLIDE_UP is the
// BottomSheetBehavior slide the drawer has always used; ZOOM and FADE park the
// sheet at its open position and animate it in place, so nothing slides; a
// swipe up opens them outright instead of pulling the sheet under the finger.
@kotlinx.serialization.Serializable(with = DrawerTransition.Names::class)
enum class DrawerTransition {
    SLIDE_UP,
    ZOOM,
    FADE;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<DrawerTransition>("DrawerTransition", entries, SLIDE_UP)

    companion object {
        fun fromName(name: String): DrawerTransition = Names.parse(name)
    }
}

// Forced status-bar icon tint (darkStatusIcons pref). AUTO follows the theme
// (light theme = dark icons); WALLPAPER asks the wallpaper whether dark text
// reads on it (ui/WallpaperStatusIcons); LIGHT forces
// APPEARANCE_LIGHT_STATUS_BARS on (dark icons), DARK forces it off (light icons).
@kotlinx.serialization.Serializable(with = StatusBarIcons.Names::class)
enum class StatusBarIcons {
    AUTO,
    WALLPAPER,
    LIGHT,
    DARK;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<StatusBarIcons>("StatusBarIcons", entries, AUTO)

    companion object {
        fun fromName(name: String): StatusBarIcons = Names.parse(name)
    }
}

// Navigation bar button tint (navBarButtons pref): STATUS_BAR uses whatever
// the status bar choice is; the rest mean what StatusBarIcons' do (LIGHT is
// the light-bar appearance, i.e. dark buttons).
@kotlinx.serialization.Serializable(with = NavBarButtons.Names::class)
enum class NavBarButtons {
    STATUS_BAR,
    AUTO,
    WALLPAPER,
    LIGHT,
    DARK;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<NavBarButtons>("NavBarButtons", entries, AUTO)

    companion object {
        fun fromName(name: String): NavBarButtons = Names.parse(name)
    }
}

// Launcher orientation (homeOrientation pref). DEFAULT pins portrait exactly
// like the old homeRotation=false; AUTO_ROTATE follows the sensor; PORTRAIT
// and LANDSCAPE force an axis but allow the 180-degree sensor flip.
enum class HomeOrientation {
    DEFAULT,
    AUTO_ROTATE,
    PORTRAIT,
    LANDSCAPE;

    companion object {
        // "" derives from the legacy homeRotation flag.
        fun fromPrefs(prefs: LauncherPrefs): HomeOrientation =
            entries.firstOrNull { it.name.equals(prefs.homeOrientation, ignoreCase = true) }
                ?: if (prefs.homeRotation) AUTO_ROTATE else DEFAULT

        // The window orientation the launcher asks for. DEFAULT is portrait
        // on a phone and follows the system's auto-rotate on a wide screen,
        // which sits in a stand or a keyboard case as often as in a hand.
        // The forced axes use the sensor variants so the 180-degree flip
        // still works. Auto-rotate turns only the system's way (most phones
        // leave out upside down) unless homeUpsideDown lets it reach all
        // four; FULL_USER still obeys the system's rotation lock.
        fun request(prefs: LauncherPrefs, wide: Boolean): Int = when (fromPrefs(prefs)) {
            DEFAULT ->
                if (wide) {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            AUTO_ROTATE ->
                if (prefs.homeUpsideDown) {
                    ActivityInfo.SCREEN_ORIENTATION_FULL_USER
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
}

// Wallpaper parallax (wallpaperScrollMode pref). REVERSE pans the wallpaper
// against the page swipe direction.
enum class WallpaperScrollMode {
    ON,
    OFF,
    REVERSE;

    companion object {
        private const val ONE_PAGE_OFFSET = 0.5f

        // "" derives from the legacy wallpaperScroll flag.
        // Low-spec mode (LauncherModes) holds the wallpaper still.
        fun fromPrefs(prefs: LauncherPrefs): WallpaperScrollMode = if (LauncherModes.still(prefs)) OFF else stored(prefs)

        // The setting as chosen, whatever a mode holds: what its row shows,
        // greyed while a mode holds it, and what comes back after.
        fun stored(prefs: LauncherPrefs): WallpaperScrollMode =
            entries.firstOrNull { it.name.equals(prefs.wallpaperScrollMode, ignoreCase = true) }
                ?: if (prefs.wallpaperScroll) ON else OFF

        // The scroll position offset() takes, from the pager's position. The
        // infinite-scroll wrap (the last position of a copy sliding onto the
        // next copy's first page, from the add-page slot in edit mode) runs
        // the position back from the last page to the first, so the
        // wallpaper sweeps across in step with the swipe instead of jumping
        // as it lands. Ported from upstream #461.
        fun scrollPosition(realPage: Int, positionOffset: Float, pages: Int, wrapping: Boolean): Float =
            if (wrapping) (pages - 1) * (1f - positionOffset) else realPage + positionOffset
    }

    // Where across the wallpaper (0..1) the screen sits at this scroll
    // position, in pages: a one-page home screen sits in the middle.
    fun offset(scrollPosition: Float, pages: Int): Float {
        val forward = if (pages <= 1) ONE_PAGE_OFFSET else (scrollPosition / (pages - 1)).coerceIn(0f, 1f)
        return if (this == REVERSE) 1f - forward else forward
    }
}
