package com.supernova.launcher.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.Build
import android.util.SparseIntArray
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.WidgetColorMode
import com.supernova.launcher.ui.theme.AccentColor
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

    // A widget's own choice (LauncherItem.widgetColors), besides a colour as
    // #AARRGGBB: its own colours, or the launcher's palette. Null follows the
    // Widget colours setting.
    const val OWN = "own"
    const val LAUNCHER = "launcher"

    // What a widget wears.
    sealed interface Source {
        object Own : Source
        object Launcher : Source
        data class Accent(val accent: AccentColor) : Source
        data class Seed(val rgb: Int) : Source
    }

    // The widget's own choice, or the setting's when it has none. A choice
    // this build cannot read follows the setting.
    fun source(prefs: LauncherPrefs, override: String? = null): Source = when (override) {
        null -> global(prefs)
        OWN -> Source.Own
        LAUNCHER -> Source.Launcher
        else -> parseColor(override)?.let { Source.Seed(it) } ?: global(prefs)
    }

    private fun global(prefs: LauncherPrefs): Source = when (prefs.widgetColorMode) {
        WidgetColorMode.DEFAULT -> Source.Own
        WidgetColorMode.LAUNCHER -> Source.Launcher
        WidgetColorMode.ACCENT -> Source.Accent(prefs.widgetColorAccent)
        // No colour picked yet: the preset accent stands in.
        WidgetColorMode.CUSTOM ->
            parseColor(prefs.widgetColorCustom)?.let { Source.Seed(it) } ?: Source.Accent(prefs.widgetColorAccent)
    }

    // A stored "#RRGGBB" or "#AARRGGBB" as an opaque colour (a palette has
    // no opacity), or null. Plain arithmetic, so it needs no Android class.
    fun parseColor(stored: String): Int? {
        val hex = stored.removePrefix("#")
        if (hex.length != RGB_DIGITS && hex.length != ARGB_DIGITS) return null
        if (!hex.all { Character.digit(it, HEX) >= 0 }) return null
        val value = hex.toLong(HEX)
        return value.toInt() or OPAQUE
    }

    // A colour as the widgets store it.
    fun format(color: Int): String = String.format(java.util.Locale.ROOT, "#%08X", color or OPAQUE)

    // The presets on top of the accents, for the widgets only: name and colour.
    val EXTRA_PRESETS: List<Pair<Int, Int>> = listOf(
        R.string.widget_preset_brown to 0xFF8D6E63.toInt(),
        R.string.widget_preset_slate to 0xFF607D8B.toInt(),
        R.string.widget_preset_grey to 0xFF757575.toInt(),
        R.string.widget_preset_lime to 0xFF9E9D24.toInt(),
        R.string.widget_preset_lavender to 0xFF9575CD.toInt(),
        R.string.widget_preset_mint to 0xFF4DB6AC.toInt()
    )

    // Every preset, the accents first: its name and colour.
    fun presets(context: Context): List<Pair<String, Int>> =
        AccentColor.entries.map {
            context.getString(com.supernova.launcher.ui.settings.EnumLabels.of(it)) to ThemeEngine.accentColor(context, it)
        } + EXTRA_PRESETS.map { (label, color) -> context.getString(label) to color }

    // What the palette for the widgets comes from, or null for the widgets'
    // own colours: the launcher's palette (the one Style > Color palette
    // sets), a preset accent or any colour.
    fun palette(context: Context, prefs: LauncherPrefs, override: String? = null): TonalPalette? =
        when (val source = source(prefs, override)) {
            Source.Own -> null
            Source.Launcher -> PaletteFactory.resolve(
                context, prefs.paletteSource, prefs.paletteSeed, ThemeEngine.accentColor(context, prefs.accentColor)
            )
            is Source.Accent -> PaletteFactory.fromSeed(ThemeEngine.accentColor(context, source.accent))
            is Source.Seed -> PaletteFactory.fromSeed(source.rgb)
        }

    // Changes whenever the colours the widgets should wear do, so a signature
    // holding it rebinds them; empty while they wear their own.
    fun key(prefs: LauncherPrefs, override: String? = null): String = when (val source = source(prefs, override)) {
        Source.Own -> ""
        Source.Launcher -> "L${prefs.paletteSource}${prefs.paletteSeed}${prefs.accentColor}${prefs.themeMode}"
        is Source.Accent -> "A${source.accent}"
        is Source.Seed -> "S${format(source.rgb)}"
    }

    // What each host view wears now, so a bind that changes nothing does not
    // make the widget redraw.
    private val worn = WeakHashMap<AppWidgetHostView, String>()

    // The wallpaper's colours moved, which "Launcher palette" follows though
    // nothing in its key does: every widget takes its colours again (B21).
    fun invalidate() = worn.clear()

    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    // override: the widget's own choice (LauncherItem.widgetColors).
    fun apply(hostView: AppWidgetHostView, context: Context, prefs: LauncherPrefs, override: String? = null) {
        if (!supported()) return
        val key = key(prefs, override)
        if ((worn[hostView] ?: "") == key) return
        worn[hostView] = key
        applyChecked(hostView, context, prefs, override)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun applyChecked(hostView: AppWidgetHostView, context: Context, prefs: LauncherPrefs, override: String?) {
        val palette = palette(context, prefs, override)
        if (palette == null) {
            hostView.resetColorResources()
            return
        }
        val colours = SparseIntArray()
        mapping(palette).forEach { (id, colour) -> colours.put(id, colour) }
        hostView.setColorResources(colours)
    }

    private const val FAMILIES = 5
    private const val OPAQUE = 0xFF000000.toInt()
    private const val RGB_DIGITS = 6
    private const val ARGB_DIGITS = 8
    private const val HEX = 16
}
