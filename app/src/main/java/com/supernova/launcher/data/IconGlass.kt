package com.supernova.launcher.data

// Glass backgrounds (iconGlass pref): an adaptive icon's background layer -
// or the plate Reshape legacy icons bakes behind a legacy icon - becomes a
// translucent pane tinted with that layer's colour, and the foreground draws
// on it unchanged. A launcher can't read the wallpaper on Android 13+
// without all-files access, so nothing behind the pane is blurred: a style
// is a tint, a sheen across the top, a glow along the bottom and a lit rim.
@kotlinx.serialization.Serializable(with = IconGlass.Names::class)
enum class IconGlass(
    // How opaque the pane's tint is.
    val tintAlpha: Float,
    // Share of white mixed into the tint: frost reads milkier than clear glass.
    val haze: Float,
    // White at the top of the sheen and at the bottom of the glow.
    val sheen: Float,
    val glow: Float,
    // The rim at its brightest, top left.
    val edge: Float,
    // A fine grain across the pane, which is what reads as frost without a blur.
    val grain: Boolean
) {
    OFF(tintAlpha = 0f, haze = 0f, sheen = 0f, glow = 0f, edge = 0f, grain = false),
    FROSTED(tintAlpha = 0.55f, haze = 0.18f, sheen = 0.30f, glow = 0.10f, edge = 0.70f, grain = true),
    CLEAR(tintAlpha = 0.09f, haze = 0f, sheen = 0.30f, glow = 0.12f, edge = 0.95f, grain = false),
    // Dark glass whatever the app's colour.
    SMOKED(tintAlpha = 0.50f, haze = 0f, sheen = 0.14f, glow = 0.06f, edge = 0.38f, grain = false),
    // The user's own tint, sheen and grain (CustomGlass); these numbers are
    // Frosted's, which CustomGlass's defaults match.
    CUSTOM(tintAlpha = 0.55f, haze = 0.18f, sheen = 0.30f, glow = 0.10f, edge = 0.70f, grain = true);

    // The numbers a pane is drawn with: Custom's come from the user's.
    fun look(custom: CustomGlass): GlassLook =
        if (this == CUSTOM) custom.look() else GlassLook(tintAlpha, haze, sheen, glow, edge, grain)

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<IconGlass>("IconGlass", entries, OFF)

    companion object {
        fun fromName(name: String): IconGlass = Names.parse(name)

        const val SMOKE_COLOR = 0xFF0C0E16.toInt()
    }
}

// The glass in a cache key: the style's name, and Custom's numbers with it,
// so a Custom icon drawn with other numbers is never taken for this one.
fun glassSignature(glass: IconGlass, custom: CustomGlass): String =
    if (glass == IconGlass.CUSTOM) "${glass.name}:${custom.tint}:${custom.sheen}:${custom.grain}" else glass.name

// What GlassPainter draws a pane with; see IconGlass for each number.
data class GlassLook(
    val tintAlpha: Float,
    val haze: Float,
    val sheen: Float,
    val glow: Float,
    val edge: Float,
    val grain: Boolean
)

// Custom glass (iconGlassCustomTint / Sheen / Grain prefs): the tint's
// opacity and the sheen's strength in percent, and the grain. Icons, folder
// plates and the search bars set to Custom all share it. The defaults draw
// it as Frosted.
data class CustomGlass(
    val tint: Int = DEFAULT_TINT,
    val sheen: Int = DEFAULT_SHEEN,
    val grain: Boolean = true
) {
    // With the grain the pane is frost, milky as Frosted's; without it, clear.
    // The glow along the bottom follows the sheen, a third of it as Frosted's,
    // and the rim is Frosted's.
    fun look(): GlassLook {
        val sheenAlpha = sheen.coerceIn(0, MAX) / PERCENT
        return GlassLook(
            tintAlpha = tint.coerceIn(0, MAX) / PERCENT,
            haze = if (grain) IconGlass.FROSTED.haze else 0f,
            sheen = sheenAlpha,
            glow = sheenAlpha * GLOW_SHARE,
            edge = IconGlass.FROSTED.edge,
            grain = grain
        )
    }

    companion object {
        const val DEFAULT_TINT = 55
        const val DEFAULT_SHEEN = 30
        const val MAX = 100
        private const val PERCENT = 100f
        private const val GLOW_SHARE = 1f / 3f

        fun from(prefs: LauncherPrefs) =
            CustomGlass(prefs.iconGlassCustomTint, prefs.iconGlassCustomSheen, prefs.iconGlassCustomGrain)
    }
}
