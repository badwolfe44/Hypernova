package com.supernova.launcher.ui.settings

import com.supernova.launcher.ui.theme.StyleConfig
import java.util.Locale

// Favourite custom colours, pinned in the colour picker (#95) so the Recent
// row's five slots never push them out. Stored in the style settings
// (StyleConfig.pinnedColors) as "#RRGGBB", oldest pin first; a config or
// backup without them has none, and an entry that isn't a colour is skipped.
object PinnedColors {

    // The most a picker keeps; a pin past it is refused rather than one
    // dropping out unseen.
    const val MAX = 10

    // Opaque colours, in pin order.
    fun of(config: StyleConfig): List<Int> =
        config.pinnedColors.mapNotNull { entry ->
            entry.trim().removePrefix("#").takeIf { it.length == RGB_DIGITS }
                ?.toLongOrNull(HEX_RADIX)?.toInt()?.or(OPAQUE)
        }.distinct().take(MAX)

    fun into(config: StyleConfig, colors: List<Int>): StyleConfig =
        config.copy(pinnedColors = colors.map { String.format(Locale.ROOT, "#%06X", it and RGB_MASK) })

    // With `rgb` pinned after the others; null when the list is full.
    fun pinned(colors: List<Int>, rgb: Int): List<Int>? {
        val color = rgb or OPAQUE
        return when {
            color in colors -> colors
            colors.size >= MAX -> null
            else -> colors + color
        }
    }

    fun unpinned(colors: List<Int>, rgb: Int): List<Int> = colors - (rgb or OPAQUE)

    // Recent as its row shows it: the pinned ones have their own row.
    fun recentWithout(recent: List<Int>, pins: List<Int>): List<Int> = recent.filter { (it or OPAQUE) !in pins }

    private const val HEX_RADIX = 16
    private const val RGB_DIGITS = 6
    private const val RGB_MASK = 0xFFFFFF
    private const val OPAQUE = 0xFF000000.toInt()
}
