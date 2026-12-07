package com.hypernova.launcher.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.hypernova.launcher.R
import com.hypernova.launcher.data.IconGlass
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.LabelStyler
import com.hypernova.launcher.ui.SearchBarConfig

// Final ints for one surface; the surface color carries its effective alpha.
class ResolvedSurface(
    val surface: Int,
    val text: Int,
    val accent: Int,
    // [topLeft, topRight, bottomRight, bottomLeft] in dp, or null for the
    // surface's built-in shape.
    val cornerRadiiDp: FloatArray?,
    // The tint of the icons drawn on it: the popup menu's Icons colour
    // (#33), else the text colour, as the icons always were.
    val icon: Int = text,
    // Whether the style picks the text colour, rather than leaving it
    // default: a picked one wins over the global Label colour.
    val textPicked: Boolean = false
)

class ResolvedStyles(private val surfaces: Map<SurfaceId, ResolvedSurface>) {
    fun of(id: SurfaceId): ResolvedSurface = surfaces.getValue(id)
}

// Memoized (config, palette, night) -> ints resolution. Everything renders
// from plain ints through the existing guarded chrome paths, so resolution
// cost is paid once per config/palette/theme change, never per frame.
object Styles {

    // Bumped by the wallpaper-colors listener; forces re-resolution.
    @Volatile
    private var wallpaperGeneration = 0

    fun onWallpaperChanged() {
        wallpaperGeneration++
    }

    private data class Key(
        val config: String,
        val source: String,
        val seed: String,
        val night: Boolean,
        val accent: String,
        val drawerBgColor: String,
        val folderBgColor: String,
        val drawerAlpha: Float,
        val dockAlpha: Float,
        val generation: Int,
        // The system's own palette, for the System source: it can change
        // (a new wallpaper elsewhere, a colour picked in Android's settings)
        // with nothing else here moving, and the styles stayed on the old
        // one (B121). A colour from the middle of each of its ramps
        // (SystemColors.sample); empty for the other sources and before
        // Android 12.
        val system: List<Int> = emptyList(),
        // Pure black in effect (PureBlack.applies): the theme's dark
        // defaults below turn black.
        val pureBlack: Boolean = false,
        // Themed icons: the search bars wear their colours (withThemedBars).
        val themedIcons: Boolean = false,
        // The search bars' settings: whether each is glass.
        val bars: String = ""
    )

    private var cachedKey: Key? = null
    private var cachedStyles: ResolvedStyles? = null
    private var cachedPaletteKey: Key? = null
    private var cachedPalette: TonalPalette? = null

    const val DOCK_BASE_RGB = 0x1A2230
    private const val DRAWER_FIELD_ALPHA = 0x24
    // Below this opacity (above 70% transparency) the drawer's labels and
    // text default to the wallpaper's light ones.
    const val SEE_THROUGH_ALPHA = 0.3f
    // The light theme's textPrimary, the dark text a light drawer gets in
    // either theme.
    const val DARK_TEXT = 0xFF11161D.toInt()

    fun isSeeThrough(alpha: Float): Boolean = alpha < SEE_THROUGH_ALPHA

    // The feed page's own background until styled: half black over the home
    // screen, which the pane has always drawn.
    const val FEED_DIM = 0x80000000.toInt()

    // The corner radii (dp) a surface's style gives it, or null for the
    // surface's own. Only the folder window and the popup menu have a radius,
    // each on its own page; one an older Style tab stored for another surface
    // goes unread.
    fun radiiFor(id: SurfaceId, radii: List<Float>?): FloatArray? =
        radii?.takeIf { id == SurfaceId.FOLDER || id == SurfaceId.POPUP }?.let { list ->
            FloatArray(4) { list.getOrElse(it) { 0f } }
        }

    // The Icons colour a surface's style gives its icons, when it is the
    // popup menu (the only sheet that offers one) and one is set; null
    // keeps them in the text colour.
    fun iconsFor(id: SurfaceId, styled: Int?): Int? = styled?.takeIf { id == SurfaceId.POPUP }

    // The drawer's text with no text color set: read off the drawer's own
    // color, dark on a light one and light on a dark one whatever the
    // theme, or the wallpaper's (`onWallpaper`) when the drawer barely
    // covers it. Before, it followed the theme alone, so a dark drawer
    // color in light mode drew dark labels on it.
    fun drawerText(surfaceBase: Int, alpha: Float, onWallpaper: Int): Int =
        if (isSeeThrough(alpha)) onWallpaper else Contrast.readableOn(surfaceBase, DARK_TEXT, onWallpaper)

    // The folder's text with no text color set: read off the folder's own
    // color, as the drawer's is, so a dark folder in light mode gets light
    // text (the theme's alone left it dark on dark). A see-through folder
    // keeps the theme's: its color says little about what the text is read on.
    fun folderText(surfaceBase: Int, alpha: Float, themeText: Int, onWallpaper: Int): Int =
        if (isSeeThrough(alpha)) themeText else Contrast.readableOn(surfaceBase, DARK_TEXT, onWallpaper)

    // A surface's default text from its color and effective alpha (`auto`),
    // when it has one and the style sets no text color; null otherwise. It
    // keeps the style's minimum contrast from the surface, except when it is
    // read on the wallpaper the surface barely covers.
    private fun autoText(
        styled: Int?,
        surfaceBase: Int,
        alpha: Float?,
        auto: ((surfaceBase: Int, alpha: Float) -> Int)?,
        minContrast: Int?
    ): Int? {
        if (styled != null || auto == null) return null
        val effective = alpha ?: (android.graphics.Color.alpha(surfaceBase) / MAX_ALPHA)
        val text = auto(surfaceBase, effective)
        return if (isSeeThrough(effective)) text else Contrast.ensure(text, surfaceBase, minContrast)
    }

    private const val MAX_ALPHA = 255f

    @Synchronized
    fun resolve(context: Context, prefs: LauncherPrefs): ResolvedStyles {
        val night = context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val key = Key(
            prefs.styleConfig, prefs.paletteSource.name, prefs.paletteSeed, night,
            prefs.accentColor.name, prefs.drawerBgColor, prefs.folderBgColor,
            prefs.drawerBgOpacity, prefs.dockBgOpacity, wallpaperGeneration,
            systemPaletteStamp(context, prefs), PureBlack.applies(prefs.pureBlack, night),
            prefs.themedIcons, prefs.searchBarConfig
        )
        cachedStyles?.let { if (key == cachedKey) return it }

        val palette = paletteFor(context, prefs, key)
        val stored = StyleConfig.decode(prefs.styleConfig)
        val config = withThemedBars(
            if (stored.extras.eink) EinkLook.over(stored) else stored, prefs, night
        )
        val accent = ThemeEngine.accentColor(context, prefs.accentColor)
        val themeText = context.getColor(R.color.textPrimary)
        val onWallpaper = context.getColor(R.color.onWallpaper)
        // The theme's shades, black under Pure black. Only the defaults:
        // a colour the user picked (a style, the legacy drawer and folder
        // colours) is read past them and stays.
        fun shade(colorRes: Int) = PureBlack.shade(context.getColor(colorRes), key.pureBlack)
        val themeSurface = shade(R.color.surface)

        fun resolved(
            id: SurfaceId,
            defaultSurface: Int,
            defaultText: Int,
            // null keeps defaultSurface's own alpha channel.
            defaultAlpha: Float?,
            defaultAccent: Int = accent,
            // The default text for the surface's color and effective alpha,
            // in place of defaultText; null keeps defaultText.
            textFor: ((surfaceBase: Int, alpha: Float) -> Int)? = null
        ): ResolvedSurface {
            val style = config.styleFor(id)
            val surfaceBase = colorFor(style.surface, palette) ?: defaultSurface
            val alpha = style.alpha ?: defaultAlpha
            val surface = if (alpha != null) {
                ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or (surfaceBase and 0x00FFFFFF)
            } else {
                surfaceBase
            }
            val styledText = colorFor(style.text, palette)
            val text = autoText(styledText, surfaceBase, alpha, textFor, style.minContrast)
                ?: Contrast.ensure(styledText ?: defaultText, surfaceBase, style.minContrast)
            return ResolvedSurface(
                surface = surface,
                text = text,
                accent = colorFor(style.accent, palette) ?: defaultAccent,
                cornerRadiiDp = radiiFor(id, style.cornerRadii),
                icon = iconsFor(id, colorFor(style.icons, palette)) ?: text,
                textPicked = styledText != null
            )
        }

        val drawerLegacy = LabelStyler.parseColor(
            prefs.drawerBgColor, shade(R.color.drawerBackground)
        )
        // The FOLDER surface colors the folder *window*, so its default is the
        // opaque theme surface; the translucent preview-plate default lives in
        // the plate drawable itself (folderMatchWindowColor pulls this color in
        // explicitly).
        val folderLegacy = LabelStyler.parseColor(
            prefs.folderBgColor, themeSurface
        )

        val drawer = resolved(
            SurfaceId.DRAWER, drawerLegacy, themeText, prefs.drawerBgOpacity,
            textFor = { base, alpha -> drawerText(base, alpha, onWallpaper) }
        )

        val popup = resolved(SurfaceId.POPUP, themeSurface, themeText, null)
        val cardsText = cardText(config, onWallpaper)
        val cards = resolved(SurfaceId.CARDS, popup.surface, popup.text, null, popup.accent, cardsText)
        val searchBar = resolved(SurfaceId.SEARCH_BAR, themeSurface, themeText, null)
        // The feed's bar wears the desktop bar's colors until it is styled itself.
        val feedSearchBar = resolved(
            SurfaceId.FEED_SEARCH_BAR, searchBar.surface, searchBar.text, null, searchBar.accent
        )
        val feed = resolved(SurfaceId.FEED, FEED_DIM, drawer.text, null, drawer.accent, feedText(config, onWallpaper))

        val styles = ResolvedStyles(
            mapOf(
                SurfaceId.DRAWER to drawer,
                // Unstyled, the drawer's field is a tint of the drawer's text.
                SurfaceId.DRAWER_SEARCH_BAR to resolved(
                    SurfaceId.DRAWER_SEARCH_BAR,
                    (DRAWER_FIELD_ALPHA shl 24) or (drawer.text and 0x00FFFFFF),
                    drawer.text, null, drawer.accent
                ),
                SurfaceId.DOCK to resolved(
                    SurfaceId.DOCK, (0xFF shl 24) or DOCK_BASE_RGB, onWallpaper, prefs.dockBgOpacity
                ),
                SurfaceId.FOLDER to resolved(
                    SurfaceId.FOLDER, folderLegacy, themeText, null,
                    textFor = { base, alpha -> folderText(base, alpha, themeText, onWallpaper) }
                ),
                SurfaceId.POPUP to popup,
                SurfaceId.CARDS to cards,
                SurfaceId.FEED to feed,
                SurfaceId.SEARCH_BAR to searchBar,
                SurfaceId.FEED_SEARCH_BAR to feedSearchBar,
                SurfaceId.SETTINGS to resolved(
                    SurfaceId.SETTINGS, shade(R.color.background), themeText, null
                ),
                SurfaceId.HOME to resolved(
                    SurfaceId.HOME, android.graphics.Color.TRANSPARENT, onWallpaper, null
                )
            )
        )
        cachedKey = key
        cachedStyles = styles
        return styles
    }

    // The search bars match the themed icons until coloured themselves; the
    // feed's bar follows the home bar's as ever. As the icons, Android 13
    // and up.
    private fun withThemedBars(config: StyleConfig, prefs: LauncherPrefs, night: Boolean): StyleConfig {
        if (!prefs.themedIcons || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return config
        return themedBars(SearchBarConfig.decode(prefs.searchBarConfig)).fold(config) { styles, bar ->
            styles.with(bar, ThemedColors.barStyle(styles.styleFor(bar), themedIcons = true, night))
        }
    }

    // The bars that take the themed colours: only those drawn on a plate for
    // the glyph's colour to be read on. Not a glass one, and not the drawer's
    // outlined field: it is see-through, so its outline and text keep the
    // drawer's text colour, which follows the wallpaper on a clear drawer.
    internal fun themedBars(bars: SearchBarConfig): List<SurfaceId> = listOfNotNull(
        SurfaceId.SEARCH_BAR.takeIf { IconGlass.fromName(bars.desktop.glass) == IconGlass.OFF },
        SurfaceId.DRAWER_SEARCH_BAR.takeIf {
            IconGlass.fromName(bars.drawer.glass) == IconGlass.OFF && bars.drawer.filled
        }
    )

    // Cards wear the popup's colours until styled themselves. Once their
    // color or opacity is set, the text follows the plate (dark on a light
    // one), and the wallpaper's once the plate barely covers it.
    private fun cardText(config: StyleConfig, onWallpaper: Int): ((Int, Float) -> Int)? =
        if (config.styleFor(SurfaceId.CARDS).let { it.surface.isDefault && it.alpha == null }) {
            null
        } else {
            { base, alpha -> drawerText(base, alpha, onWallpaper) }
        }

    // The feed page's text follows its plate once the page is styled (dark on
    // a light one); unstyled, the feed picks its own, as it always did.
    private fun feedText(config: StyleConfig, onWallpaper: Int): ((Int, Float) -> Int)? =
        if (config.styleFor(SurfaceId.FEED).let { it.surface.isDefault && it.alpha == null }) {
            null
        } else {
            { base, alpha -> drawerText(base, alpha, onWallpaper) }
        }

    private fun colorFor(spec: ColorSpec, palette: TonalPalette): Int? = when {
        spec.fixed != null -> runCatching { android.graphics.Color.parseColor(spec.fixed) }.getOrNull()
        spec.role != null && spec.tone != null -> palette.tone(spec.role, spec.tone)
        else -> null
    }

    private fun systemPaletteStamp(context: Context, prefs: LauncherPrefs): List<Int> =
        if (prefs.paletteSource != PaletteSourceMode.SYSTEM) emptyList() else SystemColors.sample(context)

    private fun paletteFor(context: Context, prefs: LauncherPrefs, key: Key): TonalPalette {
        val paletteKey = key.copy(
            config = "", drawerBgColor = "", folderBgColor = "", drawerAlpha = 0f, dockAlpha = 0f, pureBlack = false,
            themedIcons = false, bars = ""
        )
        cachedPalette?.let { if (paletteKey == cachedPaletteKey) return it }
        val fallback = ThemeEngine.accentColor(context, prefs.accentColor)
        val palette = PaletteFactory.resolve(
            context, prefs.paletteSource, prefs.paletteSeed, fallback
        )
        cachedPaletteKey = paletteKey
        cachedPalette = palette
        return palette
    }
}
