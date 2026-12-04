package com.supernova.launcher.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.Build
import android.util.SparseIntArray
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.WidgetColorMode
import com.supernova.launcher.ui.theme.PaletteFactory
import com.supernova.launcher.ui.theme.ThemeEngine
import com.supernova.launcher.ui.theme.TonalPalette
import java.util.WeakHashMap

// Recolours the widgets that take their colours from the system palette
// (Material You widgets, which read the system_accent and system_neutral
// colour resources): Android 14 lets a host answer those resources with
// colours of its own. A widget that draws its own fixed colours is not
// touched, and below Android 14 nothing here does anything.
// The android.R.color.system_* ids are Android 12 constants, inlined as plain
// ints and only handed to the platform behind supported() (Android 14), so
// lint's InlinedApi warnings here are false alarms.
@SuppressLint("InlinedApi")
object WidgetColors {

    // The palette's thirteen tones are parallel to the system shades, 1000
    // down to 0, so each ramp pairs with one family of resource ids.
    private val accent1 = ids(
        android.R.color.system_accent1_1000, android.R.color.system_accent1_900,
        android.R.color.system_accent1_800, android.R.color.system_accent1_700,
        android.R.color.system_accent1_600, android.R.color.system_accent1_500,
        android.R.color.system_accent1_400, android.R.color.system_accent1_300,
        android.R.color.system_accent1_200, android.R.color.system_accent1_100,
        android.R.color.system_accent1_50, android.R.color.system_accent1_10,
        android.R.color.system_accent1_0
    )
    private val accent2 = ids(
        android.R.color.system_accent2_1000, android.R.color.system_accent2_900,
        android.R.color.system_accent2_800, android.R.color.system_accent2_700,
        android.R.color.system_accent2_600, android.R.color.system_accent2_500,
        android.R.color.system_accent2_400, android.R.color.system_accent2_300,
        android.R.color.system_accent2_200, android.R.color.system_accent2_100,
        android.R.color.system_accent2_50, android.R.color.system_accent2_10,
        android.R.color.system_accent2_0
    )
    private val accent3 = ids(
        android.R.color.system_accent3_1000, android.R.color.system_accent3_900,
        android.R.color.system_accent3_800, android.R.color.system_accent3_700,
        android.R.color.system_accent3_600, android.R.color.system_accent3_500,
        android.R.color.system_accent3_400, android.R.color.system_accent3_300,
        android.R.color.system_accent3_200, android.R.color.system_accent3_100,
        android.R.color.system_accent3_50, android.R.color.system_accent3_10,
        android.R.color.system_accent3_0
    )
    private val neutral1 = ids(
        android.R.color.system_neutral1_1000, android.R.color.system_neutral1_900,
        android.R.color.system_neutral1_800, android.R.color.system_neutral1_700,
        android.R.color.system_neutral1_600, android.R.color.system_neutral1_500,
        android.R.color.system_neutral1_400, android.R.color.system_neutral1_300,
        android.R.color.system_neutral1_200, android.R.color.system_neutral1_100,
        android.R.color.system_neutral1_50, android.R.color.system_neutral1_10,
        android.R.color.system_neutral1_0
    )
    private val neutral2 = ids(
        android.R.color.system_neutral2_1000, android.R.color.system_neutral2_900,
        android.R.color.system_neutral2_800, android.R.color.system_neutral2_700,
        android.R.color.system_neutral2_600, android.R.color.system_neutral2_500,
        android.R.color.system_neutral2_400, android.R.color.system_neutral2_300,
        android.R.color.system_neutral2_200, android.R.color.system_neutral2_100,
        android.R.color.system_neutral2_50, android.R.color.system_neutral2_10,
        android.R.color.system_neutral2_0
    )

    private fun ids(vararg id: Int) = id

    // The palette as colours for the system resources: the primary ramp for
    // the first accent, the neutral ramps for the neutrals. The secondary
    // and tertiary accents are the primary one eased toward the variant
    // neutral, which keeps them in the family without a second seed.
    fun mapping(palette: TonalPalette): List<Pair<Int, Int>> {
        val pairs = ArrayList<Pair<Int, Int>>(accent1.size * FAMILIES)
        for (i in accent1.indices) {
            val soft = blend(palette.primary[i], palette.neutralVariant[i])
            pairs += accent1[i] to palette.primary[i]
            pairs += accent2[i] to soft
            pairs += accent3[i] to soft
            pairs += neutral1[i] to palette.neutral[i]
            pairs += neutral2[i] to palette.neutralVariant[i]
        }
        return pairs
    }

    // Halfway between two colours, channel by channel (plain arithmetic, so it
    // needs no Android class).
    private fun blend(from: Int, to: Int): Int {
        var result = 0
        for (shift in intArrayOf(24, 16, 8, 0)) {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            result = result or (((a + b) / 2) shl shift)
        }
        return result
    }

    // What the palette for the widgets comes from, or null for the widgets'
    // own colours: the launcher's palette (the one Style > Color palette
    // sets) or a preset accent.
    fun palette(context: Context, prefs: LauncherPrefs): TonalPalette? = when (prefs.widgetColorMode) {
        WidgetColorMode.DEFAULT -> null
        WidgetColorMode.LAUNCHER -> PaletteFactory.resolve(
            context, prefs.paletteSource, prefs.paletteSeed, ThemeEngine.accentColor(context, prefs.accentColor)
        )
        WidgetColorMode.ACCENT -> PaletteFactory.fromSeed(ThemeEngine.accentColor(context, prefs.widgetColorAccent))
    }

    // Changes whenever the colours the widgets should wear do, so a signature
    // holding it rebinds them; empty while they wear their own.
    fun key(prefs: LauncherPrefs): String = when (prefs.widgetColorMode) {
        WidgetColorMode.DEFAULT -> ""
        WidgetColorMode.LAUNCHER ->
            "L${prefs.paletteSource}${prefs.paletteSeed}${prefs.accentColor}${prefs.themeMode}"
        WidgetColorMode.ACCENT -> "A${prefs.widgetColorAccent}"
    }

    // What each host view wears now, so a bind that changes nothing does not
    // make the widget redraw.
    private val worn = WeakHashMap<AppWidgetHostView, String>()

    // The wallpaper's colours moved, which "Launcher palette" follows though
    // nothing in its key does: every widget takes its colours again (B21).
    fun invalidate() = worn.clear()

    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    fun apply(hostView: AppWidgetHostView, context: Context, prefs: LauncherPrefs) {
        if (!supported()) return
        val key = key(prefs)
        if ((worn[hostView] ?: "") == key) return
        worn[hostView] = key
        applyChecked(hostView, context, prefs)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun applyChecked(hostView: AppWidgetHostView, context: Context, prefs: LauncherPrefs) {
        val palette = palette(context, prefs)
        if (palette == null) {
            hostView.resetColorResources()
            return
        }
        val colours = SparseIntArray()
        mapping(palette).forEach { (id, colour) -> colours.put(id, colour) }
        hostView.setColorResources(colours)
    }

    private const val FAMILIES = 5
}
